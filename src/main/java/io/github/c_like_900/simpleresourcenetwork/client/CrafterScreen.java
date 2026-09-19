package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.menu.CrafterMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Screen for the Autocrafter (Автокрафтер).
 * Displays 3x3 pattern slots, upgrade slot, and crafting progress.
 */
public class CrafterScreen extends AbstractContainerScreen<CrafterMenu> {
    public CrafterScreen(CrafterMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 166);
        this.inventoryLabelY = 72;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        int x = this.leftPos;
        int y = this.topPos;

        // Main body background
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF242220);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF7A4B20);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF181614);

        // Header
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 15, 0xFF3D2410);

        // 3x3 Pattern Slots (x=61, y=17)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int px = x + 61 + col * 18;
                int py = y + 17 + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF181818);
                extractor.outline(px, py, 18, 18, 0xFF885522);
            }
        }

        // Upgrade Slot (x=133, y=35)
        extractor.fill(x + 133, y + 35, x + 151, y + 53, 0xFF181818);
        extractor.outline(x + 133, y + 35, 18, 18, 0xFF00AAFF);

        // Progress bar background (x=16, y=40, width=36, height=8)
        extractor.fill(x + 16, y + 40, x + 52, y + 48, 0xFF141414);
        extractor.outline(x + 16, y + 40, 36, 8, 0xFF555555);

        if (menu.isBusy()) {
            int progress = menu.getProgress();
            int maxProgress = Math.max(1, menu.getMaxProgress());
            int width = Math.min(34, (int) ((progress / (float) maxProgress) * 34));
            if (width > 0) {
                extractor.fill(x + 17, y + 41, x + 17 + width, y + 47, 0xFFFFAA00);
            }
        }

        // Player Inventory backdrop
        int startX = x + 7;
        int startY = y + 83;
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
        extractor.text(this.font, this.title, 8, 5, 0xFFFF9933, false);

        extractor.text(this.font, Component.literal("Шаблоны:"), 61, 7, 0xFFAAAAAA, false);
        extractor.text(this.font, Component.literal("Улучш:"), 126, 23, 0xFF66CCFF, false);

        if (menu.isBusy()) {
            extractor.text(this.font, Component.literal("Крафт: " + menu.getRemainingCount()), 16, 28, 0xFFFFAA00, false);
        } else {
            extractor.text(this.font, Component.literal("Ожидание"), 16, 28, 0xFF777777, false);
        }

        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
