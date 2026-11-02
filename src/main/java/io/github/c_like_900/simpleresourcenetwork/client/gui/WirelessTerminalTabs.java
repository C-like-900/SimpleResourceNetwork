package io.github.c_like_900.simpleresourcenetwork.client.gui;

import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.Consumer;

/** The server owns mode transitions; opening data makes locked modes visible immediately. */
public final class WirelessTerminalTabs {
    public static final int FOOTER_HEIGHT = 24;

    private WirelessTerminalTabs() {}

    public static void add(
            Consumer<DarkButton> add, int containerId, int x, int y, int selected, TerminalData terminal) {
        ItemStack[] icons = {
            new ItemStack(terminal.canCraft() ? Items.CRAFTING_TABLE : Items.CHEST),
            new ItemStack(ModItems.CRAFTING_PATTERN.get()),
            new ItemStack(Items.CLOCK),
            new ItemStack(Items.REDSTONE),
            new ItemStack(Items.ENDER_EYE)
        };
        String[] labels = {"Ресурсы", "Шаблоны", "Заказы автокрафта", "Развитие терминала", "Квантовые правила"};
        boolean[] unlocked = {true, terminal.canPatterns(), terminal.canJobs(), true, true};
        for (int i = 0; i < icons.length; i++) {
            final int mode = i;
            var button =
                    new DarkButton(
                            x + i * 23,
                            y,
                            20,
                            21,
                            Component.empty(),
                            b -> {
                                var client = Minecraft.getInstance();
                                if (client.gameMode != null) {
                                    client.gameMode.handleInventoryButtonClick(containerId, 100 + mode);
                                }
                            }) {
                        @Override
                        protected void extractWidgetRenderState(
                                GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
                            super.extractWidgetRenderState(g, mouseX, mouseY, tick);
                            g.item(icons[mode], getX() + 2, getY() + 2);
                            if (!unlocked[mode]) {
                                g.fill(getX() + 1, getY() + 1, getX() + 19, getY() + 20, 0x88000000);
                            }
                            if (mode == selected) {
                                g.outline(getX(), getY(), getWidth(), getHeight(), 0xFFD1AD62);
                            }
                        }
                    };
            button.active = i != selected && unlocked[i];
            button.setTooltip(
                    Tooltip.create(
                            Component.literal(
                                    labels[i] + (unlocked[i] ? "" : " — откройте ветку в развитии терминала"))));
            add.accept(button);
        }
    }
}
