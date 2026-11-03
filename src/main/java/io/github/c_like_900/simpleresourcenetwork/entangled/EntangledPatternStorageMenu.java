package io.github.c_like_900.simpleresourcenetwork.entangled;

import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternStoragePagination;
import io.github.c_like_900.simpleresourcenetwork.menu.SlotPositioner;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

import java.util.ArrayList;
import java.util.List;

/** Fixed backing slots keep paged clicks authoritative and preserve every template. */
public final class EntangledPatternStorageMenu extends AbstractContainerMenu {
    public static final int PATTERN_SLOTS = 108;
    public static final int RETURN_START = PATTERN_SLOTS;
    public static final int PLAYER_START = RETURN_START + 9;
    // Vanilla's menu-button packet carries a signed byte: 64 providers need precisely IDs 0..127.
    public static final int ORDER_BUTTON_START = 0;
    private final EntangledPatternStorageBlockEntity storage;
    private int patternPage;
    private int providerPage;
    private List<Integer> slotOrder = List.of();

    public EntangledPatternStorageMenu(int id, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(
                id,
                inventory,
                (EntangledPatternStorageBlockEntity) inventory.player.level().getBlockEntity(data.readBlockPos()));
    }

    public EntangledPatternStorageMenu(int id, Inventory inventory, EntangledPatternStorageBlockEntity storage) {
        super(EntangledFeature.STORAGE_MENU.get(), id);
        this.storage = storage;
        for (int slot = 0; slot < PATTERN_SLOTS; slot++) {
            int relative = slot % 54;
            addSlot(
                    new SlotItemHandler(
                            storage.getPatternInventory(),
                            slot,
                            slot < 54 ? 8 + relative % 9 * 18 : -2000,
                            slot < 54 ? 24 + relative / 9 * 18 : -2000) {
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
        for (int col = 0; col < 9; col++) {
            addSlot(new SlotItemHandler(storage.getReturnInventory(), col, 8 + col * 18, 150));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, 9 + row * 9 + col, 8 + col * 18, 186 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, 244));
        }
    }

    public EntangledPatternStorageBlockEntity storage() {
        return storage;
    }

    public int patternPage() {
        refreshPatternPages();
        return patternPage;
    }

    public int patternPageCount() {
        return refreshPatternPages();
    }

    private int refreshPatternPages() {
        List<Integer> occupied = new ArrayList<>();
        for (int slot = 0; slot < PATTERN_SLOTS; slot++) {
            if (slots.get(slot).hasItem()) {
                occupied.add(slot);
            }
        }
        var layout = PatternStoragePagination.measure(PATTERN_SLOTS, 54, occupied, patternPage);
        boolean changed = patternPage != layout.page() || !slotOrder.equals(layout.slotOrder());
        patternPage = layout.page();
        if (changed) {
            slotOrder = layout.slotOrder();
            positionPatterns();
        }
        return layout.pages();
    }

    public void setPatternPage(int page) {
        patternPage = Math.clamp(page, 0, refreshPatternPages() - 1);
        positionPatterns();
    }

    private void positionPatterns() {
        for (int i = 0; i < PATTERN_SLOTS; i++) {
            int relative = i % 54;
            SlotPositioner.setSlotPosition(
                    slots.get(slotOrder.get(i)),
                    i / 54 == patternPage ? 8 + relative % 9 * 18 : -2000,
                    i / 54 == patternPage ? 24 + relative / 9 * 18 : -2000);
        }
    }

    public int providerPageCount() {
        return Math.max(1, (storage.providerRows().size() + 8) / 9);
    }

    public int providerPage() {
        providerPage = Math.clamp(providerPage, 0, providerPageCount() - 1);
        return providerPage;
    }

    public void setProviderPage(int page) {
        providerPage = Math.clamp(page, 0, providerPageCount() - 1);
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        int offset = button - ORDER_BUTTON_START;
        return stillValid(player)
                && offset >= 0
                && offset < ProviderOrder.MAX_PROVIDERS * 2
                && storage.moveProvider(offset / 2, offset % 2 == 0 ? -1 : 1);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) {
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < PLAYER_START) {
            if (!moveItemStackTo(stack, PLAYER_START, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!stack.is(ModItems.CRAFTING_PATTERN.get()) || !moveItemStackTo(stack, 0, PATTERN_SLOTS, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, stack);
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return storage != null
                && !storage.isRemoved()
                && player.level().getBlockEntity(storage.getBlockPos()) == storage
                && player.distanceToSqr(
                                storage.getBlockPos().getX() + 0.5,
                                storage.getBlockPos().getY() + 0.5,
                                storage.getBlockPos().getZ() + 0.5)
                        <= 64;
    }
}
