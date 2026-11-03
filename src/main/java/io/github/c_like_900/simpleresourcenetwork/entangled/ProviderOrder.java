package io.github.c_like_900.simpleresourcenetwork.entangled;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

/** Stable order is independent of graph traversal order and temporary chunk availability. */
public final class ProviderOrder {
    public static final int MAX_PROVIDERS = 64;

    private ProviderOrder() {}

    public static <T> List<T> reconcile(List<T> saved, List<T> discovered) {
        var result = new ArrayList<>(new LinkedHashSet<>(saved.subList(0, Math.min(saved.size(), MAX_PROVIDERS))));
        var present = new LinkedHashSet<>(discovered);
        for (T entry : present) {
            if (result.contains(entry)) {
                continue;
            }
            if (result.size() == MAX_PROVIDERS) {
                int obsolete = -1;
                for (int i = result.size() - 1; i >= 0; i--) {
                    if (!present.contains(result.get(i))) {
                        obsolete = i;
                        break;
                    }
                }
                if (obsolete < 0) {
                    break;
                }
                result.remove(obsolete);
            }
            result.add(entry);
        }
        return List.copyOf(result);
    }

    public static <T> List<T> move(List<T> saved, int index, int delta) {
        if ((delta != -1 && delta != 1)
                || index < 0
                || index >= saved.size()
                || index + delta < 0
                || index + delta >= saved.size()) {
            return saved;
        }
        var moved = new ArrayList<>(saved);
        Collections.swap(moved, index, index + delta);
        return List.copyOf(moved);
    }
}
