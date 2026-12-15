package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.block.ExportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.menu.ExportBusMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.UniversalBusFilter;
import io.github.c_like_900.simpleresourcenetwork.network.UniversalBusTransfer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.items.ItemStackHandler;

import org.jetbrains.annotations.Nullable;

/**
 * Universal Export Bus: pushes filtered items, fluids, gases, FE energy, XP, Source, or Souls from the network into the
 * attached block. Speed and batch sizes scale with network Controller upgrades.
 */
public class ExportBusBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private static final int DEFAULT_TRANSFER_INTERVAL_TICKS = 20;
    private static final int DEFAULT_TRANSFER_BATCH = 4;
    private static final int DATA_BLACKLIST = 0;
    private static final int DATA_REDSTONE_MODE = 1;
    private static final int DATA_FILTER_MODE = 2;
    private static final int DATA_COUNT = 3;
    private static final int REDSTONE_REQUIRES_SIGNAL = 1;
    private static final int REDSTONE_REQUIRES_NO_SIGNAL = 2;

    private final UniversalBusFilter universalFilter = new UniversalBusFilter(this::setChanged);

    private ResourceNetwork network;
    private int tickCount = 0;
    private boolean isBlacklist = false;
    private int redstoneMode = 0;
    private int filterMode = 0;

    protected final net.minecraft.world.inventory.ContainerData dataAccess =
            new net.minecraft.world.inventory.ContainerData() {
                @Override
                public int get(int index) {
                    return switch (index) {
                        case DATA_BLACKLIST -> isBlacklist ? 1 : 0;
                        case DATA_REDSTONE_MODE -> redstoneMode;
                        case DATA_FILTER_MODE -> filterMode;
                        default -> 0;
                    };
                }

                @Override
                public void set(int index, int value) {
                    switch (index) {
                        case DATA_BLACKLIST -> isBlacklist = (value != 0);
                        case DATA_REDSTONE_MODE -> redstoneMode = value;
                        case DATA_FILTER_MODE -> filterMode = value;
                    }
                }

                @Override
                public int getCount() {
                    return DATA_COUNT;
                }
            };

    public ExportBusBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.EXPORT_BUS.get(), pos, state);
    }

    public ItemStackHandler getFilterInventory() {
        return universalFilter.getLegacyItemHandler();
    }

    public UniversalBusFilter getUniversalFilter() {
        return universalFilter;
    }

    public boolean isBlacklist() {
        return isBlacklist;
    }

    public void setBlacklist(boolean blacklist) {
        this.isBlacklist = blacklist;
        setChanged();
    }

    public int getRedstoneMode() {
        return redstoneMode;
    }

    public void setRedstoneMode(int redstoneMode) {
        this.redstoneMode = redstoneMode;
        setChanged();
    }

    public int getFilterMode() {
        return filterMode;
    }

    public void setFilterMode(int filterMode) {
        this.filterMode = filterMode;
        setChanged();
    }

    public boolean isRedstoneActive() {
        if (level == null) {
            return false;
        }
        if (redstoneMode != REDSTONE_REQUIRES_SIGNAL && redstoneMode != REDSTONE_REQUIRES_NO_SIGNAL) {
            return true;
        }
        var signal =
                io.github.c_like_900.simpleresourcenetwork.network.LoadedRedstoneSignal.sample(level, worldPosition);
        return signal.isPresent() && (redstoneMode == REDSTONE_REQUIRES_SIGNAL) == signal.get();
    }

    @Override
    public boolean canConnectOnSide(Direction side) {
        Direction facing = getBlockState().getValue(ExportBusBlock.FACING);
        return side == facing.getOpposite();
    }

    public void serverTick() {
        if (level == null || level.isClientSide()) {
            return;
        }
        if (getNetwork() == null || !getNetwork().isActive()) {
            return;
        }
        if (!isRedstoneActive()) {
            return;
        }

        ControllerBlockEntity controller = network.getController();
        int interval = controller != null ? controller.getExportInterval() : DEFAULT_TRANSFER_INTERVAL_TICKS;
        int stackLimit = controller != null ? controller.getExportStackSize() : DEFAULT_TRANSFER_BATCH;

        tickCount++;
        if (tickCount % interval != 0) {
            return;
        }

        Direction facing = getBlockState().getValue(ExportBusBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing);
        if (!level.isLoaded(targetPos)) {
            return;
        }

        UniversalBusTransfer.executeExport(
                level,
                worldPosition,
                targetPos,
                facing.getOpposite(),
                network,
                universalFilter,
                isBlacklist,
                filterMode,
                stackLimit);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.export_bus");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ExportBusMenu(containerId, playerInventory, this, dataAccess);
    }

    @Override
    public Level getLevel() {
        return super.getLevel();
    }

    @Override
    public BlockPos getBlockPos() {
        return this.worldPosition;
    }

    @Nullable
    @Override
    public ResourceNetwork getNetwork() {
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putBoolean("IsBlacklist", isBlacklist);
        output.putInt("RedstoneMode", redstoneMode);
        output.putInt("FilterMode", filterMode);
        universalFilter.save(output);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.isBlacklist = input.getBooleanOr("IsBlacklist", false);
        this.redstoneMode = input.getIntOr("RedstoneMode", 0);
        this.filterMode = input.getIntOr("FilterMode", 0);
        universalFilter.load(input);
    }
}
