package io.github.c_like_900.simpleresourcenetwork.experience;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Exact Minecraft XP points <-> level conversions using 64-bit integer arithmetic without floating-point drift. */
public final class XpMath {
    private static final int MAX_SEARCH_LEVEL = 25_000;

    private XpMath() {}

    /** XP required to advance from {@code level} to {@code level + 1}. */
    public static int xpForNextLevel(int level) {
        int clamped = Math.max(0, level);
        if (clamped >= 30) {
            return 112 + (clamped - 30) * 9;
        }
        if (clamped >= 15) {
            return 37 + (clamped - 15) * 5;
        }
        return 7 + clamped * 2;
    }

    /** Total cumulative XP points required to reach {@code level} from level 0. */
    public static long xpForLevel(int level) {
        if (level <= 0) {
            return 0L;
        }
        long l = level;
        if (level <= 16) {
            return l * l + 6L * l;
        }
        if (level <= 31) {
            return (5L * l * l - 81L * l + 720L) / 2L;
        }
        return (9L * l * l - 325L * l + 4_440L) / 2L;
    }

    /** Highest integer level whose cumulative XP threshold is {@code <= totalXp}. */
    public static int levelForXp(long totalXp) {
        if (totalXp <= 0L) {
            return 0;
        }
        int low = 0;
        int high = MAX_SEARCH_LEVEL;
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            if (xpForLevel(mid) <= totalXp) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return low;
    }

    /** Fractional progress [0, 1) within the current level for {@code totalXp}. */
    public static float progressInLevel(long totalXp) {
        if (totalXp <= 0L) {
            return 0f;
        }
        int level = levelForXp(totalXp);
        long rem = totalXp - xpForLevel(level);
        int bar = Math.max(1, xpForNextLevel(level));
        return Math.clamp((float) ((double) rem / (double) bar), 0f, 1f);
    }

    /** Exact cumulative XP points currently held by a player. */
    public static long playerTotalXp(Player player) {
        int level = Math.max(0, player.experienceLevel);
        int bar = xpForNextLevel(level);
        int inBar = Math.clamp(Math.round(player.experienceProgress * bar), 0, Math.max(0, bar - 1));
        return xpForLevel(level) + inBar;
    }

    /** Sets a player's exact cumulative XP points and syncs the experience packet on ServerPlayer. */
    public static void setPlayerTotalXp(Player player, long totalXp) {
        long clamped = Math.max(0L, totalXp);
        int level = levelForXp(clamped);
        long rem = clamped - xpForLevel(level);
        int bar = Math.max(1, xpForNextLevel(level));
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.setExperienceLevels(level);
            serverPlayer.setExperiencePoints((int) Math.min(Integer.MAX_VALUE, rem));
            serverPlayer.totalExperience = (int) Math.min(Integer.MAX_VALUE, clamped);
        } else {
            player.experienceLevel = level;
            player.experienceProgress = Math.clamp((float) ((double) rem / (double) bar), 0f, 0.9999f);
            player.totalExperience = (int) Math.min(Integer.MAX_VALUE, clamped);
        }
    }
}
