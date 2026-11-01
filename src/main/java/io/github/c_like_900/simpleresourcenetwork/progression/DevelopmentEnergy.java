package io.github.c_like_900.simpleresourcenetwork.progression;

/** Pure energy accounting shared by runtime and regression checks. */
public final class DevelopmentEnergy {
    private DevelopmentEnergy() {}
    public static double nodeDrain(int functionalNodes, int drawers, double drawerDiscount) {
        int nodes = Math.max(1, functionalNodes);
        return nodes * 2.0 - Math.clamp(drawers, 0, nodes) * 2.0 * Math.clamp(drawerDiscount, 0.0, 0.75);
    }
    public static int finalDrain(double baseDrain, double globalDiscount) {
        return (int) Math.clamp(Math.round(baseDrain * (1.0 - Math.clamp(globalDiscount, 0.0, 0.25))), 1L, Integer.MAX_VALUE);
    }
}
