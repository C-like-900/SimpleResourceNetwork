package io.github.c_like_900.simpleresourcenetwork.entangled;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.List;

/** A dimension is part of provider identity, including when its chunk is unavailable. */
public record ProviderAddress(ResourceKey<Level> dimension, BlockPos pos) {
    public static final Codec<ProviderAddress> CODEC =
            RecordCodecBuilder.create(
                    instance ->
                            instance.group(
                                            ResourceKey.codec(Registries.DIMENSION)
                                                    .fieldOf("dimension")
                                                    .forGetter(ProviderAddress::dimension),
                                            BlockPos.CODEC.fieldOf("pos").forGetter(ProviderAddress::pos))
                                    .apply(instance, ProviderAddress::new));
    public static final Codec<List<ProviderAddress>> LIST_CODEC = CODEC.listOf(0, ProviderOrder.MAX_PROVIDERS);

    public ProviderAddress {
        pos = pos.immutable();
    }
}
