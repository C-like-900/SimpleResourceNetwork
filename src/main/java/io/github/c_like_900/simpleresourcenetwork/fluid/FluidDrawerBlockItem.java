package io.github.c_like_900.simpleresourcenetwork.fluid;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import java.util.Locale;
import java.util.function.Consumer;

public final class FluidDrawerBlockItem extends BlockItem {
    public FluidDrawerBlockItem(Block block, Properties properties) {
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
        FluidDrawerData data = stack.get(FluidFeature.DRAWER_DATA.get());
        if (data != null && !data.fluid().isEmpty()) {
            String lockSuffix = data.locked() ? " [Заблокирован]" : "";
            tooltip.accept(
                    Component.literal(
                                    String.format(
                                            Locale.ROOT,
                                            "%s: %,d mB%s",
                                            data.fluid().getHoverName().getString(),
                                            data.amount(),
                                            lockSuffix))
                            .withStyle(ChatFormatting.AQUA));
        }
        tooltip.accept(Component.literal("Содержимое сохраняется при переносе.").withStyle(ChatFormatting.GRAY));
        tooltip.accept(
                Component.literal("Ёмкость растёт от подключённого контроллера.").withStyle(ChatFormatting.DARK_GRAY));
    }
}
