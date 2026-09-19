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
    private final EnergyStorage energy = new EnergyStorage(50_000, 1_000, 1_000, 50_000);
    private final ItemStackHandler upgradeInventory = new ItemStackHandler(4) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof UpgradeItem;
        }
    };

    private ResourceNetwork network;
    private int tickCount = 0;

    protected final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> energy.getEnergyStored() & 0xFFFF;
                case 1 -> (energy.getEnergyStored() >> 16) & 0xFFFF;
                case 2 -> network != null ? network.getConnectedNodes().size() : 1;
                case 3 -> (network != null && network.isActive()) ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            // Read-only on client
        }

        @Override
        public int getCount() {
            return 4;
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

    public int getTransferInterval() {
        int minDelay = 20;
        for (int i = 0; i < upgradeInventory.getSlots(); i++) {
            ItemStack stack = upgradeInventory.getStackInSlot(i);
            if (stack.getItem() instanceof UpgradeItem upgrade) {
                minDelay = Math.min(minDelay, upgrade.getTier().getTickDelay());
            }
        }
        return minDelay;
    }

    public int getTransferStackSize() {
        int maxStack = 4;
        for (int i = 0; i < upgradeInventory.getSlots(); i++) {
            ItemStack stack = upgradeInventory.getStackInSlot(i);
            if (stack.getItem() instanceof UpgradeItem upgrade) {
                maxStack = Math.max(maxStack, upgrade.getTier().getStackSize());
            }
        }
        return maxStack;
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
            NetworkGraph.rebuildNetwork(level, worldPosition, network);
        }
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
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

        // Provide baseline passive trickle energy so network functions standalone without external generator mods
        energy.receiveEnergy(20, false);

        boolean hasPower = energy.getEnergyStored() >= 10;
        if (hasPower) {
            energy.extractEnergy(10, false);
        }

        boolean isActive = hasPower || energy.getMaxEnergyStored() == 0;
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
        int savedEnergy = input.getIntOr("Energy", 0);
        energy.extractEnergy(energy.getEnergyStored(), false);
        energy.receiveEnergy(savedEnergy, false);
        for (int i = 0; i < upgradeInventory.getSlots(); i++) {
            ItemStack stack = input.read("Upgrade_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            upgradeInventory.setStackInSlot(i, stack);
        }
    }
}
