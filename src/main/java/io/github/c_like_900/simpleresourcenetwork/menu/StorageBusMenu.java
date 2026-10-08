package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * Container menu for the Storage Bus.
 * Manages storage priority (-10, -1, +1, +10) and 9 filter slots.
 */
public class StorageBusMenu extends AbstractContainerMenu {
    private final StorageBusBlockEntity blockEntity;
    private final ContainerLevelAccess access;
    private final ContainerData data;

    // Client constructor
    public StorageBusMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory,
                (StorageBusBlockEntity) playerInventory.player.level().getBlockEntity(extraData.readBlockPos()),
                new SimpleContainerData(4));
    }

    // Server constructor
    public StorageBusMenu(int containerId, Inventory playerInventory, StorageBusBlockEntity blockEntity, ContainerData data) {
        super(ModMenuTypes.STORAGE_BUS_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.access = blockEntity != null && blockEntity.getLevel() != null
                ? ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos())
                : ContainerLevelAccess.NULL;
        this.data = data;

        // 9 Filter Slots (horizontal row)
        if (blockEntity != null) {
            for (int i = 0; i < 9; i++) {
                this.addSlot(new SlotItemHandler(blockEntity.getFilterInventory(), i, 8 + i * 18, 63) {
                    @Override
                    public int getMaxStackSize() {
                        return 1;
                    }
                });
            }
        }

        // Player Inventory (3 rows x 9 cols)
        int startX = 8;
        int startY = 96;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, startX + col * 18, startY + row * 18));
            }
        }

        // Player Hotbar (1 row x 9 cols)
        int hotbarY = startY + 58;
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, startX + col * 18, hotbarY));
        }

        addDataSlots(data);
    }

    public StorageBusBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public int getPriority() {
        short low = (short) (data.get(0) & 0xFFFF);
        short high = (short) (data.get(1) & 0xFFFF);
        return (high << 16) | (low & 0xFFFF);
    }

    public boolean isBlacklist() {
        return data.get(2) == 1;
    }

    public int getFilterMode() {
        return data.get(3);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (blockEntity != null) {
            if (id == 4) {
                blockEntity.setBlacklist(!blockEntity.isBlacklist());
                return true;
            } else if (id == 5) {
                blockEntity.setFilterMode((blockEntity.getFilterMode() + 1) % 3);
                return true;
            }
            int current = blockEntity.getPriority();
            int delta = switch (id) {
                case 0 -> -10;
                case 1 -> -1;
                case 2 -> 1;
                case 3 -> 10;
                default -> 0;
            };
            blockEntity.setPriority(current + delta);
            return true;
        }
        return false;
    }

    private boolean isAlreadyInFilter(ItemStack stack, int excludeSlotId) {
        for (int i = 0; i < 9; i++) {
            if (i == excludeSlotId) continue;
            Slot s = this.slots.get(i);
            if (s != null && s.hasItem() && ItemStack.isSameItemSameComponents(s.getItem(), stack)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput input, Player player) {
        if (slotId >= 0 && slotId < 9) {
            Slot slot = this.slots.get(slotId);
            if (slot == null) return;

            if (input == ContainerInput.QUICK_MOVE || input == ContainerInput.THROW) {
                slot.set(ItemStack.EMPTY);
                return;
            }

            if (input == ContainerInput.SWAP) {
                ItemStack hotbarStack = player.getInventory().getItem(button);
                if (hotbarStack.isEmpty()) {
                    slot.set(ItemStack.EMPTY);
                } else if (!isAlreadyInFilter(hotbarStack, slotId)) {
                    slot.set(hotbarStack.copyWithCount(1));
                }
                return;
            }

            if (input == ContainerInput.PICKUP || input == ContainerInput.PICKUP_ALL) {
                if (button == 1) {
                    slot.set(ItemStack.EMPTY);
                    return;
                }
                ItemStack carried = getCarried();
                if (carried.isEmpty()) {
                    slot.set(ItemStack.EMPTY);
                } else {
                    if (!isAlreadyInFilter(carried, slotId)) {
                        slot.set(carried.copyWithCount(1));
                    }
                }
                return;
            }
            return;
        }
        super.clicked(slotId, button, input, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }

        if (index < 9) {
            // Shift-clicking a filter slot clears it
            slot.set(ItemStack.EMPTY);
            return ItemStack.EMPTY;
        } else {
            // Shift-clicking from player inventory sets ghost copy
            ItemStack stackInSlot = slot.getItem();
            if (stackInSlot.isEmpty()) return ItemStack.EMPTY;

            if (isAlreadyInFilter(stackInSlot, -1)) {
                return ItemStack.EMPTY;
            }

            for (int i = 0; i < 9; i++) {
                Slot filterSlot = this.slots.get(i);
                if (filterSlot != null && !filterSlot.hasItem()) {
                    filterSlot.set(stackInSlot.copyWithCount(1));
                    break;
                }
            }
            return ItemStack.EMPTY;
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(this.access, player, ModBlocks.STORAGE_BUS.get());
    }
}
