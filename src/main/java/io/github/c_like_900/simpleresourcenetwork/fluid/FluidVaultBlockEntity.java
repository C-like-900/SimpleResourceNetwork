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
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Multi-cell fluid vault (Гидрохранилище). Physical fluid cells survive downgrades and controller disconnects; only
 * insertion obeys the current active slot and cell capacity limits.
 */
public final class FluidVaultBlockEntity extends BlockEntity implements IFluidStorageNode, MenuProvider {
    public static final int MAX_CELLS = FluidVaultData.MAX_CELLS;
    public static final int BASE_CELLS = 27;
    public static final int BASE_CELL_CAPACITY_MB = 16_000;
    private static final int PARAMETER_SYNC_INTERVAL = 20;

    private final FluidResource[] fluids = new FluidResource[MAX_CELLS];
    private final int[] amounts = new int[MAX_CELLS];
    private @Nullable ResourceNetwork network;
    private int displaySlots = BASE_CELLS;
    private int displayCapacityMb = BASE_CELL_CAPACITY_MB;
    private boolean displayNetwork;
    private int tickCount;
    private int revision;

    private final SnapshotJournal<FluidVaultData> journal =
            new SnapshotJournal<>() {
                @Override
                protected FluidVaultData createSnapshot() {
                    return getVaultData();
                }

                @Override
                protected void revertToSnapshot(FluidVaultData previous) {
                    applyData(previous);
                }

                @Override
                protected void onRootCommit(FluidVaultData previous) {
                    revision++;
                    setChanged();
                    syncToClient();
                }
            };

    private final ResourceHandler<FluidResource> fluidHandler = new CellHandler();

    public FluidVaultBlockEntity(BlockPos pos, BlockState state) {
        super(FluidFeature.VAULT_BLOCK_ENTITY.get(), pos, state);
        Arrays.fill(fluids, FluidResource.EMPTY);
    }

    public FluidResource getCellFluid(int slot) {
        return validSlot(slot) ? fluids[slot] : FluidResource.EMPTY;
    }

    public int getCellAmount(int slot) {
        return validSlot(slot) ? amounts[slot] : 0;
    }

    public int getRevision() {
        return revision;
    }

    public int getActiveSlots() {
        if (level != null && level.isClientSide()) {
            return displaySlots;
        }
        ControllerBlockEntity controller = activeController();
        return controller == null ? BASE_CELLS : Math.clamp(controller.getFluidVaultSlots(), BASE_CELLS, MAX_CELLS);
    }

    public int getCellCapacityMb() {
        if (level != null && level.isClientSide()) {
            return displayCapacityMb;
        }
        ControllerBlockEntity controller = activeController();
        return controller == null
                ? BASE_CELL_CAPACITY_MB
                : Math.clamp(
                        controller.getFluidVaultCellCapacityMb(),
                        BASE_CELL_CAPACITY_MB,
                        FluidVaultData.MAX_CELL_CAPACITY_MB);
    }

    public boolean hasActiveNetwork() {
        return level != null && level.isClientSide() ? displayNetwork : activeController() != null;
    }

    private @Nullable ControllerBlockEntity activeController() {
        return network != null && network.isActive() ? network.getController() : null;
    }

    public int getUsedCells() {
        int used = 0;
        for (int amount : amounts) {
            if (amount > 0) {
                used++;
            }
        }
        return used;
    }

    public long getTotalStoredMb() {
        long total = 0L;
        for (int amount : amounts) {
            total += amount;
        }
        return total;
    }

    public FluidVaultData getVaultData() {
        List<FluidVaultData.Cell> cells = new ArrayList<>();
        for (int slot = 0; slot < MAX_CELLS; slot++) {
            if (!fluids[slot].isEmpty() && amounts[slot] > 0) {
                cells.add(new FluidVaultData.Cell(slot, fluids[slot], amounts[slot]));
            }
        }
        return cells.isEmpty() ? FluidVaultData.EMPTY : new FluidVaultData(cells);
    }

    private void applyData(FluidVaultData data) {
        Arrays.fill(fluids, FluidResource.EMPTY);
        Arrays.fill(amounts, 0);
        for (FluidVaultData.Cell cell : data.cells()) {
            fluids[cell.slot()] = cell.fluid();
            amounts[cell.slot()] = cell.amount();
        }
    }

    public boolean canPlayerUse(Player player) {
        return !isRemoved()
                && level != null
                && level == player.level()
                && level.isLoaded(worldPosition)
                && level.getBlockEntity(worldPosition) == this
                && getBlockState().is(FluidFeature.VAULT_BLOCK.get())
                && player.distanceToSqr(
                                worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5)
                        <= 64;
    }

    public void serverTick() {
        if (!onServerThread()) {
            return;
        }
        tickCount++;
        if (tickCount % PARAMETER_SYNC_INTERVAL == 0) {
            int slots = getActiveSlots();
            int cap = getCellCapacityMb();
            boolean net = hasActiveNetwork();
            if (slots != displaySlots || cap != displayCapacityMb || net != displayNetwork) {
                displaySlots = slots;
                displayCapacityMb = cap;
                displayNetwork = net;
                revision++;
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

    public ResourceHandler<FluidResource> getSingleCellHandler(int slot) {
        return new SingleCellView(slot);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.fluid_vault");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new FluidVaultMenu(id, inventory, this);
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
            displaySlots = getActiveSlots();
            displayCapacityMb = getCellCapacityMb();
            displayNetwork = hasActiveNetwork();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("FluidVault", FluidVaultData.CODEC, getVaultData());
        output.putInt("DisplaySlots", getActiveSlots());
        output.putInt("DisplayCapacityMb", getCellCapacityMb());
        output.putBoolean("DisplayNetwork", hasActiveNetwork());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        applyData(input.read("FluidVault", FluidVaultData.CODEC).orElse(FluidVaultData.EMPTY));
        displaySlots = Math.clamp(input.getIntOr("DisplaySlots", BASE_CELLS), BASE_CELLS, MAX_CELLS);
        displayCapacityMb =
                Math.clamp(
                        input.getIntOr("DisplayCapacityMb", BASE_CELL_CAPACITY_MB),
                        BASE_CELL_CAPACITY_MB,
                        FluidVaultData.MAX_CELL_CAPACITY_MB);
        displayNetwork = input.getBooleanOr("DisplayNetwork", false);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        FluidVaultData data = getVaultData();
        if (!data.cells().isEmpty()) {
            components.set(FluidFeature.VAULT_DATA.get(), data);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        FluidVaultData data = components.get(FluidFeature.VAULT_DATA.get());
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

    private final class CellHandler implements ResourceHandler<FluidResource> {
        @Override
        public int size() {
            return MAX_CELLS;
        }

        @Override
        public FluidResource getResource(int slot) {
            return getCellFluid(slot);
        }

        @Override
        public long getAmountAsLong(int slot) {
            return getCellAmount(slot);
        }

        @Override
        public long getCapacityAsLong(int slot, FluidResource resource) {
            return validSlot(slot) && slot < getActiveSlots() ? getCellCapacityMb() : 0L;
        }

        @Override
        public boolean isValid(int slot, FluidResource resource) {
            return validSlot(slot)
                    && slot < getActiveSlots()
                    && resource != null
                    && !resource.isEmpty()
                    && (amounts[slot] == 0 || fluids[slot].equals(resource));
        }

        @Override
        public int insert(int slot, FluidResource resource, int amount, TransactionContext transaction) {
            if (!onServerThread() || amount <= 0 || !isValid(slot, resource)) {
                return 0;
            }
            int accepted = Math.min(amount, Math.max(0, getCellCapacityMb() - amounts[slot]));
            if (accepted > 0) {
                journal.updateSnapshots(transaction);
                fluids[slot] = resource;
                amounts[slot] += accepted;
            }
            return accepted;
        }

        @Override
        public int extract(int slot, FluidResource resource, int amount, TransactionContext transaction) {
            if (!onServerThread()
                    || !validSlot(slot)
                    || amount <= 0
                    || resource == null
                    || resource.isEmpty()
                    || !fluids[slot].equals(resource)) {
                return 0;
            }
            int extracted = Math.min(amount, amounts[slot]);
            if (extracted > 0) {
                journal.updateSnapshots(transaction);
                amounts[slot] -= extracted;
                if (amounts[slot] == 0) {
                    fluids[slot] = FluidResource.EMPTY;
                }
            }
            return extracted;
        }
    }

    private final class SingleCellView implements ResourceHandler<FluidResource> {
        private final int targetSlot;

        private SingleCellView(int targetSlot) {
            this.targetSlot = targetSlot;
        }

        @Override
        public int size() {
            return validSlot(targetSlot) ? 1 : 0;
        }

        @Override
        public FluidResource getResource(int slot) {
            return slot == 0 ? fluidHandler.getResource(targetSlot) : FluidResource.EMPTY;
        }

        @Override
        public long getAmountAsLong(int slot) {
            return slot == 0 ? fluidHandler.getAmountAsLong(targetSlot) : 0L;
        }

        @Override
        public long getCapacityAsLong(int slot, FluidResource resource) {
            return slot == 0 ? fluidHandler.getCapacityAsLong(targetSlot, resource) : 0L;
        }

        @Override
        public boolean isValid(int slot, FluidResource resource) {
            return slot == 0 && fluidHandler.isValid(targetSlot, resource);
        }

        @Override
        public int insert(int slot, FluidResource resource, int amount, TransactionContext transaction) {
            return slot == 0 ? fluidHandler.insert(targetSlot, resource, amount, transaction) : 0;
        }

        @Override
        public int extract(int slot, FluidResource resource, int amount, TransactionContext transaction) {
            return slot == 0 ? fluidHandler.extract(targetSlot, resource, amount, transaction) : 0;
        }
    }
}
