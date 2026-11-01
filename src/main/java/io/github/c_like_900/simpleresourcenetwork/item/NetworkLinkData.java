package io.github.c_like_900.simpleresourcenetwork.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;

import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Stores linked block position and dimension identifier for network linking cards. */
public record NetworkLinkData(BlockPos pos, String dimension) {
    public static final Codec<NetworkLinkData> CODEC =
            RecordCodecBuilder.create(
                    instance ->
                            instance.group(
                                            BlockPos.CODEC.fieldOf("pos").forGetter(NetworkLinkData::pos),
                                            Codec.STRING.fieldOf("dimension").forGetter(NetworkLinkData::dimension))
                                    .apply(instance, NetworkLinkData::new));

    public static final StreamCodec<ByteBuf, NetworkLinkData> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC,
                    NetworkLinkData::pos,
                    ByteBufCodecs.STRING_UTF8,
                    NetworkLinkData::dimension,
                    NetworkLinkData::new);
}
