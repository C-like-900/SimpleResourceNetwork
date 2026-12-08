package io.github.c_like_900.simpleresourcenetwork.energycell;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import java.util.Locale;
import java.util.function.Consumer;

public final class EnergyCellBlockItem extends BlockItem {
    public EnergyCellBlockItem(Block block, Properties properties) {
        super(block, properties.stacksTo(1));
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> tooltip,
            TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        EnergyCellData data = stack.get(EnergyCellFeature.DATA.get());
        if (data != null && data.energy() > 0L) {
            tooltip.accept(
                    Component.literal(String.format(Locale.ROOT, "Заряд: %,d FE", data.energy()))
                            .withStyle(ChatFormatting.AQUA));
        }
        tooltip.accept(
                Component.literal("Заряд и режимы сторон сохраняются при переносе.").withStyle(ChatFormatting.GRAY));
        tooltip.accept(
                Component.literal("Ёмкость и мощность растут от подключённого контроллера.")
                        .withStyle(ChatFormatting.DARK_GRAY));
    }
}
