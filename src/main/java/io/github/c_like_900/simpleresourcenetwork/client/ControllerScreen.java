package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Screen for the Network Controller.
 * Displays network status, energy buffer, and global upgrade slots.
 */
public class ControllerScreen extends AbstractContainerScreen<ControllerMenu> {

    public ControllerScreen(ControllerMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 176);
        this.inventoryLabelY = 82;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        int x = this.leftPos;
        int y = this.topPos;

        // Dark industrial background panel
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2B2B2B);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF554422);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF181818);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 16, 0xFF3D3525);

        // Energy Bar (horizontal bar at x+10, y+22, width 156, height 12)
        int energyX = x + 10;
        int energyY = y + 22;
        int barWidth = 156;
        int barHeight = 12;

        extractor.fill(energyX, energyY, energyX + barWidth, energyY + barHeight, 0xFF111111);
        extractor.outline(energyX, energyY, barWidth, barHeight, 0xFF666666);

        int stored = menu.getEnergyStored();
        int max = menu.getMaxEnergy();
        int fillWidth = max > 0 ? (int) (((long) stored * (barWidth - 2)) / max) : 0;
        if (fillWidth > 0) {
            extractor.fillGradient(energyX + 1, energyY + 1, energyX + 1 + fillWidth, energyY + barHeight - 1, 0xFFDD3311, 0xFFFFAA00);
        }

        // Dedicated Upgrade slots backdrop (4 slots: 0=Import, 1=Export, 2=Storage, 3=Energy)
        int[] slotXPositions = {19, 59, 99, 139};
        for (int i = 0; i < 4; i++) {
            int slotX = x + slotXPositions[i];
            int slotY = y + 61;
            extractor.fill(slotX, slotY, slotX + 18, slotY + 18, 0xFF1E1E1E);
            extractor.outline(slotX, slotY, 18, 18, 0xFF886622);
        }

        // Player Inventory slots backdrop
        int startX = x + 7;
        int startY = y + 93;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E1E);
                extractor.outline(px, py, 18, 18, 0xFF444444);
            }
        }

        // Hotbar slots backdrop
        int hotbarY = startY + 58;
        for (int col = 0; col < 9; col++) {
            int px = startX + col * 18;
            extractor.fill(px, hotbarY, px + 18, hotbarY + 18, 0xFF1E1E1E);
            extractor.outline(px, hotbarY, 18, 18, 0xFF555555);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        extractor.text(this.font, this.title, 8, 5, 0xFFE0C060, false);

        int stored = menu.getEnergyStored();
        int max = menu.getMaxEnergy();
        String energyText = String.format("%,d / %,d FE", stored, max);
        int textX = (imageWidth - this.font.width(energyText)) / 2;
        extractor.text(this.font, Component.literal(energyText), textX, 24, 0xFFFFFFFF, true);

        if (menu.hasConflict()) {
            extractor.text(this.font, Component.literal("ОШИБКА: Конфликт контроллеров!"), 8, 38, 0xFFFF3333, true);
        } else {
            boolean active = menu.isNetworkActive();
            String statusStr = active ? "Сеть: Активна" : "Сеть: Нет энергии";
            int statusColor = active ? 0xFF55FF55 : 0xFFFF5555;
            extractor.text(this.font, Component.literal(statusStr), 8, 38, statusColor, false);

            int discount = menu.getEnergyDiscount();
            int drain = menu.getDrain();
            String drainStr = discount > 0 ? (drain + " FE/t (-" + discount + "%)") : (drain + " FE/t");
            extractor.text(this.font, Component.literal(drainStr), imageWidth - 8 - this.font.width(drainStr), 38, 0xFFAAAAAA, false);
        }

        // Dedicated slot labels centered above each slot
        int[] slotCenters = {19 + 9, 59 + 9, 99 + 9, 139 + 9};
        Component[] labels = {
            Component.literal("Импорт"),
            Component.literal("Экспорт"),
            Component.literal("Хран."),
            Component.literal("Энерг.")
        };
        int[] labelColors = {0xFF70C0E0, 0xFFFFAA44, 0xFFFFDD66, 0xFF88FF88};

        for (int i = 0; i < 4; i++) {
            Component lbl = labels[i];
            int lx = slotCenters[i] - (this.font.width(lbl) / 2);
            extractor.text(this.font, lbl, lx, 50, labelColors[i], false);
        }

        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
