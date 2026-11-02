package io.github.c_like_900.simpleresourcenetwork.generator;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/** Server balance settings. An existing selection keeps its saved required amount. */
public final class GeneratorConfig {
    public static final long DEFAULT_REQUIRED = 1_000_000_000L;
    public static final long MAX_REQUIRED = 1_000_000_000_000L;
    public static final int DEFAULT_CYCLE_TICKS = 20;
    public static final int DEFAULT_ENERGY_PER_ITEM = 256;
    public static final int MAX_CYCLE_TICKS = 72_000;
    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.LongValue REQUIRED;
    private static final ModConfigSpec.IntValue CYCLE_TICKS;
    private static final ModConfigSpec.IntValue ENERGY_PER_ITEM;
    private static final ModConfigSpec.BooleanValue NETWORK_ENERGY;
    private static final ModConfigSpec.ConfigValue<List<? extends String>> ITEM_OVERRIDES;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Permanent matter synthesizers. Existing investments retain their selected threshold.")
                .push("matterSynthesizer");
        REQUIRED = builder.defineInRange("requiredItems", DEFAULT_REQUIRED, 1L, MAX_REQUIRED);
        CYCLE_TICKS = builder.defineInRange("cycleTicks", DEFAULT_CYCLE_TICKS, 1, MAX_CYCLE_TICKS);
        ENERGY_PER_ITEM = builder.defineInRange("energyPerItem", DEFAULT_ENERGY_PER_ITEM, 1, 100_000);
        NETWORK_ENERGY = builder.define("allowNetworkEnergy", true);
        ITEM_OVERRIDES =
                builder.comment("Optional exact item thresholds: minecraft:cobblestone=1000000000.")
                        .defineListAllowEmpty(
                                "itemThresholds",
                                List.of(),
                                () -> "minecraft:cobblestone=1000000000",
                                GeneratorConfig::validOverride);
        builder.pop();
        SPEC = builder.build();
    }

    private GeneratorConfig() {}

    public static long threshold(ItemStack sample) {
        if (SPEC.isLoaded()) {
            String id = BuiltInRegistries.ITEM.getKey(sample.getItem()).toString();
            for (String entry : ITEM_OVERRIDES.get()) {
                int separator = entry.indexOf('=');
                if (separator > 0 && entry.substring(0, separator).equals(id)) {
                    return Long.parseLong(entry.substring(separator + 1));
                }
            }
            return REQUIRED.get();
        }
        return DEFAULT_REQUIRED;
    }

    public static int cycleTicks() {
        return SPEC.isLoaded() ? CYCLE_TICKS.get() : DEFAULT_CYCLE_TICKS;
    }

    public static int energyPerItem() {
        return SPEC.isLoaded() ? ENERGY_PER_ITEM.get() : DEFAULT_ENERGY_PER_ITEM;
    }

    public static boolean allowNetworkEnergy() {
        return !SPEC.isLoaded() || NETWORK_ENERGY.get();
    }

    private static boolean validOverride(Object value) {
        if (!(value instanceof String entry) || entry.length() > 256) {
            return false;
        }
        int separator = entry.indexOf('=');
        if (separator < 1 || Identifier.tryParse(entry.substring(0, separator)) == null) {
            return false;
        }
        try {
            long amount = Long.parseLong(entry.substring(separator + 1));
            return amount > 0 && amount <= MAX_REQUIRED;
        } catch (NumberFormatException invalidAmount) {
            return false;
        }
    }
}
