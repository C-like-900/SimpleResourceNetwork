package io.github.c_like_900.simpleresourcenetwork.monitor;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import io.github.c_like_900.simpleresourcenetwork.client.DisplayRenderTypes;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** A single anchor renders across the whole rectangle using only cached presentation data. */
public class MonitorRenderer implements BlockEntityRenderer<MonitorBlockEntity, MonitorRenderState> {
    // Small depth offsets keep the surface, bars, text and icons from fighting for the same plane.
    private static final float SURFACE_DEPTH = -.02f;
    private static final float BAR_TRACK_DEPTH = -.015f;
    private static final float BAR_FILL_DEPTH = -.01f;
    private static final int VIEW_DISTANCE_BLOCKS = 96;

    private static final int COLOR_SURFACE = 0xFF101820;
    private static final int COLOR_ACTIVE_HEADER = 0xFF173640;
    private static final int COLOR_INACTIVE_HEADER = 0xFF46282A;
    private static final int COLOR_ACTIVE_STATUS = 0xFF81EBEC;
    private static final int COLOR_INACTIVE_STATUS = 0xFFFFB0A0;
    private static final int COLOR_ALTERNATING_ROW = 0xFF17212A;
    private static final int COLOR_TEXT = 0xFFE7EDF3;
    private static final int COLOR_BAR_TRACK = 0xFF34424E;
    private static final int COLOR_ACTIVE_BAR = 0xFF42C9A0;
    private static final int COLOR_INACTIVE_BAR = 0xFFAB605B;
    private static final int COLOR_BTN_ON_BORDER = 0xFF42D69B;
    private static final int COLOR_BTN_ON_FILL = 0xFF153B30;
    private static final int COLOR_BTN_ON_BADGE = 0xFF6EF5BD;
    private static final int COLOR_BTN_OFF_BORDER = 0xFFD96459;
    private static final int COLOR_BTN_OFF_FILL = 0xFF381E21;
    private static final int COLOR_BTN_OFF_BADGE = 0xFFFF9B91;
    private static final int COLOR_BTN_ACTION_BORDER = 0xFF48BBE8;
    private static final int COLOR_BTN_ACTION_FILL = 0xFF173647;
    private static final int COLOR_BTN_ACTION_BADGE = 0xFF81EBEC;
    private static final int COLOR_BTN_PRESSED_BORDER = 0xFFA5FBFF;
    private static final int COLOR_BTN_PRESSED_FILL = 0xFF286C7A;

    private static final int FULL_BRIGHT = 0x00F000F0;
    private final Font font;
    private final ItemModelResolver itemModelResolver;

    public MonitorRenderer(BlockEntityRendererProvider.Context context) {
        font = context.font();
        itemModelResolver = context.itemModelResolver();
    }

    @Override
    public MonitorRenderState createRenderState() {
        return new MonitorRenderState();
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE_BLOCKS;
    }

    @Override
    public void extractRenderState(
            MonitorBlockEntity entity,
            MonitorRenderState state,
            float partialTick,
            Vec3 camera,
            ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderState.extractBase(entity, state, overlay);
        state.anchor = entity.isAnchor();
        state.width = entity.getPanelWidth();
        state.height = entity.getPanelHeight();
        state.scalePercent = entity.getSettings().scalePercent();
        state.facing = entity.getBlockState().getValue(MonitorBlock.FACING);
        state.snapshot = entity.getSnapshot();
        state.icons.clear();
        if (!state.anchor) {
            return;
        }
        for (MonitorSnapshot.Row row : state.snapshot.rows()) {
            ItemStackRenderState icon = new ItemStackRenderState();
            if (row.style() == MonitorSettings.ICON || row.isButton()) {
                ItemStack iconStack = MonitorSamples.iconStack(row.item());
                if (!iconStack.isEmpty()) {
                    itemModelResolver.updateForTopItem(
                            icon, iconStack, ItemDisplayContext.GUI, entity.getLevel(), null, 0);
                }
            }
            state.icons.add(icon);
        }
    }

    @Override
    public void submit(
            MonitorRenderState state, PoseStack poses, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!state.anchor) {
            return;
        }
        MonitorTextLayout.Layout layout =
                MonitorTextLayout.measure(
                        state.width,
                        state.height,
                        state.snapshot.rows().stream().mapToInt(MonitorRenderer::rowHeight).toArray(),
                        state.scalePercent);
        float visibleWidth = layout.width(), visibleHeight = layout.height();
        poses.pushPose();
        poses.translate(.5f, .5f, .5f);
        poses.mulPose(Axis.YP.rotationDegrees(-state.facing.toYRot()));
        poses.translate(-.47f, .47f, .506f);
        float scale = MonitorTextLayout.scale(state.scalePercent);
        poses.scale(scale, -scale, scale);
        quad(poses, collector, 0, 0, visibleWidth, visibleHeight, COLOR_SURFACE);
        quad(
                poses,
                collector,
                1,
                1,
                visibleWidth - 1,
                14,
                state.snapshot.active() ? COLOR_ACTIVE_HEADER : COLOR_INACTIVE_HEADER,
                BAR_TRACK_DEPTH);
        poses.translate(0, 0, .06f);
        text(
                poses,
                collector,
                state.snapshot.status(),
                4,
                3,
                visibleWidth - 8,
                state.snapshot.active() ? COLOR_ACTIVE_STATUS : COLOR_INACTIVE_STATUS);
        for (MonitorTextLayout.Cell cell : layout.cells()) {
            submitRow(state, poses, collector, cell);
        }
        if (layout.hidden() > 0) {
            text(
                    poses,
                    collector,
                    "Ещё строк: " + layout.hidden(),
                    layout.footerX(),
                    visibleHeight - 12,
                    layout.footerWidth(),
                    0xFF91A1AF);
        }
        poses.popPose();
    }

    private static int rowHeight(MonitorSnapshot.Row row) {
        return MonitorTextLayout.rowHeight(row.style(), row.isButton());
    }

    private void text(
            PoseStack poses, SubmitNodeCollector collector, String value, float x, float y, float width, int color) {
        if (font.width(value) > width) {
            value =
                    width < font.width("…")
                            ? font.plainSubstrByWidth(value, Math.max(0, (int) width))
                            : font.plainSubstrByWidth(value, Math.max(0, (int) width - font.width("…"))) + "…";
        }
        collector.submitText(
                poses,
                x,
                y,
                FormattedCharSequence.forward(value, Style.EMPTY),
                false,
                Font.DisplayMode.NORMAL,
                FULL_BRIGHT,
                color,
                0,
                0);
    }

    private static void quad(
            PoseStack poses, SubmitNodeCollector collector, float x1, float y1, float x2, float y2, int color) {
        quad(poses, collector, x1, y1, x2, y2, color, SURFACE_DEPTH);
    }

    private static void quad(
            PoseStack poses,
            SubmitNodeCollector collector,
            float x1,
            float y1,
            float x2,
            float y2,
            int color,
            float depth) {
        collector.submitCustomGeometry(
                poses,
                DisplayRenderTypes.SURFACE,
                (pose, vertices) -> {
                    vertices.addVertex(pose.pose(), x1, y1, depth).setColor(color);
                    vertices.addVertex(pose.pose(), x1, y2, depth).setColor(color);
                    vertices.addVertex(pose.pose(), x2, y2, depth).setColor(color);
                    vertices.addVertex(pose.pose(), x2, y1, depth).setColor(color);
                });
    }

    private void submitRow(
            MonitorRenderState state, PoseStack poses, SubmitNodeCollector collector, MonitorTextLayout.Cell cell) {
        int index = cell.row();
        MonitorSnapshot.Row row = state.snapshot.rows().get(index);
        float x = cell.x(), y = cell.y(), rowWidth = cell.width();
        if (row.isButton()) {
            submitButtonRow(state, poses, collector, cell, row, index);
            return;
        }
        if (index % 2 == 0) {
            quad(poses, collector, x - 2, y - 2, x + rowWidth + 2, y + cell.height() - 2, COLOR_ALTERNATING_ROW);
        }
        float textX = x;
        if (row.style() == MonitorSettings.ICON && index < state.icons.size() && !state.icons.get(index).isEmpty()) {
            poses.pushPose();
            poses.translate(x + 8, y + 6, .10f);
            poses.scale(14, -14, 14);
            // Flatten only the vertex Z depth into the display plane while keeping normals intact for GUI lighting.
            poses.last().pose().scale(1f, 1f, 0.01f);
            state.icons.get(index).submit(poses, collector, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
            poses.popPose();
            textX = x + 20;
        }
        String label = row.label().isEmpty() ? MonitorSamples.displayName(row.item()) : row.label();
        String line = label + ": " + row.value();
        text(poses, collector, line, textX, y, x + rowWidth - textX, COLOR_TEXT);
        if (row.style() == MonitorSettings.BAR) {
            quad(poses, collector, x, y + 11, x + rowWidth, y + 16, COLOR_BAR_TRACK, BAR_TRACK_DEPTH);
            float progressEnd = x + rowWidth * Math.clamp(row.progress(), 0, 1);
            if (progressEnd > x) {
                quad(
                        poses,
                        collector,
                        x,
                        y + 11,
                        progressEnd,
                        y + 16,
                        state.snapshot.active() ? COLOR_ACTIVE_BAR : COLOR_INACTIVE_BAR,
                        BAR_FILL_DEPTH);
            }
        } else if (row.style() == MonitorSettings.GRAPH) {
            submitSparklineGraph(poses, collector, x, y + 11, rowWidth, 17, row.sparkline(), state.snapshot.active());
        }
    }

    private static void submitSparklineGraph(
            PoseStack poses,
            SubmitNodeCollector collector,
            float x,
            float y,
            float w,
            float h,
            List<Integer> points,
            boolean active) {
        quad(poses, collector, x, y, x + w, y + h, 0xFF0D151E, BAR_TRACK_DEPTH);
        quad(poses, collector, x, y + h * 0.5f, x + w, y + h * 0.5f + 0.5f, 0xFF1D2D3D, BAR_FILL_DEPTH);
        if (points == null || points.isEmpty()) {
            return;
        }
        int n = points.size();
        int first = points.getFirst();
        int last = points.getLast();
        int barColor =
                !active ? COLOR_INACTIVE_BAR : (last > first ? 0xFF4BE394 : (last < first ? 0xFFFF6E66 : 0xFF4BE5FF));
        int fillColor = (barColor & 0x00FFFFFF) | 0x66000000;
        float step = (w - 2f) / Math.max(1, n);
        float gap = n > 12 ? 0.6f : 1.0f;
        for (int i = 0; i < n; i++) {
            float norm = Math.clamp(points.get(i) / 100f, 0f, 1f);
            float bh = Math.max(1.5f, norm * (h - 3f));
            float bx0 = x + 1f + i * step;
            float bx1 = Math.max(bx0 + 1f, bx0 + step - gap);
            float by0 = y + h - 1f - bh;
            float by1 = y + h - 1f;
            quad(poses, collector, bx0, by0, bx1, by1, fillColor, BAR_FILL_DEPTH);
            quad(poses, collector, bx0, by0, bx1, Math.min(by1, by0 + 1.5f), barColor, BAR_FILL_DEPTH + 0.002f);
        }
    }

    private void submitButtonRow(
            MonitorRenderState state,
            PoseStack poses,
            SubmitNodeCollector collector,
            MonitorTextLayout.Cell cell,
            MonitorSnapshot.Row row,
            int index) {
        float x = cell.x();
        float y = cell.y();
        float rowWidth = cell.width();
        float boxBottom = y + cell.height() - 3;

        int borderColor;
        int fillColor;
        int badgeColor;
        switch (row.buttonState()) {
            case MonitorSnapshot.BUTTON_PRESSED -> {
                borderColor = COLOR_BTN_PRESSED_BORDER;
                fillColor = COLOR_BTN_PRESSED_FILL;
                badgeColor = 0xFFFFFFFF;
            }
            case MonitorSnapshot.BUTTON_ON -> {
                borderColor = COLOR_BTN_ON_BORDER;
                fillColor = COLOR_BTN_ON_FILL;
                badgeColor = COLOR_BTN_ON_BADGE;
            }
            case MonitorSnapshot.BUTTON_ACTION -> {
                borderColor = COLOR_BTN_ACTION_BORDER;
                fillColor = COLOR_BTN_ACTION_FILL;
                badgeColor = COLOR_BTN_ACTION_BADGE;
            }
            default -> {
                borderColor = COLOR_BTN_OFF_BORDER;
                fillColor = COLOR_BTN_OFF_FILL;
                badgeColor = COLOR_BTN_OFF_BADGE;
            }
        }

        // Tactile glowing button frame + inner tile
        quad(poses, collector, x - 1, y - 1, x + rowWidth + 1, boxBottom, borderColor, BAR_TRACK_DEPTH);
        quad(poses, collector, x, y, x + rowWidth, boxBottom - 1, fillColor, BAR_FILL_DEPTH);

        float textX = x + 3;
        if (index < state.icons.size() && !state.icons.get(index).isEmpty()) {
            poses.pushPose();
            poses.translate(x + 9, y + 7.5f, .10f);
            poses.scale(12, -12, 12);
            poses.last().pose().scale(1f, 1f, 0.01f);
            state.icons.get(index).submit(poses, collector, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
            poses.popPose();
            textX = x + 19;
        }

        String badge = row.value();
        float badgeWidth = Math.min(rowWidth * 0.45f, font.width(badge));
        float badgeX = x + rowWidth - badgeWidth - 3;
        float labelWidth = Math.max(8, badgeX - textX - 4);
        String label = row.label().isEmpty() ? MonitorSamples.displayName(row.item()) : row.label();
        text(poses, collector, label, textX, y + 4, labelWidth, COLOR_TEXT);
        text(poses, collector, badge, badgeX, y + 4, badgeWidth + 2, badgeColor);
    }
}
