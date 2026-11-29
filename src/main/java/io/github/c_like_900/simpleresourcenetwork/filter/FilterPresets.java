package io.github.c_like_900.simpleresourcenetwork.filter;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Ready-made one-click category templates so players do not have to build common filters from scratch. */
public final class FilterPresets {
    public record Preset(String name, String icon, TerminalFilter.FilterGroup group) {
        public TerminalFilter create(int order) {
            return new TerminalFilter(UUID.randomUUID().toString(), name, icon, order, List.of(), Optional.of(group));
        }
    }

    private static final List<Preset> PRESETS =
            List.of(
                    new Preset(
                            "Руды и слитки",
                            "minecraft:diamond",
                            new TerminalFilter.FilterGroup(
                                    false,
                                    false,
                                    List.of(
                                            rule(TerminalFilter.RuleType.TAG, "c:ores"),
                                            rule(TerminalFilter.RuleType.TAG, "c:raw_materials"),
                                            rule(TerminalFilter.RuleType.TAG, "c:ingots"),
                                            rule(TerminalFilter.RuleType.TAG, "c:gems"),
                                            rule(TerminalFilter.RuleType.TAG, "c:nuggets"),
                                            rule(TerminalFilter.RuleType.TAG, "c:dusts"),
                                            rule(TerminalFilter.RuleType.TAG, "minecraft:coals")))),
                    new Preset(
                            "Снаряжение",
                            "minecraft:diamond_pickaxe",
                            new TerminalFilter.FilterGroup(
                                    false,
                                    false,
                                    List.of(
                                            attr(ItemAttribute.TOOL),
                                            attr(ItemAttribute.WEAPON),
                                            attr(ItemAttribute.ARMOR)))),
                    new Preset(
                            "Еда и зелья",
                            "minecraft:cooked_beef",
                            new TerminalFilter.FilterGroup(
                                    false, false, List.of(attr(ItemAttribute.FOOD), attr(ItemAttribute.POTION)))),
                    new Preset(
                            "Блоки",
                            "minecraft:stone_bricks",
                            new TerminalFilter.FilterGroup(true, false, List.of(attr(ItemAttribute.BLOCK)))),
                    new Preset(
                            "Топливо",
                            "minecraft:coal",
                            new TerminalFilter.FilterGroup(true, false, List.of(attr(ItemAttribute.FUEL)))),
                    new Preset(
                            "Зачарованное",
                            "minecraft:enchanted_book",
                            new TerminalFilter.FilterGroup(true, false, List.of(attr(ItemAttribute.ENCHANTED)))));

    private FilterPresets() {}

    public static List<Preset> all() {
        return PRESETS;
    }

    private static TerminalFilter.FilterNode rule(TerminalFilter.RuleType type, String value) {
        return new TerminalFilter.FilterNode.Condition(new TerminalFilter.Rule(type, value, false));
    }

    private static TerminalFilter.FilterNode attr(ItemAttribute attribute) {
        return new TerminalFilter.FilterNode.Condition(
                new TerminalFilter.Rule(TerminalFilter.RuleType.ATTRIBUTE, attribute.id(), false));
    }
}
