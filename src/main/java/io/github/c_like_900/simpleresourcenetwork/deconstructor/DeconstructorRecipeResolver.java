package io.github.c_like_900.simpleresourcenetwork.deconstructor;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.NormalCraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Resolves and caches safe crafting recipe breakdowns for the Quantum Deconstructor directly from the server's live
 * {@link RecipeManager}. Enforces the {@code #simple_resource_network:non_deconstructable} datapack blacklist, rejects
 * container-remainder exploits (buckets/bottles), rejects self-referential or storage-block packaging loops, and
 * deterministically picks canonical vanilla items for tag ingredients.
 */
public final class DeconstructorRecipeResolver {
    public record IngredientAmount(Item item, int count) {}

    public record DeconstructionRecipe(int requiredInputCount, List<IngredientAmount> ingredients) {}

    private static final Map<RecipeManager, Map<Item, DeconstructionRecipe>> CACHE = new WeakHashMap<>();

    private DeconstructorRecipeResolver() {}

    public static @Nullable DeconstructionRecipe resolve(ServerLevel level, ItemStack stack) {
        if (level == null || stack == null || stack.isEmpty()) {
            return null;
        }
        if (stack.is(DeconstructorFeature.NON_DECONSTRUCTABLE)) {
            return null;
        }
        Map<Item, DeconstructionRecipe> table = getOrBuildTable(level.recipeAccess());
        return table.get(stack.getItem());
    }

    public static boolean canDeconstructItem(ServerLevel level, ItemStack stack, boolean xpExtractionUnlocked) {
        if (level == null || stack == null || stack.isEmpty()) {
            return false;
        }
        if (stack.is(DeconstructorFeature.NON_DECONSTRUCTABLE)) {
            return false;
        }
        DeconstructionRecipe recipe = resolve(level, stack);
        if (recipe != null) {
            return true;
        }
        return xpExtractionUnlocked && DeconstructorMath.calculateEnchantmentXp(stack) > 0;
    }

    public static void clearCache() {
        CACHE.clear();
    }

    private static Map<Item, DeconstructionRecipe> getOrBuildTable(RecipeManager manager) {
        Map<Item, DeconstructionRecipe> cached = CACHE.get(manager);
        if (cached != null) {
            return cached;
        }
        Map<Item, DeconstructionRecipe> built = new LinkedHashMap<>();
        Map<Item, Integer> bestScore = new LinkedHashMap<>();

        for (RecipeHolder<?> holder : manager.getRecipes()) {
            if (!(holder.value() instanceof NormalCraftingRecipe crafting)) {
                continue;
            }
            ItemStack result = extractResult(crafting);
            if (result.isEmpty()
                    || result.getItem() == Items.AIR
                    || result.is(DeconstructorFeature.NON_DECONSTRUCTABLE)) {
                continue;
            }
            List<Ingredient> rawIngredients = crafting.placementInfo().ingredients();
            if (rawIngredients.isEmpty()) {
                continue;
            }

            Map<Item, Integer> counted = new LinkedHashMap<>();
            boolean valid = true;
            int totalSlots = 0;
            for (Ingredient ingredient : rawIngredients) {
                if (ingredient == null || ingredient.isEmpty()) {
                    continue;
                }
                Item chosen = pickCanonicalItem(ingredient);
                if (chosen == null
                        || chosen == Items.AIR
                        || chosen == result.getItem()
                        || chosen.getCraftingRemainder() != null) {
                    valid = false;
                    break;
                }
                counted.merge(chosen, 1, Integer::sum);
                totalSlots++;
            }
            if (!valid || !DeconstructorMath.isSafeRecipeShape(totalSlots, counted.size(), result.getCount())) {
                continue;
            }

            int score = scoreCandidate(holder.id().identifier(), result.getCount(), totalSlots, counted.size());
            Item resultItem = result.getItem();
            Integer existingScore = bestScore.get(resultItem);
            if (existingScore == null || score > existingScore) {
                List<IngredientAmount> list = new ArrayList<>(counted.size());
                for (var entry : counted.entrySet()) {
                    list.add(new IngredientAmount(entry.getKey(), entry.getValue()));
                }
                built.put(resultItem, new DeconstructionRecipe(result.getCount(), List.copyOf(list)));
                bestScore.put(resultItem, score);
            }
        }
        Map<Item, DeconstructionRecipe> unmodifiable = Map.copyOf(built);
        CACHE.put(manager, unmodifiable);
        return unmodifiable;
    }

    private static ItemStack extractResult(NormalCraftingRecipe recipe) {
        try {
            if (recipe instanceof ShapelessRecipe shapeless) {
                return shapeless.result().create();
            }
            if (recipe instanceof ShapedRecipe shaped) {
                return shaped.assemble(CraftingInput.EMPTY);
            }
        } catch (RuntimeException ignored) {
            return ItemStack.EMPTY;
        }
        return ItemStack.EMPTY;
    }

    /** Picks a deterministic concrete item from an Ingredient (preferring vanilla minecraft: items first). */
    private static @Nullable Item pickCanonicalItem(Ingredient ingredient) {
        List<Item> candidates =
                ingredient
                        .items()
                        .map(Holder::value)
                        .filter(item -> item != null && item != Items.AIR && item.getCraftingRemainder() == null)
                        .distinct()
                        .sorted(
                                Comparator.<Item>comparingInt(
                                                item ->
                                                        "minecraft"
                                                                        .equals(
                                                                                BuiltInRegistries.ITEM
                                                                                        .getKey(item)
                                                                                        .getNamespace())
                                                                ? 0
                                                                : 1)
                                        .thenComparing(item -> BuiltInRegistries.ITEM.getKey(item).toString()))
                        .toList();
        return candidates.isEmpty() ? null : candidates.getFirst();
    }

    private static int scoreCandidate(Identifier recipeId, int outputCount, int totalSlots, int distinct) {
        int score = 0;
        if (outputCount == 1) {
            score += 100;
        } else {
            score -= outputCount * 4;
        }
        score += distinct * 10 + totalSlots * 3;
        if ("minecraft".equals(recipeId.getNamespace())) {
            score += 20;
        }
        return score;
    }
}
