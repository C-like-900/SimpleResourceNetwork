package io.github.c_like_900.simpleresourcenetwork.energycell;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkPoolNode;
import io.github.c_like_900.simpleresourcenetwork.network.LoadedRedstoneSignal;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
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
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * High-capacity FE battery block (Энергоячейка) with per-side I/O policy, item charge/discharge slots, live net-flow
 * telemetry, and controller-scaled capacity and transfer rate.
 */
public final class EnergyCellBlockEntity extends BlockEntity implements INetworkPoolNode, MenuProvider {
    public static final long BASE_CAPACITY = 1_000_000L;
    public static final int BASE_TRANSFER = 4_000;
    public static final int CHARGE_SLOT = 0;
    public static final int DISCHARGE_SLOT = 1;
    public static final int INVENTORY_SIZE = 2;
    private static final int RATE_WINDOW_TICKS = 10;

    private long storedEnergy;
    private final EnergySideMode[] sideModes = new EnergySideMode[EnergyCellData.SIDE_COUNT];
    private int redstoneMode = EnergyCellData.REDSTONE_IGNORE;
    private @Nullable ResourceNetwork network;

    private long previousTickEnergy;
    private long rateAccumulator;
    private int rateSampleTicks;
    private long netRatePerTick;
    private int revision;

    private final SimpleContainer inventory =
            new SimpleContainer(INVENTORY_SIZE) {
                @Override
                public void setChanged() {
                    super.setChanged();
                    EnergyCellBlockEntity.this.setChanged();
                    revision++;
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }
            };

    private final SnapshotJournal<Long> energyJournal =
            new SnapshotJournal<>() {
                @Override
                protected Long createSnapshot() {
                    return storedEnergy;
                }

                @Override
                protected void revertToSnapshot(Long previous) {
                    storedEnergy = previous;
                }

                @Override
                protected void onRootCommit(Long previous) {
                    if (storedEnergy != previous) {
                        revision++;
                        setChanged();
                    }
                }
            };

    private final EnergyHandler internalHandler = new SidedEnergyHandler(null);
    private final EnergyHandler[] sidedHandlers = new EnergyHandler[Direction.values().length];

    public EnergyCellBlockEntity(BlockPos pos, BlockState state) {
        super(EnergyCellFeature.BLOCK_ENTITY.get(), pos, state);
        Arrays.fill(sideModes, EnergySideMode.BOTH);
        for (Direction direction : Direction.values()) {
            sidedHandlers[direction.ordinal()] = new SidedEnergyHandler(direction);
        }
    }

    public Container getInventory() {
        return inventory;
    }

    public long getStoredEnergy() {
        return storedEnergy;
    }

    public long getCapacity() {
        ControllerBlockEntity controller = activeController();
        return controller == null
                ? BASE_CAPACITY
                : Math.clamp(controller.getEnergyCellCapacity(), BASE_CAPACITY, EnergyCellData.MAX_ENERGY);
    }

    public int getMaxTransfer() {
        ControllerBlockEntity controller = activeController();
        return controller == null ? BASE_TRANSFER : Math.max(BASE_TRANSFER, controller.getEnergyCellTransfer());
    }

    public EnergySideMode getSideMode(Direction side) {
        return side == null ? EnergySideMode.BOTH : sideModes[side.ordinal()];
    }

    public List<Integer> getSideModeIds() {
        List<Integer> ids = new ArrayList<>(EnergyCellData.SIDE_COUNT);
        for (EnergySideMode mode : sideModes) {
            ids.add(mode.ordinal());
        }
        return ids;
    }

    public int getRedstoneMode() {
        return redstoneMode;
    }

    public long getNetRatePerTick() {
        return netRatePerTick;
    }

    public int getRevision() {
        return revision;
    }

    public boolean hasActiveNetwork() {
        return activeController() != null;
    }

    private @Nullable ControllerBlockEntity activeController() {
        return network != null && network.isActive() ? network.getController() : null;
    }

    public void cycleSideMode(Direction side) {
        if (!onServerThread() || side == null) {
            return;
        }
        sideModes[side.ordinal()] = sideModes[side.ordinal()].next();
        revision++;
        setChanged();
        syncToClient();
    }

    public void cycleRedstoneMode() {
        if (!onServerThread()) {
            return;
        }
        redstoneMode = (redstoneMode + 1) % 3;
        revision++;
        setChanged();
        syncToClient();
    }

    public EnergyCellData getCellData() {
        return new EnergyCellData(storedEnergy, getSideModeIds(), redstoneMode);
    }

    private void applyData(EnergyCellData data) {
        storedEnergy = data.energy();
        for (int i = 0; i < EnergyCellData.SIDE_COUNT; i++) {
            sideModes[i] = EnergySideMode.byId(data.sideModes().get(i));
        }
        redstoneMode = data.redstoneMode();
        previousTickEnergy = storedEnergy;
    }

    public boolean canPlayerUse(Player player) {
        return !isRemoved()
                && level != null
                && level == player.level()
                && level.isLoaded(worldPosition)
                && level.getBlockEntity(worldPosition) == this
                && getBlockState().is(EnergyCellFeature.BLOCK.get())
                && player.distanceToSqr(
                                worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5)
                        <= 64;
    }

    public void serverTick() {
        if (!onServerThread()) {
            return;
        }
        boolean activeByRedstone = isRedstoneActive();
        if (activeByRedstone) {
            processItemSlots();
            pushEnergyToOutputSides();
        }

        // Track smoothed net FE/t across a short rolling window for live GUI and monitor telemetry.
        rateAccumulator += storedEnergy - previousTickEnergy;
        previousTickEnergy = storedEnergy;
        rateSampleTicks++;
        if (rateSampleTicks >= RATE_WINDOW_TICKS) {
            long sampled = rateAccumulator / rateSampleTicks;
            if (sampled != netRatePerTick) {
                netRatePerTick = sampled;
                revision++;
            }
            rateAccumulator = 0L;
            rateSampleTicks = 0;
        }

        updateVisualFillLevel();
    }

    private boolean isRedstoneActive() {
        if (redstoneMode == EnergyCellData.REDSTONE_IGNORE) {
            return true;
        }
        var powered = LoadedRedstoneSignal.sample(level, worldPosition);
        if (powered.isEmpty()) {
            return false;
        }
        return redstoneMode == EnergyCellData.REDSTONE_HIGH ? powered.get() : !powered.get();
    }

    private void processItemSlots() {
        int transfer = getMaxTransfer();
        var wrapper = VanillaContainerWrapper.of(inventory);
        // Slot 0: Charge item from battery
        if (storedEnergy > 0L && !inventory.getItem(CHARGE_SLOT).isEmpty()) {
            EnergyHandler target =
                    ItemAccess.forHandlerIndex(wrapper, CHARGE_SLOT).getCapability(Capabilities.Energy.ITEM);
            if (target != null) {
                int budget = (int) Math.min(transfer, storedEnergy);
                try (Transaction tx = Transaction.openRoot()) {
                    int moved = target.insert(budget, tx);
                    if (moved > 0 && internalHandler.extract(moved, tx) == moved) {
                        tx.commit();
                    }
                }
            }
        }
        // Slot 1: Discharge item into battery
        long space = Math.max(0L, getCapacity() - storedEnergy);
        if (space > 0L && !inventory.getItem(DISCHARGE_SLOT).isEmpty()) {
            EnergyHandler source =
                    ItemAccess.forHandlerIndex(wrapper, DISCHARGE_SLOT).getCapability(Capabilities.Energy.ITEM);
            if (source != null) {
                int budget = (int) Math.min(transfer, space);
                try (Transaction tx = Transaction.openRoot()) {
                    int pulled = source.extract(budget, tx);
                    if (pulled > 0 && internalHandler.insert(pulled, tx) == pulled) {
                        tx.commit();
                    }
                }
            }
        }
    }

    private void pushEnergyToOutputSides() {
        if (storedEnergy <= 0L) {
            return;
        }
        int remainingBudget = (int) Math.min(getMaxTransfer(), storedEnergy);
        for (Direction side : Direction.values()) {
            if (remainingBudget <= 0) {
                break;
            }
            if (sideModes[side.ordinal()] != EnergySideMode.OUTPUT) {
                continue;
            }
            BlockPos neighborPos = worldPosition.relative(side);
            if (!level.isLoaded(neighborPos)) {
                continue;
            }
            EnergyHandler neighbor = level.getCapability(Capabilities.Energy.BLOCK, neighborPos, side.getOpposite());
            if (neighbor == null) {
                continue;
            }
            try (Transaction tx = Transaction.openRoot()) {
                int accepted = neighbor.insert(remainingBudget, tx);
                if (accepted > 0 && internalHandler.extract(accepted, tx) == accepted) {
                    tx.commit();
                    remainingBudget -= accepted;
                }
            } catch (RuntimeException ignored) {
                // Skip misbehaving third-party energy handlers cleanly.
            }
        }
    }

    private void updateVisualFillLevel() {
        int levelBucket = computeFillLevel(storedEnergy, getCapacity());
        BlockState current = getBlockState();
        if (current.hasProperty(EnergyCellBlock.FILL_LEVEL)
                && current.getValue(EnergyCellBlock.FILL_LEVEL) != levelBucket) {
            level.setBlock(worldPosition, current.setValue(EnergyCellBlock.FILL_LEVEL, levelBucket), Block.UPDATE_ALL);
        }
    }

    public static int computeFillLevel(long energy, long capacity) {
        if (energy <= 0L || capacity <= 0L) {
            return 0;
        }
        if (energy >= capacity) {
            return 6;
        }
        return Math.clamp((int) Math.ceil(6.0 * energy / capacity), 1, 6);
    }

    public EnergyHandler getEnergyHandler(@Nullable Direction side) {
        return side == null ? internalHandler : sidedHandlers[side.ordinal()];
    }

    @Override
    public void onLoad() {
        super.onLoad();
        previousTickEnergy = storedEnergy;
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
    public NetworkPoolType getPoolType() {
        return NetworkPoolType.ENERGY;
    }

    @Override
    public long getPoolStored() {
        return storedEnergy;
    }

    @Override
    public long getPoolCapacity() {
        return getCapacity();
    }

    @Override
    public long getPoolNetRatePerTick() {
        return netRatePerTick;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.energy_cell");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new EnergyCellMenu(id, playerInventory, this);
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
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("EnergyCell", EnergyCellData.CODEC, getCellData());
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty()) {
                output.store("Slot_" + i, ItemStack.CODEC, stack);
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        applyData(input.read("EnergyCell", EnergyCellData.CODEC).orElse(EnergyCellData.EMPTY));
        inventory.clearContent();
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            ItemStack stack = input.read("Slot_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            inventory.setItem(i, stack);
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        EnergyCellData data = getCellData();
        if (!data.isDefault()) {
            components.set(EnergyCellFeature.DATA.get(), data);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        EnergyCellData data = components.get(EnergyCellFeature.DATA.get());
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

    private final class SidedEnergyHandler implements EnergyHandler {
        private final @Nullable Direction side;

        private SidedEnergyHandler(@Nullable Direction side) {
            this.side = side;
        }

        @Override
        public long getAmountAsLong() {
            return storedEnergy;
        }

        @Override
        public long getCapacityAsLong() {
            return getCapacity();
        }

        @Override
        public int insert(int amount, TransactionContext transaction) {
            if (!onServerThread() || amount <= 0) {
                return 0;
            }
            if (side != null && !getSideMode(side).allowsInput()) {
                return 0;
            }
            long space = Math.max(0L, getCapacity() - storedEnergy);
            int limit = side == null ? amount : Math.min(amount, getMaxTransfer());
            int accepted = (int) Math.min(space, limit);
            if (accepted > 0) {
                energyJournal.updateSnapshots(transaction);
                storedEnergy += accepted;
            }
            return accepted;
        }

        @Override
        public int extract(int amount, TransactionContext transaction) {
            if (!onServerThread() || amount <= 0 || storedEnergy <= 0L) {
                return 0;
            }
            if (side != null && !getSideMode(side).allowsOutput()) {
                return 0;
            }
            int limit = side == null ? amount : Math.min(amount, getMaxTransfer());
            int extracted = (int) Math.min(storedEnergy, limit);
            if (extracted > 0) {
                energyJournal.updateSnapshots(transaction);
                storedEnergy -= extracted;
            }
            return extracted;
        }
    }
}
