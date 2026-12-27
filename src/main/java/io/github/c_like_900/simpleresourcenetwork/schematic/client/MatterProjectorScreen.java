package io.github.c_like_900.simpleresourcenetwork.schematic.client;

import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintData;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintTransform;
import io.github.c_like_900.simpleresourcenetwork.schematic.MatterProjectorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.schematic.MatterProjectorMenu;
import io.github.c_like_900.simpleresourcenetwork.schematic.MatterProjectorPayloads;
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
 * Container UI for the Matter Projector (Проектор материи): direct local `.nbt` file binding into the blueprint slot,
 * build playback controls, order/replace/missing/hologram toggles, live scrollable material checklist with 1-click
 * autocraft ordering, and Controller upgrade summary.
 */
public final class MatterProjectorScreen extends AbstractContainerScreen<MatterProjectorMenu> {
    public static final int WIDTH = 328;
    public static final int HEIGHT = 234;

    private static final int BG = 0xFF20242B;
    private static final int PANEL = 0xFF151920;
    private static final int BORDER = 0xFF425060;
    private static final int TEXT = 0xFFE6EDF5;
    private static final int MUTED = 0xFF8E9EAE;
    private static final int CYAN = 0xFF48E5FF;
    private static final int GOLD = 0xFFEAC256;
    private static final int GREEN = 0xFF66E896;
    private static final int RED = 0xFFFF7A6B;

    private static final int LIST_X = 156;
    private static final int LIST_Y = 42;
    private static final int LIST_W = 160;
    private static final int LIST_H = 100;
    private static final int ROW_H = 20;
    private static final int VISIBLE_ROWS = 5;

    private static final int INV_X = 76;
    private static final int INV_Y = 152;
    private static final int HOTBAR_Y = 210;

    private DarkButton pickFileButton;
    private DarkButton startButton;
    private DarkButton pauseButton;
    private DarkButton stopButton;
    private DarkButton orderButton;
    private DarkButton replaceButton;
    private DarkButton skipButton;
    private DarkButton hologramButton;
    private DarkButton orderAllButton;

    private int scrollOffset;

    public MatterProjectorScreen(MatterProjectorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    @Override
    protected void init() {
        super.init();

        pickFileButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(".nbt"),
                                        b -> {
                                            if (minecraft != null) {
                                                minecraft.gui.setScreen(
                                                        new SchematicFilePickerScreen(true, menu.getBlockPos(), this));
                                            }
                                        })
                                .bounds(leftPos + 35, topPos + 25, 38, 18)
                                .build());
        pickFileButton.setTooltip(
                Tooltip.create(
                        Component.literal("Выбрать локальный .nbt файл из schematics/ прямо для чертежа в слоте")));

        startButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("▶ Пуск"),
                                        b -> sendAction(MatterProjectorPayloads.ProjectorActionPayload.ACTION_START))
                                .bounds(leftPos + 12, topPos + 47, 42, 18)
                                .build());
        pauseButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("⏸"),
                                        b -> sendAction(MatterProjectorPayloads.ProjectorActionPayload.ACTION_PAUSE))
                                .bounds(leftPos + 57, topPos + 47, 42, 18)
                                .build());
        pauseButton.setTooltip(Tooltip.create(Component.literal("Пауза строительства")));
        stopButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("⏹ Стоп"),
                                        b -> sendAction(MatterProjectorPayloads.ProjectorActionPayload.ACTION_STOP))
                                .bounds(leftPos + 102, topPos + 47, 42, 18)
                                .build());
        stopButton.setTooltip(Tooltip.create(Component.literal("Сбросить текущий прогресс")));

        orderButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Слои"),
                                        b ->
                                                sendAction(
                                                        MatterProjectorPayloads.ProjectorActionPayload
                                                                .ACTION_CYCLE_ORDER))
                                .bounds(leftPos + 12, topPos + 97, 64, 18)
                                .build());
        replaceButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Воздух"),
                                        b ->
                                                sendAction(
                                                        MatterProjectorPayloads.ProjectorActionPayload
                                                                .ACTION_CYCLE_REPLACE))
                                .bounds(leftPos + 80, topPos + 97, 64, 18)
                                .build());
        skipButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Ждать"),
                                        b ->
                                                sendAction(
                                                        MatterProjectorPayloads.ProjectorActionPayload
                                                                .ACTION_TOGGLE_SKIP_MISSING))
                                .bounds(leftPos + 12, topPos + 119, 64, 18)
                                .build());
        hologramButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Голо: Вкл"),
                                        b ->
                                                sendAction(
                                                        MatterProjectorPayloads.ProjectorActionPayload
                                                                .ACTION_TOGGLE_HOLOGRAM))
                                .bounds(leftPos + 80, topPos + 119, 64, 18)
                                .build());

        orderAllButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Заказать всё"),
                                        b ->
                                                sendAction(
                                                        MatterProjectorPayloads.ProjectorActionPayload
                                                                .ACTION_ORDER_ALL_MISSING))
                                .bounds(leftPos + 234, topPos + 24, 82, 15)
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

        MatterProjectorPayloads.ProjectorSnapshotPayload snap = menu.getClientSnapshot();
        if (snap == null) {
            startButton.active = false;
            pauseButton.active = false;
            stopButton.active = false;
            orderAllButton.active = false;
            return;
        }

        boolean hasPlaced = snap.blueprint().hasSchematic() && snap.blueprint().placed();
        boolean building =
                snap.statusCode() == MatterProjectorBlockEntity.STATUS_BUILDING
                        || snap.statusCode() == MatterProjectorBlockEntity.STATUS_WAITING_RESOURCES
                        || snap.statusCode() == MatterProjectorBlockEntity.STATUS_WAITING_ENERGY;
        startButton.active = hasPlaced && snap.networkActive() && !building;
        pauseButton.active = building;
        stopButton.active = building || snap.statusCode() == MatterProjectorBlockEntity.STATUS_PAUSED;

        SchematicContent.BuildOrder order =
                snap.buildOrder() >= 0 && snap.buildOrder() < SchematicContent.BuildOrder.values().length
                        ? SchematicContent.BuildOrder.values()[snap.buildOrder()]
                        : SchematicContent.BuildOrder.LAYER_BY_LAYER;
        orderButton.setMessage(
                Component.literal(order == SchematicContent.BuildOrder.LAYER_BY_LAYER ? "Слои" : "Модули"));
        orderButton.setTooltip(
                Tooltip.create(
                        Component.literal(
                                "Порядок постройки: "
                                        + order.label()
                                        + "\n• По слоям — снизу вверх по всей схеме"
                                        + "\n• По модулям — копия за копией (для 3D-шаблонов)")));

        MatterProjectorBlockEntity.ReplaceMode replaceMode =
                MatterProjectorBlockEntity.ReplaceMode.byId(snap.replaceMode());
        String replaceShort =
                switch (replaceMode) {
                    case AIR_ONLY -> "Воздух";
                    case SOFT_BLOCKS -> "Мягкие";
                    case DISMANTLE -> "Разбор";
                };
        replaceButton.setMessage(Component.literal(replaceShort));
        String replaceNote =
                snap.smartBuildLevel() < 1
                        ? "Разбор мешающих блоков открывается в Контроллере («Демонтаж и автодозаказ»)."
                        : "В режиме «Разбирать в сеть» проектор убирает мешающие блоки в хранилище сети.";
        String replaceTip = "Режим замены: " + replaceMode.label() + "\n" + replaceNote;
        replaceButton.setTooltip(Tooltip.create(Component.literal(replaceTip)));

        skipButton.setMessage(Component.literal(snap.skipMissing() ? "Пропуск" : "Ждать"));
        skipButton.setTooltip(
                Tooltip.create(
                        Component.literal(
                                snap.skipMissing()
                                        ? "Нехватка материалов: пропускать и строить остальные блоки"
                                        : "Нехватка материалов: ждать появления ресурса в сети")));

        hologramButton.setMessage(Component.literal(snap.showHologram() ? "Голо: Вкл" : "Голо: Выкл"));

        int maxScroll = Math.max(0, snap.materials().size() - VISIBLE_ROWS);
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
                    Tooltip.create(Component.literal("Откройте в Контроллере улучшение «Демонтаж и автодозаказ»")));
        } else if (!anyMissingCraftable) {
            orderAllButton.setTooltip(
                    Tooltip.create(Component.literal("Нет недостающих материалов с настроенным автокрафтом")));
        } else {
            orderAllButton.setTooltip(
                    Tooltip.create(Component.literal("Заказать все недостающие материалы в автокрафте сети")));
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
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == GLFW_MOUSE_BUTTON_LEFT) {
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
                        int contentW = hasScroll ? LIST_W - 7 : LIST_W - 2;
                        int btnX = LIST_X + contentW - 18;
                        int btnY = LIST_Y + rowIdx * ROW_H + 3;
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

        // Main window
        graphics.fill(x, y, x + WIDTH, y + HEIGHT, BG);
        graphics.outline(x, y, WIDTH, HEIGHT, 0xFF48C4D8);
        graphics.fill(x + 1, y + 1, x + WIDTH - 1, y + 20, 0xFF161A22);

        // Left control panel
        graphics.fill(x + 8, y + 22, x + 148, y + 145, PANEL);
        graphics.outline(x + 8, y + 22, 140, 123, BORDER);

        // Blueprint slot frame (matches MatterProjectorMenu slot 0 at 14, 26)
        graphics.fill(x + 13, y + 25, x + 31, y + 43, 0xFF10151D);
        graphics.outline(x + 13, y + 25, 18, 18, CYAN);

        // Progress bar
        graphics.fill(x + 12, y + 69, x + 144, y + 80, 0xFF0E1218);
        graphics.outline(x + 12, y + 69, 132, 11, BORDER);
        MatterProjectorPayloads.ProjectorSnapshotPayload snap = menu.getClientSnapshot();
        if (snap != null && snap.totalCount() > 0) {
            float ratio = Math.clamp((float) snap.placedCount() / snap.totalCount(), 0f, 1f);
            int fillW = Math.round(130 * ratio);
            if (fillW > 0) {
                int barColor =
                        snap.statusCode() == MatterProjectorBlockEntity.STATUS_COMPLETED
                                ? 0xFF2FB872
                                : snap.statusCode() == MatterProjectorBlockEntity.STATUS_TILING_LOCKED
                                                || snap.statusCode() == MatterProjectorBlockEntity.STATUS_OUT_OF_RANGE
                                        ? 0xFFC94A3E
                                        : 0xFF29A9C9;
                graphics.fill(x + 13, y + 70, x + 13 + fillW, y + 79, barColor);
            }
        }

        // Right materials panel
        graphics.fill(x + 152, y + 22, x + 320, y + 145, PANEL);
        graphics.outline(x + 152, y + 22, 168, 123, BORDER);
        graphics.fill(x + LIST_X, y + LIST_Y, x + LIST_X + LIST_W, y + LIST_Y + LIST_H, 0xFF10141B);
        graphics.outline(x + LIST_X, y + LIST_Y, LIST_W, LIST_H, 0xFF33404E);

        if (snap != null && !snap.materials().isEmpty()) {
            boolean hasScroll = snap.materials().size() > VISIBLE_ROWS;
            int contentW = hasScroll ? LIST_W - 7 : LIST_W - 2;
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
                graphics.fill(rx, ry + 1, rx + contentW, ry + ROW_H - 1, rowBg);
                graphics.item(row.item(), rx + 2, ry + 2);

                boolean missing = row.inNetwork() < row.needed();
                boolean canOrderOne = missing && row.craftable() && snap.smartBuildLevel() >= 1 && snap.networkActive();
                if (canOrderOne) {
                    int bx = x + LIST_X + contentW - 18;
                    int by = ry + 3;
                    boolean bHover = mouseX >= bx && mouseX < bx + 16 && mouseY >= by && mouseY < by + 14;
                    graphics.fill(bx, by, bx + 16, by + 14, bHover ? 0xFF285569 : 0xFF1D3644);
                    graphics.outline(bx, by, 16, 14, bHover ? CYAN : 0xFF428EA8);
                }
            }
            if (hasScroll) {
                int barX = x + LIST_X + LIST_W - 5;
                graphics.fill(barX, y + LIST_Y + 2, barX + 3, y + LIST_Y + LIST_H - 2, 0xFF1C232D);
                int maxScroll = snap.materials().size() - VISIBLE_ROWS;
                int thumbH = Math.max(16, (LIST_H - 4) * VISIBLE_ROWS / snap.materials().size());
                int thumbY = y + LIST_Y + 2 + (int) ((LIST_H - 4 - thumbH) * (scrollOffset / (double) maxScroll));
                graphics.fill(barX, thumbY, barX + 3, thumbY + thumbH, CYAN);
            }
        }

        // Bottom side cards (left: upgrades, right: blueprint bounds)
        graphics.fill(x + 8, y + 151, x + 72, y + 227, PANEL);
        graphics.outline(x + 8, y + 151, 64, 76, BORDER);
        graphics.fill(x + 240, y + 151, x + 320, y + 227, PANEL);
        graphics.outline(x + 240, y + 151, 80, 76, BORDER);

        // Player inventory & hotbar frames
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int sx = x + INV_X + col * 18 - 1;
                int sy = y + INV_Y + row * 18 - 1;
                graphics.fill(sx, sy, sx + 18, sy + 18, 0xFF12161D);
                graphics.outline(sx, sy, 18, 18, BORDER);
            }
        }
        for (int col = 0; col < 9; col++) {
            int sx = x + INV_X + col * 18 - 1;
            int sy = y + HOTBAR_Y - 1;
            graphics.fill(sx, sy, sx + 18, sy + 18, 0xFF12161D);
            graphics.outline(sx, sy, 18, 18, BORDER);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        MatterProjectorPayloads.ProjectorSnapshotPayload snap = menu.getClientSnapshot();

        // Title bar
        graphics.text(font, Component.literal("Проектор материи"), 8, 6, CYAN, false);
        String netBadge = snap != null && snap.networkActive() ? "Сеть ✓" : "Нет сети";
        int netColor = snap != null && snap.networkActive() ? GREEN : RED;
        graphics.text(font, netBadge, WIDTH - 8 - font.width(netBadge), 6, netColor, false);

        if (snap == null) {
            graphics.text(font, "Синхронизация...", 14, 83, MUTED, false);
            return;
        }

        // Blueprint summary right of .nbt button
        BlueprintData bp = snap.blueprint();
        if (bp.hasSchematic()) {
            graphics.text(font, fit(bp.schematicName(), 68), 76, 25, TEXT, false);
            BlueprintTransform t = bp.transform();
            String sub =
                    t.isTiled()
                            ? ("×" + t.totalCopies() + " (" + t.tilesX() + "×" + t.tilesY() + "×" + t.tilesZ() + ")")
                            : (bp.sizeX() + "×" + bp.sizeY() + "×" + bp.sizeZ());
            graphics.text(font, fit(sub, 68), 76, 35, t.isTiled() ? GOLD : MUTED, false);
        } else {
            graphics.text(font, "Вставьте", 76, 25, MUTED, false);
            graphics.text(font, "чертёж", 76, 35, MUTED, false);
        }

        // Progress bar text
        String prog =
                snap.totalCount() > 0
                        ? String.format(
                                Locale.ROOT,
                                "%d / %d (%d%%)",
                                snap.placedCount(),
                                snap.totalCount(),
                                (int) Math.floor(100.0 * snap.placedCount() / snap.totalCount()))
                        : "Нет активного плана";
        graphics.centeredText(font, Component.literal(prog), 78, 71, 0xFFFFFFFF);

        // Status text
        String statusText = formatStatus(snap.statusCode(), snap.statusDetail());
        int statusColor = statusColor(snap.statusCode());
        graphics.text(font, fit(statusText, 132), 12, 84, statusColor, false);

        // Right materials header & rows
        String matTitle = "Материалы (" + snap.materials().size() + ")";
        graphics.text(font, matTitle, 156, 28, TEXT, false);

        if (snap.materials().isEmpty()) {
            String emptyMsg = bp.hasSchematic() ? "Все блоки уже построены" : "Выберите .nbt файл";
            graphics.centeredText(font, Component.literal(emptyMsg), LIST_X + LIST_W / 2, LIST_Y + 45, MUTED);
        } else {
            boolean hasScroll = snap.materials().size() > VISIBLE_ROWS;
            int contentW = hasScroll ? LIST_W - 7 : LIST_W - 2;
            for (int r = 0; r < VISIBLE_ROWS; r++) {
                int idx = scrollOffset + r;
                if (idx >= snap.materials().size()) {
                    break;
                }
                MatterProjectorPayloads.MaterialRow row = snap.materials().get(idx);
                int ry = LIST_Y + r * ROW_H;
                boolean missing = row.inNetwork() < row.needed();
                boolean canOrderOne = missing && row.craftable() && snap.smartBuildLevel() >= 1 && snap.networkActive();
                int rightEdge = LIST_X + contentW - (canOrderOne ? 21 : 4);
                String countStr = formatCompact(row.inNetwork()) + "/" + formatCompact(row.needed());
                int countW = font.width(countStr);
                int countCol = missing ? RED : GREEN;
                graphics.text(font, countStr, rightEdge - countW, ry + 6, countCol, false);

                int nameX = LIST_X + 22;
                int nameMaxW = Math.max(24, rightEdge - countW - nameX - 4);
                graphics.text(font, fit(row.item().getHoverName().getString(), nameMaxW), nameX, ry + 6, TEXT, false);

                if (canOrderOne) {
                    int bx = LIST_X + contentW - 18;
                    graphics.centeredText(font, Component.literal("+"), bx + 8, ry + 6, CYAN);
                }
            }
        }

        // Left bottom card: Controller upgrades
        graphics.text(font, "Контроллер", 12, 155, CYAN, false);
        graphics.text(font, "Скор: " + snap.speedLevel() + "/5", 12, 168, TEXT, false);
        graphics.text(font, "Рад: " + snap.maxRange() + "б", 12, 179, TEXT, false);
        graphics.text(
                font,
                snap.tilingLevel() > 0 ? ("Тайл: " + snap.tilingLevel() + "/3") : "Тайл: ×",
                12,
                190,
                snap.tilingLevel() > 0 ? GOLD : MUTED,
                false);
        graphics.text(
                font,
                snap.smartBuildLevel() > 0 ? "Авто: Вкл" : "Авто: ×",
                12,
                201,
                snap.smartBuildLevel() > 0 ? GREEN : MUTED,
                false);
        graphics.text(font, snap.energyPerBlock() + " FE/б", 12, 214, GOLD, false);

        // Right bottom card: Blueprint geometry
        graphics.text(font, "Чертёж", 244, 155, CYAN, false);
        if (bp.hasSchematic()) {
            BlueprintTransform.TiledBounds bounds = bp.tiledBounds();
            graphics.text(
                    font,
                    fit(bounds.totalX() + "×" + bounds.totalY() + "×" + bounds.totalZ(), 72),
                    244,
                    168,
                    TEXT,
                    false);
            graphics.text(font, fit(formatCompact(bounds.totalVolume()) + " объём", 72), 244, 179, MUTED, false);
            if (bp.placed()) {
                graphics.text(
                        font,
                        fit(bp.anchorPos().getX() + "," + bp.anchorPos().getY() + "," + bp.anchorPos().getZ(), 72),
                        244,
                        191,
                        GREEN,
                        false);
            } else {
                graphics.text(font, "Не размещён", 244, 191, RED, false);
            }
            boolean fitsTiling = SchematicLimits.fitsTilingLimit(snap.tilingLevel(), bp);
            if (!fitsTiling) {
                int req = SchematicLimits.requiredTilingLevel(bp);
                graphics.text(font, req > 0 ? ("Нуж.Тайл " + req) : "Велик!", 244, 205, RED, false);
            } else if (bp.transform().isTiled()) {
                graphics.text(font, "Тайл: ОК", 244, 205, GREEN, false);
            } else {
                graphics.text(font, "1 модуль", 244, 205, MUTED, false);
            }
        } else {
            graphics.text(font, "Пусто", 244, 170, MUTED, false);
            graphics.text(font, "ПКМ чертёж", 244, 186, MUTED, false);
            graphics.text(font, "в мире", 244, 197, MUTED, false);
        }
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

        // Status detail tooltip
        if (rx >= 12 && rx < 144 && ry >= 82 && ry < 95 && !snap.statusDetail().isEmpty()) {
            showTooltip(
                    graphics,
                    List.of(Component.literal(snap.statusDetail()).withColor(statusColor(snap.statusCode()))),
                    mouseX,
                    mouseY);
            return;
        }

        // Material row tooltip
        if (rx >= LIST_X && rx < LIST_X + LIST_W && ry >= LIST_Y && ry < LIST_Y + LIST_H) {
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
                        lines.add(
                                Component.literal("Нет шаблона автокрафта в сети").withStyle(ChatFormatting.DARK_GRAY));
                    } else if (snap.smartBuildLevel() < 1) {
                        lines.add(
                                Component.literal(
                                                "Автодозаказ закрыт — откройте «Демонтаж и автодозаказ» в Контроллере")
                                        .withStyle(ChatFormatting.GOLD));
                    } else {
                        lines.add(
                                Component.literal("Нажмите [+] справа, чтобы заказать недостающее в автокрафте")
                                        .withStyle(ChatFormatting.AQUA));
                    }
                }
                showTooltip(graphics, lines, mouseX, mouseY);
                return;
            }
        }

        // Left Controller upgrades card tooltip
        if (rx >= 8 && rx < 72 && ry >= 151 && ry < 227) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal("Улучшения Проектора (Контроллер)").withStyle(ChatFormatting.AQUA));
            lines.add(
                    Component.literal(
                                    "Скорость: ур. "
                                            + snap.speedLevel()
                                            + "/5 ("
                                            + SchematicLimits.blocksPerPulse(snap.speedLevel())
                                            + " бл. раз в "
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
        }
    }

    private void showTooltip(GuiGraphicsExtractor graphics, List<Component> lines, int mouseX, int mouseY) {
        graphics.setTooltipForNextFrame(
                font, lines.stream().flatMap(line -> font.split(line, 240).stream()).toList(), mouseX, mouseY);
    }

    private String fit(String value, int maxWidth) {
        if (value == null) {
            return "";
        }
        if (font.width(value) <= maxWidth) {
            return value;
        }
        return font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width("…"))) + "…";
    }

    private static String formatStatus(int status, @Nullable String detail) {
        if (detail != null && !detail.isEmpty()) {
            return detail;
        }
        return switch (status) {
            case MatterProjectorBlockEntity.STATUS_BUILDING -> "Идёт материализация...";
            case MatterProjectorBlockEntity.STATUS_PAUSED -> "Пауза";
            case MatterProjectorBlockEntity.STATUS_WAITING_RESOURCES -> "Ожидание материалов";
            case MatterProjectorBlockEntity.STATUS_WAITING_ENERGY -> "Недостаточно энергии FE";
            case MatterProjectorBlockEntity.STATUS_TILING_LOCKED -> "Шаблонирование заблокировано";
            case MatterProjectorBlockEntity.STATUS_OUT_OF_RANGE -> "Схема вне радиуса проекции";
            case MatterProjectorBlockEntity.STATUS_COMPLETED -> "Постройка завершена!";
            default -> "Готов к запуску";
        };
    }

    private static int statusColor(int status) {
        return switch (status) {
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
