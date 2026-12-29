package io.github.c_like_900.simpleresourcenetwork.progression;

import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicLimits;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Server/world configuration. Invalid/unregistered costs fail closed, never become free purchases. */
public final class DevelopmentConfig {
    private static final int MAX_ATTRIBUTE_LEVEL = 5;
    public static final int MAX_UPGRADE_COST_ENTRIES = 9;
    private static final int MAX_COST_ENTRY_LENGTH = 160;
    private static final int MAX_COST_ITEM_COUNT = 1_000_000;
    private static final int MAX_STORAGE_CAPACITY = 1_000_000_000;
    private static final int MAX_OPERATION_INTERVAL_TICKS = 1200;
    private static final int MAX_TRANSFER_BATCH = 65536;

    public static final ModConfigSpec SPEC;
    private static final Map<DevelopmentAttribute, ModConfigSpec.IntValue> MAX_LEVELS =
            new EnumMap<>(DevelopmentAttribute.class);
    private static final Map<String, ModConfigSpec.IntValue> EFFECTS = new HashMap<>();
    private static final Map<String, ModConfigSpec.ConfigValue<List<? extends String>>> COSTS = new HashMap<>();
    private static final Map<String, Integer> DEFAULT_EFFECTS = new HashMap<>();
    private static final ModConfigSpec.BooleanValue MIGRATE_LEGACY_COSTS;

    static {
        var builder = new ModConfigSpec.Builder();
        builder.comment(
                        "Independent permanent controller development. Levels 0..5; costs use item_id=count.",
                        "Costs have 1..9 entries. Invalid/unknown item IDs disable that purchase.",
                        "Existing legacy levels are retained even if maxLevel is lowered.")
                .push("development");
        MIGRATE_LEGACY_COSTS =
                builder.comment(
                                "Replace exact historical two-material default costs with the current balance on world"
                                        + " load.",
                                "Custom lists and saved development levels are preserved. Set false to retain old"
                                        + " defaults.")
                        .define("migrateLegacyCosts", true);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            int maxBound =
                    switch (attribute) {
                        case PIPE_PULL_MODE,
                                PIPE_SMART_LOGISTICS,
                                STOCK_KEEPER,
                                PROJECTOR_SMART_BUILD,
                                DECONSTRUCTOR_XP ->
                                1;
                        case STORAGE_SLOTS, FLUID_VAULT_SLOTS, GAS_VAULT_SLOTS, RELAY_CONNECTIONS, PROJECTOR_TILING ->
                                3;
                        case PROJECTOR_RANGE, DECONSTRUCTOR_EFFICIENCY, DECONSTRUCTOR_SPEED -> 4;
                        case ESSENCE_COLLECT_RADIUS -> 2;
                        default -> MAX_ATTRIBUTE_LEVEL;
                    };
            MAX_LEVELS.put(
                    attribute,
                    builder.defineInRange(attribute.key() + ".maxLevel", attribute.defaultMaximum(), 0, maxBound));
            for (int level = 1; level <= MAX_ATTRIBUTE_LEVEL; level++) {
                COSTS.put(
                        attribute.key() + "." + level,
                        builder.defineList(
                                attribute.key() + ".cost" + level,
                                defaultCost(attribute, level),
                                () -> "minecraft:iron_block=1",
                                DevelopmentConfig::validCostEntry));
            }
        }
        // Each array lists effects for levels 0..5; keep the balance tables together for review.
        table(
                builder,
                "energyCapacity",
                new int[] {50_000, 100_000, 150_000, 300_000, 550_000, 1_050_000},
                1,
                MAX_STORAGE_CAPACITY);
        table(builder, "energyDiscount", new int[] {0, 5, 10, 15, 20, 25}, 0, 25);
        table(builder, "drawerDiscount", new int[] {0, 15, 30, 45, 60, 75}, 0, 75);
        table(builder, "patternCapacity", new int[] {9, 18, 27, 27, 27, 27}, 1, 27);
        table(builder, "interfaceBatch", new int[] {4, 8, 16, 32, 64, 64}, 1, MAX_TRANSFER_BATCH);
        table(
                builder,
                "drawerCapacity",
                new int[] {2048, 8192, 32768, 131072, 524288, 2097152},
                1,
                MAX_STORAGE_CAPACITY);
        table(builder, "transferInterval", new int[] {20, 12, 8, 4, 2, 1}, 1, MAX_OPERATION_INTERVAL_TICKS);
        table(builder, "transferBatch", new int[] {4, 16, 32, 64, 192, 1728}, 1, MAX_TRANSFER_BATCH);
        table(builder, "craftingInterval", new int[] {40, 20, 10, 5, 2, 1}, 1, MAX_OPERATION_INTERVAL_TICKS);
        table(builder, "craftingBatch", new int[] {4, 16, 32, 64, 192, 1728}, 1, MAX_TRANSFER_BATCH);
        // Four effective speed steps preserve the old 5-tick interface at level zero.
        table(builder, "interfaceInterval", new int[] {5, 4, 3, 2, 1, 1}, 1, MAX_OPERATION_INTERVAL_TICKS);
        table(builder, "wirelessDiscount", new int[] {0, 20, 40, 60, 75, 90}, 0, 95);
        table(builder, "wirelessRange", new int[] {16, 24, 32, 48, 64, 96}, 16, 256);
        table(builder, "terminalRange", new int[] {64, 80, 96, 128, 192, 256}, 64, 1024);
        table(builder, "storageSlots", new int[] {27, 36, 45, 54, 54, 54}, 27, 54);
        table(builder, "storageCellCapacity", new int[] {64, 256, 512, 1024, 2048, 4096}, 64, 4096);
        table(builder, "relayConnections", new int[] {1, 2, 4, 8, 8, 8}, 1, 8);
        table(builder, "synthesisIntervalPercent", new int[] {100, 80, 60, 40, 20, 5}, 1, 100);
        table(builder, "synthesisBatch", new int[] {1, 2, 4, 8, 16, 64}, 1, 64);
        table(builder, "synthesisDiscount", new int[] {0, 10, 20, 30, 40, 50}, 0, 90);
        table(builder, "condenserSpeed", new int[] {1, 2, 4, 8, 16, 32}, 1, 1024);
        table(builder, "condenserYield", new int[] {1, 2, 3, 4, 6, 8}, 1, 1024);
        table(builder, "gatewayDiscount", new int[] {0, 20, 40, 60, 75, 90}, 0, 95);
        table(
                builder,
                "energyCellCapacity",
                new int[] {1_000_000, 4_000_000, 16_000_000, 64_000_000, 256_000_000, 1_000_000_000},
                10_000,
                MAX_STORAGE_CAPACITY);
        table(
                builder,
                "energyCellTransfer",
                new int[] {4_000, 16_000, 64_000, 256_000, 1_000_000, 4_000_000},
                100,
                100_000_000);
        table(builder, "fluidDrawerBuckets", new int[] {32, 128, 512, 2_048, 8_192, 32_768}, 1, 1_000_000);
        table(builder, "fluidVaultSlots", new int[] {27, 36, 45, 54, 54, 54}, 27, 54);
        table(builder, "fluidVaultCellBuckets", new int[] {16, 64, 256, 1_024, 4_096, 16_384}, 1, 1_000_000);
        table(
                builder,
                "xpStorageCapacity",
                new int[] {10_000, 50_000, 250_000, 1_000_000, 5_000_000, 25_000_000},
                1_000,
                MAX_STORAGE_CAPACITY);
        table(
                builder,
                "sourceStorageCapacity",
                new int[] {50_000, 200_000, 1_000_000, 5_000_000, 25_000_000, 100_000_000},
                10_000,
                MAX_STORAGE_CAPACITY);
        table(
                builder,
                "soulStorageCapacity",
                new int[] {1_000, 4_000, 16_000, 64_000, 256_000, 1_000_000},
                100,
                MAX_STORAGE_CAPACITY);
        table(builder, "essenceCollectRadius", new int[] {3, 5, 7, 7, 7, 7}, 3, 15);
        table(builder, "gasDrawerBuckets", new int[] {64, 256, 1_024, 4_096, 16_384, 65_536}, 1, 1_000_000);
        table(builder, "gasVaultSlots", new int[] {27, 36, 45, 54, 54, 54}, 27, 54);
        table(builder, "gasVaultCellBuckets", new int[] {32, 128, 512, 2_048, 8_192, 32_768}, 1, 1_000_000);
        table(builder, "crafterEnergyTransfer", new int[] {0, 1_000, 4_000, 16_000, 64_000, 256_000}, 0, 10_000_000);
        table(builder, "pipeInterval", new int[] {20, 14, 8, 4, 2, 1}, 1, MAX_OPERATION_INTERVAL_TICKS);
        table(builder, "pipeThroughput", new int[] {4, 8, 16, 32, 48, 64}, 1, MAX_TRANSFER_BATCH);
        table(builder, "pipePullMode", new int[] {0, 1, 1, 1, 1, 1}, 0, 1);
        table(builder, "pipeSmartLogistics", new int[] {0, 1, 1, 1, 1, 1}, 0, 1);
        table(builder, "stockKeeper", new int[] {0, 1, 1, 1, 1, 1}, 0, 1);
        table(builder, "projectorSpeed", new int[] {1, 2, 4, 8, 16, 32}, 1, 64);
        table(builder, "projectorRange", new int[] {32, 64, 128, 192, 256, 256}, 16, 512);
        table(builder, "projectorTiling", new int[] {0, 48, 96, 192, 192, 192}, 0, 256);
        table(builder, "projectorSmartBuild", new int[] {0, 1, 1, 1, 1, 1}, 0, 1);
        table(builder, "deconstructorEfficiency", new int[] {25, 31, 37, 44, 50, 50}, 10, 50);
        table(builder, "deconstructorTicks", new int[] {80, 50, 30, 16, 8, 8}, 1, MAX_OPERATION_INTERVAL_TICKS);
        table(builder, "deconstructorXp", new int[] {0, 1, 1, 1, 1, 1}, 0, 1);
        builder.pop();
        SPEC = builder.build();
    }

    private DevelopmentConfig() {}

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
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            for (int level = 1; level <= MAX_ATTRIBUTE_LEVEL; level++) {
                var value = COSTS.get(attribute.key() + "." + level);
                if (value.get().equals(legacyCost(attribute, level))) {
                    value.set(defaultCost(attribute, level));
                    changed++;
                }
            }
        }
        // Migrate previous 4/6/8/12/16/24 radius defaults to 3x3 / 5x5 / 7x7 XP magnet sizes.
        if (EFFECTS.get("essenceCollectRadius0").get() == 4
                && EFFECTS.get("essenceCollectRadius1").get() == 6
                && EFFECTS.get("essenceCollectRadius2").get() == 8
                && EFFECTS.get("essenceCollectRadius3").get() == 12) {
            int[] updated = {3, 5, 7, 7, 7, 7};
            for (int i = 0; i < updated.length; i++) {
                EFFECTS.get("essenceCollectRadius" + i).set(updated[i]);
            }
            MAX_LEVELS.get(DevelopmentAttribute.ESSENCE_COLLECT_RADIUS).set(2);
            changed++;
        }
        if (changed > 0) {
            SPEC.save();
        }
        return changed;
    }

    private static void table(ModConfigSpec.Builder builder, String key, int[] values, int minimum, int maximum) {
        for (int i = 0; i < values.length; i++) {
            String path = "effects." + key + ".level" + i;
            EFFECTS.put(key + i, builder.defineInRange(path, values[i], minimum, maximum));
            DEFAULT_EFFECTS.put(key + i, values[i]);
        }
    }

    public static int effect(String key, int level) {
        String entry = key + Math.clamp(level, 0, MAX_ATTRIBUTE_LEVEL);
        return SPEC.isLoaded() ? EFFECTS.get(entry).get() : DEFAULT_EFFECTS.get(entry);
    }

    public static int maxLevel(DevelopmentAttribute attribute) {
        return SPEC.isLoaded() ? MAX_LEVELS.get(attribute).get() : attribute.defaultMaximum();
    }

    public static List<ItemStack> cost(DevelopmentAttribute attribute, int nextLevel) {
        if (nextLevel < 1 || nextLevel > maxLevel(attribute)) {
            throw new IllegalArgumentException("Invalid level");
        }
        List<? extends String> entries =
                SPEC.isLoaded()
                        ? COSTS.get(attribute.key() + "." + nextLevel).get()
                        : defaultCost(attribute, nextLevel);
        if (entries.isEmpty() || entries.size() > MAX_UPGRADE_COST_ENTRIES) {
            throw new IllegalArgumentException("Cost must contain 1..9 items");
        }
        List<ItemStack> result = new ArrayList<>();
        for (String entry : entries) {
            if (!validCostEntry(entry)) {
                throw new IllegalArgumentException("Invalid cost: " + entry);
            }
            String[] parts = entry.split("=", -1);
            Identifier itemId = Identifier.parse(parts[0].trim());
            if (!BuiltInRegistries.ITEM.containsKey(itemId)) {
                throw new IllegalArgumentException("Unknown item: " + itemId);
            }
            ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(itemId), Integer.parseInt(parts[1].trim()));
            if (stack.isEmpty()) {
                throw new IllegalArgumentException("Empty cost item");
            }
            ItemStack existing =
                    result.stream()
                            .filter(candidate -> ItemStack.isSameItemSameComponents(candidate, stack))
                            .findFirst()
                            .orElse(null);
            if (existing == null) {
                result.add(stack);
            } else {
                existing.grow(stack.getCount());
            }
        }
        return List.copyOf(result);
    }

    public static boolean validCostEntry(Object value) {
        if (!(value instanceof String text) || text.length() > MAX_COST_ENTRY_LENGTH) {
            return false;
        }
        String[] parts = text.split("=", -1);
        if (parts.length != 2 || Identifier.tryParse(parts[0].trim()) == null) {
            return false;
        }
        try {
            int count = Integer.parseInt(parts[1].trim());
            return count > 0 && count <= MAX_COST_ITEM_COUNT;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private static List<String> defaultCost(DevelopmentAttribute attribute, int level) {
        List<String> result = new ArrayList<>(legacyCost(attribute, level));
        List<String> materials =
                switch (attribute.branch()) {
                    case ENERGY ->
                            List.of(
                                    "copper_ingot",
                                    "redstone",
                                    "quartz",
                                    "amethyst_shard",
                                    "glowstone_dust",
                                    "blaze_rod");
                    case DRAWERS ->
                            List.of("oak_planks", "iron_ingot", "copper_ingot", "quartz", "obsidian", "ender_eye");
                    case IMPORT -> List.of("piston", "redstone", "copper_ingot", "quartz", "slime_ball", "ender_eye");
                    case EXPORT ->
                            List.of("dropper", "redstone", "copper_ingot", "quartz", "blaze_powder", "ender_eye");
                    case CRAFTING ->
                            List.of("crafting_table", "redstone", "quartz", "book", "amethyst_shard", "ender_eye");
                    case INTERFACES ->
                            List.of("repeater", "redstone", "quartz", "copper_ingot", "amethyst_shard", "ender_eye");
                    case SYNTHESIS ->
                            List.of("quartz", "amethyst_shard", "redstone", "copper_ingot", "diamond", "ender_eye");
                    case CONDENSATION ->
                            List.of("redstone", "iron_ingot", "copper_ingot", "gold_ingot", "quartz", "ender_eye");
                    case WIRELESS ->
                            List.of(
                                    "redstone",
                                    "copper_ingot",
                                    "quartz",
                                    "amethyst_shard",
                                    "blaze_powder",
                                    "echo_shard");
                    case FLUIDS ->
                            List.of(
                                    "copper_ingot",
                                    "iron_ingot",
                                    "lapis_lazuli",
                                    "prismarine_shard",
                                    "quartz",
                                    "prismarine_crystals");
                    case ESSENCES ->
                            List.of(
                                    "lapis_lazuli",
                                    "glowstone_dust",
                                    "soul_lantern",
                                    "quartz",
                                    "echo_shard",
                                    "ender_eye");
                    case GASES -> List.of("copper_ingot", "iron_ingot", "redstone", "emerald", "quartz", "ender_eye");
                    case PIPES -> List.of("copper_ingot", "iron_ingot", "redstone", "hopper", "quartz", "ender_eye");
                    case PROJECTOR ->
                            List.of(
                                    "amethyst_shard",
                                    "quartz",
                                    "prismarine_crystals",
                                    "redstone",
                                    "diamond",
                                    "ender_eye");
                    case DECONSTRUCTOR ->
                            List.of("copper_ingot", "amethyst_shard", "quartz", "redstone", "diamond", "ender_eye");
                };
        int entryCount =
                switch (level) {
                    case 1 -> 3;
                    case 2 -> 4 + attribute.branch().ordinal() % 2;
                    case 3 -> 6 + attribute.branch().ordinal() % 2;
                    case 4 -> 8;
                    default -> MAX_UPGRADE_COST_ENTRIES;
                };
        int additionalMaterials = entryCount - result.size() - (level >= 3 ? 1 : 0);
        for (int index = 0; index < additionalMaterials; index++) {
            result.add("minecraft:" + materials.get(index) + "=" + Math.max(1, level * 2 - index));
        }
        if (level >= 3) {
            result.add("simple_resource_network:antimatter=" + (1 << (level - 3)));
        }
        return List.copyOf(result);
    }

    private static List<String> legacyCost(DevelopmentAttribute attribute, int level) {
        String material =
                switch (level) {
                    case 1 -> "minecraft:iron_block=1";
                    case 2 -> "minecraft:gold_block=2";
                    case 3 -> "minecraft:diamond_block=1";
                    case 4 -> "minecraft:netherite_ingot=1";
                    default -> "minecraft:nether_star=1";
                };
        String secondary =
                switch (attribute.branch()) {
                    case ENERGY -> "minecraft:redstone_block=" + (1 << level);
                    case DRAWERS -> "minecraft:chest=" + (1 << level);
                    case IMPORT, EXPORT -> "minecraft:hopper=" + (1 << (level - 1));
                    case CRAFTING -> "minecraft:crafter=" + (1 << (level - 1));
                    case INTERFACES -> "minecraft:comparator=" + (1 << level);
                    case WIRELESS -> "minecraft:ender_pearl=" + (1 << level);
                    case SYNTHESIS -> "minecraft:blaze_powder=" + (1 << level);
                    case CONDENSATION -> "minecraft:obsidian=" + (1 << level);
                    case FLUIDS -> "minecraft:glass=" + (1 << level);
                    case ESSENCES -> "minecraft:amethyst_block=" + (1 << level);
                    case GASES -> "minecraft:tinted_glass=" + (1 << level);
                    case PIPES -> "minecraft:hopper=" + (1 << (level - 1));
                    case PROJECTOR -> "minecraft:sea_lantern=" + (1 << (level - 1));
                    case DECONSTRUCTOR -> "minecraft:grindstone=" + (1 << (level - 1));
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
            case STORAGE_SLOTS -> value + " ячеек";
            case STORAGE_CELL_CAPACITY -> value + " предметов на ячейку";
            case ENERGY_EFFICIENCY -> "Энергия сети −" + value + "% FE/т";
            case DRAWER_EFFICIENCY -> "Энергия хранилищ −" + value + "% FE/т";
            case WIRELESS_EFFICIENCY -> "Энергия связи −" + value + "% FE/т";
            case IMPORT_SPEED, EXPORT_SPEED, CRAFTING_SPEED, INTERFACE_SPEED -> "Операция раз в " + value + " т.";
            case IMPORT_BATCH, EXPORT_BATCH, CRAFTING_BATCH, INTERFACE_BATCH ->
                    "До " + value + " предметов за операцию";
            case PATTERN_CAPACITY -> value + " слотов шаблонов";
            case LINK_RANGE, TERMINAL_RANGE -> value + " блоков";
            case RELAY_CONNECTIONS -> "До " + value + " связей на ретранслятор";
            case SYNTHESIS_SPEED -> "Длительность цикла: " + value + "% базовой";
            case SYNTHESIS_BATCH -> "До " + value + " предметов за цикл";
            case SYNTHESIS_EFFICIENCY -> "Затраты синтеза −" + value + "% FE";
            case CONDENSER_SPEED -> "Скорость: ×" + value + " от базовой";
            case CONDENSER_YIELD -> value + " ед. вклада за предмет";
            case GATEWAY_EFFICIENCY -> "Энергия шлюзов −" + value + "% FE/т";
            case ENERGY_CELL_CAPACITY -> String.format("%,d FE на ячейку", value);
            case ENERGY_CELL_TRANSFER -> String.format("%,d FE/т", value);
            case FLUID_DRAWER_CAPACITY -> String.format("%,d вёдер на резервуар", value);
            case FLUID_VAULT_SLOTS -> value + " ячеек";
            case FLUID_VAULT_CELL_CAPACITY -> String.format("%,d вёдер на ячейку", value);
            case XP_STORAGE_CAPACITY -> String.format("%,d XP на обелиск", value);
            case SOURCE_STORAGE_CAPACITY -> String.format("%,d истока на сосуд", value);
            case SOUL_STORAGE_CAPACITY -> String.format("%,d душ на филактерию", value);
            case ESSENCE_COLLECT_RADIUS -> value + "×" + value;
            case GAS_DRAWER_CAPACITY -> String.format("%,d B на газобаллон", value);
            case GAS_VAULT_SLOTS -> value + " ячеек";
            case GAS_VAULT_CELL_CAPACITY -> String.format("%,d B на ячейку", value);
            case CRAFTER_ENERGY_TRANSFER -> value <= 0 ? "Закрыто" : String.format("До %,d FE/т", value);
            case PIPE_SPEED -> "Цикл раз в " + value + " т.";
            case PIPE_THROUGHPUT -> "До " + value + " шт. (масштабирует все 7 каналов)";
            case PIPE_PULL_MODE -> value <= 0 ? "Закрыто" : "Режим Втягивания открыт";
            case PIPE_SMART_LOGISTICS -> value <= 0 ? "Закрыто" : "Приоритеты и сетевые фильтры открыты";
            case STOCK_KEEPER -> value <= 0 ? "Закрыто" : "Страница «Автозапас» в терминале открыта";
            case PROJECTOR_SPEED ->
                    SchematicLimits.blocksPerPulse(level)
                            + " бл. раз в "
                            + SchematicLimits.intervalTicks(level)
                            + " т.";
            case PROJECTOR_RANGE -> "Радиус до " + value + " блоков";
            case PROJECTOR_TILING -> SchematicLimits.describeTilingLimit(level);
            case PROJECTOR_SMART_BUILD ->
                    value <= 0 ? "Закрыто" : "Разбор мешающих блоков в сеть и автодозаказ открыты";
            case DECONSTRUCTOR_EFFICIENCY -> "Возврат ресурсов: " + value + "% (× прочность)";
            case DECONSTRUCTOR_SPEED -> "Цикл разбора: " + value + " т.";
            case DECONSTRUCTOR_XP -> value <= 0 ? "Закрыто" : "Извлечение опыта с чар и книг прямо в Обелиск опыта";
        };
    }
}
