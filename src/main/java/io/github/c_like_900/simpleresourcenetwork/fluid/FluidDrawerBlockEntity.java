package io.github.c_like_900.simpleresourcenetwork.fluid;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.IFluidStorageNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jetbrains.annotations.Nullable;

/**
 * Single-fluid tank drawer (Резервуар). Capacity scales with connected controller development; downgrading or
 * disconnecting preserves stored fluid and permits extraction while blocking new insertions above capacity.
 */
public final class FluidDrawerBlockEntity extends BlockEntity implements IFluidStorageNode {
    public static final int BASE_CAPACITY_MB = 32_000;
    private static final int DEFAULT_PRIORITY = 100;
    private static final int CAPACITY_SYNC_INTERVAL_TICKS = 20;

    private FluidResource storedFluid = FluidResource.EMPTY;
    private int storedAmount;
    private boolean locked;
    private int displayCapacityMb = BASE_CAPACITY_MB;
    private int lastSyncedCapacityMb = -1;
    private int tickCount;
    private @Nullable ResourceNetwork network;

    private final SnapshotJournal<FluidDrawerData> journal =
            new SnapshotJournal<>() {
                @Override
                protected FluidDrawerData createSnapshot() {
                    return getDrawerData();
                }

                @Override
                protected void revertToSnapshot(FluidDrawerData previous) {
                    applyData(previous);
                }

                @Override
                protected void onRootCommit(FluidDrawerData previous) {
                    setChanged();
                    syncToClient();
                }
            };

    private final ResourceHandler<FluidResource> fluidHandler = new TankHandler();

    public FluidDrawerBlockEntity(BlockPos pos, BlockState state) {
        super(FluidFeature.DRAWER_BLOCK_ENTITY.get(), pos, state);
    }

    public FluidResource getStoredFluid() {
        return storedFluid;
    }

    public int getStoredAmount() {
        return storedAmount;
    }

    public boolean isLocked() {
        return locked;
    }

    public int getCapacityMb() {
        if (level != null && level.isClientSide()) {
            return displayCapacityMb;
        }
        ControllerBlockEntity controller = activeController();
        return controller == null
                ? BASE_CAPACITY_MB
                : Math.clamp(controller.getFluidDrawerCapacityMb(), BASE_CAPACITY_MB, FluidDrawerData.MAX_CAPACITY_MB);
    }

    private @Nullable ControllerBlockEntity activeController() {
        return network != null && network.isActive() ? network.getController() : null;
    }

    public boolean toggleLock() {
        if (!onServerThread()) {
            return false;
        }
        if (locked) {
            locked = false;
            if (storedAmount == 0) {
                storedFluid = FluidResource.EMPTY;
            }
            setChanged();
            syncToClient();
            return true;
        }
        if (!storedFluid.isEmpty()) {
            locked = true;
            setChanged();
            syncToClient();
            return true;
        }
        return false;
    }

    public FluidDrawerData getDrawerData() {
        if (storedFluid.isEmpty()) {
            return FluidDrawerData.EMPTY;
        }
        return new FluidDrawerData(storedFluid, storedAmount, locked);
    }

    private void applyData(FluidDrawerData data) {
        storedFluid = data.fluid();
        storedAmount = data.amount();
        locked = data.locked();
    }

    public void serverTick() {
        if (!onServerThread()) {
            return;
        }
        tickCount++;
        if (tickCount % CAPACITY_SYNC_INTERVAL_TICKS == 0) {
            int currentCapacity = getCapacityMb();
            if (currentCapacity != lastSyncedCapacityMb) {
                lastSyncedCapacityMb = currentCapacity;
                syncToClient();
            }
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
    public ResourceHandler<FluidResource> getFluidHandler() {
        return fluidHandler;
    }

    public ResourceHandler<FluidResource> getFluidHandler(@Nullable Direction side) {
        return fluidHandler;
    }

    @Override
    public int getFluidPriority() {
        return DEFAULT_PRIORITY;
    }

    private boolean onServerThread() {
        return level != null
                && !level.isClientSide()
                && level.getServer() != null
                && level.getServer().isSameThread()
                && !isRemoved()
                && level.getBlockEntity(worldPosition) == this;
    }

    private void syncToClient() {
        if (level != null && !level.isClientSide()) {
            lastSyncedCapacityMb = getCapacityMb();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("FluidDrawer", FluidDrawerData.CODEC, getDrawerData());
        output.putInt("DisplayCapacityMb", getCapacityMb());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        applyData(input.read("FluidDrawer", FluidDrawerData.CODEC).orElse(FluidDrawerData.EMPTY));
        displayCapacityMb =
                Math.clamp(
                        input.getIntOr("DisplayCapacityMb", BASE_CAPACITY_MB),
                        BASE_CAPACITY_MB,
                        FluidDrawerData.MAX_CAPACITY_MB);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        FluidDrawerData data = getDrawerData();
        if (!data.isEmpty()) {
            components.set(FluidFeature.DRAWER_DATA.get(), data);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        FluidDrawerData data = components.get(FluidFeature.DRAWER_DATA.get());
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

    private final class TankHandler implements ResourceHandler<FluidResource> {
        @Override
        public int size() {
            return 1;
        }

        @Override
        public FluidResource getResource(int slot) {
            return slot == 0 ? storedFluid : FluidResource.EMPTY;
        }

        @Override
        public long getAmountAsLong(int slot) {
            return slot == 0 ? storedAmount : 0L;
        }

        @Override
        public long getCapacityAsLong(int slot, FluidResource resource) {
            return slot == 0 ? getCapacityMb() : 0L;
        }

        @Override
        public boolean isValid(int slot, FluidResource resource) {
            if (slot != 0 || resource == null || resource.isEmpty()) {
                return false;
            }
            return storedFluid.isEmpty() || storedFluid.equals(resource);
        }

        @Override
        public int insert(int slot, FluidResource resource, int amount, TransactionContext transaction) {
            if (!onServerThread() || slot != 0 || amount <= 0 || !isValid(slot, resource)) {
                return 0;
            }
            int space = Math.max(0, getCapacityMb() - storedAmount);
            int accepted = Math.min(space, amount);
            if (accepted > 0) {
                journal.updateSnapshots(transaction);
                if (storedFluid.isEmpty()) {
                    storedFluid = resource;
                }
                storedAmount += accepted;
            }
            return accepted;
        }

        @Override
        public int extract(int slot, FluidResource resource, int amount, TransactionContext transaction) {
            if (!onServerThread() || slot != 0 || storedFluid.isEmpty() || storedAmount <= 0 || amount <= 0) {
                return 0;
            }
            if (resource != null && !resource.isEmpty() && !storedFluid.equals(resource)) {
                return 0;
            }
            int extracted = Math.min(storedAmount, amount);
            if (extracted > 0) {
                journal.updateSnapshots(transaction);
                storedAmount -= extracted;
                if (storedAmount == 0 && !locked) {
                    storedFluid = FluidResource.EMPTY;
                }
            }
            return extracted;
        }
    }
}
