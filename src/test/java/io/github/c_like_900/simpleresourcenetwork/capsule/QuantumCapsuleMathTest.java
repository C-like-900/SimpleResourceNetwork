package io.github.c_like_900.simpleresourcenetwork.capsule;

import java.util.HashSet;
import java.util.Set;

/** Pure unit tests for Stage V (Quantum Capsule math, blacklist, 90° bijection, origin bounds, and FE pricing). */
public final class QuantumCapsuleMathTest {
    private static int checks;

    public static void main(String[] args) {
        // 1. Size cycling & sanitization
        check(QuantumCapsuleMath.sanitizeSize(1) == 3, "sanitize clamps below 3 to 3");
        check(QuantumCapsuleMath.sanitizeSize(5) == 5, "sanitize keeps 5");
        check(QuantumCapsuleMath.sanitizeSize(6) == 7, "sanitize rounds up to next allowed odd size");
        check(QuantumCapsuleMath.sanitizeSize(99) == 9, "sanitize clamps max to 9");
        check(QuantumCapsuleMath.nextSize(3) == 5, "3 -> 5");
        check(QuantumCapsuleMath.nextSize(5) == 7, "5 -> 7");
        check(QuantumCapsuleMath.nextSize(7) == 9, "7 -> 9");
        check(QuantumCapsuleMath.nextSize(9) == 3, "9 wraps to 3");

        // 2. Blacklist enforces unbreakable/admin blocks while explicitly allowing End Portal Frames & Spawners!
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

        // 3. Rotation bijection & 4×90° identity across asymmetric 5×3×7 dimensions
        int sx = 5;
        int sy = 3;
        int sz = 7;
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

        // Verify 4 consecutive 90° clockwise steps return exact starting coordinate
        int cx = 1;
        int cy = 2;
        int cz = 5;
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
        check(cx == 1 && cy == 2 && cz == 5, "4x CLOCKWISE_90 returns identity");

        // 4. Capture & deploy origin math
        int[] capOrigin = QuantumCapsuleMath.computeCaptureOrigin(10, 64, 20, 5);
        check(capOrigin[0] == 8 && capOrigin[1] == 64 && capOrigin[2] == 18, "5x5x5 capture centered horizontally");

        int[] depUp = QuantumCapsuleMath.computeDeployOrigin(10, 64, 20, 0, 1, 0, 5, 3, 5);
        check(depUp[0] == 8 && depUp[1] == 65 && depUp[2] == 18, "deploy UP rests on top of clicked block");

        int[] depDown = QuantumCapsuleMath.computeDeployOrigin(10, 70, 20, 0, -1, 0, 5, 3, 5);
        check(depDown[0] == 8 && depDown[1] == 67 && depDown[2] == 18, "deploy DOWN hangs cleanly under ceiling");

        // 5. Energy pricing
        check(QuantumCapsuleMath.captureEnergyCost(0) == 0, "0 blocks = 0 FE");
        check(QuantumCapsuleMath.captureEnergyCost(1) == 500, "1 block hits minimum 500 FE");
        check(QuantumCapsuleMath.captureEnergyCost(12) == 3000, "12 End Portal frames = 3,000 FE");
        check(QuantumCapsuleMath.captureEnergyCost(10000) == QuantumCapsuleMath.MAX_STORED_ENERGY, "capped at max FE");

        System.out.println("QuantumCapsuleMathTest: " + checks + " checks passed");
    }

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("QuantumCapsuleMathTest FAILED: " + msg);
        }
    }
}
