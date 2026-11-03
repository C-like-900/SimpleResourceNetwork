package io.github.c_like_900.simpleresourcenetwork.antimatter;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.Holder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;

import java.util.stream.Stream;

/** Upgrading the machine may spend conversion credit, but must never swallow real inventory stacks. */
public record EmptyCondenserIngredient() implements ICustomIngredient {
    public static final MapCodec<EmptyCondenserIngredient> CODEC = MapCodec.unit(new EmptyCondenserIngredient());

    @Override
    public boolean test(ItemStack stack) {
        if (!stack.is(AntimatterFeature.ITEM.get())) {
            return false;
        }
        AntimatterCondenserData data = stack.get(AntimatterFeature.DATA.get());
        return data == null || (data.output().isEmpty() && data.inputs().stream().allMatch(ItemStack::isEmpty));
    }

    @Override
    public Stream<Holder<Item>> items() {
        return Stream.of(AntimatterFeature.ITEM.get().builtInRegistryHolder());
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    @Override
    public IngredientType<?> getType() {
        return AntimatterFeature.EMPTY_CONDENSER_INGREDIENT.get();
    }
}
