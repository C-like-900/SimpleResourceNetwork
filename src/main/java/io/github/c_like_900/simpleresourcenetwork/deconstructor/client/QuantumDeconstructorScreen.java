package io.github.c_like_900.simpleresourcenetwork.deconstructor.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.DeconstructorActionPayload;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.DeconstructorStatus;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.QuantumDeconstructorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.QuantumDeconstructorMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.Locale;

/** Dark-tech screen for the Quantum Deconstructor: input slots, progress, КПД/FE/XP telemetry, and overflow buffer. */
public final class QuantumDeconstructorScreen extends AbstractContainerScreen<QuantumDeconstructorMenu> {
    private static final int COLOR_BG = 0xFF191D23;
    private static final int COLOR_HEADER = 0xFF12161C;
    private static final int COLOR_CARD = 0xFF21262E;
    private static final int COLOR_BORDER = 0xFF455360;
    private static final int COLOR_SLOT_BG = 0xFF13171D;
    private static final int COLOR_SLOT_BORDER = 0xFF394654;
    private static final int COLOR_TEXT = 0xFFE6EDF3;
    private static final int COLOR_MUTED = 0xFF8E9DAA;
    private static final int COLOR_ACCENT = 0xFFFFB25E;
    private static final int COLOR_CYAN = 0xFF6CD6E0;
    private static final int COLOR_GREEN = 0xFF4FE0A4;
    private static final int COLOR_RED = 0xFFFF7A7A;
    private static final int COLOR_BAR_TRACK = 0xFF2C3540;

    private DarkButton pauseButton;

    public QuantumDeconstructorScreen(QuantumDeconstructorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, QuantumDeconstructorMenu.WIDTH, QuantumDeconstructorMenu.HEIGHT);
    }

    @Override
    protected void init() {
        super.init();
        pauseButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(pauseLabel()),
                                        btn ->
                                                ClientPacketDistributor.sendToServer(
                                                        new DeconstructorActionPayload(
                                                                menu.containerId, menu.getBlockPos())))
                                .bounds(leftPos + 150, topPos + 53, 48, 16)
                                .build());
    }

    private String pauseLabel() {
        return menu.isPaused() ? "Пуск" : "Пауза";
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (pauseButton != null) {
            pauseButton.setMessage(Component.literal(pauseLabel()));
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xB8101218, 0xCC101218);
        int x = leftPos;
        int y = topPos;

        graphics.fill(x, y, x + imageWidth, y + imageHeight, COLOR_BG);
        graphics.outline(x, y, imageWidth, imageHeight, COLOR_BORDER);
        graphics.fill(x + 2, y + 2, x + imageWidth - 2, y + 19, COLOR_HEADER);

        graphics.text(font, Component.literal("Квантовый деконструктор"), x + 8, y + 6, COLOR_ACCENT, false);
        String netStr = menu.isNetworkActive() ? "Сеть ✓" : "Нет сети";
        graphics.text(
                font,
                Component.literal(netStr),
                x + imageWidth - 8 - font.width(netStr),
                y + 6,
                menu.isNetworkActive() ? COLOR_GREEN : COLOR_RED,
                false);

        // Left Input card + progress bar
        graphics.fill(x + 10, y + 23, x + 76, y + 72, COLOR_CARD);
        graphics.outline(x + 10, y + 23, 66, 49, 0xFF333E4A);
        graphics.text(font, Component.literal("Сырьё"), x + 15, y + 25, COLOR_MUTED, false);
        for (int i = 0; i < QuantumDeconstructorBlockEntity.INPUT_SLOTS; i++) {
            drawSlotFrame(
                    graphics, x + QuantumDeconstructorMenu.INPUT_X + i * 18, y + QuantumDeconstructorMenu.INPUT_Y);
        }

        // Molecular breakdown progress bar
        int barX = x + 14;
        int barY = y + 57;
        int barW = 58;
        int barH = 8;
        graphics.fill(barX, barY, barX + barW, barY + barH, COLOR_BAR_TRACK);
        float ratio = Math.clamp((float) menu.getProgress() / (float) menu.getMaxProgress(), 0f, 1f);
        int fillW = Math.round(barW * ratio);
        if (fillW > 0) {
            graphics.fill(barX, barY, barX + fillW, barY + barH, COLOR_ACCENT);
        }
        graphics.outline(barX, barY, barW, barH, 0xFF455360);

        // Right Telemetry card
        graphics.fill(x + 80, y + 23, x + 202, y + 72, COLOR_CARD);
        graphics.outline(x + 80, y + 23, 122, 49, 0xFF333E4A);
        String kpdLine = "КПД: " + menu.getEfficiencyPercent() + "% · " + menu.getMaxProgress() + "т";
        graphics.text(font, Component.literal(kpdLine), x + 85, y + 27, COLOR_ACCENT, false);
        String feLine = String.format(Locale.ROOT, "Затраты: %,d FE", menu.getEnergyCost());
        graphics.text(font, Component.literal(feLine), x + 85, y + 39, COLOR_TEXT, false);
        String xpLine = menu.isXpUnlocked() ? "XP: Вкл" : "XP: Выкл";
        graphics.text(
                font,
                Component.literal(xpLine),
                x + 85,
                y + 56,
                menu.isXpUnlocked() ? COLOR_GREEN : COLOR_MUTED,
                false);

        // Status strip
        graphics.fill(x + 10, y + 75, x + 202, y + 88, 0xFF14181F);
        graphics.outline(x + 10, y + 75, 192, 13, 0xFF2F3A45);
        DeconstructorStatus st = menu.getStatus();
        int stColor =
                switch (st) {
                    case WORKING -> COLOR_CYAN;
                    case NO_NETWORK, NO_ENERGY, UNSUPPORTED -> COLOR_RED;
                    case PAUSED, OUTPUT_FULL, NEED_MORE_INPUT, NEED_XP_UPGRADE -> COLOR_ACCENT;
                    default -> COLOR_MUTED;
                };
        graphics.text(font, Component.literal(st.label()), x + 14, y + 78, stColor, false);
        if (menu.getLastExtractedXp() > 0) {
            String xpBadge = "+" + menu.getLastExtractedXp() + " XP";
            graphics.text(font, Component.literal(xpBadge), x + 198 - font.width(xpBadge), y + 78, COLOR_GREEN, false);
        }

        // Overflow output buffer
        graphics.text(font, Component.literal("Буфер выдачи (авто → сеть)"), x + 25, y + 90, COLOR_MUTED, false);
        for (int i = 0; i < QuantumDeconstructorBlockEntity.OUTPUT_SLOTS; i++) {
            drawSlotFrame(
                    graphics, x + QuantumDeconstructorMenu.OUTPUT_X + i * 18, y + QuantumDeconstructorMenu.OUTPUT_Y);
        }

        // Player inventory
        graphics.text(font, Component.literal("Инвентарь"), x + 25, y + 122, COLOR_MUTED, false);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlotFrame(
                        graphics,
                        x + QuantumDeconstructorMenu.PLAYER_INV_X + col * 18,
                        y + QuantumDeconstructorMenu.PLAYER_INV_Y + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawSlotFrame(
                    graphics,
                    x + QuantumDeconstructorMenu.PLAYER_INV_X + col * 18,
                    y + QuantumDeconstructorMenu.PLAYER_INV_Y + 58);
        }
    }

    private static void drawSlotFrame(GuiGraphicsExtractor graphics, int sx, int sy) {
        graphics.fill(sx - 1, sy - 1, sx + 17, sy + 17, COLOR_SLOT_BG);
        graphics.outline(sx - 1, sy - 1, 18, 18, COLOR_SLOT_BORDER);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        // Rendered inside extractBackground.
    }
}
