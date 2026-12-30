package io.github.c_like_900.simpleresourcenetwork.automation;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jetbrains.annotations.Nullable;

/**
 * Block Placer (Монтажный узел): pulls a filtered block, seed, or sapling directly from SRN network storage and places
 * or plants it cleanly in front of its {@code FACING} side whenever the target cell is open and soil/support survives.
 */
public final class BlockPlacerBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private @Nullable ResourceNetwork network;
    private AutomationMath.PlacerConfig config = AutomationMath.PlacerConfig.DEFAULT;
    private ItemStack filterTemplate = ItemStack.EMPTY;
    private boolean active;
    private String statusText = "";
    private int tickCounter;

    public BlockPlacerBlockEntity(BlockPos pos, BlockState state) {
        super(AutomationFeature.BLOCK_PLACER_BE.get(), pos, state);
    }

    public AutomationMath.PlacerConfig getConfig() {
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

    public void applyConfig(AutomationMath.PlacerConfig next) {
        if (next == null) {
            return;
        }
        this.config = next;
        setChanged();
        syncClient();
    }

    public boolean setFilterTemplate(ItemStack sample) {
        if (sample == null || sample.isEmpty()) {
            this.filterTemplate = ItemStack.EMPTY;
            setChanged();
            syncClient();
            return true;
        }
        if (!(sample.getItem() instanceof BlockItem)) {
            return false;
        }
        this.filterTemplate = sample.copyWithCount(1);
        setChanged();
        syncClient();
        return true;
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
        executePlacementCycle(serverLevel);
    }

    /** Attempts one placement/planting operation in front of the facing nozzle. Returns true if a block was placed. */
    public boolean executePlacementCycle(ServerLevel serverLevel) {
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
        if (filterTemplate.isEmpty() || !(filterTemplate.getItem() instanceof BlockItem blockItem)) {
            statusText = "Задайте образец блока или семян";
            updateActiveState(false);
            return false;
        }

        Direction facing = getBlockState().getValue(BlockPlacerBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing);
        BlockState existing = serverLevel.getBlockState(targetPos);
        if (!existing.isAir() && !existing.canBeReplaced()) {
            statusText = "Позиция занята";
            updateActiveState(false);
            return false;
        }

        BlockState placeState = orientPlacedState(blockItem.getBlock().defaultBlockState(), facing);
        if (!placeState.canSurvive(serverLevel, targetPos)) {
            statusText = "Неподходящая поверхность";
            updateActiveState(false);
            return false;
        }

        ControllerBlockEntity ctrl = network.getController();
        if (ctrl == null || ctrl.isRemoved()) {
            statusText = "Нет контроллера";
            updateActiveState(false);
            return false;
        }
        if (ctrl.getEnergyStorage().getEnergyStored() < AutomationMath.PLACER_ENERGY_PER_OP) {
            statusText = "Недостаточно энергии (" + AutomationMath.PLACER_ENERGY_PER_OP + " FE)";
            updateActiveState(false);
            return false;
        }

        ItemStack sim = network.extractItem(filterTemplate, 1, true);
        if (sim.isEmpty()) {
            statusText = "Нет в сети: " + filterTemplate.getHoverName().getString();
            updateActiveState(false);
            return false;
        }

        ItemStack pulled = network.extractItem(filterTemplate, 1, false);
        if (pulled.isEmpty()) {
            statusText = "Нет в сети: " + filterTemplate.getHoverName().getString();
            updateActiveState(false);
            return false;
        }

        ctrl.getEnergyStorage().extractEnergy(AutomationMath.PLACER_ENERGY_PER_OP, false);
        serverLevel.setBlock(targetPos, placeState, Block.UPDATE_ALL);
        SoundType sound = placeState.getSoundType(serverLevel, targetPos, null);
        serverLevel.playSound(
                null,
                targetPos,
                sound.getPlaceSound(),
                SoundSource.BLOCKS,
                (sound.getVolume() + 1.0f) * 0.5f,
                sound.getPitch() * 0.8f);
        statusText = "Установлен: " + filterTemplate.getHoverName().getString();
        updateActiveState(true);
        return true;
    }

    private static BlockState orientPlacedState(BlockState state, Direction facing) {
        if (state.hasProperty(BlockStateProperties.FACING)) {
            return state.setValue(BlockStateProperties.FACING, facing);
        }
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) && facing.getAxis().isHorizontal()) {
            return state.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
        return state;
    }

    private void updateActiveState(boolean nextActive) {
        if (this.active != nextActive) {
            this.active = nextActive;
            if (level != null && !level.isClientSide()) {
                BlockState st = getBlockState();
                if (st.hasProperty(BlockPlacerBlock.ACTIVE) && st.getValue(BlockPlacerBlock.ACTIVE) != nextActive) {
                    level.setBlock(worldPosition, st.setValue(BlockPlacerBlock.ACTIVE, nextActive), Block.UPDATE_ALL);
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
        String item = filterTemplate.isEmpty() ? "Без фильтра" : filterTemplate.getHoverName().getString();
        return item + " · " + config.intervalTicks() + "т";
    }

    public void writeOpeningData(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(worldPosition);
        config.write(buf);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, filterTemplate);
        buf.writeBoolean(active);
        buf.writeBoolean(isNetworkActive());
        buf.writeUtf(statusText == null ? "" : statusText, AutomationFeature.MAX_STR);
    }

    public AutomationFeature.PlacerStatePayload createStatePayload(int containerId) {
        return new AutomationFeature.PlacerStatePayload(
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
        return Component.translatable("block.simple_resource_network.block_placer");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inv, Player player) {
        return new BlockPlacerMenu(containerId, inv, this);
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
        output.putInt("RedstoneMode", config.redstoneMode());
        if (!filterTemplate.isEmpty()) {
            output.store("Filter", ItemStack.OPTIONAL_CODEC, filterTemplate);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        config =
                new AutomationMath.PlacerConfig(
                        input.getIntOr("Interval", AutomationMath.DEFAULT_INTERVAL_TICKS),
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
