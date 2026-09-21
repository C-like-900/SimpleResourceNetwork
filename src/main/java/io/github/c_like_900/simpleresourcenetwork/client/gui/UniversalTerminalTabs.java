package io.github.c_like_900.simpleresourcenetwork.client.gui;

import io.github.c_like_900.simpleresourcenetwork.network.payload.SwitchTerminalModePayload;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.function.Consumer;

/**
 * Helper to add Universal Terminal navigation tabs to screens when opened via Wireless Universal Terminal.
 */
public class UniversalTerminalTabs {

    public static final int MODE_GRID = 0;
    public static final int MODE_CRAFTING = 1;
    public static final int MODE_PATTERN = 2;
    public static final int MODE_AUTOCRAFT = 3;

    public static void addTabs(Consumer<AbstractWidget> widgetAdder, int leftPos, int topPos, int activeMode) {
        String[] titles = new String[]{"📦 Склад", "⚒ Верстак", "⚙ Шаблоны", "📊 Задачи"};
        int tabW = 44;
        int tabH = 15;

        for (int i = 0; i < 4; i++) {
            final int mode = i;
            boolean isActive = (i == activeMode);
            DarkButton btn = DarkButton.builder(Component.literal(titles[i]), b -> {
                if (!isActive) {
                    ClientPacketDistributor.sendToServer(new SwitchTerminalModePayload(mode));
                }
            }).bounds(leftPos + 5 + i * (tabW + 2), topPos - 16, tabW, tabH).build();

            btn.active = !isActive;
            widgetAdder.accept(btn);
        }
    }
}
