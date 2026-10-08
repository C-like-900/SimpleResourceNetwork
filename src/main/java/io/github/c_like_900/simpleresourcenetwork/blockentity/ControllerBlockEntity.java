package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.block.ControllerBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.item.UpgradeItem;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

/**
 * Master Controller tile entity managing network state, FE power, and global upgrades.
 */
public class ControllerBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    public static class ControllerEnergyStorage extends SimpleEnergyHandler {
        private final ControllerBlockEntity controller;

        public ControllerEnergyStorage(ControllerBlockEntity controller, int capacity, int maxReceive, int maxExtract) {
            super(capacity, maxReceive, maxExtract, 0);
            this.controller = controller;
        }

        public void updateCapacity() {
            int cap = 50_000 + controller.getMaxEnergyBonus();
            this.capacity = cap;
            this.maxInsert = Math.max(1_000_000, cap);
            this.maxExtract = Math.max(1_000_000, cap);
            if (getAmountAsInt() > cap) {
                set(cap);
            }
        }

        @Override
        public long getCapacityAsLong() {
            updateCapacity();
            return this.capacity;
        }

        @Override
        public int getCapacityAsInt() {
            updateCapacity();
            return this.capacity;
        }

        public int getMaxEnergyStored() {
            return getCapacityAsInt();
        }

        public int getEnergyStored() {
            updateCapacity();
            return Math.min(getAmountAsInt(), this.capacity);
        }

        public int receiveEnergy(int maxReceive, boolean simulate) {
            updateCapacity();
            if (simulate) {
                int space = Math.max(0, this.capacity - getAmountAsInt());
                return Math.min(space, maxReceive);
            }
            try (Transaction tx = Transaction.openRoot()) {
                int inserted = insert(maxReceive, tx);
                if (inserted > 0) {
                    tx.commit();
                }
                return inserted;
            }
        }

        public int extractEnergy(int maxExtract, boolean simulate) {
            updateCapacity();
            if (simulate) {
                return Math.min(getAmountAsInt(), Math.min(this.maxExtract, maxExtract));
            }
            try (Transaction tx = Transaction.openRoot()) {
                int extracted = extract(maxExtract, tx);
                if (extracted > 0) {
                    tx.commit();
                }
                return extracted;
            }
        }

        @Override
        public int insert(int amount, net.neoforged.neoforge.transfer.transaction.TransactionContext transaction) {
            updateCapacity();
            return super.insert(amount, transaction);
        }

        @Override
        public int extract(int amount, net.neoforged.neoforge.transfer.transaction.TransactionContext transaction) {
            updateCapacity();
            return super.extract(amount, transaction);
        }

        public void setEnergyDirectly(int val) {
            updateCapacity();
            set(Math.max(0, Math.min(val, this.capacity)));
        }

        @Override
        protected void onEnergyChanged(int oldEnergy) {
            controller.setChanged();
        }
    }

    private final ControllerEnergyStorage energy = new ControllerEnergyStorage(this, 50_000, 10_000, 10_000);
    private final ItemStackHandler upgradeInventory = new ItemStackHandler(6) {
        @Override
        protected void onContentsChanged(int slot) {
            energy.updateCapacity();
            setChanged();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof UpgradeItem;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }
    };

    private ResourceNetwork network;
    private int tickCount = 0;
    private boolean hasConflict = false;
    private int lastDrain = 0;

    protected final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> energy.getEnergyStored() & 0xFFFF;
                case 1 -> (energy.getEnergyStored() >> 16) & 0xFFFF;
                case 2 -> network != null ? network.getFunctionalNodeCount() : 1;
                case 3 -> (network != null && network.isActive()) ? 1 : 0;
                case 4 -> hasConflict ? 1 : 0;
                case 5 -> energy.getMaxEnergyStored() & 0xFFFF;
                case 6 -> (energy.getMaxEnergyStored() >> 16) & 0xFFFF;
                case 7 -> getMaxEnergyBonus() & 0xFFFF;
                case 8 -> lastDrain;
                case 9 -> network != null ? network.getImportBusCount() : 0;
                case 10 -> network != null ? network.getExportBusCount() : 0;
                case 11 -> network != null ? network.getCrafterCount() : 0;
                case 12 -> network != null ? network.getInterfaceCount() : 0;
                case 13 -> network != null ? network.getTransceiverCount() : 0;
                case 14 -> getEffectiveWirelessDrain();
                case 15 -> (getMaxEnergyBonus() >> 16) & 0xFFFF;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            // Read-only on client
        }

        @Override
        public int getCount() {
            return 16;
        }
    };

    public ControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONTROLLER.get(), pos, state);
    }

    public ControllerEnergyStorage getEnergyStorage() {
        return energy;
    }

    public ItemStackHandler getUpgradeInventory() {
        return upgradeInventory;
    }

    // Slot 1: Import Bus Upgrades
    public int getImportInterval() {
        ItemStack stack = upgradeInventory.getStackInSlot(1);
        if (stack.getItem() instanceof UpgradeItem upgrade) {
            return upgrade.getTier().getTickDelay();
        }
        return 20;
    }

    public int getImportStackSize() {
        ItemStack stack = upgradeInventory.getStackInSlot(1);
        if (stack.getItem() instanceof UpgradeItem upgrade) {
            return upgrade.getTier().getStackSize();
        }
        return 4;
    }

    // Slot 2: Export Bus Upgrades
    public int getExportInterval() {
        ItemStack stack = upgradeInventory.getStackInSlot(2);
        if (stack.getItem() instanceof UpgradeItem upgrade) {
            return upgrade.getTier().getTickDelay();
        }
        return 20;
    }

    public int getExportStackSize() {
        ItemStack stack = upgradeInventory.getStackInSlot(2);
        if (stack.getItem() instanceof UpgradeItem upgrade) {
            return upgrade.getTier().getStackSize();
        }
        return 4;
    }

    // Slot 3: Crafter Upgrades
    public int getCraftingInterval() {
        ItemStack stack = upgradeInventory.getStackInSlot(3);
        if (stack.getItem() instanceof UpgradeItem upgrade) {
            return switch (upgrade.getTier()) {
                case IRON -> 20;      // 1.0s (x2)
                case GOLD -> 10;      // 0.5s (x4)
                case DIAMOND -> 5;    // 0.25s (x8)
                case NETHERITE -> 2;  // 0.1s (x20)
                case END -> 1;        // 0.05s (x40)
            };
        }
        return 40; // Base speed: 40 ticks = 2.0s
    }

    public int getCraftingStackSize() {
        ItemStack stack = upgradeInventory.getStackInSlot(3);
        if (stack.getItem() instanceof UpgradeItem upgrade) {
            return upgrade.getTier().getStackSize(); // IRON: 16, GOLD: 32, DIAMOND: 64, NETHERITE: 192, END: 1728
        }
        return 4; // Base batch size: 4 items
    }

    public boolean hasConflict() {
        return hasConflict;
    }

    public void setConflict(boolean conflict) {
        this.hasConflict = conflict;
    }

    // Slot 0: Energy Buffer & Efficiency Upgrades
    public int getMaxEnergyBonus() {
        ItemStack stack = upgradeInventory.getStackInSlot(0);
        if (stack.getItem() instanceof UpgradeItem upgrade) {
            return upgrade.getTier().getEnergyBufferBonus();
        }
        return 0;
    }

    public int getStorageDrawerCapacity() {
        ItemStack stack = upgradeInventory.getStackInSlot(0);
        if (stack.getItem() instanceof UpgradeItem upgrade) {
            return switch (upgrade.getTier()) {
                case IRON -> 8_192;
                case GOLD -> 32_768;
                case DIAMOND -> 131_072;
                case NETHERITE -> 524_288;
                case END -> 2_097_152;
            };
        }
        return 2_048;
    }

    public double getEnergyDiscount() {
        return 0.0;
    }

    // Slot 5: Transceiver Upgrades
    public double getTransceiverDiscount() {
        ItemStack stack = upgradeInventory.getStackInSlot(5);
        if (stack.getItem() instanceof UpgradeItem upgrade) {
            return upgrade.getTier().getEnergyDiscount();
        }
        return 0.0;
    }

    public int getEffectiveWirelessDrain() {
        if (network == null) return 0;
        int rawDrain = network.getWirelessDrain();
        double discount = getTransceiverDiscount();
        if (discount > 0.0) {
            return (int) Math.round(rawDrain * (1.0 - discount));
        }
        return rawDrain;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.controller");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ControllerMenu(containerId, playerInventory, this, dataAccess);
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
        if (network == null && level != null && !level.isClientSide()) {
            network = new ResourceNetwork(level, worldPosition);
        }
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (network != null) {
            network.clear();
            network.setActive(false);
        }
    }

    public void serverTick() {
        if (level == null || level.isClientSide()) return;

        tickCount++;

        if (network == null || tickCount % 40 == 0) {
            if (network == null) {
                network = new ResourceNetwork(level, worldPosition);
            }
            NetworkGraph.rebuildNetwork(level, worldPosition, network);
        }

        if (hasConflict) {
            if (network != null) {
                network.setActive(false);
            }
            lastDrain = 0;
            if (getBlockState().getValue(ControllerBlock.LIT)) {
                level.setBlock(worldPosition, getBlockState().setValue(ControllerBlock.LIT, false), 3);
            }
            return;
        }

        int functionalNodes = network != null ? network.getFunctionalNodeCount() : 1;
        int wirelessDrain = getEffectiveWirelessDrain();
        int baseDrain = functionalNodes * 2 + wirelessDrain;
        int finalDrain = Math.max(1, baseDrain);
        lastDrain = finalDrain;

        boolean hasPower = energy.getEnergyStored() >= finalDrain;
        if (hasPower) {
            energy.extractEnergy(finalDrain, false);
            if (tickCount % 100 == 0) {
                setChanged();
            }
        }

        boolean isActive = hasPower;
        if (network != null) {
            network.setActive(isActive);
        }

        boolean currentLit = getBlockState().getValue(ControllerBlock.LIT);
        if (currentLit != isActive) {
            level.setBlock(worldPosition, getBlockState().setValue(ControllerBlock.LIT, isActive), 3);
            setChanged();
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("Energy", energy.getEnergyStored());
        output.putInt("energy", energy.getEnergyStored());
        for (int i = 0; i < upgradeInventory.getSlots(); i++) {
            ItemStack stack = upgradeInventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                output.store("Upgrade_" + i, ItemStack.CODEC, stack);
            }
        }
        if (network != null) {
            output.putInt("NextJobId", network.getNextJobId());
            java.util.Map<Integer, ResourceNetwork.CraftJob> jobs = network.getActiveJobsMap();
            output.putInt("ActiveJobsCount", jobs.size());
            int jIdx = 0;
            for (ResourceNetwork.CraftJob j : jobs.values()) {
                output.putInt("JobId_" + jIdx, j.jobId);
                output.putInt("JobTotal_" + jIdx, j.rootTotal);
                output.putInt("JobRem_" + jIdx, j.rootRemaining);
                output.store("JobOutput_" + jIdx, ItemStack.CODEC, j.rootOutput);
                jIdx++;
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        for (int i = 0; i < upgradeInventory.getSlots(); i++) {
            ItemStack stack = input.read("Upgrade_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            if (!stack.isEmpty() && stack.getCount() > 1) {
                stack.setCount(1);
            }
            upgradeInventory.setStackInSlot(i, stack);
        }
        energy.updateCapacity();
        int savedEnergy = input.getIntOr("Energy", input.getIntOr("energy", 0));
        energy.setEnergyDirectly(savedEnergy);

        int savedNextJobId = input.getIntOr("NextJobId", 1);
        int jobsCount = input.getIntOr("ActiveJobsCount", 0);
        ResourceNetwork net = getNetwork();
        if (net != null) {
            net.setNextJobId(savedNextJobId);
            for (int i = 0; i < jobsCount; i++) {
                int jId = input.getIntOr("JobId_" + i, 0);
                int jTotal = input.getIntOr("JobTotal_" + i, 0);
                int jRem = input.getIntOr("JobRem_" + i, jTotal);
                java.util.Optional<ItemStack> outOpt = input.read("JobOutput_" + i, ItemStack.CODEC);
                if (jId > 0 && outOpt.isPresent() && !outOpt.get().isEmpty()) {
                    ResourceNetwork.CraftJob job = new ResourceNetwork.CraftJob(jId, outOpt.get(), jTotal);
                    job.rootRemaining = jRem;
                    net.getActiveJobsMap().put(jId, job);
                }
            }
        }
    }
}
