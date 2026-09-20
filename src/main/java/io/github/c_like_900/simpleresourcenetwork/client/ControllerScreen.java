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
        super(menu, playerInventory, title, 214, 256);
        this.titleLabelX = 8;
        this.titleLabelY = 5;
        this.inventoryLabelX = 26;
        this.inventoryLabelY = 156;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        // Vanilla background dimming gradient
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);

        int x = this.leftPos;
        int y = this.topPos;

        // Dark industrial background panel (214 x 256)
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF18181A);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 15, 0xFF202024);
        extractor.outline(x + 2, y + 2, imageWidth - 4, 13, 0xFF3E3E44);

        // Energy Bar (horizontal bar at x+10, y+17, width 194, height 12)
        int energyX = x + 10;
        int energyY = y + 17;
        int barWidth = 194;
        int barHeight = 12;

        extractor.fill(energyX, energyY, energyX + barWidth, energyY + barHeight, 0xFF141416);
        extractor.outline(energyX, energyY, barWidth, barHeight, 0xFF3E3E44);

        int stored = menu.getEnergyStored();
        int max = menu.getMaxEnergy();
        int fillWidth = max > 0 ? (int) (((long) stored * (barWidth - 2)) / max) : 0;
        if (fillWidth > 0) {
            extractor.fillGradient(energyX + 1, energyY + 1, energyX + 1 + fillWidth, energyY + barHeight - 1, 0xFFDD3311, 0xFFFFAA00);
        }

        // Status & Drain Info Box (at x+10, y+32, width 194, height 21)
        extractor.fill(x + 10, y + 32, x + 204, y + 53, 0xFF18181C);
        extractor.outline(x + 10, y + 32, 194, 21, 0xFF35353C);

        // 4 Category Rows (Energy, Import Bus, Export Bus, Crafter) starting at y+57
        for (int i = 0; i < 4; i++) {
            int rowY = y + 57 + i * 23;
            boolean active = menu.isCategoryActive(i);

            // Row backdrop (width 194, height 20)
            extractor.fill(x + 10, rowY, x + 204, rowY + 20, active ? 0xFF1E1E22 : 0xFF161618);
            extractor.outline(x + 10, rowY, 194, 20, active ? 0xFF3E3E44 : 0xFF28282C);

            // Slot frame at x+184, y+rowY+1
            int slotFrameX = x + 184;
            int slotFrameY = rowY + 1;
            extractor.fill(slotFrameX, slotFrameY, slotFrameX + 18, slotFrameY + 18, 0xFF141416);
            extractor.outline(slotFrameX, slotFrameY, 18, 18, active ? 0xFFFFAA00 : 0xFF35353C);
        }

        // Player Inventory slots backdrop (3 rows x 9 cols centered at x=26, y=168)
        int startX = x + 26;
        int startY = y + 168;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18 - 1;
                int py = startY + row * 18 - 1;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
                extractor.outline(px, py, 18, 18, 0xFF35353C);
            }
        }

        // Hotbar slots backdrop (1 row x 9 cols at y=227)
        int hotbarY = y + 227;
        for (int col = 0; col < 9; col++) {
            int px = startX + col * 18 - 1;
            extractor.fill(px, hotbarY - 1, px + 18, hotbarY + 17, 0xFF1E1E22);
            extractor.outline(px, hotbarY - 1, 18, 18, 0xFF35353C);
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
            extractor.text(this.font, Component.literal("ОШИБКА: Конфликт контроллеров!"), 14, 34, 0xFFFF3333, false);
            extractor.text(this.font, Component.literal("В одной сети может быть только 1 контроллер"), 14, 43, 0xFFAAAAAA, false);
        } else {
            // Line 1: Status
            boolean active = menu.isNetworkActive();
            String statusTitle = "Сеть: ";
            String statusState = active ? "● Активна" : "● Нет энергии";
            int stateColor = active ? 0xFF55FF55 : 0xFFFF5555;
            extractor.text(this.font, Component.literal(statusTitle), 14, 34, 0xFFAAAAAA, false);
            extractor.text(this.font, Component.literal(statusState), 14 + this.font.width(statusTitle), 34, stateColor, false);

            // Line 2: Energy Drain & Discount
            int discount = menu.getEnergyDiscount();
            int drain = menu.getDrain();
            String drainPrefix = "Расход: ";
            String drainVal = drain + " FE/t";
            extractor.text(this.font, Component.literal(drainPrefix), 14, 43, 0xFFAAAAAA, false);
            int curX = 14 + this.font.width(drainPrefix);
            extractor.text(this.font, Component.literal(drainVal), curX, 43, 0xFFFFFFFF, false);
            if (discount > 0) {
                curX += this.font.width(drainVal) + 4;
                String discStr = "(-" + discount + "%)";
                extractor.text(this.font, Component.literal(discStr), curX, 43, 0xFF55FF55, false);
            }
        }

        // Category Rows Labels
        // 0. Energy
        extractor.text(this.font, Component.literal("⚡ Энергия сети"), 14, 59, 0xFFFFCC33, false);
        extractor.text(this.font, Component.literal("Буфер и скидка сети"), 14, 68, 0xFF888888, false);

        // 1. Import Bus
        boolean impActive = menu.isCategoryActive(1);
        extractor.text(this.font, Component.literal("📥 Шина импорта"), 14, 82, impActive ? 0xFF70C0E0 : 0xFF555555, false);
        String impSub = impActive ? (menu.getImportCount() + " шт. в сети") : "Не подключено к сети";
        extractor.text(this.font, Component.literal(impSub), 14, 91, impActive ? 0xFF88AA88 : 0xFF774444, false);
        if (!impActive && !menu.getSlot(1).hasItem()) {
            extractor.text(this.font, Component.literal("🔒"), 189, 86, 0xFF555555, false);
        }

        // 2. Export Bus
        boolean expActive = menu.isCategoryActive(2);
        extractor.text(this.font, Component.literal("📤 Шина экспорта"), 14, 105, expActive ? 0xFFFFAA44 : 0xFF555555, false);
        String expSub = expActive ? (menu.getExportCount() + " шт. в сети") : "Не подключено к сети";
        extractor.text(this.font, Component.literal(expSub), 14, 114, expActive ? 0xFF88AA88 : 0xFF774444, false);
        if (!expActive && !menu.getSlot(2).hasItem()) {
            extractor.text(this.font, Component.literal("🔒"), 189, 109, 0xFF555555, false);
        }

        // 3. Crafter
        boolean crActive = menu.isCategoryActive(3);
        extractor.text(this.font, Component.literal("⚙ Автокрафтер"), 14, 128, crActive ? 0xFFC088FF : 0xFF555555, false);
        String crSub = crActive ? (menu.getCrafterCount() + " шт. в сети") : "Не подключено к сети";
        extractor.text(this.font, Component.literal(crSub), 14, 137, crActive ? 0xFF88AA88 : 0xFF774444, false);
        if (!crActive && !menu.getSlot(3).hasItem()) {
            extractor.text(this.font, Component.literal("🔒"), 189, 132, 0xFF555555, false);
        }

        // Player Inventory Title (neatly placed with comfortable spacing)
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
