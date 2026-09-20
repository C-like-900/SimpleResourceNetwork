package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

import java.util.List;

/**
 * Menu for the Pattern Provider (Поставщик шаблонов / Автокрафтер).
 * Provides 9 pattern slots, sent item preview, 3 expected output previews, and 4 return/input buffer slots.
 */
public class CrafterMenu extends AbstractContainerMenu {
    private final CrafterBlockEntity blockEntity;
    private final ContainerData data;

    private final Container sentContainer = new SimpleContainer(1);
    private final Container expectedContainer = new SimpleContainer(3);

    // Client constructor
    public CrafterMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory,
                (CrafterBlockEntity) playerInventory.player.level().getBlockEntity(extraData.readBlockPos()),
                new SimpleContainerData(5));
    }

    // Server constructor
    public CrafterMenu(int containerId, Inventory playerInventory, CrafterBlockEntity blockEntity, ContainerData data) {
        super(ModMenuTypes.CRAFTER_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.data = data;
        this.addDataSlots(data);

        if (blockEntity != null) {
            sentContainer.setItem(0, blockEntity.getLastSentInput());
            List<ItemStack> expected = blockEntity.getExpectedOutputs();
            for (int i = 0; i < 3; i++) {
                expectedContainer.setItem(i, (i < expected.size()) ? expected.get(i) : ItemStack.EMPTY);
            }
        }

        // Slots 0..8: 9 Pattern Slots (3x3 at x=145, y=21)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int slotIndex = col + row * 3;
                this.addSlot(new SlotItemHandler(blockEntity.getPatternInventory(), slotIndex, 145 + col * 18, 21 + row * 18) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return stack.is(ModItems.CRAFTING_PATTERN.get());
                    }

                    @Override
                    public int getMaxStackSize() {
                        return 1;
                    }
                });
            }
        }

        // Slot 9: Sent Display Slot (read-only, at x=19, y=21)
        this.addSlot(new Slot(sentContainer, 0, 19, 21) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public boolean mayPickup(Player player) {
                return false;
            }
        });

        // Slots 10..12: 3 Expected Display Slots (read-only, at x=55, 73, 91, y=21)
        for (int i = 0; i < 3; i++) {
            this.addSlot(new Slot(expectedContainer, i, 55 + i * 18, 21) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }

                @Override
                public boolean mayPickup(Player player) {
                    return false;
                }
            });
        }

        // Slots 13..16: 4 Return / Input Slots (at x=19, 37, 55, 73, y=70)
        for (int i = 0; i < 4; i++) {
            this.addSlot(new SlotItemHandler(blockEntity.getReturnInventory(), i, 19 + i * 18, 70));
        }

        // Slots 17..43: Player Inventory (3 rows x 9 columns at x=24, y=101)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 24 + col * 18, 101 + row * 18));
            }
        }

        // Slots 44..52: Player Hotbar (1 row x 9 columns at x=24, y=159)
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 24 + col * 18, 159));
        }
    }

    public CrafterBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public int getProgress() {
        return data.get(0);
    }

    public int getMaxProgress() {
        return data.get(1);
    }

    public int getRemainingCount() {
        return data.get(2);
    }

    public int getTotalCount() {
        return data.get(3);
    }

    public boolean isBusy() {
        return data.get(4) >= 1;
    }

    public boolean isWaitingForResources() {
        return data.get(4) == 2;
    }

    public boolean isWaitingForMachine() {
        return data.get(4) == 3;
    }

    public boolean isWaitingForOutput() {
        return data.get(4) == 4;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (blockEntity != null) {
            ItemStack sent = blockEntity.getLastSentInput();
            if (!ItemStack.matches(sentContainer.getItem(0), sent)) {
                sentContainer.setItem(0, sent);
            }
            List<ItemStack> expected = blockEntity.getExpectedOutputs();
            for (int i = 0; i < 3; i++) {
                ItemStack exp = (i < expected.size()) ? expected.get(i) : ItemStack.EMPTY;
                if (!ItemStack.matches(expectedContainer.getItem(i), exp)) {
                    expectedContainer.setItem(i, exp);
                }
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);

        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            itemstack = stackInSlot.copy();

            // From Pattern slots (0..8) to player inventory (17..53)
            if (index < 9) {
                if (!this.moveItemStackTo(stackInSlot, 17, 53, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stackInSlot, itemstack);
            }
            // Slots 9..12 are display slots: cannot quick move
            else if (index >= 9 && index < 13) {
                return ItemStack.EMPTY;
            }
            // From Return slots (13..16) to player inventory (17..53)
            else if (index >= 13 && index < 17) {
                if (!this.moveItemStackTo(stackInSlot, 17, 53, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stackInSlot, itemstack);
            }
            // From Player Inventory (17..53)
            else {
                if (stackInSlot.is(ModItems.CRAFTING_PATTERN.get())) {
                    if (!this.moveItemStackTo(stackInSlot, 0, 9, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (!this.moveItemStackTo(stackInSlot, 13, 17, false)) {
                    // Try return slots first, then hotbar / main inventory toggle
                    if (index < 44) {
                        if (!this.moveItemStackTo(stackInSlot, 44, 53, false)) {
                            return ItemStack.EMPTY;
                        }
                    } else if (!this.moveItemStackTo(stackInSlot, 17, 44, false)) {
                        return ItemStack.EMPTY;
                    }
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
        return blockEntity != null && !blockEntity.isRemoved();
    }
}
