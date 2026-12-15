package io.github.c_like_900.simpleresourcenetwork.client.gui;

import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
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
    private static final int BUTTON_WIDTH = 20;
    private static final int BUTTON_HEIGHT = 21;
    private static final int BUTTON_STEP = 23;
    private static final int PANEL_GAP = 2;
    private static final int VERTICAL_INSET = 4;
    private static final int RESOURCE_MODE_COUNT = 3;

    private WirelessTerminalTabs() {}

    /** Center the panel together with its outside column rather than clipping buttons at the right edge. */
    public static int centeredLeft(int windowWidth, int panelWidth) {
        return Math.max(0, (windowWidth - panelWidth - PANEL_GAP - BUTTON_WIDTH) / 2);
    }

    /** Treat the outside controls as menu space, including when releasing a carried stack. */
    public static boolean containsColumn(double mouseX, double mouseY, int panelRight, int panelTop, int panelHeight) {
        return mouseX >= panelRight
                && mouseX < panelRight + PANEL_GAP + BUTTON_WIDTH
                && mouseY >= panelTop
                && mouseY < panelTop + panelHeight;
    }

    public static void add(
            Consumer<DarkButton> add,
            int containerId,
            int panelRight,
            int panelTop,
            int panelHeight,
            int selected,
            TerminalData terminal) {
        add(add, containerId, panelRight, panelTop, panelHeight, selected, terminal, 100);
    }

    public static void add(
            Consumer<DarkButton> add,
            int containerId,
            int panelRight,
            int panelTop,
            int panelHeight,
            int selected,
            TerminalData terminal,
            int actionBase) {
        ItemStack[] icons = {
            new ItemStack(terminal.canCraft() ? Items.CRAFTING_TABLE : Items.CHEST),
            new ItemStack(ModItems.CRAFTING_PATTERN.get()),
            new ItemStack(Items.CLOCK),
            new ItemStack(Items.REDSTONE),
            new ItemStack(Items.ENDER_EYE),
            new ItemStack(ModBlocks.CONTROLLER.get())
        };
        String[] labels = {
            "Ресурсы", "Шаблоны", "Заказы и автозапас", "Развитие терминала", "Квантовые правила", "Контроллер"
        };
        boolean[] unlocked = {true, terminal.canPatterns(), terminal.canJobs(), true, true, true};
        int x = panelRight + PANEL_GAP;
        int bottomGroupHeight = BUTTON_HEIGHT + (RESOURCE_MODE_COUNT - 1) * BUTTON_STEP;
        int bottomGroupY = panelTop + panelHeight - VERTICAL_INSET - bottomGroupHeight;
        for (int i = 0; i < icons.length; i++) {
            final int mode = i;
            // Keep server mode IDs unchanged while placing settings above the three resource modes.
            int y =
                    i < RESOURCE_MODE_COUNT
                            ? bottomGroupY + i * BUTTON_STEP
                            : panelTop + VERTICAL_INSET + (i - RESOURCE_MODE_COUNT) * BUTTON_STEP;
            var button =
                    new DarkButton(
                            x,
                            y,
                            BUTTON_WIDTH,
                            BUTTON_HEIGHT,
                            Component.empty(),
                            b -> {
                                var client = Minecraft.getInstance();
                                if (client.gameMode != null) {
                                    client.gameMode.handleInventoryButtonClick(containerId, actionBase + mode);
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
