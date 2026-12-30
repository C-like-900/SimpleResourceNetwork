package io.github.c_like_900.simpleresourcenetwork.potion;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Alchemical Potion Diffuser (Алхимический диффузор зелий): consumes bottled potions from the connected SRN network
 * (returning empty glass bottles back into the network!) OR accepts liquid potions via NeoForge fluid pipes, stretches
 * each bottle ×6 in duration, and diffuses up to 4 simultaneous potion effects across a configurable radius with zero
 * waste when no targets are present.
 */
public final class PotionDiffuserBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private @Nullable ResourceNetwork network;
    private PotionDiffuserMath.DiffuserConfig config = PotionDiffuserMath.DiffuserConfig.DEFAULT;
    private final ItemStack[] channelTemplates = new ItemStack[PotionDiffuserMath.CHANNEL_COUNT];
    private final int[] channelChargeTicks = new int[PotionDiffuserMath.CHANNEL_COUNT];
    private boolean active;
    private int lastAffectedTargets;
    private String statusText = "";

    private final FluidPotionReceiver fluidReceiver = new FluidPotionReceiver();

    public PotionDiffuserBlockEntity(BlockPos pos, BlockState state) {
        super(PotionFeature.BLOCK_ENTITY.get(), pos, state);
        for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
            channelTemplates[i] = ItemStack.EMPTY;
        }
    }

    public PotionDiffuserMath.DiffuserConfig getConfig() {
        return config;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isNetworkActive() {
        return network != null && network.isActive();
    }

    public int getLastAffectedTargets() {
        return lastAffectedTargets;
    }

    public String getStatusText() {
        return statusText;
    }

    public ItemStack getChannelTemplate(int slot) {
        if (slot < 0 || slot >= PotionDiffuserMath.CHANNEL_COUNT) {
            return ItemStack.EMPTY;
        }
        return channelTemplates[slot];
    }

    public int getChannelChargeTicks(int slot) {
        if (slot < 0 || slot >= PotionDiffuserMath.CHANNEL_COUNT) {
            return 0;
        }
        return channelChargeTicks[slot];
    }

    public ResourceHandler<FluidResource> getFluidReceiver() {
        return fluidReceiver;
    }

    public void applyConfig(PotionDiffuserMath.DiffuserConfig next) {
        if (next == null) {
            return;
        }
        this.config = next;
        setChanged();
        syncClient();
    }

    /** Assigns a potion template to slot (or clears it when {@code sample} is empty). */
    public boolean setChannelFilter(int slot, ItemStack sample) {
        if (slot < 0 || slot >= PotionDiffuserMath.CHANNEL_COUNT) {
            return false;
        }
        if (sample == null || sample.isEmpty()) {
            channelTemplates[slot] = ItemStack.EMPTY;
            channelChargeTicks[slot] = 0;
            setChanged();
            syncClient();
            return true;
        }
        PotionContents contents = sample.get(DataComponents.POTION_CONTENTS);
        if (contents == null || !contents.hasEffects()) {
            return false;
        }
        ItemStack template = sample.copyWithCount(1);
        if (!ItemStack.isSameItemSameComponents(channelTemplates[slot], template)) {
            channelTemplates[slot] = template;
            channelChargeTicks[slot] = 0;
        }
        setChanged();
        syncClient();
        return true;
    }

    /** Consumes one potion bottle directly into a matching or empty channel (returns true if absorbed). */
    public boolean absorbManualBottle(ItemStack bottle) {
        PotionContents contents = bottle.get(DataComponents.POTION_CONTENTS);
        if (contents == null || !contents.hasEffects()) {
            return false;
        }
        int targetSlot = -1;
        for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
            if (!channelTemplates[i].isEmpty()
                    && ItemStack.isSameItemSameComponents(channelTemplates[i], bottle)
                    && channelChargeTicks[i] < PotionDiffuserMath.MAX_CHANNEL_CHARGE_TICKS) {
                targetSlot = i;
                break;
            }
        }
        if (targetSlot < 0) {
            for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
                if (channelTemplates[i].isEmpty()) {
                    channelTemplates[i] = bottle.copyWithCount(1);
                    targetSlot = i;
                    break;
                }
            }
        }
        if (targetSlot < 0) {
            return false;
        }
        int gain = PotionDiffuserMath.bottleDurationToChargeTicks(primaryBaseDuration(contents));
        channelChargeTicks[targetSlot] =
                Math.min(PotionDiffuserMath.MAX_CHANNEL_CHARGE_TICKS, channelChargeTicks[targetSlot] + gain);
        setChanged();
        syncClient();
        return true;
    }

    public void serverTick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if ((serverLevel.getGameTime() + worldPosition.hashCode()) % PotionDiffuserMath.PULSE_INTERVAL_TICKS != 0) {
            return;
        }
        executeDiffusionPulse(serverLevel);
    }

    /** Runs one 40-tick diffusion pulse (auto-refill from SRN network + apply effects). Exposed for tests. */
    public int executeDiffusionPulse(ServerLevel serverLevel) {
        boolean netOk = isNetworkActive();
        boolean rsOk =
                PotionDiffuserMath.redstoneAllows(config.redstoneMode(), serverLevel.hasNeighborSignal(worldPosition));
        if (!netOk) {
            statusText = "Нет питания сети";
            lastAffectedTargets = 0;
            updateActiveState(false);
            return 0;
        }
        if (!rsOk) {
            statusText = "Отключён сигналом редстоуна";
            lastAffectedTargets = 0;
            updateActiveState(false);
            return 0;
        }

        ControllerBlockEntity ctrl = network.getController();
        if (ctrl == null || ctrl.isRemoved()) {
            statusText = "Нет контроллера";
            lastAffectedTargets = 0;
            updateActiveState(false);
            return 0;
        }

        // 1. Find qualifying targets inside radius first — ZERO potion or FE spent when nobody is in range!
        AABB box = new AABB(worldPosition).inflate(config.radius());
        List<LivingEntity> targets =
                serverLevel.getEntitiesOfClass(
                        LivingEntity.class,
                        box,
                        e -> {
                            if (!e.isAlive() || e.isSpectator()) {
                                return false;
                            }
                            boolean isPlayer = e instanceof Player;
                            boolean isHostile = !isPlayer && e.getType().getCategory() == MobCategory.MONSTER;
                            return PotionDiffuserMath.targetMatches(config.targetMode(), isPlayer, isHostile);
                        });
        lastAffectedTargets = targets.size();
        if (targets.isEmpty()) {
            statusText = "Ожидание целей (расход 0)";
            updateActiveState(false);
            return 0;
        }

        // 2. Auto-refill low channels from network storage & return empty glass bottles cleanly!
        int readyChannels = 0;
        List<MobEffectInstance> effectsToApply = new ArrayList<>();
        boolean[] channelUsed = new boolean[PotionDiffuserMath.CHANNEL_COUNT];

        for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
            ItemStack tpl = channelTemplates[i];
            if (tpl.isEmpty()) {
                continue;
            }
            PotionContents contents = tpl.get(DataComponents.POTION_CONTENTS);
            if (contents == null || !contents.hasEffects()) {
                continue;
            }
            if (channelChargeTicks[i] < PotionDiffuserMath.REFILL_THRESHOLD_TICKS) {
                ItemStack pulled = network.extractItem(tpl, 1, false);
                if (!pulled.isEmpty()) {
                    int gain = PotionDiffuserMath.bottleDurationToChargeTicks(primaryBaseDuration(contents));
                    channelChargeTicks[i] =
                            Math.min(PotionDiffuserMath.MAX_CHANNEL_CHARGE_TICKS, channelChargeTicks[i] + gain);
                    // Return empty glass bottle back into SRN storage!
                    network.insertItem(new ItemStack(Items.GLASS_BOTTLE), false);
                }
            }
            if (channelChargeTicks[i] > 0) {
                channelUsed[i] = true;
                readyChannels++;
                for (MobEffectInstance eff : contents.getAllEffects()) {
                    effectsToApply.add(eff);
                }
            }
        }

        if (readyChannels == 0 || effectsToApply.isEmpty()) {
            statusText = "Нет заряда зелий в каналах / сети";
            updateActiveState(false);
            return 0;
        }

        int feCost = PotionDiffuserMath.pulseEnergyCost(config.radius(), readyChannels);
        if (ctrl.getEnergyStorage().getEnergyStored() < feCost) {
            statusText = "Недостаточно энергии (" + feCost + " FE)";
            updateActiveState(false);
            return 0;
        }
        ctrl.getEnergyStorage().extractEnergy(feCost, false);

        for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
            if (channelUsed[i]) {
                channelChargeTicks[i] = Math.max(0, channelChargeTicks[i] - PotionDiffuserMath.PULSE_INTERVAL_TICKS);
            }
        }

        for (LivingEntity target : targets) {
            for (MobEffectInstance src : effectsToApply) {
                int dur =
                        src.getEffect().value().isInstantaneous()
                                ? 1
                                : PotionDiffuserMath.APPLIED_EFFECT_DURATION_TICKS;
                target.addEffect(new MobEffectInstance(src.getEffect(), dur, src.getAmplifier(), true, false, true));
            }
        }

        serverLevel.sendParticles(
                ParticleTypes.ENCHANT,
                worldPosition.getX() + 0.5,
                worldPosition.getY() + 1.05,
                worldPosition.getZ() + 0.5,
                6,
                0.35,
                0.2,
                0.35,
                0.02);

        statusText = "Активен · " + readyChannels + " эфф. · " + targets.size() + " цел.";
        updateActiveState(true);
        setChanged();
        return targets.size();
    }

    private void updateActiveState(boolean nextActive) {
        if (this.active != nextActive) {
            this.active = nextActive;
            if (level != null && !level.isClientSide()) {
                BlockState st = getBlockState();
                if (st.hasProperty(PotionDiffuserBlock.ACTIVE)
                        && st.getValue(PotionDiffuserBlock.ACTIVE) != nextActive) {
                    level.setBlock(
                            worldPosition, st.setValue(PotionDiffuserBlock.ACTIVE, nextActive), Block.UPDATE_ALL);
                }
            }
        }
    }

    private void syncClient() {
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private static int primaryBaseDuration(PotionContents contents) {
        int best = PotionDiffuserMath.MIN_BOTTLE_BASE_TICKS;
        for (MobEffectInstance inst : contents.getAllEffects()) {
            if (inst.getDuration() > best) {
                best = inst.getDuration();
            }
        }
        return best;
    }

    public static String describeTemplate(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "Пусто (клик зельем)";
        }
        PotionContents pc = stack.get(DataComponents.POTION_CONTENTS);
        if (pc != null) {
            for (MobEffectInstance inst : pc.getAllEffects()) {
                return PotionContents.getPotionDescription(inst.getEffect(), inst.getAmplifier()).getString();
            }
        }
        return stack.getHoverName().getString();
    }

    public String describeForTopology() {
        int configured = 0;
        for (ItemStack s : channelTemplates) {
            if (!s.isEmpty()) {
                configured++;
            }
        }
        return "Радиус " + config.radius() + " бл. · " + configured + "/4 эфф. · " + (active ? "Активен" : "Ожидание");
    }

    public void writeOpeningData(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(worldPosition);
        config.write(buf);
        buf.writeBoolean(active);
        buf.writeBoolean(isNetworkActive());
        buf.writeUtf(statusText == null ? "" : statusText, PotionFeature.DiffuserStatePayload.MAX_STR);
        for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, channelTemplates[i]);
            buf.writeVarInt(channelChargeTicks[i]);
        }
    }

    public PotionFeature.DiffuserStatePayload createStatePayload(int containerId) {
        List<ItemStack> templates = new ArrayList<>(PotionDiffuserMath.CHANNEL_COUNT);
        int[] charges = new int[PotionDiffuserMath.CHANNEL_COUNT];
        for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
            templates.add(channelTemplates[i].copy());
            charges[i] = channelChargeTicks[i];
        }
        return new PotionFeature.DiffuserStatePayload(
                containerId,
                worldPosition,
                config,
                active,
                isNetworkActive(),
                statusText == null ? "" : statusText,
                templates,
                charges);
    }

    /** NeoForge Fluid capability accepting modded liquid potions carrying {@link DataComponents#POTION_CONTENTS}. */
    private final class FluidPotionReceiver implements ResourceHandler<FluidResource> {
        private final SnapshotJournal<int[]> chargeJournal =
                new SnapshotJournal<>() {
                    @Override
                    protected int[] createSnapshot() {
                        return channelChargeTicks.clone();
                    }

                    @Override
                    protected void revertToSnapshot(int[] snapshot) {
                        System.arraycopy(snapshot, 0, channelChargeTicks, 0, channelChargeTicks.length);
                    }

                    @Override
                    protected void onRootCommit(int[] originalState) {
                        setChanged();
                        syncClient();
                    }
                };

        @Override
        public int size() {
            return 1;
        }

        @Override
        public FluidResource getResource(int index) {
            return FluidResource.EMPTY;
        }

        @Override
        public long getAmountAsLong(int index) {
            return 0;
        }

        @Override
        public long getCapacityAsLong(int index, FluidResource resource) {
            return PotionDiffuserMath.FLUID_MB_PER_BOTTLE * 4L;
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            if (resource.isEmpty()) {
                return false;
            }
            PotionContents pc = resource.get(DataComponents.POTION_CONTENTS);
            return pc != null && pc.hasEffects();
        }

        @Override
        public int insert(int index, FluidResource resource, int amount, TransactionContext tx) {
            if (!isValid(index, resource) || amount < PotionDiffuserMath.FLUID_MB_PER_BOTTLE) {
                return 0;
            }
            PotionContents pc = resource.get(DataComponents.POTION_CONTENTS);
            if (pc == null) {
                return 0;
            }
            int slot = findMatchingChannel(pc);
            if (slot < 0) {
                return 0;
            }
            int bottles = amount / PotionDiffuserMath.FLUID_MB_PER_BOTTLE;
            int gainPerBottle = PotionDiffuserMath.bottleDurationToChargeTicks(primaryBaseDuration(pc));
            int roomTicks = PotionDiffuserMath.MAX_CHANNEL_CHARGE_TICKS - channelChargeTicks[slot];
            int maxBottles = roomTicks / Math.max(1, gainPerBottle);
            int acceptBottles = Math.min(bottles, maxBottles);
            if (acceptBottles <= 0) {
                return 0;
            }
            chargeJournal.updateSnapshots(tx);
            channelChargeTicks[slot] =
                    Math.min(
                            PotionDiffuserMath.MAX_CHANNEL_CHARGE_TICKS,
                            channelChargeTicks[slot] + acceptBottles * gainPerBottle);
            return acceptBottles * PotionDiffuserMath.FLUID_MB_PER_BOTTLE;
        }

        @Override
        public int extract(int index, FluidResource resource, int amount, TransactionContext tx) {
            return 0;
        }

        private int findMatchingChannel(PotionContents incoming) {
            for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
                ItemStack tpl = channelTemplates[i];
                if (!tpl.isEmpty() && incoming.equals(tpl.get(DataComponents.POTION_CONTENTS))) {
                    return i;
                }
            }
            return -1;
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) {
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.simple_resource_network.potion_diffuser");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inv, Player player) {
        return new PotionDiffuserMenu(containerId, inv, this);
    }

    @Override
    public Level getLevel() {
        return super.getLevel();
    }

    @Override
    public BlockPos getBlockPos() {
        return worldPosition;
    }

    @Override
    public @Nullable ResourceNetwork getNetwork() {
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("Radius", config.radius());
        output.putInt("TargetMode", config.targetMode());
        output.putInt("RedstoneMode", config.redstoneMode());
        for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
            output.putInt("Charge" + i, channelChargeTicks[i]);
            if (!channelTemplates[i].isEmpty()) {
                output.store("Tpl" + i, ItemStack.OPTIONAL_CODEC, channelTemplates[i]);
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        config =
                new PotionDiffuserMath.DiffuserConfig(
                        input.getIntOr("Radius", PotionDiffuserMath.DEFAULT_RADIUS),
                        input.getIntOr("TargetMode", PotionDiffuserMath.TARGET_PLAYERS),
                        input.getIntOr("RedstoneMode", PotionDiffuserMath.RS_ALWAYS));
        for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
            channelChargeTicks[i] =
                    Math.clamp(input.getIntOr("Charge" + i, 0), 0, PotionDiffuserMath.MAX_CHANNEL_CHARGE_TICKS);
            channelTemplates[i] = input.read("Tpl" + i, ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
