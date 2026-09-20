package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.menu.CrafterMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Screen for the Pattern Provider (Поставщик шаблонов / Автокрафтер).
 * Displays inputs on the left, arrow, 1 expected craft output on the right, return buffer, and 3x3 pattern inventory.
 */
public class CrafterScreen extends AbstractContainerScreen<CrafterMenu> {
    public CrafterScreen(CrafterMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 210, 186);
        this.inventoryLabelX = 24;
        this.inventoryLabelY = 90;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        int x = this.leftPos;
        int y = this.topPos;

        // Main body background - Industrial dark steel
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF18181A);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 15, 0xFF202024);
        extractor.outline(x + 2, y + 2, imageWidth - 4, 13, 0xFF3E3E44);

        // Left: Active Monitoring Panel (width 122, height 70, x=10)
        int panelX = x + 10;
        int panelY = y + 17;
        extractor.fill(panelX, panelY, panelX + 122, panelY + 70, 0xFF1E1E22);
        extractor.outline(panelX, panelY, 122, 70, 0xFF3E3E44);

        int slotY = y + 20;

        // 3 Slots "Вход" (Recipe Inputs 1..3) at x=18, 36, 54
        for (int i = 0; i < 3; i++) {
            int inX = x + 18 + i * 18;
            extractor.fill(inX, slotY, inX + 18, slotY + 18, 0xFF141414);
            extractor.outline(inX, slotY, 18, 18, 0xFFFFAA00);
        }

        // Arrow ➔ at x=74, y=25
        extractor.text(this.font, Component.literal("➔"), x + 74, y + 25, 0xFFFFAA00, false);

        // 1 Slot "Ожидается" (Expected Target Output) at x=90, y=20
        int expX = x + 90;
        extractor.fill(expX, slotY, expX + 18, slotY + 18, 0xFF141414);
        extractor.outline(expX, slotY, 18, 18, 0xFF00E5FF);

        // Progress bar (x=18, y=41, width=90, height=5)
        int pbX = x + 18;
        int pbY = y + 41;
        extractor.fill(pbX, pbY, pbX + 90, pbY + 5, 0xFF141414);
        extractor.outline(pbX, pbY, 90, 5, 0xFF35353C);

        if (menu.isBusy()) {
            int progress = menu.getProgress();
            int maxProgress = Math.max(1, menu.getMaxProgress());
            int width = Math.min(88, (int) ((progress / (float) maxProgress) * 88));
            if (width > 0) {
                int pbColor = menu.isWaitingForResources() ? 0xFFFF5555 : (menu.isWaitingForMachine() ? 0xFFFF9800 : (menu.isWaitingForOutput() ? 0xFF00E5FF : 0xFF44FF88));
                extractor.fill(pbX + 1, pbY + 1, pbX + 1 + width, pbY + 4, pbColor);
            }
        }

        // Return / Input Buffer Slots (x=18, 36, 54, 72, y=69)
        for (int i = 0; i < 4; i++) {
            int rx = x + 18 + i * 18;
            int ry = y + 69;
            extractor.fill(rx, ry, rx + 18, ry + 18, 0xFF141414);
            extractor.outline(rx, ry, 18, 18, 0xFF555560);
        }

        // Right: 3x3 Pattern Slots (x=144, y=20)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int px = x + 144 + col * 18;
                int py = y + 20 + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
                extractor.outline(px, py, 18, 18, 0xFF3E3E44);
            }
        }

        // Player Inventory backdrop (startY = 100)
        int startX = x + 23;
        int startY = y + 100;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
                extractor.outline(px, py, 18, 18, 0xFF35353C);
            }
        }

        // Hotbar backdrop
        int hotbarY = y + 158;
        for (int col = 0; col < 9; col++) {
            int px = startX + col * 18;
            extractor.fill(px, hotbarY, px + 18, hotbarY + 18, 0xFF1E1E22);
            extractor.outline(px, hotbarY, 18, 18, 0xFF35353C);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        // Title: Left header "Поставщик шаблонов"
        extractor.text(this.font, this.title, 8, 5, 0xFFFFAA00, false);

        // Patterns title: Right header "Шаблоны" (at x=150, safely separated!)
        Component patternsTitle = Component.literal("Шаблоны");
        extractor.text(this.font, patternsTitle, 150, 5, 0xFFAAAAAA, false);

        // Active status text (at x=18, y=49)
        Component statusText;
        int textColor;
        if (menu.isWaitingForResources()) {
            statusText = Component.literal("Нет ресурсов в сети");
            textColor = 0xFFFF5555;
        } else if (menu.isWaitingForMachine()) {
            statusText = Component.literal("Ожидание машины");
            textColor = 0xFFFF9800;
        } else if (menu.isWaitingForOutput()) {
            statusText = Component.literal("Ожидание возврата");
            textColor = 0xFF00E5FF;
        } else if (menu.isBusy()) {
            int done = Math.max(0, menu.getTotalCount() - menu.getRemainingCount());
            statusText = Component.literal("Крафт: " + done + "/" + menu.getTotalCount());
            textColor = 0xFFFFAA00;
        } else {
            statusText = Component.literal("Простой");
            textColor = 0xFF777777;
        }
        extractor.text(this.font, statusText, 18, 49, textColor, false);

        // Section label "Возврат / Ввод:" (at x=18, y=59)
        extractor.text(this.font, Component.literal("Возврат / Ввод:"), 18, 59, 0xFF888888, false);

        // Player Inventory title (at x=24, y=90)
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
