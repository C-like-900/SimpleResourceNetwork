package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * Menu for the Pattern Vault / Pattern Storage (Хранилище шаблонов). Supports 108 pattern slots (2 pages of 54 slots
 * each) with seamless pagination.
 */
public class PatternStorageMenu extends AbstractContainerMenu {
    public static final int SLOTS_PER_PAGE = 54;
    public static final int TOTAL_PAGES = 2;

    private final PatternStorageBlockEntity blockEntity;
    private int currentPage = 0;
    private int pageCount = 1;
    private java.util.List<Integer> slotOrder = java.util.List.of();

    // Client constructor
    public PatternStorageMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(
                containerId,
                playerInventory,
                (PatternStorageBlockEntity) playerInventory.player.level().getBlockEntity(extraData.readBlockPos()));
    }

    // Server constructor
    public PatternStorageMenu(int containerId, Inventory playerInventory, PatternStorageBlockEntity blockEntity) {
        super(ModMenuTypes.PATTERN_STORAGE_MENU.get(), containerId);
        this.blockEntity = blockEntity;

        // Pattern Storage Slots: 108 slots (0..107)
        // Page 0 (0..53) placed at visible grid: 6 rows x 9 columns
        // Page 1 (54..107) placed initially offscreen at (-2000, -2000)
        for (int i = 0; i < PatternStorageBlockEntity.TOTAL_SLOTS; i++) {
            final int slotIndex = i;
            int page = i / SLOTS_PER_PAGE;
            int rel = i % SLOTS_PER_PAGE;
            int row = rel / 9;
            int col = rel % 9;

            int initialX = (page == 0) ? (8 + col * 18) : -2000;
            int initialY = (page == 0) ? (18 + row * 18) : -2000;

            this.addSlot(
                    new SlotItemHandler(blockEntity.getInventory(), slotIndex, initialX, initialY) {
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

        // Player Inventory (3 rows x 9 columns at y=138)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 138 + row * 18));
            }
        }

        // Player Hotbar (1 row x 9 columns at y=196)
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * 18, 196));
        }
    }

    public PatternStorageBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public int getCurrentPage() {
        refreshPages();
        return currentPage;
    }

    public int getPageCount() {
        refreshPages();
        return pageCount;
    }

    public int getPatternCount() {
        int count = 0;
        for (int i = 0; i < PatternStorageBlockEntity.TOTAL_SLOTS; i++) {
            if (slots.get(i).hasItem()) {
                count++;
            }
        }
        return count;
    }

    public void refreshPages() {
        java.util.List<Integer> occupied = new java.util.ArrayList<>();
        for (int i = 0; i < PatternStorageBlockEntity.TOTAL_SLOTS; i++) {
            if (slots.get(i).hasItem()) {
                occupied.add(i);
            }
        }
        var layout =
                PatternStoragePagination.measure(
                        PatternStorageBlockEntity.TOTAL_SLOTS, SLOTS_PER_PAGE, occupied, currentPage);
        boolean changed = currentPage != layout.page() || !slotOrder.equals(layout.slotOrder());
        currentPage = layout.page();
        pageCount = layout.pages();
        slotOrder = layout.slotOrder();
        if (changed) {
            positionPatternSlots();
        }
    }

    public void setPage(int page) {
        refreshPages();
        if (page < 0 || page >= pageCount) {
            return;
        }
        this.currentPage = page;
        positionPatternSlots();
    }

    private void positionPatternSlots() {
        for (int i = 0; i < slotOrder.size(); i++) {
            int slotPage = i / SLOTS_PER_PAGE;
            int rel = i % SLOTS_PER_PAGE;
            int row = rel / 9;
            int col = rel % 9;

            Slot slot = this.slots.get(slotOrder.get(i));
            if (slotPage == this.currentPage) {
                SlotPositioner.setSlotPosition(slot, 8 + col * 18, 18 + row * 18);
            } else {
                SlotPositioner.setSlotPosition(slot, -2000, -2000);
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack current = slot.getItem();
            itemstack = current.copy();

            if (index < PatternStorageBlockEntity.TOTAL_SLOTS) {
                // Move from storage to player inventory
                if (!this.moveItemStackTo(current, PatternStorageBlockEntity.TOTAL_SLOTS, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                // Move from player inventory to storage (only crafting patterns)
                if (current.is(ModItems.CRAFTING_PATTERN.get())) {
                    if (!this.moveItemStackTo(current, 0, PatternStorageBlockEntity.TOTAL_SLOTS, false)) {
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
        return blockEntity != null
                && !blockEntity.isRemoved()
                && player.distanceToSqr(
                                blockEntity.getBlockPos().getX() + 0.5,
                                blockEntity.getBlockPos().getY() + 0.5,
                                blockEntity.getBlockPos().getZ() + 0.5)
                        <= 64.0;
    }
}
