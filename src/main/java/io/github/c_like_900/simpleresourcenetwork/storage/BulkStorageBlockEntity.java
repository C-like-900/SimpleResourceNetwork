package io.github.c_like_900.simpleresourcenetwork.storage;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkStorageEndpoint;
import io.github.c_like_900.simpleresourcenetwork.network.IStorageNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Physical cells survive every downgrade. Only insertion observes the current controller limits. */
public final class BulkStorageBlockEntity extends BlockEntity
        implements IStorageNode, INetworkStorageEndpoint, MenuProvider {
    public static final int MAX_CELLS = BulkStorageData.MAX_CELLS;
    public static final int BASE_CELLS = 27;
    public static final int BASE_CELL_CAPACITY = 64;
    private static final int DEFAULT_PRIORITY = 10;
    private static final int PARAMETER_SYNC_INTERVAL = 20;

    private final ItemResource[] resources = new ItemResource[MAX_CELLS];
    private final int[] counts = new int[MAX_CELLS];
    private int priority = DEFAULT_PRIORITY;
    private @Nullable ResourceNetwork network;
    private int displaySlots = BASE_CELLS;
    private int displayCapacity = BASE_CELL_CAPACITY;
    private boolean displayNetwork;
    private boolean displayExposed;
    private final ResourceHandler<ItemResource> itemHandler = new CellHandler();
    private final SnapshotJournal<BulkStorageData> journal =
            new SnapshotJournal<>() {
                @Override
                protected BulkStorageData createSnapshot() {
                    return getStorageData();
                }

                @Override
                protected void revertToSnapshot(BulkStorageData previous) {
                    applyData(previous);
                }

                @Override
                protected void onRootCommit(BulkStorageData previous) {
                    setChanged();
                    syncToClient();
                }
            };

    public BulkStorageBlockEntity(BlockPos pos, BlockState state) {
        super(BulkStorageFeature.BLOCK_ENTITY.get(), pos, state);
        Arrays.fill(resources, ItemResource.EMPTY);
    }

    public ItemResource getResource(int slot) {
        return validSlot(slot) ? resources[slot] : ItemResource.EMPTY;
    }

    public ItemStack getCellStack(int slot) {
        return getResource(slot).toStack();
    }

    public int getCellCount(int slot) {
        return validSlot(slot) ? counts[slot] : 0;
    }

    public int getActiveSlots() {
        if (level != null && level.isClientSide()) {
            return displaySlots;
        }
        ControllerBlockEntity controller = activeController();
        return controller == null ? BASE_CELLS : Math.clamp(controller.getBulkStorageSlots(), BASE_CELLS, MAX_CELLS);
    }

    public int getCellCapacity() {
        if (level != null && level.isClientSide()) {
            return displayCapacity;
        }
        ControllerBlockEntity controller = activeController();
        return controller == null
                ? BASE_CELL_CAPACITY
                : Math.clamp(
                        controller.getBulkStorageCellCapacity(), BASE_CELL_CAPACITY, BulkStorageData.MAX_CELL_CAPACITY);
    }

    public boolean hasActiveNetwork() {
        return level != null && level.isClientSide() ? displayNetwork : activeController() != null;
    }

    public boolean isExposedToNetwork() {
        return level != null && level.isClientSide()
                ? displayExposed
                : network != null && level != null && network.isStorageExposed(level, worldPosition);
    }

    private @Nullable ControllerBlockEntity activeController() {
        return network != null && network.isActive() ? network.getController() : null;
    }

    public int getUsedCells() {
        int used = 0;
        for (int count : counts) {
            if (count > 0) {
                used++;
            }
        }
        return used;
    }

    public int getTotalStored() {
        int total = 0;
        for (int count : counts) {
            total += count;
        }
        return total;
    }

    @Override
    public int getPriority() {
        return priority;
    }

    @Override
    public void setPriority(int priority) {
        this.priority = priority;
        if (network != null) {
            network.sortStorageNodes();
        }
        setChanged();
    }

    @Override
    public BlockPos getCanonicalTargetPos() {
        return worldPosition;
    }

    @Override
    public ResourceHandler<ItemResource> getItemHandler() {
        return itemHandler;
    }

    public ResourceHandler<ItemResource> getItemHandler(@Nullable Direction side) {
        return itemHandler;
    }

    public boolean canPlayerUse(Player player) {
        return !isRemoved()
                && level != null
                && level == player.level()
                && level.isLoaded(worldPosition)
                && level.getBlockEntity(worldPosition) == this
                && getBlockState().is(BulkStorageFeature.BLOCK.get())
                && player.distanceToSqr(
                                worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5)
                        <= 64;
    }

    private boolean onServerThread() {
        return level != null
                && !level.isClientSide()
                && level.getServer() != null
                && level.getServer().isSameThread()
                && !isRemoved()
                && level.isLoaded(worldPosition)
                && level.getBlockEntity(worldPosition) == this;
    }

    public BulkStorageData getStorageData() {
        List<BulkStorageData.Cell> cells = new ArrayList<>();
        for (int slot = 0; slot < MAX_CELLS; slot++) {
            if (counts[slot] > 0) {
                cells.add(new BulkStorageData.Cell(slot, resources[slot], counts[slot]));
            }
        }
        return new BulkStorageData(cells);
    }

    public void restoreData(BulkStorageData data) {
        if (onServerThread()) {
            applyData(data);
            setChanged();
            syncToClient();
        }
    }

    private void applyData(BulkStorageData data) {
        Arrays.fill(resources, ItemResource.EMPTY);
        Arrays.fill(counts, 0);
        for (BulkStorageData.Cell cell : data.cells()) {
            resources[cell.slot()] = cell.resource();
            counts[cell.slot()] = cell.count();
        }
    }

    public void serverTick() {
        if (onServerThread()
                && level.getGameTime() % PARAMETER_SYNC_INTERVAL == 0
                && (displaySlots != getActiveSlots()
                        || displayCapacity != getCellCapacity()
                        || displayNetwork != hasActiveNetwork()
                        || displayExposed != isExposedToNetwork())) {
            syncToClient();
        }
    }

    private void syncToClient() {
        if (level != null && !level.isClientSide()) {
            displaySlots = getActiveSlots();
            displayCapacity = getCellCapacity();
            displayNetwork = hasActiveNetwork();
            displayExposed = isExposedToNetwork();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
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
    public @Nullable ResourceNetwork getNetwork() {
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.simple_resource_network.bulk_storage");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new BulkStorageMenu(id, inventory, this);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("BulkStorage", BulkStorageData.CODEC, getStorageData());
        output.putInt("Priority", priority);
        output.putInt("DisplaySlots", getActiveSlots());
        output.putInt("DisplayCapacity", getCellCapacity());
        output.putBoolean("DisplayNetwork", hasActiveNetwork());
        output.putBoolean("DisplayExposed", isExposedToNetwork());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        applyData(input.read("BulkStorage", BulkStorageData.CODEC).orElse(BulkStorageData.EMPTY));
        priority = input.getIntOr("Priority", DEFAULT_PRIORITY);
        displaySlots = Math.clamp(input.getIntOr("DisplaySlots", BASE_CELLS), BASE_CELLS, MAX_CELLS);
        displayCapacity =
                Math.clamp(
                        input.getIntOr("DisplayCapacity", BASE_CELL_CAPACITY),
                        BASE_CELL_CAPACITY,
                        BulkStorageData.MAX_CELL_CAPACITY);
        displayNetwork = input.getBooleanOr("DisplayNetwork", false);
        displayExposed = input.getBooleanOr("DisplayExposed", false);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        components.set(BulkStorageFeature.DATA.get(), getStorageData());
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        BulkStorageData data = components.get(BulkStorageFeature.DATA.get());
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

    private static boolean validSlot(int slot) {
        return slot >= 0 && slot < MAX_CELLS;
    }

    private final class CellHandler implements ResourceHandler<ItemResource> {
        @Override
        public int size() {
            return MAX_CELLS;
        }

        @Override
        public ItemResource getResource(int slot) {
            return BulkStorageBlockEntity.this.getResource(slot);
        }

        @Override
        public long getAmountAsLong(int slot) {
            return getCellCount(slot);
        }

        @Override
        public long getCapacityAsLong(int slot, ItemResource resource) {
            return validSlot(slot) && slot < getActiveSlots() ? getCellCapacity() : 0;
        }

        @Override
        public boolean isValid(int slot, ItemResource resource) {
            return validSlot(slot)
                    && slot < getActiveSlots()
                    && resource != null
                    && !resource.isEmpty()
                    && (counts[slot] == 0 || resources[slot].equals(resource));
        }

        @Override
        public int insert(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            if (!onServerThread() || amount <= 0 || !isValid(slot, resource)) {
                return 0;
            }
            int accepted = Math.min(amount, Math.max(0, getCellCapacity() - counts[slot]));
            if (accepted > 0) {
                journal.updateSnapshots(transaction);
                resources[slot] = resource;
                counts[slot] += accepted;
            }
            return accepted;
        }

        @Override
        public int extract(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            if (!onServerThread()
                    || !validSlot(slot)
                    || amount <= 0
                    || resource == null
                    || resource.isEmpty()
                    || !resources[slot].equals(resource)) {
                return 0;
            }
            int extracted = Math.min(amount, counts[slot]);
            if (extracted > 0) {
                journal.updateSnapshots(transaction);
                counts[slot] -= extracted;
                if (counts[slot] == 0) {
                    resources[slot] = ItemResource.EMPTY;
                }
            }
            return extracted;
        }
    }
}
