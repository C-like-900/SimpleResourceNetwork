package io.github.c_like_900.simpleresourcenetwork.pipe;

/** Pure unit checks for pipe channel bitmasks, Universal Pipe branching rules, modes, and scaled FE drain math. */
public final class PipeLogicTest {
    private static int assertions;

    public static void main(String[] args) {
        channelMasksAndConnections();
        faceModesAndProgressionLocks();
        throughputAndIntervalScaling();
        scaledEnergyDrain();
        System.out.println("PipeLogicTest: " + assertions + " checks passed");
    }

    private static void channelMasksAndConnections() {
        check(PipeChannel.COUNT == 7, "seven distinct resource channels exist");
        check(PipeType.values().length == 8, "eight physical pipe variants exist");
        check(PipeType.UNIVERSAL.channelMask() == PipeChannel.ALL_MASK, "universal pipe carries every channel bit");

        for (PipeType a : PipeType.values()) {
            check(a.connectsTo(a), "every pipe connects to its own type: " + a);
            check(a.connectsTo(PipeType.UNIVERSAL) && PipeType.UNIVERSAL.connectsTo(a), "universal connects to " + a);
            if (!a.isUniversal()) {
                check(a.channels().size() == 1, "specialized pipe carries exactly one channel: " + a);
                for (PipeType b : PipeType.values()) {
                    if (!b.isUniversal() && a != b) {
                        check(!a.connectsTo(b), "different specialized pipes never merge: " + a + " vs " + b);
                    }
                }
            }
        }
    }

    private static void faceModesAndProgressionLocks() {
        // Without pull unlocked, cycling skips PULL cleanly
        check(PipeFaceMode.PASSIVE.next(false) == PipeFaceMode.EXTRACT, "passive -> extract");
        check(PipeFaceMode.EXTRACT.next(false) == PipeFaceMode.DISABLED, "extract -> disabled when pull locked");
        check(PipeFaceMode.DISABLED.next(false) == PipeFaceMode.PASSIVE, "disabled -> passive");
        // With pull unlocked, cycling exposes PULL
        check(PipeFaceMode.EXTRACT.next(true) == PipeFaceMode.PULL, "extract -> pull when unlocked");
        check(PipeFaceMode.PULL.next(true) == PipeFaceMode.DISABLED, "pull -> disabled");

        check(PipeRedstoneMode.ALWAYS.allows(false) && PipeRedstoneMode.ALWAYS.allows(true), "ALWAYS ignores redstone");
        check(PipeRedstoneMode.HIGH.allows(true) && !PipeRedstoneMode.HIGH.allows(false), "HIGH requires signal");
        check(PipeRedstoneMode.LOW.allows(false) && !PipeRedstoneMode.LOW.allows(true), "LOW requires no signal");
    }

    private static void throughputAndIntervalScaling() {
        int prevInterval = Integer.MAX_VALUE;
        for (int lv = 0; lv <= 5; lv++) {
            int interval = PipeEnergyCalculator.intervalTicks(lv);
            check(interval < prevInterval && interval >= 1, "interval strictly decreases at speed lv " + lv);
            prevInterval = interval;
        }
        check(PipeEnergyCalculator.intervalTicks(0) == 20, "autonomous base interval is 20 ticks");
        check(PipeEnergyCalculator.intervalTicks(5) == 1, "max speed runs every tick");

        for (PipeChannel ch : PipeChannel.values()) {
            long prev = 0L;
            for (int lv = 0; lv <= 5; lv++) {
                long amount = PipeEnergyCalculator.transferAmount(ch, lv);
                check(amount > prev, "throughput strictly increases for " + ch + " at lv " + lv);
                prev = amount;
            }
        }
        check(PipeEnergyCalculator.itemBatch(0) == 4 && PipeEnergyCalculator.itemBatch(5) == 64, "item batch 4..64");
    }

    private static void scaledEnergyDrain() {
        check(
                PipeEnergyCalculator.branchDrain(0, 0, 0, 0, 0) == 0
                        && PipeEnergyCalculator.branchDrain(0, 0, 0, 0, 10) == 0,
                "zero pipe upgrades always cost 0 FE/t");
        int speed1 = PipeEnergyCalculator.branchDrain(1, 0, 0, 0, 1);
        int speed3 = PipeEnergyCalculator.branchDrain(3, 0, 0, 0, 1);
        int speed3Throughput2 = PipeEnergyCalculator.branchDrain(3, 2, 0, 0, 1);
        int withPull = PipeEnergyCalculator.branchDrain(3, 2, 1, 0, 1);
        int withSmart = PipeEnergyCalculator.branchDrain(3, 2, 1, 1, 1);
        int moreEndpoints = PipeEnergyCalculator.branchDrain(3, 2, 1, 1, 4);

        check(speed1 > 0, "first upgrade adds positive FE drain");
        check(speed3 > speed1, "higher speed level increases FE drain");
        check(speed3Throughput2 > speed3, "adding throughput upgrade increases FE drain");
        check(withPull > speed3Throughput2, "unlocking pull mode increases FE drain");
        check(withSmart > withPull, "unlocking smart logistics increases FE drain");
        check(moreEndpoints > withSmart, "more active endpoints increase FE drain");
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) {
            throw new AssertionError("PipeLogicTest: " + message);
        }
    }
}
