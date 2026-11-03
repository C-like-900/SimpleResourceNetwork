package io.github.c_like_900.simpleresourcenetwork.entangled;

import java.util.List;
import java.util.stream.IntStream;

public final class ProviderOrderTest {
    private static int checks;

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        var nine = IntStream.range(0, 9).boxed().toList();
        var order = ProviderOrder.reconcile(List.of(), nine);
        check(order.equals(nine), "nine discovered pedestal addresses are distinct and ordered");
        order = ProviderOrder.move(order, 8, -1);
        check(order.get(7) == 8 && order.get(8) == 7, "up moves exactly one supplier and preserves every other entry");
        order = ProviderOrder.move(order, 0, 1);
        check(order.get(0) == 1 && order.get(1) == 0, "down makes the previous second supplier first");
        check(ProviderOrder.move(order, 0, -1).equals(order), "first supplier cannot move above the list");
        check(ProviderOrder.move(order, 8, 1).equals(order), "last supplier cannot move below the list");
        check(ProviderOrder.move(order, -1, 1).equals(order), "invalid negative index is rejected");
        check(ProviderOrder.move(order, 0, 2).equals(order), "untrusted arbitrary deltas are rejected");
        check(
                ProviderOrder.reconcile(order, List.of()).equals(order),
                "temporarily unloaded graph retains its configured order");
        check(
                ProviderOrder.reconcile(order, List.of(8, 7, 6, 5, 4, 3, 2, 1, 0)).equals(order),
                "rescan order never overwrites a player reorder");
        check(
                ProviderOrder.reconcile(List.of(1, 1, 2), List.of(2, 3, 3)).equals(List.of(1, 2, 3)),
                "duplicate legacy addresses do not create duplicate deliveries");
        var full = IntStream.range(0, 64).boxed().toList();
        check(
                ProviderOrder.reconcile(List.of(), IntStream.range(0, 1000).boxed().toList()).size() == 64,
                "arbitrarily large discovery never exceeds provider bound");
        var replaced = ProviderOrder.reconcile(full, List.of(100));
        check(
                replaced.size() == 64 && replaced.getLast() == 100 && replaced.getFirst() == 0,
                "new provider reclaims the last unavailable address without disturbing priority");
        check(ProviderOrder.reconcile(full, full).equals(full), "full current list does not lose providers");
        check(
                ProviderOrder.reconcile(IntStream.range(0, 1000).boxed().toList(), List.of()).size() == 64,
                "malformed saved order is bounded");
        System.out.println("Entangled provider order: " + checks + " checks passed");
    }
}
