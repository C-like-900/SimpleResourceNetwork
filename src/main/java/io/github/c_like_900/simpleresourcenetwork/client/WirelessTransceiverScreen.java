package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.menu.WirelessTransceiverMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Screen for Wireless & Dimensional Network Transceivers.
 * 176px wide dark UI displaying link status, distance, energy consumption, and target coordinates.
 */
public class WirelessTransceiverScreen extends AbstractContainerScreen<WirelessTransceiverMenu> {

    public WirelessTransceiverScreen(WirelessTransceiverMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 166);
        this.titleLabelX = 8;
        this.titleLabelY = 5;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 73;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        int x = this.leftPos;
        int y = this.topPos;

        // Dark industrial background panel
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF18181A);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 15, 0xFF202024);
        extractor.outline(x + 2, y + 2, imageWidth - 4, 13, 0xFF3E3E44);

        // Info box backdrop (width = 162, height = 50 from x + 7, y + 18)
        extractor.fill(x + 7, y + 18, x + 169, y + 68, 0xFF18181C);
        extractor.outline(x + 7, y + 18, 162, 50, 0xFF35353C);

        // Player Inventory backdrop (starts at y = 83)
        int startX = x + 7;
        int startY = y + 83;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
                extractor.outline(px, py, 18, 18, 0xFF35353C);
            }
        }

        // Hotbar backdrop (at y = 141)
        int hotbarY = y + 141;
        for (int col = 0; col < 9; col++) {
            int px = startX + col * 18;
            extractor.fill(px, hotbarY, px + 18, hotbarY + 18, 0xFF1E1E22);
            extractor.outline(px, hotbarY, 18, 18, 0xFF35353C);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        extractor.text(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xFFFFAA00, false);

        int count = menu.getConnectionCount();
        int max = menu.getMaxConnections();
        int status = menu.getStatus();
        int drain = menu.getDrain();

        // Line 1: Connection status
        Component countText;
        int countColor;
        if (count == 0) {
            countText = Component.literal("● Нет связи");
            countColor = 0xFF888888;
        } else {
            countText = Component.literal("● Связь установлена (1/1)");
            countColor = 0xFF55FF55;
        }
        extractor.text(this.font, countText, 11, 23, countColor, false);

        // Line 2: Status
        Component statusText = switch (status) {
            case 1 -> Component.literal("Статус: Активен");
            case 2 -> Component.literal("Статус: Межмирная связь");
            case 3 -> Component.literal("Статус: Вне радиуса (16 бл.)");
            case 4 -> Component.literal("Статус: Выгружен / не найден");
            default -> Component.literal("Статус: Ожидание подключения");
        };
        int statusColor = switch (status) {
            case 1 -> 0xFF88FFAA;
            case 2 -> 0xFFFFAA00;
            case 3, 4 -> 0xFFFF6666;
            default -> 0xFFAAAAAA;
        };
        extractor.text(this.font, statusText, 11, 34, statusColor, false);

        // Line 3: Total energy drain
        String drainStr = count > 0 ? (drain + " FE/t") : "0 FE/t";
        extractor.text(this.font, Component.literal("Расход энергии: " + drainStr), 11, 45, 0xFF88CCEE, false);

        // Line 4: Dimension or Distance information
        WirelessTransceiverBlockEntity be = menu.getBlockEntity();
        boolean hasCustomLine4 = false;
        if (be != null && !be.getTargets().isEmpty() && be.getLevel() != null) {
            WirelessTransceiverBlockEntity.TargetLink firstTarget = be.getTargets().get(0);
            if (!firstTarget.dimension().equals(be.getLevel().dimension())) {
                String dimName = NetworkLinkerRenderer.getDimensionName(firstTarget.dimension());
                int dimColor = NetworkLinkerRenderer.getDimensionColor(firstTarget.dimension());
                extractor.text(this.font, Component.literal("Мир связи: " + dimName), 11, 56, dimColor, false);
                hasCustomLine4 = true;
            } else {
                int dist = (int) Math.round(Math.sqrt(be.getBlockPos().distSqr(firstTarget.pos())));
                String distStr = dist > 16
                        ? ("Дистанция: " + dist + " бл. (Вектор)")
                        : ("Дистанция: " + dist + " бл.");
                extractor.text(this.font, Component.literal(distStr), 11, 56, 0xFF88CCEE, false);
                hasCustomLine4 = true;
            }
        }
        if (!hasCustomLine4) {
            extractor.text(this.font, Component.literal("Линковка: Сетевой связыватель"), 11, 56, 0xFF777788, false);
        }

        // Player Inventory Title
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
