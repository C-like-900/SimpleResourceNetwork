package io.github.c_like_900.simpleresourcenetwork.deconstructor;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Container menu for the Quantum Deconstructor: 3 input slots, 9 overflow output slots, and player inventory. */
public final class QuantumDeconstructorMenu extends AbstractContainerMenu {
    public static final int WIDTH = 212;
    public static final int HEIGHT = 214;

    public static final int INPUT_X = 16;
    public static final int INPUT_Y = 34;
    public static final int OUTPUT_X = 25;
    public static final int OUTPUT_Y = 100;
    public static final int PLAYER_INV_X = 25;
    public static final int PLAYER_INV_Y = 132;

    private final ContainerLevelAccess access;
    private final BlockPos blockPos;
    private final Container machineInventory;
    private final ContainerData data;

    public QuantumDeconstructorMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf buf) {
        this(
                containerId,
                playerInventory,
                buf.readBlockPos(),
                new SimpleContainer(QuantumDeconstructorBlockEntity.TOTAL_SLOTS),
                new SimpleContainerData(QuantumDeconstructorBlockEntity.DATA_COUNT));
    }

    public QuantumDeconstructorMenu(
            int containerId, Inventory playerInventory, QuantumDeconstructorBlockEntity blockEntity) {
        this(
                containerId,
                playerInventory,
                blockEntity.getBlockPos(),
                blockEntity.getInventory(),
                blockEntity.getContainerData());
    }

    private QuantumDeconstructorMenu(
            int containerId, Inventory playerInventory, BlockPos pos, Container machineInventory, ContainerData data) {
        super(DeconstructorFeature.MENU.get(), containerId);
        this.blockPos = pos.immutable();
        this.access = ContainerLevelAccess.create(playerInventory.player.level(), this.blockPos);
        this.machineInventory = machineInventory;
        this.data = data;

        // 3 Input slots (indices 0..2)
        for (int i = 0; i < QuantumDeconstructorBlockEntity.INPUT_SLOTS; i++) {
            addSlot(new Slot(machineInventory, i, INPUT_X + i * 18, INPUT_Y));
        }

        // 9 Overflow output slots (indices 3..11) — extract-only by player
        for (int i = 0; i < QuantumDeconstructorBlockEntity.OUTPUT_SLOTS; i++) {
            addSlot(
                    new Slot(
                            machineInventory,
                            QuantumDeconstructorBlockEntity.INPUT_SLOTS + i,
                            OUTPUT_X + i * 18,
                            OUTPUT_Y) {
                        @Override
                        public boolean mayPlace(ItemStack stack) {
                            return false;
                        }
                    });
        }

        // Player inventory (3 rows of 9)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, PLAYER_INV_X + col * 18, PLAYER_INV_Y + row * 18));
            }
        }
        // Hotbar
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, PLAYER_INV_X + col * 18, PLAYER_INV_Y + 58));
        }

        addDataSlots(data);
    }

    public BlockPos getBlockPos() {
        return blockPos;
    }

    public int getProgress() {
        return data.get(QuantumDeconstructorBlockEntity.DATA_PROGRESS);
    }

    public int getMaxProgress() {
        return Math.max(1, data.get(QuantumDeconstructorBlockEntity.DATA_MAX_PROGRESS));
    }

    public DeconstructorStatus getStatus() {
        return DeconstructorStatus.byCode(data.get(QuantumDeconstructorBlockEntity.DATA_STATUS));
    }

    public int getEfficiencyPercent() {
        return DeconstructorMath.clampEfficiencyPercent(data.get(QuantumDeconstructorBlockEntity.DATA_EFFICIENCY));
    }

    public int getEnergyCost() {
        return data.get(QuantumDeconstructorBlockEntity.DATA_ENERGY_COST);
    }

    public boolean isXpUnlocked() {
        return data.get(QuantumDeconstructorBlockEntity.DATA_XP_UNLOCKED) != 0;
    }

    public boolean isPaused() {
        return data.get(QuantumDeconstructorBlockEntity.DATA_PAUSED) != 0;
    }

    public boolean isNetworkActive() {
        return data.get(QuantumDeconstructorBlockEntity.DATA_NET_ACTIVE) != 0;
    }

    public int getLastExtractedXp() {
        return data.get(QuantumDeconstructorBlockEntity.DATA_LAST_XP);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int machineSlots = QuantumDeconstructorBlockEntity.TOTAL_SLOTS;
        if (index < machineSlots) {
            if (!moveItemStackTo(stack, machineSlots, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (!moveItemStackTo(stack, 0, QuantumDeconstructorBlockEntity.INPUT_SLOTS, false)) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return AbstractContainerMenu.stillValid(access, player, DeconstructorFeature.BLOCK.get());
    }
}
