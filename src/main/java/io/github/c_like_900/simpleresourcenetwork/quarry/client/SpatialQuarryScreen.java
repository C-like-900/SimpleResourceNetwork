package io.github.c_like_900.simpleresourcenetwork.quarry.client;

import io.github.c_like_900.simpleresourcenetwork.automation.AutomationMath;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.quarry.QuarryFeature;
import io.github.c_like_900.simpleresourcenetwork.quarry.SpatialQuarryMath;
import io.github.c_like_900.simpleresourcenetwork.quarry.SpatialQuarryMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Configuration screen for the Clean Spatial Quarry ({@code spatial_quarry}) with JEI ghost filter slot. */
public final class SpatialQuarryScreen extends AbstractContainerScreen<SpatialQuarryMenu> {
    private static final int BG = 0xFF171B22;
    private static final int HEADER = 0xFF10151D;
    private static final int BORDER = 0xFF47576A;
    private static final int CARD = 0xFF1E242E;
    private static final int CYAN = 0xFF4BE5FF;
    private static final int GOLD = 0xFFFFC95C;
    private static final int GREEN = 0xFF56E394;
    private static final int RED = 0xFFFF665E;
    private static final int TEXT = 0xFFE8EFF6;
    private static final int MUTED = 0xFF8C9EAE;

    private int radius;
    private int mode;
    private int speedTier;
    private int enchantMode;
    private boolean skipTrash;
    private boolean showBounds;
    private int redstoneMode;

    private DarkButton modeBtn;
    private DarkButton speedBtn;
    private DarkButton enchantBtn;
    private DarkButton boundsBtn;
    private DarkButton rsBtn;
    private DarkButton runBtn;

    public SpatialQuarryScreen(SpatialQuarryMenu menu, Inventory inv, Component title) {
        super(menu, inv, title, SpatialQuarryMenu.WIDTH, SpatialQuarryMenu.HEIGHT);
        var c = menu.getConfig();
        this.radius = c.radius();
        this.mode = c.mode();
        this.speedTier = c.speedTier();
        this.enchantMode = c.enchantMode();
        this.skipTrash = c.skipTrash();
        this.showBounds = c.showBounds();
        this.redstoneMode = c.redstoneMode();
    }

    private void pushConfig() {
        ClientPacketDistributor.sendToServer(
                new QuarryFeature.QuarryConfigPayload(
                        menu.containerId,
                        menu.getPos(),
                        new SpatialQuarryMath.QuarryConfig(
                                radius, mode, speedTier, enchantMode, skipTrash, showBounds, redstoneMode)));
        refreshLabels();
    }

    /** Public helper for JEI ghost-drop &amp; click assignment. */
    public void assignFilterSlot(ItemStack sample) {
        ClientPacketDistributor.sendToServer(
                new QuarryFeature.QuarryFilterPayload(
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

        modeBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            mode = (mode + 1) % 2;
                                            pushConfig();
                                        })
                                .bounds(x + 10, y + 56, 256, 18)
                                .build());

        speedBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            speedTier = (speedTier % 3) + 1;
                                            pushConfig();
                                        })
                                .bounds(x + 10, y + 78, 126, 18)
                                .build());

        enchantBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            enchantMode = (enchantMode + 1) % 3;
                                            pushConfig();
                                        })
                                .bounds(x + 140, y + 78, 126, 18)
                                .build());

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("-4"),
                                b -> {
                                    radius = Math.max(SpatialQuarryMath.MIN_RADIUS, radius - 4);
                                    pushConfig();
                                })
                        .bounds(x + 10, y + 100, 28, 18)
                        .build());

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("+4"),
                                b -> {
                                    radius = Math.min(SpatialQuarryMath.MAX_RADIUS, radius + 4);
                                    pushConfig();
                                })
                        .bounds(x + 116, y + 100, 28, 18)
                        .build());

        boundsBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            showBounds = !showBounds;
                                            pushConfig();
                                        })
                                .bounds(x + 150, y + 100, 116, 18)
                                .build());

        rsBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            redstoneMode = (redstoneMode + 1) % 3;
                                            pushConfig();
                                        })
                                .bounds(x + 10, y + 122, 256, 18)
                                .build());

        runBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b ->
                                                ClientPacketDistributor.sendToServer(
                                                        new QuarryFeature.QuarryActionPayload(
                                                                menu.containerId,
                                                                menu.getPos(),
                                                                QuarryFeature.ACTION_TOGGLE_RUN)))
                                .bounds(x + 10, y + 146, 168, 20)
                                .build());

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("Сброс зоны"),
                                b ->
                                        ClientPacketDistributor.sendToServer(
                                                new QuarryFeature.QuarryActionPayload(
                                                        menu.containerId, menu.getPos(), QuarryFeature.ACTION_RESET)))
                        .bounds(x + 184, y + 146, 82, 20)
                        .build());

        refreshLabels();
    }

    private void refreshLabels() {
        if (modeBtn != null) {
            modeBtn.setMessage(Component.literal("Режим: " + SpatialQuarryMath.modeLabel(mode)));
            modeBtn.setHighlighted(mode == SpatialQuarryMath.MODE_CLEAN_REPLACE);
        }
        if (speedBtn != null) {
            speedBtn.setMessage(Component.literal(SpatialQuarryMath.speedLabel(speedTier)));
        }
        if (enchantBtn != null) {
            enchantBtn.setMessage(Component.literal(AutomationMath.enchantLabel(enchantMode)));
        }
        if (boundsBtn != null) {
            boundsBtn.setMessage(Component.literal(showBounds ? "Рамка 3D: ВКЛ" : "Рамка 3D: ВЫКЛ"));
        }
        if (rsBtn != null) {
            rsBtn.setMessage(Component.literal("Редстоун: " + AutomationMath.redstoneLabel(redstoneMode)));
        }
        if (runBtn != null) {
            runBtn.setMessage(Component.literal(menu.isRunning() ? "⏸ Пауза бура" : "▶ Запустить бур"));
            runBtn.setHighlighted(menu.isRunning());
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        refreshLabels();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        int rx = leftPos + 10;
        int ry = topPos + 26;
        if (mx >= rx && mx < rx + 256 && my >= ry && my < ry + 24) {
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

        g.text(font, Component.literal("Квантовый бур"), x + 10, y + 7, CYAN, false);
        String conn = menu.getConnectionLabel();
        int connColor = menu.isConnected() ? (menu.getEnergyTax() > 1 ? GOLD : GREEN) : RED;
        g.text(font, Component.literal(conn), x + imageWidth - 10 - font.width(conn), y + 7, connColor, false);

        // Filter row
        ItemStack tpl = menu.getFilterTemplate();
        boolean hov = mouseX >= x + 10 && mouseX < x + 266 && mouseY >= y + 26 && mouseY < y + 50;
        g.fill(x + 10, y + 26, x + 266, y + 50, hov ? 0xFF232C3A : CARD);
        g.outline(x + 10, y + 26, 256, 24, tpl.isEmpty() ? 0xFF2E3A48 : CYAN);
        g.fill(x + 14, y + 30, x + 30, y + 46, 0xFF131820);
        if (!tpl.isEmpty()) {
            g.item(tpl, x + 14, y + 30);
        }
        int feBlock = SpatialQuarryMath.totalEnergyPerBlock(speedTier, enchantMode, menu.getEnergyTax());
        String feStr = feBlock + " FE/бл";
        int feW = font.width(feStr);
        String filterLabel =
                tpl.isEmpty()
                        ? (mode == SpatialQuarryMath.MODE_CLEAN_REPLACE ? "Фильтр: Все руды" : "Фильтр: Все блоки")
                        : tpl.getHoverName().getString();
        g.text(
                font,
                Component.literal(fit(filterLabel, 220 - feW)),
                x + 36,
                y + 34,
                tpl.isEmpty() ? MUTED : TEXT,
                false);
        g.text(font, Component.literal(feStr), x + 260 - feW, y + 34, GOLD, false);

        // Radius value box
        g.fill(x + 41, y + 100, x + 113, y + 118, CARD);
        g.outline(x + 41, y + 100, 72, 18, 0xFF334150);
        g.centeredText(font, Component.literal("Рад: " + radius + " бл."), x + 77, y + 105, CYAN);

        // Status line
        String st =
                menu.getStatusText().isEmpty()
                        ? "ПКМ связывателем (Ctrl+ПКМ по ретрансл.) — полевая связь"
                        : menu.getStatusText();
        g.text(
                font,
                Component.literal(fit(st, 256)),
                x + 10,
                y + 172,
                menu.isRunning() && menu.isConnected() ? GREEN : MUTED,
                false);

        drawPlayerInventory(g, x + SpatialQuarryMenu.INV_X, y + SpatialQuarryMenu.INV_Y);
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
