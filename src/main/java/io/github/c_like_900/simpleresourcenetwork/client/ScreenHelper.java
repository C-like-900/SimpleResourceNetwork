package io.github.c_like_900.simpleresourcenetwork.client;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.lang.reflect.Field;

public class ScreenHelper {
    private static final sun.misc.Unsafe UNSAFE;
    private static final long SCREEN_IMAGE_HEIGHT_OFFSET;

    static {
        try {
            Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            UNSAFE = (sun.misc.Unsafe) f.get(null);
            SCREEN_IMAGE_HEIGHT_OFFSET =
                    UNSAFE.objectFieldOffset(AbstractContainerScreen.class.getDeclaredField("imageHeight"));
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize ScreenHelper", e);
        }
    }

    public static void setImageHeight(AbstractContainerScreen<?> screen, int height) {
        UNSAFE.putInt(screen, SCREEN_IMAGE_HEIGHT_OFFSET, height);
    }
}
