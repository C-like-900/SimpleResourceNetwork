package io.github.c_like_900.simpleresourcenetwork.progression;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.*;

/** Server/world configuration. Invalid/unregistered costs fail closed, never become free purchases. */
public final class DevelopmentConfig {
    public static final ModConfigSpec SPEC;
    private static final Map<DevelopmentAttribute, ModConfigSpec.IntValue> MAX = new EnumMap<>(DevelopmentAttribute.class);
    private static final Map<String, ModConfigSpec.IntValue> EFFECTS = new HashMap<>();
    private static final Map<String, ModConfigSpec.ConfigValue<List<? extends String>>> COSTS = new HashMap<>();
    private static final Map<String, Integer> DEFAULT_EFFECTS = new HashMap<>();

    static {
        var b = new ModConfigSpec.Builder();
        b.comment("Independent permanent controller development. Levels 0..5; costs use item_id=count.",
                "Costs have 1..4 entries. Invalid/unknown item IDs disable that purchase.",
                "Existing legacy levels are retained even if maxLevel is lowered.")
                .push("development");
        for (DevelopmentAttribute branch : DevelopmentAttribute.values()) {
            MAX.put(branch, b.defineInRange(branch.key() + ".maxLevel",
                    branch.defaultMaximum(), 0, 5));
            for (int level = 1; level <= 5; level++) {
                COSTS.put(branch.key() + "." + level, b.defineList(
                        branch.key() + ".cost" + level, defaultCost(branch, level),
                        () -> "minecraft:iron_block=1", DevelopmentConfig::validCostEntry));
            }
        }
        table(b, "energyCapacity", new int[]{50_000,100_000,150_000,300_000,550_000,1_050_000}, 1, 1_000_000_000);
        table(b, "energyDiscount", new int[]{0,5,10,15,20,25}, 0, 25);
        table(b, "drawerDiscount", new int[]{0,15,30,45,60,75}, 0, 75);
        table(b, "patternCapacity", new int[]{9,18,27,27,27,27}, 1, 27);
        table(b, "interfaceBatch", new int[]{4,8,16,32,64,64}, 1, 65536);
        table(b, "drawerCapacity", new int[]{2048,8192,32768,131072,524288,2097152}, 1, 1_000_000_000);
        table(b, "transferInterval", new int[]{20,12,8,4,2,1}, 1, 1200);
        table(b, "transferBatch", new int[]{4,16,32,64,192,1728}, 1, 65536);
        table(b, "craftingInterval", new int[]{40,20,10,5,2,1}, 1, 1200);
        table(b, "craftingBatch", new int[]{4,16,32,64,192,1728}, 1, 65536);
        // Four effective speed steps preserve the old 5-tick interface at level zero.
        table(b, "interfaceInterval", new int[]{5,4,3,2,1,1}, 1, 1200);
        table(b, "wirelessDiscount", new int[]{0,20,40,60,75,90}, 0, 95);
        table(b, "wirelessRange", new int[]{16,24,32,48,64,96}, 16, 256);
        table(b, "terminalRange", new int[]{64,80,96,128,192,256}, 64, 1024);
        b.pop();
        SPEC = b.build();
    }

    private DevelopmentConfig() {}

    private static void table(ModConfigSpec.Builder b, String key, int[] values, int min, int max) {
        for (int i = 0; i < values.length; i++) {
            String path = "effects." + key + ".level" + i;
            EFFECTS.put(key + i, b.defineInRange(path, values[i], min, max));
            DEFAULT_EFFECTS.put(key + i, values[i]);
        }
    }

    public static int effect(String key, int level) {
        String entry = key + Math.clamp(level, 0, 5);
        return SPEC.isLoaded() ? EFFECTS.get(entry).get() : DEFAULT_EFFECTS.get(entry);
    }

    public static int maxLevel(DevelopmentAttribute branch) {
        return SPEC.isLoaded() ? MAX.get(branch).get() : branch.defaultMaximum();
    }

    public static List<ItemStack> cost(DevelopmentAttribute branch, int nextLevel) {
        if (nextLevel < 1 || nextLevel > maxLevel(branch)) throw new IllegalArgumentException("Invalid level");
        List<? extends String> entries = SPEC.isLoaded() ? COSTS.get(branch.key() + "." + nextLevel).get()
                : defaultCost(branch, nextLevel);
        if (entries.isEmpty() || entries.size() > 4) throw new IllegalArgumentException("Cost must contain 1..4 items");
        List<ItemStack> result = new ArrayList<>();
        for (String entry : entries) {
            if (!validCostEntry(entry)) throw new IllegalArgumentException("Invalid cost: " + entry);
            String[] parts = entry.split("=", -1);
            Identifier id = Identifier.parse(parts[0].trim());
            if (!BuiltInRegistries.ITEM.containsKey(id)) throw new IllegalArgumentException("Unknown item: " + id);
            ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(id), Integer.parseInt(parts[1].trim()));
            if (stack.isEmpty()) throw new IllegalArgumentException("Empty cost item");
            ItemStack existing = result.stream().filter(s -> ItemStack.isSameItemSameComponents(s, stack)).findFirst().orElse(null);
            if (existing == null) result.add(stack);
            else existing.grow(stack.getCount());
        }
        return List.copyOf(result);
    }

    public static boolean validCostEntry(Object value) {
        if (!(value instanceof String text) || text.length() > 160) return false;
        String[] parts = text.split("=", -1);
        if (parts.length != 2 || Identifier.tryParse(parts[0].trim()) == null) return false;
        try { int count = Integer.parseInt(parts[1].trim()); return count > 0 && count <= 1_000_000; }
        catch (NumberFormatException ignored) { return false; }
    }

    private static List<String> defaultCost(DevelopmentAttribute attribute, int level) {
        String material = switch (level) {
            case 1 -> "minecraft:iron_block=1";
            case 2 -> "minecraft:gold_block=2";
            case 3 -> "minecraft:diamond_block=1";
            case 4 -> "minecraft:netherite_ingot=1";
            default -> "minecraft:nether_star=1";
        };
        String secondary = switch (attribute.branch()) {
            case ENERGY -> "minecraft:redstone_block=" + (1 << level);
            case DRAWERS -> "minecraft:chest=" + (1 << level);
            case IMPORT, EXPORT -> "minecraft:hopper=" + (1 << (level - 1));
            case CRAFTING -> "minecraft:crafter=" + (1 << (level - 1));
            case INTERFACES -> "minecraft:comparator=" + (1 << level);
            case WIRELESS -> "minecraft:ender_pearl=" + (1 << level);
        };
        return List.of(material, secondary);
    }

    public static int effect(DevelopmentAttribute attribute, int level) {
        return effect(attribute.effectTable(), level);
    }

    public static String describe(DevelopmentAttribute attribute, int level) {
        int value = effect(attribute, level);
        return switch (attribute) {
            case ENERGY_CAPACITY -> String.format("%,d FE", value);
            case DRAWER_CAPACITY -> String.format("%,d предметов на ящик", value);
            case ENERGY_EFFICIENCY -> "Общий расход −" + value + "%";
            case DRAWER_EFFICIENCY -> "Расход ящиков −" + value + "%";
            case WIRELESS_EFFICIENCY -> "Расход связи −" + value + "%";
            case IMPORT_SPEED, EXPORT_SPEED, CRAFTING_SPEED, INTERFACE_SPEED -> "Операция раз в " + value + " т.";
            case IMPORT_BATCH, EXPORT_BATCH, CRAFTING_BATCH, INTERFACE_BATCH -> "До " + value + " предметов за операцию";
            case PATTERN_CAPACITY -> value + " слотов шаблонов";
            case LINK_RANGE, TERMINAL_RANGE -> value + " блоков";
        };
    }
}
