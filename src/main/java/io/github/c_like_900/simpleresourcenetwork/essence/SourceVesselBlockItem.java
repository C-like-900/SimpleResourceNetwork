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

public final class SourceVesselBlockItem extends BlockItem {
    public SourceVesselBlockItem(Block block, Properties properties) {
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
        SourceVesselData data = stack.get(EssenceFeature.SOURCE_DATA.get());
        if (data != null && data.source() > 0L) {
            tooltip.accept(
                    Component.literal(String.format(Locale.ROOT, "Исток: %,d ед.", data.source()))
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        tooltip.accept(
                Component.literal("Хранилище истока (совместимо с Ars Nouveau).").withStyle(ChatFormatting.GRAY));
        tooltip.accept(
                Component.literal("Ёмкость и радиус растут от подключённого контроллера.")
                        .withStyle(ChatFormatting.DARK_GRAY));
    }
}
