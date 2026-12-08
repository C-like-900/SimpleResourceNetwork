package io.github.c_like_900.simpleresourcenetwork.fluid;

import java.util.Locale;

/** Pure fluid volume formatting shared by in-world displays, menus, tooltips, monitors and terminals. */
public final class FluidFormat {
    private static final long BUCKET_MB = 1_000L;
    private static final long KILO_BUCKET_MB = 1_000_000L;
    private static final long MEGA_BUCKET_MB = 1_000_000_000L;

    private FluidFormat() {}

    public static String formatAmount(long millibuckets) {
        long clamped = Math.max(0L, millibuckets);
        if (clamped < BUCKET_MB) {
            return clamped + " mB";
        }
        if (clamped < KILO_BUCKET_MB) {
            if (clamped % BUCKET_MB == 0L) {
                return (clamped / BUCKET_MB) + " B";
            }
            return trimDecimal(String.format(Locale.ROOT, "%.1f", clamped / (double) BUCKET_MB)) + " B";
        }
        if (clamped < MEGA_BUCKET_MB) {
            return trimDecimal(String.format(Locale.ROOT, "%.1f", clamped / (double) KILO_BUCKET_MB)) + " kB";
        }
        return trimDecimal(String.format(Locale.ROOT, "%.2f", clamped / (double) MEGA_BUCKET_MB)) + " MB";
    }

    public static String formatCapacity(long millibuckets) {
        return "/ " + formatAmount(millibuckets);
    }

    public static String compactCellAmount(long millibuckets) {
        long clamped = Math.max(0L, millibuckets);
        if (clamped < BUCKET_MB) {
            return clamped + "m";
        }
        if (clamped < KILO_BUCKET_MB) {
            return (clamped / BUCKET_MB) + "B";
        }
        if (clamped < MEGA_BUCKET_MB) {
            return (clamped / KILO_BUCKET_MB) + "kB";
        }
        return (clamped / MEGA_BUCKET_MB) + "MB";
    }

    public static float fill(long amount, long capacity) {
        if (amount <= 0L || capacity <= 0L) {
            return 0f;
        }
        return Math.clamp((float) ((double) amount / (double) capacity), 0f, 1f);
    }

    private static String trimDecimal(String formatted) {
        if (formatted.endsWith(".00")) {
            return formatted.substring(0, formatted.length() - 3);
        }
        if (formatted.endsWith(".0")) {
            return formatted.substring(0, formatted.length() - 2);
        }
        return formatted;
    }
}
