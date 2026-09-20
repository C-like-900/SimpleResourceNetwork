package io.github.c_like_900.simpleresourcenetwork.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Data payload stored on a Crafting Pattern item, representing a recipe and its product.
 * Supports both standard 3x3 crafting table recipes (isProcessing = false)
 * and processing recipes for external machines (isProcessing = true, like Furnaces, Smelters, etc.).
 */
public record PatternData(List<ItemStack> inputs, ItemStack output, boolean isProcessing) {
    public static final PatternData EMPTY = new PatternData(List.of(), ItemStack.EMPTY, false);

    public PatternData(List<ItemStack> inputs, ItemStack output) {
        this(inputs, output, false);
    }

    public static final Codec<PatternData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            ItemStack.OPTIONAL_CODEC.listOf().fieldOf("inputs").forGetter(PatternData::inputs),
            ItemStack.OPTIONAL_CODEC.fieldOf("output").forGetter(PatternData::output),
            Codec.BOOL.optionalFieldOf("is_processing", false).forGetter(PatternData::isProcessing)
    ).apply(inst, PatternData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, PatternData> STREAM_CODEC = StreamCodec.composite(
            ItemStack.OPTIONAL_LIST_STREAM_CODEC, PatternData::inputs,
            ItemStack.OPTIONAL_STREAM_CODEC, PatternData::output,
            ByteBufCodecs.BOOL, PatternData::isProcessing,
            PatternData::new
    );

    public boolean isValid() {
        return output != null && !output.isEmpty();
    }
}
