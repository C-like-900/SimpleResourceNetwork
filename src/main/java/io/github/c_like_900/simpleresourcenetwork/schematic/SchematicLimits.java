package io.github.c_like_900.simpleresourcenetwork.schematic;

/**
 * Shared constants and progression scaling formulas for the Blueprint Scanner, Blueprint 3D-Tiling, and Matter
 * Projector (Проектор материи).
 */
public final class SchematicLimits {
    public static final int MAX_CAPTURE_SIDE = 128;
    public static final long MAX_CAPTURE_VOLUME = 524_288L;
    public static final int MAX_FILE_BYTES = 512 * 1024;
    public static final int CHUNK_SIZE_BYTES = 16 * 1024;
    public static final int MAX_REPEAT_PER_DIRECTION = 32;
    public static final int MIN_GAP = -4;
    public static final int MAX_GAP = 16;

    // 3D-Tiling (Шаблонирование) is LOCKED at level 0 and bounded by total tiled schematic dimensions & volume.
    private static final int[] TILING_MAX_SIDE = {0, 48, 96, 192};
    private static final long[] TILING_MAX_VOLUME = {0L, 32_768L, 131_072L, 524_288L};

    // Matter Projector speed levels 0..5: placement interval (ticks), blocks per pulse, FE per block.
    private static final int[] SPEED_INTERVAL_TICKS = {20, 10, 5, 2, 1, 1};
    private static final int[] SPEED_BATCH_BLOCKS = {1, 1, 1, 2, 4, 8};
    private static final int[] SPEED_ENERGY_PER_BLOCK = {80, 100, 130, 170, 220, 280};

    // Matter Projector projection radius levels 0..4 (blocks from the projector).
    private static final int[] PROJECTION_RANGE_BLOCKS = {32, 64, 96, 160, 256};

    private SchematicLimits() {}

    public static boolean isTilingUnlocked(int tilingLevel) {
        return tilingLevel >= 1;
    }

    public static int maxTiledSide(int tilingLevel) {
        int clamped = Math.clamp(tilingLevel, 0, TILING_MAX_SIDE.length - 1);
        return TILING_MAX_SIDE[clamped];
    }

    public static long maxTiledVolume(int tilingLevel) {
        int clamped = Math.clamp(tilingLevel, 0, TILING_MAX_VOLUME.length - 1);
        return TILING_MAX_VOLUME[clamped];
    }

    /**
     * Checks whether a tiled footprint fits inside the network's unlocked tiling tier. Non-tiled (1x1x1) schematics are
     * always permitted at level 0.
     */
    public static boolean fitsTilingLimit(int tilingLevel, BlueprintTransform.TiledBounds bounds) {
        if (bounds == null) {
            return false;
        }
        if (!bounds.isTiled()) {
            return true;
        }
        if (!isTilingUnlocked(tilingLevel)) {
            return false;
        }
        int maxSide = maxTiledSide(tilingLevel);
        long maxVol = maxTiledVolume(tilingLevel);
        return bounds.totalX() <= maxSide
                && bounds.totalY() <= maxSide
                && bounds.totalZ() <= maxSide
                && bounds.totalVolume() <= maxVol;
    }

    public static boolean fitsTilingLimit(int tilingLevel, BlueprintData data) {
        return data != null && fitsTilingLimit(tilingLevel, data.tiledBounds());
    }

    /** Returns the minimum tiling level (0..3) required to build {@code data}, or -1 if it exceeds tier 3. */
    public static int requiredTilingLevel(BlueprintData data) {
        if (data == null) {
            return -1;
        }
        BlueprintTransform.TiledBounds bounds = data.tiledBounds();
        if (!bounds.isTiled()) {
            return 0;
        }
        for (int lv = 1; lv < TILING_MAX_SIDE.length; lv++) {
            if (fitsTilingLimit(lv, bounds)) {
                return lv;
            }
        }
        return -1;
    }

    public static int placementIntervalTicks(int speedLevel) {
        int clamped = Math.clamp(speedLevel, 0, SPEED_INTERVAL_TICKS.length - 1);
        return SPEED_INTERVAL_TICKS[clamped];
    }

    public static int intervalTicks(int speedLevel) {
        return placementIntervalTicks(speedLevel);
    }

    public static int placementBatchSize(int speedLevel) {
        int clamped = Math.clamp(speedLevel, 0, SPEED_BATCH_BLOCKS.length - 1);
        return SPEED_BATCH_BLOCKS[clamped];
    }

    public static int blocksPerPulse(int speedLevel) {
        return placementBatchSize(speedLevel);
    }

    public static int energyPerBlock(int speedLevel) {
        int clamped = Math.clamp(speedLevel, 0, SPEED_ENERGY_PER_BLOCK.length - 1);
        return SPEED_ENERGY_PER_BLOCK[clamped];
    }

    public static int projectionRange(int rangeLevel) {
        int clamped = Math.clamp(rangeLevel, 0, PROJECTION_RANGE_BLOCKS.length - 1);
        return PROJECTION_RANGE_BLOCKS[clamped];
    }

    public static boolean isSmartBuildUnlocked(int smartLevel) {
        return smartLevel >= 1;
    }

    public static String tilingTierDescription(int tilingLevel) {
        if (tilingLevel <= 0) {
            return "Закрыто (только 1×1×1)";
        }
        int s = maxTiledSide(tilingLevel);
        long v = maxTiledVolume(tilingLevel);
        return "до " + s + "×" + s + "×" + s + " (" + String.format(java.util.Locale.ROOT, "%,d", v) + " бл.)";
    }

    public static String describeTilingLimit(int tilingLevel) {
        return tilingTierDescription(tilingLevel);
    }
}
