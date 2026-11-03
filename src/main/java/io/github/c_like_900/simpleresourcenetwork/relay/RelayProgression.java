package io.github.c_like_900.simpleresourcenetwork.relay;

/** Per-block progression, independent of controller range and energy development. */
public final class RelayProgression {
    public static final int MAX_LEVEL = 3;
    public static final int MAX_CONNECTIONS = 8;

    private RelayProgression() {}

    public static int clampLevel(int level) {
        return Math.clamp(level, 0, MAX_LEVEL);
    }

    public static int capacity(int level) {
        return 1 << clampLevel(level);
    }

    public static boolean canLink(int firstCount, int firstLevel, int secondCount, int secondLevel) {
        return firstCount >= 0
                && secondCount >= 0
                && firstCount < capacity(firstLevel)
                && secondCount < capacity(secondLevel);
    }

    public static int levelForConnections(int count) {
        for (int level = 0; level < MAX_LEVEL; level++) {
            if (count <= capacity(level)) {
                return level;
            }
        }
        return MAX_LEVEL;
    }
}
