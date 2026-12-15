package io.github.c_like_900.simpleresourcenetwork.stock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Persistent auto stock-keeping rule owned by the Controller. When {@code stored + inFlight < minAmount}, the network
 * automatically requests autocrafting up to {@code maxAmount}.
 */
public record StockKeepRule(ItemStack item, int minAmount, int maxAmount, boolean enabled) {
    public static final int MAX_AMOUNT = 1_000_000;
    public static final int MAX_RULES = 256;

    public static final Codec<StockKeepRule> CODEC =
            RecordCodecBuilder.create(
                    inst ->
                            inst.group(
                                            ItemStack.CODEC.fieldOf("item").forGetter(StockKeepRule::item),
                                            Codec.intRange(0, MAX_AMOUNT)
                                                    .fieldOf("min")
                                                    .forGetter(StockKeepRule::minAmount),
                                            Codec.intRange(1, MAX_AMOUNT)
                                                    .fieldOf("max")
                                                    .forGetter(StockKeepRule::maxAmount),
                                            Codec.BOOL
                                                    .optionalFieldOf("enabled", true)
                                                    .forGetter(StockKeepRule::enabled))
                                    .apply(inst, StockKeepRule::new));

    public static final Codec<List<StockKeepRule>> LIST_CODEC = CODEC.listOf(0, MAX_RULES);

    public StockKeepRule {
        if (item == null || item.isEmpty()) {
            throw new IllegalArgumentException("StockKeepRule item cannot be empty");
        }
        item = item.copyWithCount(1);
        minAmount = Math.clamp(minAmount, 0, MAX_AMOUNT);
        maxAmount = Math.clamp(maxAmount, Math.max(1, minAmount), MAX_AMOUNT);
    }

    public boolean matches(ItemStack candidate) {
        return candidate != null && !candidate.isEmpty() && ItemStack.isSameItemSameComponents(item, candidate);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof StockKeepRule rule
                && minAmount == rule.minAmount
                && maxAmount == rule.maxAmount
                && enabled == rule.enabled
                && ItemStack.isSameItemSameComponents(item, rule.item);
    }

    @Override
    public int hashCode() {
        int result = ItemStack.hashItemAndComponents(item);
        result = 31 * result + minAmount;
        result = 31 * result + maxAmount;
        result = 31 * result + Boolean.hashCode(enabled);
        return result;
    }
}
