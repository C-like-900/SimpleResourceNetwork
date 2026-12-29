package io.github.c_like_900.simpleresourcenetwork.gateway;

import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.IChemicalStorageHandler;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Exposes the connected resource network across all 7 SRN resource types (Items, Fluids, FE Energy, Gases/Chemicals,
 * Experience, Source, and Souls) so another SRN network or external mod can extract or insert according to the active
 * {@link GatewayMode}, with full transaction rollback and loop protection.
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

    private Map<FluidResource, Long> transactionFluidExtracted = new HashMap<>();
    private final SnapshotJournal<Map<FluidResource, Long>> fluidExtractionJournal =
            new SnapshotJournal<>() {
                @Override
                protected Map<FluidResource, Long> createSnapshot() {
                    return new HashMap<>(transactionFluidExtracted);
                }

                @Override
                protected void revertToSnapshot(Map<FluidResource, Long> snapshot) {
                    transactionFluidExtracted = snapshot;
                }

                @Override
                protected void onRootCommit(Map<FluidResource, Long> snapshot) {
                    transactionFluidExtracted.clear();
                }
            };

    private long pendingEnergyInsert;
    private final SnapshotJournal<Long> energyInsertJournal =
            new SnapshotJournal<>() {
                @Override
                protected Long createSnapshot() {
                    return pendingEnergyInsert;
                }

                @Override
                protected void revertToSnapshot(Long snapshot) {
                    pendingEnergyInsert = snapshot;
                }

                @Override
                protected void onRootCommit(Long snapshot) {
                    long toInsert = pendingEnergyInsert;
                    pendingEnergyInsert = 0L;
                    if (toInsert > 0L && isNetworkAvailable() && getMode() == GatewayMode.INSERT) {
                        network.insertPool(NetworkPoolType.ENERGY, toInsert);
                    }
                }
            };

    private long pendingEnergyExtract;
    private final SnapshotJournal<Long> energyExtractJournal =
            new SnapshotJournal<>() {
                @Override
                protected Long createSnapshot() {
                    return pendingEnergyExtract;
                }

                @Override
                protected void revertToSnapshot(Long snapshot) {
                    pendingEnergyExtract = snapshot;
                }

                @Override
                protected void onRootCommit(Long snapshot) {
                    long toExtract = pendingEnergyExtract;
                    pendingEnergyExtract = 0L;
                    if (toExtract > 0L && isNetworkAvailable() && getMode() == GatewayMode.EXTRACT) {
                        network.extractPool(NetworkPoolType.ENERGY, toExtract);
                    }
                }
            };

    private final ResourceHandler<ItemResource> itemHandler = new GatewayItemHandler();
    private final ResourceHandler<FluidResource> fluidHandler = new GatewayFluidHandler();
    private final EnergyHandler energyHandler = new GatewayEnergyHandler();
    private final IChemicalStorageHandler chemicalHandler = new GatewayChemicalHandler();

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

    public ResourceHandler<FluidResource> getFluidHandler(@Nullable Direction side) {
        return fluidHandler;
    }

    public EnergyHandler getEnergyHandler(@Nullable Direction side) {
        return energyHandler;
    }

    public IChemicalStorageHandler getChemicalHandler() {
        return chemicalHandler;
    }

    // --- Single-resource pool bridge (Energy, XP, Source, Souls) respecting EXTRACT / INSERT mode ---

    public long getGatewayPoolStored(NetworkPoolType type) {
        if (!isNetworkAvailable() || getMode() != GatewayMode.EXTRACT || type == null) {
            return 0L;
        }
        return network.getPoolSummary(type).stored();
    }

    public long getGatewayPoolCapacity(NetworkPoolType type) {
        if (!isNetworkAvailable() || type == null) {
            return 0L;
        }
        ResourceNetwork.PoolSummary summary = network.getPoolSummary(type);
        if (getMode() == GatewayMode.INSERT) {
            return Math.max(0L, summary.capacity() - summary.stored());
        }
        return summary.capacity();
    }

    public long insertGatewayPool(NetworkPoolType type, long amount) {
        if (!isNetworkAvailable() || getMode() != GatewayMode.INSERT || type == null || amount <= 0L) {
            return 0L;
        }
        return network.insertPool(type, amount);
    }

    public long extractGatewayPool(NetworkPoolType type, long amount) {
        if (!isNetworkAvailable() || getMode() != GatewayMode.EXTRACT || type == null || amount <= 0L) {
            return 0L;
        }
        return network.extractPool(type, amount);
    }

    public void onModeChanged() {
        setChanged();
        if (network != null) {
            network.invalidateGatewayCache();
        }
    }

    public GatewayMode setMode(GatewayMode nextMode) {
        if (level == null || level.isClientSide() || nextMode == null) {
            return getMode();
        }
        BlockState state = getBlockState();
        if (state.hasProperty(NetworkGatewayBlock.MODE) && state.getValue(NetworkGatewayBlock.MODE) != nextMode) {
            level.setBlock(
                    worldPosition,
                    state.setValue(NetworkGatewayBlock.MODE, nextMode),
                    net.minecraft.world.level.block.Block.UPDATE_ALL);
            onModeChanged();
        }
        return getMode();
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

    private final class GatewayFluidHandler implements ResourceHandler<FluidResource> {
        @Override
        public int size() {
            if (!isNetworkAvailable()) {
                return 0;
            }
            if (getMode() == GatewayMode.INSERT) {
                return 1;
            }
            return network.getAllStoredFluids().size();
        }

        @Override
        public FluidResource getResource(int slot) {
            if (!isNetworkAvailable() || getMode() != GatewayMode.EXTRACT) {
                return FluidResource.EMPTY;
            }
            List<ResourceNetwork.FluidEntry> fluids = network.getAllStoredFluids();
            if (slot < 0 || slot >= fluids.size()) {
                return FluidResource.EMPTY;
            }
            ResourceNetwork.FluidEntry entry = fluids.get(slot);
            long remaining = entry.amount() - transactionFluidExtracted.getOrDefault(entry.resource(), 0L);
            return remaining > 0L ? entry.resource() : FluidResource.EMPTY;
        }

        @Override
        public long getAmountAsLong(int slot) {
            if (!isNetworkAvailable() || getMode() != GatewayMode.EXTRACT) {
                return 0L;
            }
            List<ResourceNetwork.FluidEntry> fluids = network.getAllStoredFluids();
            if (slot < 0 || slot >= fluids.size()) {
                return 0L;
            }
            ResourceNetwork.FluidEntry entry = fluids.get(slot);
            long remaining = entry.amount() - transactionFluidExtracted.getOrDefault(entry.resource(), 0L);
            return Math.max(0L, remaining);
        }

        @Override
        public long getCapacityAsLong(int slot, FluidResource resource) {
            if (!isNetworkAvailable()) {
                return 0L;
            }
            if (getMode() == GatewayMode.INSERT) {
                return slot == 0 ? INSERT_VIRTUAL_CAPACITY : 0L;
            }
            List<ResourceNetwork.FluidEntry> fluids = network.getAllStoredFluids();
            if (slot < 0 || slot >= fluids.size()) {
                return 0L;
            }
            ResourceNetwork.FluidEntry entry = fluids.get(slot);
            if (resource != null && !resource.isEmpty() && !entry.resource().equals(resource)) {
                return 0L;
            }
            return entry.amount();
        }

        @Override
        public boolean isValid(int slot, FluidResource resource) {
            return isNetworkAvailable()
                    && getMode() == GatewayMode.INSERT
                    && slot == 0
                    && resource != null
                    && !resource.isEmpty();
        }

        @Override
        public int insert(int slot, FluidResource resource, int amount, TransactionContext transaction) {
            if (!isValid(slot, resource) || amount <= 0) {
                return 0;
            }
            return network.insertFluid(resource, amount, transaction);
        }

        @Override
        public int extract(int slot, FluidResource resource, int amount, TransactionContext transaction) {
            if (!isNetworkAvailable()
                    || getMode() != GatewayMode.EXTRACT
                    || resource == null
                    || resource.isEmpty()
                    || amount <= 0) {
                return 0;
            }
            List<ResourceNetwork.FluidEntry> fluids = network.getAllStoredFluids();
            if (slot < 0 || slot >= fluids.size()) {
                return 0;
            }
            ResourceNetwork.FluidEntry entry = fluids.get(slot);
            if (!entry.resource().equals(resource)) {
                return 0;
            }
            long available = entry.amount() - transactionFluidExtracted.getOrDefault(resource, 0L);
            if (available <= 0L) {
                return 0;
            }
            int capped = (int) Math.min(amount, available);
            int extracted = network.extractFluid(resource, capped, transaction);
            if (extracted > 0) {
                fluidExtractionJournal.updateSnapshots(transaction);
                transactionFluidExtracted.merge(resource, (long) extracted, Long::sum);
            }
            return extracted;
        }
    }

    private final class GatewayEnergyHandler implements EnergyHandler {
        @Override
        public long getAmountAsLong() {
            if (!isNetworkAvailable() || getMode() != GatewayMode.EXTRACT) {
                return 0L;
            }
            long stored = network.getPoolSummary(NetworkPoolType.ENERGY).stored();
            return Math.max(0L, stored - pendingEnergyExtract);
        }

        @Override
        public long getCapacityAsLong() {
            if (!isNetworkAvailable()) {
                return 0L;
            }
            ResourceNetwork.PoolSummary summary = network.getPoolSummary(NetworkPoolType.ENERGY);
            if (getMode() == GatewayMode.INSERT) {
                return Math.max(0L, summary.capacity() - summary.stored() - pendingEnergyInsert);
            }
            return summary.capacity();
        }

        @Override
        public int insert(int amount, TransactionContext transaction) {
            if (!isNetworkAvailable() || getMode() != GatewayMode.INSERT || amount <= 0) {
                return 0;
            }
            ResourceNetwork.PoolSummary summary = network.getPoolSummary(NetworkPoolType.ENERGY);
            long free = Math.max(0L, summary.capacity() - summary.stored() - pendingEnergyInsert);
            int accepted = (int) Math.min(amount, free);
            if (accepted > 0) {
                energyInsertJournal.updateSnapshots(transaction);
                pendingEnergyInsert += accepted;
            }
            return accepted;
        }

        @Override
        public int extract(int amount, TransactionContext transaction) {
            if (!isNetworkAvailable() || getMode() != GatewayMode.EXTRACT || amount <= 0) {
                return 0;
            }
            long available =
                    Math.max(0L, network.getPoolSummary(NetworkPoolType.ENERGY).stored() - pendingEnergyExtract);
            int taken = (int) Math.min(amount, available);
            if (taken > 0) {
                energyExtractJournal.updateSnapshots(transaction);
                pendingEnergyExtract += taken;
            }
            return taken;
        }
    }

    private final class GatewayChemicalHandler implements IChemicalStorageHandler {
        @Override
        public int size() {
            if (!isNetworkAvailable()) {
                return 0;
            }
            if (getMode() == GatewayMode.INSERT) {
                return 1;
            }
            return network.getAllStoredChemicals().size();
        }

        @Override
        public ChemicalResource getResource(int slot) {
            if (!isNetworkAvailable() || getMode() != GatewayMode.EXTRACT) {
                return ChemicalResource.EMPTY;
            }
            List<ResourceNetwork.ChemicalEntry> list = network.getAllStoredChemicals();
            return slot >= 0 && slot < list.size() ? list.get(slot).resource() : ChemicalResource.EMPTY;
        }

        @Override
        public long getAmount(int slot) {
            if (!isNetworkAvailable() || getMode() != GatewayMode.EXTRACT) {
                return 0L;
            }
            List<ResourceNetwork.ChemicalEntry> list = network.getAllStoredChemicals();
            return slot >= 0 && slot < list.size() ? list.get(slot).amount() : 0L;
        }

        @Override
        public long getCapacity(int slot, ChemicalResource resource) {
            if (!isNetworkAvailable()) {
                return 0L;
            }
            if (getMode() == GatewayMode.INSERT) {
                return slot == 0 ? INSERT_VIRTUAL_CAPACITY : 0L;
            }
            List<ResourceNetwork.ChemicalEntry> list = network.getAllStoredChemicals();
            return slot >= 0 && slot < list.size() ? list.get(slot).amount() : 0L;
        }

        @Override
        public boolean isValid(int slot, ChemicalResource resource) {
            if (!isNetworkAvailable() || resource == null || resource.isEmpty()) {
                return false;
            }
            return getMode() == GatewayMode.INSERT && slot == 0;
        }

        @Override
        public long insert(int slot, ChemicalResource resource, long amount, boolean simulate) {
            if (!isNetworkAvailable()
                    || getMode() != GatewayMode.INSERT
                    || slot != 0
                    || resource == null
                    || resource.isEmpty()
                    || amount <= 0L) {
                return 0L;
            }
            return network.insertChemical(resource, amount, simulate);
        }

        @Override
        public long extract(int slot, ChemicalResource resource, long amount, boolean simulate) {
            if (!isNetworkAvailable()
                    || getMode() != GatewayMode.EXTRACT
                    || resource == null
                    || resource.isEmpty()
                    || amount <= 0L) {
                return 0L;
            }
            List<ResourceNetwork.ChemicalEntry> list = network.getAllStoredChemicals();
            if (slot < 0 || slot >= list.size() || !list.get(slot).resource().equals(resource)) {
                return 0L;
            }
            return network.extractChemical(resource, Math.min(amount, list.get(slot).amount()), simulate);
        }
    }
}
