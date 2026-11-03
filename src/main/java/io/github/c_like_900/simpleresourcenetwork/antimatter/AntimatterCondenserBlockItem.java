package io.github.c_like_900.simpleresourcenetwork.antimatter;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import java.util.Locale;
import java.util.function.Consumer;

public final class AntimatterCondenserBlockItem extends BlockItem {
    public AntimatterCondenserBlockItem(Block block, Properties properties) {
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
        AntimatterCondenserData data = stack.get(AntimatterFeature.DATA.get());
        long required = data == null ? AntimatterConfig.requiredItems() : data.required();
        long progress = data == null ? 0 : data.progress();
        tooltip.accept(
                Component.literal(String.format(Locale.ROOT, "Предметов: %,d / %,d", progress, required))
                        .withStyle(ChatFormatting.AQUA));
        tooltip.accept(
                Component.literal("Любые предметы на входе уничтожаются вместе с содержимым.")
                        .withStyle(ChatFormatting.RED));
        tooltip.accept(
                Component.literal("Слоты и прогресс сохраняются при переносе.").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.accept(
                Component.literal("Для крафта синтезатора очистите слоты; прогресс будет потрачен.")
                        .withStyle(ChatFormatting.DARK_GRAY));
    }
}
