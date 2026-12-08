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

public final class FluidVaultBlockItem extends BlockItem {
    public FluidVaultBlockItem(Block block, Properties properties) {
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
        FluidVaultData data = stack.get(FluidFeature.VAULT_DATA.get());
        if (data != null && !data.cells().isEmpty()) {
            tooltip.accept(
                    Component.literal(
                                    String.format(
                                            Locale.ROOT,
                                            "Объём: %s; занято ячеек: %d",
                                            FluidFormat.formatAmount(data.getTotalStoredMb()),
                                            data.cells().size()))
                            .withStyle(ChatFormatting.AQUA));
        }
        tooltip.accept(Component.literal("Содержимое сохраняется при переносе.").withStyle(ChatFormatting.GRAY));
        tooltip.accept(
                Component.literal("Улучшения действуют от подключённого контроллера.")
                        .withStyle(ChatFormatting.DARK_GRAY));
    }
}
