package io.github.c_like_900.simpleresourcenetwork.topology.client;

import io.github.c_like_900.simpleresourcenetwork.client.NetworkLinkerRenderer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Renders a temporary 15-second X-Ray 3D beacon and compact HUD compass pill when the player clicks «Показать в мире»
 * on any device in the Controller's Network Topology Map. Uses MC 26.2 {@link DrawableGizmoPrimitives} with {@code
 * alwaysOnTop = true} so the target block is unmistakably visible through walls and floors.
 */
public final class NetworkWaypointRenderer {
    public static final long DEFAULT_DURATION_MS = 15_000L;
    private static final double AUTO_ARRIVE_DISTANCE_SQ = 3.2 * 3.2;

    public record ActiveWaypoint(BlockPos pos, String dimension, String label, int color, long expiresAtMs) {}

    private static volatile @Nullable ActiveWaypoint active;

    private NetworkWaypointRenderer() {}

    public static void highlight(BlockPos pos, String dimension, String label, int color) {
        if (pos == null) {
            return;
        }
        active =
                new ActiveWaypoint(
                        pos.immutable(),
                        dimension == null ? "" : dimension,
                        label == null ? "" : label,
                        color == 0 ? 0xFF48E5FF : color,
                        System.currentTimeMillis() + DEFAULT_DURATION_MS);
    }

    public static void clear() {
        active = null;
    }

    public static @Nullable ActiveWaypoint getActive() {
        ActiveWaypoint wp = active;
        if (wp != null && System.currentTimeMillis() >= wp.expiresAtMs()) {
            active = null;
            return null;
        }
        return wp;
    }

    public static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        ActiveWaypoint wp = getActive();
        if (wp == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        String currentDim = mc.level.dimension().identifier().toString();
        if (!wp.dimension().isEmpty() && !wp.dimension().equals(currentDim)) {
            return;
        }
        Vec3 center = Vec3.atCenterOf(wp.pos());
        if (mc.player.position().distanceToSqr(center) <= AUTO_ARRIVE_DISTANCE_SQ) {
            active = null;
            return;
        }

        CameraRenderState camera = event.getLevelRenderState().cameraRenderState;
        if (camera == null) {
            return;
        }

        long now = System.currentTimeMillis();
        float pulse = 0.5f + 0.5f * (float) Math.sin(now * 0.009);
        int mainColor = wp.color();
        int brightColor = NetworkLinkerRenderer.getHighlightColor(mainColor);
        double pad = 0.03 + 0.045 * pulse;

        double x0 = wp.pos().getX() - pad;
        double y0 = wp.pos().getY() - pad;
        double z0 = wp.pos().getZ() - pad;
        double x1 = wp.pos().getX() + 1.0 + pad;
        double y1 = wp.pos().getY() + 1.0 + pad;
        double z1 = wp.pos().getZ() + 1.0 + pad;

        DrawableGizmoPrimitives primitives = new DrawableGizmoPrimitives();
        float lineW = 3.2f;

        // 12 wireframe edges of glowing X-ray cube
        addBoxWireframe(primitives, x0, y0, z0, x1, y1, z1, brightColor, lineW);
        // Glowing core orb at block center
        NetworkLinkerRenderer.renderSolidSphere(primitives, center, 0.14 + 0.04 * pulse, brightColor, true);
        // Vertical light beacon rising cleanly above the block
        Vec3 beaconTop = center.add(0, 7.5 + 1.5 * pulse, 0);
        NetworkLinkerRenderer.renderThickLine(primitives, center.add(0, 0.5, 0), beaconTop, mainColor, true);
        NetworkLinkerRenderer.renderSolidSphere(primitives, beaconTop, 0.11, brightColor, true);

        primitives.submit(event.getSubmitNodeCollector(), camera, true);
    }

    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        ActiveWaypoint wp = getActive();
        if (wp == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.screen() != null) {
            return;
        }
        long remainingSec = Math.max(1L, (wp.expiresAtMs() - System.currentTimeMillis() + 999L) / 1000L);
        String currentDim = mc.level.dimension().identifier().toString();
        String text;
        if (wp.dimension().isEmpty() || wp.dimension().equals(currentDim)) {
            int dist = (int) Math.round(mc.player.position().distanceTo(Vec3.atCenterOf(wp.pos())));
            text =
                    String.format(
                            Locale.ROOT,
                            "◎ %s · %d, %d, %d (%d бл.) · %dс",
                            wp.label(),
                            wp.pos().getX(),
                            wp.pos().getY(),
                            wp.pos().getZ(),
                            dist,
                            remainingSec);
        } else {
            text =
                    String.format(
                            Locale.ROOT,
                            "◎ %s · Другое измерение (%s: %d, %d, %d) · %dс",
                            wp.label(),
                            shortDimName(wp.dimension()),
                            wp.pos().getX(),
                            wp.pos().getY(),
                            wp.pos().getZ(),
                            remainingSec);
        }

        GuiGraphicsExtractor g = event.getGuiGraphics();
        Font font = mc.font;
        int sw = g.guiWidth();
        int w = Math.min(sw - 24, font.width(text) + 20);
        int h = 18;
        int x = (sw - w) / 2;
        int y = 10;
        g.fill(x, y, x + w, y + h, 0xD8121922);
        g.outline(x, y, w, h, wp.color());
        String fitted = font.plainSubstrByWidth(text, w - 12);
        g.text(font, Component.literal(fitted), x + (w - font.width(fitted)) / 2, y + 5, 0xFFEBF5FF, false);
    }

    private static void addBoxWireframe(
            DrawableGizmoPrimitives p,
            double x0,
            double y0,
            double z0,
            double x1,
            double y1,
            double z1,
            int color,
            float w) {
        p.addLine(new Vec3(x0, y0, z0), new Vec3(x1, y0, z0), color, w);
        p.addLine(new Vec3(x0, y1, z0), new Vec3(x1, y1, z0), color, w);
        p.addLine(new Vec3(x0, y0, z1), new Vec3(x1, y0, z1), color, w);
        p.addLine(new Vec3(x0, y1, z1), new Vec3(x1, y1, z1), color, w);

        p.addLine(new Vec3(x0, y0, z0), new Vec3(x0, y1, z0), color, w);
        p.addLine(new Vec3(x1, y0, z0), new Vec3(x1, y1, z0), color, w);
        p.addLine(new Vec3(x0, y0, z1), new Vec3(x0, y1, z1), color, w);
        p.addLine(new Vec3(x1, y0, z1), new Vec3(x1, y1, z1), color, w);

        p.addLine(new Vec3(x0, y0, z0), new Vec3(x0, y0, z1), color, w);
        p.addLine(new Vec3(x1, y0, z0), new Vec3(x1, y0, z1), color, w);
        p.addLine(new Vec3(x0, y1, z0), new Vec3(x0, y1, z1), color, w);
        p.addLine(new Vec3(x1, y1, z0), new Vec3(x1, y1, z1), color, w);
    }

    public static String shortDimName(String dimId) {
        if ("minecraft:overworld".equals(dimId)) {
            return "Обычный мир";
        }
        if ("minecraft:the_nether".equals(dimId)) {
            return "Нижний мир";
        }
        if ("minecraft:the_end".equals(dimId)) {
            return "Энд";
        }
        int colon = dimId.indexOf(':');
        return colon >= 0 ? dimId.substring(colon + 1) : dimId;
    }
}
