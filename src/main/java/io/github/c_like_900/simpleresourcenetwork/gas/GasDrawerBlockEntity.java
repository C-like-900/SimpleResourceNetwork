package io.github.c_like_900.simpleresourcenetwork.gas;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.IChemicalStorageNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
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

import org.jetbrains.annotations.Nullable;

/**
 * Single-gas pressurized cylinder drawer (Газобаллон). Capacity scales with connected controller development;
 * disconnecting preserves stored gas and allows extraction while blocking new insertions above current capacity.
 */
public final class GasDrawerBlockEntity extends BlockEntity implements IChemicalStorageNode {
    public static final long BASE_CAPACITY_MB = 64_000L;
    private static final int DEFAULT_PRIORITY = 100;
    private static final int CAPACITY_SYNC_INTERVAL_TICKS = 20;

    private ChemicalResource storedChemical = ChemicalResource.EMPTY;
    private long storedAmount;
    private boolean locked;
    private long displayCapacityMb = BASE_CAPACITY_MB;
    private long lastSyncedCapacityMb = -1L;
    private int tickCount;
    private @Nullable ResourceNetwork network;

    private final IChemicalStorageHandler chemicalHandler = new CylinderHandler();

    public GasDrawerBlockEntity(BlockPos pos, BlockState state) {
        super(GasFeature.DRAWER_BLOCK_ENTITY.get(), pos, state);
    }

    public ChemicalResource getStoredChemical() {
        return storedChemical;
    }

    public long getStoredAmount() {
        return storedAmount;
    }

    public boolean isLocked() {
        return locked;
    }

    public long getCapacityMb() {
        if (level != null && level.isClientSide()) {
            return displayCapacityMb;
        }
        ControllerBlockEntity controller = activeController();
        return controller == null
                ? BASE_CAPACITY_MB
                : Math.clamp(controller.getGasDrawerCapacityMb(), BASE_CAPACITY_MB, GasDrawerData.MAX_CAPACITY_MB);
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
            if (storedAmount == 0L) {
                storedChemical = ChemicalResource.EMPTY;
            }
            setChanged();
            syncToClient();
            return true;
        }
        if (!storedChemical.isEmpty()) {
            locked = true;
            setChanged();
            syncToClient();
            return true;
        }
        return false;
    }

    public GasDrawerData getDrawerData() {
        if (storedChemical.isEmpty()) {
            return GasDrawerData.EMPTY;
        }
        return new GasDrawerData(storedChemical, storedAmount, locked);
    }

    private void applyData(GasDrawerData data) {
        storedChemical = data.chemical();
        storedAmount = data.amount();
        locked = data.locked();
    }

    public void serverTick() {
        if (!onServerThread()) {
            return;
        }
        tickCount++;
        if (tickCount % CAPACITY_SYNC_INTERVAL_TICKS == 0) {
            long currentCapacity = getCapacityMb();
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
    public IChemicalStorageHandler getChemicalHandler() {
        return chemicalHandler;
    }

    @Override
    public int getChemicalPriority() {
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
        output.store("GasDrawer", GasDrawerData.CODEC, getDrawerData());
        output.putLong("DisplayCapacityMb", getCapacityMb());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        applyData(input.read("GasDrawer", GasDrawerData.CODEC).orElse(GasDrawerData.EMPTY));
        displayCapacityMb =
                Math.clamp(
                        input.getLongOr("DisplayCapacityMb", BASE_CAPACITY_MB),
                        BASE_CAPACITY_MB,
                        GasDrawerData.MAX_CAPACITY_MB);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        GasDrawerData data = getDrawerData();
        if (!data.isEmpty()) {
            components.set(GasFeature.DRAWER_DATA.get(), data);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        GasDrawerData data = components.get(GasFeature.DRAWER_DATA.get());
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

    private final class CylinderHandler implements IChemicalStorageHandler {
        @Override
        public int size() {
            return 1;
        }

        @Override
        public ChemicalResource getResource(int slot) {
            return slot == 0 ? storedChemical : ChemicalResource.EMPTY;
        }

        @Override
        public long getAmount(int slot) {
            return slot == 0 ? storedAmount : 0L;
        }

        @Override
        public long getCapacity(int slot, ChemicalResource resource) {
            return slot == 0 ? getCapacityMb() : 0L;
        }

        @Override
        public boolean isValid(int slot, ChemicalResource resource) {
            if (slot != 0 || resource == null || resource.isEmpty()) {
                return false;
            }
            return storedChemical.isEmpty() || storedChemical.equals(resource);
        }

        @Override
        public long insert(int slot, ChemicalResource resource, long amount, boolean simulate) {
            if (!onServerThread() || slot != 0 || amount <= 0L || !isValid(slot, resource)) {
                return 0L;
            }
            long space = Math.max(0L, getCapacityMb() - storedAmount);
            long accepted = Math.min(space, amount);
            if (accepted > 0L && !simulate) {
                if (storedChemical.isEmpty()) {
                    storedChemical = resource;
                }
                storedAmount += accepted;
                setChanged();
                syncToClient();
            }
            return accepted;
        }

        @Override
        public long extract(int slot, ChemicalResource resource, long amount, boolean simulate) {
            if (!onServerThread() || slot != 0 || storedChemical.isEmpty() || storedAmount <= 0L || amount <= 0L) {
                return 0L;
            }
            if (resource != null && !resource.isEmpty() && !storedChemical.equals(resource)) {
                return 0L;
            }
            long extracted = Math.min(storedAmount, amount);
            if (extracted > 0L && !simulate) {
                storedAmount -= extracted;
                if (storedAmount == 0L && !locked) {
                    storedChemical = ChemicalResource.EMPTY;
                }
                setChanged();
                syncToClient();
            }
            return extracted;
        }
    }
}
