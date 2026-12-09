package io.github.c_like_900.simpleresourcenetwork.gas;

import java.util.Locale;

/** Pure chemical/gas volume formatting shared by displays, menus, tooltips, monitors and terminals. */
public final class GasFormat {
    private static final long BUCKET_MB = 1_000L;
    private static final long KILO_BUCKET_MB = 1_000_000L;
    private static final long MEGA_BUCKET_MB = 1_000_000_000L;
    private static final long GIGA_BUCKET_MB = 1_000_000_000_000L;

    private GasFormat() {}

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
        if (clamped < GIGA_BUCKET_MB) {
            return trimDecimal(String.format(Locale.ROOT, "%.2f", clamped / (double) MEGA_BUCKET_MB)) + " MB";
        }
        return trimDecimal(String.format(Locale.ROOT, "%.2f", clamped / (double) GIGA_BUCKET_MB)) + " GB";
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
        if (clamped < GIGA_BUCKET_MB) {
            return (clamped / MEGA_BUCKET_MB) + "MB";
        }
        return (clamped / GIGA_BUCKET_MB) + "GB";
    }

    public static float fill(long amount, long capacity) {
        if (amount <= 0L || capacity <= 0L) {
            return 0f;
        }
        return Math.clamp((float) ((double) amount / (double) capacity), 0f, 1f);
    }

    private static String trimDecimal(String formatted) {
        int dot = formatted.indexOf('.');
        if (dot < 0) {
            return formatted;
        }
        int end = formatted.length();
        while (end > dot && formatted.charAt(end - 1) == '0') {
            end--;
        }
        if (end == dot + 1) {
            end = dot;
        }
        return formatted.substring(0, end);
    }
}
