package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Screen for the Network Controller.
 * Displays network status, energy buffer, and a list of global upgrade categories.
 * Features dedicated non-overlapping status and consumption lines, spacious upgrade cards,
 * and perfectly centered player inventory with ample breathing room.
 */
public class ControllerScreen extends AbstractContainerScreen<ControllerMenu> {

    public ControllerScreen(ControllerMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 256);
        this.titleLabelX = 8;
        this.titleLabelY = 5;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 156;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        // Vanilla background dimming gradient
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);

        int x = this.leftPos;
        int y = this.topPos;

        // Dark industrial background panel (176 x 256)
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF18181A);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 15, 0xFF202024);
        extractor.outline(x + 2, y + 2, imageWidth - 4, 13, 0xFF3E3E44);

        // Energy Bar (horizontal bar from x+7 to x+169, width 162, height 12)
        int energyX = x + 7;
        int energyY = y + 17;
        int barWidth = 162;
        int barHeight = 12;

        extractor.fill(energyX, energyY, energyX + barWidth, energyY + barHeight, 0xFF141416);
        extractor.outline(energyX, energyY, barWidth, barHeight, 0xFF3E3E44);

        int stored = menu.getEnergyStored();
        int max = menu.getMaxEnergy();
        int fillWidth = max > 0 ? (int) Math.min(barWidth - 2, Math.max(0, (((long) stored * (barWidth - 2)) / max))) : 0;
        if (fillWidth > 0) {
            extractor.fillGradient(energyX + 1, energyY + 1, energyX + 1 + fillWidth, energyY + barHeight - 1, 0xFFDD3311, 0xFFFFAA00);
        }

        // Status & Drain Info Box (at x+7, y+31, width 162, height 23)
        extractor.fill(x + 7, y + 31, x + 169, y + 54, 0xFF18181C);
        extractor.outline(x + 7, y + 31, 162, 23, 0xFF35353C);

        // 4 Category Rows (Energy, Import Bus, Export Bus, Crafter) starting at y+57
        for (int i = 0; i < 4; i++) {
            int rowY = y + 57 + i * 23;
            boolean active = menu.isCategoryActive(i);

            // Row backdrop (width 162, height 20 from x+7 to x+169)
            extractor.fill(x + 7, rowY, x + 169, rowY + 20, active ? 0xFF1E1E22 : 0xFF161618);
            extractor.outline(x + 7, rowY, 162, 20, active ? 0xFF3E3E44 : 0xFF28282C);

            // Slot frame at x+149, rowY+1 (18x18, containing slot at 150)
            int slotFrameX = x + 149;
            int slotFrameY = rowY + 1;
            extractor.fill(slotFrameX, slotFrameY, slotFrameX + 18, slotFrameY + 18, 0xFF141416);
            extractor.outline(slotFrameX, slotFrameY, 18, 18, active ? 0xFFFFAA00 : 0xFF35353C);
        }

        // Player Inventory slots backdrop (3 rows x 9 cols from x=7, y=167)
        int startX = x + 7;
        int startY = y + 167;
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

        // Network Status Panel (2 distinct rows, completely eliminating any text overlap)
        if (menu.hasConflict()) {
            extractor.text(this.font, Component.literal("ОШИБКА: Конфликт!"), 11, 33, 0xFFFF3333, false);
            extractor.text(this.font, Component.literal("В сети только 1 контроллер"), 11, 42, 0xFFAAAAAA, false);
        } else {
            // Line 1: Status
            boolean active = menu.isNetworkActive();
            String statusTitle = "Сеть: ";
            String statusState = active ? "● Активна" : "● Нет энергии";
            int stateColor = active ? 0xFF55FF55 : 0xFFFF5555;
            extractor.text(this.font, Component.literal(statusTitle), 11, 33, 0xFFAAAAAA, false);
            extractor.text(this.font, Component.literal(statusState), 11 + this.font.width(statusTitle), 33, stateColor, false);

            // Line 2: Energy Drain & Discount
            int discount = menu.getEnergyDiscount();
            int drain = menu.getDrain();
            String drainPrefix = "Расход: ";
            String drainVal = drain + " FE/t";
            extractor.text(this.font, Component.literal(drainPrefix), 11, 42, 0xFFAAAAAA, false);
            int curX = 11 + this.font.width(drainPrefix);
            extractor.text(this.font, Component.literal(drainVal), curX, 42, 0xFFFFFFFF, false);
            if (discount > 0) {
                curX += this.font.width(drainVal) + 4;
                String discStr = "(-" + discount + "%)";
                extractor.text(this.font, Component.literal(discStr), curX, 42, 0xFF55FF55, false);
            }
        }

        // Category Rows Labels
        // 0. Energy
        extractor.text(this.font, Component.literal("⚡ Энергия сети"), 11, 59, 0xFFFFCC33, false);
        extractor.text(this.font, Component.literal("Буфер и скидка сети"), 11, 68, 0xFF888888, false);

        // 1. Import Bus
        boolean impActive = menu.isCategoryActive(1);
        extractor.text(this.font, Component.literal("📥 Шина импорта"), 11, 82, impActive ? 0xFF70C0E0 : 0xFF555555, false);
        String impSub = impActive ? (menu.getImportCount() + " шт. в сети") : "Не подключено к сети";
        extractor.text(this.font, Component.literal(impSub), 11, 91, impActive ? 0xFF88AA88 : 0xFF774444, false);
        if (!impActive && !menu.getSlot(1).hasItem()) {
            extractor.text(this.font, Component.literal("🔒"), 154, 86, 0xFF555555, false);
        }

        // 2. Export Bus
        boolean expActive = menu.isCategoryActive(2);
        extractor.text(this.font, Component.literal("📤 Шина экспорта"), 11, 105, expActive ? 0xFFFFAA44 : 0xFF555555, false);
        String expSub = expActive ? (menu.getExportCount() + " шт. в сети") : "Не подключено к сети";
        extractor.text(this.font, Component.literal(expSub), 11, 114, expActive ? 0xFF88AA88 : 0xFF774444, false);
        if (!expActive && !menu.getSlot(2).hasItem()) {
            extractor.text(this.font, Component.literal("🔒"), 154, 109, 0xFF555555, false);
        }

        // 3. Crafter
        boolean crActive = menu.isCategoryActive(3);
        extractor.text(this.font, Component.literal("⚙ Поставщик"), 11, 128, crActive ? 0xFFC088FF : 0xFF555555, false);
        String crSub = crActive ? (menu.getCrafterCount() + " шт. в сети") : "Не подключено к сети";
        extractor.text(this.font, Component.literal(crSub), 11, 137, crActive ? 0xFF88AA88 : 0xFF774444, false);
        if (!crActive && !menu.getSlot(3).hasItem()) {
            extractor.text(this.font, Component.literal("🔒"), 154, 132, 0xFF555555, false);
        }

        // Player Inventory Title
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
