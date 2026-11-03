package io.github.c_like_900.simpleresourcenetwork.antimatter;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Saved condensers retain their item threshold; the bounded processing rate can change live. */
public final class AntimatterConfig {
    public static final long DEFAULT_REQUIRED = 4096;
    public static final long MAX_REQUIRED = 1_000_000_000L;
    public static final int DEFAULT_ITEMS_PER_TICK = 16;
    public static final int MAX_ITEMS_PER_TICK = 4096;
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.LongValue REQUIRED;
    private static final ModConfigSpec.IntValue ITEMS_PER_TICK;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Any inserted item is destroyed, including its components and contents.")
                .push("antimatterCondenser");
        REQUIRED = builder.defineInRange("requiredItems", DEFAULT_REQUIRED, 1L, MAX_REQUIRED);
        ITEMS_PER_TICK = builder.defineInRange("itemsPerTick", DEFAULT_ITEMS_PER_TICK, 1, MAX_ITEMS_PER_TICK);
        builder.pop();
        SPEC = builder.build();
    }

    private AntimatterConfig() {}

    public static long requiredItems() {
        return SPEC.isLoaded() ? REQUIRED.get() : DEFAULT_REQUIRED;
    }

    public static int itemsPerTick() {
        return SPEC.isLoaded() ? ITEMS_PER_TICK.get() : DEFAULT_ITEMS_PER_TICK;
    }
}
