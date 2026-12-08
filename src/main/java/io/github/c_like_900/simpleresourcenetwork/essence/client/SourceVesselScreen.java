package io.github.c_like_900.simpleresourcenetwork.essence.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.essence.SourceVesselBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.essence.SourceVesselMenu;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Runic astrolabe-flask GUI for SourceVessel (Сосуд истока). */
public final class SourceVesselScreen extends AbstractContainerScreen<SourceVesselMenu> {
    private static final int BACKGROUND = 0xFF252B30;
    private static final int PANEL = 0xFF161C21;
    private static final int BORDER = 0xFF53616B;
    private static final int TEXT = 0xFFE1E8EB;
    private static final int MUTED = 0xFF9DAAB2;
    private static final int SOURCE_BRIGHT = 0xFFD07EFF;
    private static final int SOURCE_DEEP = 0xFF6B2BA8;
    private static final int RUNE_GOLD = 0xFFE6BD66;
    private static final int RUNE_OFF = 0xFF39414C;
    private static final int SLOT_SIZE = 18;

    private static final int FLASK_X = 18;
    private static final int FLASK_Y = 30;
    private static final int FLASK_W = 64;
    private static final int FLASK_H = 74;

    private DarkButton modeButton;

    public SourceVesselScreen(SourceVesselMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, SourceVesselMenu.WIDTH, SourceVesselMenu.HEIGHT);
        inventoryLabelX = SourceVesselMenu.PLAYER_X;
        inventoryLabelY = 117;
    }

    @Override
    protected void init() {
        super.init();
        modeButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(modeLabel()),
                                        b -> sendMenuButton(SourceVesselMenu.BUTTON_CYCLE_MODE))
                                .bounds(leftPos + 122, topPos + 85, 114, 18)
                                .build());
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (modeButton != null) {
            modeButton.setMessage(Component.literal(modeLabel()));
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        fill(graphics, 0, 0, imageWidth, imageHeight, BACKGROUND);
        graphics.outline(leftPos, topPos, imageWidth, imageHeight, BORDER);
        fill(graphics, 2, 2, imageWidth - 4, 18, PANEL);

        drawRunicFlask(graphics);

        // Telemetry panel
        fill(graphics, 94, 26, 142, 52, PANEL);
        graphics.outline(leftPos + 94, topPos + 26, 142, 52, 0xFF4A3B63);

        // Amethyst catalyst slot
        slot(graphics, SourceVesselMenu.CATALYST_X, SourceVesselMenu.CATALYST_Y, SOURCE_BRIGHT);

        // Player inventory slots
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                slot(
                        graphics,
                        SourceVesselMenu.PLAYER_X + col * SLOT_SIZE,
                        SourceVesselMenu.PLAYER_Y + row * SLOT_SIZE,
                        BORDER);
            }
        }
        for (int col = 0; col < 9; col++) {
            slot(graphics, SourceVesselMenu.PLAYER_X + col * SLOT_SIZE, SourceVesselMenu.HOTBAR_Y, BORDER);
        }

        fill(graphics, 8, 208, imageWidth - 16, 14, PANEL);
    }

    private void drawRunicFlask(GuiGraphicsExtractor graphics) {
        // Golden neck & astrolabe cap
        fill(graphics, FLASK_X + 18, FLASK_Y - 5, FLASK_W - 36, 5, RUNE_GOLD);
        graphics.outline(leftPos + FLASK_X + 18, topPos + FLASK_Y - 5, FLASK_W - 36, 5, 0xFF7B6334);

        // Chamber body
        fill(graphics, FLASK_X, FLASK_Y, FLASK_W, FLASK_H, 0xFF130E1C);
        graphics.outline(leftPos + FLASK_X, topPos + FLASK_Y, FLASK_W, FLASK_H, RUNE_GOLD);

        long stored = menu.getStoredSource();
        long capacity = Math.max(1L, menu.getCapacity());
        double ratio = Math.clamp((double) stored / capacity, 0.0, 1.0);
        int innerX = FLASK_X + 4;
        int innerW = FLASK_W - 8;
        int innerH = FLASK_H - 8;
        int fillH = ratio > 0.0 ? Math.max(2, (int) Math.round(innerH * ratio)) : 0;

        if (fillH > 0) {
            int topY = FLASK_Y + 4 + (innerH - fillH);
            graphics.fillGradient(
                    leftPos + innerX,
                    topPos + topY,
                    leftPos + innerX + innerW,
                    topPos + FLASK_Y + 4 + innerH,
                    SOURCE_BRIGHT,
                    SOURCE_DEEP);
            // Animated shimmer wave across liquid surface
            double phase = (System.currentTimeMillis() % 2400L) / 2400.0 * Math.TAU;
            for (int px = 0; px < innerW; px += 4) {
                int waveOffset = (int) Math.round(Math.sin(phase + px * 0.25));
                fill(graphics, innerX + px, Math.max(FLASK_Y + 4, topY + waveOffset), 3, 1, 0x88FFE6FF);
            }
        }

        // Five golden runic tier indicators along the bottom rim reflecting controller capacity level (0..5)
        int tier = menu.getUpgradeLevel();
        for (int i = 0; i < 5; i++) {
            int rx = FLASK_X + 7 + i * 11;
            int ry = FLASK_Y + FLASK_H + 3;
            int color = i < tier ? RUNE_GOLD : RUNE_OFF;
            fill(graphics, rx, ry, 7, 3, color);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, title, 10, 7, TEXT, false);

        long stored = menu.getStoredSource();
        long capacity = Math.max(1L, menu.getCapacity());
        double jars = stored / (double) SourceVesselBlockEntity.SOURCE_PER_JAR;
        graphics.text(font, compactSource(stored) + " / " + compactSource(capacity), 100, 31, TEXT, false);
        graphics.text(
                font,
                String.format(Locale.ROOT, "%.1f банок · %s", jars, rateLabel(menu.getNetRate())),
                100,
                43,
                SOURCE_BRIGHT,
                false);
        graphics.text(font, "Радиус: " + menu.getCollectRadius() + " бл.", 100, 55, MUTED, false);
        String bridgeText = menu.isArsLoaded() ? "Ars Nouveau: подключено" : "Ars Nouveau: автономно";
        graphics.text(font, bridgeText, 100, 66, menu.isArsLoaded() ? 0xFF7CE8A8 : RUNE_GOLD, false);

        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, MUTED, false);
        String footer =
                menu.hasActiveNetwork()
                        ? "Сеть: ёмкость и радиус контроллера активны"
                        : "Автономно: 50k истока (5 банок)";
        graphics.text(font, footer, 12, 211, menu.hasActiveNetwork() ? SOURCE_BRIGHT : MUTED, false);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (mouseX >= leftPos + FLASK_X
                && mouseX < leftPos + FLASK_X + FLASK_W
                && mouseY >= topPos + FLASK_Y
                && mouseY < topPos + FLASK_Y + FLASK_H) {
            graphics.setTooltipForNextFrame(
                    font,
                    List.of(
                            Component.literal("Запас истока").withStyle(ChatFormatting.WHITE),
                            Component.literal(
                                            String.format(
                                                    Locale.ROOT,
                                                    "%,d / %,d ед. (%.2f банок)",
                                                    menu.getStoredSource(),
                                                    menu.getCapacity(),
                                                    menu.getStoredSource()
                                                            / (double) SourceVesselBlockEntity.SOURCE_PER_JAR))
                                    .withStyle(ChatFormatting.LIGHT_PURPLE),
                            Component.literal("В слот аметиста можно положить осколок (+100) или блок (+400)")
                                    .withStyle(ChatFormatting.GRAY)),
                    Optional.empty(),
                    mouseX,
                    mouseY);
            return;
        }
        super.extractTooltip(graphics, mouseX, mouseY);
    }

    private void sendMenuButton(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    private String modeLabel() {
        return "Режим: " + menu.getMode().label();
    }

    private static String rateLabel(long perTick) {
        long perSec = perTick * 20L;
        if (perSec > 0L) {
            return "+" + compactSource(perSec) + "/с";
        }
        if (perSec < 0L) {
            return "−" + compactSource(-perSec) + "/с";
        }
        return "0/с";
    }

    private static String compactSource(long value) {
        if (value >= 1_000_000L) {
            return String.format(Locale.ROOT, "%.1fM", value / 1_000_000.0);
        }
        if (value >= 1_000L) {
            return String.format(Locale.ROOT, "%.1fk", value / 1_000.0);
        }
        return Long.toString(value);
    }

    private void slot(GuiGraphicsExtractor graphics, int x, int y, int border) {
        graphics.outline(leftPos + x - 1, topPos + y - 1, SLOT_SIZE, SLOT_SIZE, border);
        fill(graphics, x, y, 16, 16, PANEL);
    }

    private void fill(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        graphics.fill(leftPos + x, topPos + y, leftPos + x + width, topPos + y + height, color);
    }
}
