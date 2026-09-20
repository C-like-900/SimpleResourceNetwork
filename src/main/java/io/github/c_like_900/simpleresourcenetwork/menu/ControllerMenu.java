package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.item.UpgradeItem;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * Container menu for the Network Controller.
 * Manages 4 global upgrade slots and network status sync.
 */
public class ControllerMenu extends AbstractContainerMenu {
    private final ControllerBlockEntity blockEntity;
    private final ContainerLevelAccess access;
    private final ContainerData data;

    // Client constructor
    public ControllerMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory,
                (ControllerBlockEntity) playerInventory.player.level().getBlockEntity(extraData.readBlockPos()),
                new SimpleContainerData(12));
    }

    // Server constructor
    public ControllerMenu(int containerId, Inventory playerInventory, ControllerBlockEntity blockEntity, ContainerData data) {
        super(ModMenuTypes.CONTROLLER_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.access = blockEntity != null && blockEntity.getLevel() != null
                ? ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos())
                : ContainerLevelAccess.NULL;
        this.data = data;

        // 4 Dedicated Upgrade Slots: 0=Energy, 1=Import, 2=Export, 3=Crafter
        if (blockEntity != null) {
            // Slot 0: Energy
            this.addSlot(new SlotItemHandler(blockEntity.getUpgradeInventory(), 0, 185, 59) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return stack.getItem() instanceof UpgradeItem;
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }

                @Override
                public int getMaxStackSize(ItemStack stack) {
                    return 1;
                }
            });

            // Slot 1: Import Bus
            this.addSlot(new SlotItemHandler(blockEntity.getUpgradeInventory(), 1, 185, 82) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return getImportCount() > 0 && stack.getItem() instanceof UpgradeItem;
                }

                @Override
                public boolean isActive() {
                    return getImportCount() > 0 || this.hasItem();
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }

                @Override
                public int getMaxStackSize(ItemStack stack) {
                    return 1;
                }
            });

            // Slot 2: Export Bus
            this.addSlot(new SlotItemHandler(blockEntity.getUpgradeInventory(), 2, 185, 105) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return getExportCount() > 0 && stack.getItem() instanceof UpgradeItem;
                }

                @Override
                public boolean isActive() {
                    return getExportCount() > 0 || this.hasItem();
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }

                @Override
                public int getMaxStackSize(ItemStack stack) {
                    return 1;
                }
            });

            // Slot 3: Crafter
            this.addSlot(new SlotItemHandler(blockEntity.getUpgradeInventory(), 3, 185, 128) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return getCrafterCount() > 0 && stack.getItem() instanceof UpgradeItem;
                }

                @Override
                public boolean isActive() {
                    return getCrafterCount() > 0 || this.hasItem();
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }

                @Override
                public int getMaxStackSize(ItemStack stack) {
                    return 1;
                }
            });
        }

        // Player Inventory (3 rows x 9 cols) centered at x=26, y=168
        int startX = 26;
        int startY = 168;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, startX + col * 18, startY + row * 18));
            }
        }

        // Player Hotbar (1 row x 9 cols) at y=227
        int hotbarY = 227;
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, startX + col * 18, hotbarY));
        }

        addDataSlots(data);
    }

    public boolean isCategoryActive(int categoryIndex) {
        return switch (categoryIndex) {
            case 0 -> true;
            case 1 -> getImportCount() > 0 || (slots.size() > 1 && slots.get(1).hasItem());
            case 2 -> getExportCount() > 0 || (slots.size() > 2 && slots.get(2).hasItem());
            case 3 -> getCrafterCount() > 0 || (slots.size() > 3 && slots.get(3).hasItem());
            default -> false;
        };
    }

    public ControllerBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public int getEnergyStored() {
        int low = data.get(0) & 0xFFFF;
        int high = data.get(1) & 0xFFFF;
        return (high << 16) | low;
    }

    public int getMaxEnergy() {
        int low = data.get(5) & 0xFFFF;
        int high = data.get(6) & 0xFFFF;
        int val = (high << 16) | low;
        return val > 0 ? val : 50_000;
    }

    public int getNodeCount() {
        return data.get(2);
    }

    public boolean isNetworkActive() {
        return data.get(3) == 1;
    }

    public boolean hasConflict() {
        return data.get(4) == 1;
    }

    public int getEnergyDiscount() {
        return data.get(7);
    }

    public int getDrain() {
        return data.get(8);
    }

    public int getImportCount() {
        return data.get(9);
    }

    public int getExportCount() {
        return data.get(10);
    }

    public int getCrafterCount() {
        return data.get(11);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            itemstack = stackInSlot.copy();

            if (index < 4) {
                // From upgrade slots to player inventory
                if (!this.moveItemStackTo(stackInSlot, 4, 40, true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                // From player inventory to upgrade slots
                if (stackInSlot.getItem() instanceof UpgradeItem) {
                    if (!this.moveItemStackTo(stackInSlot, 0, 4, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (index < 31) {
                    if (!this.moveItemStackTo(stackInSlot, 31, 40, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (index < 40 && !this.moveItemStackTo(stackInSlot, 4, 31, false)) {
                    return ItemStack.EMPTY;
                }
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
        return stillValid(this.access, player, ModBlocks.CONTROLLER.get());
    }
}
