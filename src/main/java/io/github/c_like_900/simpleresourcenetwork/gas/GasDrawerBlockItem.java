package io.github.c_like_900.simpleresourcenetwork.gas;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import java.util.Locale;
import java.util.function.Consumer;

public final class GasDrawerBlockItem extends BlockItem {
    public GasDrawerBlockItem(Block block, Properties properties) {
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
        GasDrawerData data = stack.get(GasFeature.DRAWER_DATA.get());
        if (data != null && !data.chemical().isEmpty()) {
            String lockSuffix = data.locked() ? " [Заблокирован]" : "";
            tooltip.accept(
                    Component.literal(
                                    String.format(
                                            Locale.ROOT,
                                            "%s: %,d mB%s",
                                            data.chemical().getHoverName().getString(),
                                            data.amount(),
                                            lockSuffix))
                            .withStyle(ChatFormatting.GREEN));
        }
        tooltip.accept(Component.literal("Хранилище газов (Mekanism).").withStyle(ChatFormatting.GRAY));
        tooltip.accept(
                Component.literal("Ёмкость растёт от подключённого контроллера.").withStyle(ChatFormatting.DARK_GRAY));
    }
}
