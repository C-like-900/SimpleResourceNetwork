package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkStorageEndpoint;
import io.github.c_like_900.simpleresourcenetwork.network.IStorageNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Deep Storage Drawer (Хранилище ресурсов): Stores a massive quantity of a single item type. Connected capacity scales
 * globally with the controller's drawer development. If available capacity falls below the stored amount, the drawer
 * keeps every item and allows extraction while rejecting new insertions.
 */
public class StorageDrawerBlockEntity extends BlockEntity implements IStorageNode, INetworkStorageEndpoint {
    private static final int BASE_CAPACITY = 2_048;
    private static final int DEFAULT_PRIORITY = 100;
    private static final int DOUBLE_CLICK_WINDOW_TICKS = 10;
    private static final int CAPACITY_SYNC_INTERVAL_TICKS = 20;

    private record DrawerSnapshot(ItemResource resource, int count) {}

    private ItemResource storedResource = ItemResource.EMPTY;
    private int storedCount = 0;
    private int displayCapacity = BASE_CAPACITY;
    private int lastSyncedCapacity = -1;
    private boolean locked = false;
    private int priority = DEFAULT_PRIORITY; // By default high priority so network stores into drawer first
    private ResourceNetwork network = null;
    private boolean isDropped = false;

    private UUID lastClickPlayer = null;
    private long lastClickTime = 0;

    private final SnapshotJournal<DrawerSnapshot> journal =
            new SnapshotJournal<DrawerSnapshot>() {
                @Override
                protected DrawerSnapshot createSnapshot() {
                    return new DrawerSnapshot(storedResource, storedCount);
                }

                @Override
                protected void revertToSnapshot(DrawerSnapshot snapshot) {
                    storedResource = snapshot.resource();
                    storedCount = snapshot.count();
                }

                @Override
                protected void onRootCommit(DrawerSnapshot snapshot) {
                    setChanged();
                    syncToClient();
                }
            };

    private final ResourceHandler<ItemResource> itemHandler =
            new ResourceHandler<ItemResource>() {
                @Override
                public int size() {
                    return 1;
                }

                @Override
                public ItemResource getResource(int slot) {
                    return storedResource;
                }

                @Override
                public long getAmountAsLong(int slot) {
                    return storedCount;
                }

                @Override
                public long getCapacityAsLong(int slot, ItemResource resource) {
                    return getCapacity();
                }

                @Override
                public boolean isValid(int slot, ItemResource resource) {
                    if (resource == null || resource.isEmpty()) {
                        return false;
                    }
                    if (storedResource.isEmpty()) {
                        return true;
                    }
                    return storedResource.equals(resource);
                }

                @Override
                public int insert(int slot, ItemResource resource, int amount, TransactionContext transaction) {
                    if (resource == null || resource.isEmpty() || amount <= 0) {
                        return 0;
                    }
                    if (!storedResource.isEmpty() && !storedResource.equals(resource)) {
                        return 0;
                    }

                    int capacity = getCapacity();
                    int space = Math.max(0, capacity - storedCount);
                    int toInsert = Math.min(space, amount);
                    if (toInsert > 0) {
                        journal.updateSnapshots(transaction);
                        if (storedResource.isEmpty()) {
                            storedResource = resource;
                        }
                        storedCount += toInsert;
                        return toInsert;
                    }
                    return 0;
                }

                @Override
                public int extract(int slot, ItemResource resource, int amount, TransactionContext transaction) {
                    if (storedResource.isEmpty() || storedCount <= 0 || amount <= 0) {
                        return 0;
                    }
                    if (resource != null && !resource.isEmpty() && !storedResource.equals(resource)) {
                        return 0;
                    }

                    int toExtract = Math.min(storedCount, amount);
                    if (toExtract > 0) {
                        journal.updateSnapshots(transaction);
                        storedCount -= toExtract;
                        if (storedCount == 0 && !locked) {
                            storedResource = ItemResource.EMPTY;
                        }
                        return toExtract;
                    }
                    return 0;
                }
            };

    public StorageDrawerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STORAGE_DRAWER.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) {
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
    }

    public int getCapacity() {
        if (level != null && level.isClientSide()) {
            return displayCapacity;
        }
        if (network != null && network.isActive()) {
            ControllerBlockEntity controller = network.getController();
            if (controller != null) {
                return controller.getStorageDrawerCapacity();
            }
        }
        return BASE_CAPACITY;
    }

    public ItemResource getStoredResource() {
        return storedResource;
    }

    public int getStoredCount() {
        return storedCount;
    }

    public boolean isLocked() {
        return locked;
    }

    public void toggleLock() {
        this.locked = !this.locked;
        if (!locked && storedCount == 0) {
            storedResource = ItemResource.EMPTY;
        }
        setChanged();
        syncToClient();
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
        if (!locked && storedCount == 0) {
            storedResource = ItemResource.EMPTY;
        }
        setChanged();
        syncToClient();
    }

    public void setStoredItem(ItemResource res, int count) {
        this.storedResource = res != null ? res : ItemResource.EMPTY;
        this.storedCount = count;
        setChanged();
        syncToClient();
    }

    public void clearContents() {
        this.storedResource = ItemResource.EMPTY;
        this.storedCount = 0;
        this.locked = false;
        setChanged();
        syncToClient();
    }

    public boolean checkDoubleClick(UUID playerUuid, long gameTime) {
        if (playerUuid.equals(lastClickPlayer) && (gameTime - lastClickTime) <= DOUBLE_CLICK_WINDOW_TICKS) {
            lastClickPlayer = null;
            lastClickTime = 0;
            return true;
        }
        lastClickPlayer = playerUuid;
        lastClickTime = gameTime;
        return false;
    }

    public int depositStack(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        ItemResource candidate = ItemResource.of(stack);
        if (!storedResource.isEmpty() && !storedResource.equals(candidate)) {
            return 0;
        }

        int space = Math.max(0, getCapacity() - storedCount);
        int toInsert = Math.min(space, stack.getCount());
        if (toInsert > 0) {
            if (storedResource.isEmpty()) {
                storedResource = candidate;
            }
            storedCount += toInsert;
            stack.shrink(toInsert);
            setChanged();
            syncToClient();
            return toInsert;
        }
        return 0;
    }

    public void depositAllMatchingFromInventory(Player player) {
        if (storedResource.isEmpty()) {
            return;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && storedResource.matches(stack)) {
                depositStack(stack);
                if (storedCount >= getCapacity()) {
                    break;
                }
            }
        }
    }

    public ItemStack extractDirect(int amount) {
        if (storedResource.isEmpty() || storedCount <= 0 || amount <= 0) {
            return ItemStack.EMPTY;
        }
        int toExtract = Math.min(storedCount, amount);
        ItemStack result = storedResource.toStack(toExtract);
        storedCount -= toExtract;
        if (storedCount == 0 && !locked) {
            storedResource = ItemResource.EMPTY;
        }
        setChanged();
        syncToClient();
        return result;
    }

    public String getFormattedCount() {
        if (storedCount <= 0) {
            return locked ? "0 (Замок)" : "0";
        }
        if (storedCount >= 1_000_000) {
            return String.format("%.1fM", storedCount / 1_000_000.0);
        }
        if (storedCount >= 10_000) {
            return String.format("%.1fk", storedCount / 1_000.0);
        }
        return String.format("%,d", storedCount);
    }

    private void syncToClient() {
        if (level != null && !level.isClientSide()) {
            displayCapacity = getCapacity();
            lastSyncedCapacity = displayCapacity;
            level.sendBlockUpdated(
                    worldPosition, getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_ALL);
        }
    }

    /** Capacity can change without touching the items (development, power, or network rebuild). */
    public void serverTick() {
        if (level == null || level.isClientSide() || level.getGameTime() % CAPACITY_SYNC_INTERVAL_TICKS != 0) {
            return;
        }
        if (getCapacity() != lastSyncedCapacity) {
            syncToClient();
        }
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
    public ResourceHandler<ItemResource> getItemHandler() {
        return itemHandler;
    }

    @Override
    public boolean canInsert(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        ItemResource res = ItemResource.of(stack);
        if (storedResource.isEmpty()) {
            return true;
        }
        return storedResource.equals(res) && storedCount < getCapacity();
    }

    @Override
    public boolean canExtract(ItemStack stack) {
        if (stack.isEmpty() || storedCount <= 0) {
            return false;
        }
        return storedResource.matches(stack);
    }

    @Override
    public BlockPos getCanonicalTargetPos() {
        return this.worldPosition;
    }

    @Override
    public boolean canConnectOnSide(Direction side) {
        return true;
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
        output.putInt("StoredCount", storedCount);
        output.putInt("DisplayCapacity", getCapacity());
        output.putBoolean("Locked", locked);
        output.putInt("Priority", priority);
        if (!storedResource.isEmpty()) {
            output.store("Resource", ItemResource.CODEC, storedResource);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.storedCount = input.getIntOr("StoredCount", 0);
        this.displayCapacity = Math.max(1, input.getIntOr("DisplayCapacity", 2_048));
        this.locked = input.getBooleanOr("Locked", false);
        this.priority = input.getIntOr("Priority", DEFAULT_PRIORITY);
        this.storedResource = input.read("Resource", ItemResource.CODEC).orElse(ItemResource.EMPTY);
    }

    public boolean isDropped() {
        return isDropped;
    }

    public void setDropped(boolean dropped) {
        this.isDropped = dropped;
    }

    public void saveToItem(ItemStack stack, HolderLookup.Provider registries) {
        CompoundTag tag = saveCustomOnly(registries);
        if (!tag.isEmpty()) {
            stack.set(
                    net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA,
                    net.minecraft.world.item.component.TypedEntityData.of(getType(), tag));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
