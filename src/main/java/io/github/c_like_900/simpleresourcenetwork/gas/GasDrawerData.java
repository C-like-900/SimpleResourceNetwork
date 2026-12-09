package io.github.c_like_900.simpleresourcenetwork.gas;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Immutable portable contents of a single-gas cylinder drawer (Газобаллон). */
public record GasDrawerData(ChemicalResource chemical, long amount, boolean locked) {
    public static final long MAX_CAPACITY_MB = 1_000_000_000_000L;
    public static final GasDrawerData EMPTY = new GasDrawerData(ChemicalResource.EMPTY, 0L, false);

    private record Saved(ChemicalResource chemical, long amount, boolean locked) {}

    private static final Codec<Saved> SAVED_CODEC =
            RecordCodecBuilder.create(
                    instance ->
                            instance.group(
                                            ChemicalResource.OPTIONAL_CODEC
                                                    .optionalFieldOf("chemical", ChemicalResource.EMPTY)
                                                    .forGetter(Saved::chemical),
                                            Codec.LONG
                                                    .validate(
                                                            val ->
                                                                    val >= 0L && val <= MAX_CAPACITY_MB
                                                                            ? DataResult.success(val)
                                                                            : DataResult.error(
                                                                                    () -> "Gas amount out of range"))
                                                    .optionalFieldOf("amount", 0L)
                                                    .forGetter(Saved::amount),
                                            Codec.BOOL.optionalFieldOf("locked", false).forGetter(Saved::locked))
                                    .apply(instance, Saved::new));

    public static final Codec<GasDrawerData> CODEC =
            SAVED_CODEC.flatXmap(
                    saved -> {
                        try {
                            return DataResult.success(
                                    new GasDrawerData(saved.chemical(), saved.amount(), saved.locked()));
                        } catch (IllegalArgumentException invalid) {
                            return DataResult.error(invalid::getMessage);
                        }
                    },
                    data -> DataResult.success(new Saved(data.chemical(), data.amount(), data.locked())));

    public static final StreamCodec<RegistryFriendlyByteBuf, GasDrawerData> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public GasDrawerData {
        chemical = chemical == null ? ChemicalResource.EMPTY : chemical;
        if (amount < 0L || amount > MAX_CAPACITY_MB) {
            throw new IllegalArgumentException("Invalid gas drawer amount");
        }
        if (chemical.isEmpty() && (amount > 0L || locked)) {
            throw new IllegalArgumentException("Empty gas drawer cannot hold gas or remain locked");
        }
    }

    public boolean isEmpty() {
        return chemical.isEmpty() && amount == 0L && !locked;
    }
}
