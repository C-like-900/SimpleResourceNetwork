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

public final class GasVaultBlockItem extends BlockItem {
    public GasVaultBlockItem(Block block, Properties properties) {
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
        GasVaultData data = stack.get(GasFeature.VAULT_DATA.get());
        if (data != null && !data.cells().isEmpty()) {
            tooltip.accept(
                    Component.literal(
                                    String.format(
                                            Locale.ROOT,
                                            "Объём: %s; занято ячеек: %d",
                                            GasFormat.formatAmount(data.getTotalStoredMb()),
                                            data.cells().size()))
                            .withStyle(ChatFormatting.GREEN));
        }
        tooltip.accept(Component.literal("Многоячеечное хранилище газов (Mekanism).").withStyle(ChatFormatting.GRAY));
        tooltip.accept(
                Component.literal("Улучшения действуют от подключённого контроллера.")
                        .withStyle(ChatFormatting.DARK_GRAY));
    }
}
