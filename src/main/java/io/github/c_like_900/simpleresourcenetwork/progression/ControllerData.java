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
    private static final int KEYED_ATTRIBUTE_SCHEMA = 2;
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
            if (saved.schema() != KEYED_ATTRIBUTE_SCHEMA || saved.levels().isPresent()) {
                return DataResult.error(() -> "Ambiguous controller development schema");
            }
            Map<String, Integer> keyed = saved.attributes().get();
            if (keyed.size() != DevelopmentAttribute.COUNT
                    || Arrays.stream(DevelopmentAttribute.values())
                            .anyMatch(attribute -> !keyed.containsKey(attribute.key()))) {
                return DataResult.error(() -> "Controller attributes must contain exactly the known stable keys");
            }
            return DataResult.success(
                    new ControllerData(
                            Arrays.stream(DevelopmentAttribute.values())
                                    .map(attribute -> keyed.get(attribute.key()))
                                    .toList(),
                            saved.filters(),
                            saved.energy()));
        }
        if (saved.schema() != POSITIONAL_SCHEMA || saved.levels().isEmpty()) {
            return DataResult.error(() -> "Missing controller development attributes");
        }
        List<Integer> legacyLevels = saved.levels().get();
        if (legacyLevels.size() == DevelopmentBranch.COUNT) {
            legacyLevels = migrateBranchLevels(legacyLevels);
        } else if (legacyLevels.size() != DevelopmentAttribute.COUNT) {
            return DataResult.error(() -> "Expected seven legacy or sixteen attribute levels");
        }
        return DataResult.success(new ControllerData(legacyLevels, saved.filters(), saved.energy()));
    }

    public static List<Integer> migrateBranchLevels(List<Integer> legacyLevels) {
        if (legacyLevels.size() != DevelopmentBranch.COUNT) {
            throw new IllegalArgumentException("Expected seven legacy branches");
        }
        List<Integer> result = new ArrayList<>(Collections.nCopies(DevelopmentAttribute.COUNT, 0));
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            int value =
                    switch (attribute) {
                        case ENERGY_EFFICIENCY, DRAWER_EFFICIENCY -> 0;
                        // Existing controllers already supported 27 patterns and 64 items per interface slot.
                        case PATTERN_CAPACITY -> LEGACY_PATTERN_CAPACITY_LEVEL;
                        case INTERFACE_BATCH -> LEGACY_INTERFACE_BATCH_LEVEL;
                        default -> Math.clamp(legacyLevels.get(attribute.branch().ordinal()), 0, MAX_ATTRIBUTE_LEVEL);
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
