package io.github.c_like_900.simpleresourcenetwork.energycell;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.Collections;
import java.util.List;

/** Immutable portable state for EnergyCell (Энергоячейка). */
public record EnergyCellData(long energy, List<Integer> sideModes, int redstoneMode) {
    public static final long MAX_ENERGY = 1_000_000_000L;
    public static final int SIDE_COUNT = 6;
    public static final int REDSTONE_IGNORE = 0;
    public static final int REDSTONE_HIGH = 1;
    public static final int REDSTONE_LOW = 2;

    public static final EnergyCellData EMPTY =
            new EnergyCellData(0L, Collections.nCopies(SIDE_COUNT, EnergySideMode.BOTH.ordinal()), REDSTONE_IGNORE);

    private record Saved(long energy, List<Integer> sideModes, int redstoneMode) {}

    private static final Codec<Saved> SAVED_CODEC =
            RecordCodecBuilder.create(
                    instance ->
                            instance.group(
                                            Codec.LONG.optionalFieldOf("energy", 0L).forGetter(Saved::energy),
                                            Codec.intRange(0, EnergySideMode.values().length - 1)
                                                    .listOf()
                                                    .optionalFieldOf(
                                                            "sideModes",
                                                            Collections.nCopies(
                                                                    SIDE_COUNT, EnergySideMode.BOTH.ordinal()))
                                                    .forGetter(Saved::sideModes),
                                            Codec.intRange(REDSTONE_IGNORE, REDSTONE_LOW)
                                                    .optionalFieldOf("redstoneMode", REDSTONE_IGNORE)
                                                    .forGetter(Saved::redstoneMode))
                                    .apply(instance, Saved::new));

    public static final Codec<EnergyCellData> CODEC =
            SAVED_CODEC.flatXmap(
                    saved -> {
                        try {
                            return DataResult.success(
                                    new EnergyCellData(saved.energy(), saved.sideModes(), saved.redstoneMode()));
                        } catch (IllegalArgumentException invalid) {
                            return DataResult.error(invalid::getMessage);
                        }
                    },
                    data -> DataResult.success(new Saved(data.energy(), data.sideModes(), data.redstoneMode())));

    public static final StreamCodec<RegistryFriendlyByteBuf, EnergyCellData> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public EnergyCellData {
        if (energy < 0L || energy > MAX_ENERGY) {
            throw new IllegalArgumentException("Invalid energy cell charge");
        }
        if (sideModes == null
                || sideModes.size() != SIDE_COUNT
                || sideModes.stream().anyMatch(m -> m == null || m < 0 || m >= EnergySideMode.values().length)) {
            throw new IllegalArgumentException("Invalid energy cell side modes");
        }
        if (redstoneMode < REDSTONE_IGNORE || redstoneMode > REDSTONE_LOW) {
            throw new IllegalArgumentException("Invalid energy cell redstone mode");
        }
        sideModes = List.copyOf(sideModes);
    }

    public boolean isDefault() {
        return energy == 0L
                && redstoneMode == REDSTONE_IGNORE
                && sideModes.stream().allMatch(m -> m == EnergySideMode.BOTH.ordinal());
    }
}
