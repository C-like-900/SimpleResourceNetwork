package io.github.c_like_900.simpleresourcenetwork.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.List;
import java.util.function.Consumer;

/**
 * Global Network Upgrade item installed in the Controller.
 * Increases transfer speed (reduces tick delay) and increases stack transfer count.
 */
public class UpgradeItem extends Item {
    public enum Tier {
        IRON(1, 15, 8, "item.simple_resource_network.upgrade_iron.desc"),
        GOLD(2, 10, 16, "item.simple_resource_network.upgrade_gold.desc"),
        DIAMOND(3, 5, 32, "item.simple_resource_network.upgrade_diamond.desc"),
        NETHERITE(4, 2, 64, "item.simple_resource_network.upgrade_netherite.desc"),
        END(5, 1, 64, "item.simple_resource_network.upgrade_end.desc");

        private final int level;
        private final int tickDelay;
        private final int stackSize;
        private final String descriptionKey;

        Tier(int level, int tickDelay, int stackSize, String descriptionKey) {
            this.level = level;
            this.tickDelay = tickDelay;
            this.stackSize = stackSize;
            this.descriptionKey = descriptionKey;
        }

        public int getLevel() {
            return level;
        }

        public int getTickDelay() {
            return tickDelay;
        }

        public int getStackSize() {
            return stackSize;
        }

        public String getDescriptionKey() {
            return descriptionKey;
        }
    }

    private final Tier tier;

    public UpgradeItem(Tier tier, Properties properties) {
        super(properties.stacksTo(16));
        this.tier = tier;
    }

    public Tier getTier() {
        return tier;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltipAdder, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltipAdder, flag);
        tooltipAdder.accept(Component.translatable(tier.getDescriptionKey()));
    }
}
