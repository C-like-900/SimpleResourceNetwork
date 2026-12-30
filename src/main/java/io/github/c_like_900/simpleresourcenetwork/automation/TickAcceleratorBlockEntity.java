package io.github.c_like_900.simpleresourcenetwork.automation;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jetbrains.annotations.Nullable;

/**
 * Tick Accelerator (Ускоритель тиков): accelerates the single block directly in front of its {@code FACING} side at ×2,
 * ×4, or ×8 speed (both random-ticking crops/saplings/amethyst AND eligible ticking {@link BlockEntity} machines),
 * strictly enforcing a self-acceleration &amp; exploit blacklist.
 */
public final class TickAcceleratorBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private @Nullable ResourceNetwork network;
    private AutomationMath.TickAcceleratorConfig config = AutomationMath.TickAcceleratorConfig.DEFAULT;
    private boolean active;
    private String targetLabel = "Нет цели";
    private String statusText = "";

    public TickAcceleratorBlockEntity(BlockPos pos, BlockState state) {
        super(AutomationFeature.TICK_ACCELERATOR_BE.get(), pos, state);
    }

    public AutomationMath.TickAcceleratorConfig getConfig() {
        return config;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isNetworkActive() {
        return network != null && network.isActive();
    }

    public String getTargetLabel() {
        return targetLabel;
    }

    public String getStatusText() {
        return statusText;
    }

    public void applyConfig(AutomationMath.TickAcceleratorConfig next) {
        if (next == null) {
            return;
        }
        this.config = next;
        setChanged();
        syncClient();
    }

    public void serverTick() {
        if (level instanceof ServerLevel serverLevel) {
            executeAccelerationTick(serverLevel);
        }
    }

    /** Executes one acceleration step on the target block in front. Returns extra ticks applied (0 if skipped). */
    public int executeAccelerationTick(ServerLevel serverLevel) {
        Direction facing = getBlockState().getValue(TickAcceleratorBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing);
        BlockState targetState = serverLevel.getBlockState(targetPos);

        if (targetState.isAir()) {
            targetLabel = "Воздух";
            statusText = "Нет блока перед соплом";
            updateActiveState(false);
            return 0;
        }
        targetLabel = targetState.getBlock().getName().getString();
        String targetId = BuiltInRegistries.BLOCK.getKey(targetState.getBlock()).toString();
        if (AutomationMath.isAccelerationBlacklisted(targetId)) {
            statusText = "Блок запрещён для ускорения";
            updateActiveState(false);
            return 0;
        }

        if (!isNetworkActive()) {
            statusText = "Нет питания сети";
            updateActiveState(false);
            return 0;
        }
        if (!AutomationMath.redstoneAllows(config.redstoneMode(), serverLevel.hasNeighborSignal(worldPosition))) {
            statusText = "Отключён сигналом редстоуна";
            updateActiveState(false);
            return 0;
        }

        ControllerBlockEntity ctrl = network.getController();
        if (ctrl == null || ctrl.isRemoved()) {
            statusText = "Нет контроллера";
            updateActiveState(false);
            return 0;
        }

        BlockEntity targetBe = serverLevel.getBlockEntity(targetPos);
        boolean canTickBe = targetBe != null && hasServerTicker(serverLevel, targetState, targetBe);
        boolean canRandomTick = targetState.isRandomlyTicking();
        if (!canTickBe && !canRandomTick) {
            statusText = "Цель не имеет тиков (расход 0)";
            updateActiveState(false);
            return 0;
        }

        int feCost = AutomationMath.acceleratorEnergyPerTick(config.speedTier());
        if (ctrl.getEnergyStorage().getEnergyStored() < feCost) {
            statusText = "Недостаточно энергии (" + feCost + " FE/т)";
            updateActiveState(false);
            return 0;
        }
        ctrl.getEnergyStorage().extractEnergy(feCost, false);

        int extra = AutomationMath.extraTicksForTier(config.speedTier());
        int applied = 0;
        for (int i = 0; i < extra; i++) {
            BlockState current = serverLevel.getBlockState(targetPos);
            if (current.isAir()) {
                break;
            }
            if (current.isRandomlyTicking()) {
                current.randomTick(serverLevel, targetPos, serverLevel.getRandom());
            }
            BlockEntity currentBe = serverLevel.getBlockEntity(targetPos);
            if (currentBe != null && !currentBe.isRemoved()) {
                invokeTicker(serverLevel, targetPos, current, currentBe);
            }
            applied++;
        }

        if (serverLevel.getGameTime() % 10 == 0) {
            serverLevel.sendParticles(
                    ParticleTypes.ELECTRIC_SPARK,
                    targetPos.getX() + 0.5,
                    targetPos.getY() + 0.5,
                    targetPos.getZ() + 0.5,
                    2,
                    0.25,
                    0.25,
                    0.25,
                    0.01);
        }

        statusText = "Ускорение " + AutomationMath.multiplierLabel(config.speedTier()) + " · " + feCost + " FE/т";
        updateActiveState(true);
        return applied;
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> boolean hasServerTicker(ServerLevel level, BlockState state, T be) {
        BlockEntityType<T> type = (BlockEntityType<T>) be.getType();
        return state.getTicker(level, type) != null;
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> void invokeTicker(ServerLevel level, BlockPos pos, BlockState state, T be) {
        BlockEntityType<T> type = (BlockEntityType<T>) be.getType();
        BlockEntityTicker<T> ticker = state.getTicker(level, type);
        if (ticker != null) {
            ticker.tick(level, pos, state, be);
        }
    }

    private void updateActiveState(boolean nextActive) {
        if (this.active != nextActive) {
            this.active = nextActive;
            if (level != null && !level.isClientSide()) {
                BlockState st = getBlockState();
                if (st.hasProperty(TickAcceleratorBlock.ACTIVE)
                        && st.getValue(TickAcceleratorBlock.ACTIVE) != nextActive) {
                    level.setBlock(
                            worldPosition, st.setValue(TickAcceleratorBlock.ACTIVE, nextActive), Block.UPDATE_ALL);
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
        return AutomationMath.multiplierLabel(config.speedTier())
                + " · "
                + targetLabel
                + " · "
                + (active ? "Активен" : "Ожидание");
    }

    public void writeOpeningData(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(worldPosition);
        config.write(buf);
        buf.writeBoolean(active);
        buf.writeBoolean(isNetworkActive());
        buf.writeUtf(targetLabel == null ? "" : targetLabel, AutomationFeature.MAX_STR);
        buf.writeUtf(statusText == null ? "" : statusText, AutomationFeature.MAX_STR);
    }

    public AutomationFeature.AcceleratorStatePayload createStatePayload(int containerId) {
        return new AutomationFeature.AcceleratorStatePayload(
                containerId,
                worldPosition,
                config,
                active,
                isNetworkActive(),
                targetLabel == null ? "" : targetLabel,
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
        return Component.translatable("block.simple_resource_network.tick_accelerator");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inv, Player player) {
        return new TickAcceleratorMenu(containerId, inv, this);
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
        output.putInt("SpeedTier", config.speedTier());
        output.putInt("RedstoneMode", config.redstoneMode());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        config =
                new AutomationMath.TickAcceleratorConfig(
                        input.getIntOr("SpeedTier", 1), input.getIntOr("RedstoneMode", AutomationMath.RS_ALWAYS));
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
