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
    public static final ControllerData EMPTY = new ControllerData(Collections.nCopies(DevelopmentAttribute.COUNT, 0), List.of(), 0);
    private record Saved(int schema, Optional<Map<String, Integer>> attributes, Optional<List<Integer>> levels,
                         List<TerminalFilter> filters, int energy) {}
    private static final Codec<Saved> SAVED_CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, 2).optionalFieldOf("schema", 1).forGetter(Saved::schema),
            Codec.unboundedMap(Codec.STRING, Codec.intRange(0, 5)).optionalFieldOf("attributes").forGetter(Saved::attributes),
            Codec.intRange(0, 5).listOf().optionalFieldOf("levels").forGetter(Saved::levels),
            TerminalFilter.LIST_CODEC.optionalFieldOf("filters", List.of()).forGetter(Saved::filters),
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("energy", 0).forGetter(Saved::energy)
    ).apply(i, Saved::new));
    public static final Codec<ControllerData> CODEC = SAVED_CODEC.flatXmap(ControllerData::decode, data -> {
        Map<String, Integer> keyed = new LinkedHashMap<>();
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) keyed.put(attribute.key(), data.level(attribute));
        return DataResult.success(new Saved(2, Optional.of(keyed), Optional.empty(), data.filters(), data.energy()));
    });
    public static final StreamCodec<RegistryFriendlyByteBuf, ControllerData> STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public ControllerData {
        if (levels.size() != DevelopmentAttribute.COUNT || levels.stream().anyMatch(n -> n == null || n < 0 || n > 5) || energy < 0)
            throw new IllegalArgumentException("Invalid controller development");
        levels = List.copyOf(levels);
        filters = List.copyOf(filters);
    }

    public int level(DevelopmentAttribute attribute) { return levels.get(attribute.ordinal()); }

    private static DataResult<ControllerData> decode(Saved saved) {
        if (saved.attributes().isPresent()) {
            if (saved.schema() != 2 || saved.levels().isPresent())
                return DataResult.error(() -> "Ambiguous controller development schema");
            Map<String, Integer> keyed = saved.attributes().get();
            if (keyed.size() != DevelopmentAttribute.COUNT || Arrays.stream(DevelopmentAttribute.values()).anyMatch(a -> !keyed.containsKey(a.key())))
                return DataResult.error(() -> "Controller attributes must contain exactly the known stable keys");
            return DataResult.success(new ControllerData(Arrays.stream(DevelopmentAttribute.values()).map(a -> keyed.get(a.key())).toList(), saved.filters(), saved.energy()));
        }
        if (saved.schema() != 1 || saved.levels().isEmpty()) return DataResult.error(() -> "Missing controller development attributes");
        List<Integer> old = saved.levels().get();
        if (old.size() == DevelopmentBranch.COUNT) old = migrateBranchLevels(old);
        else if (old.size() != DevelopmentAttribute.COUNT) return DataResult.error(() -> "Expected seven legacy or sixteen attribute levels");
        return DataResult.success(new ControllerData(old, saved.filters(), saved.energy()));
    }

    public static List<Integer> migrateBranchLevels(List<Integer> old) {
        if (old.size() != DevelopmentBranch.COUNT) throw new IllegalArgumentException("Expected seven legacy branches");
        List<Integer> result = new ArrayList<>(Collections.nCopies(DevelopmentAttribute.COUNT, 0));
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            int value = switch (attribute) {
                case ENERGY_EFFICIENCY, DRAWER_EFFICIENCY -> 0;
                // Existing controllers already supported 27 patterns and 64 items per interface slot.
                case PATTERN_CAPACITY -> 2;
                case INTERFACE_BATCH -> 4;
                default -> Math.clamp(old.get(attribute.branch().ordinal()), 0, 5);
            };
            result.set(attribute.ordinal(), value);
        }
        return List.copyOf(result);
    }

    public static List<Integer> migrateLegacyLevels(List<Integer> old) {
        if (old.size() != 6) throw new IllegalArgumentException("Expected six legacy slots");
        return migrateBranchLevels(List.of(old.get(0), old.get(0), old.get(1), old.get(2), old.get(3), old.get(4), old.get(5)));
    }
}
