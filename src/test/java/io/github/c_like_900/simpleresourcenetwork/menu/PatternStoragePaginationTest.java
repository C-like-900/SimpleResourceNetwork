package io.github.c_like_900.simpleresourcenetwork.menu;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.stream.IntStream;

public final class PatternStoragePaginationTest {
    private static int checks;

    private static void check(boolean value, String message) {
        checks++;
        if (!value) {
            throw new AssertionError(message);
        }
    }

    private static PatternStoragePagination.Layout layout(int count, int page) {
        return PatternStoragePagination.measure(108, 54, IntStream.range(0, count).boxed().toList(), page);
    }

    public static void main(String[] args) {
        for (int patternCount : new int[] {0, 1, 8, 53}) {
            check(layout(patternCount, 0).pages() == 1, "no unnecessary page before 54 patterns");
            check(layout(patternCount, 1).page() == 0, "empty second page is inaccessible");
        }
        check(layout(54, 0).pages() == 2, "full first page opens space for next pattern");
        check(layout(55, 1).pages() == 2 && layout(55, 1).page() == 1, "second page holds the next pattern");
        check(layout(108, 2).pages() == 2 && layout(108, 2).page() == 1, "full capacity never offers third page");
        var sparse = PatternStoragePagination.measure(108, 54, List.of(107, 1, 75), 1);
        check(sparse.pages() == 1 && sparse.page() == 0, "sparse legacy storage fits one visible page");
        check(
                sparse.slotOrder().subList(0, 3).equals(List.of(1, 75, 107)),
                "sparse occupied backing slots remain visible");
        check(new HashSet<>(sparse.slotOrder()).size() == 108, "every backing slot represented exactly once");
        check(layout(53, 1).page() == 0, "removing patterns collapses obsolete second page");
        List<Integer> original = new ArrayList<>(List.of(77, 4));
        var saved = PatternStoragePagination.measure(108, 54, original, 0);
        original.clear();
        check(saved.slotOrder().getFirst() == 4, "layout owns an immutable stable snapshot");
        for (int count = 0; count <= 108; count++) {
            var plan = layout(count, 1);
            check(
                    plan.slotOrder().size() == 108 && new HashSet<>(plan.slotOrder()).size() == 108,
                    "no lost or duplicate slots at any capacity");
            check(plan.page() >= 0 && plan.page() < plan.pages(), "current page always valid");
        }
        System.out.println("Pattern storage pagination: " + checks + " checks passed");
    }
}
