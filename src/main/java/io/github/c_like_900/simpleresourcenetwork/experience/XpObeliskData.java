package io.github.c_like_900.simpleresourcenetwork.experience;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Immutable portable state for XpObelisk (Обелиск опыта). */
public record XpObeliskData(long xp, boolean magnetEnabled) {
    public static final long MAX_XP = 1_000_000_000L;
    public static final XpObeliskData EMPTY = new XpObeliskData(0L, true);

    private record Saved(long xp, boolean magnetEnabled) {}

    private static final Codec<Saved> SAVED_CODEC =
            RecordCodecBuilder.create(
                    instance ->
                            instance.group(
                                            Codec.LONG.optionalFieldOf("xp", 0L).forGetter(Saved::xp),
                                            Codec.BOOL
                                                    .optionalFieldOf("magnetEnabled", true)
                                                    .forGetter(Saved::magnetEnabled))
                                    .apply(instance, Saved::new));

    public static final Codec<XpObeliskData> CODEC =
            SAVED_CODEC.flatXmap(
                    saved -> {
                        try {
                            return DataResult.success(new XpObeliskData(saved.xp(), saved.magnetEnabled()));
                        } catch (IllegalArgumentException invalid) {
                            return DataResult.error(invalid::getMessage);
                        }
                    },
                    data -> DataResult.success(new Saved(data.xp(), data.magnetEnabled())));

    public static final StreamCodec<RegistryFriendlyByteBuf, XpObeliskData> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public XpObeliskData {
        if (xp < 0L || xp > MAX_XP) {
            throw new IllegalArgumentException("Invalid XP obelisk amount");
        }
    }

    public boolean isDefault() {
        return xp == 0L && magnetEnabled;
    }
}
