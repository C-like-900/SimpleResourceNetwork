package io.github.c_like_900.simpleresourcenetwork.anchor.client;

import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorStatus;
import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorToggleOverlayPayload;
import io.github.c_like_900.simpleresourcenetwork.anchor.NetworkAnchorMenu;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.text.NumberFormat;
import java.util.Locale;

/** Industrial telemetry screen for the Network Anchor showing status, loaded chunks, drain, and overlay toggle. */
public final class NetworkAnchorScreen extends AbstractContainerScreen<NetworkAnchorMenu> {
    private static final int SCREEN_SHADE_TOP = 0xC0101010;
    private static final int SCREEN_SHADE_BOTTOM = 0xD0101010;
    private static final int WINDOW_BACKGROUND = 0xFF25272E;
    private static final int WINDOW_BORDER = 0xFF535B67;
    private static final int HEADER_BACKGROUND = 0xFF181C23;
    private static final int CARD_BACKGROUND = 0xFF191E26;
    private static final int CARD_BORDER = 0xFF414C5B;
    private static final int HEADING_COLOR = 0xFFE9C880;
    private static final int TEXT_COLOR = 0xFFE2EAF1;
    private static final int MUTED_COLOR = 0xFF9AAAB8;
    private static final int CYAN_ACCENT = 0xFF38C8FF;
    private static final int ENERGY_ACCENT = 0xFFD4AE64;
    private static final int DISCOUNT_COLOR = 0xFF8DD9AF;
    private static final int CAP_WARNING_COLOR = 0xFFFFB74D;

    private static final int CARD_X = 8;
    private static final int CARD_WIDTH = 240;
    private static final int STATUS_CARD_Y = 24;
    private static final int STATUS_CARD_HEIGHT = 28;
    private static final int CHUNKS_CARD_Y = 56;
    private static final int CHUNKS_CARD_HEIGHT = 46;
    private static final int ENERGY_CARD_Y = 106;
    private static final int ENERGY_CARD_HEIGHT = 44;
    private static final int BUTTON_Y = 156;
    private static final int BUTTON_HEIGHT = 22;

    private final NumberFormat numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag("ru-RU"));
    private DarkButton overlayToggleButton;

    public NetworkAnchorScreen(NetworkAnchorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, NetworkAnchorMenu.WIDTH, NetworkAnchorMenu.HEIGHT);
    }

    @Override
    protected void init() {
        super.init();
        overlayToggleButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        overlayButtonLabel(),
                                        ignored ->
                                                ClientPacketDistributor.sendToServer(
                                                        new AnchorToggleOverlayPayload(
                                                                menu.containerId, menu.getAnchorPos())))
                                .bounds(leftPos + CARD_X, topPos + BUTTON_Y, CARD_WIDTH, BUTTON_HEIGHT)
                                .build());
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (overlayToggleButton != null) {
            overlayToggleButton.setMessage(overlayButtonLabel());
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, SCREEN_SHADE_TOP, SCREEN_SHADE_BOTTOM);
        fill(graphics, 0, 0, imageWidth, imageHeight, WINDOW_BACKGROUND);
        outline(graphics, 0, 0, imageWidth, imageHeight, WINDOW_BORDER);
        fill(graphics, 2, 2, imageWidth - 4, 16, HEADER_BACKGROUND);

        AnchorStatus status = menu.getStatus();
        drawCard(graphics, STATUS_CARD_Y, STATUS_CARD_HEIGHT, status.color());
        drawCard(graphics, CHUNKS_CARD_Y, CHUNKS_CARD_HEIGHT, CYAN_ACCENT);
        drawCard(graphics, ENERGY_CARD_Y, ENERGY_CARD_HEIGHT, ENERGY_ACCENT);

        // Colored indicator dot inside the status card.
        fill(graphics, 16, STATUS_CARD_Y + 15, 6, 6, status.color());

        // Glowing cyan outer frame around the toggle button when chunk highlighting is enabled.
        if (menu.isOverlayEnabled()) {
            outline(graphics, CARD_X - 1, BUTTON_Y - 1, CARD_WIDTH + 2, BUTTON_HEIGHT + 2, CYAN_ACCENT);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, title, 8, 6, HEADING_COLOR, false);

        // Status card.
        AnchorStatus status = menu.getStatus();
        graphics.text(font, "Статус", 16, STATUS_CARD_Y + 4, MUTED_COLOR, false);
        graphics.text(font, truncate(status.label(), CARD_WIDTH - 32), 26, STATUS_CARD_Y + 14, status.color(), false);

        // Loaded chunks card.
        int loadedTotal = menu.getLoadedChunksTotal();
        int networkTotal = menu.getNetworkChunksTotal();
        int maxChunks = menu.getMaxChunks();
        int inDim = menu.getLoadedChunksInDim();
        int otherDims = menu.getLoadedChunksOtherDims();
        boolean capped = maxChunks > 0 && networkTotal > maxChunks;

        String chunksHeader =
                capped
                        ? "Прогружено чанков: " + numbers.format(loadedTotal) + " / " + numbers.format(maxChunks)
                        : "Прогружено чанков: " + numbers.format(loadedTotal);
        graphics.text(font, truncate(chunksHeader, CARD_WIDTH - 20), 16, CHUNKS_CARD_Y + 5, TEXT_COLOR, false);

        String inDimLine = "В этом измерении: " + numbers.format(inDim);
        graphics.text(font, inDimLine, 16, CHUNKS_CARD_Y + 18, MUTED_COLOR, false);

        if (otherDims > 0) {
            String otherLine = "В других измерениях: " + numbers.format(otherDims);
            if (capped) {
                otherLine += " (в сети: " + numbers.format(networkTotal) + ")";
            }
            graphics.text(
                    font,
                    truncate(otherLine, CARD_WIDTH - 20),
                    16,
                    CHUNKS_CARD_Y + 31,
                    capped ? CAP_WARNING_COLOR : MUTED_COLOR,
                    false);
        } else if (capped) {
            String capLine =
                    "Всего в сети: " + numbers.format(networkTotal) + " (лимит " + numbers.format(maxChunks) + ")";
            graphics.text(font, truncate(capLine, CARD_WIDTH - 20), 16, CHUNKS_CARD_Y + 31, CAP_WARNING_COLOR, false);
        } else if (maxChunks > 0) {
            String limitLine = "Лимит якоря: " + numbers.format(maxChunks) + " чанков";
            graphics.text(font, limitLine, 16, CHUNKS_CARD_Y + 31, MUTED_COLOR, false);
        }

        // Energy consumption card.
        int rawDrain = menu.getAnchorRawDrain();
        int effectiveDrain = menu.getAnchorEffectiveDrain();
        int networkTotalDrain = menu.getNetworkTotalDrain();

        String anchorDrainLine = "Потребление якоря: " + numbers.format(rawDrain) + " FE/t";
        graphics.text(font, truncate(anchorDrainLine, CARD_WIDTH - 20), 16, ENERGY_CARD_Y + 5, TEXT_COLOR, false);

        if (effectiveDrain != rawDrain) {
            String discountLine = "С учётом скидки: " + numbers.format(effectiveDrain) + " FE/t";
            graphics.text(font, truncate(discountLine, CARD_WIDTH - 20), 16, ENERGY_CARD_Y + 18, DISCOUNT_COLOR, false);
        } else {
            String scalingHint = "Расход зависит от числа чанков (" + numbers.format(loadedTotal) + ")";
            graphics.text(font, truncate(scalingHint, CARD_WIDTH - 20), 16, ENERGY_CARD_Y + 18, MUTED_COLOR, false);
        }

        String totalDrainLine = "Общий расход сети: " + numbers.format(networkTotalDrain) + " FE/t";
        graphics.text(font, truncate(totalDrainLine, CARD_WIDTH - 20), 16, ENERGY_CARD_Y + 31, MUTED_COLOR, false);
    }

    private Component overlayButtonLabel() {
        return Component.literal(menu.isOverlayEnabled() ? "Подсветка чанков: ВКЛ" : "Подсветка чанков: ВЫКЛ");
    }

    private void drawCard(GuiGraphicsExtractor graphics, int y, int height, int accentColor) {
        fill(graphics, CARD_X, y, CARD_WIDTH, height, CARD_BACKGROUND);
        outline(graphics, CARD_X, y, CARD_WIDTH, height, CARD_BORDER);
        fill(graphics, CARD_X, y, 3, height, accentColor);
    }

    private String truncate(String text, int maxWidth) {
        if (font.width(text) <= maxWidth) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width("…"))) + "…";
    }

    private void fill(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        graphics.fill(leftPos + x, topPos + y, leftPos + x + width, topPos + y + height, color);
    }

    private void outline(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        fill(graphics, x, y, width, 1, color);
        fill(graphics, x, y + height - 1, width, 1, color);
        fill(graphics, x, y, 1, height, color);
        fill(graphics, x + width - 1, y, 1, height, color);
    }
}
