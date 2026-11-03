package io.github.c_like_900.simpleresourcenetwork.antimatter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** The dropped block component owns every real stack and the exact unspent conversion credit. */
public record AntimatterCondenserData(
        List<ItemStack> inputs, ItemStack output, long progress, long required, boolean paused) {
    public static final int INPUT_COUNT = 3;

    private record Saved(List<ItemStack> inputs, ItemStack output, long progress, long required, boolean paused) {}

    private static final Codec<Saved> SAVED_CODEC =
            RecordCodecBuilder.create(
                    instance ->
                            instance.group(
                                            ItemStack.OPTIONAL_CODEC
                                                    .listOf()
                                                    .fieldOf("inputs")
                                                    .forGetter(Saved::inputs),
                                            ItemStack.OPTIONAL_CODEC
                                                    .optionalFieldOf("output", ItemStack.EMPTY)
                                                    .forGetter(Saved::output),
                                            Codec.LONG.optionalFieldOf("progress", 0L).forGetter(Saved::progress),
                                            Codec.LONG
                                                    .optionalFieldOf("required", AntimatterConfig.DEFAULT_REQUIRED)
                                                    .forGetter(Saved::required),
                                            Codec.BOOL.optionalFieldOf("paused", false).forGetter(Saved::paused))
                                    .apply(instance, Saved::new));
    public static final Codec<AntimatterCondenserData> CODEC =
            SAVED_CODEC.flatXmap(
                    saved -> {
                        try {
                            return DataResult.success(
                                    new AntimatterCondenserData(
                                            saved.inputs(),
                                            saved.output(),
                                            saved.progress(),
                                            saved.required(),
                                            saved.paused()));
                        } catch (IllegalArgumentException invalidState) {
                            return DataResult.error(invalidState::getMessage);
                        }
                    },
                    data ->
                            DataResult.success(
                                    new Saved(
                                            data.inputs(),
                                            data.output(),
                                            data.progress(),
                                            data.required(),
                                            data.paused())));
    public static final StreamCodec<RegistryFriendlyByteBuf, AntimatterCondenserData> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public AntimatterCondenserData {
        if (inputs == null
                || inputs.size() != INPUT_COUNT
                || output == null
                || required < 1
                || required > AntimatterConfig.MAX_REQUIRED
                || progress < 0
                || progress >= required
                || inputs.stream().anyMatch(stack -> stack == null || !validStackSize(stack))
                || (!output.isEmpty() && (!isAntimatter(output) || !validStackSize(output)))) {
            throw new IllegalArgumentException("Invalid antimatter condenser state");
        }
        inputs = inputs.stream().map(ItemStack::copy).toList();
        output = output.copy();
    }

    public static AntimatterCondenserData empty(long required) {
        return new AntimatterCondenserData(
                List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY), ItemStack.EMPTY, 0, required, false);
    }

    private static boolean validStackSize(ItemStack stack) {
        return stack.isEmpty() || stack.getCount() <= Math.min(64, stack.getMaxStackSize());
    }

    public static boolean isAntimatter(ItemStack stack) {
        return !stack.isEmpty()
                && BuiltInRegistries.ITEM
                        .getKey(stack.getItem())
                        .toString()
                        .equals("simple_resource_network:antimatter")
                && ItemStack.isSameItemSameComponents(stack, stack.getItem().getDefaultInstance());
    }

    @Override
    public List<ItemStack> inputs() {
        return inputs.stream().map(ItemStack::copy).toList();
    }

    @Override
    public ItemStack output() {
        return output.copy();
    }
}
