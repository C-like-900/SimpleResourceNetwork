package io.github.c_like_900.simpleresourcenetwork.experience;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import java.util.Locale;
import java.util.function.Consumer;

public final class XpObeliskBlockItem extends BlockItem {
    public XpObeliskBlockItem(Block block, Properties properties) {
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
        XpObeliskData data = stack.get(XpObeliskFeature.DATA.get());
        if (data != null && data.xp() > 0L) {
            int levels = XpMath.levelForXp(data.xp());
            tooltip.accept(
                    Component.literal(String.format(Locale.ROOT, "Опыт: %d ур. (%,d XP)", levels, data.xp()))
                            .withStyle(ChatFormatting.GREEN));
        }
        tooltip.accept(Component.literal("Накопленный опыт сохраняется при переносе.").withStyle(ChatFormatting.GRAY));
        tooltip.accept(
                Component.literal("Ёмкость и радиус магнита растут от контроллера.")
                        .withStyle(ChatFormatting.DARK_GRAY));
    }
}
