package io.github.c_like_900.simpleresourcenetwork.relay;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.ArrayList;
import java.util.List;

/** Server-owned prices. Every stage requires 3..9 ordinary material entries. */
public final class RelayConfig {
    public static final ModConfigSpec SPEC;
    private static final List<ModConfigSpec.ConfigValue<List<? extends String>>> COSTS = new ArrayList<>();

    static {
        var builder = new ModConfigSpec.Builder();
        builder.comment(
                        "Each relay retains its own 1/2/4/8 connection capacity. Costs require 3..9 distinct items;"
                                + " invalid prices disable purchasing.")
                .push("relay");
        for (int stage = 1; stage <= RelayProgression.MAX_LEVEL; stage++) {
            COSTS.add(
                    builder.defineList(
                            "cost" + stage, defaults(stage), () -> "minecraft:iron_ingot=1", RelayConfig::validEntry));
        }
        builder.pop();
        SPEC = builder.build();
    }

    private RelayConfig() {}

    public static List<ItemStack> cost(int stage) {
        if (stage < 1 || stage > RelayProgression.MAX_LEVEL) {
            throw new IllegalArgumentException("Invalid relay stage");
        }
        List<? extends String> entries = SPEC.isLoaded() ? COSTS.get(stage - 1).get() : defaults(stage);
        if (entries.size() < 3 || entries.size() > 9) {
            throw new IllegalArgumentException("Relay price must have 3..9 materials");
        }
        var distinct = new java.util.HashSet<Identifier>();
        List<ItemStack> result = new ArrayList<>();
        for (String entry : entries) {
            if (!validEntry(entry)) {
                throw new IllegalArgumentException("Invalid relay price entry");
            }
            String[] parts = entry.split("=", -1);
            Identifier id = Identifier.parse(parts[0].trim());
            if (!BuiltInRegistries.ITEM.containsKey(id) || !distinct.add(id)) {
                throw new IllegalArgumentException("Unknown or repeated material");
            }
            ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(id));
            int amount = Integer.parseInt(parts[1].trim());
            if (stack.isEmpty() || amount > stack.getMaxStackSize()) {
                throw new IllegalArgumentException("Relay material exceeds stack size");
            }
            result.add(stack.copyWithCount(amount));
        }
        return List.copyOf(result);
    }

    private static boolean validEntry(Object value) {
        if (!(value instanceof String text)) {
            return false;
        }
        String[] parts = text.split("=", -1);
        if (parts.length != 2 || Identifier.tryParse(parts[0].trim()) == null) {
            return false;
        }
        try {
            int amount = Integer.parseInt(parts[1].trim());
            return amount > 0 && amount <= 64;
        } catch (NumberFormatException invalid) {
            return false;
        }
    }

    private static List<String> defaults(int stage) {
        return switch (stage) {
            case 1 -> List.of("minecraft:iron_ingot=8", "minecraft:redstone=8", "minecraft:quartz=4");
            case 2 ->
                    List.of(
                            "minecraft:gold_ingot=8",
                            "minecraft:diamond=4",
                            "minecraft:ender_pearl=4",
                            "minecraft:obsidian=8",
                            "minecraft:glowstone_dust=8");
            case 3 ->
                    List.of(
                            "minecraft:netherite_ingot=2",
                            "minecraft:ender_eye=8",
                            "minecraft:diamond=8",
                            "minecraft:echo_shard=4",
                            "minecraft:amethyst_shard=16",
                            "minecraft:crying_obsidian=8",
                            "simple_resource_network:antimatter=2");
            default -> throw new IllegalArgumentException("Invalid relay stage");
        };
    }
}
