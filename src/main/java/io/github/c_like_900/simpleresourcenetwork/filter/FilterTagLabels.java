package io.github.c_like_900.simpleresourcenetwork.filter;

import net.neoforged.fml.ModList;

import java.util.Map;

/** Human-friendly display labels for common item tags and mod namespaces. */
public final class FilterTagLabels {
    private static final Map<String, String> TAG_LABELS =
            Map.ofEntries(
                    Map.entry("c:gems", "Драгоценность"),
                    Map.entry("c:gems/diamond", "Алмазы"),
                    Map.entry("c:gems/emerald", "Изумруды"),
                    Map.entry("c:gems/amethyst", "Аметист"),
                    Map.entry("c:gems/quartz", "Кварц"),
                    Map.entry("c:gems/lapis", "Лазурит"),
                    Map.entry("c:ingots", "Слиток"),
                    Map.entry("c:ingots/iron", "Железный слиток"),
                    Map.entry("c:ingots/gold", "Золотой слиток"),
                    Map.entry("c:ingots/copper", "Медный слиток"),
                    Map.entry("c:ingots/netherite", "Незеритовый слиток"),
                    Map.entry("c:ores", "Руда"),
                    Map.entry("c:raw_materials", "Сырая руда"),
                    Map.entry("c:dusts", "Пыль"),
                    Map.entry("c:dusts/redstone", "Редстоун"),
                    Map.entry("c:dusts/glowstone", "Светопыль"),
                    Map.entry("c:nuggets", "Самородок"),
                    Map.entry("c:storage_blocks", "Блок хранения"),
                    Map.entry("c:foods", "Еда (тег)"),
                    Map.entry("c:seeds", "Семена"),
                    Map.entry("c:crops", "Урожай"),
                    Map.entry("c:dyes", "Красители"),
                    Map.entry("c:glass_blocks", "Стекло"),
                    Map.entry("c:stones", "Камень"),
                    Map.entry("c:cobblestones", "Булыжник"),
                    Map.entry("c:sands", "Песок"),
                    Map.entry("c:chests", "Сундуки"),
                    Map.entry("c:barrels", "Бочки"),
                    Map.entry("c:tools", "Инструменты (тег)"),
                    Map.entry("c:armors", "Броня (тег)"),
                    Map.entry("minecraft:planks", "Доски"),
                    Map.entry("minecraft:logs", "Брёвна"),
                    Map.entry("minecraft:logs_that_burn", "Горючие брёвна"),
                    Map.entry("minecraft:coals", "Уголь"),
                    Map.entry("minecraft:swords", "Мечи"),
                    Map.entry("minecraft:pickaxes", "Кирки"),
                    Map.entry("minecraft:axes", "Топоры"),
                    Map.entry("minecraft:shovels", "Лопаты"),
                    Map.entry("minecraft:hoes", "Мотыги"),
                    Map.entry("minecraft:beacon_payment_items", "Оплата маяка"),
                    Map.entry("minecraft:trim_materials", "Материал отделки"),
                    Map.entry("minecraft:wool", "Шерсть"),
                    Map.entry("minecraft:leaves", "Листва"),
                    Map.entry("minecraft:saplings", "Саженцы"),
                    Map.entry("minecraft:dyes", "Красители"),
                    Map.entry("minecraft:music_discs", "Пластинки"),
                    Map.entry("minecraft:rails", "Рельсы"),
                    Map.entry("minecraft:arrows", "Стрелы"),
                    Map.entry("minecraft:boats", "Лодки"),
                    Map.entry("minecraft:beds", "Кровати"),
                    Map.entry("minecraft:candles", "Свечи"),
                    Map.entry("minecraft:shulker_boxes", "Шалкеровые ящики"));

    private FilterTagLabels() {}

    public static String tagLabel(String tagId) {
        if (tagId == null || tagId.isEmpty()) {
            return "";
        }
        String mapped = TAG_LABELS.get(tagId);
        if (mapped != null) {
            return mapped;
        }
        int colon = tagId.indexOf(':');
        String path = colon >= 0 ? tagId.substring(colon + 1) : tagId;
        String pretty = path.replace('_', ' ').replace('/', '·');
        if (pretty.isEmpty()) {
            return tagId;
        }
        return Character.toUpperCase(pretty.charAt(0)) + pretty.substring(1);
    }

    public static String modDisplayName(String namespace) {
        if (namespace == null || namespace.isEmpty()) {
            return "";
        }
        if ("minecraft".equals(namespace)) {
            return "Minecraft";
        }
        try {
            return ModList.get()
                    .getModContainerById(namespace)
                    .map(container -> container.getModInfo().getDisplayName())
                    .orElse(namespace);
        } catch (RuntimeException ignored) {
            return namespace;
        }
    }
}
