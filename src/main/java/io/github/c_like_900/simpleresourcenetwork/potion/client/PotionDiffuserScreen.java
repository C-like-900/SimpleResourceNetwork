package io.github.c_like_900.simpleresourcenetwork.potion.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.potion.PotionDiffuserBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.potion.PotionDiffuserMath;
import io.github.c_like_900.simpleresourcenetwork.potion.PotionDiffuserMenu;
import io.github.c_like_900.simpleresourcenetwork.potion.PotionFeature;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Configuration screen for the Alchemical Potion Diffuser: 4 click-to-assign potion filter channels with live remaining
 * aura duration bars, radius &amp; target selector, redstone mode, and player inventory for 1-click potion assignment.
 */
public final class PotionDiffuserScreen extends AbstractContainerScreen<PotionDiffuserMenu> {
    private static final int BG = 0xFF171B22;
    private static final int HEADER = 0xFF10151D;
    private static final int BORDER = 0xFF47576A;
    private static final int CARD = 0xFF1E242E;
    private static final int PURPLE = 0xFFD08BFF;
    private static final int CYAN = 0xFF4BE5FF;
    private static final int GREEN = 0xFF56E394;
    private static final int RED = 0xFFFF665E;
    private static final int TEXT = 0xFFE8EFF6;
    private static final int MUTED = 0xFF8C9EAE;

    private static final int ROW_START_Y = 25;
    private static final int ROW_H = 22;

    private int radius;
    private int targetMode;
    private int redstoneMode;

    private DarkButton targetBtn;
    private DarkButton rsBtn;

    public PotionDiffuserScreen(PotionDiffuserMenu menu, Inventory inv, Component title) {
        super(menu, inv, title, PotionDiffuserMenu.WIDTH, PotionDiffuserMenu.HEIGHT);
        var c = menu.getConfig();
        this.radius = c.radius();
        this.targetMode = c.targetMode();
        this.redstoneMode = c.redstoneMode();
    }

    private void pushConfig() {
        ClientPacketDistributor.sendToServer(
                new PotionFeature.DiffuserConfigPayload(
                        menu.containerId,
                        menu.getPos(),
                        new PotionDiffuserMath.DiffuserConfig(radius, targetMode, redstoneMode)));
        refreshLabels();
    }

    @Override
    protected void init() {
        super.init();
        int x = leftPos;
        int y = topPos;

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("-8"),
                                b -> {
                                    radius = Math.max(PotionDiffuserMath.MIN_RADIUS, radius - 8);
                                    pushConfig();
                                })
                        .bounds(x + 10, y + 118, 28, 18)
                        .build());

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("+8"),
                                b -> {
                                    radius = Math.min(PotionDiffuserMath.MAX_RADIUS, radius + 8);
                                    pushConfig();
                                })
                        .bounds(x + 116, y + 118, 28, 18)
                        .build());

        targetBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            targetMode = (targetMode + 1) % 3;
                                            pushConfig();
                                        })
                                .bounds(x + 150, y + 118, 116, 18)
                                .build());

        rsBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            redstoneMode = (redstoneMode + 1) % 3;
                                            pushConfig();
                                        })
                                .bounds(x + 10, y + 140, 256, 18)
                                .build());

        refreshLabels();
    }

    private void refreshLabels() {
        if (targetBtn != null) {
            targetBtn.setMessage(Component.literal(PotionDiffuserMath.targetLabel(targetMode)));
        }
        if (rsBtn != null) {
            rsBtn.setMessage(Component.literal("Редстоун: " + PotionDiffuserMath.redstoneLabel(redstoneMode)));
        }
    }

    /** Public helper for JEI ghost-drop integration &amp; click assignment. */
    public void assignFilterSlot(int slot, ItemStack sample) {
        ClientPacketDistributor.sendToServer(
                new PotionFeature.DiffuserFilterPayload(
                        menu.containerId,
                        menu.getPos(),
                        slot,
                        sample == null ? ItemStack.EMPTY : sample.copyWithCount(1)));
    }

    public int getFilterSlotX() {
        return leftPos + 12;
    }

    public int getFilterSlotY(int slot) {
        return topPos + ROW_START_Y + slot * ROW_H + 2;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
            int rx = leftPos + 10;
            int ry = topPos + ROW_START_Y + i * ROW_H;
            if (mx >= rx && mx < rx + 256 && my >= ry && my < ry + ROW_H - 2) {
                ItemStack carried = menu.getCarried();
                if (event.button() == 1 || carried.isEmpty()) {
                    assignFilterSlot(i, ItemStack.EMPTY);
                } else {
                    assignFilterSlot(i, carried);
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fillGradient(0, 0, width, height, 0xB80E1218, 0xCC0E1218);
        int x = leftPos;
        int y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, BG);
        g.outline(x, y, imageWidth, imageHeight, BORDER);
        g.fill(x + 2, y + 2, x + imageWidth - 2, y + 20, HEADER);

        g.text(font, Component.literal("Алхимический диффузор"), x + 10, y + 7, PURPLE, false);
        String net = menu.isNetworkActive() ? "Сеть ✓" : "Нет сети";
        g.text(
                font,
                Component.literal(net),
                x + imageWidth - 10 - font.width(net),
                y + 7,
                menu.isNetworkActive() ? GREEN : RED,
                false);

        // 4 potion filter channel cards
        for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
            int ry = y + ROW_START_Y + i * ROW_H;
            ItemStack tpl = menu.getTemplate(i);
            int charge = menu.getCharge(i);
            boolean hov = mouseX >= x + 10 && mouseX < x + 266 && mouseY >= ry && mouseY < ry + ROW_H - 2;
            g.fill(x + 10, ry, x + 266, ry + ROW_H - 2, hov ? 0xFF232C3A : CARD);
            g.outline(x + 10, ry, 256, ROW_H - 2, tpl.isEmpty() ? 0xFF2E3A48 : PURPLE);
            g.fill(x + 12, ry + 2, x + 28, ry + 18, 0xFF131820);
            if (!tpl.isEmpty()) {
                g.item(tpl, x + 12, ry + 2);
            }
            String label = PotionDiffuserBlockEntity.describeTemplate(tpl);
            String timeStr = tpl.isEmpty() ? "—" : PotionDiffuserMath.formatDuration(charge);
            int timeW = font.width(timeStr);
            g.text(
                    font,
                    Component.literal(fit(label, 212 - timeW)),
                    x + 34,
                    ry + 6,
                    tpl.isEmpty() ? MUTED : TEXT,
                    false);
            g.text(font, Component.literal(timeStr), x + 260 - timeW, ry + 6, charge > 0 ? CYAN : MUTED, false);
        }

        // Radius value box
        g.fill(x + 41, y + 118, x + 113, y + 136, CARD);
        g.outline(x + 41, y + 118, 72, 18, 0xFF334150);
        g.centeredText(font, Component.literal("Рад: " + radius + " бл."), x + 77, y + 123, CYAN);

        // Status line
        String st = menu.getStatusText().isEmpty() ? "Клик зельем по каналу задаёт эффект (×6)" : menu.getStatusText();
        g.text(
                font,
                Component.literal(fit(st, imageWidth - 20)),
                x + 10,
                y + 163,
                menu.isActive() ? GREEN : MUTED,
                false);

        // Player inventory slots background
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int sx = x + PotionDiffuserMenu.INV_X + col * 18 - 1;
                int sy = y + PotionDiffuserMenu.INV_Y + row * 18 - 1;
                g.fill(sx, sy, sx + 18, sy + 18, 0xFF131820);
                g.outline(sx, sy, 18, 18, 0xFF2F3C4B);
            }
        }
        for (int col = 0; col < 9; col++) {
            int sx = x + PotionDiffuserMenu.INV_X + col * 18 - 1;
            int sy = y + PotionDiffuserMenu.INV_Y + 58 - 1;
            g.fill(sx, sy, sx + 18, sy + 18, 0xFF131820);
            g.outline(sx, sy, 18, 18, 0xFF2F3C4B);
        }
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
