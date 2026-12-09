package io.github.c_like_900.simpleresourcenetwork.essence;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Immutable portable state for SoulPhylactery (Филактерия). */
public record SoulPhylacteryData(long souls, int mode, boolean harvestEnabled) {
    public static final long MAX_SOULS = 1_000_000_000L;
    public static final SoulPhylacteryData EMPTY =
            new SoulPhylacteryData(0L, EssenceTransferMode.BUFFER.ordinal(), false);

    private record Saved(long souls, int mode, boolean harvestEnabled) {}

    private static final Codec<Saved> SAVED_CODEC =
            RecordCodecBuilder.create(
                    instance ->
                            instance.group(
                                            Codec.LONG.optionalFieldOf("souls", 0L).forGetter(Saved::souls),
                                            Codec.intRange(0, EssenceTransferMode.values().length - 1)
                                                    .optionalFieldOf("mode", EssenceTransferMode.BUFFER.ordinal())
                                                    .forGetter(Saved::mode),
                                            Codec.BOOL
                                                    .optionalFieldOf("harvestEnabled", false)
                                                    .forGetter(Saved::harvestEnabled))
                                    .apply(instance, Saved::new));

    public static final Codec<SoulPhylacteryData> CODEC =
            SAVED_CODEC.flatXmap(
                    saved -> {
                        try {
                            return DataResult.success(
                                    new SoulPhylacteryData(saved.souls(), saved.mode(), saved.harvestEnabled()));
                        } catch (IllegalArgumentException invalid) {
                            return DataResult.error(invalid::getMessage);
                        }
                    },
                    data -> DataResult.success(new Saved(data.souls(), data.mode(), data.harvestEnabled())));

    public static final StreamCodec<RegistryFriendlyByteBuf, SoulPhylacteryData> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public SoulPhylacteryData {
        if (souls < 0L || souls > MAX_SOULS) {
            throw new IllegalArgumentException("Invalid soul phylactery amount");
        }
        if (mode < 0 || mode >= EssenceTransferMode.values().length) {
            throw new IllegalArgumentException("Invalid soul phylactery transfer mode");
        }
    }

    public boolean isDefault() {
        return souls == 0L && mode == EssenceTransferMode.BUFFER.ordinal() && !harvestEnabled;
    }
}
