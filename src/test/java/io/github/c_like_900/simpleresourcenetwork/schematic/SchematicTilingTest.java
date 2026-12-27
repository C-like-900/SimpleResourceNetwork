package io.github.c_like_900.simpleresourcenetwork.schematic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Pure unit tests for 3D Pattern Tiling geometry, bounds, total-size Controller gating, negative-gap overlap math, and
 * `.nbt` filename/SHA-256 sanitization.
 */
public final class SchematicTilingTest {
    private static int assertions;

    public static void main(String[] args) {
        rotationAndMirrorCoordinates();
        threeAxisTilingBoundsAndOverlap();
        tilingTotalSizeGating();
        filenameAndShaValidation();
        scannerSelectionNudgeMath();
        System.out.println("SchematicTiling: " + assertions + " checks passed");
    }

    private static void rotationAndMirrorCoordinates() {
        BlockPos anchor = new BlockPos(10, 64, 20);
        // Raw 4x2x3 module: corner (0,0,0) and (3,1,2)
        BlueprintTransform identity = BlueprintTransform.IDENTITY;
        check(
                identity.toWorldPos(anchor, 4, 2, 3, 0, 0, 0, 0, 0, 0).equals(new BlockPos(10, 64, 20)),
                "identity origin");
        check(identity.toWorldPos(anchor, 4, 2, 3, 3, 1, 2, 0, 0, 0).equals(new BlockPos(13, 65, 22)), "identity far");

        // Rotate 90 CW: moduleSize becomes 3x2x4
        BlueprintTransform rot90 = identity.rotateClockwise();
        check(rot90.moduleSizeX(4, 3) == 3 && rot90.moduleSizeZ(4, 3) == 4, "90 deg swaps X and Z sizes");
        // (lx=0, lz=0) -> rx = rawZ-1-0 = 2, rz = 0
        check(rot90.toWorldPos(anchor, 4, 2, 3, 0, 0, 0, 0, 0, 0).equals(new BlockPos(12, 64, 20)), "rot90 origin");
        // (lx=3, lz=2) -> rx = 0, rz = 3
        check(rot90.toWorldPos(anchor, 4, 2, 3, 3, 1, 2, 0, 0, 0).equals(new BlockPos(10, 65, 23)), "rot90 far");

        // Alternating mirror along X on odd tiles
        BlueprintTransform altX = new BlueprintTransform(0, 0, 0, 2, 0, 0, 0, 0, 0, 0, 0, true, false);
        // Tile 0 (even): lx=0 -> wx = 10 + 0 = 10
        check(altX.toWorldPos(anchor, 4, 2, 3, 0, 0, 0, 0, 0, 0).equals(new BlockPos(10, 64, 20)), "altX tile 0");
        // Tile 1 (odd): lx=0 -> mirrored rx = 3 -> wx = 10 + 4 + 3 = 17
        check(altX.toWorldPos(anchor, 4, 2, 3, 0, 0, 0, 1, 0, 0).equals(new BlockPos(17, 64, 20)), "altX tile 1 flips");
        // Tile 2 (even): lx=0 -> wx = 10 + 8 + 0 = 18
        check(
                altX.toWorldPos(anchor, 4, 2, 3, 0, 0, 0, 2, 0, 0).equals(new BlockPos(18, 64, 20)),
                "altX tile 2 normal");
    }

    private static void threeAxisTilingBoundsAndOverlap() {
        BlockPos anchor = new BlockPos(100, 70, 200);
        // 5x4x5 module, extended -1/+2 on X (4 tiles), +1 on Y (2 tiles), -2/+1 on Z (4 tiles), gap = 0
        BlueprintTransform tiled = new BlueprintTransform(0, 0, 1, 2, 0, 1, 2, 1, 0, 0, 0, false, false);
        check(tiled.isTiled(), "repeats mark transform as tiled");
        check(tiled.tilesX() == 4 && tiled.tilesY() == 2 && tiled.tilesZ() == 4, "exact tile counts per axis");
        check(tiled.totalCopies() == 32, "total copies = 4*2*4");

        BlueprintTransform.TiledBounds bounds = tiled.computeBounds(anchor, 5, 4, 5);
        check(bounds.minX() == 95 && bounds.maxX() == 114 && bounds.totalX() == 20, "X bounds span 4x5=20");
        check(bounds.minY() == 70 && bounds.maxY() == 77 && bounds.totalY() == 8, "Y bounds span 2x4=8");
        check(bounds.minZ() == 190 && bounds.maxZ() == 209 && bounds.totalZ() == 20, "Z bounds span 4x5=20");
        check(bounds.totalVolume() == 3200L, "total tiled volume = 20*8*20");

        // Negative gap = -1 (shared 1-block corner pillar!): 5x4x5 repeated 3 times along X -> stride = 4 -> totalX =
        // 2*4 + 5 = 13!
        BlueprintTransform overlap = new BlueprintTransform(0, 0, 0, 2, 0, 0, 0, 0, -1, 0, 0, false, false);
        BlueprintTransform.TiledBounds ob = overlap.computeBounds(anchor, 5, 4, 5);
        check(ob.strideX() == 4 && ob.totalX() == 13, "gap -1 shares 1-block pillar: totalX = 13");
        // Verify end of tile 0 (lx=4) == start of tile 1 (lx=0)
        BlockPos tile0Right = overlap.toWorldPos(anchor, 5, 4, 5, 4, 0, 0, 0, 0, 0);
        BlockPos tile1Left = overlap.toWorldPos(anchor, 5, 4, 5, 0, 0, 0, 1, 0, 0);
        check(tile0Right.equals(tile1Left), "gap -1 overlaps tile0 right pillar with tile1 left pillar");

        // Positive gap = +2 (2-block corridor between copies): 5x4x5 repeated 2 times -> stride = 7 -> totalX = 7 + 5 =
        // 12
        BlueprintTransform spaced = new BlueprintTransform(0, 0, 0, 1, 0, 0, 0, 0, 2, 0, 0, false, false);
        check(spaced.computeBounds(anchor, 5, 4, 5).totalX() == 12, "positive gap +2 expands totalX to 12");

        // Adjust repeat via face helper
        BlueprintTransform grown =
                BlueprintTransform.IDENTITY.adjustRepeat(Direction.EAST, 3).adjustRepeat(Direction.UP, 2);
        check(grown.repeatPosX() == 3 && grown.repeatPosY() == 2, "adjustRepeat mutates matching face");
        check(grown.adjustRepeat(Direction.EAST, -10).repeatPosX() == 0, "adjustRepeat clamps cleanly at 0");
    }

    private static void tilingTotalSizeGating() {
        String fakeHash = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

        // 1. Non-tiled blueprint (1x1x1 copies) ALWAYS allowed at tiling level 0
        BlueprintData single =
                new BlueprintData(
                        "house", fakeHash, 40, 20, 40, 5000, true, BlockPos.ZERO, BlueprintTransform.IDENTITY, -1);
        check(SchematicLimits.fitsTilingLimit(0, single), "single non-tiled blueprint allowed at tiling lv 0");
        check(SchematicLimits.requiredTilingLevel(single) == 0, "non-tiled requires lv 0");

        // 2. Small tiled blueprint (10x10x10 module repeated 3x1x3 -> total 30x10x30 = 9,000 vol)
        BlueprintTransform smallTile = new BlueprintTransform(0, 0, 0, 2, 0, 0, 0, 2, 0, 0, 0, false, false);
        BlueprintData smallTiled =
                new BlueprintData("wall", fakeHash, 10, 10, 10, 400, true, BlockPos.ZERO, smallTile, -1);
        check(!SchematicLimits.fitsTilingLimit(0, smallTiled), "tiling strictly LOCKED at lv 0");
        check(SchematicLimits.fitsTilingLimit(1, smallTiled), "30x10x30 (9k vol) fits lv 1 (48 side / 32,768 vol)");
        check(SchematicLimits.requiredTilingLevel(smallTiled) == 1, "small tiled requires lv 1");

        // 3. Large total size (20x20x20 module repeated 3x1x3 -> total 60x20x60 = 72,000 vol): exceeds lv 1, fits lv 2
        BlueprintData mediumTiled =
                new BlueprintData("hall", fakeHash, 20, 20, 20, 3000, true, BlockPos.ZERO, smallTile, -1);
        check(!SchematicLimits.fitsTilingLimit(1, mediumTiled), "60x20x60 (72k vol) exceeds lv 1");
        check(SchematicLimits.fitsTilingLimit(2, mediumTiled), "60x20x60 (72k vol) fits lv 2 (96 side / 131,072 vol)");
        check(SchematicLimits.requiredTilingLevel(mediumTiled) == 2, "medium tiled requires lv 2");

        // 4. Huge total size (32x16x32 module repeated 4x1x4 -> total 128x16x128 = 262,144 vol): needs lv 3
        BlueprintTransform bigTile = new BlueprintTransform(0, 0, 0, 3, 0, 0, 0, 3, 0, 0, 0, false, false);
        BlueprintData hugeTiled =
                new BlueprintData("megabase", fakeHash, 32, 16, 32, 8000, true, BlockPos.ZERO, bigTile, -1);
        check(!SchematicLimits.fitsTilingLimit(2, hugeTiled), "128x16x128 (262k vol) exceeds lv 2");
        check(
                SchematicLimits.fitsTilingLimit(3, hugeTiled),
                "128x16x128 (262k vol) fits lv 3 (192 side / 524,288 vol)");
        check(SchematicLimits.requiredTilingLevel(hugeTiled) == 3, "huge tiled requires lv 3");

        // 5. Over absolute cap (>192 side or >524,288 vol) rejected at all levels
        BlueprintTransform giantTile = new BlueprintTransform(0, 0, 0, 8, 0, 0, 0, 8, 0, 0, 0, false, false);
        BlueprintData tooBig =
                new BlueprintData("city", fakeHash, 32, 16, 32, 8000, true, BlockPos.ZERO, giantTile, -1);
        check(!SchematicLimits.fitsTilingLimit(3, tooBig), "288x16x288 exceeds max lv 3 cap");
        check(SchematicLimits.requiredTilingLevel(tooBig) == -1, "over-cap returns -1");
    }

    private static void filenameAndShaValidation() {
        check(
                SchematicNbtCodec.sanitizeFileName("Стена Базы v1.nbt").equals("Стена Базы v1"),
                "preserves Cyrillic, spaces and strips .nbt");
        check(
                SchematicNbtCodec.sanitizeFileName("../../etc/passwd").equals("etcpasswd"),
                "strips path traversal characters");
        check(SchematicNbtCodec.sanitizeFileName("   ").isEmpty(), "blank name becomes empty");
        check(
                SchematicNbtCodec.isValidSha256("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"),
                "accepts valid lowercase 64-char sha256");
        check(!SchematicNbtCodec.isValidSha256("not-a-hash"), "rejects malformed sha256");
        check(
                !SchematicNbtCodec.isValidSha256("0123456789ABCDEF0123456789abcdef0123456789abcdef0123456789abcdef"),
                "rejects uppercase");
    }

    private static void scannerSelectionNudgeMath() {
        ScannerSelectionData sel =
                new ScannerSelectionData(
                        true, new BlockPos(10, 64, 10), true, new BlockPos(14, 67, 14), "minecraft:overworld", false);
        check(
                sel.sizeX() == 5 && sel.sizeY() == 4 && sel.sizeZ() == 5 && sel.volume() == 100L,
                "initial scanner volume");
        ScannerSelectionData nudgedEast = sel.nudgeFace(Direction.EAST, 3);
        check(nudgedEast.maxPos().getX() == 17 && nudgedEast.sizeX() == 8, "nudge EAST expands maxX");
        ScannerSelectionData nudgedWest = nudgedEast.nudgeFace(Direction.WEST, 2);
        check(nudgedWest.minPos().getX() == 8 && nudgedWest.sizeX() == 10, "nudge WEST expands minX outward");
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) {
            throw new AssertionError("SchematicTilingTest: " + message);
        }
    }
}
