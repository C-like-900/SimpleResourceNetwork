package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.menu.InterfaceMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Screen for the Network Interface block.
 * Shows 9 configuration filter slots (top) and 9 physical buffer slots (bottom).
 */
public class InterfaceScreen extends AbstractContainerScreen<InterfaceMenu> {

    public InterfaceScreen(InterfaceMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 178);
        this.inventoryLabelY = 85;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        int x = this.leftPos;
        int y = this.topPos;

        // Dark industrial background panel
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2B2B2B);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF1B6B40);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF181818);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 15, 0xFF1B3D2B);

        // 9 Filter slots backdrop (Row 1 at y = 25)
        for (int i = 0; i < 9; i++) {
            int px = x + 7 + i * 18;
            int py = y + 25;
            extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E1E);
            extractor.outline(px, py, 18, 18, 0xFF2277AA); // Blue/Cyan outline for ghost/filter
        }

        // 9 Buffer slots backdrop (Row 2 at y = 55)
        for (int i = 0; i < 9; i++) {
            int px = x + 7 + i * 18;
            int py = y + 55;
            extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E1E);
            extractor.outline(px, py, 18, 18, 0xFF1F804C); // Green outline for physical buffer
        }

        // Player Inventory backdrop
        int startX = x + 7;
        int startY = y + 95;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E1E);
                extractor.outline(px, py, 18, 18, 0xFF444444);
            }
        }

        // Hotbar backdrop
        int hotbarY = startY + 58;
        for (int col = 0; col < 9; col++) {
            int px = startX + col * 18;
            extractor.fill(px, hotbarY, px + 18, hotbarY + 18, 0xFF1E1E1E);
            extractor.outline(px, hotbarY, 18, 18, 0xFF555555);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        extractor.text(this.font, this.title, 8, 5, 0xFF66FFAA, false);

        // Section labels
        extractor.text(this.font, Component.literal("Фильтр (заказ):"), 8, 16, 0xFF88CCEE, false);
        extractor.text(this.font, Component.literal("Буфер (хранилище):"), 8, 46, 0xFF88EEAA, false);

        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
