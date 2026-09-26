package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.menu.WirelessTransceiverMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Screen for Wireless &amp; Dimensional Network Transceivers.
 * 176px wide dark UI displaying link status, coordinates, distance, energy consumption, and target dimension.
 */
public class WirelessTransceiverScreen extends AbstractContainerScreen<WirelessTransceiverMenu> {

    public WirelessTransceiverScreen(WirelessTransceiverMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 176);
        this.titleLabelX = 8;
        this.titleLabelY = 5;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 80;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        int x = this.leftPos;
        int y = this.topPos;

        // Dark industrial background panel (176 x 176)
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF18181A);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 15, 0xFF202024);
        extractor.outline(x + 2, y + 2, imageWidth - 4, 13, 0xFF3E3E44);

        // Info box backdrop (width = 162, height = 60 from x + 7, y + 17 to y + 77)
        extractor.fill(x + 7, y + 17, x + 169, y + 77, 0xFF18181C);
        extractor.outline(x + 7, y + 17, 162, 60, 0xFF35353C);

        // Player Inventory backdrop (starts at y = 90)
        int startX = x + 7;
        int startY = y + 90;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
                extractor.outline(px, py, 18, 18, 0xFF35353C);
            }
        }

        // Hotbar backdrop (at y = 148)
        int hotbarY = y + 148;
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
        BlockPos targetPos = menu.getTargetPos();
        ResourceKey<Level> targetDim = menu.getTargetDim();

        // Line 1: Connection status (y = 21)
        Component countText;
        int countColor;
        if (count == 0) {
            countText = Component.literal("● Нет связи");
            countColor = 0xFF888888;
        } else {
            countText = Component.literal("● Связь установлена (1/1)");
            countColor = 0xFF55FF55;
        }
        extractor.text(this.font, countText, 11, 21, countColor, false);

        // Line 2: Status (y = 32)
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
        extractor.text(this.font, statusText, 11, 32, statusColor, false);

        // Line 3: Linked block coordinates (y = 43)
        if (count > 0 && targetPos != null) {
            String fullCoords = String.format("Координаты: X: %d, Y: %d, Z: %d", targetPos.getX(), targetPos.getY(), targetPos.getZ());
            String coordLine = this.font.width(fullCoords) <= 152
                    ? fullCoords
                    : String.format("Координаты: %d, %d, %d", targetPos.getX(), targetPos.getY(), targetPos.getZ());
            extractor.text(this.font, Component.literal(coordLine), 11, 43, 0xFFE0E0E0, false);
        } else {
            extractor.text(this.font, Component.literal("Координаты: Не привязано"), 11, 43, 0xFF777788, false);
        }

        // Line 4: Dimension or Distance information (y = 54)
        Level currentLevel = minecraft != null ? minecraft.level : null;
        ResourceKey<Level> currentDim = currentLevel != null ? currentLevel.dimension() : Level.OVERWORLD;
        BlockPos currentPos = menu.getBlockEntity() != null ? menu.getBlockEntity().getBlockPos() : null;

        if (count > 0 && targetPos != null) {
            if (targetDim != null && !targetDim.equals(currentDim)) {
                String dimName = NetworkLinkerRenderer.getDimensionName(targetDim);
                int dimColor = NetworkLinkerRenderer.getDimensionColor(targetDim);
                extractor.text(this.font, Component.literal("Мир связи: " + dimName), 11, 54, dimColor, false);
            } else if (currentPos != null) {
                int dist = (int) Math.round(Math.sqrt(currentPos.distSqr(targetPos)));
                String distStr = dist > 16
                        ? ("Дистанция: " + dist + " бл. (Вектор)")
                        : ("Дистанция: " + dist + " бл.");
                extractor.text(this.font, Component.literal(distStr), 11, 54, 0xFF88CCEE, false);
            } else {
                extractor.text(this.font, Component.literal("Дистанция: В сети"), 11, 54, 0xFF88CCEE, false);
            }
        } else {
            extractor.text(this.font, Component.literal("Линковка: Сетевой связыватель"), 11, 54, 0xFF777788, false);
        }

        // Line 5: Total energy drain (y = 65)
        String drainStr = count > 0 ? (drain + " FE/t") : "0 FE/t";
        extractor.text(this.font, Component.literal("Расход энергии: " + drainStr), 11, 65, 0xFF88CCEE, false);

        // Player Inventory Title (y = 80)
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        super.extractTooltip(extractor, mouseX, mouseY);

        int count = menu.getConnectionCount();
        BlockPos targetPos = menu.getTargetPos();
        ResourceKey<Level> targetDim = menu.getTargetDim();

        int relX = mouseX - this.leftPos;
        int relY = mouseY - this.topPos;

        // Hover over coordinates row inside info box (y roughly 40..51)
        if (relX >= 7 && relX <= 169 && relY >= 40 && relY <= 52) {
            List<Component> tooltip = new ArrayList<>();
            if (count > 0 && targetPos != null) {
                tooltip.add(Component.literal("§6Связанный блок:"));
                tooltip.add(Component.literal(String.format("§7• X: §f%d", targetPos.getX())));
                tooltip.add(Component.literal(String.format("§7• Y: §f%d", targetPos.getY())));
                tooltip.add(Component.literal(String.format("§7• Z: §f%d", targetPos.getZ())));
                if (targetDim != null) {
                    tooltip.add(Component.literal("§7• Мир: §b" + NetworkLinkerRenderer.getDimensionName(targetDim)));
                }
                BlockPos currentPos = menu.getBlockEntity() != null ? menu.getBlockEntity().getBlockPos() : null;
                if (currentPos != null && (targetDim == null || (minecraft != null && minecraft.level != null && targetDim.equals(minecraft.level.dimension())))) {
                    int dist = (int) Math.round(Math.sqrt(currentPos.distSqr(targetPos)));
                    tooltip.add(Component.literal("§7• Расстояние: §e" + dist + " бл."));
                }
            } else {
                tooltip.add(Component.literal("§cСвязь не установлена"));
                tooltip.add(Component.literal("§7Используйте §bСетевой связыватель§7, чтобы соединить"));
                tooltip.add(Component.literal("§7этот ретранслятор с другим."));
            }
            extractor.setTooltipForNextFrame(this.font, tooltip, Optional.empty(), mouseX, mouseY);
        }
    }
}
