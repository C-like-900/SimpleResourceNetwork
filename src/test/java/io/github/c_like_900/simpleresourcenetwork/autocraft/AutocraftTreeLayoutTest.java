package io.github.c_like_900.simpleresourcenetwork.autocraft;

import java.util.List;

/** Pure unit regression suite for AutocraftTreeLayout 3-tier dependency graph positioning and edge wiring. */
public final class AutocraftTreeLayoutTest {
    private static int checks;

    private AutocraftTreeLayoutTest() {}

    public static void main(String[] args) {
        testThreeTierTreeLayoutAndNonOverlap();
        testDirectRootToResourceWhenNoSubCrafts();
        System.out.println("AutocraftTreeLayoutTest: " + checks + " checks passed");
    }

    private static void testThreeTierTreeLayoutAndNonOverlap() {
        var roots = List.of(new AutocraftTreeLayout.NodeInput(0, AutocraftTreeLayout.TIER_ROOT, 0));
        var subs =
                List.of(
                        new AutocraftTreeLayout.NodeInput(1, AutocraftTreeLayout.TIER_SUBCRAFT, 0),
                        new AutocraftTreeLayout.NodeInput(2, AutocraftTreeLayout.TIER_SUBCRAFT, 1));
        var res =
                List.of(
                        new AutocraftTreeLayout.NodeInput(3, AutocraftTreeLayout.TIER_RESOURCE, 0),
                        new AutocraftTreeLayout.NodeInput(4, AutocraftTreeLayout.TIER_RESOURCE, 0),
                        new AutocraftTreeLayout.NodeInput(5, AutocraftTreeLayout.TIER_RESOURCE, 0));

        var g = AutocraftTreeLayout.compute(roots, subs, res);
        check(g.nodes().size() == 6, "all 6 nodes placed across 3 tiers");
        check(g.edges().size() == 5, "2 root->sub edges + 3 sub->resource edges = 5 edges");
        check(g.nodes().get(0).y() < g.nodes().get(1).y(), "sub-crafts sit strictly below root");
        check(g.nodes().get(1).y() < g.nodes().get(3).y(), "resources sit strictly below sub-crafts");

        // Verify zero AABB overlaps between any pair of nodes
        for (int i = 0; i < g.nodes().size(); i++) {
            var a = g.nodes().get(i);
            for (int j = i + 1; j < g.nodes().size(); j++) {
                var b = g.nodes().get(j);
                boolean overlap =
                        a.x() < b.x() + b.w()
                                && a.x() + a.w() > b.x()
                                && a.y() < b.y() + b.h()
                                && a.y() + a.h() > b.y();
                check(!overlap, "nodes " + a.id() + " and " + b.id() + " never overlap");
            }
        }
    }

    private static void testDirectRootToResourceWhenNoSubCrafts() {
        var roots = List.of(new AutocraftTreeLayout.NodeInput(0, AutocraftTreeLayout.TIER_ROOT, 0));
        var res =
                List.of(
                        new AutocraftTreeLayout.NodeInput(1, AutocraftTreeLayout.TIER_RESOURCE, 0),
                        new AutocraftTreeLayout.NodeInput(2, AutocraftTreeLayout.TIER_RESOURCE, 0));
        var g = AutocraftTreeLayout.compute(roots, List.of(), res);
        check(g.nodes().size() == 3, "3 nodes placed across 2 tiers");
        check(g.edges().size() == 2, "resources connect directly to root when no sub-crafts exist");
        check(g.edges().stream().allMatch(e -> e.parentIndex() == 0), "all resource edges parent to root node 0");
    }

    private static void check(boolean cond, String msg) {
        checks++;
        if (!cond) {
            throw new AssertionError("AutocraftTreeLayoutTest: " + msg);
        }
    }
}
