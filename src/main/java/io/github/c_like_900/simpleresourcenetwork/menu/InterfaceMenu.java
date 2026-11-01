package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.InterfaceBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Menu for the Network Interface block. - Slots 0..8: Filter slots (ghost/phantom config at y=30) - Slots 9..17: Buffer
 * storage slots (physical storage at y=63) - Slots 18..44: Player inventory (at y=96) - Slots 45..53: Player hotbar (at
 * y=154)
 */
public class InterfaceMenu extends AbstractContainerMenu {
    private static final int FILTER_SLOTS = 9;
    private static final int BUFFER_START = FILTER_SLOTS;
    private static final int PLAYER_INVENTORY_START = BUFFER_START + 9;
    private static final int PLAYER_INVENTORY_END = PLAYER_INVENTORY_START + 36;
    private static final int INVENTORY_COLUMNS = 9;
    private static final int INVENTORY_ROWS = 3;
    private static final int SLOT_SPACING = 18;
    private static final int MAX_FILTER_COUNT = 64;
    private static final double MAX_ACCESS_DISTANCE_SQUARED = 64.0;

    private final InterfaceBlockEntity blockEntity;

    // Client constructor
    public InterfaceMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(
                containerId,
                playerInventory,
                (InterfaceBlockEntity) playerInventory.player.level().getBlockEntity(extraData.readBlockPos()));
    }

    // Server constructor
    public InterfaceMenu(int containerId, Inventory playerInventory, InterfaceBlockEntity blockEntity) {
        super(ModMenuTypes.INTERFACE_MENU.get(), containerId);
        this.blockEntity = blockEntity;

        if (blockEntity != null) {
            // Row 1: Filter slots (0..8) at y=30
            for (int i = 0; i < FILTER_SLOTS; i++) {
                this.addSlot(
                        new Slot(blockEntity.getFilterInventory(), i, 8 + i * SLOT_SPACING, 30) {
                            @Override
                            public int getMaxStackSize() {
                                return MAX_FILTER_COUNT;
                            }

                            @Override
                            public int getMaxStackSize(ItemStack stack) {
                                return stack.getMaxStackSize();
                            }
                        });
            }

            // Row 2: Buffer slots (9..17) at y=63
            for (int i = 0; i < FILTER_SLOTS; i++) {
                this.addSlot(new Slot(blockEntity.getBufferInventory(), i, 8 + i * SLOT_SPACING, 63));
            }
        }

        // Player Inventory (3 rows x 9 columns) at startX = 8, startY = 96
        int startX = 8;
        int startY = 96;
        for (int row = 0; row < INVENTORY_ROWS; row++) {
            for (int col = 0; col < INVENTORY_COLUMNS; col++) {
                this.addSlot(
                        new Slot(
                                playerInventory,
                                col + row * INVENTORY_COLUMNS + INVENTORY_COLUMNS,
                                startX + col * SLOT_SPACING,
                                startY + row * SLOT_SPACING));
            }
        }

        // Player Hotbar (1 row x 9 columns) at hotbarY = 154
        int hotbarY = 154;
        for (int col = 0; col < INVENTORY_COLUMNS; col++) {
            this.addSlot(new Slot(playerInventory, col, startX + col * SLOT_SPACING, hotbarY));
        }
    }

    public InterfaceBlockEntity getBlockEntity() {
        return blockEntity;
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput input, Player player) {
        // Handle ghost filter slots (0..8)
        if (slotId >= 0 && slotId < FILTER_SLOTS) {
            Slot slot = this.slots.get(slotId);
            if (slot == null) {
                return;
            }

            if (input == ContainerInput.QUICK_MOVE || input == ContainerInput.THROW) {
                slot.set(ItemStack.EMPTY);
                if (blockEntity != null) {
                    blockEntity.setChanged();
                }
                broadcastChanges();
                return;
            }

            if (input == ContainerInput.SWAP) {
                ItemStack hotbarStack = player.getInventory().getItem(button);
                slot.set(hotbarStack.isEmpty() ? ItemStack.EMPTY : hotbarStack.copyWithCount(hotbarStack.getCount()));
                if (blockEntity != null) {
                    blockEntity.setChanged();
                }
                broadcastChanges();
                return;
            }

            if (input == ContainerInput.PICKUP || input == ContainerInput.PICKUP_ALL) {
                ItemStack carried = getCarried();
                if (carried.isEmpty()) {
                    if (button == 1 && slot.hasItem()) {
                        // Right-click empty cursor on item: decrease count
                        ItemStack current = slot.getItem();
                        if (current.getCount() > 1) {
                            current.shrink(1);
                            slot.set(current);
                        } else {
                            slot.set(ItemStack.EMPTY);
                        }
                    } else if (button == 0 && slot.hasItem()) {
                        // Left-click empty cursor: clear
                        slot.set(ItemStack.EMPTY);
                    }
                } else {
                    if (button == 1) {
                        // Right-click with item:
                        // If empty or different item: set 1. If same item: increment count by 1.
                        if (!slot.hasItem() || !ItemStack.isSameItemSameComponents(slot.getItem(), carried)) {
                            slot.set(carried.copyWithCount(1));
                        } else {
                            int newCount = Math.min(carried.getMaxStackSize(), slot.getItem().getCount() + 1);
                            slot.set(carried.copyWithCount(newCount));
                        }
                    } else {
                        // Left-click with item: set count of carried stack
                        slot.set(carried.copyWithCount(carried.getCount()));
                    }
                }
                if (blockEntity != null) {
                    blockEntity.setChanged();
                }
                broadcastChanges();
                return;
            }
            return;
        }

        super.clicked(slotId, button, input, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack current = slot.getItem();
            itemstack = current.copy();

            if (index >= 0 && index < FILTER_SLOTS) {
                // Filter slot clicked: clear it
                slot.set(ItemStack.EMPTY);
                if (blockEntity != null) {
                    blockEntity.setChanged();
                }
                broadcastChanges();
                return ItemStack.EMPTY;
            } else if (index >= BUFFER_START && index < PLAYER_INVENTORY_START) {
                // Buffer slot clicked: move to player inventory (18..54)
                if (!this.moveItemStackTo(current, PLAYER_INVENTORY_START, PLAYER_INVENTORY_END, true)) {
                    return ItemStack.EMPTY;
                }
            } else if (index >= PLAYER_INVENTORY_START && index < PLAYER_INVENTORY_END) {
                // Player inventory clicked: move to buffer slots (9..18)
                if (!this.moveItemStackTo(current, BUFFER_START, PLAYER_INVENTORY_START, false)) {
                    return ItemStack.EMPTY;
                }
            }

            if (current.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }

            if (current.getCount() == itemstack.getCount()) {
                return ItemStack.EMPTY;
            }

            slot.onTake(player, current);
        }

        return itemstack;
    }

    @Override
    public boolean stillValid(Player player) {
        return blockEntity != null
                && !blockEntity.isRemoved()
                && player.distanceToSqr(
                                blockEntity.getBlockPos().getX() + 0.5,
                                blockEntity.getBlockPos().getY() + 0.5,
                                blockEntity.getBlockPos().getZ() + 0.5)
                        <= MAX_ACCESS_DISTANCE_SQUARED;
    }
}
