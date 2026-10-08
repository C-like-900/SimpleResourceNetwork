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
        IRON(1, 12, 16, 0.20, 50_000, "item.simple_resource_network.upgrade_iron.desc"),
        GOLD(2, 8, 32, 0.40, 100_000, "item.simple_resource_network.upgrade_gold.desc"),
        DIAMOND(3, 4, 64, 0.60, 250_000, "item.simple_resource_network.upgrade_diamond.desc"),
        NETHERITE(4, 2, 192, 0.75, 500_000, "item.simple_resource_network.upgrade_netherite.desc"),
        END(5, 1, 1728, 0.90, 1_000_000, "item.simple_resource_network.upgrade_end.desc");

        private final int level;
        private final int tickDelay;
        private final int stackSize;
        private final double energyDiscount;
        private final int energyBufferBonus;
        private final String descriptionKey;

        Tier(int level, int tickDelay, int stackSize, double energyDiscount, int energyBufferBonus, String descriptionKey) {
            this.level = level;
            this.tickDelay = tickDelay;
            this.stackSize = stackSize;
            this.energyDiscount = energyDiscount;
            this.energyBufferBonus = energyBufferBonus;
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

        public double getEnergyDiscount() {
            return energyDiscount;
        }

        public int getEnergyBufferBonus() {
            return energyBufferBonus;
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
        String stackInfo = tier.getStackSize() >= 64
                ? (tier.getStackSize() / 64) + " стак. (" + tier.getStackSize() + " шт.)"
                : tier.getStackSize() + " шт.";
        tooltipAdder.accept(Component.literal("§7• Скорость: §fкаждые " + tier.getTickDelay() + " такта(ов)"));
        tooltipAdder.accept(Component.literal("§7• Передача: §e" + stackInfo));
        tooltipAdder.accept(Component.literal("§7• Буфер энергии: §6+" + String.format("%,d", tier.getEnergyBufferBonus()) + " FE"));
        int drawerCap = switch (tier) {
            case IRON -> 8_192;
            case GOLD -> 32_768;
            case DIAMOND -> 131_072;
            case NETHERITE -> 524_288;
            case END -> 2_097_152;
        };
        tooltipAdder.accept(Component.literal("§7• Ящик ресурсов: §b" + String.format("%,d", drawerCap) + " шт. §7(" + (drawerCap / 64) + " стак.)"));
        int discountPct = (int) Math.round(tier.getEnergyDiscount() * 100);
        if (discountPct > 0) {
            tooltipAdder.accept(Component.literal("§7• Энергия ретрансляторов: §a-" + discountPct + "%"));
        }
    }
}
