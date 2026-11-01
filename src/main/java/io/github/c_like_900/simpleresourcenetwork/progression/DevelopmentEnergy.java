package io.github.c_like_900.simpleresourcenetwork.progression;

/** Pure energy accounting shared by runtime and regression checks. */
public final class DevelopmentEnergy {
    private static final double ENERGY_PER_NODE = 2.0;
    private static final double MAX_DRAWER_DISCOUNT = 0.75;
    private static final double MAX_GLOBAL_DISCOUNT = 0.25;

    private DevelopmentEnergy() {}

    public static double nodeDrain(int functionalNodes, int drawers, double drawerDiscount) {
        int nodes = Math.max(1, functionalNodes);
        return nodes * ENERGY_PER_NODE
                - Math.clamp(drawers, 0, nodes)
                        * ENERGY_PER_NODE
                        * Math.clamp(drawerDiscount, 0.0, MAX_DRAWER_DISCOUNT);
    }

    public static int finalDrain(double baseDrain, double globalDiscount) {
        return (int)
                Math.clamp(
                        Math.round(baseDrain * (1.0 - Math.clamp(globalDiscount, 0.0, MAX_GLOBAL_DISCOUNT))),
                        1L,
                        Integer.MAX_VALUE);
    }
}
