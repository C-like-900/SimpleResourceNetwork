package io.github.c_like_900.simpleresourcenetwork.anchor;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server configuration for the Network Anchor chunk loader. */
public final class AnchorConfig {
    public static final int DEFAULT_BASE_ENERGY_PER_TICK = 80;
    public static final int MAX_BASE_ENERGY_PER_TICK = 100_000;
    public static final int DEFAULT_ENERGY_PER_CHUNK = 16;
    public static final int MAX_ENERGY_PER_CHUNK = 100_000;
    public static final int DEFAULT_QUADRATIC_STEP = 2;
    public static final int MAX_QUADRATIC_STEP = 10_000;
    public static final int DEFAULT_MAX_CHUNKS_PER_ANCHOR = 128;
    public static final int MAX_CHUNKS_LIMIT = 1024;

    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.IntValue BASE_ENERGY_PER_TICK;
    private static final ModConfigSpec.IntValue ENERGY_PER_CHUNK;
    private static final ModConfigSpec.IntValue QUADRATIC_STEP;
    private static final ModConfigSpec.IntValue MAX_CHUNKS_PER_ANCHOR;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Chunk loading energy scaling and limits for the Network Anchor.").push("networkAnchor");
        BASE_ENERGY_PER_TICK =
                builder.comment("Base FE/t cost whenever a Network Anchor keeps at least one chunk loaded.")
                        .defineInRange("baseEnergyPerTick", DEFAULT_BASE_ENERGY_PER_TICK, 0, MAX_BASE_ENERGY_PER_TICK);
        ENERGY_PER_CHUNK =
                builder.comment("Linear FE/t cost added for each force-loaded chunk.")
                        .defineInRange("energyPerChunk", DEFAULT_ENERGY_PER_CHUNK, 1, MAX_ENERGY_PER_CHUNK);
        QUADRATIC_STEP =
                builder.comment("Quadratic FE/t scaling factor multiplied by chunks * (chunks - 1).")
                        .defineInRange("quadraticStep", DEFAULT_QUADRATIC_STEP, 0, MAX_QUADRATIC_STEP);
        MAX_CHUNKS_PER_ANCHOR =
                builder.comment("Maximum number of network chunks a single Network Anchor can keep loaded.")
                        .defineInRange("maxChunksPerAnchor", DEFAULT_MAX_CHUNKS_PER_ANCHOR, 1, MAX_CHUNKS_LIMIT);
        builder.pop();
        SPEC = builder.build();
    }

    private AnchorConfig() {}

    public static int baseEnergyPerTick() {
        return SPEC.isLoaded() ? BASE_ENERGY_PER_TICK.get() : DEFAULT_BASE_ENERGY_PER_TICK;
    }

    public static int energyPerChunk() {
        return SPEC.isLoaded() ? ENERGY_PER_CHUNK.get() : DEFAULT_ENERGY_PER_CHUNK;
    }

    public static int quadraticStep() {
        return SPEC.isLoaded() ? QUADRATIC_STEP.get() : DEFAULT_QUADRATIC_STEP;
    }

    public static int maxChunksPerAnchor() {
        return SPEC.isLoaded() ? MAX_CHUNKS_PER_ANCHOR.get() : DEFAULT_MAX_CHUNKS_PER_ANCHOR;
    }
}
