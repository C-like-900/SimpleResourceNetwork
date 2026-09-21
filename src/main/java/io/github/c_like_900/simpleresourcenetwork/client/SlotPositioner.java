package io.github.c_like_900.simpleresourcenetwork.client;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

import java.lang.reflect.Field;

public class SlotPositioner {
    private static final sun.misc.Unsafe UNSAFE;
    private static final long SLOT_X_OFFSET;
    private static final long SLOT_Y_OFFSET;
    private static final long SCREEN_IMAGE_HEIGHT_OFFSET;

    static {
        try {
            Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            UNSAFE = (sun.misc.Unsafe) f.get(null);
            SLOT_X_OFFSET = UNSAFE.objectFieldOffset(Slot.class.getField("x"));
            SLOT_Y_OFFSET = UNSAFE.objectFieldOffset(Slot.class.getField("y"));
            SCREEN_IMAGE_HEIGHT_OFFSET = UNSAFE.objectFieldOffset(AbstractContainerScreen.class.getDeclaredField("imageHeight"));
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize SlotPositioner", e);
        }
    }

    public static void setSlotPosition(Slot slot, int x, int y) {
        UNSAFE.putInt(slot, SLOT_X_OFFSET, x);
        UNSAFE.putInt(slot, SLOT_Y_OFFSET, y);
    }

    public static void setImageHeight(AbstractContainerScreen<?> screen, int height) {
        UNSAFE.putInt(screen, SCREEN_IMAGE_HEIGHT_OFFSET, height);
    }

    public static void positionInventorySlots(AbstractContainerMenu menu, int startX, int startY, int hotbarY) {
        if (menu == null || menu.slots == null) return;
        // Main Inventory: 3 rows x 9 columns (indices 0..26)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int index = row * 9 + col;
                if (index < menu.slots.size()) {
                    setSlotPosition(menu.slots.get(index), startX + col * 18, startY + row * 18);
                }
            }
        }
        // Hotbar: 1 row x 9 columns (indices 27..35)
        for (int col = 0; col < 9; col++) {
            int index = 27 + col;
            if (index < menu.slots.size()) {
                setSlotPosition(menu.slots.get(index), startX + col * 18, hotbarY);
            }
        }
    }

    public static void positionCraftingGridSlots(AbstractContainerMenu menu, int craftX, int craftY, int resultX, int resultY, int pStartX, int pStartY, int hotbarY) {
        if (menu == null || menu.slots == null || menu.slots.size() < 46) return;
        // Crafting matrix (0..8)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int index = row * 3 + col;
                setSlotPosition(menu.slots.get(index), craftX + col * 18, craftY + row * 18);
            }
        }
        // Result slot (9)
        setSlotPosition(menu.slots.get(9), resultX, resultY);
        // Main inventory (10..36)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int index = 10 + row * 9 + col;
                setSlotPosition(menu.slots.get(index), pStartX + col * 18, pStartY + row * 18);
            }
        }
        // Hotbar (37..45)
        for (int col = 0; col < 9; col++) {
            int index = 37 + col;
            setSlotPosition(menu.slots.get(index), pStartX + col * 18, hotbarY);
        }
    }
}
