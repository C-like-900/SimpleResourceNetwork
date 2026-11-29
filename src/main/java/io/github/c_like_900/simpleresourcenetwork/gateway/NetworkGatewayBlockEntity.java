package io.github.c_like_900.simpleresourcenetwork.gateway;

import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Exposes the connected resource network through NeoForge's standard item capability so external mods and vanilla
 * hoppers can read/extract or insert items according to the active mode.
 */
public final class NetworkGatewayBlockEntity extends BlockEntity implements INetworkNode {
    private static final int INSERT_VIRTUAL_CAPACITY = Integer.MAX_VALUE;

    private @Nullable ResourceNetwork network;
    private Map<ItemResource, Long> transactionExtracted = new HashMap<>();
    private final SnapshotJournal<Map<ItemResource, Long>> extractionJournal =
            new SnapshotJournal<>() {
                @Override
                protected Map<ItemResource, Long> createSnapshot() {
                    return new HashMap<>(transactionExtracted);
                }

                @Override
                protected void revertToSnapshot(Map<ItemResource, Long> snapshot) {
                    transactionExtracted = snapshot;
                }

                @Override
                protected void onRootCommit(Map<ItemResource, Long> snapshot) {
                    transactionExtracted.clear();
                }
            };
    private final ResourceHandler<ItemResource> itemHandler = new GatewayItemHandler();

    public NetworkGatewayBlockEntity(BlockPos pos, BlockState state) {
        super(GatewayFeature.BLOCK_ENTITY.get(), pos, state);
    }

    public GatewayMode getMode() {
        return getBlockState().hasProperty(NetworkGatewayBlock.MODE)
                ? getBlockState().getValue(NetworkGatewayBlock.MODE)
                : GatewayMode.EXTRACT;
    }

    public ResourceHandler<ItemResource> getItemHandler(@Nullable Direction side) {
        return itemHandler;
    }

    void onModeChanged() {
        setChanged();
        if (network != null) {
            network.invalidateGatewayCache();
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
    public Level getLevel() {
        return super.getLevel();
    }

    @Override
    public BlockPos getBlockPos() {
        return this.worldPosition;
    }

    @Override
    public @Nullable ResourceNetwork getNetwork() {
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
    }

    private boolean isNetworkAvailable() {
        return level != null
                && !level.isClientSide()
                && level.getServer() != null
                && level.getServer().isSameThread()
                && !isRemoved()
                && network != null
                && network.isActive();
    }

    private final class GatewayItemHandler implements ResourceHandler<ItemResource> {
        @Override
        public int size() {
            if (!isNetworkAvailable()) {
                return 0;
            }
            if (getMode() == GatewayMode.INSERT) {
                return 1;
            }
            return network.getGatewaySlots().size();
        }

        @Override
        public ItemResource getResource(int slot) {
            if (!isNetworkAvailable() || getMode() != GatewayMode.EXTRACT) {
                return ItemResource.EMPTY;
            }
            List<ResourceNetwork.GatewaySlot> slots = network.getGatewaySlots();
            if (slot < 0 || slot >= slots.size()) {
                return ItemResource.EMPTY;
            }
            ResourceNetwork.GatewaySlot entry = slots.get(slot);
            long remaining = entry.amount() - transactionExtracted.getOrDefault(entry.resource(), 0L);
            return remaining > 0 ? entry.resource() : ItemResource.EMPTY;
        }

        @Override
        public long getAmountAsLong(int slot) {
            if (!isNetworkAvailable() || getMode() != GatewayMode.EXTRACT) {
                return 0;
            }
            List<ResourceNetwork.GatewaySlot> slots = network.getGatewaySlots();
            if (slot < 0 || slot >= slots.size()) {
                return 0;
            }
            ResourceNetwork.GatewaySlot entry = slots.get(slot);
            long remaining = entry.amount() - transactionExtracted.getOrDefault(entry.resource(), 0L);
            return Math.max(0L, remaining);
        }

        @Override
        public long getCapacityAsLong(int slot, ItemResource resource) {
            if (!isNetworkAvailable()) {
                return 0;
            }
            if (getMode() == GatewayMode.INSERT) {
                if (slot != 0) {
                    return 0;
                }
                return resource == null || resource.isEmpty() ? 64L : INSERT_VIRTUAL_CAPACITY;
            }
            List<ResourceNetwork.GatewaySlot> slots = network.getGatewaySlots();
            if (slot < 0 || slot >= slots.size()) {
                return 0;
            }
            ResourceNetwork.GatewaySlot entry = slots.get(slot);
            if (resource != null && !resource.isEmpty() && !entry.resource().equals(resource)) {
                return 0;
            }
            return entry.amount();
        }

        @Override
        public boolean isValid(int slot, ItemResource resource) {
            return isNetworkAvailable()
                    && getMode() == GatewayMode.INSERT
                    && slot == 0
                    && resource != null
                    && !resource.isEmpty();
        }

        @Override
        public int insert(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            if (!isValid(slot, resource) || amount <= 0) {
                return 0;
            }
            return network.insertResource(resource, amount, transaction);
        }

        @Override
        public int extract(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            if (!isNetworkAvailable()
                    || getMode() != GatewayMode.EXTRACT
                    || resource == null
                    || resource.isEmpty()
                    || amount <= 0) {
                return 0;
            }
            List<ResourceNetwork.GatewaySlot> slots = network.getGatewaySlots();
            if (slot < 0 || slot >= slots.size()) {
                return 0;
            }
            ResourceNetwork.GatewaySlot entry = slots.get(slot);
            if (!entry.resource().equals(resource)) {
                return 0;
            }
            long available = entry.amount() - transactionExtracted.getOrDefault(resource, 0L);
            if (available <= 0) {
                return 0;
            }
            int capped = (int) Math.min(amount, available);
            int extracted = network.extractResource(resource, capped, transaction);
            if (extracted > 0) {
                extractionJournal.updateSnapshots(transaction);
                transactionExtracted.merge(resource, (long) extracted, Long::sum);
            }
            return extracted;
        }
    }
}
