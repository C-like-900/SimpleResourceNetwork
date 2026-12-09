package io.github.c_like_900.simpleresourcenetwork.experience;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkPoolNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Experience Obelisk (Обелиск опыта): stores massive XP totals, attracts nearby XP orbs, converts XP bottles, and
 * exchanges exact XP levels with players without rounding loss.
 */
public final class XpObeliskBlockEntity extends BlockEntity implements INetworkPoolNode, MenuProvider {
    public static final long BASE_CAPACITY = 10_000L;
    public static final int BASE_RADIUS = 3;
    public static final int XP_PER_BOTTLE = 11;
    public static final int INPUT_SLOT = 0;
    public static final int OUTPUT_SLOT = 1;
    public static final int INVENTORY_SIZE = 2;
    private static final int MAGNET_INTERVAL_TICKS = 5;
    private static final int BOTTLES_PER_TICK = 4;
    private static final int RATE_WINDOW_TICKS = 20;

    private long storedXp;
    private boolean magnetEnabled = true;
    private long displayCapacity = BASE_CAPACITY;
    private @Nullable ResourceNetwork network;

    private long previousTickXp;
    private long rateAccumulator;
    private int rateSampleTicks;
    private long netRatePerTick;
    private int tickCount;
    private int revision;

    private final SimpleContainer inventory =
            new SimpleContainer(INVENTORY_SIZE) {
                @Override
                public void setChanged() {
                    super.setChanged();
                    XpObeliskBlockEntity.this.setChanged();
                    revision++;
                }
            };

    public XpObeliskBlockEntity(BlockPos pos, BlockState state) {
        super(XpObeliskFeature.BLOCK_ENTITY.get(), pos, state);
    }

    public Container getInventory() {
        return inventory;
    }

    public long getStoredXp() {
        return storedXp;
    }

    public boolean isMagnetEnabled() {
        return magnetEnabled;
    }

    public long getCapacity() {
        if (level != null && level.isClientSide()) {
            return displayCapacity;
        }
        ControllerBlockEntity controller = activeController();
        return controller == null
                ? BASE_CAPACITY
                : Math.clamp(controller.getXpStorageCapacity(), BASE_CAPACITY, XpObeliskData.MAX_XP);
    }

    public int getCollectRadius() {
        ControllerBlockEntity controller = activeController();
        return controller == null ? BASE_RADIUS : Math.max(BASE_RADIUS, controller.getEssenceCollectRadius());
    }

    public boolean hasActiveNetwork() {
        return activeController() != null;
    }

    private @Nullable ControllerBlockEntity activeController() {
        return network != null && network.isActive() ? network.getController() : null;
    }

    public int getRevision() {
        return revision;
    }

    public long getNetRatePerTick() {
        return netRatePerTick;
    }

    public XpObeliskData getObeliskData() {
        return new XpObeliskData(storedXp, magnetEnabled);
    }

    private void applyData(XpObeliskData data) {
        storedXp = data.xp();
        magnetEnabled = data.magnetEnabled();
        previousTickXp = storedXp;
    }

    public long insertXp(long amount) {
        if (!onServerThread() || amount <= 0L) {
            return 0L;
        }
        long space = Math.max(0L, getCapacity() - storedXp);
        long accepted = Math.min(space, amount);
        if (accepted > 0L) {
            storedXp += accepted;
            changedAndSync();
        }
        return accepted;
    }

    public long extractXp(long amount) {
        if (!onServerThread() || amount <= 0L || storedXp <= 0L) {
            return 0L;
        }
        long extracted = Math.min(storedXp, amount);
        if (extracted > 0L) {
            storedXp -= extracted;
            changedAndSync();
        }
        return extracted;
    }

    public void toggleMagnet() {
        if (!onServerThread()) {
            return;
        }
        magnetEnabled = !magnetEnabled;
        changedAndSync();
    }

    /** Deposits up to {@code levels} levels (or all XP when {@code levels < 0}) from {@code player} into obelisk. */
    public long depositFromPlayer(ServerPlayer player, int levels) {
        if (!onServerThread()) {
            return 0L;
        }
        long playerXp = XpMath.playerTotalXp(player);
        if (playerXp <= 0L) {
            return 0L;
        }
        long desired;
        if (levels < 0) {
            desired = playerXp;
        } else {
            int currentLevel = XpMath.levelForXp(playerXp);
            int targetLevel = Math.max(0, currentLevel - levels);
            long threshold = XpMath.xpForLevel(targetLevel);
            desired = Math.max(0L, playerXp - threshold);
            if (desired == 0L && playerXp > 0L) {
                desired = playerXp;
            }
        }
        long accepted = insertXp(desired);
        if (accepted > 0L) {
            XpMath.setPlayerTotalXp(player, playerXp - accepted);
            level.playSound(null, worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.4f, 0.9f);
        }
        return accepted;
    }

    /** Withdraws up to {@code levels} levels (or all stored XP when {@code levels < 0}) to {@code player}. */
    public long withdrawToPlayer(ServerPlayer player, int levels) {
        if (!onServerThread() || storedXp <= 0L) {
            return 0L;
        }
        long playerXp = XpMath.playerTotalXp(player);
        long desired;
        if (levels < 0) {
            desired = storedXp;
        } else {
            int currentLevel = XpMath.levelForXp(playerXp);
            int targetLevel = Math.min(20_000, currentLevel + levels);
            long targetXp = XpMath.xpForLevel(targetLevel);
            desired = Math.max(0L, targetXp - playerXp);
        }
        long extracted = extractXp(desired);
        if (extracted > 0L) {
            XpMath.setPlayerTotalXp(player, playerXp + extracted);
            level.playSound(null, worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.4f, 1.25f);
        }
        return extracted;
    }

    /** Tops up {@code player} to {@code targetLevel} (e.g. level 30 for enchanting). */
    public long withdrawToTargetLevel(ServerPlayer player, int targetLevel) {
        if (!onServerThread() || storedXp <= 0L) {
            return 0L;
        }
        long playerXp = XpMath.playerTotalXp(player);
        long targetXp = XpMath.xpForLevel(targetLevel);
        if (playerXp >= targetXp) {
            return 0L;
        }
        long extracted = extractXp(targetXp - playerXp);
        if (extracted > 0L) {
            XpMath.setPlayerTotalXp(player, playerXp + extracted);
            level.playSound(null, worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.4f, 1.3f);
        }
        return extracted;
    }

    /** Fills one Glass Bottle from slot 0 into an Experience Bottle in slot 1 for 11 XP. */
    public boolean fillBottleFromSlot() {
        if (!onServerThread() || storedXp < XP_PER_BOTTLE) {
            return false;
        }
        ItemStack input = inventory.getItem(INPUT_SLOT);
        if (!input.is(Items.GLASS_BOTTLE) || input.isEmpty()) {
            return false;
        }
        ItemStack output = inventory.getItem(OUTPUT_SLOT);
        if (!output.isEmpty()
                && (!output.is(Items.EXPERIENCE_BOTTLE) || output.getCount() >= output.getMaxStackSize())) {
            return false;
        }
        storedXp -= XP_PER_BOTTLE;
        input.shrink(1);
        if (output.isEmpty()) {
            inventory.setItem(OUTPUT_SLOT, new ItemStack(Items.EXPERIENCE_BOTTLE, 1));
        } else {
            output.grow(1);
        }
        changedAndSync();
        level.playSound(null, worldPosition, SoundEvents.BOTTLE_FILL_DRAGONBREATH, SoundSource.BLOCKS, 0.5f, 1.2f);
        return true;
    }

    public boolean canPlayerUse(Player player) {
        return !isRemoved()
                && level != null
                && level == player.level()
                && level.isLoaded(worldPosition)
                && level.getBlockEntity(worldPosition) == this
                && getBlockState().is(XpObeliskFeature.BLOCK.get())
                && player.distanceToSqr(
                                worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5)
                        <= 64;
    }

    public void serverTick() {
        if (!onServerThread()) {
            return;
        }
        tickCount++;
        processBottles();
        if (magnetEnabled && tickCount % MAGNET_INTERVAL_TICKS == 0 && storedXp < getCapacity()) {
            attractAndAbsorbOrbs();
        }
        rateAccumulator += storedXp - previousTickXp;
        previousTickXp = storedXp;
        rateSampleTicks++;
        if (rateSampleTicks >= RATE_WINDOW_TICKS) {
            long sampled = rateAccumulator / rateSampleTicks;
            if (sampled != netRatePerTick) {
                netRatePerTick = sampled;
                revision++;
            }
            rateAccumulator = 0L;
            rateSampleTicks = 0;
        }
    }

    private void processBottles() {
        ItemStack input = inventory.getItem(INPUT_SLOT);
        if (input.isEmpty()) {
            return;
        }
        boolean changed = false;
        if (input.is(Items.EXPERIENCE_BOTTLE)) {
            long capacity = getCapacity();
            ItemStack output = inventory.getItem(OUTPUT_SLOT);
            for (int i = 0; i < BOTTLES_PER_TICK; i++) {
                if (input.isEmpty() || storedXp + XP_PER_BOTTLE > capacity) {
                    break;
                }
                if (!output.isEmpty()
                        && (!output.is(Items.GLASS_BOTTLE) || output.getCount() >= output.getMaxStackSize())) {
                    break;
                }
                input.shrink(1);
                if (output.isEmpty()) {
                    output = new ItemStack(Items.GLASS_BOTTLE, 1);
                    inventory.setItem(OUTPUT_SLOT, output);
                } else {
                    output.grow(1);
                }
                storedXp += XP_PER_BOTTLE;
                changed = true;
            }
        } else if (input.is(Items.GLASS_BOTTLE)) {
            ItemStack output = inventory.getItem(OUTPUT_SLOT);
            for (int i = 0; i < BOTTLES_PER_TICK; i++) {
                if (input.isEmpty() || storedXp < XP_PER_BOTTLE) {
                    break;
                }
                if (!output.isEmpty()
                        && (!output.is(Items.EXPERIENCE_BOTTLE) || output.getCount() >= output.getMaxStackSize())) {
                    break;
                }
                input.shrink(1);
                if (output.isEmpty()) {
                    output = new ItemStack(Items.EXPERIENCE_BOTTLE, 1);
                    inventory.setItem(OUTPUT_SLOT, output);
                } else {
                    output.grow(1);
                }
                storedXp -= XP_PER_BOTTLE;
                changed = true;
            }
        }
        if (changed) {
            changedAndSync();
        }
    }

    private void attractAndAbsorbOrbs() {
        double halfExtent = getCollectRadius() / 2.0;
        Vec3 center = new Vec3(worldPosition.getX() + 0.5, worldPosition.getY() + 0.85, worldPosition.getZ() + 0.5);
        AABB box =
                new AABB(
                        center.x - halfExtent,
                        center.y - halfExtent,
                        center.z - halfExtent,
                        center.x + halfExtent,
                        center.y + halfExtent,
                        center.z + halfExtent);
        List<ExperienceOrb> orbs =
                level.getEntitiesOfClass(ExperienceOrb.class, box, orb -> orb.isAlive() && orb.getValue() > 0);
        for (ExperienceOrb orb : orbs) {
            long space = Math.max(0L, getCapacity() - storedXp);
            if (space <= 0L) {
                break;
            }
            double distSq = orb.position().distanceToSqr(center);
            if (distSq <= 1.8) {
                int orbValue = orb.getValue();
                int accepted = (int) Math.min(space, orbValue);
                if (accepted > 0) {
                    storedXp += accepted;
                    if (accepted >= orbValue) {
                        orb.discard();
                    } else {
                        orb.setValue(orbValue - accepted);
                    }
                    changedAndSync();
                }
            } else {
                Vec3 delta = center.subtract(orb.position()).normalize().scale(0.28);
                orb.setDeltaMovement(orb.getDeltaMovement().scale(0.6).add(delta));
                orb.hurtMarked = true;
            }
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        previousTickXp = storedXp;
        if (level != null && !level.isClientSide()) {
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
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
    public NetworkPoolType getPoolType() {
        return NetworkPoolType.EXPERIENCE;
    }

    @Override
    public long getPoolStored() {
        return storedXp;
    }

    @Override
    public long getPoolCapacity() {
        return getCapacity();
    }

    @Override
    public long getPoolNetRatePerTick() {
        return netRatePerTick;
    }

    @Override
    public long insertPool(long amount) {
        return insertXp(amount);
    }

    @Override
    public long extractPool(long amount) {
        return extractXp(amount);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.xp_obelisk");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new XpObeliskMenu(id, playerInventory, this);
    }

    private boolean onServerThread() {
        return level != null
                && !level.isClientSide()
                && level.getServer() != null
                && level.getServer().isSameThread()
                && !isRemoved()
                && level.getBlockEntity(worldPosition) == this;
    }

    private void changedAndSync() {
        revision++;
        setChanged();
        if (level != null && !level.isClientSide()) {
            displayCapacity = getCapacity();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("XpObelisk", XpObeliskData.CODEC, getObeliskData());
        output.putLong("DisplayCapacity", getCapacity());
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty()) {
                output.store("Slot_" + i, ItemStack.CODEC, stack);
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        applyData(input.read("XpObelisk", XpObeliskData.CODEC).orElse(XpObeliskData.EMPTY));
        displayCapacity =
                Math.clamp(input.getLongOr("DisplayCapacity", BASE_CAPACITY), BASE_CAPACITY, XpObeliskData.MAX_XP);
        inventory.clearContent();
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            ItemStack stack = input.read("Slot_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            inventory.setItem(i, stack);
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        XpObeliskData data = getObeliskData();
        if (!data.isDefault()) {
            components.set(XpObeliskFeature.DATA.get(), data);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        XpObeliskData data = components.get(XpObeliskFeature.DATA.get());
        if (data != null) {
            applyData(data);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
