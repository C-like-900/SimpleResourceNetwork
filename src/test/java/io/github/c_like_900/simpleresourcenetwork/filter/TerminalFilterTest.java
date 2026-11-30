package io.github.c_like_900.simpleresourcenetwork.filter;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import io.github.c_like_900.simpleresourcenetwork.client.gui.GridViewport;
import io.github.c_like_900.simpleresourcenetwork.client.gui.TerminalFilterPanelLayout;
import io.netty.buffer.Unpooled;

import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

public class TerminalFilterTest {
    private static int checks;

    private static void check(boolean result, String name) {
        if (!result) {
            throw new AssertionError(name);
        }
        checks++;
    }

    private static TerminalFilter filter(TerminalFilter.Rule... rules) {
        return new TerminalFilter(UUID.randomUUID().toString(), "Материалы", "minecraft:stone", 0, List.of(rules));
    }

    private static TerminalFilter.Rule rule(TerminalFilter.RuleType type, String value, boolean excluded) {
        return new TerminalFilter.Rule(type, value, excluded);
    }

    private static Predicate<String> tags(String... values) {
        Set<String> selected = Set.of(values);
        return selected::contains;
    }

    public static void main(String[] args) {
        var tagFilter = filter(rule(TerminalFilter.RuleType.TAG, "minecraft:planks", false));
        check(
                tagFilter.matchesIdentifier("minecraft:birch_planks", tags("minecraft:planks", "c:building_blocks")),
                "selected tag matches");
        check(
                !tagFilter.matchesIdentifier("minecraft:oak_log", tags("minecraft:logs", "c:building_blocks")),
                "an unrelated common tag never matches");
        check(
                !tagFilter.matchesIdentifier("minecraft:cobblestone", tags("c:building_blocks")),
                "broad shared tag does not leak stone");
        var foodExcluded =
                filter(
                        rule(TerminalFilter.RuleType.MOD, "minecraft", false),
                        rule(TerminalFilter.RuleType.TAG, "c:foods", true));
        check(foodExcluded.matchesIdentifier("minecraft:stone", tags("c:building_blocks")), "mod inclusion");
        check(
                !foodExcluded.matchesIdentifier("minecraft:bread", tags("c:foods")),
                "explicit exclusion takes precedence");
        check(!foodExcluded.matchesIdentifier("minecraft_extra:stone", tags()), "mod is an exact namespace");
        var allExcept = filter(rule(TerminalFilter.RuleType.ITEM, "minecraft:dirt", true));
        check(allExcept.matchesIdentifier("minecraft:diamond", tags()), "no inclusions means all");
        check(!allExcept.matchesIdentifier("minecraft:dirt", tags()), "exclude-only rule");
        var either =
                filter(
                        rule(TerminalFilter.RuleType.ITEM, "minecraft:diamond", false),
                        rule(TerminalFilter.RuleType.MOD, "create", false));
        check(either.matchesIdentifier("create:shaft", tags()), "inclusion OR by mod");
        check(either.matchesIdentifier("minecraft:diamond", tags()), "inclusion OR by item");
        check(!either.matchesIdentifier("minecraft:iron_ingot", tags()), "unmatched inclusion rejects");
        check(filter().matchesIdentifier("example:anything", tags()), "empty category displays all");
        var encoded = TerminalFilter.CODEC.encodeStart(JsonOps.INSTANCE, tagFilter).getOrThrow();
        check(TerminalFilter.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow().equals(tagFilter), "codec round trip");
        JsonObject invalid = encoded.deepCopy().getAsJsonObject();
        invalid.addProperty("name", " ");
        check(TerminalFilter.CODEC.parse(JsonOps.INSTANCE, invalid).error().isPresent(), "blank name rejected");
        invalid = encoded.deepCopy().getAsJsonObject();
        invalid.addProperty("id", "invalid");
        check(TerminalFilter.CODEC.parse(JsonOps.INSTANCE, invalid).error().isPresent(), "invalid UUID rejected");
        invalid = encoded.deepCopy().getAsJsonObject();
        invalid.addProperty("name", "x".repeat(TerminalFilter.MAX_NAME + 1));
        check(TerminalFilter.CODEC.parse(JsonOps.INSTANCE, invalid).error().isPresent(), "long name rejected");
        invalid = encoded.deepCopy().getAsJsonObject();
        JsonArray tooMany = new JsonArray();
        for (int i = 0; i <= TerminalFilter.MAX_RULES; i++) {
            tooMany.add(encoded.getAsJsonObject().getAsJsonArray("rules").get(0));
        }
        invalid.add("rules", tooMany);
        check(
                TerminalFilter.CODEC.parse(JsonOps.INSTANCE, invalid).error().isPresent(),
                "oversized rule list rejected");
        JsonArray duplicate = new JsonArray();
        duplicate.add(encoded);
        duplicate.add(encoded);
        check(
                TerminalFilter.LIST_CODEC.parse(JsonOps.INSTANCE, duplicate).error().isPresent(),
                "duplicate category identity rejected");
        JsonArray manyFilters = new JsonArray();
        for (int i = 0; i <= TerminalFilter.MAX_FILTERS; i++) {
            JsonObject encodedFilter = encoded.deepCopy().getAsJsonObject();
            encodedFilter.addProperty("id", UUID.randomUUID().toString());
            manyFilters.add(encodedFilter);
        }
        check(
                TerminalFilter.LIST_CODEC.parse(JsonOps.INSTANCE, manyFilters).error().isPresent(),
                "oversized category list rejected");
        TerminalFilter firstCategory = filter(), secondCategory = filter();
        var first = new TerminalFilterState();
        var second = new TerminalFilterState();
        first.update("controller", 0, List.of(firstCategory, secondCategory), "");
        second.update("controller", 0, List.of(firstCategory, secondCategory), "");
        first.select(firstCategory.id());
        second.select(secondCategory.id());
        check(
                first.selected().id().equals(firstCategory.id()) && second.selected().id().equals(secondCategory.id()),
                "players choose independently");
        TerminalFilter renamed =
                new TerminalFilter(firstCategory.id(), "Новое имя", firstCategory.icon(), 0, firstCategory.rules());
        first.update("controller", 1, List.of(renamed, secondCategory), "");
        second.update("controller", 1, List.of(renamed, secondCategory), "");
        check(
                first.selected().name().equals("Новое имя") && second.selected().id().equals(secondCategory.id()),
                "rename preserves stable selection independently");
        first.update("controller", 2, List.of(secondCategory), "");
        second.update("controller", 2, List.of(secondCategory), "");
        check(
                first.selected() == null && second.selected().id().equals(secondCategory.id()),
                "deleted category resets only its own selection");
        second.update("other controller", 2, List.of(secondCategory), "");
        check(second.selected() == null, "controller change clears local selection");
        var mutable = new ArrayList<TerminalFilter.Rule>();
        mutable.add(rule(TerminalFilter.RuleType.ITEM, "minecraft:stone", false));
        TerminalFilter immutable =
                new TerminalFilter(UUID.randomUUID().toString(), "Неизменяемый", "minecraft:stone", 0, mutable);
        mutable.clear();
        check(immutable.rules().size() == 1, "model defensively copies rules");
        var initial = new FilterPackets.Snapshot(0, "minecraft:overworld/1,2,3", 9, List.of(tagFilter), "");
        var opening = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            FilterOpeningData.write(opening, initial);
            check(opening.readableBytes() < 32_000, "normal opening categories fit menu data budget");
            var opened = new TerminalFilterState();
            FilterOpeningData.read(opening, opened);
            check(
                    opened.revision() == 9
                            && opened.filters().equals(List.of(tagFilter))
                            && opened.controllerKey().equals(initial.controllerKey()),
                    "categories available directly from opening data before a later tick");
            check(opening.readableBytes() == 0, "initial reader consumes exactly its own data");
            opened.select(tagFilter.id());
            opened.update(initial.controllerKey(), 9, initial.filters(), "");
            check(
                    opened.selectedId().equals(tagFilter.id()),
                    "immediate duplicate server snapshot preserves local selection");
        } finally {
            opening.release();
        }
        var largeRules = new ArrayList<TerminalFilter.Rule>();
        for (int i = 0; i < 64; i++) {
            largeRules.add(rule(TerminalFilter.RuleType.ITEM, "example:" + "x".repeat(120), false));
        }
        var largeFilters = new ArrayList<TerminalFilter>();
        for (int i = 0; i < 32; i++) {
            largeFilters.add(
                    new TerminalFilter(
                            UUID.randomUUID().toString(), "Категория " + i, "minecraft:stone", i, largeRules));
        }
        var large = new FilterPackets.Snapshot(0, "controller", 10, largeFilters, "");
        check(!FilterOpeningData.fitsInline(large), "maximum configured categories use bounded opening fallback");
        var fallback = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            FilterOpeningData.write(fallback, large);
            check(fallback.readableBytes() == 1, "large snapshot never overflows opening-packet limit");
            var waiting = new TerminalFilterState();
            FilterOpeningData.read(fallback, waiting);
            check(
                    waiting.revision() == -1,
                    "fallback keeps explicit loading state instead of showing an empty ready list");
            waiting.update(large.controllerKey(), large.revision(), large.filters(), "");
            check(
                    waiting.filters().size() == 32 && waiting.revision() == 10,
                    "full immediate payload completes large initial list");
        } finally {
            fallback.release();
        }
        var compact = TerminalFilterPanelLayout.measure(1, 450, false);
        check(
                compact.rows() == 2 && !compact.paged() && compact.height() < 100,
                "few categories do not create full-height empty sidebar");
        var paged = TerminalFilterPanelLayout.measure(32, 216, true);
        check(
                paged.paged() && paged.height() <= 216 && paged.searchY() > paged.activeY() + 9,
                "maximum categories stay within short panel with non-overlapping search");
        long firstSerial = first.snapshotSerial();
        first.update(first.controllerKey(), first.revision(), first.filters(), "Повторная ошибка сохранения");
        long rejectedSerial = first.snapshotSerial();
        first.update(first.controllerKey(), first.revision(), first.filters(), "Повторная ошибка сохранения");
        check(
                first.snapshotSerial() == rejectedSerial + 1 && rejectedSerial == firstSerial + 1,
                "identical server rejections remain observable replies to repeated requests");
        long secondSerial = second.snapshotSerial();
        first.update(first.controllerKey(), first.revision(), first.filters(), first.message());
        check(second.snapshotSerial() == secondSerial, "reply counters are independent for each player's menu");
        check(GridViewport.clampOffset(100, 1000, 9, 4) == 100, "valid terminal scroll position is retained");
        check(
                GridViewport.clampOffset(100, 8, 9, 4) == 0,
                "shrinking selected category reveals items instead of leaving blank rows");
        check(GridViewport.clampOffset(100, 0, 9, 4) == 0, "empty search result resets stale scrollbar");
        check(
                GridViewport.clampOffset(100, 100, 9, 4) == 8,
                "partial final row is still reachable after stock shrinks");
        check(GridViewport.clampOffset(-1, 100, 9, 4) == 0, "terminal scrollbar never has a negative row");
        check(
                GridViewport.clampOffset(Integer.MAX_VALUE, Integer.MAX_VALUE, 9, 4) == 238609291,
                "row count does not overflow for large resource lists");

        var gemsAndNotSwords =
                TerminalFilter.withExpression(
                        UUID.randomUUID().toString(),
                        "Драгоценности без мечей",
                        "minecraft:diamond",
                        0,
                        new TerminalFilter.FilterGroup(
                                true,
                                false,
                                List.of(
                                        new TerminalFilter.FilterNode.Condition(
                                                rule(TerminalFilter.RuleType.TAG, "c:gems", false)),
                                        new TerminalFilter.FilterNode.Condition(
                                                rule(TerminalFilter.RuleType.TAG, "minecraft:swords", true)))));
        check(
                gemsAndNotSwords.matchesIdentifier("minecraft:diamond", tags("c:gems")),
                "AND expression with negated condition matches diamond gem");
        check(
                !gemsAndNotSwords.matchesIdentifier("minecraft:diamond_sword", tags("c:gems", "minecraft:swords")),
                "AND expression with negated condition excludes diamond sword");
        check(
                !gemsAndNotSwords.matchesIdentifier("minecraft:iron_ingot", tags("c:ingots")),
                "AND expression excludes non-gem item");

        var nestedNegatedGroup =
                TerminalFilter.withExpression(
                        UUID.randomUUID().toString(),
                        "Не (драгоценности и мечи)",
                        "minecraft:iron_ingot",
                        1,
                        new TerminalFilter.FilterGroup(
                                true,
                                false,
                                List.of(
                                        new TerminalFilter.FilterNode.Condition(
                                                rule(TerminalFilter.RuleType.MOD, "minecraft", false)),
                                        new TerminalFilter.FilterNode.Group(
                                                new TerminalFilter.FilterGroup(
                                                        false,
                                                        true,
                                                        List.of(
                                                                new TerminalFilter.FilterNode.Condition(
                                                                        rule(
                                                                                TerminalFilter.RuleType.TAG,
                                                                                "c:gems",
                                                                                false)),
                                                                new TerminalFilter.FilterNode.Condition(
                                                                        rule(
                                                                                TerminalFilter.RuleType.TAG,
                                                                                "minecraft:swords",
                                                                                false))))))));
        check(
                nestedNegatedGroup.matchesIdentifier("minecraft:iron_ingot", tags("c:ingots")),
                "NOT(gems OR swords) keeps iron ingot");
        check(
                !nestedNegatedGroup.matchesIdentifier("minecraft:diamond", tags("c:gems")),
                "NOT(gems OR swords) rejects diamond gem");
        check(
                !nestedNegatedGroup.matchesIdentifier("minecraft:iron_sword", tags("minecraft:swords")),
                "NOT(gems OR swords) rejects iron sword");

        var legacyEffective =
                TerminalFilter.withExpression(
                        foodExcluded.id(),
                        foodExcluded.name(),
                        foodExcluded.icon(),
                        foodExcluded.order(),
                        foodExcluded.effectiveExpression());
        check(
                legacyEffective.matchesIdentifier("minecraft:stone", tags("c:building_blocks"))
                        && !legacyEffective.matchesIdentifier("minecraft:bread", tags("c:foods")),
                "legacy flat rules convert faithfully via effectiveExpression");

        var attrFilter =
                TerminalFilter.withExpression(
                        UUID.randomUUID().toString(),
                        "Снаряжение",
                        "minecraft:diamond_pickaxe",
                        2,
                        new TerminalFilter.FilterGroup(
                                false,
                                false,
                                List.of(
                                        new TerminalFilter.FilterNode.Condition(
                                                rule(TerminalFilter.RuleType.ATTRIBUTE, "tool", false)),
                                        new TerminalFilter.FilterNode.Group(
                                                new TerminalFilter.FilterGroup(
                                                        true,
                                                        true,
                                                        List.of(
                                                                new TerminalFilter.FilterNode.Condition(
                                                                        rule(
                                                                                TerminalFilter.RuleType.TAG,
                                                                                "c:gems",
                                                                                false))))))));
        var encodedExpr = TerminalFilter.CODEC.encodeStart(JsonOps.INSTANCE, attrFilter).result().orElseThrow();
        var decodedExpr = TerminalFilter.CODEC.parse(JsonOps.INSTANCE, encodedExpr).result().orElseThrow();
        check(decodedExpr.equals(attrFilter), "FilterGroup and ATTRIBUTE rule round-trip through CODEC");

        var packetBuf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        FilterPackets.Edit.STREAM_CODEC.encode(
                packetBuf, new FilterPackets.Edit(7, 3, FilterPackets.Edit.UPSERT, attrFilter.id(), attrFilter, 0));
        FilterPackets.Edit decodedPacket = FilterPackets.Edit.STREAM_CODEC.decode(packetBuf);
        check(
                attrFilter.equals(decodedPacket.filter()),
                "FilterGroup and ATTRIBUTE rule round-trip through FilterPackets.Edit.STREAM_CODEC");

        TerminalFilter.FilterGroup deepGroup =
                new TerminalFilter.FilterGroup(
                        false,
                        false,
                        List.of(
                                new TerminalFilter.FilterNode.Condition(
                                        rule(TerminalFilter.RuleType.ITEM, "minecraft:stone", false))));
        for (int depth = 1; depth <= TerminalFilter.MAX_GROUP_DEPTH; depth++) {
            deepGroup =
                    new TerminalFilter.FilterGroup(
                            false, false, List.of(new TerminalFilter.FilterNode.Group(deepGroup)));
        }
        var tooDeepFilter =
                TerminalFilter.withExpression(
                        UUID.randomUUID().toString(), "Глубокий", "minecraft:stone", 0, deepGroup);
        check(
                TerminalFilter.CODEC.encodeStart(JsonOps.INSTANCE, tooDeepFilter).error().isPresent(),
                "excessive FilterGroup nesting depth is rejected on encode");

        JsonObject rawLeafGroup = new JsonObject();
        rawLeafGroup.add("children", new JsonArray());
        JsonObject rawDeepGroup = rawLeafGroup;
        for (int depth = 0; depth < TerminalFilter.MAX_GROUP_DEPTH; depth++) {
            JsonObject node = new JsonObject();
            node.add("group", rawDeepGroup);
            JsonArray children = new JsonArray();
            children.add(node);
            JsonObject parent = new JsonObject();
            parent.add("children", children);
            rawDeepGroup = parent;
        }
        JsonObject rawDeepFilter = new JsonObject();
        rawDeepFilter.addProperty("id", UUID.randomUUID().toString());
        rawDeepFilter.addProperty("name", "Глубокий");
        rawDeepFilter.addProperty("icon", "minecraft:stone");
        rawDeepFilter.add("expression", rawDeepGroup);
        check(
                TerminalFilter.CODEC.parse(JsonOps.INSTANCE, rawDeepFilter).error().isPresent(),
                "excessive FilterGroup nesting depth is rejected on decode");

        List<TerminalFilter.FilterNode> tooManyConditions = new ArrayList<>();
        for (int i = 0; i <= TerminalFilter.MAX_RULES; i++) {
            tooManyConditions.add(
                    new TerminalFilter.FilterNode.Condition(
                            rule(TerminalFilter.RuleType.ITEM, "minecraft:stone", false)));
        }
        var oversizedExprFilter =
                TerminalFilter.withExpression(
                        UUID.randomUUID().toString(),
                        "Слишком много",
                        "minecraft:stone",
                        0,
                        new TerminalFilter.FilterGroup(false, false, tooManyConditions));
        check(
                TerminalFilter.CODEC.encodeStart(JsonOps.INSTANCE, oversizedExprFilter).error().isPresent(),
                "oversized FilterGroup condition count is rejected on encode");

        JsonArray rawManyNodes = new JsonArray();
        for (int i = 0; i <= TerminalFilter.MAX_RULES; i++) {
            JsonObject rawRule = new JsonObject();
            rawRule.addProperty("type", "item");
            rawRule.addProperty("value", "minecraft:stone");
            JsonObject rawNode = new JsonObject();
            rawNode.add("rule", rawRule);
            rawManyNodes.add(rawNode);
        }
        JsonObject rawOversizedGroup = new JsonObject();
        rawOversizedGroup.add("children", rawManyNodes);
        JsonObject rawOversizedFilter = new JsonObject();
        rawOversizedFilter.addProperty("id", UUID.randomUUID().toString());
        rawOversizedFilter.addProperty("name", "Слишком много");
        rawOversizedFilter.addProperty("icon", "minecraft:stone");
        rawOversizedFilter.add("expression", rawOversizedGroup);
        check(
                TerminalFilter.CODEC.parse(JsonOps.INSTANCE, rawOversizedFilter).error().isPresent(),
                "oversized FilterGroup condition count is rejected on decode");

        // Wildcard matching in TerminalFilter.Rule & TerminalSearch
        check(
                FilterWildcard.matchesGlob("*rod*", "c:rods/wooden")
                        && FilterWildcard.matchesGlob("minecraft:*_rod", "minecraft:lightning_rod")
                        && !FilterWildcard.matchesGlob("minecraft:*_rod", "c:rods"),
                "glob matcher handles leading/trailing/middle wildcards accurately");
        check(
                FilterWildcard.isValidRulePattern("*rod*", true)
                        && FilterWildcard.isValidRulePattern("simple_*", false)
                        && !FilterWildcard.isValidRulePattern("***", true)
                        && !FilterWildcard.isValidRulePattern("bad:ns*", false),
                "rule wildcard validator enforces safe pattern bounds");

        var wildcardTagFilter =
                TerminalFilter.withExpression(
                        UUID.randomUUID().toString(),
                        "Стержни и палки",
                        "minecraft:stick",
                        0,
                        new TerminalFilter.FilterGroup(
                                false,
                                false,
                                List.of(
                                        new TerminalFilter.FilterNode.Condition(
                                                rule(TerminalFilter.RuleType.TAG, "*rod*", false)),
                                        new TerminalFilter.FilterNode.Condition(
                                                rule(TerminalFilter.RuleType.ITEM, "*_rod", false)))));
        check(
                wildcardTagFilter.matchesSnapshot("minecraft:stick", List.of("c:rods", "c:rods/wooden")),
                "wildcard tag *rod* matches c:rods");
        check(
                wildcardTagFilter.matchesSnapshot("minecraft:lightning_rod", List.of()),
                "wildcard item *_rod matches minecraft:lightning_rod");
        check(
                !wildcardTagFilter.matchesSnapshot("minecraft:stone", List.of("c:stones")),
                "wildcard filter rejects unrelated stone");

        check(
                TerminalSearch.matchesSnapshot(
                        "#*rod", "Палка", "minecraft:stick", "Minecraft", List.of("c:rods", "c:rods/wooden"), t -> t),
                "terminal search #*rod matches #c:rods tag");
        check(
                TerminalSearch.matchesSnapshot(
                        "*rod", "Громоотвод", "minecraft:lightning_rod", "Minecraft", List.of(), t -> t),
                "terminal search *rod matches lightning_rod item id");
        check(
                TerminalSearch.matchesSnapshot(
                        "@simple* #*cable*",
                        "Кабель",
                        "simple_resource_network:cable",
                        "Simple Resource Network",
                        List.of("simple_resource_network:cables"),
                        t -> t),
                "combined @mod and #*tag* search matches both tokens");
        check(
                !TerminalSearch.matchesSnapshot(
                        "@create #*rod", "Палка", "minecraft:stick", "Minecraft", List.of("c:rods"), t -> t),
                "multi-token search requires all tokens to match");

        System.out.println("PASS: " + checks + " terminal filter semantic, codec-limit, and player-isolation checks");
    }
}
