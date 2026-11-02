package io.github.c_like_900.simpleresourcenetwork.terminal;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Server-owned terminal balance. Invalid or unregistered costs disable a purchase instead of making it free. */
public final class TerminalConfig {
    public static final ModConfigSpec SPEC;
    private static final Map<String, ModConfigSpec.ConfigValue<List<? extends String>>> COSTS = new HashMap<>();
    private static final ModConfigSpec.IntValue INTERVAL;
    private static final ModConfigSpec.IntValue OPERATION_ENERGY;
    private static final ModConfigSpec.BooleanValue ENABLED;

    static {
        var builder = new ModConfigSpec.Builder();
        builder.comment(
                        "Permanent development stored on each terminal item. Independent upgrades have fixed maxima.",
                        "Costs are item_id=count. Every entry must fit the item's ordinary stack limit; use repeated"
                                + " entries.")
                .push("terminal");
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
        if (entries.isEmpty() || entries.size() > 16) {
            throw new IllegalArgumentException("Terminal cost must contain 1..16 entries");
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
