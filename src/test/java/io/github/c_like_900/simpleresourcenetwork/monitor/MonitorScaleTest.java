package io.github.c_like_900.simpleresourcenetwork.monitor;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import io.netty.buffer.Unpooled;

import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;

public final class MonitorScaleTest {
    private static int checks;

    private static void check(boolean value, String message) {
        checks++;
        if (!value) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        var legacy =
                JsonParser.parseString("[{\"source\":0,\"style\":0,\"item\":\"minecraft:stone\",\"label\":\"Сеть\"}]");
        check(
                MonitorSettings.CODEC.parse(JsonOps.INSTANCE, legacy).getOrThrow().scalePercent() == 100,
                "old monitor lists retain original scale");
        for (int scale : new int[] {50, 100, 175, 300}) {
            var settings = new MonitorSettings(MonitorSettings.preset(0).widgets(), scale);
            var json = MonitorSettings.CODEC.encodeStart(JsonOps.INSTANCE, settings).getOrThrow();
            check(
                    MonitorSettings.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().equals(settings),
                    "scale persisted in block data");
            var bytes = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
            try {
                settings.write(bytes);
                check(MonitorSettings.read(bytes).equals(settings), "scale and rows survive wire roundtrip");
                check(bytes.readableBytes() == 0, "wire consumes exact settings");
            } finally {
                bytes.release();
            }
            for (int panelWidth = 1; panelWidth <= 8; panelWidth++) {
                for (int panelHeight = 1; panelHeight <= 8; panelHeight++) {
                    var layout = MonitorTextLayout.measure(panelWidth, panelHeight, new int[] {14, 22, 14, 14}, scale);
                    check(
                            Math.abs(layout.width() * MonitorTextLayout.scale(scale) - (panelWidth - .06f)) < .00001,
                            "preview canvas and world have same physical width");
                    check(
                            Math.abs(layout.height() * MonitorTextLayout.scale(scale) - (panelHeight - .06f)) < .00001,
                            "preview canvas and world have same physical height");
                }
            }
        }
        for (int scale : new int[] {0, 49, 301, 10000}) {
            boolean invalid = false;
            try {
                new MonitorSettings(MonitorSettings.preset(0).widgets(), scale);
            } catch (IllegalArgumentException expected) {
                invalid = true;
            }
            check(invalid, "server rejects out of range scale");
        }
        System.out.println("Monitor scale persistence/network/layout: " + checks + " checks passed");
    }
}
