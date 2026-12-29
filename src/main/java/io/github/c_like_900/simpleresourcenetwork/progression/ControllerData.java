package io.github.c_like_900.simpleresourcenetwork.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.*;

/** Persistent block/item component; never contains player-specific filter selection. */
public record ControllerData(List<Integer> levels, List<TerminalFilter> filters, int energy) {
    private static final int POSITIONAL_SCHEMA = 1;
    private static final int LEGACY_KEYED_ATTRIBUTE_SCHEMA = 2;
    private static final int STORAGE_ATTRIBUTE_SCHEMA = 3;
    private static final int V270_ATTRIBUTE_SCHEMA = 4;
    private static final int GATEWAY_ATTRIBUTE_SCHEMA = 5;
    private static final int SPECIALIZED_ATTRIBUTE_SCHEMA = 6;
    private static final int GAS_ATTRIBUTE_SCHEMA = 7;
    private static final int CRAFTER_ENERGY_ATTRIBUTE_SCHEMA = 8;
    private static final int PIPE_ATTRIBUTE_SCHEMA = 9;
    private static final int STOCK_KEEPER_ATTRIBUTE_SCHEMA = 10;
    private static final int PROJECTOR_ATTRIBUTE_SCHEMA = 11;
    private static final int KEYED_ATTRIBUTE_SCHEMA = 12;
    private static final int PROJECTOR_ATTRIBUTE_COUNT = 47;
    private static final int STOCK_KEEPER_ATTRIBUTE_COUNT = 43;
    private static final int PIPE_ATTRIBUTE_COUNT = 42;
    private static final int CRAFTER_ENERGY_ATTRIBUTE_COUNT = 38;
    private static final int GAS_ATTRIBUTE_COUNT = 37;
    private static final int SPECIALIZED_ATTRIBUTE_COUNT = 34;
    private static final int GATEWAY_ATTRIBUTE_COUNT = 25;
    private static final int V270_ATTRIBUTE_COUNT = 24;
    private static final int STORAGE_ATTRIBUTE_COUNT = 18;
    private static final int LEGACY_BRANCH_COUNT = 7;
    private static final int LEGACY_ATTRIBUTE_COUNT = 16;
    private static final int MAX_ATTRIBUTE_LEVEL = 5;
    private static final int LEGACY_UPGRADE_SLOTS = 6;
    private static final int LEGACY_PATTERN_CAPACITY_LEVEL = 2;
    private static final int LEGACY_INTERFACE_BATCH_LEVEL = 4;

    public static final ControllerData EMPTY =
            new ControllerData(Collections.nCopies(DevelopmentAttribute.COUNT, 0), List.of(), 0);

    private record Saved(
            int schema,
            Optional<Map<String, Integer>> attributes,
            Optional<List<Integer>> levels,
            List<TerminalFilter> filters,
            int energy) {}

    private static final Codec<Saved> SAVED_CODEC =
            RecordCodecBuilder.create(
                    i ->
                            i.group(
                                            Codec.intRange(POSITIONAL_SCHEMA, KEYED_ATTRIBUTE_SCHEMA)
                                                    .optionalFieldOf("schema", POSITIONAL_SCHEMA)
                                                    .forGetter(Saved::schema),
                                            Codec.unboundedMap(Codec.STRING, Codec.intRange(0, MAX_ATTRIBUTE_LEVEL))
                                                    .optionalFieldOf("attributes")
                                                    .forGetter(Saved::attributes),
                                            Codec.intRange(0, MAX_ATTRIBUTE_LEVEL)
                                                    .listOf()
                                                    .optionalFieldOf("levels")
                                                    .forGetter(Saved::levels),
                                            TerminalFilter.LIST_CODEC
                                                    .optionalFieldOf("filters", List.of())
                                                    .forGetter(Saved::filters),
                                            Codec.intRange(0, Integer.MAX_VALUE)
                                                    .optionalFieldOf("energy", 0)
                                                    .forGetter(Saved::energy))
                                    .apply(i, Saved::new));
    public static final Codec<ControllerData> CODEC =
            SAVED_CODEC.flatXmap(
                    ControllerData::decode,
                    data -> {
                        Map<String, Integer> keyed = new LinkedHashMap<>();
                        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
                            keyed.put(attribute.key(), data.level(attribute));
                        }
                        return DataResult.success(
                                new Saved(
                                        KEYED_ATTRIBUTE_SCHEMA,
                                        Optional.of(keyed),
                                        Optional.empty(),
                                        data.filters(),
                                        data.energy()));
                    });
    public static final StreamCodec<RegistryFriendlyByteBuf, ControllerData> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public ControllerData {
        if (levels.size() == LEGACY_ATTRIBUTE_COUNT
                || levels.size() == STORAGE_ATTRIBUTE_COUNT
                || levels.size() == V270_ATTRIBUTE_COUNT
                || levels.size() == GATEWAY_ATTRIBUTE_COUNT
                || levels.size() == SPECIALIZED_ATTRIBUTE_COUNT
                || levels.size() == GAS_ATTRIBUTE_COUNT
                || levels.size() == CRAFTER_ENERGY_ATTRIBUTE_COUNT
                || levels.size() == PIPE_ATTRIBUTE_COUNT
                || levels.size() == STOCK_KEEPER_ATTRIBUTE_COUNT
                || levels.size() == PROJECTOR_ATTRIBUTE_COUNT) {
            levels = appendStorageDefaults(levels);
        }
        if (levels.size() != DevelopmentAttribute.COUNT
                || levels.stream().anyMatch(level -> level == null || level < 0 || level > MAX_ATTRIBUTE_LEVEL)
                || energy < 0) {
            throw new IllegalArgumentException("Invalid controller development");
        }
        levels = List.copyOf(levels);
        filters = List.copyOf(filters);
    }

    public int level(DevelopmentAttribute attribute) {
        return levels.get(attribute.ordinal());
    }

    private static DataResult<ControllerData> decode(Saved saved) {
        if (saved.attributes().isPresent()) {
            boolean legacy =
                    saved.schema() == LEGACY_KEYED_ATTRIBUTE_SCHEMA
                            || saved.schema() == STORAGE_ATTRIBUTE_SCHEMA
                            || saved.schema() == V270_ATTRIBUTE_SCHEMA
                            || saved.schema() == GATEWAY_ATTRIBUTE_SCHEMA
                            || saved.schema() == SPECIALIZED_ATTRIBUTE_SCHEMA
                            || saved.schema() == GAS_ATTRIBUTE_SCHEMA
                            || saved.schema() == CRAFTER_ENERGY_ATTRIBUTE_SCHEMA
                            || saved.schema() == PIPE_ATTRIBUTE_SCHEMA
                            || saved.schema() == STOCK_KEEPER_ATTRIBUTE_SCHEMA
                            || saved.schema() == PROJECTOR_ATTRIBUTE_SCHEMA;
            if ((!legacy && saved.schema() != KEYED_ATTRIBUTE_SCHEMA) || saved.levels().isPresent()) {
                return DataResult.error(() -> "Ambiguous controller development schema");
            }
            Map<String, Integer> keyed = saved.attributes().get();
            int expectedSize =
                    saved.schema() == LEGACY_KEYED_ATTRIBUTE_SCHEMA
                            ? LEGACY_ATTRIBUTE_COUNT
                            : saved.schema() == STORAGE_ATTRIBUTE_SCHEMA
                                    ? STORAGE_ATTRIBUTE_COUNT
                                    : saved.schema() == V270_ATTRIBUTE_SCHEMA
                                            ? V270_ATTRIBUTE_COUNT
                                            : saved.schema() == GATEWAY_ATTRIBUTE_SCHEMA
                                                    ? GATEWAY_ATTRIBUTE_COUNT
                                                    : saved.schema() == SPECIALIZED_ATTRIBUTE_SCHEMA
                                                            ? SPECIALIZED_ATTRIBUTE_COUNT
                                                            : saved.schema() == GAS_ATTRIBUTE_SCHEMA
                                                                    ? GAS_ATTRIBUTE_COUNT
                                                                    : saved.schema() == CRAFTER_ENERGY_ATTRIBUTE_SCHEMA
                                                                            ? CRAFTER_ENERGY_ATTRIBUTE_COUNT
                                                                            : saved.schema() == PIPE_ATTRIBUTE_SCHEMA
                                                                                    ? PIPE_ATTRIBUTE_COUNT
                                                                                    : saved.schema()
                                                                                                    == STOCK_KEEPER_ATTRIBUTE_SCHEMA
                                                                                            ? STOCK_KEEPER_ATTRIBUTE_COUNT
                                                                                            : saved.schema()
                                                                                                            == PROJECTOR_ATTRIBUTE_SCHEMA
                                                                                                    ? PROJECTOR_ATTRIBUTE_COUNT
                                                                                                    : DevelopmentAttribute
                                                                                                            .COUNT;
            if (keyed.size() != expectedSize
                    || Arrays.stream(DevelopmentAttribute.values())
                            .limit(expectedSize)
                            .anyMatch(attribute -> !keyed.containsKey(attribute.key()))) {
                return DataResult.error(() -> "Controller attributes must contain exactly the known stable keys");
            }
            return DataResult.success(
                    new ControllerData(
                            Arrays.stream(DevelopmentAttribute.values())
                                    .limit(expectedSize)
                                    .map(attribute -> keyed.get(attribute.key()))
                                    .toList(),
                            saved.filters(),
                            saved.energy()));
        }
        if (saved.schema() != POSITIONAL_SCHEMA || saved.levels().isEmpty()) {
            return DataResult.error(() -> "Missing controller development attributes");
        }
        List<Integer> legacyLevels = saved.levels().get();
        if (legacyLevels.size() == LEGACY_BRANCH_COUNT) {
            legacyLevels = migrateBranchLevels(legacyLevels);
        } else if (legacyLevels.size() == LEGACY_UPGRADE_SLOTS) {
            legacyLevels = migrateLegacyLevels(legacyLevels);
        } else if (legacyLevels.size() == LEGACY_ATTRIBUTE_COUNT
                || legacyLevels.size() == STORAGE_ATTRIBUTE_COUNT
                || legacyLevels.size() == V270_ATTRIBUTE_COUNT
                || legacyLevels.size() == GATEWAY_ATTRIBUTE_COUNT
                || legacyLevels.size() == SPECIALIZED_ATTRIBUTE_COUNT
                || legacyLevels.size() == GAS_ATTRIBUTE_COUNT
                || legacyLevels.size() == CRAFTER_ENERGY_ATTRIBUTE_COUNT
                || legacyLevels.size() == PIPE_ATTRIBUTE_COUNT
                || legacyLevels.size() == STOCK_KEEPER_ATTRIBUTE_COUNT
                || legacyLevels.size() == PROJECTOR_ATTRIBUTE_COUNT) {
            legacyLevels = appendStorageDefaults(legacyLevels);
        } else if (legacyLevels.size() != DevelopmentAttribute.COUNT) {
            return DataResult.error(
                    () -> "Expected six/seven legacy or sixteen/eighteen/twenty-four/twenty-five attribute levels");
        }
        return DataResult.success(new ControllerData(legacyLevels, saved.filters(), saved.energy()));
    }

    private static List<Integer> appendStorageDefaults(List<Integer> oldLevels) {
        List<Integer> result = new ArrayList<>(oldLevels);
        result.addAll(Collections.nCopies(DevelopmentAttribute.COUNT - oldLevels.size(), 0));
        return result;
    }

    public static List<Integer> migrateBranchLevels(List<Integer> legacyLevels) {
        if (legacyLevels.size() != LEGACY_BRANCH_COUNT) {
            throw new IllegalArgumentException("Expected seven legacy branches");
        }
        List<Integer> result = new ArrayList<>(Collections.nCopies(DevelopmentAttribute.COUNT, 0));
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            int value =
                    attribute.ordinal() >= LEGACY_ATTRIBUTE_COUNT
                            ? 0
                            : switch (attribute) {
                                case ENERGY_EFFICIENCY, DRAWER_EFFICIENCY, STORAGE_SLOTS, STORAGE_CELL_CAPACITY -> 0;
                                // Existing controllers already supported 27 patterns and 64 items per interface slot.
                                case PATTERN_CAPACITY -> LEGACY_PATTERN_CAPACITY_LEVEL;
                                case INTERFACE_BATCH -> LEGACY_INTERFACE_BATCH_LEVEL;
                                default ->
                                        Math.clamp(
                                                legacyLevels.get(attribute.branch().ordinal()), 0, MAX_ATTRIBUTE_LEVEL);
                            };
            result.set(attribute.ordinal(), value);
        }
        return List.copyOf(result);
    }

    public static List<Integer> migrateLegacyLevels(List<Integer> legacyLevels) {
        if (legacyLevels.size() != LEGACY_UPGRADE_SLOTS) {
            throw new IllegalArgumentException("Expected six legacy slots");
        }
        return migrateBranchLevels(
                List.of(
                        legacyLevels.get(0),
                        legacyLevels.get(0),
                        legacyLevels.get(1),
                        legacyLevels.get(2),
                        legacyLevels.get(3),
                        legacyLevels.get(4),
                        legacyLevels.get(5)));
    }
}
