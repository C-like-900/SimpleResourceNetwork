package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Screen for the Network Controller.
 * Displays network status, energy buffer, and a dynamic list of global upgrade categories.
 */
public class ControllerScreen extends AbstractContainerScreen<ControllerMenu> {

    public ControllerScreen(ControllerMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 222);
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 131;
        this.titleLabelX = 8;
        this.titleLabelY = 6;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        // Vanilla background dimming gradient
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);

        int x = this.leftPos;
        int y = this.topPos;

        // Dark industrial background panel
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF18181A);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 16, 0xFF202024);
        extractor.outline(x + 2, y + 2, imageWidth - 4, 14, 0xFF3E3E44);

        // Energy Bar (horizontal bar at x+8, y+18, width 160, height 11)
        int energyX = x + 8;
        int energyY = y + 18;
        int barWidth = 160;
        int barHeight = 11;

        extractor.fill(energyX, energyY, energyX + barWidth, energyY + barHeight, 0xFF141416);
        extractor.outline(energyX, energyY, barWidth, barHeight, 0xFF3E3E44);

        int stored = menu.getEnergyStored();
        int max = menu.getMaxEnergy();
        int fillWidth = max > 0 ? (int) (((long) stored * (barWidth - 2)) / max) : 0;
        if (fillWidth > 0) {
            extractor.fillGradient(energyX + 1, energyY + 1, energyX + 1 + fillWidth, energyY + barHeight - 1, 0xFFDD3311, 0xFFFFAA00);
        }

        // 4 Category Rows (Energy, Import Bus, Export Bus, Crafter)
        for (int i = 0; i < 4; i++) {
            int rowY = y + 48 + i * 21;
            boolean active = menu.isCategoryActive(i);

            // Row backdrop
            extractor.fill(x + 7, rowY, x + 169, rowY + 20, active ? 0xFF1E1E22 : 0xFF18181A);
            extractor.outline(x + 7, rowY, 162, 20, active ? 0xFF3E3E44 : 0xFF28282C);

            // Slot frame
            int slotFrameX = x + 147;
            int slotFrameY = rowY + 1;
            extractor.fill(slotFrameX, slotFrameY, slotFrameX + 18, slotFrameY + 18, 0xFF141416);
            extractor.outline(slotFrameX, slotFrameY, 18, 18, active ? 0xFFFFAA00 : 0xFF35353C);
        }

        // Player Inventory slots backdrop (3 rows x 9 cols at y = 140)
        int startX = x + 7;
        int startY = y + 139;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
                extractor.outline(px, py, 18, 18, 0xFF35353C);
            }
        }

        // Hotbar slots backdrop (1 row x 9 cols at y = 198)
        int hotbarY = y + 197;
        for (int col = 0; col < 9; col++) {
            int px = startX + col * 18;
            extractor.fill(px, hotbarY, px + 18, hotbarY + 18, 0xFF1E1E22);
            extractor.outline(px, hotbarY, 18, 18, 0xFF35353C);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        // Window Title
        extractor.text(this.font, this.title, 8, 5, 0xFFFFAA00, false);

        // Energy Bar Text centered
        int stored = menu.getEnergyStored();
        int max = menu.getMaxEnergy();
        String energyText = String.format("%,d / %,d FE", stored, max);
        int textX = (imageWidth - this.font.width(energyText)) / 2;
        extractor.text(this.font, Component.literal(energyText), textX, 19, 0xFFFFFFFF, true);

        // Network Status Line
        if (menu.hasConflict()) {
            extractor.text(this.font, Component.literal("ОШИБКА: Конфликт контроллеров!"), 8, 35, 0xFFFF3333, false);
        } else {
            boolean active = menu.isNetworkActive();
            String statusStr = active ? "Сеть: Активна" : "Сеть: Нет энергии";
            int statusColor = active ? 0xFF55FF55 : 0xFFFF5555;
            extractor.text(this.font, Component.literal(statusStr), 8, 35, statusColor, false);

            int discount = menu.getEnergyDiscount();
            int drain = menu.getDrain();
            String drainStr = discount > 0 ? (drain + " FE/t (-" + discount + "%)") : (drain + " FE/t");
            extractor.text(this.font, Component.literal(drainStr), imageWidth - 8 - this.font.width(drainStr), 35, 0xFFAAAAAA, false);
        }

        // Category Rows Labels
        // 0. Energy
        extractor.text(this.font, Component.literal("⚡ Энергия сети"), 11, 50, 0xFFFFCC33, false);
        extractor.text(this.font, Component.literal("Буфер и скидка сети"), 11, 59, 0xFF888888, false);

        // 1. Import Bus
        boolean impActive = menu.isCategoryActive(1);
        extractor.text(this.font, Component.literal("📥 Шина импорта"), 11, 71, impActive ? 0xFF70C0E0 : 0xFF555555, false);
        String impSub = impActive ? (menu.getImportCount() + " шт. в сети") : "Не подключено к сети";
        extractor.text(this.font, Component.literal(impSub), 11, 80, impActive ? 0xFF88AA88 : 0xFF774444, false);
        if (!impActive && !menu.getSlot(1).hasItem()) {
            extractor.text(this.font, Component.literal("🔒"), 152, 75, 0xFF555555, false);
        }

        // 2. Export Bus
        boolean expActive = menu.isCategoryActive(2);
        extractor.text(this.font, Component.literal("📤 Шина экспорта"), 11, 92, expActive ? 0xFFFFAA44 : 0xFF555555, false);
        String expSub = expActive ? (menu.getExportCount() + " шт. в сети") : "Не подключено к сети";
        extractor.text(this.font, Component.literal(expSub), 11, 101, expActive ? 0xFF88AA88 : 0xFF774444, false);
        if (!expActive && !menu.getSlot(2).hasItem()) {
            extractor.text(this.font, Component.literal("🔒"), 152, 96, 0xFF555555, false);
        }

        // 3. Crafter
        boolean crActive = menu.isCategoryActive(3);
        extractor.text(this.font, Component.literal("⚙ Автокрафтер"), 11, 113, crActive ? 0xFFC088FF : 0xFF555555, false);
        String crSub = crActive ? (menu.getCrafterCount() + " шт. в сети") : "Не подключено к сети";
        extractor.text(this.font, Component.literal(crSub), 11, 122, crActive ? 0xFF88AA88 : 0xFF774444, false);
        if (!crActive && !menu.getSlot(3).hasItem()) {
            extractor.text(this.font, Component.literal("🔒"), 152, 117, 0xFF555555, false);
        }

        // Player Inventory Title
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
