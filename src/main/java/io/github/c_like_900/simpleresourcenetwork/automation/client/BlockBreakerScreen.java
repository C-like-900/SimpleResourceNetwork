package io.github.c_like_900.simpleresourcenetwork.automation.client;

import io.github.c_like_900.simpleresourcenetwork.automation.AutomationFeature;
import io.github.c_like_900.simpleresourcenetwork.automation.AutomationMath;
import io.github.c_like_900.simpleresourcenetwork.automation.BlockBreakerMenu;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Configuration screen for the Block Breaker (Демонтажный узел) with mature-crops filter, silk/fortune &amp; JEI slot.
 */
public final class BlockBreakerScreen extends AbstractContainerScreen<BlockBreakerMenu> {
    private static final int BG = 0xFF171B22;
    private static final int HEADER = 0xFF10151D;
    private static final int BORDER = 0xFF47576A;
    private static final int CARD = 0xFF1E242E;
    private static final int ORANGE = 0xFFFF9A4B;
    private static final int CYAN = 0xFF4BE5FF;
    private static final int GREEN = 0xFF56E394;
    private static final int RED = 0xFFFF665E;
    private static final int TEXT = 0xFFE8EFF6;
    private static final int MUTED = 0xFF8C9EAE;

    private int intervalTicks;
    private boolean matureCropsOnly;
    private int enchantMode;
    private boolean whitelist;
    private int redstoneMode;

    private DarkButton matureBtn;
    private DarkButton listBtn;
    private DarkButton enchantBtn;
    private DarkButton rsBtn;

    public BlockBreakerScreen(BlockBreakerMenu menu, Inventory inv, Component title) {
        super(menu, inv, title, BlockBreakerMenu.WIDTH, BlockBreakerMenu.HEIGHT);
        var c = menu.getConfig();
        this.intervalTicks = c.intervalTicks();
        this.matureCropsOnly = c.matureCropsOnly();
        this.enchantMode = c.enchantMode();
        this.whitelist = c.whitelist();
        this.redstoneMode = c.redstoneMode();
    }

    private void pushConfig() {
        ClientPacketDistributor.sendToServer(
                new AutomationFeature.BreakerConfigPayload(
                        menu.containerId,
                        menu.getPos(),
                        new AutomationMath.BreakerConfig(
                                intervalTicks, matureCropsOnly, enchantMode, whitelist, redstoneMode)));
        refreshLabels();
    }

    /** Public helper for JEI ghost-drop &amp; click assignment. */
    public void assignFilterSlot(ItemStack sample) {
        ClientPacketDistributor.sendToServer(
                new AutomationFeature.BreakerFilterPayload(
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

        matureBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            matureCropsOnly = !matureCropsOnly;
                                            pushConfig();
                                        })
                                .bounds(x + 10, y + 56, 154, 18)
                                .build());

        listBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            whitelist = !whitelist;
                                            pushConfig();
                                        })
                                .bounds(x + 168, y + 56, 86, 18)
                                .build());

        enchantBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            enchantMode = (enchantMode + 1) % 3;
                                            pushConfig();
                                        })
                                .bounds(x + 10, y + 78, 244, 18)
                                .build());

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("-5т"),
                                b -> {
                                    intervalTicks = Math.max(AutomationMath.MIN_INTERVAL_TICKS, intervalTicks - 5);
                                    pushConfig();
                                })
                        .bounds(x + 10, y + 100, 36, 18)
                        .build());

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("+5т"),
                                b -> {
                                    intervalTicks = Math.min(AutomationMath.MAX_INTERVAL_TICKS, intervalTicks + 5);
                                    pushConfig();
                                })
                        .bounds(x + 218, y + 100, 36, 18)
                        .build());

        rsBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            redstoneMode = (redstoneMode + 1) % 3;
                                            pushConfig();
                                        })
                                .bounds(x + 10, y + 122, 244, 18)
                                .build());

        refreshLabels();
    }

    private void refreshLabels() {
        if (matureBtn != null) {
            matureBtn.setMessage(Component.literal(matureCropsOnly ? "Только зрелые: ВКЛ" : "Только зрелые: ВЫКЛ"));
            matureBtn.setHighlighted(matureCropsOnly);
        }
        if (listBtn != null) {
            listBtn.setMessage(Component.literal(whitelist ? "Белый сп." : "Чёрный сп."));
        }
        if (enchantBtn != null) {
            enchantBtn.setMessage(
                    Component.literal(
                            "Инструмент: "
                                    + AutomationMath.enchantLabel(enchantMode)
                                    + " ("
                                    + AutomationMath.breakerEnergyPerBreak(enchantMode)
                                    + " FE)"));
        }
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
        if (mx >= rx && mx < rx + 244 && my >= ry && my < ry + 24) {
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

        g.text(font, Component.literal("Демонтажный узел"), x + 10, y + 7, ORANGE, false);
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
        boolean hov = mouseX >= x + 10 && mouseX < x + 254 && mouseY >= y + 26 && mouseY < y + 50;
        g.fill(x + 10, y + 26, x + 254, y + 50, hov ? 0xFF232C3A : CARD);
        g.outline(x + 10, y + 26, 244, 24, tpl.isEmpty() ? 0xFF2E3A48 : ORANGE);
        g.fill(x + 14, y + 30, x + 30, y + 46, 0xFF131820);
        if (!tpl.isEmpty()) {
            g.item(tpl, x + 14, y + 30);
        }
        String label = tpl.isEmpty() ? "Фильтр пуст (любой блок)" : tpl.getHoverName().getString();
        g.text(font, Component.literal(fit(label, 212)), x + 36, y + 34, tpl.isEmpty() ? MUTED : TEXT, false);

        // Interval box
        g.fill(x + 50, y + 100, x + 214, y + 118, CARD);
        g.outline(x + 50, y + 100, 164, 18, 0xFF334150);
        g.centeredText(font, Component.literal("Интервал: " + intervalTicks + " т"), x + 132, y + 105, CYAN);

        // Status
        String st = menu.getStatusText().isEmpty() ? "Ломает блок прямо в хранилище сети" : menu.getStatusText();
        g.text(font, Component.literal(fit(st, 244)), x + 10, y + 146, menu.isActive() ? GREEN : MUTED, false);

        drawPlayerInventory(g, x + BlockBreakerMenu.INV_X, y + BlockBreakerMenu.INV_Y);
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
