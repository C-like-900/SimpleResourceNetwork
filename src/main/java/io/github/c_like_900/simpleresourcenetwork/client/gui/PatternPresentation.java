package io.github.c_like_900.simpleresourcenetwork.client.gui;

import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Client presentation only. The physical slot and carried stack remain the encoded pattern. */
public final class PatternPresentation {
    private PatternPresentation() {}

    /** Independent display stack: callers may decorate it without modifying the recipe or inventory. */
    public static ItemStack icon(ItemStack pattern) {
        if (pattern.isEmpty()) {
            return ItemStack.EMPTY;
        }
        PatternData data = CraftingPatternItem.getPatternData(pattern);
        if (!data.isValid()) {
            return pattern.copy();
        }
        return data.outputs().stream()
                .filter(stack -> stack != null && !stack.isEmpty())
                .findFirst()
                .map(ItemStack::copy)
                .orElseGet(pattern::copy);
    }

    /** Same recipe details for physical pattern slots and read-only referenced patterns. */
    public static List<Component> tooltip(ItemStack pattern) {
        PatternData data = CraftingPatternItem.getPatternData(pattern);
        List<Component> lines = new ArrayList<>();
        if (!data.isValid()) {
            lines.add(pattern.getHoverName());
            lines.add(Component.literal("Шаблон без записанного рецепта").withStyle(ChatFormatting.GRAY));
            return lines;
        }
        lines.add(icon(pattern).getHoverName());
        lines.add(
                Component.literal(data.isProcessing() ? "Рецепт обработки" : "Рецепт верстака")
                        .withStyle(data.isProcessing() ? ChatFormatting.AQUA : ChatFormatting.YELLOW));
        lines.add(Component.literal("Результат:").withStyle(ChatFormatting.GOLD));
        for (ItemStack output : data.outputs()) {
            if (output != null && !output.isEmpty()) {
                lines.add(amountLine(output, ChatFormatting.YELLOW));
            }
        }
        lines.add(Component.literal("Ингредиенты:").withStyle(ChatFormatting.GRAY));
        List<ItemStack> combined = new ArrayList<>();
        for (ItemStack ingredient : data.inputs()) {
            if (ingredient == null || ingredient.isEmpty()) {
                continue;
            }
            ItemStack existing =
                    combined.stream()
                            .filter(s -> ItemStack.isSameItemSameComponents(s, ingredient))
                            .findFirst()
                            .orElse(null);
            if (existing == null) {
                combined.add(ingredient.copy());
            } else {
                existing.grow(ingredient.getCount());
            }
        }
        if (combined.isEmpty()) {
            lines.add(Component.literal("  Не требуются").withStyle(ChatFormatting.DARK_GRAY));
        } else {
            for (ItemStack ingredient : combined) {
                lines.add(amountLine(ingredient, ChatFormatting.GRAY));
            }
        }
        return lines;
    }

    private static Component amountLine(ItemStack stack, ChatFormatting color) {
        return Component.literal("  ").append(stack.getHoverName()).append(" ×" + stack.getCount()).withStyle(color);
    }
}
