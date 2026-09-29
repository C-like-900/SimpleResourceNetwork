package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Screen for the Network Controller.
 * Displays network status, energy buffer, and global upgrade categories.
 * Features a spacious 2-column card layout (240x252) with generous breathing room,
 * clean typography, clear energy bar, and centered player inventory.
 */
public class ControllerScreen extends AbstractContainerScreen<ControllerMenu> {
    private static final int SCREEN_WIDTH = 240;
    private static final int SCREEN_HEIGHT = 252;

    public ControllerScreen(ControllerMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, SCREEN_WIDTH, SCREEN_HEIGHT);
        this.titleLabelX = 10;
        this.titleLabelY = 5;
        this.inventoryLabelX = 39;
        this.inventoryLabelY = 157;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        // Vanilla background dimming gradient
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);

        int x = this.leftPos;
        int y = this.topPos;

        // Dark industrial background panel (240 x 252)
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF18181A);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 15, 0xFF202024);
        extractor.outline(x + 2, y + 2, imageWidth - 4, 13, 0xFF3E3E44);

        // Energy Bar (horizontal bar from x+10 to x+230, width 220, height 12)
        int energyX = x + 10;
        int energyY = y + 17;
        int barWidth = 220;
        int barHeight = 12;

        extractor.fill(energyX, energyY, energyX + barWidth, energyY + barHeight, 0xFF141416);
        extractor.outline(energyX, energyY, barWidth, barHeight, 0xFF3E3E44);

        int stored = menu.getEnergyStored();
        int max = menu.getMaxEnergy();
        int fillWidth = max > 0 ? (int) Math.min(barWidth - 2, Math.max(0, (((long) stored * (barWidth - 2)) / max))) : 0;
        if (fillWidth > 0) {
            extractor.fillGradient(energyX + 1, energyY + 1, energyX + 1 + fillWidth, energyY + barHeight - 1, 0xFFDD3311, 0xFFFFAA00);
        }

        // Status & Drain Info Box (at x+10, y+32, width 220, height 21)
        extractor.fill(x + 10, y + 32, x + 230, y + 53, 0xFF18181C);
        extractor.outline(x + 10, y + 32, 220, 21, 0xFF35353C);

        // 6 Category Cards arranged in 2 columns of 3 rows:
        // Left Column: index 0 (Energy), 1 (Import), 2 (Export) at x+10, width 108
        // Right Column: index 3 (Crafter), 4 (Interface), 5 (Transceiver) at x+122, width 108
        int cardW = 108;
        int cardH = 32;

        for (int i = 0; i < 6; i++) {
            int col = i < 3 ? 0 : 1;
            int row = i < 3 ? i : (i - 3);

            int cardX = x + (col == 0 ? 10 : 122);
            int cardY = y + 57 + row * 36;
            boolean active = menu.isCategoryActive(i);

            // Card backdrop
            extractor.fill(cardX, cardY, cardX + cardW, cardY + cardH, active ? 0xFF1E1E22 : 0xFF161618);
            extractor.outline(cardX, cardY, cardW, cardH, active ? 0xFF3E3E44 : 0xFF28282C);

            // Slot frame at cardX + 88, cardY + 7 (18x18 containing slot at 89, 7)
            int slotFrameX = cardX + 87;
            int slotFrameY = cardY + 7;
            extractor.fill(slotFrameX, slotFrameY, slotFrameX + 18, slotFrameY + 18, 0xFF141416);
            extractor.outline(slotFrameX, slotFrameY, 18, 18, active ? 0xFFFFAA00 : 0xFF35353C);

            // If locked and empty, draw crisp lock icon
            if (!active && (menu.slots.size() <= i || !menu.getSlot(i).hasItem())) {
                renderLock(extractor, slotFrameX, slotFrameY);
            }
        }

        // Player Inventory slots backdrop (3 rows x 9 cols from startX=39, startY=168)
        int startX = x + 39;
        int startY = y + 168;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
                extractor.outline(px, py, 18, 18, 0xFF35353C);
            }
        }

        // Hotbar slots backdrop (1 row x 9 cols at y=226)
        int hotbarY = y + 226;
        for (int col = 0; col < 9; col++) {
            int px = startX + col * 18;
            extractor.fill(px, hotbarY, px + 18, hotbarY + 18, 0xFF1E1E22);
            extractor.outline(px, hotbarY, 18, 18, 0xFF35353C);
        }
    }

    private void renderLock(GuiGraphicsExtractor extractor, int fx, int fy) {
        int lockColor = 0xFF5E5E66;
        int shackleColor = 0xFF7A7A85;
        // Shackle arch
        extractor.fill(fx + 7, fy + 4, fx + 11, fy + 5, shackleColor);
        extractor.fill(fx + 6, fy + 5, fx + 7, fy + 8, shackleColor);
        extractor.fill(fx + 11, fy + 5, fx + 12, fy + 8, shackleColor);
        // Lock body (8x6, centered at fx+5..13, fy+8..14)
        extractor.fill(fx + 5, fy + 8, fx + 13, fy + 14, lockColor);
        // Keyhole
        extractor.fill(fx + 8, fy + 10, fx + 10, fy + 12, 0xFF141416);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        // Window Title
        extractor.text(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xFFFFAA00, false);

        // Energy Bar Text centered
        int stored = menu.getEnergyStored();
        int max = menu.getMaxEnergy();
        String energyText = String.format("%,d / %,d FE", stored, max);
        int textX = (imageWidth - this.font.width(energyText)) / 2;
        extractor.text(this.font, Component.literal(energyText), textX, 19, 0xFFFFFFFF, true);

        // Network Status Panel (Row 1: Status, Row 2: Drain)
        if (menu.hasConflict()) {
            extractor.text(this.font, Component.literal("⚠ ОШИБКА: Конфликт!"), 14, 34, 0xFFFF3333, false);
            extractor.text(this.font, Component.literal("В сети больше одного контроллера"), 14, 43, 0xFFAAAAAA, false);
        } else {
            boolean active = menu.isNetworkActive();
            String statusTitle = "Сеть: ";
            String statusState = active ? "● Активна" : "● Нет энергии";
            int stateColor = active ? 0xFF55FF55 : 0xFFFF5555;
            extractor.text(this.font, Component.literal(statusTitle), 14, 34, 0xFFAAAAAA, false);
            extractor.text(this.font, Component.literal(statusState), 14 + this.font.width(statusTitle), 34, stateColor, false);

            int drain = menu.getDrain();
            String drainPrefix = "Расход энергии: ";
            String drainVal = drain + " FE/t";
            extractor.text(this.font, Component.literal(drainPrefix), 14, 43, 0xFFAAAAAA, false);
            extractor.text(this.font, Component.literal(drainVal), 14 + this.font.width(drainPrefix), 43, 0xFFFFAA00, false);
        }

        // Left Column Upgrade Cards (Col 0, X=10):
        // 0. Energy Buffer
        int bonus = menu.getEnergyBonus();
        extractor.text(this.font, Component.literal("⚡ Буфер сети"), 14, 62, 0xFFFFCC33, false);
        String energySub = bonus > 0 ? String.format("+%,d FE", bonus) : "50,000 FE";
        extractor.text(this.font, Component.literal(energySub), 14, 74, bonus > 0 ? 0xFFFFAA00 : 0xFF888888, false);

        // 1. Import Buses
        boolean impActive = menu.isCategoryActive(1);
        extractor.text(this.font, Component.literal("📥 Импорт"), 14, 98, impActive ? 0xFF70C0E0 : 0xFF666666, false);
        String impSub = impActive ? (menu.getImportCount() + " шт. • +" + (menu.getImportCount() * 2) + " FE/t") : "Не подкл.";
        extractor.text(this.font, Component.literal(impSub), 14, 110, impActive ? 0xFF88AA88 : 0xFF774444, false);

        // 2. Export Buses
        boolean expActive = menu.isCategoryActive(2);
        extractor.text(this.font, Component.literal("📤 Экспорт"), 14, 134, expActive ? 0xFFFFAA44 : 0xFF666666, false);
        String expSub = expActive ? (menu.getExportCount() + " шт. • +" + (menu.getExportCount() * 2) + " FE/t") : "Не подкл.";
        extractor.text(this.font, Component.literal(expSub), 14, 146, expActive ? 0xFF88AA88 : 0xFF774444, false);

        // Right Column Upgrade Cards (Col 1, X=122):
        // 3. Crafters
        boolean crActive = menu.isCategoryActive(3);
        extractor.text(this.font, Component.literal("⚙ Сборщики"), 126, 62, crActive ? 0xFFC088FF : 0xFF666666, false);
        String crSub = crActive ? (menu.getCrafterCount() + " шт. • +" + (menu.getCrafterCount() * 2) + " FE/t") : "Не подкл.";
        extractor.text(this.font, Component.literal(crSub), 126, 74, crActive ? 0xFF88AA88 : 0xFF774444, false);

        // 4. Interfaces
        boolean ifActive = menu.isCategoryActive(4);
        extractor.text(this.font, Component.literal("🔀 Интерфейсы"), 126, 98, ifActive ? 0xFF50D0A0 : 0xFF666666, false);
        String ifSub = ifActive ? (menu.getInterfaceCount() + " шт. • +" + (menu.getInterfaceCount() * 2) + " FE/t") : "Не подкл.";
        extractor.text(this.font, Component.literal(ifSub), 126, 110, ifActive ? 0xFF88AA88 : 0xFF774444, false);

        // 5. Transceivers
        boolean trActive = menu.isCategoryActive(5);
        extractor.text(this.font, Component.literal("📡 Ретранслятор"), 126, 134, trActive ? 0xFF40D8E0 : 0xFF666666, false);
        int discPct = menu.getTransceiverDiscountPercent();
        String trSub;
        if (!trActive) {
            trSub = "Не подкл.";
        } else if (discPct > 0) {
            trSub = menu.getTransceiverCount() + " шт. • -" + discPct + "%";
        } else {
            trSub = menu.getTransceiverCount() + " шт. • +" + menu.getWirelessDrain() + " FE/t";
        }
        int subColor = trActive ? (discPct > 0 ? 0xFF55FF55 : 0xFF88AA88) : 0xFF774444;
        extractor.text(this.font, Component.literal(trSub), 126, 146, subColor, false);

        // Player Inventory Title
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
