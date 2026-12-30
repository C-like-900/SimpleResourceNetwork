package io.github.c_like_900.simpleresourcenetwork.automation.client;

import io.github.c_like_900.simpleresourcenetwork.automation.AutomationFeature;
import io.github.c_like_900.simpleresourcenetwork.automation.AutomationMath;
import io.github.c_like_900.simpleresourcenetwork.automation.TickAcceleratorMenu;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Configuration screen for the Tick Accelerator (×2 / ×4 / ×8 speed selector, live target &amp; FE/t readout). */
public final class TickAcceleratorScreen extends AbstractContainerScreen<TickAcceleratorMenu> {
    private static final int BG = 0xFF171B22;
    private static final int HEADER = 0xFF10151D;
    private static final int BORDER = 0xFF47576A;
    private static final int CARD = 0xFF1E242E;
    private static final int GOLD = 0xFFFFC95C;
    private static final int CYAN = 0xFF4BE5FF;
    private static final int GREEN = 0xFF56E394;
    private static final int RED = 0xFFFF665E;
    private static final int TEXT = 0xFFE8EFF6;
    private static final int MUTED = 0xFF8C9EAE;

    private int speedTier;
    private int redstoneMode;

    private final DarkButton[] tierBtns = new DarkButton[3];
    private DarkButton rsBtn;

    public TickAcceleratorScreen(TickAcceleratorMenu menu, Inventory inv, Component title) {
        super(menu, inv, title, TickAcceleratorMenu.WIDTH, TickAcceleratorMenu.HEIGHT);
        this.speedTier = menu.getConfig().speedTier();
        this.redstoneMode = menu.getConfig().redstoneMode();
    }

    private void pushConfig() {
        ClientPacketDistributor.sendToServer(
                new AutomationFeature.AcceleratorConfigPayload(
                        menu.containerId,
                        menu.getPos(),
                        new AutomationMath.TickAcceleratorConfig(speedTier, redstoneMode)));
        refreshLabels();
    }

    @Override
    protected void init() {
        super.init();
        int x = leftPos;
        int y = topPos;

        int btnW = 72;
        for (int t = 1; t <= 3; t++) {
            final int tier = t;
            int bx = x + 10 + (t - 1) * (btnW + 6);
            tierBtns[t - 1] =
                    addRenderableWidget(
                            DarkButton.builder(
                                            Component.literal(
                                                    AutomationMath.multiplierLabel(tier)
                                                            + " ("
                                                            + AutomationMath.acceleratorEnergyPerTick(tier)
                                                            + ")"),
                                            b -> {
                                                speedTier = tier;
                                                pushConfig();
                                            })
                                    .bounds(bx, y + 58, btnW, 20)
                                    .build());
        }

        rsBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            redstoneMode = (redstoneMode + 1) % 3;
                                            pushConfig();
                                        })
                                .bounds(x + 10, y + 86, 228, 18)
                                .build());

        refreshLabels();
    }

    private void refreshLabels() {
        for (int i = 0; i < 3; i++) {
            if (tierBtns[i] != null) {
                tierBtns[i].setHighlighted(speedTier == i + 1);
            }
        }
        if (rsBtn != null) {
            rsBtn.setMessage(Component.literal("Редстоун: " + AutomationMath.redstoneLabel(redstoneMode)));
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fillGradient(0, 0, width, height, 0xB80E1218, 0xCC0E1218);
        int x = leftPos;
        int y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, BG);
        g.outline(x, y, imageWidth, imageHeight, BORDER);
        g.fill(x + 2, y + 2, x + imageWidth - 2, y + 20, HEADER);

        g.text(font, Component.literal("Ускоритель тиков"), x + 10, y + 7, GOLD, false);
        String net = menu.isNetworkActive() ? "Сеть ✓" : "Нет сети";
        g.text(
                font,
                Component.literal(net),
                x + imageWidth - 10 - font.width(net),
                y + 7,
                menu.isNetworkActive() ? GREEN : RED,
                false);

        // Target card
        g.fill(x + 10, y + 26, x + 238, y + 50, CARD);
        g.outline(x + 10, y + 26, 228, 24, menu.isActive() ? GOLD : 0xFF2E3A48);
        String tgt = "Цель: " + menu.getTargetLabel();
        g.text(font, Component.literal(fit(tgt, 145)), x + 16, y + 34, TEXT, false);
        String fe = AutomationMath.acceleratorEnergyPerTick(speedTier) + " FE/т";
        g.text(font, Component.literal(fe), x + 232 - font.width(fe), y + 34, CYAN, false);

        String st = menu.getStatusText().isEmpty() ? "Направьте сопло на культуру или механизм" : menu.getStatusText();
        g.text(font, Component.literal(fit(st, 228)), x + 10, y + 114, menu.isActive() ? GREEN : MUTED, false);

        String hint = "Режим: " + AutomationMath.multiplierLabel(speedTier) + " · Защита от саморазгона";
        g.text(font, Component.literal(fit(hint, 228)), x + 10, y + 130, MUTED, false);
    }

    private String fit(String s, int maxW) {
        if (font.width(s) <= maxW) {
            return s;
        }
        return font.plainSubstrByWidth(s, Math.max(0, maxW - font.width("…"))) + "…";
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {}
}
