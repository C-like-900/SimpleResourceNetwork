package io.github.c_like_900.simpleresourcenetwork.relay;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import java.util.function.Consumer;

public final class RelayBlockItem extends BlockItem {
    public RelayBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> tooltip,
            TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        int level = RelayProgression.clampLevel(stack.getOrDefault(RelayFeature.LEVEL.get(), 0));
        tooltip.accept(
                Component.literal("§7Связей: §b" + RelayProgression.capacity(level) + " §7(уровень " + level + "/3)"));
        tooltip.accept(Component.literal("§8ПКМ: развитие ретранслятора"));
    }
}
