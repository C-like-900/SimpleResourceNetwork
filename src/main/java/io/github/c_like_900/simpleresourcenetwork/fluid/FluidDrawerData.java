package io.github.c_like_900.simpleresourcenetwork.fluid;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

/** Immutable portable contents of a single-fluid drawer (Резервуар). */
public record FluidDrawerData(FluidResource fluid, int amount, boolean locked) {
    public static final int MAX_CAPACITY_MB = 1_000_000_000;
    public static final FluidDrawerData EMPTY = new FluidDrawerData(FluidResource.EMPTY, 0, false);

    private record Saved(FluidResource fluid, int amount, boolean locked) {}

    private static final Codec<Saved> SAVED_CODEC =
            RecordCodecBuilder.create(
                    instance ->
                            instance.group(
                                            FluidResource.OPTIONAL_CODEC
                                                    .optionalFieldOf("fluid", FluidResource.EMPTY)
                                                    .forGetter(Saved::fluid),
                                            Codec.intRange(0, MAX_CAPACITY_MB)
                                                    .optionalFieldOf("amount", 0)
                                                    .forGetter(Saved::amount),
                                            Codec.BOOL.optionalFieldOf("locked", false).forGetter(Saved::locked))
                                    .apply(instance, Saved::new));

    public static final Codec<FluidDrawerData> CODEC =
            SAVED_CODEC.flatXmap(
                    saved -> {
                        try {
                            return DataResult.success(
                                    new FluidDrawerData(saved.fluid(), saved.amount(), saved.locked()));
                        } catch (IllegalArgumentException invalid) {
                            return DataResult.error(invalid::getMessage);
                        }
                    },
                    data -> DataResult.success(new Saved(data.fluid(), data.amount(), data.locked())));

    public static final StreamCodec<RegistryFriendlyByteBuf, FluidDrawerData> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public FluidDrawerData {
        fluid = fluid == null ? FluidResource.EMPTY : fluid;
        if (amount < 0 || amount > MAX_CAPACITY_MB) {
            throw new IllegalArgumentException("Invalid fluid drawer amount");
        }
        if (fluid.isEmpty()) {
            if (amount > 0 || locked) {
                throw new IllegalArgumentException("Empty fluid drawer cannot hold fluid or remain locked");
            }
        }
    }

    public boolean isEmpty() {
        return fluid.isEmpty() && amount == 0 && !locked;
    }
}
