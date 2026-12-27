package io.github.c_like_900.simpleresourcenetwork.schematic.client;

import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintData;
import io.github.c_like_900.simpleresourcenetwork.schematic.MatterProjectorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.schematic.MatterProjectorMenu;
import io.github.c_like_900.simpleresourcenetwork.schematic.MatterProjectorPayloads;
import io.github.c_like_900.simpleresourcenetwork.schematic.ScannerSelectionData;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicContent;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicFeature;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicLimits;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Clean, spacious, tabbed UI for the Matter Projector (Проектор материи) in the same sleek industrial style as
 * PipeEndpointScreen. Uses {@code pushScreenLayer} when opening the `.nbt` file picker so the server container menu
 * stays alive and every button works reliably.
 */
public final class MatterProjectorScreen extends AbstractContainerScreen<MatterProjectorMenu> {
    public static final int WIDTH = 248;
    public static final int HEIGHT = 240;

    private static final int BG = 0xFF20242B;
    private static final int PANEL = 0xFF151920;
    private static final int BORDER = 0xFF425060;
    private static final int TEXT = 0xFFE6EDF5;
    private static final int MUTED = 0xFF8E9EAE;
    private static final int CYAN = 0xFF48E5FF;
    private static final int GOLD = 0xFFEAC256;
    private static final int GREEN = 0xFF66E896;
    private static final int RED = 0xFFFF7A6B;

    private static final int LIST_X = 12;
    private static final int LIST_Y = 96;
    private static final int LIST_W = 224;
    private static final int LIST_H = 48;
    private static final int ROW_H = 16;
    private static final int VISIBLE_ROWS = 3;

    private boolean materialsTab;
    private int scrollOffset;

    private DarkButton pickFileButton;
    private DarkButton playPauseButton;
    private DarkButton stopButton;
    private DarkButton hologramButton;
    private DarkButton replaceButton;
    private DarkButton orderButton;
    private DarkButton skipButton;
    private DarkButton orderAllButton;

    public MatterProjectorScreen(MatterProjectorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    @Override
    protected void init() {
        super.init();

        // Top blueprint card button (always opens via pushScreenLayer so server container stays open!)
        pickFileButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Файлы .nbt"),
                                        b -> {
                                            if (minecraft != null) {
                                                minecraft.gui.pushScreenLayer(
                                                        new BlueprintLibraryScreen(
                                                                ScannerSelectionData.EMPTY,
                                                                true,
                                                                menu.getBlockPos(),
                                                                true));
                                            }
                                        })
                                .bounds(leftPos + 170, topPos + 29, 66, 18)
                                .build());

        // Control tab buttons (2 mode tabs at y=57 are custom-drawn with bright cyan active highlight)
        playPauseButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("▶ Старт"),
                                        b -> {
                                            MatterProjectorPayloads.ProjectorSnapshotPayload snap =
                                                    menu.getClientSnapshot();
                                            boolean running =
                                                    snap != null
                                                            && (snap.statusCode()
                                                                            == MatterProjectorBlockEntity
                                                                                    .STATUS_BUILDING
                                                                    || snap.statusCode()
                                                                            == MatterProjectorBlockEntity
                                                                                    .STATUS_WAITING_RESOURCES
                                                                    || snap.statusCode()
                                                                            == MatterProjectorBlockEntity
                                                                                    .STATUS_WAITING_ENERGY);
                                            sendAction(
                                                    running
                                                            ? MatterProjectorPayloads.ProjectorActionPayload
                                                                    .ACTION_PAUSE
                                                            : MatterProjectorPayloads.ProjectorActionPayload
                                                                    .ACTION_START);
                                        })
                                .bounds(leftPos + 12, topPos + 104, 74, 18)
                                .build());

        stopButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("⏹ Сброс"),
                                        b -> sendAction(MatterProjectorPayloads.ProjectorActionPayload.ACTION_STOP))
                                .bounds(leftPos + 90, topPos + 104, 70, 18)
                                .build());

        hologramButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Голо: Вкл"),
                                        b ->
                                                sendAction(
                                                        MatterProjectorPayloads.ProjectorActionPayload
                                                                .ACTION_TOGGLE_HOLOGRAM))
                                .bounds(leftPos + 164, topPos + 104, 72, 18)
                                .build());

        replaceButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Замена: Воздух"),
                                        b ->
                                                sendAction(
                                                        MatterProjectorPayloads.ProjectorActionPayload
                                                                .ACTION_CYCLE_REPLACE))
                                .bounds(leftPos + 12, topPos + 125, 102, 17)
                                .build());

        orderButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Слои"),
                                        b ->
                                                sendAction(
                                                        MatterProjectorPayloads.ProjectorActionPayload
                                                                .ACTION_CYCLE_ORDER))
                                .bounds(leftPos + 118, topPos + 125, 62, 17)
                                .build());

        skipButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Ждать"),
                                        b ->
                                                sendAction(
                                                        MatterProjectorPayloads.ProjectorActionPayload
                                                                .ACTION_TOGGLE_SKIP_MISSING))
                                .bounds(leftPos + 184, topPos + 125, 52, 17)
                                .build());

        // Materials tab button
        orderAllButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Заказать всё"),
                                        b ->
                                                sendAction(
                                                        MatterProjectorPayloads.ProjectorActionPayload
                                                                .ACTION_ORDER_ALL_MISSING))
                                .bounds(leftPos + 152, topPos + 78, 84, 15)
                                .build());

        refreshWidgets();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        refreshWidgets();
    }

    private void refreshWidgets() {
        ItemStack slotStack = menu.getSlot(MatterProjectorMenu.BLUEPRINT_SLOT).getItem();
        boolean hasSlotBlueprint =
                slotStack.is(SchematicFeature.BLUEPRINT.get()) || slotStack.is(SchematicFeature.BLANK_BLUEPRINT.get());
        pickFileButton.active = hasSlotBlueprint;
        pickFileButton.setTooltip(
                Tooltip.create(
                        Component.literal(
                                hasSlotBlueprint
                                        ? "Выбрать .nbt файл из папки schematics/ для чертежа в слоте"
                                        : "Сначала положите Пустой чертёж или Чертёж в слот слева")));

        boolean showControl = !materialsTab;
        playPauseButton.visible = showControl;
        stopButton.visible = showControl;
        hologramButton.visible = showControl;
        replaceButton.visible = showControl;
        orderButton.visible = showControl;
        skipButton.visible = showControl;
        orderAllButton.visible = !showControl;

        MatterProjectorPayloads.ProjectorSnapshotPayload snap = menu.getClientSnapshot();
        if (snap == null) {
            playPauseButton.active = false;
            stopButton.active = false;
            orderAllButton.active = false;
            return;
        }

        int matCount = snap.materials().size();

        boolean hasPlaced = snap.blueprint().hasSchematic() && snap.blueprint().placed();
        boolean running =
                snap.statusCode() == MatterProjectorBlockEntity.STATUS_BUILDING
                        || snap.statusCode() == MatterProjectorBlockEntity.STATUS_WAITING_RESOURCES
                        || snap.statusCode() == MatterProjectorBlockEntity.STATUS_WAITING_ENERGY;

        playPauseButton.setMessage(Component.literal(running ? "⏸ Пауза" : "▶ Старт"));
        playPauseButton.active = running || (hasPlaced && snap.networkActive());
        stopButton.active = running || snap.statusCode() == MatterProjectorBlockEntity.STATUS_PAUSED;

        hologramButton.setMessage(Component.literal(snap.showHologram() ? "Голо: Вкл" : "Голо: Выкл"));

        MatterProjectorBlockEntity.ReplaceMode replaceMode =
                MatterProjectorBlockEntity.ReplaceMode.byId(snap.replaceMode());
        String repShort =
                switch (replaceMode) {
                    case AIR_ONLY -> "Замена: Воздух";
                    case SOFT_BLOCKS -> "Замена: Мягкие";
                    case DISMANTLE -> "Замена: Разбор";
                };
        replaceButton.setMessage(Component.literal(repShort));
        String repNote =
                snap.smartBuildLevel() < 1
                        ? "Разбор блоков в сеть открывается в Контроллере («Демонтаж и автодозаказ»)."
                        : "Режим «Разбор» сам снимает мешающие блоки прямо в хранилище сети.";
        replaceButton.setTooltip(Tooltip.create(Component.literal(replaceMode.label() + "\n" + repNote)));

        SchematicContent.BuildOrder order =
                snap.buildOrder() >= 0 && snap.buildOrder() < SchematicContent.BuildOrder.values().length
                        ? SchematicContent.BuildOrder.values()[snap.buildOrder()]
                        : SchematicContent.BuildOrder.LAYER_BY_LAYER;
        orderButton.setMessage(
                Component.literal(order == SchematicContent.BuildOrder.LAYER_BY_LAYER ? "Слои" : "Модули"));
        orderButton.setTooltip(Tooltip.create(Component.literal("Порядок постройки: " + order.label())));

        skipButton.setMessage(Component.literal(snap.skipMissing() ? "Пропуск" : "Ждать"));
        skipButton.setTooltip(
                Tooltip.create(
                        Component.literal(
                                snap.skipMissing()
                                        ? "Пропускать блоки, которых пока нет в сети"
                                        : "Ждать появления недостающих материалов")));

        int maxScroll = Math.max(0, matCount - VISIBLE_ROWS);
        scrollOffset = Math.clamp(scrollOffset, 0, maxScroll);

        boolean anyMissingCraftable = false;
        for (MatterProjectorPayloads.MaterialRow row : snap.materials()) {
            if (row.inNetwork() < row.needed() && row.craftable()) {
                anyMissingCraftable = true;
                break;
            }
        }
        orderAllButton.active = snap.smartBuildLevel() >= 1 && snap.networkActive() && anyMissingCraftable;
        if (snap.smartBuildLevel() < 1) {
            orderAllButton.setTooltip(
                    Tooltip.create(Component.literal("Откройте «Демонтаж и автодозаказ» в Контроллере")));
        } else if (!anyMissingCraftable) {
            orderAllButton.setTooltip(Tooltip.create(Component.literal("Нет недостающих крафтовых материалов")));
        } else {
            orderAllButton.setTooltip(Tooltip.create(Component.literal("Заказать недостающие материалы в автокрафте")));
        }
    }

    private void sendAction(int action) {
        sendAction(action, ItemStack.EMPTY);
    }

    private void sendAction(int action, ItemStack extraItem) {
        ClientPacketDistributor.sendToServer(
                new MatterProjectorPayloads.ProjectorActionPayload(menu.containerId, action, extraItem));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (materialsTab) {
            MatterProjectorPayloads.ProjectorSnapshotPayload snap = menu.getClientSnapshot();
            if (snap != null
                    && mouseX >= leftPos + LIST_X
                    && mouseX < leftPos + LIST_X + LIST_W
                    && mouseY >= topPos + LIST_Y
                    && mouseY < topPos + LIST_Y + LIST_H) {
                int maxScroll = Math.max(0, snap.materials().size() - VISIBLE_ROWS);
                if (maxScroll > 0) {
                    int delta = scrollY < 0 ? 1 : -1;
                    scrollOffset = Math.clamp(scrollOffset + delta, 0, maxScroll);
                    return true;
                }
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == GLFW_MOUSE_BUTTON_LEFT) {
            double rx = event.x() - leftPos;
            double ry = event.y() - topPos;
            if (ry >= 57 && ry < 73) {
                if (rx >= 8 && rx < 122) {
                    if (materialsTab) {
                        materialsTab = false;
                        refreshWidgets();
                    }
                    return true;
                }
                if (rx >= 126 && rx < 240) {
                    if (!materialsTab) {
                        materialsTab = true;
                        refreshWidgets();
                    }
                    return true;
                }
            }
        }
        if (materialsTab && event.button() == GLFW_MOUSE_BUTTON_LEFT) {
            MatterProjectorPayloads.ProjectorSnapshotPayload snap = menu.getClientSnapshot();
            if (snap != null && snap.smartBuildLevel() >= 1 && snap.networkActive()) {
                double rx = event.x() - leftPos;
                double ry = event.y() - topPos;
                if (rx >= LIST_X && rx < LIST_X + LIST_W && ry >= LIST_Y && ry < LIST_Y + LIST_H) {
                    int rowIdx = (int) ((ry - LIST_Y) / ROW_H);
                    int idx = scrollOffset + rowIdx;
                    if (idx >= 0 && idx < snap.materials().size()) {
                        MatterProjectorPayloads.MaterialRow row = snap.materials().get(idx);
                        boolean hasScroll = snap.materials().size() > VISIBLE_ROWS;
                        int contentW = hasScroll ? LIST_W - 6 : LIST_W - 2;
                        int btnX = LIST_X + contentW - 18;
                        int btnY = LIST_Y + rowIdx * ROW_H + 1;
                        if (row.inNetwork() < row.needed()
                                && row.craftable()
                                && rx >= btnX
                                && rx < btnX + 16
                                && ry >= btnY
                                && ry < btnY + 14) {
                            sendAction(
                                    MatterProjectorPayloads.ProjectorActionPayload.ACTION_ORDER_ONE_MISSING,
                                    row.item().copyWithCount(1));
                            return true;
                        }
                    }
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int x = leftPos;
        int y = topPos;

        // Clean outer window
        graphics.fill(x, y, x + WIDTH, y + HEIGHT, BG);
        graphics.outline(x, y, WIDTH, HEIGHT, 0xFF48C4D8);
        graphics.fill(x + 1, y + 1, x + WIDTH - 1, y + 20, 0xFF151921);

        // Blueprint card
        graphics.fill(x + 8, y + 23, x + WIDTH - 8, y + 53, PANEL);
        graphics.outline(x + 8, y + 23, WIDTH - 16, 30, BORDER);
        // Blueprint slot (matches MatterProjectorMenu slot 0 at 14, 30)
        graphics.fill(x + 13, y + 29, x + 31, y + 47, 0xFF10151D);
        graphics.outline(x + 13, y + 29, 18, 18, CYAN);

        // 2 crisp mode tabs (PipeEndpointScreen style: bright cyan outline for active tab)
        drawTab(graphics, x + 8, y + 57, 114, 16, !materialsTab, mouseX, mouseY);
        drawTab(graphics, x + 126, y + 57, 114, 16, materialsTab, mouseX, mouseY);

        // Tab content panel
        graphics.fill(x + 8, y + 75, x + WIDTH - 8, y + 146, PANEL);
        graphics.outline(x + 8, y + 75, WIDTH - 16, 71, BORDER);

        MatterProjectorPayloads.ProjectorSnapshotPayload snap = menu.getClientSnapshot();
        if (!materialsTab) {
            // Progress bar
            graphics.fill(x + 12, y + 79, x + WIDTH - 12, y + 91, 0xFF0E1218);
            graphics.outline(x + 12, y + 79, WIDTH - 24, 12, BORDER);
            if (snap != null && snap.totalCount() > 0) {
                float ratio = Math.clamp((float) snap.placedCount() / snap.totalCount(), 0f, 1f);
                int fillW = Math.round((WIDTH - 26) * ratio);
                if (fillW > 0) {
                    int barColor =
                            snap.statusCode() == MatterProjectorBlockEntity.STATUS_COMPLETED
                                    ? 0xFF2FB872
                                    : snap.statusCode() == MatterProjectorBlockEntity.STATUS_TILING_LOCKED
                                                    || snap.statusCode()
                                                            == MatterProjectorBlockEntity.STATUS_OUT_OF_RANGE
                                            ? 0xFFC94A3E
                                            : 0xFF29A9C9;
                    graphics.fill(x + 13, y + 80, x + 13 + fillW, y + 90, barColor);
                }
            }
        } else {
            // Materials list frame
            graphics.fill(x + LIST_X, y + LIST_Y, x + LIST_X + LIST_W, y + LIST_Y + LIST_H, 0xFF10141B);
            graphics.outline(x + LIST_X, y + LIST_Y, LIST_W, LIST_H, 0xFF33404E);
            if (snap != null && !snap.materials().isEmpty()) {
                boolean hasScroll = snap.materials().size() > VISIBLE_ROWS;
                int contentW = hasScroll ? LIST_W - 6 : LIST_W - 2;
                for (int r = 0; r < VISIBLE_ROWS; r++) {
                    int idx = scrollOffset + r;
                    if (idx >= snap.materials().size()) {
                        break;
                    }
                    MatterProjectorPayloads.MaterialRow row = snap.materials().get(idx);
                    int rx = x + LIST_X + 1;
                    int ry = y + LIST_Y + r * ROW_H;
                    boolean hovered = mouseX >= rx && mouseX < rx + contentW && mouseY >= ry && mouseY < ry + ROW_H;
                    int rowBg = hovered ? 0xFF1D2733 : (r % 2 == 0 ? 0xFF12171F : 0xFF161C25);
                    graphics.fill(rx, ry, rx + contentW, ry + ROW_H, rowBg);
                    graphics.item(row.item(), rx + 1, ry);

                    boolean canOrderOne =
                            row.inNetwork() < row.needed()
                                    && row.craftable()
                                    && snap.smartBuildLevel() >= 1
                                    && snap.networkActive();
                    if (canOrderOne) {
                        int bx = x + LIST_X + contentW - 18;
                        int by = ry + 1;
                        boolean bHover = mouseX >= bx && mouseX < bx + 16 && mouseY >= by && mouseY < by + 14;
                        graphics.fill(bx, by, bx + 16, by + 14, bHover ? 0xFF285569 : 0xFF1D3644);
                        graphics.outline(bx, by, 16, 14, bHover ? CYAN : 0xFF428EA8);
                    }
                }
                if (hasScroll) {
                    int barX = x + LIST_X + LIST_W - 4;
                    graphics.fill(barX, y + LIST_Y + 1, barX + 3, y + LIST_Y + LIST_H - 1, 0xFF1C232D);
                    int maxScroll = snap.materials().size() - VISIBLE_ROWS;
                    int thumbH = Math.max(12, (LIST_H - 2) * VISIBLE_ROWS / snap.materials().size());
                    int thumbY = y + LIST_Y + 1 + (int) ((LIST_H - 2 - thumbH) * (scrollOffset / (double) maxScroll));
                    graphics.fill(barX, thumbY, barX + 3, thumbY + thumbH, CYAN);
                }
            }
        }

        // Player inventory & hotbar slots
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int sx = x + MatterProjectorMenu.INV_START_X + col * 18 - 1;
                int sy = y + MatterProjectorMenu.INV_START_Y + row * 18 - 1;
                graphics.fill(sx, sy, sx + 18, sy + 18, 0xFF12161D);
                graphics.outline(sx, sy, 18, 18, BORDER);
            }
        }
        for (int col = 0; col < 9; col++) {
            int sx = x + MatterProjectorMenu.INV_START_X + col * 18 - 1;
            int sy = y + MatterProjectorMenu.HOTBAR_Y - 1;
            graphics.fill(sx, sy, sx + 18, sy + 18, 0xFF12161D);
            graphics.outline(sx, sy, 18, 18, BORDER);
        }
    }

    private static void drawTab(
            GuiGraphicsExtractor g, int x, int y, int w, int h, boolean active, int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        int bg = active ? 0xFF1E3240 : (hover ? 0xFF262D38 : 0xFF171B22);
        int border = active ? CYAN : (hover ? 0xFF6B8599 : BORDER);
        g.fill(x, y, x + w, y + h, bg);
        g.outline(x, y, w, h, border);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        MatterProjectorPayloads.ProjectorSnapshotPayload snap = menu.getClientSnapshot();

        // Title bar
        graphics.text(font, Component.literal("Проектор материи"), 8, 6, CYAN, false);
        String netBadge = snap != null && snap.networkActive() ? "Сеть ✓" : "Нет сети";
        graphics.text(
                font,
                netBadge,
                WIDTH - 8 - font.width(netBadge),
                6,
                snap != null && snap.networkActive() ? GREEN : RED,
                false);

        // Mode tab labels
        int matCount = snap != null ? snap.materials().size() : 0;
        String matLabel = matCount > 0 ? "Материалы (" + matCount + ")" : "Материалы";
        graphics.centeredText(font, Component.literal("Управление"), 8 + 57, 61, !materialsTab ? 0xFFFFFFFF : MUTED);
        graphics.centeredText(font, Component.literal(matLabel), 126 + 57, 61, materialsTab ? 0xFFFFFFFF : MUTED);

        if (snap == null) {
            graphics.text(font, "Загрузка данных...", 36, 34, MUTED, false);
            return;
        }

        // Blueprint card info
        BlueprintData bp = snap.blueprint();
        ItemStack slotStack = menu.getSlot(MatterProjectorMenu.BLUEPRINT_SLOT).getItem();
        boolean hasBlankInSlot = slotStack.is(SchematicFeature.BLANK_BLUEPRINT.get());
        if (bp.hasSchematic()) {
            graphics.text(font, fit(bp.schematicName(), 128), 36, 28, TEXT, false);
            var b = bp.tiledBounds();
            String sub =
                    bp.placed()
                            ? (b.totalX()
                                    + "×"
                                    + b.totalY()
                                    + "×"
                                    + b.totalZ()
                                    + (b.isTiled() ? " · ×" + bp.transform().totalCopies() : ""))
                            : "Поставьте голограмму (ПКМ)";
            graphics.text(font, fit(sub, 128), 36, 40, bp.placed() ? (b.isTiled() ? GOLD : CYAN) : RED, false);
        } else if (hasBlankInSlot) {
            graphics.text(font, "Пустой чертёж", 36, 28, TEXT, false);
            graphics.text(font, "Нажмите «Файлы .nbt»", 36, 40, CYAN, false);
        } else {
            graphics.text(font, "Вставьте Чертёж", 36, 28, TEXT, false);
            graphics.text(font, "в слот слева", 36, 40, MUTED, false);
        }

        if (!materialsTab) {
            String prog =
                    snap.totalCount() > 0
                            ? String.format(
                                    Locale.ROOT,
                                    "%d / %d (%d%%)",
                                    snap.placedCount(),
                                    snap.totalCount(),
                                    (int) Math.floor(100.0 * snap.placedCount() / snap.totalCount()))
                            : "Чертёж не готов";
            graphics.centeredText(font, Component.literal(prog), WIDTH / 2, 81, 0xFFFFFFFF);

            String statusText =
                    (!bp.hasSchematic() && hasBlankInSlot)
                            ? "Выберите .nbt файл кнопкой «Файлы .nbt»"
                            : resolveStatusLine(snap);
            graphics.text(font, fit(statusText, WIDTH - 24), 12, 93, statusColor(snap), false);
        } else {
            graphics.text(font, "Необходимые блоки", 12, 81, TEXT, false);
            if (snap.materials().isEmpty()) {
                String empty = bp.hasSchematic() ? "Все блоки уже построены" : "Вставьте размещённый чертёж";
                graphics.centeredText(font, Component.literal(empty), WIDTH / 2, LIST_Y + 20, MUTED);
            } else {
                boolean hasScroll = snap.materials().size() > VISIBLE_ROWS;
                int contentW = hasScroll ? LIST_W - 6 : LIST_W - 2;
                for (int r = 0; r < VISIBLE_ROWS; r++) {
                    int idx = scrollOffset + r;
                    if (idx >= snap.materials().size()) {
                        break;
                    }
                    MatterProjectorPayloads.MaterialRow row = snap.materials().get(idx);
                    int ry = LIST_Y + r * ROW_H;
                    boolean missing = row.inNetwork() < row.needed();
                    boolean canOrderOne =
                            missing && row.craftable() && snap.smartBuildLevel() >= 1 && snap.networkActive();
                    int rightEdge = LIST_X + contentW - (canOrderOne ? 21 : 4);
                    String cnt = formatCompact(row.inNetwork()) + "/" + formatCompact(row.needed());
                    int cntW = font.width(cnt);
                    graphics.text(font, cnt, rightEdge - cntW, ry + 4, missing ? RED : GREEN, false);
                    int nameX = LIST_X + 20;
                    int maxNameW = Math.max(24, rightEdge - cntW - nameX - 4);
                    graphics.text(
                            font, fit(row.item().getHoverName().getString(), maxNameW), nameX, ry + 4, TEXT, false);
                    if (canOrderOne) {
                        int bx = LIST_X + contentW - 18;
                        graphics.centeredText(font, Component.literal("+"), bx + 8, ry + 4, CYAN);
                    }
                }
            }
        }

        // Clean bottom telemetry strip above inventory (matches PipeEndpointScreen style!)
        String footer =
                SchematicLimits.blocksPerPulse(snap.speedLevel())
                        + " бл/"
                        + SchematicLimits.intervalTicks(snap.speedLevel())
                        + "т · Рад. "
                        + snap.maxRange()
                        + " · "
                        + snap.energyPerBlock()
                        + " FE/бл · Тайл "
                        + snap.tilingLevel()
                        + "/3";
        graphics.text(font, fit(footer, WIDTH - 16), 8, 148, snap.networkActive() ? GOLD : MUTED, false);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractTooltip(graphics, mouseX, mouseY);
        MatterProjectorPayloads.ProjectorSnapshotPayload snap = menu.getClientSnapshot();
        if (snap == null) {
            return;
        }
        int rx = mouseX - leftPos;
        int ry = mouseY - topPos;

        // Footer upgrade details tooltip
        if (rx >= 8 && rx < WIDTH - 8 && ry >= 146 && ry < 157) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal("Параметры Проектора (Контроллер)").withStyle(ChatFormatting.AQUA));
            lines.add(
                    Component.literal(
                                    "Скорость: ур. "
                                            + snap.speedLevel()
                                            + "/5 ("
                                            + SchematicLimits.blocksPerPulse(snap.speedLevel())
                                            + " бл. / "
                                            + SchematicLimits.intervalTicks(snap.speedLevel())
                                            + " т.)")
                            .withStyle(ChatFormatting.GRAY));
            lines.add(
                    Component.literal("Дальность: ур. " + snap.rangeLevel() + "/4 (" + snap.maxRange() + " бл.)")
                            .withStyle(ChatFormatting.GRAY));
            lines.add(
                    Component.literal("Шаблонирование: " + SchematicLimits.describeTilingLimit(snap.tilingLevel()))
                            .withStyle(snap.tilingLevel() > 0 ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY));
            lines.add(
                    Component.literal("Демонтаж и автодозаказ: " + (snap.smartBuildLevel() > 0 ? "Открыто" : "Закрыто"))
                            .withStyle(snap.smartBuildLevel() > 0 ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
            showTooltip(graphics, lines, mouseX, mouseY);
            return;
        }

        // Material row tooltip
        if (materialsTab && rx >= LIST_X && rx < LIST_X + LIST_W && ry >= LIST_Y && ry < LIST_Y + LIST_H) {
            int rowIdx = (ry - LIST_Y) / ROW_H;
            int idx = scrollOffset + rowIdx;
            if (idx >= 0 && idx < snap.materials().size()) {
                MatterProjectorPayloads.MaterialRow row = snap.materials().get(idx);
                List<Component> lines = new ArrayList<>();
                lines.add(row.item().getHoverName().copy().withStyle(ChatFormatting.WHITE));
                lines.add(
                        Component.literal(
                                        String.format(
                                                Locale.ROOT, "В сети: %,d / Нужно: %,d", row.inNetwork(), row.needed()))
                                .withStyle(
                                        row.inNetwork() >= row.needed() ? ChatFormatting.GREEN : ChatFormatting.RED));
                if (row.inNetwork() < row.needed()) {
                    if (!row.craftable()) {
                        lines.add(Component.literal("Нет шаблона автокрафта").withStyle(ChatFormatting.DARK_GRAY));
                    } else if (snap.smartBuildLevel() < 1) {
                        lines.add(
                                Component.literal("Откройте «Демонтаж и автодозаказ» в Контроллере")
                                        .withStyle(ChatFormatting.GOLD));
                    } else {
                        lines.add(Component.literal("Нажмите [+] чтобы заказать").withStyle(ChatFormatting.AQUA));
                    }
                }
                showTooltip(graphics, lines, mouseX, mouseY);
            }
        }
    }

    private void showTooltip(GuiGraphicsExtractor graphics, List<Component> lines, int mouseX, int mouseY) {
        graphics.setTooltipForNextFrame(
                font, lines.stream().flatMap(line -> font.split(line, 230).stream()).toList(), mouseX, mouseY);
    }

    private String fit(@Nullable String value, int maxWidth) {
        if (value == null) {
            return "";
        }
        if (font.width(value) <= maxWidth) {
            return value;
        }
        return font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width("…"))) + "…";
    }

    private static String resolveStatusLine(MatterProjectorPayloads.ProjectorSnapshotPayload snap) {
        if (!snap.networkActive()) {
            return "Подключите Проектор к активной сети";
        }
        if (!snap.blueprint().hasSchematic()) {
            return "Положите Чертёж в слот сверху";
        }
        if (!snap.blueprint().placed()) {
            return "Закрепите голограмму в мире (ПКМ чертежом)";
        }
        if (!snap.statusDetail().isEmpty()) {
            return snap.statusDetail();
        }
        return switch (snap.statusCode()) {
            case MatterProjectorBlockEntity.STATUS_BUILDING -> "Идёт материализация...";
            case MatterProjectorBlockEntity.STATUS_PAUSED -> "На паузе";
            case MatterProjectorBlockEntity.STATUS_WAITING_RESOURCES -> "Ожидание материалов в сети";
            case MatterProjectorBlockEntity.STATUS_WAITING_ENERGY -> "Недостаточно энергии FE";
            case MatterProjectorBlockEntity.STATUS_TILING_LOCKED -> "Шаблонирование закрыто в Контроллере";
            case MatterProjectorBlockEntity.STATUS_OUT_OF_RANGE -> "Схема вне радиуса проекции";
            case MatterProjectorBlockEntity.STATUS_COMPLETED -> "Постройка завершена!";
            default -> "Готов к запуску — нажмите «▶ Старт»";
        };
    }

    private static int statusColor(MatterProjectorPayloads.ProjectorSnapshotPayload snap) {
        if (!snap.networkActive() || !snap.blueprint().hasSchematic() || !snap.blueprint().placed()) {
            return GOLD;
        }
        return switch (snap.statusCode()) {
            case MatterProjectorBlockEntity.STATUS_BUILDING -> CYAN;
            case MatterProjectorBlockEntity.STATUS_COMPLETED -> GREEN;
            case MatterProjectorBlockEntity.STATUS_WAITING_RESOURCES,
                    MatterProjectorBlockEntity.STATUS_WAITING_ENERGY,
                    MatterProjectorBlockEntity.STATUS_PAUSED ->
                    GOLD;
            case MatterProjectorBlockEntity.STATUS_TILING_LOCKED, MatterProjectorBlockEntity.STATUS_OUT_OF_RANGE -> RED;
            default -> MUTED;
        };
    }

    private static String formatCompact(long value) {
        if (value >= 1_000_000L) {
            return String.format(Locale.ROOT, "%.1fM", value / 1_000_000.0);
        }
        if (value >= 10_000L) {
            return (value / 1_000L) + "k";
        }
        return Long.toString(value);
    }
}
