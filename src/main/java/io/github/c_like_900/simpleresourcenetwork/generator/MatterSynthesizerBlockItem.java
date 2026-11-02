package io.github.c_like_900.simpleresourcenetwork.generator;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import java.util.Locale;
import java.util.function.Consumer;

/** A moved synthesizer remains identifiable without placing it or exposing its complete component data. */
public final class MatterSynthesizerBlockItem extends BlockItem {
    public MatterSynthesizerBlockItem(Block block, Properties properties) {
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
        MatterSynthesizerData data = stack.get(GeneratorFeature.DATA.get());
        if (data != null && !data.sample().isEmpty()) {
            tooltip.accept(
                    Component.literal("Ресурс: ").append(data.sample().getHoverName()).withStyle(ChatFormatting.AQUA));
            tooltip.accept(
                    Component.literal(
                                    String.format(Locale.ROOT, "Вклад: %,d / %,d", data.contributed(), data.required()))
                            .withStyle(ChatFormatting.GRAY));
            if (data.unlocked()) {
                tooltip.accept(Component.literal("Синтез навсегда разблокирован").withStyle(ChatFormatting.GREEN));
            }
            if (data.paused()) {
                tooltip.accept(Component.literal("Приостановлен").withStyle(ChatFormatting.YELLOW));
            }
        }
        tooltip.accept(
                Component.literal("Образец не тратится. Тип закрепляется первым вкладом.")
                        .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.accept(
                Component.literal("Вложенные ресурсы не возвращаются; состояние сохраняется при переносе.")
                        .withStyle(ChatFormatting.DARK_GRAY));
    }
}
