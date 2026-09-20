package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkCardItem;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * Menu for Wireless & Dimensional Transceivers.
 * Holds 1 Network Card slot and synchronizes status, distance, drain, and target coordinates.
 */
public class WirelessTransceiverMenu extends AbstractContainerMenu {
    private final WirelessTransceiverBlockEntity blockEntity;
    private final ContainerData data;

    // Client constructor
    public WirelessTransceiverMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory,
                (WirelessTransceiverBlockEntity) playerInventory.player.level().getBlockEntity(extraData.readBlockPos()),
                new SimpleContainerData(7));
    }

    // Server constructor
    public WirelessTransceiverMenu(int containerId, Inventory playerInventory, WirelessTransceiverBlockEntity blockEntity, ContainerData data) {
        super(ModMenuTypes.WIRELESS_TRANSCEIVER_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.data = data;
        this.addDataSlots(data);

        // Slot 0: Network Card slot at (x = 16, y = 35)
        if (blockEntity != null) {
            this.addSlot(new SlotItemHandler(blockEntity.getCardInventory(), 0, 16, 35) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return stack.getItem() instanceof NetworkCardItem;
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }
            });
        }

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

    public int getStatus() {
        return data.get(0);
    }

    public int getDistance() {
        return data.get(1);
    }

    public int getDrain() {
        return data.get(2);
    }

    public BlockPos getTargetPos() {
        return new BlockPos(data.get(3), data.get(4), data.get(5));
    }

    public boolean isDimensional() {
        return data.get(6) == 1;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack current = slot.getItem();
            itemstack = current.copy();

            if (index == 0) {
                // Moving from card slot to player inventory
                if (!this.moveItemStackTo(current, 1, 37, true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                // Moving from player inventory to card slot
                if (current.getItem() instanceof NetworkCardItem) {
                    if (!this.moveItemStackTo(current, 0, 1, false)) {
                        return ItemStack.EMPTY;
                    }
                } else {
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
