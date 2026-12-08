package io.github.c_like_900.simpleresourcenetwork.essence;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Immutable portable state for SourceVessel (Сосуд истока). */
public record SourceVesselData(long source, int mode) {
    public static final long MAX_SOURCE = 1_000_000_000L;
    public static final SourceVesselData EMPTY = new SourceVesselData(0L, EssenceTransferMode.BUFFER.ordinal());

    private record Saved(long source, int mode) {}

    private static final Codec<Saved> SAVED_CODEC =
            RecordCodecBuilder.create(
                    instance ->
                            instance.group(
                                            Codec.LONG.optionalFieldOf("source", 0L).forGetter(Saved::source),
                                            Codec.intRange(0, EssenceTransferMode.values().length - 1)
                                                    .optionalFieldOf("mode", EssenceTransferMode.BUFFER.ordinal())
                                                    .forGetter(Saved::mode))
                                    .apply(instance, Saved::new));

    public static final Codec<SourceVesselData> CODEC =
            SAVED_CODEC.flatXmap(
                    saved -> {
                        try {
                            return DataResult.success(new SourceVesselData(saved.source(), saved.mode()));
                        } catch (IllegalArgumentException invalid) {
                            return DataResult.error(invalid::getMessage);
                        }
                    },
                    data -> DataResult.success(new Saved(data.source(), data.mode())));

    public static final StreamCodec<RegistryFriendlyByteBuf, SourceVesselData> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public SourceVesselData {
        if (source < 0L || source > MAX_SOURCE) {
            throw new IllegalArgumentException("Invalid source vessel amount");
        }
        if (mode < 0 || mode >= EssenceTransferMode.values().length) {
            throw new IllegalArgumentException("Invalid source vessel transfer mode");
        }
    }

    public boolean isDefault() {
        return source == 0L && mode == EssenceTransferMode.BUFFER.ordinal();
    }
}
