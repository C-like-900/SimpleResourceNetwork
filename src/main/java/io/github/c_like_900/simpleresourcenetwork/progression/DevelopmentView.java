package io.github.c_like_900.simpleresourcenetwork.progression;

import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Small server-authoritative GUI snapshot; no resource availability is computed during rendering. */
public record DevelopmentView(
        int level,
        int maximum,
        String currentEffect,
        String nextEffect,
        List<Cost> costs,
        boolean affordable,
        String availability) {
    public DevelopmentView {
        costs = List.copyOf(costs);
    }

    public record Cost(ItemStack item, int required, int available) {
        public Cost {
            item = item.copyWithCount(1);
        }
    }
}
