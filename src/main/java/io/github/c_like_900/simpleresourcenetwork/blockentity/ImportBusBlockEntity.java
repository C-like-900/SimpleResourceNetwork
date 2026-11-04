package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.block.ImportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.menu.ImportBusMenu;
import io.github.c_like_900.simpleresourcenetwork.network.FilterMatching;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import org.jetbrains.annotations.Nullable;

/**
 * Import Bus: pulls items from attached container into the network. Speed and stack size scale with network Controller
 * upgrades.
 */
public class ImportBusBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private static final int FILTER_SLOTS = 9;
    private static final int DEFAULT_TRANSFER_INTERVAL_TICKS = 20;
    private static final int DEFAULT_TRANSFER_BATCH = 4;
    private static final int DATA_BLACKLIST = 0;
    private static final int DATA_REDSTONE_MODE = 1;
    private static final int DATA_FILTER_MODE = 2;
    private static final int DATA_COUNT = 3;
    private static final int REDSTONE_REQUIRES_SIGNAL = 1;
    private static final int REDSTONE_REQUIRES_NO_SIGNAL = 2;

    private final ItemStackHandler filterInventory =
            new ItemStackHandler(FILTER_SLOTS) {
                @Override
                protected void onContentsChanged(int slot) {
                    setChanged();
                }
            };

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

    public ImportBusBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.IMPORT_BUS.get(), pos, state);
    }

    public ItemStackHandler getFilterInventory() {
        return filterInventory;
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
        Direction facing = getBlockState().getValue(ImportBusBlock.FACING);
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
        int interval = controller != null ? controller.getImportInterval() : DEFAULT_TRANSFER_INTERVAL_TICKS;
        int stackLimit = controller != null ? controller.getImportStackSize() : DEFAULT_TRANSFER_BATCH;

        tickCount++;
        if (tickCount % interval != 0) {
            return;
        }

        Direction facing = getBlockState().getValue(ImportBusBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing);
        if (!level.isLoaded(targetPos)) {
            return;
        }

        ResourceHandler<ItemResource> handler =
                level.getCapability(Capabilities.Item.BLOCK, targetPos, facing.getOpposite());
        if (handler == null) {
            handler = level.getCapability(Capabilities.Item.BLOCK, targetPos, null);
        }
        if (handler == null) {
            return;
        }

        int remainingLimit = stackLimit;
        for (int slot = 0; slot < handler.size() && remainingLimit > 0; slot++) {
            ItemResource resource = handler.getResource(slot);
            if (resource == null || resource.isEmpty()) {
                continue;
            }

            ItemStack preview = ItemUtil.getStack(handler, slot);
            if (!matchesFilter(preview)) {
                continue;
            }

            int toExtract = Math.min(remainingLimit, preview.getCount());
            ItemStack candidate = resource.toStack(toExtract);
            ItemStack remainder = network.insertItem(candidate, true);
            int accepted = candidate.getCount() - remainder.getCount();
            if (accepted > 0) {
                int extracted = 0;
                try (Transaction transaction = Transaction.openRoot()) {
                    extracted = handler.extract(slot, resource, accepted, transaction);
                    if (extracted > 0) {
                        transaction.commit();
                    }
                }
                if (extracted > 0) {
                    ItemStack dropped = network.insertItem(resource.toStack(extracted), false);
                    if (!dropped.isEmpty()) {
                        net.minecraft.world.Containers.dropItemStack(
                                level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), dropped);
                    }
                    remainingLimit -= extracted;
                }
            }
        }
    }

    private boolean matchesFilter(ItemStack stack) {
        boolean hasAnyFilter = false;
        boolean matched = false;
        for (int i = 0; i < filterInventory.getSlots(); i++) {
            ItemStack filter = filterInventory.getStackInSlot(i);
            if (!filter.isEmpty()) {
                hasAnyFilter = true;
                if (FilterMatching.matches(filter, stack, FilterMatching.FilterMode.byId(filterMode))) {
                    matched = true;
                    break;
                }
            }
        }
        if (!hasAnyFilter) {
            return true;
        }
        return isBlacklist ? !matched : matched;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.import_bus");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ImportBusMenu(containerId, playerInventory, this, dataAccess);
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
        for (int i = 0; i < filterInventory.getSlots(); i++) {
            ItemStack stack = filterInventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                output.store("Filter_" + i, ItemStack.CODEC, stack);
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.isBlacklist = input.getBooleanOr("IsBlacklist", false);
        this.redstoneMode = input.getIntOr("RedstoneMode", 0);
        this.filterMode = input.getIntOr("FilterMode", 0);
        for (int i = 0; i < filterInventory.getSlots(); i++) {
            ItemStack stack = input.read("Filter_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            filterInventory.setStackInSlot(i, stack);
        }
    }
}
