package io.github.c_like_900.simpleresourcenetwork.relay;

import io.github.c_like_900.simpleresourcenetwork.network.RelayChannel;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Compatibility status screen; network progression belongs exclusively to the controller. */
public final class RelayScreen extends AbstractContainerScreen<RelayMenu> {
    public RelayScreen(RelayMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, RelayMenu.WIDTH, RelayMenu.HEIGHT);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF20252D);
        graphics.outline(leftPos, topPos, imageWidth, imageHeight, RelayChannel.fromId(menu.channel()).color());
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, title, 12, 10, RelayChannel.fromId(menu.channel()).color(), false);
        graphics.text(font, "Канал: " + RelayChannel.fromId(menu.channel()).label(), 12, 30, 0xFFE0E8F0, false);
        graphics.text(font, "Соединений: " + menu.connections() + "/" + menu.capacity(), 12, 46, 0xFFE0E8F0, false);
        graphics.text(font, "Улучшения: контроллер → Связь", 12, 70, 0xFF9EAEBE, false);
    }
}
