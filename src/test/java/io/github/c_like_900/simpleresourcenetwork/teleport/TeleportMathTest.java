package io.github.c_like_900.simpleresourcenetwork.teleport;

/** Pure unit tests for Stage VII — 1:1 Quantum Pads (2-second stand timer) &amp; FE Return Teleporter pricing. */
public final class TeleportMathTest {
    private static int checks;

    public static void main(String[] args) {
        check(TeleportMath.CHARGE_TICKS == 40, "exact 2.0s stand/hold charge = 40 ticks");
        check(TeleportMath.padEnergyCost(0.0, false) == 500, "pad minimum FE = 500");
        check(TeleportMath.padEnergyCost(100.0, false) == 900, "pad 100 blocks = 500 + 400 = 900 FE");
        check(TeleportMath.padEnergyCost(999_999.0, false) == 25_000, "pad same-dim capped at 25,000 FE");
        check(TeleportMath.padEnergyCost(10.0, true) == 35_000, "pad cross-dim = 35,000 FE");

        check(TeleportMath.returnEnergyCost(0.0, false) == 1_000, "return min FE = 1,000");
        check(TeleportMath.returnEnergyCost(500.0, false) == 5_000, "return 500 blocks = 1000 + 4000 = 5,000 FE");
        check(TeleportMath.returnEnergyCost(999_999.0, false) == 50_000, "return same-dim capped at 50,000 FE");
        check(TeleportMath.returnEnergyCost(10.0, true) == 65_000, "return cross-dim = 65,000 FE");

        check(Math.abs(TeleportMath.progressFraction(20) - 0.5) < 1e-6, "20/40 = 0.5");
        String bar = TeleportMath.formatChargeBar("Перенос", 20);
        check(bar.contains("█████░░░░░") && bar.contains("1.0с"), "charge bar formats 50% / 1.0s cleanly");

        System.out.println("TeleportMathTest: " + checks + " checks passed");
    }

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("TeleportMathTest FAILED: " + msg);
        }
    }
}
