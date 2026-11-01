package io.github.c_like_900.simpleresourcenetwork.client.gui;

import io.github.c_like_900.simpleresourcenetwork.init.ModItems;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.Consumer;

/** Same mode strip on all three wireless screens. The server owns every transition. */
public final class WirelessTerminalTabs {
    private WirelessTerminalTabs() {}

    public static void add(Consumer<DarkButton> add, int containerId, int x, int y, int selected) {
        ItemStack[] icons = {
            new ItemStack(Items.CRAFTING_TABLE),
            new ItemStack(ModItems.CRAFTING_PATTERN.get()),
            new ItemStack(Items.CLOCK)
        };
        String[] keys = {"resources", "patterns", "jobs"};
        for (int i = 0; i < 3; i++) {
            final int mode = i;
            var button =
                    new DarkButton(
                            x,
                            y + i * 23,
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
                            if (mode == selected) {
                                g.outline(getX(), getY(), getWidth(), getHeight(), 0xFFD1AD62);
                            }
                        }
                    };
            button.active = i != selected;
            button.setTooltip(
                    Tooltip.create(Component.translatable("gui.simple_resource_network.terminal_tab." + keys[i])));
            add.accept(button);
        }
    }
}
