package io.github.c_like_900.simpleresourcenetwork.redstone;

/**
 * Pure, server- and unit-testable evaluator for all automatic Logic Beacon modes: network resource threshold/analog,
 * energy percentage with hysteresis, autocraft activity/stall, and player proximity.
 */
public final class LogicBeaconEvaluator {
    public record EvalResult(boolean powered, int signal, boolean nextHysteresisState) {
        public static final EvalResult OFF = new EvalResult(false, 0, false);
    }

    private LogicBeaconEvaluator() {}

    /** Evaluates RESOURCE mode against a live stored resource amount. */
    public static EvalResult evaluateResource(LogicBeaconConfig config, long storedAmount) {
        long safeStored = Math.max(0L, storedAmount);
        long threshold = Math.max(1L, config.threshold());
        if (config.analog()) {
            double ratio = Math.clamp(safeStored / (double) threshold, 0.0, 1.0);
            if (config.inverted()) {
                ratio = 1.0 - ratio;
            }
            int sig = analogSignal(ratio);
            return new EvalResult(sig > 0, sig, false);
        }
        boolean matched =
                config.compareOp() == LogicBeaconConfig.OP_AT_LEAST ? safeStored >= threshold : safeStored < threshold;
        if (config.inverted()) {
            matched = !matched;
        }
        int sig = matched ? config.strength() : 0;
        return new EvalResult(sig > 0, sig, false);
    }

    /**
     * Evaluates ENERGY_HYSTERESIS mode against total network energy (controller + energy cells). Latches ON when
     * percent &lt;= minPercent and stays ON until percent &gt;= maxPercent to prevent generator oscillation.
     */
    public static EvalResult evaluateEnergyHysteresis(
            LogicBeaconConfig config, long storedEnergy, long capacityEnergy, boolean prevLatched) {
        double ratio =
                capacityEnergy <= 0L ? 0.0 : Math.clamp(Math.max(0L, storedEnergy) / (double) capacityEnergy, 0.0, 1.0);
        int percent = (int) Math.round(ratio * 100.0);

        boolean nextLatched = prevLatched;
        if (percent <= config.minPercent()) {
            nextLatched = true;
        } else if (percent >= config.maxPercent()) {
            nextLatched = false;
        }

        if (config.analog()) {
            double outRatio = config.inverted() ? (1.0 - ratio) : ratio;
            int sig = analogSignal(outRatio);
            return new EvalResult(sig > 0, sig, nextLatched);
        }
        boolean out = config.inverted() ? !nextLatched : nextLatched;
        int sig = out ? config.strength() : 0;
        return new EvalResult(sig > 0, sig, nextLatched);
    }

    /** Evaluates AUTOCRAFT mode against active job and queued/waiting step counts. */
    public static EvalResult evaluateAutocraft(LogicBeaconConfig config, int activeJobs, int queuedSteps) {
        boolean matched =
                config.subMode() == LogicBeaconConfig.CRAFT_STALLED_OR_QUEUED ? queuedSteps > 0 : activeJobs > 0;
        if (config.inverted()) {
            matched = !matched;
        }
        int sig = matched ? config.strength() : 0;
        return new EvalResult(sig > 0, sig, false);
    }

    /**
     * Evaluates PLAYER_PROXIMITY mode given the nearest qualifying player distance ({@code Double.POSITIVE_INFINITY} if
     * none). In analog mode, signal scales smoothly from 15 at distance 0 down to 1 at the edge of radius.
     */
    public static EvalResult evaluatePlayerProximity(LogicBeaconConfig config, double nearestDistance) {
        double r = config.radius();
        boolean inRange = Double.isFinite(nearestDistance) && nearestDistance >= 0.0 && nearestDistance <= r;
        if (config.analog()) {
            double ratio = inRange ? Math.clamp(1.0 - (nearestDistance / Math.max(1.0, r)), 0.0, 1.0) : 0.0;
            if (config.inverted()) {
                ratio = 1.0 - ratio;
            }
            int sig = analogSignal(ratio);
            return new EvalResult(sig > 0, sig, false);
        }
        boolean out = config.inverted() ? !inRange : inRange;
        int sig = out ? config.strength() : 0;
        return new EvalResult(sig > 0, sig, false);
    }

    /**
     * Evaluates RADIO_RECEIVER mode against one or two wireless network radio channels ({@code 0..15}) with Direct,
     * AND, or OR combinator, analog/digital output, and optional inversion.
     */
    public static EvalResult evaluateRadioReceiver(LogicBeaconConfig config, int ch1Signal, int ch2Signal) {
        int s1 = Math.clamp(ch1Signal, 0, LogicBeaconConfig.MAX_STRENGTH);
        int s2 = Math.clamp(ch2Signal, 0, LogicBeaconConfig.MAX_STRENGTH);
        int combined =
                switch (config.radioLogicOp()) {
                    case LogicBeaconConfig.RADIO_OP_AND -> (s1 > 0 && s2 > 0) ? Math.min(s1, s2) : 0;
                    case LogicBeaconConfig.RADIO_OP_OR -> Math.max(s1, s2);
                    default -> s1;
                };
        if (config.analog()) {
            int out = config.inverted() ? (LogicBeaconConfig.MAX_STRENGTH - combined) : combined;
            return new EvalResult(out > 0, out, false);
        }
        boolean matched = combined > 0;
        if (config.inverted()) {
            matched = !matched;
        }
        int out = matched ? config.strength() : 0;
        return new EvalResult(out > 0, out, false);
    }

    /** Maps a normalized [0.0..1.0] fill ratio cleanly onto redstone strength 0..15. */
    public static int analogSignal(double ratio) {
        double clamped = Math.clamp(ratio, 0.0, 1.0);
        if (clamped <= 0.0) {
            return 0;
        }
        return Math.clamp((int) Math.round(clamped * 15.0), 1, 15);
    }
}
