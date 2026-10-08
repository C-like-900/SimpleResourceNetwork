package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Screen for the Network Controller.
 * 176x222 industrial tech aesthetic matching standard Minecraft proportions:
 * - Full-width gradient energy gauge with centered FE indicator
 * - Network status & total drain row
 * - 2-column upgrade bays with embedded slots and clear status
 * - Player inventory with generous breathing room and zero overlap
 */
public class ControllerScreen extends AbstractContainerScreen<ControllerMenu> {
    private static final int SCREEN_WIDTH = 176;
    private static final int SCREEN_HEIGHT = 222;

    public ControllerScreen(ControllerMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, SCREEN_WIDTH, SCREEN_HEIGHT);
        this.titleLabelX = 8;
        this.titleLabelY = 5;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 127;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);

        int x = this.leftPos;
        int y = this.topPos;

        // Dark industrial background panel (176 x 222)
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF26262B);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF4A4A54);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF141416);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 15, 0xFF1E1E22);
        extractor.outline(x + 2, y + 2, imageWidth - 4, 13, 0xFF3E3E44);

        // Energy Bar (horizontal bar at x+8, y+17, width 160, height 12)
        int energyX = x + 8;
        int energyY = y + 17;
        int barWidth = 160;
        int barHeight = 12;

        extractor.fill(energyX, energyY, energyX + barWidth, energyY + barHeight, 0xFF121214);
        extractor.outline(energyX, energyY, barWidth, barHeight, 0xFF3A3A42);

        int stored = menu.getEnergyStored();
        int max = menu.getMaxEnergy();
        int fillWidth = max > 0 ? (int) Math.min(barWidth - 2, Math.max(0, (((long) stored * (barWidth - 2)) / max))) : 0;
        if (fillWidth > 0) {
            extractor.fillGradient(energyX + 1, energyY + 1, energyX + 1 + fillWidth, energyY + barHeight - 1, 0xFFDD3311, 0xFFFFAA00);
        }

        // Status & Drain Bar (at x+8, y+31, width 160, height 14)
        extractor.fill(x + 8, y + 31, x + 168, y + 45, 0xFF18181C);
        extractor.outline(x + 8, y + 31, 160, 14, 0xFF35353C);

        // 6 Upgrade Bays arranged in 2 columns:
        // Left Column (Col 0): cardX = x + 8, width = 78
        // Right Column (Col 1): cardX = x + 90, width = 78
        // Rows: y + 48, y + 72, y + 96 (height 22 each)
        for (int i = 0; i < 6; i++) {
            int col = i < 3 ? 0 : 1;
            int row = i < 3 ? i : (i - 3);

            int cardX = x + (col == 0 ? 8 : 90);
            int cardY = y + 48 + row * 24;
            int cardW = 78;
            int cardH = 22;

            boolean active = menu.isCategoryActive(i);
            boolean hover = mouseX >= cardX && mouseX <= cardX + cardW && mouseY >= cardY && mouseY <= cardY + cardH;

            // Card background & border
            int bg = active ? (hover ? 0xFF2A2A30 : 0xFF202024) : 0xFF17171A;
            int border = active ? 0xFF3E3E48 : 0xFF28282C;
            extractor.fill(cardX, cardY, cardX + cardW, cardY + cardH, bg);
            extractor.outline(cardX, cardY, cardW, cardH, border);

            // Slot frame: slot is at cardX + 2, cardY + 3 (18x18 frame at cardX + 1, cardY + 2)
            int slotFrameX = cardX + 1;
            int slotFrameY = cardY + 2;
            extractor.fill(slotFrameX, slotFrameY, slotFrameX + 18, slotFrameY + 18, 0xFF121214);
            extractor.outline(slotFrameX, slotFrameY, 18, 18, active ? 0xFFFFAA00 : 0xFF323238);

            // If locked and empty, draw small padlock icon
            if (!active && (menu.slots.size() <= i || !menu.getSlot(i).hasItem())) {
                renderLock(extractor, slotFrameX, slotFrameY);
            }
        }

        // Section divider at y = 123
        extractor.fill(x + 8, y + 123, x + 168, y + 124, 0x33FFFFFF);

        // Player Inventory slots (3 rows x 9 cols at startX = 8, startY = 138)
        int startX = x + 8;
        int startY = y + 138;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1A1A1E);
                extractor.outline(px, py, 18, 18, 0xFF35353C);
            }
        }

        // Player Hotbar slots (1 row x 9 cols at y = 196)
        int hotbarY = y + 196;
        for (int col = 0; col < 9; col++) {
            int px = startX + col * 18;
            extractor.fill(px, hotbarY, px + 18, hotbarY + 18, 0xFF1A1A1E);
            extractor.outline(px, hotbarY, 18, 18, 0xFF35353C);
        }
    }

    private void renderLock(GuiGraphicsExtractor extractor, int fx, int fy) {
        int lockColor = 0xFF505058;
        int shackleColor = 0xFF6E6E78;
        // Shackle arch
        extractor.fill(fx + 7, fy + 4, fx + 11, fy + 5, shackleColor);
        extractor.fill(fx + 6, fy + 5, fx + 7, fy + 8, shackleColor);
        extractor.fill(fx + 11, fy + 5, fx + 12, fy + 8, shackleColor);
        // Lock body (8x6)
        extractor.fill(fx + 5, fy + 8, fx + 13, fy + 14, lockColor);
        // Keyhole
        extractor.fill(fx + 8, fy + 10, fx + 10, fy + 12, 0xFF121214);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        // Window Title
        extractor.text(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xFFFFAA00, false);

        // Centered Energy Text
        int stored = menu.getEnergyStored();
        int max = menu.getMaxEnergy();
        String energyText = String.format("%,d / %,d FE", stored, max);
        int textX = (imageWidth - this.font.width(energyText)) / 2;
        extractor.text(this.font, Component.literal(energyText), textX, 19, 0xFFFFFFFF, true);

        // Status & Drain Bar (y = 34)
        if (menu.hasConflict()) {
            extractor.text(this.font, Component.literal("⚠ Ошибка: Конфликт контроллеров"), 12, 34, 0xFFFF3333, false);
        } else {
            boolean active = menu.isNetworkActive();
            String status = active ? "● Активна" : "● Нет FE";
            int statusColor = active ? 0xFF55FF55 : 0xFFFF5555;
            extractor.text(this.font, Component.literal(status), 12, 34, statusColor, false);

            String drainStr = menu.getDrain() + " FE/t";
            int drainW = this.font.width(drainStr);
            extractor.text(this.font, Component.literal(drainStr), 164 - drainW, 34, 0xFFFFAA00, false);
        }

        // 6 Upgrade Bays text:
        // Left Column (cardX = 8): text at X = 23
        // Card 0: Energy Buffer & Drawer Core
        int bonus = menu.getEnergyBonus();
        extractor.text(this.font, Component.literal("⚡ Буфер / Ящик"), 23, 51, 0xFFFFCC33, false);
        String energySub = bonus > 0 ? String.format("+%,d", bonus) : "50k FE";
        extractor.text(this.font, Component.literal(energySub), 23, 60, bonus > 0 ? 0xFFFFAA00 : 0xFF777788, false);

        // Card 1: Import
        boolean impActive = menu.isCategoryActive(1);
        extractor.text(this.font, Component.literal("📥 Импорт"), 23, 75, impActive ? 0xFF70C0E0 : 0xFF666670, false);
        String impSub = impActive ? (menu.getImportCount() + " шт.") : "Не подкл.";
        extractor.text(this.font, Component.literal(impSub), 23, 84, impActive ? 0xFF88AA88 : 0xFF665555, false);

        // Card 2: Export
        boolean expActive = menu.isCategoryActive(2);
        extractor.text(this.font, Component.literal("📤 Экспорт"), 23, 99, expActive ? 0xFFFFAA44 : 0xFF666670, false);
        String expSub = expActive ? (menu.getExportCount() + " шт.") : "Не подкл.";
        extractor.text(this.font, Component.literal(expSub), 23, 108, expActive ? 0xFF88AA88 : 0xFF665555, false);

        // Right Column (cardX = 90): text at X = 105
        // Card 3: Crafters
        boolean crActive = menu.isCategoryActive(3);
        extractor.text(this.font, Component.literal("⚙ Крафтеры"), 105, 51, crActive ? 0xFFC088FF : 0xFF666670, false);
        String crSub = crActive ? (menu.getCrafterCount() + " шт.") : "Не подкл.";
        extractor.text(this.font, Component.literal(crSub), 105, 60, crActive ? 0xFF88AA88 : 0xFF665555, false);

        // Card 4: Interfaces
        boolean ifActive = menu.isCategoryActive(4);
        extractor.text(this.font, Component.literal("🔀 Интерфейс"), 105, 75, ifActive ? 0xFF50D0A0 : 0xFF666670, false);
        String ifSub = ifActive ? (menu.getInterfaceCount() + " шт.") : "Не подкл.";
        extractor.text(this.font, Component.literal(ifSub), 105, 84, ifActive ? 0xFF88AA88 : 0xFF665555, false);

        // Card 5: Transceivers
        boolean trActive = menu.isCategoryActive(5);
        extractor.text(this.font, Component.literal("📡 Связь"), 105, 99, trActive ? 0xFF40D8E0 : 0xFF666670, false);
        int discPct = menu.getTransceiverDiscountPercent();
        String trSub;
        if (!trActive) {
            trSub = "Не подкл.";
        } else if (discPct > 0) {
            trSub = menu.getTransceiverCount() + " шт. -" + discPct + "%";
        } else {
            trSub = menu.getTransceiverCount() + " шт.";
        }
        int subColor = trActive ? (discPct > 0 ? 0xFF55FF55 : 0xFF88AA88) : 0xFF665555;
        extractor.text(this.font, Component.literal(trSub), 105, 108, subColor, false);

        // Player Inventory Title
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        super.extractTooltip(extractor, mouseX, mouseY);

        int relX = mouseX - this.leftPos;
        int relY = mouseY - this.topPos;

        // Energy Bar tooltip (x=8..168, y=17..29)
        if (relX >= 8 && relX <= 168 && relY >= 17 && relY <= 29) {
            List<Component> tooltip = new ArrayList<>();
            tooltip.add(Component.literal("§6⚡ Энергобуфер сети"));
            tooltip.add(Component.literal(String.format("§7• Запас: §f%,d / %,d FE", menu.getEnergyStored(), menu.getMaxEnergy())));
            tooltip.add(Component.literal(String.format("§7• Расход сети: §e%d FE/t", menu.getDrain())));
            extractor.setTooltipForNextFrame(this.font, tooltip, Optional.empty(), mouseX, mouseY);
            return;
        }

        // Cards tooltips
        for (int i = 0; i < 6; i++) {
            int col = i < 3 ? 0 : 1;
            int row = i < 3 ? i : (i - 3);

            int cardX = col == 0 ? 8 : 90;
            int cardY = 48 + row * 24;

            if (relX >= cardX && relX <= cardX + 78 && relY >= cardY && relY <= cardY + 22) {
                List<Component> tooltip = new ArrayList<>();
                boolean active = menu.isCategoryActive(i);
                switch (i) {
                    case 0 -> {
                        tooltip.add(Component.literal("§6⚡ Улучшение энергобуфера"));
                        tooltip.add(Component.literal("§7Увеличивает максимальную ёмкость сети."));
                        int bonus = menu.getEnergyBonus();
                        tooltip.add(Component.literal("§a• Базовая ёмкость: §f50,000 FE"));
                        if (bonus > 0) tooltip.add(Component.literal(String.format("§e• Бонус апгрейда: §f+%,d FE", bonus)));
                    }
                    case 1 -> {
                        tooltip.add(Component.literal("§b📥 Шины импорта"));
                        tooltip.add(Component.literal("§7Ускоряет втягивание предметов из инвентарей."));
                        tooltip.add(Component.literal("§7• Подключено шин: §f" + menu.getImportCount() + " шт."));
                    }
                    case 2 -> {
                        tooltip.add(Component.literal("§6📤 Шины экспорта"));
                        tooltip.add(Component.literal("§7Ускоряет выгрузку предметов в инвентари."));
                        tooltip.add(Component.literal("§7• Подключено шин: §f" + menu.getExportCount() + " шт."));
                    }
                    case 3 -> {
                        tooltip.add(Component.literal("§d⚙ Сборщики / Поставщики"));
                        tooltip.add(Component.literal("§7Увеличивает скорость параллельного автокрафта."));
                        tooltip.add(Component.literal("§7• Подключено крафтеров: §f" + menu.getCrafterCount() + " шт."));
                    }
                    case 4 -> {
                        tooltip.add(Component.literal("§a🔀 Сетевые интерфейсы"));
                        tooltip.add(Component.literal("§7Увеличивает пропускную способность интерфейсов."));
                        tooltip.add(Component.literal("§7• Подключено интерфейсов: §f" + menu.getInterfaceCount() + " шт."));
                    }
                    case 5 -> {
                        tooltip.add(Component.literal("§3📡 Сетевые ретрансляторы"));
                        tooltip.add(Component.literal("§7Снижает энергопотребление беспроводных линий связи."));
                        tooltip.add(Component.literal("§7• Подключено ретрансляторов: §f" + menu.getTransceiverCount() + " шт."));
                        if (menu.getTransceiverDiscountPercent() > 0) {
                            tooltip.add(Component.literal("§a• Скидка на FE: §f-" + menu.getTransceiverDiscountPercent() + "%"));
                        }
                    }
                }
                if (!active) {
                    tooltip.add(Component.literal("§c⚠ Слот заблокирован: нет устройств этого типа в сети"));
                }
                extractor.setTooltipForNextFrame(this.font, tooltip, Optional.empty(), mouseX, mouseY);
                return;
            }
        }
    }
}
