package io.github.c_like_900.simpleresourcenetwork.util;

import java.util.Locale;

/** Small presentation functions shared by the drawer label and its regression checks. */
public final class DrawerDisplay {
    private DrawerDisplay() {}

    public static String quantity(int count) {
        return String.format(Locale.ROOT, "%,d", Math.max(0, count)).replace(',', ' ');
    }

    public static String capacity(int capacity) {
        int amount = Math.max(1, capacity);
        if (amount >= 1_000_000_000) {
            return "из " + decimal(amount / 1_000_000_000d) + " млрд";
        }
        if (amount >= 1_000_000) {
            return "из " + decimal(amount / 1_000_000d) + " млн";
        }
        if (amount >= 10_000) {
            return "из " + decimal(amount / 1_000d) + " тыс";
        }
        return "из " + quantity(amount);
    }

    private static String decimal(double value) {
        return String.format(Locale.ROOT, "%.2f", value).replaceAll("0+$", "").replaceAll("\\.$", "").replace('.', ',');
    }

    public static float fill(int count, int capacity) {
        return (float) Math.clamp((double) Math.max(0, count) / Math.max(1, capacity), 0, 1);
    }
}
