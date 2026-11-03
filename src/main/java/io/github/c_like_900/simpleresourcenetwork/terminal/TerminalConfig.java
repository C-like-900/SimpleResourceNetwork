package io.github.c_like_900.simpleresourcenetwork.terminal;

import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentConfig;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Server-owned terminal balance. Invalid or unregistered costs disable a purchase instead of making it free. */
public final class TerminalConfig {
    public static final int MAX_UPGRADE_COST_ENTRIES = DevelopmentConfig.MAX_UPGRADE_COST_ENTRIES;
    public static final ModConfigSpec SPEC;
    private static final Map<String, ModConfigSpec.ConfigValue<List<? extends String>>> COSTS = new HashMap<>();
    private static final ModConfigSpec.IntValue INTERVAL;
    private static final ModConfigSpec.IntValue OPERATION_ENERGY;
    private static final ModConfigSpec.BooleanValue ENABLED;
    private static final ModConfigSpec.BooleanValue MIGRATE_LEGACY_COSTS;

    static {
        var builder = new ModConfigSpec.Builder();
        builder.comment(
                        "Permanent development stored on each terminal item. Independent upgrades have fixed maxima.",
                        "Costs are item_id=count with 1..9 entries. Every entry must fit the item's ordinary stack"
                                + " limit.")
                .push("terminal");
        MIGRATE_LEGACY_COSTS =
                builder.comment(
                                "Replace exact historical two-material default costs with the current balance on world"
                                        + " load.",
                                "Custom lists and saved terminal development are preserved. Set false to retain old"
                                        + " defaults.")
                        .define("migrateLegacyCosts", true);
        for (TerminalUpgrade upgrade : TerminalUpgrade.values()) {
            for (int level = 1; level <= upgrade.maxLevel(); level++) {
                COSTS.put(
                        upgrade.key() + level,
                        builder.defineList(
                                upgrade.key() + ".cost" + level,
                                defaults(upgrade, level),
                                () -> "minecraft:iron_ingot=1",
                                TerminalConfig::validEntry));
            }
        }
        ENABLED = builder.define("quantum.enabled", true);
        INTERVAL = builder.defineInRange("quantum.intervalTicks", 20, 1, 1200);
        OPERATION_ENERGY = builder.defineInRange("quantum.operationEnergy", 16, 0, 1_000_000);
        builder.pop();
        SPEC = builder.build();
    }

    private TerminalConfig() {}

    public static void onConfigLoading(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == SPEC) {
            migrateLegacyCosts();
        }
    }

    public static int migrateLegacyCosts() {
        if (!SPEC.isLoaded() || !MIGRATE_LEGACY_COSTS.get()) {
            return 0;
        }
        int changed = 0;
        for (TerminalUpgrade upgrade : TerminalUpgrade.values()) {
            for (int level = 1; level <= maxLevel(upgrade); level++) {
                var value = COSTS.get(upgrade.key() + level);
                if (value.get().equals(legacyDefaults(upgrade, level))) {
                    value.set(defaults(upgrade, level));
                    changed++;
                }
            }
        }
        if (changed > 0) {
            SPEC.save();
        }
        return changed;
    }

    public static int maxLevel(TerminalUpgrade upgrade) {
        return upgrade.maxLevel();
    }

    public static int ruleCapacity(int level) {
        return switch (level) {
            case 1 -> 1;
            case 2 -> 4;
            case 3 -> 9;
            default -> 0;
        };
    }

    public static boolean quantumEnabled() {
        return !SPEC.isLoaded() || ENABLED.get();
    }

    public static int intervalTicks() {
        return SPEC.isLoaded() ? INTERVAL.get() : 20;
    }

    public static int operationEnergy() {
        return SPEC.isLoaded() ? OPERATION_ENERGY.get() : 16;
    }

    public static List<ItemStack> cost(TerminalUpgrade upgrade, int targetLevel) {
        if (targetLevel < 1 || targetLevel > maxLevel(upgrade)) {
            throw new IllegalArgumentException("Invalid terminal upgrade target");
        }
        List<? extends String> entries =
                SPEC.isLoaded() ? COSTS.get(upgrade.key() + targetLevel).get() : defaults(upgrade, targetLevel);
        if (entries.isEmpty() || entries.size() > MAX_UPGRADE_COST_ENTRIES) {
            throw new IllegalArgumentException("Terminal cost must contain 1..9 entries");
        }
        List<ItemStack> result = new ArrayList<>();
        for (String entry : entries) {
            if (!validEntry(entry)) {
                throw new IllegalArgumentException("Invalid terminal cost entry");
            }
            String[] parts = entry.split("=", -1);
            Identifier id = Identifier.parse(parts[0].trim());
            if (!BuiltInRegistries.ITEM.containsKey(id)) {
                throw new IllegalArgumentException("Unknown terminal cost item");
            }
            var item = BuiltInRegistries.ITEM.getValue(id);
            ItemStack stack = new ItemStack(item);
            int amount = Integer.parseInt(parts[1].trim());
            if (stack.isEmpty() || amount > stack.getMaxStackSize()) {
                throw new IllegalArgumentException("Terminal cost entry exceeds the item's stack limit");
            }
            result.add(stack.copyWithCount(amount));
        }
        return List.copyOf(result);
    }

    public static Component describe(TerminalUpgrade upgrade, int targetLevel) {
        try {
            var text = Component.empty();
            for (ItemStack stack : cost(upgrade, targetLevel)) {
                if (!text.getString().isEmpty()) {
                    text.append(", ");
                }
                text.append(stack.getHoverName()).append(" × " + stack.getCount());
            }
            return text;
        } catch (IllegalArgumentException unavailable) {
            return Component.literal("Покупка отключена: неверная стоимость.");
        }
    }

    private static boolean validEntry(Object value) {
        if (!(value instanceof String text) || text.length() > 160) {
            return false;
        }
        String[] parts = text.split("=", -1);
        if (parts.length != 2 || Identifier.tryParse(parts[0].trim()) == null) {
            return false;
        }
        try {
            int amount = Integer.parseInt(parts[1].trim());
            return amount > 0 && amount <= 99;
        } catch (NumberFormatException invalid) {
            return false;
        }
    }

    private static List<String> defaults(TerminalUpgrade upgrade, int level) {
        List<String> result = new ArrayList<>(legacyDefaults(upgrade, level));
        result.addAll(
                switch (upgrade) {
                    case CRAFTING -> List.of("minecraft:redstone=4");
                    case PATTERNS -> List.of("minecraft:paper=8", "minecraft:quartz=4");
                    case JOBS -> List.of("minecraft:crafter=1", "minecraft:comparator=4", "minecraft:quartz=8");
                    case QUANTUM ->
                            switch (level) {
                                case 1 ->
                                        List.of(
                                                "minecraft:redstone=8",
                                                "minecraft:quartz=4",
                                                "minecraft:amethyst_shard=4");
                                case 2 ->
                                        List.of(
                                                "minecraft:redstone_block=4",
                                                "minecraft:quartz=8",
                                                "minecraft:amethyst_shard=8",
                                                "minecraft:obsidian=4",
                                                "simple_resource_network:antimatter=2");
                                case 3 ->
                                        List.of(
                                                "minecraft:diamond_block=1",
                                                "minecraft:redstone_block=8",
                                                "minecraft:quartz=16",
                                                "minecraft:amethyst_shard=16",
                                                "minecraft:obsidian=8",
                                                "minecraft:echo_shard=2",
                                                "simple_resource_network:antimatter=4");
                                default -> throw new IllegalArgumentException("Invalid quantum level");
                            };
                });
        return List.copyOf(result);
    }

    private static List<String> legacyDefaults(TerminalUpgrade upgrade, int level) {
        return switch (upgrade) {
            case CRAFTING -> List.of("minecraft:crafting_table=1", "minecraft:iron_ingot=8");
            case PATTERNS -> List.of("simple_resource_network:pattern_terminal=1", "minecraft:gold_ingot=4");
            case JOBS -> List.of("simple_resource_network:autocraft_terminal=1", "minecraft:redstone=8");
            case QUANTUM ->
                    switch (level) {
                        case 1 -> List.of("minecraft:ender_pearl=4", "minecraft:diamond=2");
                        case 2 -> List.of("minecraft:ender_eye=4", "minecraft:diamond=4");
                        case 3 -> List.of("minecraft:nether_star=1", "minecraft:ender_pearl=16");
                        default -> throw new IllegalArgumentException("Invalid quantum level");
                    };
        };
    }
}
