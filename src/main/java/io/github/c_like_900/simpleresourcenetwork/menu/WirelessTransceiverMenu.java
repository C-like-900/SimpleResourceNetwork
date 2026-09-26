package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Menu for Wireless &amp; Dimensional Transceivers.
 * Displays connection status, distance, drain, and target coordinates.
 */
public class WirelessTransceiverMenu extends AbstractContainerMenu {
    private final WirelessTransceiverBlockEntity blockEntity;
    private final ContainerData data;
    private final BlockPos clientInitialTargetPos;
    private final ResourceKey<Level> clientInitialTargetDim;

    // Client constructor
    public WirelessTransceiverMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, extraData.readBlockPos(), extraData);
    }

    private WirelessTransceiverMenu(int containerId, Inventory playerInventory, BlockPos blockPos, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory,
                (WirelessTransceiverBlockEntity) playerInventory.player.level().getBlockEntity(blockPos),
                new SimpleContainerData(8),
                readTargetPos(extraData),
                readTargetDim(extraData));
    }

    private static BlockPos readTargetPos(RegistryFriendlyByteBuf extraData) {
        if (extraData.readableBytes() > 0 && extraData.readBoolean()) {
            if (extraData.readableBytes() >= 8) {
                return extraData.readBlockPos();
            }
        }
        return null;
    }

    private static ResourceKey<Level> readTargetDim(RegistryFriendlyByteBuf extraData) {
        if (extraData.readableBytes() > 0) {
            String dimStr = extraData.readUtf();
            Identifier id = Identifier.tryParse(dimStr);
            if (id != null) {
                return ResourceKey.create(Registries.DIMENSION, id);
            }
        }
        return null;
    }

    // Server constructor
    public WirelessTransceiverMenu(int containerId, Inventory playerInventory, WirelessTransceiverBlockEntity blockEntity, ContainerData data) {
        this(containerId, playerInventory, blockEntity, data,
                (blockEntity != null && !blockEntity.getTargets().isEmpty()) ? blockEntity.getTargets().get(0).pos() : null,
                (blockEntity != null && !blockEntity.getTargets().isEmpty()) ? blockEntity.getTargets().get(0).dimension() : null);
    }

    public WirelessTransceiverMenu(int containerId, Inventory playerInventory, WirelessTransceiverBlockEntity blockEntity,
                                   ContainerData data, BlockPos initialTargetPos, ResourceKey<Level> initialTargetDim) {
        super(ModMenuTypes.WIRELESS_TRANSCEIVER_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.data = data;
        this.clientInitialTargetPos = initialTargetPos;
        this.clientInitialTargetDim = initialTargetDim;
        this.addDataSlots(data);

        // Player Inventory (3 rows x 9 columns) at startX = 8, startY = 91
        int startX = 8;
        int startY = 91;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, startX + col * 18, startY + row * 18));
            }
        }

        // Player Hotbar (1 row x 9 columns) at hotbarY = 149
        int hotbarY = 149;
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

    @Nullable
    public BlockPos getTargetPos() {
        if (blockEntity != null && !blockEntity.getTargets().isEmpty()) {
            return blockEntity.getTargets().get(0).pos();
        }
        if (getConnectionCount() > 0) {
            if (clientInitialTargetPos != null) {
                return clientInitialTargetPos;
            }
            int x = data.get(5);
            int y = data.get(6);
            int z = data.get(7);
            if (x != 0 || y != 0 || z != 0) {
                return new BlockPos(x, y, z);
            }
        }
        return null;
    }

    @Nullable
    public ResourceKey<Level> getTargetDim() {
        if (blockEntity != null && !blockEntity.getTargets().isEmpty()) {
            return blockEntity.getTargets().get(0).dimension();
        }
        if (getConnectionCount() > 0 && clientInitialTargetDim != null) {
            return clientInitialTargetDim;
        }
        return null;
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
