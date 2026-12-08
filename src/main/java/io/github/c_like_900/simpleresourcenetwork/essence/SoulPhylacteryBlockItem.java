package io.github.c_like_900.simpleresourcenetwork.essence;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import java.util.Locale;
import java.util.function.Consumer;

public final class SoulPhylacteryBlockItem extends BlockItem {
    public SoulPhylacteryBlockItem(Block block, Properties properties) {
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
        SoulPhylacteryData data = stack.get(EssenceFeature.SOUL_DATA.get());
        if (data != null && data.souls() > 0L) {
            tooltip.accept(
                    Component.literal(String.format(Locale.ROOT, "Душ: %,d", data.souls()))
                            .withStyle(ChatFormatting.AQUA));
        }
        tooltip.accept(
                Component.literal("Хранилище душ (совместимо с Industrial Foregoing: Souls).")
                        .withStyle(ChatFormatting.GRAY));
        tooltip.accept(
                Component.literal("Ёмкость и радиус жатвы растут от подключённого контроллера.")
                        .withStyle(ChatFormatting.DARK_GRAY));
    }
}
