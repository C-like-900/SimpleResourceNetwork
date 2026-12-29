package io.github.c_like_900.simpleresourcenetwork.deconstructor;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * Pure, deterministic math for the Quantum Deconstructor: 25%–50% ingredient recovery, linear durability scaling to
 * prevent mob-farm duping, deterministic fractional-credit accumulation, energy cost scaling, and vanilla-balanced
 * enchantment XP extraction (XP only — never enchanted book stripping).
 */
public final class DeconstructorMath {
    public static final int MIN_EFFICIENCY_PERCENT = 25;
    public static final int MAX_EFFICIENCY_PERCENT = 50;
    public static final int BASE_ENERGY_PER_OP = 1_200;
    public static final int ENERGY_STEP_PER_SPEED_LEVEL = 300;
    public static final int MAX_XP_PER_ITEM = 5_000;
    private static final double EPSILON = 1e-9;

    public record CreditStep(int emittedWhole, double nextCredit) {}

    private DeconstructorMath() {}

    /** Clamps configured efficiency percentage strictly within 25%..50%. */
    public static int clampEfficiencyPercent(int rawPercent) {
        return Math.clamp(rawPercent, MIN_EFFICIENCY_PERCENT, MAX_EFFICIENCY_PERCENT);
    }

    /** Energy cost per deconstruction operation: scales from 1,200 FE (lv 0) to 2,400 FE (lv 4). */
    public static int energyCostForSpeedLevel(int speedLevel) {
        return BASE_ENERGY_PER_OP + Math.clamp(speedLevel, 0, 5) * ENERGY_STEP_PER_SPEED_LEVEL;
    }

    /** Remaining durability ratio in [0.0, 1.0]. Non-damageable items always return 1.0. */
    public static double durabilityFactor(int damageValue, int maxDamage) {
        if (maxDamage <= 0) {
            return 1.0;
        }
        int remaining = Math.clamp(maxDamage - damageValue, 0, maxDamage);
        return (double) remaining / (double) maxDamage;
    }

    public static double durabilityFactor(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.isDamageableItem() || stack.getMaxDamage() <= 0) {
            return 1.0;
        }
        return durabilityFactor(stack.getDamageValue(), stack.getMaxDamage());
    }

    /** Effective material yield multiplier in [0.0, 0.50], scaling linearly with remaining durability. */
    public static double effectiveYieldRatio(int efficiencyPercent, double durabilityRatio) {
        double base = clampEfficiencyPercent(efficiencyPercent) / 100.0;
        return base * Math.clamp(durabilityRatio, 0.0, 1.0);
    }

    /**
     * Deterministically accumulates fractional ingredient yields so exact КПД (25%–50%) is strictly conserved across
     * multiple items without RNG frustration or lucky over-production.
     */
    public static CreditStep applyFractionalYield(double previousCredit, int recipeIngredientCount, double yieldRatio) {
        double safePrev = Math.clamp(previousCredit, 0.0, 1.0 - EPSILON);
        double clampedRatio = Math.clamp(yieldRatio, 0.0, 0.5);
        if (recipeIngredientCount <= 0 || clampedRatio <= 0.0) {
            return new CreditStep(0, safePrev);
        }
        double total = safePrev + recipeIngredientCount * clampedRatio;
        int whole = (int) Math.floor(total + EPSILON);
        double remainder = Math.max(0.0, total - whole);
        if (remainder < EPSILON) {
            remainder = 0.0;
        }
        return new CreditStep(whole, remainder);
    }

    /**
     * Pure Grindstone-equivalent XP yield from a single enchantment's minimum enchanting table cost. Mirrors vanilla
     * Grindstone's average (75% of minCost, floored, minimum 1 XP per valid non-curse enchantment).
     */
    public static int xpFromEnchantmentMinCost(int minCost) {
        if (minCost <= 0) {
            return 0;
        }
        return Math.max(1, (minCost * 3) / 4);
    }

    /**
     * Computes deterministic vanilla-balanced XP extractable from all non-curse enchantments on an item (or stored on
     * an Enchanted Book). Returns 0 if the item carries no extractable enchantments.
     */
    public static int calculateEnchantmentXp(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        long totalMinCost = 0L;
        ItemEnchantments applied = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        totalMinCost += sumMinCost(applied);
        ItemEnchantments stored = stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
        totalMinCost += sumMinCost(stored);
        if (totalMinCost <= 0L) {
            return 0;
        }
        return (int) Math.min(MAX_XP_PER_ITEM, Math.max(1L, (totalMinCost * 3L) / 4L));
    }

    private static long sumMinCost(ItemEnchantments enchantments) {
        if (enchantments == null || enchantments.isEmpty()) {
            return 0L;
        }
        long sum = 0L;
        for (var entry : enchantments.entrySet()) {
            Holder<Enchantment> holder = entry.getKey();
            int level = entry.getIntValue();
            if (level <= 0 || holder == null) {
                continue;
            }
            if (holder.is(net.minecraft.tags.EnchantmentTags.CURSE)) {
                continue;
            }
            sum += Math.max(1, holder.value().getMinCost(level));
        }
        return sum;
    }

    /**
     * Guard against trivial 1-to-1 conversion cycles (e.g. dye/button flips) and 1-to-9 storage block unpacking loops
     * (e.g. iron_block -> 9 iron_ingots).
     */
    public static boolean isSafeRecipeShape(int totalIngredientSlots, int distinctIngredients, int outputCount) {
        if (totalIngredientSlots <= 0 || distinctIngredients <= 0 || outputCount <= 0) {
            return false;
        }
        // Reject 1-ingredient -> 1-output (recolor/toggle cycles) and 1-ingredient -> >=9 unpacking (storage blocks)
        if (totalIngredientSlots == 1 && (outputCount == 1 || outputCount >= 9)) {
            return false;
        }
        // Reject 9 identical items -> 1 storage block so players don't lose half their ingots on block unpacking
        if (totalIngredientSlots == 9 && distinctIngredients == 1 && outputCount == 1) {
            return false;
        }
        return true;
    }
}
