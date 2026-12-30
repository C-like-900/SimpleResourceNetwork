package io.github.c_like_900.simpleresourcenetwork.automation;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Block Breaker (Демонтажный узел): mines the block directly in front of its {@code FACING} face and inserts every drop
 * directly into SRN network storage with zero floor litter. Supports Mature-Crops-Only mode (crops, nether wart, cocoa,
 * sweet berries, fully grown amethyst clusters — never breaks immature crops or budding amethyst!), block
 * whitelist/blacklist filter, and Normal / Silk Touch / Fortune II virtual tools for FE.
 */
public final class BlockBreakerBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private @Nullable ResourceNetwork network;
    private AutomationMath.BreakerConfig config = AutomationMath.BreakerConfig.DEFAULT;
    private ItemStack filterTemplate = ItemStack.EMPTY;
    private boolean active;
    private String statusText = "";
    private int tickCounter;

    public BlockBreakerBlockEntity(BlockPos pos, BlockState state) {
        super(AutomationFeature.BLOCK_BREAKER_BE.get(), pos, state);
    }

    public AutomationMath.BreakerConfig getConfig() {
        return config;
    }

    public ItemStack getFilterTemplate() {
        return filterTemplate;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isNetworkActive() {
        return network != null && network.isActive();
    }

    public String getStatusText() {
        return statusText;
    }

    public void applyConfig(AutomationMath.BreakerConfig next) {
        if (next == null) {
            return;
        }
        this.config = next;
        setChanged();
        syncClient();
    }

    public void setFilterTemplate(ItemStack sample) {
        this.filterTemplate = (sample == null || sample.isEmpty()) ? ItemStack.EMPTY : sample.copyWithCount(1);
        setChanged();
        syncClient();
    }

    public void serverTick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        tickCounter++;
        if (tickCounter < config.intervalTicks()) {
            return;
        }
        tickCounter = 0;
        executeBreakCycle(serverLevel);
    }

    /** Returns true when {@code state} is a fully mature harvestable crop or fully grown amethyst cluster. */
    public static boolean isMatureCropOrCluster(BlockState state) {
        Block b = state.getBlock();
        if (b instanceof CropBlock crop) {
            return crop.isMaxAge(state);
        }
        if (b instanceof NetherWartBlock) {
            return state.getValue(NetherWartBlock.AGE) >= NetherWartBlock.MAX_AGE;
        }
        if (b instanceof CocoaBlock) {
            return state.getValue(CocoaBlock.AGE) >= CocoaBlock.MAX_AGE;
        }
        if (b instanceof SweetBerryBushBlock) {
            return state.getValue(SweetBerryBushBlock.AGE) >= SweetBerryBushBlock.MAX_AGE;
        }
        return state.is(Blocks.AMETHYST_CLUSTER);
    }

    /** Attempts to break the block in front and deposit all drops directly into SRN storage. */
    public boolean executeBreakCycle(ServerLevel serverLevel) {
        if (!isNetworkActive()) {
            statusText = "Нет питания сети";
            updateActiveState(false);
            return false;
        }
        if (!AutomationMath.redstoneAllows(config.redstoneMode(), serverLevel.hasNeighborSignal(worldPosition))) {
            statusText = "Отключён сигналом редстоуна";
            updateActiveState(false);
            return false;
        }

        Direction facing = getBlockState().getValue(BlockBreakerBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing);
        BlockState targetState = serverLevel.getBlockState(targetPos);
        if (targetState.isAir() || !targetState.getFluidState().isEmpty() && targetState.canBeReplaced()) {
            statusText = "Нет блока перед соплом";
            updateActiveState(false);
            return false;
        }

        String blockId = BuiltInRegistries.BLOCK.getKey(targetState.getBlock()).toString();
        if (AutomationMath.isUnbreakableBlockId(blockId)
                || targetState.getDestroySpeed(serverLevel, targetPos) < 0.0f) {
            statusText = "Неразрушимый блок";
            updateActiveState(false);
            return false;
        }

        if (config.matureCropsOnly() && !isMatureCropOrCluster(targetState)) {
            statusText = "Ожидание созревания";
            updateActiveState(false);
            return false;
        }

        if (!filterTemplate.isEmpty()) {
            Item blockItem = targetState.getBlock().asItem();
            boolean matches = blockItem != Items.AIR && blockItem == filterTemplate.getItem();
            if (config.whitelist() && !matches) {
                statusText = "Блок не подходит по белому списку";
                updateActiveState(false);
                return false;
            }
            if (!config.whitelist() && matches) {
                statusText = "Блок в чёрном списке";
                updateActiveState(false);
                return false;
            }
        }

        ControllerBlockEntity ctrl = network.getController();
        if (ctrl == null || ctrl.isRemoved()) {
            statusText = "Нет контроллера";
            updateActiveState(false);
            return false;
        }

        int feCost = AutomationMath.breakerEnergyPerBreak(config.enchantMode());
        if (ctrl.getEnergyStorage().getEnergyStored() < feCost) {
            statusText = "Недостаточно энергии (" + feCost + " FE)";
            updateActiveState(false);
            return false;
        }

        ItemStack virtualTool = buildVirtualTool(serverLevel, config.enchantMode());
        BlockEntity targetBe = serverLevel.getBlockEntity(targetPos);
        List<ItemStack> drops = Block.getDrops(targetState, serverLevel, targetPos, targetBe, null, virtualTool);

        // Verify all drops fit in network storage before breaking (zero-loss guarantee!)
        for (ItemStack drop : drops) {
            if (drop.isEmpty()) {
                continue;
            }
            ItemStack rem = network.insertItem(drop.copy(), true);
            if (!rem.isEmpty()) {
                statusText = "Хранилище сети переполнено";
                updateActiveState(false);
                return false;
            }
        }

        ctrl.getEnergyStorage().extractEnergy(feCost, false);
        serverLevel.destroyBlock(targetPos, false);
        for (ItemStack drop : drops) {
            if (!drop.isEmpty()) {
                ItemStack rem = network.insertItem(drop.copy(), false);
                if (!rem.isEmpty()) {
                    Block.popResource(serverLevel, targetPos, rem);
                }
            }
        }

        statusText = "Добыт: " + targetState.getBlock().getName().getString();
        updateActiveState(true);
        return true;
    }

    public static ItemStack buildVirtualTool(ServerLevel serverLevel, int enchantMode) {
        ItemStack tool = new ItemStack(Items.NETHERITE_PICKAXE);
        if (enchantMode == AutomationMath.ENCHANT_SILK) {
            serverLevel
                    .registryAccess()
                    .lookup(Registries.ENCHANTMENT)
                    .flatMap(reg -> reg.get(Enchantments.SILK_TOUCH))
                    .ifPresent(h -> tool.enchant(h, 1));
        } else if (enchantMode == AutomationMath.ENCHANT_FORTUNE) {
            serverLevel
                    .registryAccess()
                    .lookup(Registries.ENCHANTMENT)
                    .flatMap(reg -> reg.get(Enchantments.FORTUNE))
                    .ifPresent(h -> tool.enchant(h, 2));
        }
        return tool;
    }

    private void updateActiveState(boolean nextActive) {
        if (this.active != nextActive) {
            this.active = nextActive;
            if (level != null && !level.isClientSide()) {
                BlockState st = getBlockState();
                if (st.hasProperty(BlockBreakerBlock.ACTIVE) && st.getValue(BlockBreakerBlock.ACTIVE) != nextActive) {
                    level.setBlock(worldPosition, st.setValue(BlockBreakerBlock.ACTIVE, nextActive), Block.UPDATE_ALL);
                }
            }
        }
    }

    private void syncClient() {
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public String describeForTopology() {
        String mode = config.matureCropsOnly() ? "Зрелые" : AutomationMath.enchantLabel(config.enchantMode());
        return mode + " · " + config.intervalTicks() + "т";
    }

    public void writeOpeningData(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(worldPosition);
        config.write(buf);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, filterTemplate);
        buf.writeBoolean(active);
        buf.writeBoolean(isNetworkActive());
        buf.writeUtf(statusText == null ? "" : statusText, AutomationFeature.MAX_STR);
    }

    public AutomationFeature.BreakerStatePayload createStatePayload(int containerId) {
        return new AutomationFeature.BreakerStatePayload(
                containerId,
                worldPosition,
                config,
                filterTemplate.copy(),
                active,
                isNetworkActive(),
                statusText == null ? "" : statusText);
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
        return Component.translatable("block.simple_resource_network.block_breaker");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inv, Player player) {
        return new BlockBreakerMenu(containerId, inv, this);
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
        output.putInt("Interval", config.intervalTicks());
        output.putBoolean("MatureOnly", config.matureCropsOnly());
        output.putInt("EnchantMode", config.enchantMode());
        output.putBoolean("Whitelist", config.whitelist());
        output.putInt("RedstoneMode", config.redstoneMode());
        if (!filterTemplate.isEmpty()) {
            output.store("Filter", ItemStack.OPTIONAL_CODEC, filterTemplate);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        config =
                new AutomationMath.BreakerConfig(
                        input.getIntOr("Interval", AutomationMath.DEFAULT_INTERVAL_TICKS),
                        input.getBooleanOr("MatureOnly", false),
                        input.getIntOr("EnchantMode", AutomationMath.ENCHANT_NORMAL),
                        input.getBooleanOr("Whitelist", true),
                        input.getIntOr("RedstoneMode", AutomationMath.RS_ALWAYS));
        filterTemplate = input.read("Filter", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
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
