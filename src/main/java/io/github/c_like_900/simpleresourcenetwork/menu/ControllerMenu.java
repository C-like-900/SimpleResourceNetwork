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
                new SimpleContainerData(16));
    }

    // Server constructor
    public ControllerMenu(int containerId, Inventory playerInventory, ControllerBlockEntity blockEntity, ContainerData data) {
        super(ModMenuTypes.CONTROLLER_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.access = blockEntity != null && blockEntity.getLevel() != null
                ? ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos())
                : ContainerLevelAccess.NULL;
        this.data = data;

        // 5 Dedicated Upgrade Slots: 0=Energy, 1=Import, 2=Export, 3=Crafter, 4=Interface
        if (blockEntity != null) {
            // Slot 0: Energy Buffer (Left col, row 0)
            this.addSlot(new SlotItemHandler(blockEntity.getUpgradeInventory(), 0, 98, 64) {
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

            // Slot 1: Import Bus (Left col, row 1)
            this.addSlot(new SlotItemHandler(blockEntity.getUpgradeInventory(), 1, 98, 100) {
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

            // Slot 2: Export Bus (Left col, row 2)
            this.addSlot(new SlotItemHandler(blockEntity.getUpgradeInventory(), 2, 98, 136) {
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

            // Slot 3: Pattern Provider / Crafter (Right col, row 0)
            this.addSlot(new SlotItemHandler(blockEntity.getUpgradeInventory(), 3, 210, 64) {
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

            // Slot 4: Interface (Right col, row 1)
            this.addSlot(new SlotItemHandler(blockEntity.getUpgradeInventory(), 4, 210, 100) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return getInterfaceCount() > 0 && stack.getItem() instanceof UpgradeItem;
                }

                @Override
                public boolean isActive() {
                    return getInterfaceCount() > 0 || this.hasItem();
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

            // Slot 5: Network Transceivers (Right col, row 2)
            this.addSlot(new SlotItemHandler(blockEntity.getUpgradeInventory(), 5, 210, 136) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return getTransceiverCount() > 0 && stack.getItem() instanceof UpgradeItem;
                }

                @Override
                public boolean isActive() {
                    return getTransceiverCount() > 0 || this.hasItem();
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

        // Player Inventory (3 rows x 9 cols) horizontally centered in 240px: startX = 39, startY = 168
        int startX = 39;
        int startY = 168;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, startX + col * 18, startY + row * 18));
            }
        }

        // Player Hotbar (1 row x 9 cols) at y=226
        int hotbarY = 226;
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
            case 4 -> getInterfaceCount() > 0 || (slots.size() > 4 && slots.get(4).hasItem());
            case 5 -> getTransceiverCount() > 0 || (slots.size() > 5 && slots.get(5).hasItem());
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

    public int getEnergyBonus() {
        int low = data.get(7) & 0xFFFF;
        int high = data.get(15) & 0xFFFF;
        return (high << 16) | low;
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

    public int getInterfaceCount() {
        return data.get(12);
    }

    public int getTransceiverCount() {
        return data.get(13);
    }

    public int getWirelessDrain() {
        return data.get(14);
    }

    public int getTransceiverDiscountPercent() {
        if (slots.size() > 5 && slots.get(5).hasItem()) {
            ItemStack stack = slots.get(5).getItem();
            if (stack.getItem() instanceof UpgradeItem up) {
                return (int) Math.round(up.getTier().getEnergyDiscount() * 100);
            }
        }
        return 0;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            itemstack = stackInSlot.copy();

            if (index < 6) {
                // From upgrade slots (0..5) to player inventory (6..41)
                if (!this.moveItemStackTo(stackInSlot, 6, 42, true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                // From player inventory to upgrade slots (0..5)
                if (stackInSlot.getItem() instanceof UpgradeItem) {
                    if (!this.moveItemStackTo(stackInSlot, 0, 6, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (index < 33) {
                    // Main player inventory to hotbar
                    if (!this.moveItemStackTo(stackInSlot, 33, 42, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (index < 42 && !this.moveItemStackTo(stackInSlot, 6, 33, false)) {
                    // Hotbar to main player inventory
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
