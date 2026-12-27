package io.github.c_like_900.simpleresourcenetwork.schematic.client;

import com.mojang.blaze3d.platform.InputConstants;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintData;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintItem;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintTransform;
import io.github.c_like_900.simpleresourcenetwork.schematic.ScannerSelectionData;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicFeature;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicLimits;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicPayloads;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/**
 * Clean, uncluttered 2-tab configuration screen for a written Blueprint:
 *
 * <ul>
 *   <li><b>Позиция:</b> X/Y/Z anchor nudging (Shift+click = ±10), 90° rotation, mirror, Y-slice, change `.nbt`, hide.
 *   <li><b>3D-Шаблон:</b> 3-axis extension (±X/±Y/±Z), gap/overlap (-4..+16), alternating mirror X/Z, and live total
 *       size + Controller tier requirement readout.
 * </ul>
 */
public final class BlueprintConfigScreen extends Screen {
    private static final int WIDTH = 276;
    private static final int HEIGHT = 212;

    private static final int BG = 0xFF20242B;
    private static final int PANEL = 0xFF151920;
    private static final int BORDER = 0xFF425060;
    private static final int CYAN = 0xFF48E5FF;
    private static final int GOLD = 0xFFEAC256;
    private static final int TEXT = 0xFFE6EDF5;
    private static final int MUTED = 0xFF8E9EAE;

    private BlueprintData data;
    private boolean tilingTab;
    private int left;
    private int top;

    private DarkButton rotateButton;
    private DarkButton mirrorButton;
    private DarkButton sliceToggleButton;
    private DarkButton altMirrorXButton;
    private DarkButton altMirrorZButton;

    public BlueprintConfigScreen(BlueprintData initialData) {
        super(Component.literal("Настройка чертежа"));
        this.data = initialData;
        this.tilingTab = initialData.transform().isTiled();
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        rotateButton = null;
        mirrorButton = null;
        sliceToggleButton = null;
        altMirrorXButton = null;
        altMirrorZButton = null;

        // 2-tab header is custom-drawn with bright cyan active highlight in extractBackground/extractRenderState

        if (!tilingTab) {
            initPositionTab();
        } else {
            initTilingTab();
        }
    }

    private void initPositionTab() {
        int x = left + 12;
        int y = top + 52;
        Tooltip shiftTip = Tooltip.create(Component.literal("Клик: ±1 блок · Shift+Клик: ±10 блоков"));
        axisRow(x, y, shiftTip, step -> updateData(data.withPlacement(data.anchorPos().offset(step, 0, 0), true)));
        axisRow(x, y + 22, shiftTip, step -> updateData(data.withPlacement(data.anchorPos().offset(0, step, 0), true)));
        axisRow(x, y + 44, shiftTip, step -> updateData(data.withPlacement(data.anchorPos().offset(0, 0, step), true)));

        rotateButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Поворот: " + data.transform().rotationLabel()),
                                        b -> {
                                            updateData(data.withTransform(data.transform().rotateClockwise()));
                                            refreshLabels();
                                        })
                                .bounds(x, y + 72, 124, 18)
                                .build());

        mirrorButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Зеркало: " + data.transform().mirrorLabel()),
                                        b -> {
                                            updateData(data.withTransform(data.transform().cycleMirror()));
                                            refreshLabels();
                                        })
                                .bounds(x + 128, y + 72, 124, 18)
                                .build());

        // Clean Y-slice row
        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("−"),
                                b -> {
                                    int next = data.sliceY() <= 0 ? -1 : data.sliceY() - 1;
                                    updateData(data.withSliceY(next));
                                    refreshLabels();
                                })
                        .bounds(x, y + 96, 26, 18)
                        .build());
        sliceToggleButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        sliceLabel(),
                                        b -> {
                                            updateData(data.withSliceY(data.sliceY() < 0 ? 0 : -1));
                                            refreshLabels();
                                        })
                                .bounds(x + 30, y + 96, 192, 18)
                                .build());
        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("+"),
                                b -> {
                                    int maxY = Math.max(0, data.tiledBounds().totalY() - 1);
                                    int next = data.sliceY() < 0 ? 0 : Math.min(maxY, data.sliceY() + 1);
                                    updateData(data.withSliceY(next));
                                    refreshLabels();
                                })
                        .bounds(x + 226, y + 96, 26, 18)
                        .build());

        // Clean bottom bar
        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("Сменить .nbt"),
                                b -> {
                                    if (minecraft != null) {
                                        minecraft.gui.setScreen(
                                                new BlueprintLibraryScreen(
                                                        ScannerSelectionData.EMPTY, false, BlockPos.ZERO, false));
                                    }
                                })
                        .bounds(x, top + 184, 86, 18)
                        .build());
        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("Скрыть"),
                                b -> {
                                    updateData(data.withPlacement(BlockPos.ZERO, false));
                                    onClose();
                                })
                        .bounds(x + 92, top + 184, 76, 18)
                        .build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("Готово"), b -> onClose())
                        .bounds(x + 174, top + 184, 78, 18)
                        .build());
    }

    private void initTilingTab() {
        int x = left + 12;
        int y = top + 50;

        // 3 axes: -Axis [−] [+]  |  +Axis [−] [+]
        repeatPair(x + 30, y, () -> adjustRepeat(Direction.WEST, -1), () -> adjustRepeat(Direction.WEST, 1));
        repeatPair(x + 162, y, () -> adjustRepeat(Direction.EAST, -1), () -> adjustRepeat(Direction.EAST, 1));

        repeatPair(x + 30, y + 22, () -> adjustRepeat(Direction.DOWN, -1), () -> adjustRepeat(Direction.DOWN, 1));
        repeatPair(x + 162, y + 22, () -> adjustRepeat(Direction.UP, -1), () -> adjustRepeat(Direction.UP, 1));

        repeatPair(x + 30, y + 44, () -> adjustRepeat(Direction.NORTH, -1), () -> adjustRepeat(Direction.NORTH, 1));
        repeatPair(x + 162, y + 44, () -> adjustRepeat(Direction.SOUTH, -1), () -> adjustRepeat(Direction.SOUTH, 1));

        // Gap/overlap row
        int gy = y + 74;
        Tooltip gapTip =
                Tooltip.create(
                        Component.literal(
                                "Зазор между копиями: 0 — вплотную, -1 — общая угловая колонна, +N — отступ"));
        gapStepper(x + 18, gy, gapTip, () -> adjustGap(-1, 0, 0), () -> adjustGap(1, 0, 0));
        gapStepper(x + 104, gy, gapTip, () -> adjustGap(0, -1, 0), () -> adjustGap(0, 1, 0));
        gapStepper(x + 190, gy, gapTip, () -> adjustGap(0, 0, -1), () -> adjustGap(0, 0, 1));

        // Mirror & Reset row
        int my = y + 98;
        altMirrorXButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        altLabel("Черед. X", data.transform().alternateMirrorX()),
                                        b -> {
                                            BlueprintTransform t = data.transform();
                                            updateData(
                                                    data.withTransform(
                                                            t.withAlternateMirrors(
                                                                    !t.alternateMirrorX(), t.alternateMirrorZ())));
                                            refreshLabels();
                                        })
                                .bounds(x, my, 82, 18)
                                .build());
        altMirrorZButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        altLabel("Черед. Z", data.transform().alternateMirrorZ()),
                                        b -> {
                                            BlueprintTransform t = data.transform();
                                            updateData(
                                                    data.withTransform(
                                                            t.withAlternateMirrors(
                                                                    t.alternateMirrorX(), !t.alternateMirrorZ())));
                                            refreshLabels();
                                        })
                                .bounds(x + 86, my, 82, 18)
                                .build());
        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("Сброс 1×1×1"),
                                b -> {
                                    updateData(data.withTransform(data.transform().withoutTiling()));
                                    rebuildWidgets();
                                })
                        .bounds(x + 172, my, 80, 18)
                        .build());

        addRenderableWidget(
                DarkButton.builder(Component.literal("Готово"), b -> onClose())
                        .bounds(x + 184, top + 184, 68, 18)
                        .build());
    }

    private void axisRow(int x, int y, Tooltip tip, java.util.function.IntConsumer mover) {
        DarkButton minus =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("−"), b -> mover.accept(isShiftHeld() ? -10 : -1))
                                .bounds(x + 68, y, 28, 18)
                                .build());
        DarkButton plus =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("+"), b -> mover.accept(isShiftHeld() ? 10 : 1))
                                .bounds(x + 224, y, 28, 18)
                                .build());
        minus.setTooltip(tip);
        plus.setTooltip(tip);
    }

    private void repeatPair(int x, int y, Runnable dec, Runnable inc) {
        addRenderableWidget(DarkButton.builder(Component.literal("−"), b -> dec.run()).bounds(x, y, 20, 18).build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("+"), b -> inc.run()).bounds(x + 56, y, 20, 18).build());
    }

    private void gapStepper(int x, int y, Tooltip tip, Runnable dec, Runnable inc) {
        DarkButton m =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("−"), b -> dec.run()).bounds(x, y, 16, 16).build());
        DarkButton p =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("+"), b -> inc.run()).bounds(x + 42, y, 16, 16).build());
        m.setTooltip(tip);
        p.setTooltip(tip);
    }

    private boolean isShiftHeld() {
        if (minecraft == null) {
            return false;
        }
        var w = minecraft.getWindow();
        return InputConstants.isKeyDown(w, GLFW.GLFW_KEY_LEFT_SHIFT)
                || InputConstants.isKeyDown(w, GLFW.GLFW_KEY_RIGHT_SHIFT);
    }

    private void adjustRepeat(Direction dir, int delta) {
        updateData(data.withTransform(data.transform().adjustRepeat(dir, delta)));
    }

    private void adjustGap(int dx, int dy, int dz) {
        BlueprintTransform t = data.transform();
        updateData(data.withTransform(t.withGaps(t.gapX() + dx, t.gapY() + dy, t.gapZ() + dz)));
    }

    private void updateData(BlueprintData next) {
        this.data = next;
        // Apply immediately on client held item so the hologram reacts with zero latency
        if (minecraft != null && minecraft.player != null) {
            ItemStack main = minecraft.player.getMainHandItem();
            if (main.is(SchematicFeature.BLUEPRINT.get())) {
                BlueprintItem.setData(main, next);
            } else if (minecraft.player.getOffhandItem().is(SchematicFeature.BLUEPRINT.get())) {
                BlueprintItem.setData(minecraft.player.getOffhandItem(), next);
            }
        }
        ClientPacketDistributor.sendToServer(new SchematicPayloads.BlueprintUpdatePayload(next));
    }

    private void refreshLabels() {
        if (rotateButton != null) {
            rotateButton.setMessage(Component.literal("Поворот: " + data.transform().rotationLabel()));
            mirrorButton.setMessage(Component.literal("Зеркало: " + data.transform().mirrorLabel()));
            sliceToggleButton.setMessage(sliceLabel());
        }
        if (altMirrorXButton != null) {
            altMirrorXButton.setMessage(altLabel("Черед. X", data.transform().alternateMirrorX()));
            altMirrorZButton.setMessage(altLabel("Черед. Z", data.transform().alternateMirrorZ()));
        }
    }

    private Component sliceLabel() {
        return Component.literal(data.sliceY() < 0 ? "Срез Y: Все слои" : "Срез Y: слой " + (data.sliceY() + 1));
    }

    private static Component altLabel(String prefix, boolean on) {
        return Component.literal(prefix + ": " + (on ? "Да" : "Нет"));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0 && event.y() >= top + 25 && event.y() < top + 42) {
            if (event.x() >= left + 12 && event.x() < left + 136) {
                if (tilingTab) {
                    tilingTab = false;
                    rebuildWidgets();
                }
                return true;
            }
            if (event.x() >= left + 140 && event.x() < left + 264) {
                if (!tilingTab) {
                    tilingTab = true;
                    rebuildWidgets();
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xB0101216);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, BG);
        graphics.outline(left, top, WIDTH, HEIGHT, 0xFF48C4D8);
        graphics.fill(left + 1, top + 1, left + WIDTH - 1, top + 20, 0xFF151921);

        drawTab(graphics, left + 12, top + 25, 124, 17, !tilingTab, mouseX, mouseY);
        drawTab(graphics, left + 140, top + 25, 124, 17, tilingTab, mouseX, mouseY);

        if (!tilingTab) {
            for (int i = 0; i < 3; i++) {
                int ry = top + 52 + i * 22;
                graphics.fill(left + 112, ry, left + 232, ry + 18, PANEL);
                graphics.outline(left + 112, ry, 120, 18, BORDER);
            }
        } else {
            graphics.fill(left + 12, top + 174, left + 190, top + 202, PANEL);
            graphics.outline(left + 12, top + 174, 178, 28, BORDER);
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
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        String header = data.schematicName() + " · " + data.sizeX() + "×" + data.sizeY() + "×" + data.sizeZ();
        graphics.text(
                font, Component.literal(font.plainSubstrByWidth(header, WIDTH - 24)), left + 12, top + 6, CYAN, false);

        String tileTitle =
                data.transform().isTiled() ? "3D-Шаблон (×" + data.transform().totalCopies() + ")" : "3D-Шаблон";
        graphics.centeredText(
                font, Component.literal("Позиция"), left + 12 + 62, top + 30, !tilingTab ? 0xFFFFFFFF : MUTED);
        graphics.centeredText(
                font, Component.literal(tileTitle), left + 140 + 62, top + 30, tilingTab ? 0xFFFFFFFF : MUTED);

        if (!tilingTab) {
            int x = left + 12;
            int y = top + 52;
            graphics.text(font, Component.literal("Ось X"), x + 4, y + 5, TEXT, false);
            graphics.text(font, Component.literal("Ось Y"), x + 4, y + 27, TEXT, false);
            graphics.text(font, Component.literal("Ось Z"), x + 4, y + 49, TEXT, false);
            graphics.centeredText(
                    font, Component.literal(Integer.toString(data.anchorPos().getX())), left + 172, y + 5, 0xFFFFFFFF);
            graphics.centeredText(
                    font, Component.literal(Integer.toString(data.anchorPos().getY())), left + 172, y + 27, 0xFFFFFFFF);
            graphics.centeredText(
                    font, Component.literal(Integer.toString(data.anchorPos().getZ())), left + 172, y + 49, 0xFFFFFFFF);
        } else {
            int x = left + 12;
            int y = top + 50;
            BlueprintTransform t = data.transform();
            drawRepeatRow(graphics, x, y, "X", t.repeatNegX(), t.repeatPosX());
            drawRepeatRow(graphics, x, y + 22, "Y", t.repeatNegY(), t.repeatPosY());
            drawRepeatRow(graphics, x, y + 44, "Z", t.repeatNegZ(), t.repeatPosZ());

            int gy = y + 74;
            graphics.text(font, Component.literal("Зазор / перекрытие (-1 = общий столб):"), x, gy - 10, MUTED, false);
            drawGap(graphics, x, gy + 4, "X", t.gapX());
            drawGap(graphics, x + 86, gy + 4, "Y", t.gapY());
            drawGap(graphics, x + 172, gy + 4, "Z", t.gapZ());

            BlueprintTransform.TiledBounds bounds = data.tiledBounds();
            String line1 =
                    String.format(
                            Locale.ROOT,
                            "Итого: %d×%d×%d (%,d бл.)",
                            bounds.totalX(),
                            bounds.totalY(),
                            bounds.totalZ(),
                            bounds.totalVolume());
            int reqLv = SchematicLimits.requiredTilingLevel(data);
            String line2 =
                    reqLv == 0
                            ? "Одиночный модуль (без тайлинга)"
                            : reqLv > 0 ? ("Нужен Тайлинг ур. " + reqLv + "+ в Контроллере") : "Превышен макс. лимит!";
            int line2Color = reqLv == 0 ? 0xFF66E896 : reqLv > 0 ? GOLD : 0xFFFF7A6B;
            graphics.text(
                    font, Component.literal(font.plainSubstrByWidth(line1, 170)), left + 16, top + 178, TEXT, false);
            graphics.text(
                    font,
                    Component.literal(font.plainSubstrByWidth(line2, 170)),
                    left + 16,
                    top + 190,
                    line2Color,
                    false);
        }

        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private void drawRepeatRow(GuiGraphicsExtractor g, int x, int y, String axis, int neg, int pos) {
        g.text(font, Component.literal("-" + axis), x + 4, y + 5, 0xFF8AB8CC, false);
        g.centeredText(font, Component.literal(Integer.toString(neg)), x + 68, y + 5, 0xFFFFFFFF);
        g.text(font, Component.literal("+" + axis), x + 136, y + 5, 0xFF8AB8CC, false);
        g.centeredText(font, Component.literal(Integer.toString(pos)), x + 200, y + 5, 0xFFFFFFFF);
    }

    private void drawGap(GuiGraphicsExtractor g, int x, int y, String axis, int val) {
        g.text(font, Component.literal(axis), x + 2, y, MUTED, false);
        String s = val > 0 ? ("+" + val) : Integer.toString(val);
        g.centeredText(font, Component.literal(s), x + 47, y, val < 0 ? 0xFF66E896 : 0xFFFFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
