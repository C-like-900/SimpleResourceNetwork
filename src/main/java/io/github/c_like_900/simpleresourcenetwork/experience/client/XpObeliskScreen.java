package io.github.c_like_900.simpleresourcenetwork.experience.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.experience.XpMath;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskMenu;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Alchemical circular XP flask & level-progress ring screen for XpObelisk (Обелиск опыта). */
public final class XpObeliskScreen extends AbstractContainerScreen<XpObeliskMenu> {
    private static final int BACKGROUND = 0xFF252B30;
    private static final int PANEL = 0xFF161C21;
    private static final int BORDER = 0xFF53616B;
    private static final int TEXT = 0xFFE1E8EB;
    private static final int MUTED = 0xFF9DAAB2;
    private static final int XP_BRIGHT = 0xFF84F052;
    private static final int XP_DEEP = 0xFF2D8A38;
    private static final int XP_RING_OFF = 0xFF2A363D;
    private static final int SLOT_SIZE = 18;

    private static final int DIAL_CX = 124;
    private static final int DIAL_CY = 60;
    private static final int FLASK_RADIUS = 22;
    private static final int RING_RADIUS = 29;
    private static final int RING_SEGMENTS = 24;

    private DarkButton magnetButton;

    public XpObeliskScreen(XpObeliskMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, XpObeliskMenu.WIDTH, XpObeliskMenu.HEIGHT);
        inventoryLabelX = XpObeliskMenu.PLAYER_X;
        inventoryLabelY = 132;
    }

    @Override
    protected void init() {
        super.init();
        // Left column: Withdraw (−)
        addButton(10, 35, 64, 15, "−1 ур.", XpObeliskMenu.BUTTON_WITHDRAW_1);
        addButton(10, 52, 64, 15, "−10 ур.", XpObeliskMenu.BUTTON_WITHDRAW_10);
        addButton(10, 69, 64, 15, "До 30 ур.", XpObeliskMenu.BUTTON_WITHDRAW_TO_30);
        addButton(10, 86, 64, 15, "−Всё", XpObeliskMenu.BUTTON_WITHDRAW_ALL);

        // Right column: Deposit (+)
        addButton(174, 37, 64, 17, "+1 ур.", XpObeliskMenu.BUTTON_DEPOSIT_1);
        addButton(174, 57, 64, 17, "+10 ур.", XpObeliskMenu.BUTTON_DEPOSIT_10);
        addButton(174, 77, 64, 17, "+Всё", XpObeliskMenu.BUTTON_DEPOSIT_ALL);

        // Bottom control row: orb magnet (auto bottle converter sits cleanly to the right)
        magnetButton = addButton(10, 110, 122, 16, magnetLabel(), XpObeliskMenu.BUTTON_TOGGLE_MAGNET);
    }

    private DarkButton addButton(int x, int y, int w, int h, String label, int buttonId) {
        return addRenderableWidget(
                DarkButton.builder(Component.literal(label), b -> sendMenuButton(buttonId))
                        .bounds(leftPos + x, topPos + y, w, h)
                        .build());
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (magnetButton != null) {
            magnetButton.setMessage(Component.literal(magnetLabel()));
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        fill(graphics, 0, 0, imageWidth, imageHeight, BACKGROUND);
        graphics.outline(leftPos, topPos, imageWidth, imageHeight, BORDER);
        fill(graphics, 2, 2, imageWidth - 4, 18, PANEL);

        drawXpFlaskAndRing(graphics);

        // Automatic bidirectional bottle conversion slots (left -> right)
        slot(graphics, XpObeliskMenu.INPUT_SLOT_X, XpObeliskMenu.BOTTLE_SLOT_Y, XP_DEEP);
        slot(graphics, XpObeliskMenu.OUTPUT_SLOT_X, XpObeliskMenu.BOTTLE_SLOT_Y, XP_BRIGHT);
        drawConversionArrow(graphics);

        // Player inventory slots
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                slot(
                        graphics,
                        XpObeliskMenu.PLAYER_X + col * SLOT_SIZE,
                        XpObeliskMenu.PLAYER_Y + row * SLOT_SIZE,
                        BORDER);
            }
        }
        for (int col = 0; col < 9; col++) {
            slot(graphics, XpObeliskMenu.PLAYER_X + col * SLOT_SIZE, XpObeliskMenu.HOTBAR_Y, BORDER);
        }
    }

    private void drawConversionArrow(GuiGraphicsExtractor graphics) {
        int ax = XpObeliskMenu.INPUT_SLOT_X + 21;
        int ay = XpObeliskMenu.BOTTLE_SLOT_Y + 7;
        fill(graphics, ax, ay, 20, 2, XP_DEEP);
        fill(graphics, ax + 16, ay - 2, 2, 6, XP_BRIGHT);
        fill(graphics, ax + 18, ay - 1, 2, 4, XP_BRIGHT);
        fill(graphics, ax + 20, ay, 2, 2, XP_BRIGHT);
    }

    private void drawXpFlaskAndRing(GuiGraphicsExtractor graphics) {
        long stored = menu.getStoredXp();
        long capacity = Math.max(1L, menu.getCapacity());
        double fillRatio = Math.clamp((double) stored / capacity, 0.0, 1.0);
        float levelProgress = XpMath.progressInLevel(stored);

        // Circular dark flask filled scanline-by-scanline so liquid conforms cleanly to the glass sphere.
        int liquidTopDy = FLASK_RADIUS - (int) Math.round(fillRatio * (FLASK_RADIUS * 2));
        for (int dy = -FLASK_RADIUS; dy <= FLASK_RADIUS; dy++) {
            int halfW = (int) Math.round(Math.sqrt(FLASK_RADIUS * FLASK_RADIUS - dy * dy));
            int y = topPos + DIAL_CY + dy;
            int x0 = leftPos + DIAL_CX - halfW;
            int x1 = leftPos + DIAL_CX + halfW;
            graphics.fill(x0, y, x1, y + 1, PANEL);
            if (fillRatio > 0.0 && dy >= liquidTopDy) {
                int color = dy == liquidTopDy ? XP_BRIGHT : blendXpColor(dy, liquidTopDy);
                graphics.fill(x0, y, x1, y + 1, color);
            }
        }

        // Subtle glass specular arc on top-left of sphere
        graphics.fill(
                leftPos + DIAL_CX - 14,
                topPos + DIAL_CY - 14,
                leftPos + DIAL_CX - 11,
                topPos + DIAL_CY - 6,
                0x33FFFFFF);

        // Outer 24-segment circular level progress ring
        int litSegments = (int) Math.round(levelProgress * RING_SEGMENTS);
        for (int i = 0; i < RING_SEGMENTS; i++) {
            double angle = -Math.PI / 2.0 + (2.0 * Math.PI * i) / RING_SEGMENTS;
            int px = leftPos + DIAL_CX + (int) Math.round(Math.cos(angle) * RING_RADIUS);
            int py = topPos + DIAL_CY + (int) Math.round(Math.sin(angle) * RING_RADIUS);
            int color = i < litSegments ? XP_BRIGHT : XP_RING_OFF;
            graphics.fill(px - 1, py - 1, px + 2, py + 2, color);
        }
    }

    private static int blendXpColor(int dy, int liquidTopDy) {
        double depth = Math.clamp((dy - liquidTopDy) / (double) (FLASK_RADIUS * 2), 0.0, 1.0);
        int r = (int) Math.round(0x84 * (1.0 - depth) + 0x24 * depth);
        int g = (int) Math.round(0xE8 * (1.0 - depth) + 0x7A * depth);
        int b = (int) Math.round(0x52 * (1.0 - depth) + 0x30 * depth);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, title, 10, 7, TEXT, false);
        graphics.text(font, "Забрать", 22, 24, MUTED, false);
        graphics.text(font, "Внести", 188, 25, MUTED, false);

        long stored = menu.getStoredXp();
        long capacity = Math.max(1L, menu.getCapacity());
        int storedLevels = XpMath.levelForXp(stored);
        String lvlText = storedLevels + " ур.";
        graphics.text(font, lvlText, DIAL_CX - font.width(lvlText) / 2, DIAL_CY - 4, 0xFFFFFFFF, true);

        String xpLine = compactXp(stored) + " / " + compactXp(capacity) + " XP";
        graphics.text(font, xpLine, DIAL_CX - font.width(xpLine) / 2, 95, MUTED, false);

        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, MUTED, false);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int dx = mouseX - (leftPos + DIAL_CX);
        int dy = mouseY - (topPos + DIAL_CY);
        if (dx * dx + dy * dy <= (RING_RADIUS + 4) * (RING_RADIUS + 4)) {
            long stored = menu.getStoredXp();
            long capacity = menu.getCapacity();
            int levels = XpMath.levelForXp(stored);
            graphics.setTooltipForNextFrame(
                    font,
                    List.of(
                            Component.literal("Накопленный опыт").withStyle(ChatFormatting.WHITE),
                            Component.literal(
                                            String.format(
                                                    Locale.ROOT, "%d ур. (%,d / %,d XP)", levels, stored, capacity))
                                    .withStyle(ChatFormatting.GREEN),
                            Component.literal("Кольцо вокруг колбы — прогресс до следующего уровня")
                                    .withStyle(ChatFormatting.GRAY)),
                    Optional.empty(),
                    mouseX,
                    mouseY);
            return;
        }
        int arrowLeft = leftPos + XpObeliskMenu.INPUT_SLOT_X + 18;
        int arrowRight = leftPos + XpObeliskMenu.OUTPUT_SLOT_X - 2;
        int arrowTop = topPos + XpObeliskMenu.BOTTLE_SLOT_Y;
        if (mouseX >= arrowLeft && mouseX <= arrowRight && mouseY >= arrowTop && mouseY <= arrowTop + 16) {
            graphics.setTooltipForNextFrame(
                    font,
                    List.of(
                            Component.literal("Автоконвертация бутылочек").withStyle(ChatFormatting.WHITE),
                            Component.literal("Пузырёк опыта → опыт + пустая бутылочка")
                                    .withStyle(ChatFormatting.GREEN),
                            Component.literal("Пустая бутылочка → пузырёк опыта").withStyle(ChatFormatting.AQUA)),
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

    private String magnetLabel() {
        int size = menu.getCollectRadius();
        String area = size + "×" + size;
        return menu.isMagnetEnabled() ? "Магнит: ВКЛ (" + area + ")" : "Магнит: ВЫКЛ (" + area + ")";
    }

    private static String compactXp(long value) {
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
