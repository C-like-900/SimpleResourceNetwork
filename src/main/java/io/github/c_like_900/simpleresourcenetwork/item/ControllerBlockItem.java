package io.github.c_like_900.simpleresourcenetwork.item;

import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import java.util.function.Consumer;

/** Developed controllers carry their own immutable data, rather than a player's progression. */
public class ControllerBlockItem extends BlockItem {
    public ControllerBlockItem(Block block, Properties properties) {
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
        var data = stack.get(ModDataComponents.CONTROLLER_DATA.get());
        if (data == null) {
            return;
        }
        for (DevelopmentAttribute branch : DevelopmentAttribute.values()) {
            tooltip.accept(Component.literal("§7" + branch.label() + ": §e" + data.levels().get(branch.ordinal())));
        }
        tooltip.accept(Component.literal("§7Фильтров сети: §b" + data.filters().size()));
        tooltip.accept(Component.literal("§8Развитие сохранится после установки"));
    }
}
