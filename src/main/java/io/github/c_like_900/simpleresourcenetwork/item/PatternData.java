package io.github.c_like_900.simpleresourcenetwork.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Data payload stored on a Crafting Pattern item, representing a 3x3 recipe and its product.
 */
public record PatternData(List<ItemStack> inputs, ItemStack output) {
    public static final PatternData EMPTY = new PatternData(List.of(), ItemStack.EMPTY);

    public static final Codec<PatternData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            ItemStack.OPTIONAL_CODEC.listOf().fieldOf("inputs").forGetter(PatternData::inputs),
            ItemStack.OPTIONAL_CODEC.fieldOf("output").forGetter(PatternData::output)
    ).apply(inst, PatternData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, PatternData> STREAM_CODEC = StreamCodec.composite(
            ItemStack.OPTIONAL_LIST_STREAM_CODEC, PatternData::inputs,
            ItemStack.OPTIONAL_STREAM_CODEC, PatternData::output,
            PatternData::new
    );

    public boolean isValid() {
        return output != null && !output.isEmpty();
    }
}
