package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.GridBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.Collections;
import java.util.List;

/**
 * Container menu for the Storage Grid Terminal.
 */
public class GridMenu extends AbstractContainerMenu {
    private final GridBlockEntity blockEntity;
    private final ContainerLevelAccess access;

    // Client constructor
    public GridMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, (GridBlockEntity) playerInventory.player.level().getBlockEntity(extraData.readBlockPos()));
    }

    // Server constructor
    public GridMenu(int containerId, Inventory playerInventory, GridBlockEntity blockEntity) {
        super(ModMenuTypes.GRID_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.access = ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos());

        // Player Inventory (3 rows x 9 columns)
        int startX = 8;
        int startY = 120;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, startX + col * 18, startY + row * 18));
            }
        }

        // Player Hotbar (1 row x 9 columns)
        int hotbarY = startY + 58;
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, startX + col * 18, hotbarY));
        }
    }

    public GridBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public List<ItemStack> getStoredItems() {
        if (blockEntity != null && blockEntity.getNetwork() != null) {
            return blockEntity.getNetwork().getAllStoredItems();
        }
        return Collections.emptyList();
    }

    public void insertFromHand(Player player) {
        if (blockEntity == null || blockEntity.getNetwork() == null) return;
        ItemStack carried = getCarried();
        if (!carried.isEmpty()) {
            ItemStack remaining = blockEntity.getNetwork().insertItem(carried, false);
            setCarried(remaining);
        }
    }

    public void extractToHand(ItemStack target, int amount) {
        if (blockEntity == null || blockEntity.getNetwork() == null) return;
        ItemStack carried = getCarried();
        if (carried.isEmpty()) {
            ItemStack extracted = blockEntity.getNetwork().extractItem(target, amount, false);
            setCarried(extracted);
        } else if (ItemStack.isSameItemSameComponents(carried, target)) {
            int toExtract = Math.min(amount, carried.getMaxStackSize() - carried.getCount());
            if (toExtract > 0) {
                ItemStack extracted = blockEntity.getNetwork().extractItem(target, toExtract, false);
                carried.grow(extracted.getCount());
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            ItemStack copy = stackInSlot.copy();

            // Quick move (Shift-Click) from player inventory into the resource network!
            if (blockEntity != null && blockEntity.getNetwork() != null) {
                ItemStack remaining = blockEntity.getNetwork().insertItem(stackInSlot, false);
                slot.set(remaining);
                if (remaining.isEmpty()) {
                    slot.onTake(player, stackInSlot);
                }
                return copy;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(this.access, player, ModBlocks.GRID.get());
    }
}
