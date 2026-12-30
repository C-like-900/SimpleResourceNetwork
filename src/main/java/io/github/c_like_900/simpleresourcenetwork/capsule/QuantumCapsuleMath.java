package io.github.c_like_900.simpleresourcenetwork.capsule;

import java.util.Locale;
import java.util.Set;

/**
 * Pure, Minecraft-independent math &amp; safety rules for the Quantum Capsule (Stage V — Spatial Relocator).
 *
 * <p>Covers capture cube sizes ({@code 3×3×3 .. 9×9×9}), clockwise 90° coordinate transforms matching Minecraft's
 * {@code Rotation}, deterministic capture/deploy origin placement, FE cost formulas, and the strict unbreakable/admin
 * block blacklist (explicitly allowing {@code minecraft:spawner}, {@code minecraft:end_portal_frame}, and {@code
 * minecraft:end_portal}).
 */
public final class QuantumCapsuleMath {
    public static final int[] ALLOWED_SIZES = {3, 5, 7, 9};
    public static final int MIN_SIZE = 3;
    public static final int MAX_SIZE = 9;
    public static final int DEFAULT_SIZE = 5;

    public static final int MAX_STORED_ENERGY = 500_000;
    public static final int FACTORY_ENERGY = 50_000;
    public static final int FE_PER_CAPTURED_BLOCK = 250;
    public static final int MIN_CAPTURE_ENERGY = 500;
    public static final int PASSIVE_RECHARGE_PER_SECOND = 10_000;
    public static final int MAX_PAYLOAD_BYTES = 512 * 1024;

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

    public static int sanitizeSize(int size) {
        for (int allowed : ALLOWED_SIZES) {
            if (size <= allowed) {
                return allowed;
            }
        }
        return MAX_SIZE;
    }

    public static int nextSize(int current) {
        int s = sanitizeSize(current);
        for (int i = 0; i < ALLOWED_SIZES.length; i++) {
            if (ALLOWED_SIZES[i] == s) {
                return ALLOWED_SIZES[(i + 1) % ALLOWED_SIZES.length];
            }
        }
        return DEFAULT_SIZE;
    }

    public static int normalizeRotation(int steps) {
        return Math.floorMod(steps, 4);
    }

    public static int rotationDegrees(int steps) {
        return normalizeRotation(steps) * 90;
    }

    public static int captureEnergyCost(int blockCount) {
        if (blockCount <= 0) {
            return 0;
        }
        long cost = (long) blockCount * FE_PER_CAPTURED_BLOCK;
        return (int) Math.min(MAX_STORED_ENERGY, Math.max(MIN_CAPTURE_ENERGY, cost));
    }

    public static boolean isBlacklistedBlockId(String blockId) {
        if (blockId == null || blockId.isBlank()) {
            return true;
        }
        return BLACKLISTED_BLOCKS.contains(blockId.trim().toLowerCase(Locale.ROOT));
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
     * Deterministic world origin {@code (minX, minY, minZ)} for capturing an {@code S×S×S} cube centered horizontally
     * on the aimed block with its bottom layer resting at {@code hitY}.
     */
    public static int[] computeCaptureOrigin(int hitX, int hitY, int hitZ, int size) {
        int s = sanitizeSize(size);
        int half = s / 2;
        return new int[] {hitX - half, hitY, hitZ - half};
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
