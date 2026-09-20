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
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

/**
 * Master Controller tile entity managing network state, FE power, and global upgrades.
 */
public class ControllerBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private final EnergyStorage energy = new EnergyStorage(50_000, 10_000, 10_000, 0) {
        @Override
        public int getMaxEnergyStored() {
            return 50_000 + getMaxEnergyBonus();
        }

        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            if (!canReceive())
                return 0;

            int maxCapacity = getMaxEnergyStored();
            int energyReceived = Math.min(maxCapacity - this.energy, Math.min(this.maxReceive, maxReceive));
            if (!simulate)
                this.energy += energyReceived;
            return energyReceived;
        }
    };
    private final ItemStackHandler upgradeInventory = new ItemStackHandler(4) {
        @Override
        protected void onContentsChanged(int slot) {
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
                case 7 -> (int) Math.round(getEnergyDiscount() * 100);
                case 8 -> lastDrain;
                case 9 -> network != null ? network.getImportBusCount() : 0;
                case 10 -> network != null ? network.getExportBusCount() : 0;
                case 11 -> network != null ? network.getCrafterCount() : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            // Read-only on client
        }

        @Override
        public int getCount() {
            return 12;
        }
    };

    public ControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONTROLLER.get(), pos, state);
    }

    public EnergyStorage getEnergyStorage() {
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
            return Math.max(1, upgrade.getTier().getTickDelay() / 4);
        }
        return 10;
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

    public double getEnergyDiscount() {
        ItemStack stack = upgradeInventory.getStackInSlot(0);
        if (stack.getItem() instanceof UpgradeItem upgrade) {
            return upgrade.getTier().getEnergyDiscount();
        }
        return 0.0;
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
        int baseDrain = functionalNodes * 2;
        int finalDrain = Math.max(1, (int) Math.round(baseDrain * (1.0 - getEnergyDiscount())));
        lastDrain = finalDrain;

        boolean hasPower = energy.getEnergyStored() >= finalDrain;
        if (hasPower) {
            energy.extractEnergy(finalDrain, false);
        }

        boolean isActive = hasPower;
        if (network != null) {
            network.setActive(isActive);
        }

        boolean currentLit = getBlockState().getValue(ControllerBlock.LIT);
        if (currentLit != isActive) {
            level.setBlock(worldPosition, getBlockState().setValue(ControllerBlock.LIT, isActive), 3);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("Energy", energy.getEnergyStored());
        for (int i = 0; i < upgradeInventory.getSlots(); i++) {
            ItemStack stack = upgradeInventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                output.store("Upgrade_" + i, ItemStack.CODEC, stack);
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
        int savedEnergy = input.getIntOr("Energy", 0);
        energy.extractEnergy(energy.getEnergyStored(), false);
        energy.receiveEnergy(Math.min(savedEnergy, energy.getMaxEnergyStored()), false);
    }
}
