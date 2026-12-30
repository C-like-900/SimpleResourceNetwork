package io.github.c_like_900.simpleresourcenetwork.capsule;

import java.util.HashSet;
import java.util.Set;

/** Pure unit tests for 3-tier Quantum Capsule math, drag-selection clamping, blacklist, 90° bijection &amp; FE cost. */
public final class QuantumCapsuleMathTest {
    private static int checks;

    public static void main(String[] args) {
        // 1. Tier sanitization (3 / 9 / 15)
        check(QuantumCapsuleMath.sanitizeMaxSide(1) == 3, "tier clamps <= 3 to 3");
        check(QuantumCapsuleMath.sanitizeMaxSide(3) == 3, "small tier = 3");
        check(QuantumCapsuleMath.sanitizeMaxSide(9) == 9, "medium tier = 9");
        check(QuantumCapsuleMath.sanitizeMaxSide(15) == 15, "large tier = 15");
        check(QuantumCapsuleMath.sanitizeMaxSide(99) == 15, "caps max tier at 15");

        // 2. Drag-selection corner clamping across all 3 tiers (3x3, 9x9, 15x15)
        int[] c3 = QuantumCapsuleMath.clampSecondCorner(10, 64, 20, 30, 80, -10, QuantumCapsuleMath.TIER_SMALL_SIZE);
        check(c3[0] == 12 && c3[1] == 66 && c3[2] == 18, "3x3 drag clamps span to max ±2 around anchor");
        check(QuantumCapsuleMath.isSelectionWithinLimit(10, 64, 20, c3[0], c3[1], c3[2], 3), "clamped 3x3 is valid");
        int[] sz3 = QuantumCapsuleMath.boundsSize(10, 64, 20, c3[0], c3[1], c3[2]);
        check(sz3[0] == 3 && sz3[1] == 3 && sz3[2] == 3, "clamped 3x3 dimensions are 3x3x3");

        int[] c9 = QuantumCapsuleMath.clampSecondCorner(0, 64, 0, 20, 50, 5, QuantumCapsuleMath.TIER_MEDIUM_SIZE);
        check(c9[0] == 8 && c9[1] == 56 && c9[2] == 5, "9x9 drag clamps X/Y to ±8 while preserving Z=5");
        check(QuantumCapsuleMath.isSelectionWithinLimit(0, 64, 0, c9[0], c9[1], c9[2], 9), "clamped 9x9 is valid");

        int[] c15 = QuantumCapsuleMath.clampSecondCorner(0, 64, 0, -50, 100, 10, QuantumCapsuleMath.TIER_LARGE_SIZE);
        check(c15[0] == -14 && c15[1] == 78 && c15[2] == 10, "15x15 drag clamps to ±14 around anchor");
        int[] sz15 = QuantumCapsuleMath.boundsSize(0, 64, 0, c15[0], c15[1], c15[2]);
        check(sz15[0] == 15 && sz15[1] == 15 && sz15[2] == 11, "15x15 size computed accurately");

        double airDist = QuantumCapsuleMath.computeAirDragDistance(4.0, 9);
        check(airDist >= 6.0 && airDist <= 15.0, "open-air drag projection stays within ergonomic reach");

        // 3. Blacklist enforces unbreakable/admin blocks while explicitly allowing End Portal Frames & Spawners!
        check(QuantumCapsuleMath.isBlacklistedBlockId("minecraft:bedrock"), "bedrock blacklisted");
        check(QuantumCapsuleMath.isBlacklistedBlockId("minecraft:barrier"), "barrier blacklisted");
        check(QuantumCapsuleMath.isBlacklistedBlockId("minecraft:command_block"), "command_block blacklisted");
        check(QuantumCapsuleMath.isBlacklistedBlockId("minecraft:structure_block"), "structure_block blacklisted");
        check(QuantumCapsuleMath.isBlacklistedBlockId("minecraft:jigsaw"), "jigsaw blacklisted");
        check(QuantumCapsuleMath.isBlacklistedBlockId("minecraft:light"), "light blacklisted");
        check(QuantumCapsuleMath.isBlacklistedBlockId("minecraft:moving_piston"), "moving_piston blacklisted");
        check(!QuantumCapsuleMath.isBlacklistedBlockId("minecraft:end_portal_frame"), "end_portal_frame allowed");
        check(!QuantumCapsuleMath.isBlacklistedBlockId("minecraft:end_portal"), "end_portal allowed");
        check(!QuantumCapsuleMath.isBlacklistedBlockId("minecraft:spawner"), "spawner allowed");
        check(!QuantumCapsuleMath.isBlacklistedBlockId("minecraft:chest"), "chest allowed");
        check(!QuantumCapsuleMath.isBlacklistedBlockId("simple_resource_network:controller"), "SRN blocks allowed");

        // 4. Rotation bijection & 4x90° identity across asymmetric 5x3x11 dimensions
        int sx = 5;
        int sy = 3;
        int sz = 11;
        for (int rot = 0; rot < 4; rot++) {
            int rsx = QuantumCapsuleMath.rotatedSizeX(sx, sz, rot);
            int rsz = QuantumCapsuleMath.rotatedSizeZ(sx, sz, rot);
            Set<String> seen = new HashSet<>();
            for (int x = 0; x < sx; x++) {
                for (int y = 0; y < sy; y++) {
                    for (int z = 0; z < sz; z++) {
                        int[] p = QuantumCapsuleMath.rotateLocal(x, y, z, sx, sz, rot);
                        check(p[0] >= 0 && p[0] < rsx, "rot X in bounds");
                        check(p[1] == y, "rot Y invariant");
                        check(p[2] >= 0 && p[2] < rsz, "rot Z in bounds");
                        check(seen.add(p[0] + "," + p[1] + "," + p[2]), "rotation is bijective");
                    }
                }
            }
            check(seen.size() == sx * sy * sz, "every cell mapped uniquely for rot=" + rot);
        }

        int cx = 1;
        int cy = 2;
        int cz = 9;
        int curSX = sx;
        int curSZ = sz;
        for (int step = 0; step < 4; step++) {
            int[] next = QuantumCapsuleMath.rotateLocal(cx, cy, cz, curSX, curSZ, 1);
            int tmp = curSX;
            curSX = curSZ;
            curSZ = tmp;
            cx = next[0];
            cy = next[1];
            cz = next[2];
        }
        check(cx == 1 && cy == 2 && cz == 9, "4x CLOCKWISE_90 returns identity");

        // 5. Deploy origin & energy pricing
        int[] depUp = QuantumCapsuleMath.computeDeployOrigin(10, 64, 20, 0, 1, 0, 5, 3, 5);
        check(depUp[0] == 8 && depUp[1] == 65 && depUp[2] == 18, "deploy UP rests on top of clicked block");
        int[] depDown = QuantumCapsuleMath.computeDeployOrigin(10, 70, 20, 0, -1, 0, 5, 3, 5);
        check(depDown[0] == 8 && depDown[1] == 67 && depDown[2] == 18, "deploy DOWN hangs cleanly under ceiling");

        check(QuantumCapsuleMath.captureEnergyCost(0) == 0, "0 blocks = 0 FE");
        check(QuantumCapsuleMath.captureEnergyCost(1) == 500, "1 block hits minimum 500 FE");
        check(QuantumCapsuleMath.captureEnergyCost(12) == 3000, "12 End Portal frames = 3,000 FE");
        check(
                QuantumCapsuleMath.captureEnergyCost(10000, QuantumCapsuleMath.TIER_LARGE_ENERGY)
                        == QuantumCapsuleMath.TIER_LARGE_ENERGY,
                "capped at tier max FE");

        System.out.println("QuantumCapsuleMathTest: " + checks + " checks passed");
    }

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("QuantumCapsuleMathTest FAILED: " + msg);
        }
    }
}
