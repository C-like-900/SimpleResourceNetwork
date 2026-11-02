package io.github.c_like_900.simpleresourcenetwork.generator;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/** Complete movable machine state. Real input/output stacks are owned exclusively by this component. */
public record MatterSynthesizerData(
        ItemStack sample,
        long contributed,
        long required,
        boolean unlocked,
        boolean paused,
        int energy,
        int progressTicks,
        ItemStack input,
        ItemStack output) {
    public static final long MAX_REQUIRED = GeneratorConfig.MAX_REQUIRED;
    public static final int ENERGY_CAPACITY = 100_000;
    public static final MatterSynthesizerData EMPTY =
            new MatterSynthesizerData(ItemStack.EMPTY, 0, 0, false, false, 0, 0, ItemStack.EMPTY, ItemStack.EMPTY);

    private record Saved(
            ItemStack sample,
            long contributed,
            long required,
            boolean unlocked,
            boolean paused,
            int energy,
            int progressTicks,
            ItemStack input,
            ItemStack output) {}

    private static final Codec<Saved> SAVED_CODEC =
            RecordCodecBuilder.create(
                    instance ->
                            instance.group(
                                            ItemStack.OPTIONAL_CODEC
                                                    .optionalFieldOf("sample", ItemStack.EMPTY)
                                                    .forGetter(Saved::sample),
                                            Codec.LONG.optionalFieldOf("contributed", 0L).forGetter(Saved::contributed),
                                            Codec.LONG.optionalFieldOf("required", 0L).forGetter(Saved::required),
                                            Codec.BOOL.optionalFieldOf("unlocked", false).forGetter(Saved::unlocked),
                                            Codec.BOOL.optionalFieldOf("paused", false).forGetter(Saved::paused),
                                            Codec.intRange(0, ENERGY_CAPACITY)
                                                    .optionalFieldOf("energy", 0)
                                                    .forGetter(Saved::energy),
                                            Codec.intRange(0, GeneratorConfig.MAX_CYCLE_TICKS)
                                                    .optionalFieldOf("progress", 0)
                                                    .forGetter(Saved::progressTicks),
                                            ItemStack.OPTIONAL_CODEC
                                                    .optionalFieldOf("input", ItemStack.EMPTY)
                                                    .forGetter(Saved::input),
                                            ItemStack.OPTIONAL_CODEC
                                                    .optionalFieldOf("output", ItemStack.EMPTY)
                                                    .forGetter(Saved::output))
                                    .apply(instance, Saved::new));
    public static final Codec<MatterSynthesizerData> CODEC =
            SAVED_CODEC.flatXmap(
                    saved -> {
                        try {
                            return DataResult.success(
                                    new MatterSynthesizerData(
                                            saved.sample(),
                                            saved.contributed(),
                                            saved.required(),
                                            saved.unlocked(),
                                            saved.paused(),
                                            saved.energy(),
                                            saved.progressTicks(),
                                            saved.input(),
                                            saved.output()));
                        } catch (IllegalArgumentException invalidState) {
                            return DataResult.error(invalidState::getMessage);
                        }
                    },
                    data ->
                            DataResult.success(
                                    new Saved(
                                            data.sample(),
                                            data.contributed(),
                                            data.required(),
                                            data.unlocked(),
                                            data.paused(),
                                            data.energy(),
                                            data.progressTicks(),
                                            data.input(),
                                            data.output())));
    public static final StreamCodec<RegistryFriendlyByteBuf, MatterSynthesizerData> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public MatterSynthesizerData {
        if (sample == null
                || input == null
                || output == null
                || contributed < 0
                || required < 0
                || required > MAX_REQUIRED
                || contributed > required
                || energy < 0
                || energy > ENERGY_CAPACITY
                || progressTicks < 0
                || progressTicks > GeneratorConfig.MAX_CYCLE_TICKS
                || (!sample.isEmpty() && (!isOrdinarySample(sample) || sample.getCount() != 1 || required == 0))
                || (sample.isEmpty() && (required != 0 || contributed != 0 || unlocked))
                || (unlocked != (!sample.isEmpty() && contributed == required))
                || (!input.isEmpty() && input.getCount() > Math.min(64, input.getMaxStackSize()))
                || (!output.isEmpty()
                        && (!unlocked
                                || !ItemStack.isSameItemSameComponents(sample, output)
                                || output.getCount() > Math.min(64, output.getMaxStackSize())))) {
            throw new IllegalArgumentException("Invalid matter synthesizer state");
        }
        sample = sample.copy();
        input = input.copy();
        output = output.copy();
    }

    /** Component equality, rather than item identity, excludes names, damage, containers and custom mod data. */
    public static boolean isOrdinarySample(ItemStack stack) {
        return stack != null
                && !stack.isEmpty()
                && !BuiltInRegistries.ITEM
                        .getKey(stack.getItem())
                        .toString()
                        .equals("simple_resource_network:matter_synthesizer")
                && ItemStack.isSameItemSameComponents(stack, stack.getItem().getDefaultInstance());
    }

    @Override
    public ItemStack sample() {
        return sample.copy();
    }

    @Override
    public ItemStack input() {
        return input.copy();
    }

    @Override
    public ItemStack output() {
        return output.copy();
    }
}
