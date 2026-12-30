package io.github.c_like_900.simpleresourcenetwork.automation.client;

import io.github.c_like_900.simpleresourcenetwork.automation.AutomationFeature;
import io.github.c_like_900.simpleresourcenetwork.automation.AutomationMath;
import io.github.c_like_900.simpleresourcenetwork.automation.BlockPlacerMenu;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Configuration screen for the Block Placer (Монтажный узел) with JEI-compatible ghost filter slot. */
public final class BlockPlacerScreen extends AbstractContainerScreen<BlockPlacerMenu> {
    private static final int BG = 0xFF171B22;
    private static final int HEADER = 0xFF10151D;
    private static final int BORDER = 0xFF47576A;
    private static final int CARD = 0xFF1E242E;
    private static final int CYAN = 0xFF4BE5FF;
    private static final int GREEN = 0xFF56E394;
    private static final int RED = 0xFFFF665E;
    private static final int TEXT = 0xFFE8EFF6;
    private static final int MUTED = 0xFF8C9EAE;

    private int intervalTicks;
    private int redstoneMode;
    private DarkButton rsBtn;

    public BlockPlacerScreen(BlockPlacerMenu menu, Inventory inv, Component title) {
        super(menu, inv, title, BlockPlacerMenu.WIDTH, BlockPlacerMenu.HEIGHT);
        this.intervalTicks = menu.getConfig().intervalTicks();
        this.redstoneMode = menu.getConfig().redstoneMode();
    }

    private void pushConfig() {
        ClientPacketDistributor.sendToServer(
                new AutomationFeature.PlacerConfigPayload(
                        menu.containerId, menu.getPos(), new AutomationMath.PlacerConfig(intervalTicks, redstoneMode)));
        refreshLabels();
    }

    /** Public helper for JEI ghost-drop &amp; click assignment. */
    public void assignFilterSlot(ItemStack sample) {
        ClientPacketDistributor.sendToServer(
                new AutomationFeature.PlacerFilterPayload(
                        menu.containerId, menu.getPos(), sample == null ? ItemStack.EMPTY : sample.copyWithCount(1)));
    }

    public int getFilterSlotX() {
        return leftPos + 14;
    }

    public int getFilterSlotY() {
        return topPos + 30;
    }

    @Override
    protected void init() {
        super.init();
        int x = leftPos;
        int y = topPos;

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("-5т"),
                                b -> {
                                    intervalTicks = Math.max(AutomationMath.MIN_INTERVAL_TICKS, intervalTicks - 5);
                                    pushConfig();
                                })
                        .bounds(x + 10, y + 58, 36, 18)
                        .build());

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("+5т"),
                                b -> {
                                    intervalTicks = Math.min(AutomationMath.MAX_INTERVAL_TICKS, intervalTicks + 5);
                                    pushConfig();
                                })
                        .bounds(x + 202, y + 58, 36, 18)
                        .build());

        rsBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            redstoneMode = (redstoneMode + 1) % 3;
                                            pushConfig();
                                        })
                                .bounds(x + 10, y + 82, 228, 18)
                                .build());

        refreshLabels();
    }

    private void refreshLabels() {
        if (rsBtn != null) {
            rsBtn.setMessage(Component.literal("Редстоун: " + AutomationMath.redstoneLabel(redstoneMode)));
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        int rx = leftPos + 10;
        int ry = topPos + 26;
        if (mx >= rx && mx < rx + 228 && my >= ry && my < ry + 24) {
            ItemStack carried = menu.getCarried();
            if (event.button() == 1 || carried.isEmpty()) {
                assignFilterSlot(ItemStack.EMPTY);
            } else {
                assignFilterSlot(carried);
            }
            return true;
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

        g.text(font, Component.literal("Монтажный узел"), x + 10, y + 7, GREEN, false);
        String net = menu.isNetworkActive() ? "Сеть ✓" : "Нет сети";
        g.text(
                font,
                Component.literal(net),
                x + imageWidth - 10 - font.width(net),
                y + 7,
                menu.isNetworkActive() ? GREEN : RED,
                false);

        // Filter card
        ItemStack tpl = menu.getFilterTemplate();
        boolean hov = mouseX >= x + 10 && mouseX < x + 238 && mouseY >= y + 26 && mouseY < y + 50;
        g.fill(x + 10, y + 26, x + 238, y + 50, hov ? 0xFF232C3A : CARD);
        g.outline(x + 10, y + 26, 228, 24, tpl.isEmpty() ? 0xFF2E3A48 : GREEN);
        g.fill(x + 14, y + 30, x + 30, y + 46, 0xFF131820);
        if (!tpl.isEmpty()) {
            g.item(tpl, x + 14, y + 30);
        }
        String label = tpl.isEmpty() ? "Клик блоком или семенами" : tpl.getHoverName().getString();
        g.text(font, Component.literal(fit(label, 196)), x + 36, y + 34, tpl.isEmpty() ? MUTED : TEXT, false);

        // Interval box
        g.fill(x + 50, y + 58, x + 198, y + 76, CARD);
        g.outline(x + 50, y + 58, 148, 18, 0xFF334150);
        g.centeredText(
                font,
                Component.literal("Интервал: " + intervalTicks + " т (" + AutomationMath.PLACER_ENERGY_PER_OP + " FE)"),
                x + 124,
                y + 63,
                CYAN);

        // Status
        String st = menu.getStatusText().isEmpty() ? "Берёт блок из сети и ставит перед соплом" : menu.getStatusText();
        g.text(font, Component.literal(fit(st, 228)), x + 10, y + 108, menu.isActive() ? GREEN : MUTED, false);

        drawPlayerInventory(g, x + BlockPlacerMenu.INV_X, y + BlockPlacerMenu.INV_Y);
    }

    private static void drawPlayerInventory(GuiGraphicsExtractor g, int ix, int iy) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int sx = ix + col * 18 - 1;
                int sy = iy + row * 18 - 1;
                g.fill(sx, sy, sx + 18, sy + 18, 0xFF131820);
                g.outline(sx, sy, 18, 18, 0xFF2F3C4B);
            }
        }
        for (int col = 0; col < 9; col++) {
            int sx = ix + col * 18 - 1;
            int sy = iy + 58 - 1;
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
