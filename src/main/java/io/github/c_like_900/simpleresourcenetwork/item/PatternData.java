package io.github.c_like_900.simpleresourcenetwork.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Data payload stored on a Crafting Pattern item, representing a recipe and its product. Supports both standard 3x3
 * crafting table recipes (isProcessing = false) and processing recipes for external machines (isProcessing = true, like
 * Furnaces, Smelters, etc.).
 */
public record PatternData(List<ItemStack> inputs, List<ItemStack> outputs, boolean isProcessing) {
    public static final PatternData EMPTY = new PatternData(List.of(), List.of(), false);

    public PatternData(List<ItemStack> inputs, ItemStack output, boolean isProcessing) {
        this(inputs, (output != null && !output.isEmpty()) ? List.of(output) : List.of(), isProcessing);
    }

    public PatternData(List<ItemStack> inputs, ItemStack output) {
        this(inputs, output, false);
    }

    public ItemStack output() {
        return (outputs != null && !outputs.isEmpty()) ? outputs.get(0) : ItemStack.EMPTY;
    }

    public static final Codec<PatternData> CODEC =
            RecordCodecBuilder.create(
                    inst ->
                            inst.group(
                                            ItemStack.OPTIONAL_CODEC
                                                    .listOf()
                                                    .fieldOf("inputs")
                                                    .forGetter(PatternData::inputs),
                                            ItemStack.OPTIONAL_CODEC
                                                    .listOf()
                                                    .optionalFieldOf("outputs")
                                                    .forGetter(p -> java.util.Optional.of(p.outputs())),
                                            ItemStack.OPTIONAL_CODEC
                                                    .optionalFieldOf("output")
                                                    .forGetter(p -> java.util.Optional.of(p.output())),
                                            Codec.BOOL
                                                    .optionalFieldOf("is_processing", false)
                                                    .forGetter(PatternData::isProcessing))
                                    .apply(
                                            inst,
                                            (inputs, outputsOpt, singleOutputOpt, isProcessing) -> {
                                                List<ItemStack> outputsList;
                                                if (outputsOpt.isPresent() && !outputsOpt.get().isEmpty()) {
                                                    outputsList = outputsOpt.get();
                                                } else if (singleOutputOpt.isPresent()
                                                        && !singleOutputOpt.get().isEmpty()) {
                                                    outputsList = List.of(singleOutputOpt.get());
                                                } else {
                                                    outputsList = List.of();
                                                }
                                                return new PatternData(inputs, outputsList, isProcessing);
                                            }));

    public static final StreamCodec<RegistryFriendlyByteBuf, PatternData> STREAM_CODEC =
            StreamCodec.composite(
                    ItemStack.OPTIONAL_LIST_STREAM_CODEC,
                    PatternData::inputs,
                    ItemStack.OPTIONAL_LIST_STREAM_CODEC,
                    PatternData::outputs,
                    ByteBufCodecs.BOOL,
                    PatternData::isProcessing,
                    PatternData::new);

    public boolean isValid() {
        return outputs != null && outputs.stream().anyMatch(stack -> stack != null && !stack.isEmpty());
    }
}
