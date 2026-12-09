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

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Multi-cell gas vault (Газохранилище). Physical gas cells survive downgrades and controller disconnects; only
 * insertion obeys the current active slot count and cell capacity limits.
 */
public final class GasVaultBlockEntity extends BlockEntity implements IChemicalStorageNode, MenuProvider {
    public static final int MAX_CELLS = GasVaultData.MAX_CELLS;
    public static final int BASE_CELLS = 27;
    public static final long BASE_CELL_CAPACITY_MB = 32_000L;
    private static final int PARAMETER_SYNC_INTERVAL = 20;

    private final ChemicalResource[] chemicals = new ChemicalResource[MAX_CELLS];
    private final long[] amounts = new long[MAX_CELLS];
    private @Nullable ResourceNetwork network;
    private int displaySlots = BASE_CELLS;
    private long displayCapacityMb = BASE_CELL_CAPACITY_MB;
    private boolean displayNetwork;
    private int tickCount;
    private int revision;

    private final IChemicalStorageHandler chemicalHandler = new CellHandler();

    public GasVaultBlockEntity(BlockPos pos, BlockState state) {
        super(GasFeature.VAULT_BLOCK_ENTITY.get(), pos, state);
        Arrays.fill(chemicals, ChemicalResource.EMPTY);
    }

    public ChemicalResource getCellChemical(int slot) {
        return validSlot(slot) ? chemicals[slot] : ChemicalResource.EMPTY;
    }

    public long getCellAmount(int slot) {
        return validSlot(slot) ? amounts[slot] : 0L;
    }

    public int getRevision() {
        return revision;
    }

    public int getActiveSlots() {
        if (level != null && level.isClientSide()) {
            return displaySlots;
        }
        ControllerBlockEntity controller = activeController();
        return controller == null ? BASE_CELLS : Math.clamp(controller.getGasVaultSlots(), BASE_CELLS, MAX_CELLS);
    }

    public long getCellCapacityMb() {
        if (level != null && level.isClientSide()) {
            return displayCapacityMb;
        }
        ControllerBlockEntity controller = activeController();
        return controller == null
                ? BASE_CELL_CAPACITY_MB
                : Math.clamp(
                        controller.getGasVaultCellCapacityMb(),
                        BASE_CELL_CAPACITY_MB,
                        GasVaultData.MAX_CELL_CAPACITY_MB);
    }

    public boolean hasActiveNetwork() {
        return level != null && level.isClientSide() ? displayNetwork : activeController() != null;
    }

    private @Nullable ControllerBlockEntity activeController() {
        return network != null && network.isActive() ? network.getController() : null;
    }

    public int getUsedCells() {
        int used = 0;
        for (long amount : amounts) {
            if (amount > 0L) {
                used++;
            }
        }
        return used;
    }

    public long getTotalStoredMb() {
        long total = 0L;
        for (long amount : amounts) {
            if (amount > 0L) {
                total = Long.MAX_VALUE - total < amount ? Long.MAX_VALUE : total + amount;
            }
        }
        return total;
    }

    public GasVaultData getVaultData() {
        List<GasVaultData.Cell> cells = new ArrayList<>();
        for (int slot = 0; slot < MAX_CELLS; slot++) {
            if (!chemicals[slot].isEmpty() && amounts[slot] > 0L) {
                cells.add(new GasVaultData.Cell(slot, chemicals[slot], amounts[slot]));
            }
        }
        return cells.isEmpty() ? GasVaultData.EMPTY : new GasVaultData(cells);
    }

    private void applyData(GasVaultData data) {
        Arrays.fill(chemicals, ChemicalResource.EMPTY);
        Arrays.fill(amounts, 0L);
        for (GasVaultData.Cell cell : data.cells()) {
            chemicals[cell.slot()] = cell.chemical();
            amounts[cell.slot()] = cell.amount();
        }
    }

    public boolean canPlayerUse(Player player) {
        return !isRemoved()
                && level != null
                && level == player.level()
                && level.isLoaded(worldPosition)
                && level.getBlockEntity(worldPosition) == this
                && getBlockState().is(GasFeature.VAULT_BLOCK.get())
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
            long cap = getCellCapacityMb();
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
    public IChemicalStorageHandler getChemicalHandler() {
        return chemicalHandler;
    }

    public IChemicalStorageHandler getSingleCellHandler(int slot) {
        return new SingleCellView(slot);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.gas_vault");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new GasVaultMenu(id, inventory, this);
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
        output.store("GasVault", GasVaultData.CODEC, getVaultData());
        output.putInt("DisplaySlots", getActiveSlots());
        output.putLong("DisplayCapacityMb", getCellCapacityMb());
        output.putBoolean("DisplayNetwork", hasActiveNetwork());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        applyData(input.read("GasVault", GasVaultData.CODEC).orElse(GasVaultData.EMPTY));
        displaySlots = Math.clamp(input.getIntOr("DisplaySlots", BASE_CELLS), BASE_CELLS, MAX_CELLS);
        displayCapacityMb =
                Math.clamp(
                        input.getLongOr("DisplayCapacityMb", BASE_CELL_CAPACITY_MB),
                        BASE_CELL_CAPACITY_MB,
                        GasVaultData.MAX_CELL_CAPACITY_MB);
        displayNetwork = input.getBooleanOr("DisplayNetwork", false);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        GasVaultData data = getVaultData();
        if (!data.cells().isEmpty()) {
            components.set(GasFeature.VAULT_DATA.get(), data);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        GasVaultData data = components.get(GasFeature.VAULT_DATA.get());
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

    private final class CellHandler implements IChemicalStorageHandler {
        @Override
        public int size() {
            return MAX_CELLS;
        }

        @Override
        public ChemicalResource getResource(int slot) {
            return getCellChemical(slot);
        }

        @Override
        public long getAmount(int slot) {
            return getCellAmount(slot);
        }

        @Override
        public long getCapacity(int slot, ChemicalResource resource) {
            return validSlot(slot) && slot < getActiveSlots() ? getCellCapacityMb() : 0L;
        }

        @Override
        public boolean isValid(int slot, ChemicalResource resource) {
            return validSlot(slot)
                    && slot < getActiveSlots()
                    && resource != null
                    && !resource.isEmpty()
                    && (amounts[slot] == 0L || chemicals[slot].equals(resource));
        }

        @Override
        public long insert(int slot, ChemicalResource resource, long amount, boolean simulate) {
            if (!onServerThread() || amount <= 0L || !isValid(slot, resource)) {
                return 0L;
            }
            long accepted = Math.min(amount, Math.max(0L, getCellCapacityMb() - amounts[slot]));
            if (accepted > 0L && !simulate) {
                chemicals[slot] = resource;
                amounts[slot] += accepted;
                revision++;
                setChanged();
                syncToClient();
            }
            return accepted;
        }

        @Override
        public long extract(int slot, ChemicalResource resource, long amount, boolean simulate) {
            if (!onServerThread() || !validSlot(slot) || amount <= 0L || amounts[slot] <= 0L) {
                return 0L;
            }
            if (chemicals[slot].isEmpty()) {
                return 0L;
            }
            if (resource != null && !resource.isEmpty() && !chemicals[slot].equals(resource)) {
                return 0L;
            }
            long extracted = Math.min(amount, amounts[slot]);
            if (extracted > 0L && !simulate) {
                amounts[slot] -= extracted;
                if (amounts[slot] == 0L) {
                    chemicals[slot] = ChemicalResource.EMPTY;
                }
                revision++;
                setChanged();
                syncToClient();
            }
            return extracted;
        }
    }

    private final class SingleCellView implements IChemicalStorageHandler {
        private final int targetSlot;

        private SingleCellView(int targetSlot) {
            this.targetSlot = targetSlot;
        }

        @Override
        public int size() {
            return validSlot(targetSlot) ? 1 : 0;
        }

        @Override
        public ChemicalResource getResource(int slot) {
            return slot == 0 ? chemicalHandler.getResource(targetSlot) : ChemicalResource.EMPTY;
        }

        @Override
        public long getAmount(int slot) {
            return slot == 0 ? chemicalHandler.getAmount(targetSlot) : 0L;
        }

        @Override
        public long getCapacity(int slot, ChemicalResource resource) {
            return slot == 0 ? chemicalHandler.getCapacity(targetSlot, resource) : 0L;
        }

        @Override
        public boolean isValid(int slot, ChemicalResource resource) {
            return slot == 0 && chemicalHandler.isValid(targetSlot, resource);
        }

        @Override
        public long insert(int slot, ChemicalResource resource, long amount, boolean simulate) {
            return slot == 0 ? chemicalHandler.insert(targetSlot, resource, amount, simulate) : 0L;
        }

        @Override
        public long extract(int slot, ChemicalResource resource, long amount, boolean simulate) {
            return slot == 0 ? chemicalHandler.extract(targetSlot, resource, amount, simulate) : 0L;
        }
    }
}
