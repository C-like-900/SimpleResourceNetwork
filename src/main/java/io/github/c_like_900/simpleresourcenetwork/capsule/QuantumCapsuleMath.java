package io.github.c_like_900.simpleresourcenetwork.capsule;

import java.util.Locale;
import java.util.Set;

/**
 * Pure, Minecraft-independent math &amp; safety rules for the 3-tier Quantum Capsules (3×3×3, 9×9×9, 15×15×15):
 * drag-selection clamping, clockwise 90° coordinate transforms, deploy origin placement, FE cost formulas, and the
 * strict unbreakable/admin block blacklist (explicitly allowing {@code minecraft:spawner}, {@code
 * minecraft:end_portal_frame}, and {@code minecraft:end_portal}).
 */
public final class QuantumCapsuleMath {
    public static final int TIER_SMALL_SIZE = 3;
    public static final int TIER_MEDIUM_SIZE = 9;
    public static final int TIER_LARGE_SIZE = 15;

    public static final int TIER_SMALL_ENERGY = 100_000;
    public static final int TIER_MEDIUM_ENERGY = 500_000;
    public static final int TIER_LARGE_ENERGY = 2_000_000;

    public static final int TIER_SMALL_FACTORY_ENERGY = 25_000;
    public static final int TIER_MEDIUM_FACTORY_ENERGY = 50_000;
    public static final int TIER_LARGE_FACTORY_ENERGY = 150_000;

    public static final int MIN_SIZE = 1;
    public static final int MAX_SIZE = TIER_LARGE_SIZE;
    public static final int DEFAULT_SIZE = TIER_MEDIUM_SIZE;

    public static final int MAX_STORED_ENERGY = TIER_LARGE_ENERGY;
    public static final int FACTORY_ENERGY = TIER_MEDIUM_FACTORY_ENERGY;
    public static final int FE_PER_CAPTURED_BLOCK = 250;
    public static final int MIN_CAPTURE_ENERGY = 500;
    public static final int PASSIVE_RECHARGE_PER_SECOND = 20_000;
    public static final int MAX_PAYLOAD_BYTES = 1024 * 1024;

    private static final Set<String> BLACKLISTED_BLOCKS =
            Set.of(
                    "minecraft:bedrock",
                    "minecraft:barrier",
                    "minecraft:command_block",
                    "minecraft:chain_command_block",
                    "minecraft:repeating_command_block",
                    "minecraft:structure_block",
                    "minecraft:jigsaw",
                    "minecraft:light",
                    "minecraft:moving_piston",
                    "minecraft:end_gateway",
                    "minecraft:test_block",
                    "minecraft:test_instance_block");

    private QuantumCapsuleMath() {}

    public static int sanitizeMaxSide(int maxSide) {
        if (maxSide <= TIER_SMALL_SIZE) {
            return TIER_SMALL_SIZE;
        }
        if (maxSide <= TIER_MEDIUM_SIZE) {
            return TIER_MEDIUM_SIZE;
        }
        return TIER_LARGE_SIZE;
    }

    public static int normalizeRotation(int steps) {
        return Math.floorMod(steps, 4);
    }

    public static int rotationDegrees(int steps) {
        return normalizeRotation(steps) * 90;
    }

    public static int captureEnergyCost(int blockCount) {
        return captureEnergyCost(blockCount, MAX_STORED_ENERGY);
    }

    public static int captureEnergyCost(int blockCount, int maxEnergyCap) {
        if (blockCount <= 0) {
            return 0;
        }
        long cost = (long) blockCount * FE_PER_CAPTURED_BLOCK;
        int cap = Math.max(MIN_CAPTURE_ENERGY, maxEnergyCap);
        return (int) Math.min(cap, Math.max(MIN_CAPTURE_ENERGY, cost));
    }

    public static boolean isBlacklistedBlockId(String blockId) {
        if (blockId == null || blockId.isBlank()) {
            return true;
        }
        return BLACKLISTED_BLOCKS.contains(blockId.trim().toLowerCase(Locale.ROOT));
    }

    /**
     * Clamps a dragged second corner {@code (rawX, rawY, rawZ)} relative to {@code (p1x, p1y, p1z)} so the inclusive
     * bounding box along every axis never exceeds {@code maxSide} blocks.
     */
    public static int[] clampSecondCorner(int p1x, int p1y, int p1z, int rawX, int rawY, int rawZ, int maxSide) {
        int span = Math.max(0, Math.min(MAX_SIZE, maxSide) - 1);
        return new int[] {
            Math.clamp(rawX, p1x - span, p1x + span),
            Math.clamp(rawY, p1y - span, p1y + span),
            Math.clamp(rawZ, p1z - span, p1z + span)
        };
    }

    public static int[] boundsSize(int p1x, int p1y, int p1z, int p2x, int p2y, int p2z) {
        return new int[] {Math.abs(p2x - p1x) + 1, Math.abs(p2y - p1y) + 1, Math.abs(p2z - p1z) + 1};
    }

    public static boolean isSelectionWithinLimit(int p1x, int p1y, int p1z, int p2x, int p2y, int p2z, int maxSide) {
        int[] sz = boundsSize(p1x, p1y, p1z, p2x, p2y, p2z);
        return sz[0] <= maxSide && sz[1] <= maxSide && sz[2] <= maxSide;
    }

    /** Natural projection distance along the player's gaze ray when dragging the second corner into open air. */
    public static double computeAirDragDistance(double eyeToAnchorDist, int maxSide) {
        double desired = Math.max(2.5, eyeToAnchorDist) + Math.min(6.0, maxSide * 0.45);
        return Math.clamp(desired, 3.0, maxSide + 6.0);
    }

    public static int rotatedSizeX(int sizeX, int sizeZ, int rotationSteps) {
        return (normalizeRotation(rotationSteps) % 2 == 0) ? sizeX : sizeZ;
    }

    public static int rotatedSizeZ(int sizeX, int sizeZ, int rotationSteps) {
        return (normalizeRotation(rotationSteps) % 2 == 0) ? sizeZ : sizeX;
    }

    /**
     * Rotates a local {@code (rx, ry, rz)} block coordinate inside {@code [0..sizeX-1] × [0..sizeY-1] × [0..sizeZ-1]}
     * clockwise around the Y axis by {@code rotationSteps * 90°}, matching Minecraft's {@code Rotation}.
     */
    public static int[] rotateLocal(int rx, int ry, int rz, int sizeX, int sizeZ, int rotationSteps) {
        int rot = normalizeRotation(rotationSteps);
        return switch (rot) {
            case 1 -> new int[] {sizeZ - 1 - rz, ry, rx};
            case 2 -> new int[] {sizeX - 1 - rx, ry, sizeZ - 1 - rz};
            case 3 -> new int[] {rz, ry, sizeX - 1 - rx};
            default -> new int[] {rx, ry, rz};
        };
    }

    /**
     * Deterministic world origin {@code (minX, minY, minZ)} for deploying a rotated {@code rotSizeX × rotSizeY ×
     * rotSizeZ} region relative to the clicked block and face.
     */
    public static int[] computeDeployOrigin(
            int hitX,
            int hitY,
            int hitZ,
            int faceStepX,
            int faceStepY,
            int faceStepZ,
            int rotSizeX,
            int rotSizeY,
            int rotSizeZ) {
        int ax = hitX + faceStepX;
        int ay = hitY + faceStepY;
        int az = hitZ + faceStepZ;
        int oy = faceStepY < 0 ? (ay - Math.max(0, rotSizeY - 1)) : ay;
        return new int[] {ax - Math.max(0, rotSizeX) / 2, oy, az - Math.max(0, rotSizeZ) / 2};
    }
}
