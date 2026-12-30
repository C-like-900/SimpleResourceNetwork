package io.github.c_like_900.simpleresourcenetwork.monitor;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import java.util.ArrayList;
import java.util.List;

/** Persistence and untrusted-settings bounds without a client or a live world. */
public final class MonitorSettingsTest {
    public static void main(String[] args) {
        for (int preset = 0; preset < 5; preset++) {
            MonitorSettings original = MonitorSettings.preset(preset);
            var json = MonitorSettings.CODEC.encodeStart(JsonOps.INSTANCE, original).getOrThrow();
            MonitorSettings restored = MonitorSettings.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
            check(original.equals(restored), "preset " + preset + " persistence");
        }
        var old =
                JsonParser.parseString(
                        "[{\"source\":2,\"style\":3,\"item\":\"minecraft:iron_ingot\",\"label\":\"Железо\"}]");
        check(
                MonitorSettings.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow().widgets().getFirst().target() == 64,
                "missing target has safe default");
        var source = new ArrayList<>(MonitorSettings.preset(0).widgets());
        var immutable = new MonitorSettings(source);
        source.clear();
        check(immutable.widgets().size() == 4, "settings copy external lists");
        fails(() -> new MonitorSettings(List.of()), "empty settings");
        fails(
                () -> new MonitorSettings(java.util.Collections.nCopies(9, MonitorSettings.widget(0, 0))),
                "oversize widget list");
        fails(() -> new MonitorSettings.Widget(MonitorSettings.SOURCE_COUNT, 0, "minecraft:stone", ""), "source bound");
        MonitorSettings specialized =
                new MonitorSettings(
                        List.of(
                                MonitorSettings.widget(MonitorSettings.FLUID, MonitorSettings.BAR),
                                MonitorSettings.widget(MonitorSettings.TOTAL_ENERGY, MonitorSettings.BAR),
                                MonitorSettings.widget(MonitorSettings.EXPERIENCE, MonitorSettings.ICON),
                                MonitorSettings.widget(MonitorSettings.SOURCE, MonitorSettings.LABEL),
                                MonitorSettings.widget(MonitorSettings.SOULS, MonitorSettings.ICON),
                                MonitorSettings.widget(MonitorSettings.GAS, MonitorSettings.BAR)));
        var specializedJson = MonitorSettings.CODEC.encodeStart(JsonOps.INSTANCE, specialized).getOrThrow();
        check(
                specialized.equals(MonitorSettings.CODEC.parse(JsonOps.INSTANCE, specializedJson).getOrThrow()),
                "specialized resource sources round-trip");
        MonitorSettings actions =
                new MonitorSettings(
                        List.of(
                                new MonitorSettings.Widget(
                                        MonitorSettings.ACTION_REDSTONE,
                                        MonitorSettings.ICON,
                                        MonitorSettings.defaultItemForSource(MonitorSettings.ACTION_REDSTONE),
                                        "Ферма"),
                                new MonitorSettings.Widget(
                                        MonitorSettings.ACTION_CRAFT,
                                        MonitorSettings.ICON,
                                        "minecraft:oak_planks",
                                        "",
                                        32),
                                MonitorSettings.widget(MonitorSettings.ACTION_SYNTHESIZER, MonitorSettings.ICON),
                                MonitorSettings.widget(MonitorSettings.ACTION_CONDENSER, MonitorSettings.ICON),
                                MonitorSettings.widget(MonitorSettings.ACTION_PROJECTOR, MonitorSettings.ICON),
                                MonitorSettings.widget(MonitorSettings.ACTION_GATEWAY, MonitorSettings.ICON)));
        var actionsJson = MonitorSettings.CODEC.encodeStart(JsonOps.INSTANCE, actions).getOrThrow();
        check(
                actions.equals(MonitorSettings.CODEC.parse(JsonOps.INSTANCE, actionsJson).getOrThrow()),
                "interactive command center action sources round-trip");
        check(
                !MonitorSettings.isActionSource(MonitorSettings.GAS)
                        && MonitorSettings.isActionSource(MonitorSettings.ACTION_REDSTONE)
                        && MonitorSettings.isActionSource(MonitorSettings.ACTION_GATEWAY)
                        && !MonitorSettings.isActionSource(MonitorSettings.SOURCE_COUNT),
                "isActionSource bounds match action ID range");
        fails(() -> new MonitorSettings.Widget(0, MonitorSettings.STYLE_COUNT, "minecraft:stone", ""), "style bound");
        MonitorSettings graphs =
                new MonitorSettings(
                        List.of(
                                MonitorSettings.widget(MonitorSettings.TOTAL_ENERGY, MonitorSettings.GRAPH),
                                new MonitorSettings.Widget(
                                        MonitorSettings.ITEM, MonitorSettings.GRAPH, "minecraft:iron_ingot", "")));
        var graphJson = MonitorSettings.CODEC.encodeStart(JsonOps.INSTANCE, graphs).getOrThrow();
        check(
                graphs.equals(MonitorSettings.CODEC.parse(JsonOps.INSTANCE, graphJson).getOrThrow()),
                "monitor GRAPH sparkline style round-trip");
        fails(() -> new MonitorSettings.Widget(0, 0, "minecraft:stone", "\n"), "multiline label");
        fails(() -> new MonitorSettings.Widget(0, 0, "minecraft:stone", "", 0), "zero target");
        check(
                MonitorSettings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("[]")).error().isPresent(),
                "codec rejects empty settings");
        System.out.println(
                "Monitor settings: four preset round-trips, legacy target default, immutability and bounds passed.");
    }

    private static void fails(Runnable action, String name) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Accepted invalid " + name);
    }

    private static void check(boolean value, String name) {
        if (!value) {
            throw new AssertionError(name);
        }
    }
}
