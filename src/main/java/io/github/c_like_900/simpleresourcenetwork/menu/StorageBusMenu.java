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
                new SimpleContainerData(2));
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
                this.addSlot(new SlotItemHandler(blockEntity.getFilterInventory(), i, 8 + i * 18, 54) {
                    @Override
                    public int getMaxStackSize() {
                        return 1;
                    }
                });
            }
        }

        // Player Inventory (3 rows x 9 cols)
        int startX = 8;
        int startY = 84;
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

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (blockEntity != null) {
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

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            itemstack = stackInSlot.copy();

            if (index < 9) {
                // From filter to inventory
                if (!this.moveItemStackTo(stackInSlot, 9, 45, true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                // From inventory to filter: place 1 item
                for (int i = 0; i < 9; i++) {
                    Slot filterSlot = this.slots.get(i);
                    if (!filterSlot.hasItem()) {
                        ItemStack single = stackInSlot.copyWithCount(1);
                        filterSlot.set(single);
                        break;
                    }
                }
                return ItemStack.EMPTY;
            }

            if (stackInSlot.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }

            if (stackInSlot.getCount() == itemstack.getCount()) {
                return ItemStack.EMPTY;
            }

            slot.onTake(player, stackInSlot);
        }
        return itemstack;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(this.access, player, ModBlocks.STORAGE_BUS.get());
    }
}
