package io.github.c_like_900.simpleresourcenetwork.schematic.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintData;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintTransform;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicLimits;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicPayloads;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.Locale;

/**
 * Placement, Orientation, Y-Slice, and 3-Axis Pattern Tiling (3D-шаблонирование) configuration screen for a written
 * Blueprint item. Every change syncs live to the server so the in-world hologram updates instantaneously.
 */
public final class BlueprintConfigScreen extends Screen {
    private static final int WIDTH = 376;
    private static final int HEIGHT = 248;

    private BlueprintData data;
    private int left;
    private int top;

    private DarkButton rotateButton;
    private DarkButton mirrorButton;
    private DarkButton altMirrorXButton;
    private DarkButton altMirrorZButton;
    private DarkButton sliceToggleButton;

    public BlueprintConfigScreen(BlueprintData initialData) {
        super(Component.literal("Настройка чертежа и 3D-шаблонирования"));
        this.data = initialData;
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;

        // === Left Column: Position, Rotation, Mirror, Slice ===
        int lx = left + 12;
        int ly = top + 46;
        // Anchor X / Y / Z nudges
        nudgeRow(lx, ly, d -> updateData(data.withPlacement(data.anchorPos().offset(d, 0, 0), true)));
        nudgeRow(lx, ly + 22, d -> updateData(data.withPlacement(data.anchorPos().offset(0, d, 0), true)));
        nudgeRow(lx, ly + 44, d -> updateData(data.withPlacement(data.anchorPos().offset(0, 0, d), true)));

        rotateButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Поворот: " + data.transform().rotationLabel()),
                                        b -> {
                                            updateData(data.withTransform(data.transform().rotateClockwise()));
                                            refreshLabels();
                                        })
                                .bounds(lx, ly + 72, 152, 18)
                                .build());

        mirrorButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Зеркало: " + data.transform().mirrorLabel()),
                                        b -> {
                                            updateData(data.withTransform(data.transform().cycleMirror()));
                                            refreshLabels();
                                        })
                                .bounds(lx, ly + 94, 152, 18)
                                .build());

        // Y-slice controls
        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("−"),
                                b -> {
                                    int next = data.sliceY() <= 0 ? -1 : data.sliceY() - 1;
                                    updateData(data.withSliceY(next));
                                    refreshLabels();
                                })
                        .bounds(lx, ly + 118, 22, 18)
                        .build());
        sliceToggleButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        sliceLabel(),
                                        b -> {
                                            updateData(data.withSliceY(data.sliceY() < 0 ? 0 : -1));
                                            refreshLabels();
                                        })
                                .bounds(lx + 24, ly + 118, 104, 18)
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
                        .bounds(lx + 130, ly + 118, 22, 18)
                        .build());

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("Сменить .nbt"),
                                b -> {
                                    if (minecraft != null) {
                                        minecraft.gui.setScreen(
                                                new SchematicFilePickerScreen(false, BlockPos.ZERO, null));
                                    }
                                })
                        .bounds(lx, ly + 144, 74, 18)
                        .build());
        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("Убрать"),
                                b -> {
                                    updateData(data.withPlacement(BlockPos.ZERO, false));
                                    onClose();
                                })
                        .bounds(lx + 78, ly + 144, 74, 18)
                        .build());

        // === Right Column: 3-Axis Pattern Tiling (Шаблонирование по 3 осям) ===
        int rx = left + 180;
        int ry = top + 46;

        // X axis: -X and +X repeats
        stepper(rx + 28, ry, () -> adjustRepeat(Direction.WEST, -1), () -> adjustRepeat(Direction.WEST, 1));
        stepper(rx + 124, ry, () -> adjustRepeat(Direction.EAST, -1), () -> adjustRepeat(Direction.EAST, 1));
        // Y axis: -Y and +Y repeats
        stepper(rx + 28, ry + 22, () -> adjustRepeat(Direction.DOWN, -1), () -> adjustRepeat(Direction.DOWN, 1));
        stepper(rx + 124, ry + 22, () -> adjustRepeat(Direction.UP, -1), () -> adjustRepeat(Direction.UP, 1));
        // Z axis: -Z and +Z repeats
        stepper(rx + 28, ry + 44, () -> adjustRepeat(Direction.NORTH, -1), () -> adjustRepeat(Direction.NORTH, 1));
        stepper(rx + 124, ry + 44, () -> adjustRepeat(Direction.SOUTH, -1), () -> adjustRepeat(Direction.SOUTH, 1));

        // Gap / Overlap (-4..+16) per axis
        int gapY = ry + 74;
        miniStepper(rx + 14, gapY, () -> adjustGap(-1, 0, 0), () -> adjustGap(1, 0, 0));
        miniStepper(rx + 78, gapY, () -> adjustGap(0, -1, 0), () -> adjustGap(0, 1, 0));
        miniStepper(rx + 142, gapY, () -> adjustGap(0, 0, -1), () -> adjustGap(0, 0, 1));

        altMirrorXButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        altLabel("Чётн. X", data.transform().alternateMirrorX()),
                                        b -> {
                                            BlueprintTransform t = data.transform();
                                            updateData(
                                                    data.withTransform(
                                                            t.withAlternateMirrors(
                                                                    !t.alternateMirrorX(), t.alternateMirrorZ())));
                                            refreshLabels();
                                        })
                                .bounds(rx, ry + 100, 90, 18)
                                .build());
        altMirrorXButton.setTooltip(
                Tooltip.create(
                        Component.literal("Зеркалить каждую вторую копию вдоль оси X для симметричных узоров.")));

        altMirrorZButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        altLabel("Чётн. Z", data.transform().alternateMirrorZ()),
                                        b -> {
                                            BlueprintTransform t = data.transform();
                                            updateData(
                                                    data.withTransform(
                                                            t.withAlternateMirrors(
                                                                    t.alternateMirrorX(), !t.alternateMirrorZ())));
                                            refreshLabels();
                                        })
                                .bounds(rx + 94, ry + 100, 90, 18)
                                .build());
        altMirrorZButton.setTooltip(
                Tooltip.create(
                        Component.literal("Зеркалить каждую вторую копию вдоль оси Z для симметричных узоров.")));

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("Сбросить шаблон (1×1×1)"),
                                b -> {
                                    updateData(data.withTransform(data.transform().withoutTiling()));
                                    refreshLabels();
                                })
                        .bounds(rx, ry + 124, 184, 18)
                        .build());

        // Bottom close
        addRenderableWidget(
                DarkButton.builder(Component.literal("Готово"), b -> onClose())
                        .bounds(left + WIDTH - 94, top + HEIGHT - 28, 82, 18)
                        .build());
    }

    private void nudgeRow(int x, int y, java.util.function.IntConsumer mover) {
        addRenderableWidget(
                DarkButton.builder(Component.literal("-10"), b -> mover.accept(-10)).bounds(x + 48, y, 26, 18).build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("-1"), b -> mover.accept(-1)).bounds(x + 76, y, 22, 18).build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("+1"), b -> mover.accept(1)).bounds(x + 100, y, 22, 18).build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("+10"), b -> mover.accept(10)).bounds(x + 124, y, 28, 18).build());
    }

    private void stepper(int x, int y, Runnable dec, Runnable inc) {
        addRenderableWidget(DarkButton.builder(Component.literal("−"), b -> dec.run()).bounds(x, y, 18, 18).build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("+"), b -> inc.run()).bounds(x + 42, y, 18, 18).build());
    }

    private void miniStepper(int x, int y, Runnable dec, Runnable inc) {
        DarkButton minus =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("−"), b -> dec.run()).bounds(x, y, 14, 16).build());
        DarkButton plus =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("+"), b -> inc.run()).bounds(x + 30, y, 14, 16).build());
        Tooltip tip =
                Tooltip.create(
                        Component.literal(
                                "Зазор между копиями: 0 — вплотную, +N — интервал, -1 — общее перекрытие угловой"
                                        + " колонны!"));
        minus.setTooltip(tip);
        plus.setTooltip(tip);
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
        ClientPacketDistributor.sendToServer(new SchematicPayloads.BlueprintUpdatePayload(next));
    }

    private void refreshLabels() {
        if (rotateButton != null) {
            rotateButton.setMessage(Component.literal("Поворот: " + data.transform().rotationLabel()));
            mirrorButton.setMessage(Component.literal("Зеркало: " + data.transform().mirrorLabel()));
            altMirrorXButton.setMessage(altLabel("Чётн. X", data.transform().alternateMirrorX()));
            altMirrorZButton.setMessage(altLabel("Чётн. Z", data.transform().alternateMirrorZ()));
            sliceToggleButton.setMessage(sliceLabel());
        }
    }

    private Component sliceLabel() {
        return Component.literal(data.sliceY() < 0 ? "Срез Y: Все" : "Срез Y: " + (data.sliceY() + 1));
    }

    private static Component altLabel(String prefix, boolean on) {
        return Component.literal(prefix + ": " + (on ? "Зерк." : "Обыч."));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xB0101014);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, 0xFF21252C);
        graphics.outline(left, top, WIDTH, HEIGHT, 0xFF48C4D8);
        graphics.fill(left + 2, top + 2, left + WIDTH - 2, top + 22, 0xFF171B22);
        // Divider between left and right panels
        graphics.fill(left + 171, top + 28, left + 172, top + HEIGHT - 36, 0xFF394452);
        // Summary card at bottom-right
        graphics.fill(left + 180, top + 194, left + WIDTH - 12, top + 216, 0xFF161B22);
        graphics.outline(left + 180, top + 194, WIDTH - 192, 22, 0xFF435362);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        String header =
                "Чертёж «"
                        + data.schematicName()
                        + "» · модуль "
                        + data.sizeX()
                        + "×"
                        + data.sizeY()
                        + "×"
                        + data.sizeZ();
        graphics.text(
                font,
                Component.literal(font.plainSubstrByWidth(header, WIDTH - 24)),
                left + 12,
                top + 8,
                0xFF6CE4F5,
                false);

        int lx = left + 12;
        int ly = top + 32;
        graphics.text(font, Component.literal("Позиция и ориентация"), lx, ly, 0xFFE7BD6A, false);
        graphics.text(font, Component.literal("X: " + data.anchorPos().getX()), lx, ly + 19, 0xFFD0D8E0, false);
        graphics.text(font, Component.literal("Y: " + data.anchorPos().getY()), lx, ly + 41, 0xFFD0D8E0, false);
        graphics.text(font, Component.literal("Z: " + data.anchorPos().getZ()), lx, ly + 63, 0xFFD0D8E0, false);

        int rx = left + 180;
        int ry = top + 32;
        graphics.text(font, Component.literal("3D-Шаблонирование (все 3 оси)"), rx, ry, 0xFFD08BFF, false);

        BlueprintTransform t = data.transform();
        drawAxisCounters(graphics, rx, ry + 14, "X", t.repeatNegX(), t.repeatPosX());
        drawAxisCounters(graphics, rx, ry + 36, "Y", t.repeatNegY(), t.repeatPosY());
        drawAxisCounters(graphics, rx, ry + 58, "Z", t.repeatNegZ(), t.repeatPosZ());

        int gapY = ry + 88;
        graphics.text(
                font, Component.literal("Зазор / перекрытие (-1 = общий угол):"), rx, gapY - 11, 0xFF9BAAB8, false);
        drawGapValue(graphics, rx, gapY + 4, "X", t.gapX());
        drawGapValue(graphics, rx + 64, gapY + 4, "Y", t.gapY());
        drawGapValue(graphics, rx + 128, gapY + 4, "Z", t.gapZ());

        // Live total bounds + Controller tier requirement
        BlueprintTransform.TiledBounds bounds = data.tiledBounds();
        String line1 =
                String.format(
                        Locale.ROOT,
                        "Итого: %d×%d×%d · %,d бл. (%d×%d×%d мод.)",
                        bounds.totalX(),
                        bounds.totalY(),
                        bounds.totalZ(),
                        bounds.totalVolume(),
                        bounds.tilesX(),
                        bounds.tilesY(),
                        bounds.tilesZ());
        String tierHint = requiredTierHint(bounds);
        int tierColor = bounds.isTiled() ? 0xFFE7BD6A : 0xFF7BE8B0;
        graphics.text(
                font,
                Component.literal(font.plainSubstrByWidth(line1, WIDTH - 198)),
                left + 184,
                top + 197,
                0xFFEAF6FA,
                false);
        graphics.text(
                font,
                Component.literal(font.plainSubstrByWidth(tierHint, WIDTH - 198)),
                left + 184,
                top + 207,
                tierColor,
                false);

        graphics.text(
                font,
                Component.literal("В мире: Ctrl+Колесо — вытянуть грань"),
                left + 12,
                top + HEIGHT - 23,
                0xFF8C9AA8,
                false);

        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private void drawAxisCounters(GuiGraphicsExtractor g, int rx, int y, String axis, int neg, int pos) {
        g.text(font, Component.literal("-" + axis), rx + 2, y + 5, 0xFF8AB8CC, false);
        String ns = Integer.toString(neg);
        g.text(font, Component.literal(ns), rx + 48 + (20 - font.width(ns)) / 2, y + 5, 0xFFFFFFFF, false);
        g.text(font, Component.literal("+" + axis), rx + 98, y + 5, 0xFF8AB8CC, false);
        String ps = Integer.toString(pos);
        g.text(font, Component.literal(ps), rx + 144 + (20 - font.width(ps)) / 2, y + 5, 0xFFFFFFFF, false);
    }

    private void drawGapValue(GuiGraphicsExtractor g, int x, int y, String axis, int val) {
        g.text(font, Component.literal(axis), x + 2, y, 0xFF9BAAB8, false);
        String s = val > 0 ? ("+" + val) : Integer.toString(val);
        g.text(
                font,
                Component.literal(s),
                x + 29 + (16 - font.width(s)) / 2,
                y,
                val < 0 ? 0xFF7BE8B0 : 0xFFFFFFFF,
                false);
    }

    private static String requiredTierHint(BlueprintTransform.TiledBounds bounds) {
        if (!bounds.isTiled()) {
            return "Одиночный чертёж (работает без прокачки тайлинга)";
        }
        for (int lvl = 1; lvl <= 3; lvl++) {
            if (SchematicLimits.fitsTilingLimit(lvl, bounds)) {
                return "Требуется «Масштаб шаблонирования» ур. " + lvl + "+ в Контроллере";
            }
        }
        return "Превышает макс. лимит ур. 3 (192×192×192 / 524 288 бл.)!";
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
