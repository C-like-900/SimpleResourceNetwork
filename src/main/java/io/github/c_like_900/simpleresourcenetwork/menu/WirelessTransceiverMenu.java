package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Menu for Wireless & Dimensional Transceivers.
 * Displays connection status, distance, drain, and target coordinates.
 */
public class WirelessTransceiverMenu extends AbstractContainerMenu {
    private final WirelessTransceiverBlockEntity blockEntity;
    private final ContainerData data;

    // Client constructor
    public WirelessTransceiverMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory,
                (WirelessTransceiverBlockEntity) playerInventory.player.level().getBlockEntity(extraData.readBlockPos()),
                new SimpleContainerData(8));
    }

    // Server constructor
    public WirelessTransceiverMenu(int containerId, Inventory playerInventory, WirelessTransceiverBlockEntity blockEntity, ContainerData data) {
        super(ModMenuTypes.WIRELESS_TRANSCEIVER_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.data = data;
        this.addDataSlots(data);

        // Player Inventory (3 rows x 9 columns) at startX = 8, startY = 84
        int startX = 8;
        int startY = 84;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, startX + col * 18, startY + row * 18));
            }
        }

        // Player Hotbar (1 row x 9 columns) at hotbarY = 142
        int hotbarY = 142;
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, startX + col * 18, hotbarY));
        }
    }

    public WirelessTransceiverBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public int getConnectionCount() {
        return data.get(0);
    }

    public int getMaxConnections() {
        return data.get(1);
    }

    public int getDrain() {
        return data.get(2);
    }

    public int getStatus() {
        return data.get(3);
    }

    public boolean isDimensional() {
        return data.get(4) == 1;
    }

    public BlockPos getTargetPos() {
        return new BlockPos(data.get(5), data.get(6), data.get(7));
    }

    public int getDistance() {
        return blockEntity != null ? blockEntity.getDistance() : -1;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack current = slot.getItem();
            itemstack = current.copy();

            if (index < 27) {
                // Move from main inventory to hotbar
                if (!this.moveItemStackTo(current, 27, 36, false)) {
                    return ItemStack.EMPTY;
                }
            } else {
                // Move from hotbar to main inventory
                if (!this.moveItemStackTo(current, 0, 27, false)) {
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
        return blockEntity != null && !blockEntity.isRemoved() &&
                player.distanceToSqr(blockEntity.getBlockPos().getX() + 0.5,
                        blockEntity.getBlockPos().getY() + 0.5,
                        blockEntity.getBlockPos().getZ() + 0.5) <= 64.0;
    }
}
