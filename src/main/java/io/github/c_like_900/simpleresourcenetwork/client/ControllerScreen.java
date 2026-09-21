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
        this.inventoryLabelY = 163;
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

        // Energy Bar (horizontal bar from x+7 to x+169, width 162, height 11)
        int energyX = x + 7;
        int energyY = y + 17;
        int barWidth = 162;
        int barHeight = 11;

        extractor.fill(energyX, energyY, energyX + barWidth, energyY + barHeight, 0xFF141416);
        extractor.outline(energyX, energyY, barWidth, barHeight, 0xFF3E3E44);

        int stored = menu.getEnergyStored();
        int max = menu.getMaxEnergy();
        int fillWidth = max > 0 ? (int) Math.min(barWidth - 2, Math.max(0, (((long) stored * (barWidth - 2)) / max))) : 0;
        if (fillWidth > 0) {
            extractor.fillGradient(energyX + 1, energyY + 1, energyX + 1 + fillWidth, energyY + barHeight - 1, 0xFFDD3311, 0xFFFFAA00);
        }

        // Status & Drain Info Box (at x+7, y+29, width 162, height 17)
        extractor.fill(x + 7, y + 29, x + 169, y + 46, 0xFF18181C);
        extractor.outline(x + 7, y + 29, 162, 17, 0xFF35353C);

        // 6 Category Rows (Energy, Import Buses, Export Buses, Pattern Providers, Interfaces, Transceivers) starting at y+48
        for (int i = 0; i < 6; i++) {
            int rowY = y + 48 + i * 19;
            boolean active = menu.isCategoryActive(i);

            // Row backdrop (width 162, height 18 from x+7 to x+169)
            extractor.fill(x + 7, rowY, x + 169, rowY + 18, active ? 0xFF1E1E22 : 0xFF161618);
            extractor.outline(x + 7, rowY, 162, 18, active ? 0xFF3E3E44 : 0xFF28282C);

            // Slot frame at x+147 (18x18, containing slot at 148, y = rowY)
            int slotFrameX = x + 147;
            int slotFrameY = rowY;
            extractor.fill(slotFrameX, slotFrameY, slotFrameX + 18, slotFrameY + 18, 0xFF141416);

            extractor.outline(slotFrameX, slotFrameY, 18, 18, active ? 0xFFFFAA00 : 0xFF35353C);
            // If locked and empty, draw crisp centered lock icon
            if (!active && (menu.slots.size() <= i || !menu.getSlot(i).hasItem())) {
                renderLock(extractor, slotFrameX, slotFrameY);
            }
        }

        // Player Inventory slots backdrop (3 rows x 9 cols from x=7, y=173)
        int startX = x + 7;
        int startY = y + 173;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
                extractor.outline(px, py, 18, 18, 0xFF35353C);
            }
        }

        // Hotbar slots backdrop (1 row x 9 cols at y=231)
        int hotbarY = y + 231;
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

    private void renderSignalIcon(GuiGraphicsExtractor extractor, int fx, int fy, boolean active) {
        int waveCol1 = active ? 0xFF00E5FF : 0xFF4A4A55;
        int waveCol2 = active ? 0xFF55FFFF : 0xFF3E3E48;
        int centerCol = active ? 0xFFFFFFFF : 0xFF656575;

        // Center transmitter core dot (2x2)
        extractor.fill(fx + 8, fy + 8, fx + 10, fy + 10, centerCol);

        // Antenna pole down to base
        extractor.fill(fx + 8, fy + 10, fx + 10, fy + 14, waveCol1);
        // Base plate
        extractor.fill(fx + 6, fy + 13, fx + 12, fy + 14, waveCol1);

        // Inner broadcast waves
        extractor.fill(fx + 5, fy + 7, fx + 6, fy + 10, waveCol2);
        extractor.fill(fx + 6, fy + 6, fx + 7, fy + 7, waveCol2);
        extractor.fill(fx + 12, fy + 7, fx + 13, fy + 10, waveCol2);
        extractor.fill(fx + 11, fy + 6, fx + 12, fy + 7, waveCol2);

        // Outer broadcast waves
        extractor.fill(fx + 3, fy + 5, fx + 4, fy + 11, waveCol1);
        extractor.fill(fx + 4, fy + 4, fx + 5, fy + 5, waveCol1);
        extractor.fill(fx + 14, fy + 5, fx + 15, fy + 11, waveCol1);
        extractor.fill(fx + 13, fy + 4, fx + 14, fy + 5, waveCol1);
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
        extractor.text(this.font, Component.literal(energyText), textX, 18, 0xFFFFFFFF, true);

        // Network Status Panel (2 distinct rows)
        if (menu.hasConflict()) {
            extractor.text(this.font, Component.literal("ОШИБКА: Конфликт!"), 11, 31, 0xFFFF3333, false);
            extractor.text(this.font, Component.literal("В сети больше одного контроллера"), 11, 39, 0xFFAAAAAA, false);
        } else {
            // Line 1: Status
            boolean active = menu.isNetworkActive();
            String statusTitle = "Сеть: ";
            String statusState = active ? "● Активна" : "● Нет энергии";
            int stateColor = active ? 0xFF55FF55 : 0xFFFF5555;
            extractor.text(this.font, Component.literal(statusTitle), 11, 31, 0xFFAAAAAA, false);
            extractor.text(this.font, Component.literal(statusState), 11 + this.font.width(statusTitle), 31, stateColor, false);

            // Line 2: Energy Drain
            int drain = menu.getDrain();
            String drainPrefix = "Расход: ";
            String drainVal = drain + " FE/t";
            extractor.text(this.font, Component.literal(drainPrefix), 11, 39, 0xFFAAAAAA, false);
            extractor.text(this.font, Component.literal(drainVal), 11 + this.font.width(drainPrefix), 39, 0xFFFFFFFF, false);
        }

        // Category Rows Labels
        // 0. Energy
        int bonus = menu.getEnergyBonus();
        extractor.text(this.font, Component.literal("⚡ Энергия сети"), 11, 49, 0xFFFFCC33, false);
        String energySub = bonus > 0 ? String.format("Буфер: +%,d FE", bonus) : "Базовый буфер • 50,000 FE";
        extractor.text(this.font, Component.literal(energySub), 11, 58, bonus > 0 ? 0xFFFFAA00 : 0xFF888888, false);

        // 1. Import Buses
        boolean impActive = menu.isCategoryActive(1);
        extractor.text(this.font, Component.literal("📥 Шины импорта"), 11, 68, impActive ? 0xFF70C0E0 : 0xFF555555, false);
        String impSub = impActive ? (menu.getImportCount() + " шт. • +" + (menu.getImportCount() * 2) + " FE/t") : "Не подключено • 0 FE/t";
        extractor.text(this.font, Component.literal(impSub), 11, 77, impActive ? 0xFF88AA88 : 0xFF774444, false);

        // 2. Export Buses
        boolean expActive = menu.isCategoryActive(2);
        extractor.text(this.font, Component.literal("📤 Шины экспорта"), 11, 87, expActive ? 0xFFFFAA44 : 0xFF555555, false);
        String expSub = expActive ? (menu.getExportCount() + " шт. • +" + (menu.getExportCount() * 2) + " FE/t") : "Не подключено • 0 FE/t";
        extractor.text(this.font, Component.literal(expSub), 11, 96, expActive ? 0xFF88AA88 : 0xFF774444, false);

        // 3. Pattern Providers (Crafters)
        boolean crActive = menu.isCategoryActive(3);
        extractor.text(this.font, Component.literal("⚙ Поставщики шаблонов"), 11, 106, crActive ? 0xFFC088FF : 0xFF555555, false);
        String crSub = crActive ? (menu.getCrafterCount() + " шт. • +" + (menu.getCrafterCount() * 2) + " FE/t") : "Не подключено • 0 FE/t";
        extractor.text(this.font, Component.literal(crSub), 11, 115, crActive ? 0xFF88AA88 : 0xFF774444, false);

        // 4. Interfaces
        boolean ifActive = menu.isCategoryActive(4);
        extractor.text(this.font, Component.literal("🔀 Интерфейсы сети"), 11, 125, ifActive ? 0xFF50D0A0 : 0xFF555555, false);
        String ifSub = ifActive ? (menu.getInterfaceCount() + " шт. • +" + (menu.getInterfaceCount() * 2) + " FE/t") : "Не подключено • 0 FE/t";
        extractor.text(this.font, Component.literal(ifSub), 11, 134, ifActive ? 0xFF88AA88 : 0xFF774444, false);

        // 5. Network Transceivers
        boolean trActive = menu.isCategoryActive(5);
        extractor.text(this.font, Component.literal("◎ Сетевые ретрансляторы"), 11, 144, trActive ? 0xFF40D8E0 : 0xFF555555, false);
        int discPct = menu.getTransceiverDiscountPercent();
        String trSub;
        if (!trActive) {
            trSub = "Не подключено • 0 FE/t";
        } else if (discPct > 0) {
            trSub = menu.getTransceiverCount() + " шт. • +" + menu.getWirelessDrain() + " FE/t (-" + discPct + "%)";
        } else {
            trSub = menu.getTransceiverCount() + " шт. • +" + menu.getWirelessDrain() + " FE/t";
        }
        int subColor = trActive ? (discPct > 0 ? 0xFF55FF55 : 0xFF88AA88) : 0xFF774444;
        extractor.text(this.font, Component.literal(trSub), 11, 153, subColor, false);

        // Player Inventory Title
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
