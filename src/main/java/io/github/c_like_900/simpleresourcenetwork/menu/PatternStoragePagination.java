package io.github.c_like_900.simpleresourcenetwork.menu;

import java.util.*;

/** Presentation order only: no inventory contents are moved or copied to another slot. */
public final class PatternStoragePagination {
    public record Layout(int pages, int page, List<Integer> slotOrder) {
        public Layout {
            slotOrder = List.copyOf(slotOrder);
        }
    }

    private PatternStoragePagination() {}

    public static Layout measure(int totalSlots, int pageSize, List<Integer> occupied, int requestedPage) {
        if (totalSlots < 1 || pageSize < 1) {
            throw new IllegalArgumentException("Invalid storage size");
        }
        BitSet used = new BitSet(totalSlots);
        for (int slot : occupied) {
            if (slot < 0 || slot >= totalSlots || used.get(slot)) {
                throw new IllegalArgumentException("Invalid occupied slot");
            }
            used.set(slot);
        }
        List<Integer> order = new ArrayList<>(totalSlots);
        for (int i = used.nextSetBit(0); i >= 0; i = used.nextSetBit(i + 1)) {
            order.add(i);
        }
        for (int i = 0; i < totalSlots; i++) {
            if (!used.get(i)) {
                order.add(i);
            }
        }
        // The next empty page becomes available only when the preceding page is full.
        int capacityPages = (totalSlots + pageSize - 1) / pageSize;
        int pages = Math.min(capacityPages, used.cardinality() / pageSize + 1);
        return new Layout(pages, Math.clamp(requestedPage, 0, pages - 1), order);
    }
}
