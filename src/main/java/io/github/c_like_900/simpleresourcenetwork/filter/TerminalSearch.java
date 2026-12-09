package io.github.c_like_900.simpleresourcenetwork.filter;

import io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import java.util.Collection;
import java.util.Locale;
import java.util.function.Function;

/**
 * Evaluates terminal search queries supporting space-separated AND tokens, {@code #tag} tag matching, {@code @mod}
 * namespace/mod-name matching, and {@code *} wildcards (e.g. {@code #*rod} matches {@code c:rods} and {@code
 * minecraft:lightning_rod}).
 */
public final class TerminalSearch {
    private TerminalSearch() {}

    public static boolean matches(ItemStack stack, String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return true;
        }
        if (stack.isEmpty()) {
            return false;
        }
        Identifier key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String itemName = stack.getHoverName().getString();
        String itemId = key.toString();
        String namespace = key.getNamespace();
        String modName = FilterTagLabels.modDisplayName(namespace);

        String trimmed = rawQuery.trim().toLowerCase(Locale.ROOT);
        int start = 0;
        int len = trimmed.length();
        while (start < len) {
            while (start < len && Character.isWhitespace(trimmed.charAt(start))) {
                start++;
            }
            if (start >= len) {
                break;
            }
            int end = start;
            while (end < len && !Character.isWhitespace(trimmed.charAt(end))) {
                end++;
            }
            String token = trimmed.substring(start, end);
            if (!matchesLiveToken(stack, token, itemName, itemId, namespace, modName)) {
                return false;
            }
            start = end;
        }
        return true;
    }

    private static boolean matchesLiveToken(
            ItemStack stack, String token, String itemName, String itemId, String namespace, String modName) {
        if (token.startsWith("#")) {
            String query = token.substring(1);
            if (query.isEmpty()) {
                return true;
            }
            return stack.typeHolder()
                    .tags()
                    .anyMatch(
                            tagKey -> {
                                String tagId = tagKey.location().toString();
                                String tagPath = tagKey.location().getPath();
                                return FilterWildcard.matchesSearch(query, tagId)
                                        || FilterWildcard.matchesSearch(query, tagPath)
                                        || FilterWildcard.matchesSearch(query, FilterTagLabels.tagLabel(tagId));
                            });
        }
        if (token.startsWith("@")) {
            String query = token.substring(1);
            if (query.isEmpty()) {
                return true;
            }
            return FilterWildcard.matchesSearch(query, namespace) || FilterWildcard.matchesSearch(query, modName);
        }
        return FilterWildcard.matchesSearch(token, itemName)
                || FilterWildcard.matchesSearch(token, itemId)
                || FilterWildcard.matchesSearch(token, FilterWildcard.pathOf(itemId));
    }

    /** Evaluates the same space-separated AND search syntax ({@code #tag}, {@code @mod}, {@code *}) against a fluid. */
    public static boolean matchesFluid(FluidResource fluid, String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return true;
        }
        if (fluid == null || fluid.isEmpty()) {
            return false;
        }
        Identifier key = BuiltInRegistries.FLUID.getKey(fluid.getFluid());
        String fluidName = fluid.getHoverName().getString();
        String fluidId = key.toString();
        String namespace = key.getNamespace();
        String modName = FilterTagLabels.modDisplayName(namespace);

        String trimmed = rawQuery.trim().toLowerCase(Locale.ROOT);
        int start = 0;
        int len = trimmed.length();
        while (start < len) {
            while (start < len && Character.isWhitespace(trimmed.charAt(start))) {
                start++;
            }
            if (start >= len) {
                break;
            }
            int end = start;
            while (end < len && !Character.isWhitespace(trimmed.charAt(end))) {
                end++;
            }
            String token = trimmed.substring(start, end);
            if (token.startsWith("#")) {
                String query = token.substring(1);
                if (!query.isEmpty()) {
                    boolean tagMatch =
                            fluid.typeHolder()
                                    .tags()
                                    .anyMatch(
                                            tagKey -> {
                                                String tagId = tagKey.location().toString();
                                                String tagPath = tagKey.location().getPath();
                                                return FilterWildcard.matchesSearch(query, tagId)
                                                        || FilterWildcard.matchesSearch(query, tagPath)
                                                        || FilterWildcard.matchesSearch(
                                                                query, FilterTagLabels.tagLabel(tagId));
                                            });
                    if (!tagMatch) {
                        return false;
                    }
                }
            } else if (token.startsWith("@")) {
                String query = token.substring(1);
                if (!query.isEmpty()
                        && !FilterWildcard.matchesSearch(query, namespace)
                        && !FilterWildcard.matchesSearch(query, modName)) {
                    return false;
                }
            } else if (!FilterWildcard.matchesSearch(token, fluidName)
                    && !FilterWildcard.matchesSearch(token, fluidId)
                    && !FilterWildcard.matchesSearch(token, FilterWildcard.pathOf(fluidId))) {
                return false;
            }
            start = end;
        }
        return true;
    }

    /** Evaluates the same space-separated AND search syntax ({@code #tag}, {@code @mod}, {@code *}) against a gas. */
    public static boolean matchesChemical(ChemicalResource chemical, String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return true;
        }
        if (chemical == null || chemical.isEmpty()) {
            return false;
        }
        Identifier key = chemical.id();
        String name = chemical.getHoverName().getString();
        String chemicalId = key.toString();
        String namespace = key.getNamespace();
        String modName = FilterTagLabels.modDisplayName(namespace);
        var tagIds = MekanismChemicalBridge.getTagIds(key);

        String trimmed = rawQuery.trim().toLowerCase(Locale.ROOT);
        int start = 0;
        int len = trimmed.length();
        while (start < len) {
            while (start < len && Character.isWhitespace(trimmed.charAt(start))) {
                start++;
            }
            if (start >= len) {
                break;
            }
            int end = start;
            while (end < len && !Character.isWhitespace(trimmed.charAt(end))) {
                end++;
            }
            String token = trimmed.substring(start, end);
            if (token.startsWith("#")) {
                String query = token.substring(1);
                if (!query.isEmpty()) {
                    boolean tagMatch =
                            tagIds.stream()
                                    .anyMatch(
                                            tagId ->
                                                    FilterWildcard.matchesSearch(query, tagId)
                                                            || FilterWildcard.matchesSearch(
                                                                    query, FilterWildcard.pathOf(tagId))
                                                            || FilterWildcard.matchesSearch(
                                                                    query, FilterTagLabels.tagLabel(tagId)));
                    if (!tagMatch) {
                        return false;
                    }
                }
            } else if (token.startsWith("@")) {
                String query = token.substring(1);
                if (!query.isEmpty()
                        && !FilterWildcard.matchesSearch(query, namespace)
                        && !FilterWildcard.matchesSearch(query, modName)) {
                    return false;
                }
            } else if (!FilterWildcard.matchesSearch(token, name)
                    && !FilterWildcard.matchesSearch(token, chemicalId)
                    && !FilterWildcard.matchesSearch(token, FilterWildcard.pathOf(chemicalId))) {
                return false;
            }
            start = end;
        }
        return true;
    }

    /** Pure snapshot variant used by unit tests without ItemStack construction. */
    public static boolean matchesSnapshot(
            String rawQuery,
            String itemName,
            String itemId,
            String modName,
            Collection<String> tagIds,
            Function<String, String> tagLabels) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return true;
        }
        String[] tokens = rawQuery.trim().toLowerCase(Locale.ROOT).split("\\s+");
        String namespace = FilterWildcard.namespaceOf(itemId);
        for (String token : tokens) {
            if (token.isEmpty()) {
                continue;
            }
            if (token.startsWith("#")) {
                String query = token.substring(1);
                if (query.isEmpty()) {
                    continue;
                }
                boolean anyTag = false;
                for (String tagId : tagIds) {
                    if (FilterWildcard.matchesSearch(query, tagId)
                            || FilterWildcard.matchesSearch(query, FilterWildcard.pathOf(tagId))
                            || FilterWildcard.matchesSearch(query, tagLabels.apply(tagId))) {
                        anyTag = true;
                        break;
                    }
                }
                if (!anyTag) {
                    return false;
                }
            } else if (token.startsWith("@")) {
                String query = token.substring(1);
                if (query.isEmpty()) {
                    continue;
                }
                if (!FilterWildcard.matchesSearch(query, namespace) && !FilterWildcard.matchesSearch(query, modName)) {
                    return false;
                }
            } else {
                if (!FilterWildcard.matchesSearch(token, itemName)
                        && !FilterWildcard.matchesSearch(token, itemId)
                        && !FilterWildcard.matchesSearch(token, FilterWildcard.pathOf(itemId))) {
                    return false;
                }
            }
        }
        return true;
    }
}
