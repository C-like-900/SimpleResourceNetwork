package io.github.c_like_900.simpleresourcenetwork.topology.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import io.github.c_like_900.simpleresourcenetwork.topology.NetworkTopologySnapshot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Hardware-accelerated GPU 3D renderer for the Controller's Network Topology Map using MC 26.2's native {@link
 * PictureInPictureRenderer}.
 *
 * <p>Performance architecture for locked 144 FPS:
 *
 * <ol>
 *   <li><b>FBO Texture Cache ({@link #textureIsReadyToBlit}):</b> when idle (camera/hover/selection unchanged), blits
 *       the cached GPU texture in 1 textured quad with zero 3D re-submission.
 *   <li><b>Real 3D Block Models with Viewport Frustum Culling:</b> renders actual Minecraft block models (preserving
 *       world facing/lit state) while skipping off-screen blocks in O(1).
 *   <li><b>Single Batched Conduit &amp; Overlay Pass:</b> renders all collapsed cable corridors as sleek 3D industrial
 *       pipes, wireless/dimensional links as glowing holographic beams, adaptive ground reference grid, and crisp
 *       selection/hover/heat-map wireframe boxes in one single batched {@code debugQuads} draw call.
 *   <li><b>Normal-Safe Z-Depth Compression:</b> scales vertex Z only so even 500-block networks at 4× zoom never clip
 *       the PiP orthographic near/far range while keeping directional 3D block shading crisp.
 * </ol>
 */
public final class Topology3DRenderer extends PictureInPictureRenderer<Topology3DRenderState> {
    private static final float MAX_CLIP_DEPTH = 450.0f;
    private static final float CABLE_OUTER_HALF = 0.175f;
    private static final float CABLE_CORE_HALF = 0.095f;
    private static final float CRAFT_OUTER_HALF = 0.165f;
    private static final float CRAFT_CORE_HALF = 0.090f;
    private static final float WIRELESS_BEAM_HALF = 0.075f;
    private static final float DIM_BEAM_HALF = 0.095f;

    private @Nullable Topology3DRenderState.RenderKey lastRenderedKey;

    @Override
    public Class<Topology3DRenderState> getRenderStateClass() {
        return Topology3DRenderState.class;
    }

    @Override
    protected boolean textureIsReadyToBlit(Topology3DRenderState state) {
        return lastRenderedKey != null && lastRenderedKey.equals(state.renderKey());
    }

    @Override
    protected float getTranslateY(int height, int guiScale) {
        return height / 2.0f;
    }

    @Override
    protected String getTextureLabel() {
        return "srn_topology_3d";
    }

    @Override
    protected void renderToTexture(Topology3DRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        lastRenderedKey = state.renderKey();
        Minecraft mc = Minecraft.getInstance();
        mc.gameRenderer.lighting().setupFor(Lighting.Entry.ITEMS_3D);

        Topology3DScene scene = state.scene();
        float guiScale = Math.max(1.0f, (float) mc.getWindow().getGuiScale());
        float zSquash = computeZSquash(guiScale * state.scale(), scene.maxRadius());

        poseStack.pushPose();
        // Compress ONLY vertex Z (keeping lighting normals strictly orthogonal) so large bases never clip ±1000.
        poseStack.last().pose().scale(1.0f, 1.0f, zSquash);
        poseStack.translate(state.panBlocksX(), state.panBlocksY(), 0.0f);
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0f + state.pitch()));
        poseStack.mulPose(Axis.YP.rotationDegrees(state.yaw()));
        poseStack.translate((float) -scene.centerX(), (float) -scene.centerY(), (float) -scene.centerZ());

        // Precompute view matrix & viewport half-extents in block units for fast O(1) frustum culling
        Matrix4f viewMatrix =
                buildViewMatrix(scene, state.yaw(), state.pitch(), state.panBlocksX(), state.panBlocksY());
        float invScale = 1.0f / Math.max(0.5f, state.scale());
        float halfVisX = (state.x1() - state.x0()) * 0.5f * invScale + 1.8f;
        float halfVisY = (state.y1() - state.y0()) * 0.5f * invScale + 1.8f;
        Vector4f scratch = new Vector4f();

        // 1. Render real 3D Minecraft block models for all visible devices
        var blockModels = mc.getModelManager().getBlockModelSet();
        BlockDisplayContext displayContext = BlockDisplayContext.create();
        BlockModelRenderState blockRenderState = new BlockModelRenderState();
        List<Topology3DScene.RenderBlock> visibleBlocks = new ArrayList<>(scene.blocks().size());

        for (Topology3DScene.RenderBlock rb : scene.blocks()) {
            BlockPos pos = rb.node().pos();
            scratch.set(pos.getX() + 0.5f, pos.getY() + 0.5f, pos.getZ() + 0.5f, 1.0f).mul(viewMatrix);
            if (Math.abs(scratch.x) > halfVisX || Math.abs(scratch.y) > halfVisY) {
                continue;
            }
            visibleBlocks.add(rb);

            blockRenderState.clear();
            var model = blockModels.get(rb.state());
            model.update(blockRenderState, rb.state(), displayContext, pos.asLong());
            if (blockRenderState.isEmpty()) {
                continue;
            }
            poseStack.pushPose();
            poseStack.translate(pos.getX(), pos.getY(), pos.getZ());
            blockRenderState.submit(poseStack, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }

        // 2. Single batched GPU draw call for floor blueprint grid, 3D conduit tubes, wireless beams, and highlight
        // boxes
        collector.submitCustomGeometry(
                poseStack,
                RenderTypes.debugQuads(),
                (pose, consumer) -> {
                    Matrix4f matrix = pose.pose();
                    drawAdaptiveFloorGrid(matrix, consumer, scene, state.topDown2D());

                    for (Topology3DScene.RenderConduit conduit : scene.conduits()) {
                        drawConduit(matrix, consumer, conduit);
                    }

                    if (state.showAccentFrames()) {
                        for (Topology3DScene.RenderBlock rb : visibleBlocks) {
                            BlockPos p = rb.node().pos();
                            int col = rb.accentColor();
                            drawWireframeBox(
                                    matrix,
                                    consumer,
                                    p.getX() - 0.03f,
                                    p.getY() - 0.03f,
                                    p.getZ() - 0.03f,
                                    p.getX() + 1.03f,
                                    p.getY() + 1.03f,
                                    p.getZ() + 1.03f,
                                    0.032f,
                                    col);
                            drawSolidBox(
                                    matrix,
                                    consumer,
                                    p.getX() - 0.01f,
                                    p.getY() - 0.01f,
                                    p.getZ() - 0.01f,
                                    p.getX() + 1.01f,
                                    p.getY() + 1.01f,
                                    p.getZ() + 1.01f,
                                    scaleAlpha(col, 0.24f));
                        }
                    }

                    // Hovered block cyan highlight box
                    if (state.hoveredNodeId() >= 0 && state.hoveredNodeId() != state.selectedNodeId()) {
                        Topology3DScene.RenderBlock hov = scene.blockById(state.hoveredNodeId());
                        if (hov != null) {
                            BlockPos p = hov.node().pos();
                            drawWireframeBox(
                                    matrix,
                                    consumer,
                                    p.getX() - 0.035f,
                                    p.getY() - 0.035f,
                                    p.getZ() - 0.035f,
                                    p.getX() + 1.035f,
                                    p.getY() + 1.035f,
                                    p.getZ() + 1.035f,
                                    0.028f,
                                    0xEE78F4FF);
                        }
                    }

                    // Selected block crisp bright wireframe + subtle glow
                    if (state.selectedNodeId() >= 0) {
                        Topology3DScene.RenderBlock sel = scene.blockById(state.selectedNodeId());
                        if (sel != null) {
                            BlockPos p = sel.node().pos();
                            drawWireframeBox(
                                    matrix,
                                    consumer,
                                    p.getX() - 0.035f,
                                    p.getY() - 0.035f,
                                    p.getZ() - 0.035f,
                                    p.getX() + 1.035f,
                                    p.getY() + 1.035f,
                                    p.getZ() + 1.035f,
                                    0.024f,
                                    0xEEFFFFFF);
                            drawSolidBox(
                                    matrix,
                                    consumer,
                                    p.getX() - 0.015f,
                                    p.getY() - 0.015f,
                                    p.getZ() - 0.015f,
                                    p.getX() + 1.015f,
                                    p.getY() + 1.015f,
                                    p.getZ() + 1.015f,
                                    0x2848E5FF);
                        }
                    }
                });

        poseStack.popPose();
    }

    /** Pure, unit-testable depth compression keeping clip Z safely inside MC 26.2's [-1000, +1000] PiP range. */
    public static float computeZSquash(float pixelScale, float maxRadius) {
        float maxExtent = Math.max(1.0f, pixelScale * (Math.max(1.0f, maxRadius) + 4.0f));
        return Math.min(1.0f, MAX_CLIP_DEPTH / maxExtent);
    }

    public static Matrix4f buildViewMatrix(
            Topology3DScene scene, float yaw, float pitch, float panBlocksX, float panBlocksY) {
        return new Matrix4f()
                .translate(panBlocksX, panBlocksY, 0.0f)
                .rotateX((float) Math.toRadians(180.0f + pitch))
                .rotateY((float) Math.toRadians(yaw))
                .translate((float) -scene.centerX(), (float) -scene.centerY(), (float) -scene.centerZ());
    }

    /** Exact 3D world-space to 2D GUI-pixel projection matching renderToTexture's matrix chain. */
    public static Vec3 projectToScreen(
            Vec3 worldPos,
            Topology3DScene scene,
            float yaw,
            float pitch,
            float panBlocksX,
            float panBlocksY,
            float scale,
            int x0,
            int y0,
            int x1,
            int y1) {
        Matrix4f m = buildViewMatrix(scene, yaw, pitch, panBlocksX, panBlocksY);
        Vector4f v = m.transform(new Vector4f((float) worldPos.x, (float) worldPos.y, (float) worldPos.z, 1.0f));
        double sx = (x0 + x1) * 0.5 + v.x * scale;
        double sy = (y0 + y1) * 0.5 + v.y * scale;
        return new Vec3(sx, sy, v.z);
    }

    /** Exact orthographic ray-AABB picking returning the closest front-most real 3D block under the cursor. */
    public static @Nullable Topology3DScene.RenderBlock pickBlock(
            double mouseX,
            double mouseY,
            Topology3DScene scene,
            float yaw,
            float pitch,
            float panBlocksX,
            float panBlocksY,
            float scale,
            int x0,
            int y0,
            int x1,
            int y1) {
        List<Topology3DScene.RenderBlock> hits =
                pickAllBlocksOnRay(mouseX, mouseY, scene, yaw, pitch, panBlocksX, panBlocksY, scale, x0, y0, x1, y1);
        return hits.isEmpty() ? null : hits.getFirst();
    }

    /** Returns every block intersected by the orthographic pick ray, sorted strictly front-to-back. */
    public static List<Topology3DScene.RenderBlock> pickAllBlocksOnRay(
            double mouseX,
            double mouseY,
            Topology3DScene scene,
            float yaw,
            float pitch,
            float panBlocksX,
            float panBlocksY,
            float scale,
            int x0,
            int y0,
            int x1,
            int y1) {
        if (mouseX < x0 || mouseX > x1 || mouseY < y0 || mouseY > y1 || scale <= 0.1f || scene.blocks().isEmpty()) {
            return List.of();
        }
        float vx = (float) ((mouseX - (x0 + x1) * 0.5) / scale);
        float vy = (float) ((mouseY - (y0 + y1) * 0.5) / scale);
        float rayHalf = Math.max(64.0f, scene.maxRadius() * 4.0f);

        Matrix4f inv = buildViewMatrix(scene, yaw, pitch, panBlocksX, panBlocksY).invert();
        Vector4f nearPt = inv.transform(new Vector4f(vx, vy, -rayHalf, 1.0f));
        Vector4f farPt = inv.transform(new Vector4f(vx, vy, rayHalf, 1.0f));
        double ox = nearPt.x;
        double oy = nearPt.y;
        double oz = nearPt.z;
        double dx = farPt.x - ox;
        double dy = farPt.y - oy;
        double dz = farPt.z - oz;

        record RayHit(Topology3DScene.RenderBlock block, double t) {}
        List<RayHit> hits = new ArrayList<>();
        for (Topology3DScene.RenderBlock rb : scene.blocks()) {
            BlockPos p = rb.node().pos();
            double t =
                    intersectAabb(
                            ox,
                            oy,
                            oz,
                            dx,
                            dy,
                            dz,
                            p.getX(),
                            p.getY(),
                            p.getZ(),
                            p.getX() + 1.0,
                            p.getY() + 1.0,
                            p.getZ() + 1.0);
            if (t >= 0.0) {
                hits.add(new RayHit(rb, t));
            }
        }
        if (hits.size() > 1) {
            hits.sort(Comparator.comparingDouble(RayHit::t));
        }
        List<Topology3DScene.RenderBlock> result = new ArrayList<>(hits.size());
        for (RayHit h : hits) {
            result.add(h.block());
        }
        return result;
    }

    private static void drawAdaptiveFloorGrid(
            Matrix4f matrix, VertexConsumer consumer, Topology3DScene scene, boolean topDown2D) {
        int pad = 3;
        int x0 = scene.minX() - pad;
        int x1 = scene.maxX() + 1 + pad;
        int z0 = scene.minZ() - pad;
        int z1 = scene.maxZ() + 1 + pad;
        int span = Math.max(x1 - x0, z1 - z0);
        int step = span <= 24 ? 1 : (span <= 56 ? 2 : (span <= 120 ? 4 : 8));
        // Align grid lines to clean multiples of step
        x0 = Math.floorDiv(x0, step) * step;
        z0 = Math.floorDiv(z0, step) * step;

        float y = scene.minY() - 0.02f;
        float lineHalf = topDown2D ? 0.028f : 0.022f;
        int minorCol = 0x4A2B4C6E;
        int majorCol = 0x803F709E;

        // Subtle translucent floor plate in 3D mode to ground the floating diorama cleanly
        if (!topDown2D) {
            emitHorizontalQuad(matrix, consumer, x0, z0, x1, z1, y - 0.01f, 0x22102235);
        }

        int lineGuard = 0;
        for (int x = x0; x <= x1 && lineGuard < 64; x += step, lineGuard++) {
            boolean major = (x % (step * 4)) == 0;
            emitHorizontalQuad(matrix, consumer, x - lineHalf, z0, x + lineHalf, z1, y, major ? majorCol : minorCol);
        }
        lineGuard = 0;
        for (int z = z0; z <= z1 && lineGuard < 64; z += step, lineGuard++) {
            boolean major = (z % (step * 4)) == 0;
            emitHorizontalQuad(matrix, consumer, x0, z - lineHalf, x1, z + lineHalf, y, major ? majorCol : minorCol);
        }
    }

    private static void drawConduit(Matrix4f matrix, VertexConsumer consumer, Topology3DScene.RenderConduit conduit) {
        Vec3 a = Vec3.atCenterOf(conduit.from());
        Vec3 b = Vec3.atCenterOf(conduit.to());
        switch (conduit.kind()) {
            case NetworkTopologySnapshot.EDGE_CRAFTING_CABLE -> {
                drawBeamPrism(matrix, consumer, a, b, CRAFT_CORE_HALF, 0xFF4BE896);
                drawJunctionCube(matrix, consumer, a, CRAFT_OUTER_HALF + 0.02f, 0xFF213C30);
                drawJunctionCube(matrix, consumer, b, CRAFT_OUTER_HALF + 0.02f, 0xFF213C30);
                drawBeamPrism(matrix, consumer, a, b, CRAFT_OUTER_HALF, 0x722A7A54);
            }
            case NetworkTopologySnapshot.EDGE_WIRELESS -> {
                drawDashedBeam(matrix, consumer, a, b, WIRELESS_BEAM_HALF, 0xCC48E5FF, 0.55);
                drawJunctionCube(matrix, consumer, a, 0.16f, 0xFF9DF7FF);
                drawJunctionCube(matrix, consumer, b, 0.16f, 0xFF9DF7FF);
            }
            case NetworkTopologySnapshot.EDGE_DIMENSIONAL -> {
                drawDashedBeam(matrix, consumer, a, b, DIM_BEAM_HALF, 0xDDCC80FF, 0.50);
                drawJunctionCube(matrix, consumer, a, 0.18f, 0xFFE9BDFF);
                drawJunctionCube(matrix, consumer, b, 0.18f, 0xFFE9BDFF);
            }
            default -> {
                // Physical SRN cable corridor: glowing cyan core wrapped in translucent slate-blue industrial sheath
                drawBeamPrism(matrix, consumer, a, b, CABLE_CORE_HALF, 0xFF42DCF8);
                drawJunctionCube(matrix, consumer, a, CABLE_OUTER_HALF + 0.02f, 0xFF2A3848);
                drawJunctionCube(matrix, consumer, b, CABLE_OUTER_HALF + 0.02f, 0xFF2A3848);
                drawBeamPrism(matrix, consumer, a, b, CABLE_OUTER_HALF, 0x782D5C7A);
            }
        }
    }

    private static void drawDashedBeam(
            Matrix4f matrix, VertexConsumer consumer, Vec3 a, Vec3 b, float halfWidth, int argb, double dashLength) {
        double dist = a.distanceTo(b);
        if (dist < 0.1) {
            return;
        }
        int segments = Math.clamp((int) Math.round(dist / dashLength), 1, 28);
        for (int i = 0; i < segments; i += 2) {
            double t0 = i / (double) segments;
            double t1 = Math.min(1.0, (i + 1) / (double) segments);
            Vec3 p0 = a.lerp(b, t0);
            Vec3 p1 = a.lerp(b, t1);
            drawBeamPrism(matrix, consumer, p0, p1, halfWidth, argb);
        }
    }

    private static void drawJunctionCube(Matrix4f matrix, VertexConsumer consumer, Vec3 c, float r, int argb) {
        drawSolidBox(
                matrix,
                consumer,
                (float) c.x - r,
                (float) c.y - r,
                (float) c.z - r,
                (float) c.x + r,
                (float) c.y + r,
                (float) c.z + r,
                argb);
    }

    private static void drawBeamPrism(
            Matrix4f matrix, VertexConsumer consumer, Vec3 a, Vec3 b, float halfWidth, int argb) {
        Vector3f dir = new Vector3f((float) (b.x - a.x), (float) (b.y - a.y), (float) (b.z - a.z));
        if (dir.lengthSquared() < 1e-6f) {
            return;
        }
        dir.normalize();
        Vector3f ref = Math.abs(dir.y) < 0.9f ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0);
        Vector3f u = new Vector3f(dir).cross(ref).normalize().mul(halfWidth);
        Vector3f v = new Vector3f(dir).cross(u).normalize().mul(halfWidth);

        Vector3f p0 = new Vector3f((float) a.x, (float) a.y, (float) a.z);
        Vector3f p1 = new Vector3f((float) b.x, (float) b.y, (float) b.z);

        Vector3f[] cA = {
            new Vector3f(p0).sub(u).sub(v),
            new Vector3f(p0).add(u).sub(v),
            new Vector3f(p0).add(u).add(v),
            new Vector3f(p0).sub(u).add(v)
        };
        Vector3f[] cB = {
            new Vector3f(p1).sub(u).sub(v),
            new Vector3f(p1).add(u).sub(v),
            new Vector3f(p1).add(u).add(v),
            new Vector3f(p1).sub(u).add(v)
        };

        for (int i = 0; i < 4; i++) {
            int next = (i + 1) & 3;
            emitDoubleSidedQuad(matrix, consumer, cA[i], cA[next], cB[next], cB[i], argb);
        }
    }

    private static void drawWireframeBox(
            Matrix4f matrix,
            VertexConsumer consumer,
            float x0,
            float y0,
            float z0,
            float x1,
            float y1,
            float z1,
            float r,
            int argb) {
        drawSolidBox(matrix, consumer, x0, y0 - r, z0 - r, x1, y0 + r, z0 + r, argb);
        drawSolidBox(matrix, consumer, x0, y1 - r, z0 - r, x1, y1 + r, z0 + r, argb);
        drawSolidBox(matrix, consumer, x0, y0 - r, z1 - r, x1, y0 + r, z1 + r, argb);
        drawSolidBox(matrix, consumer, x0, y1 - r, z1 - r, x1, y1 + r, z1 + r, argb);

        drawSolidBox(matrix, consumer, x0 - r, y0, z0 - r, x0 + r, y1, z0 + r, argb);
        drawSolidBox(matrix, consumer, x1 - r, y0, z0 - r, x1 + r, y1, z0 + r, argb);
        drawSolidBox(matrix, consumer, x0 - r, y0, z1 - r, x0 + r, y1, z1 + r, argb);
        drawSolidBox(matrix, consumer, x1 - r, y0, z1 - r, x1 + r, y1, z1 + r, argb);

        drawSolidBox(matrix, consumer, x0 - r, y0 - r, z0, x0 + r, y0 + r, z1, argb);
        drawSolidBox(matrix, consumer, x1 - r, y0 - r, z0, x1 + r, y0 + r, z1, argb);
        drawSolidBox(matrix, consumer, x0 - r, y1 - r, z0, x0 + r, y1 + r, z1, argb);
        drawSolidBox(matrix, consumer, x1 - r, y1 - r, z0, x1 + r, y1 + r, z1, argb);
    }

    private static void drawSolidBox(
            Matrix4f matrix,
            VertexConsumer consumer,
            float x0,
            float y0,
            float z0,
            float x1,
            float y1,
            float z1,
            int argb) {
        Vector3f v000 = new Vector3f(x0, y0, z0);
        Vector3f v100 = new Vector3f(x1, y0, z0);
        Vector3f v110 = new Vector3f(x1, y1, z0);
        Vector3f v010 = new Vector3f(x0, y1, z0);
        Vector3f v001 = new Vector3f(x0, y0, z1);
        Vector3f v101 = new Vector3f(x1, y0, z1);
        Vector3f v111 = new Vector3f(x1, y1, z1);
        Vector3f v011 = new Vector3f(x0, y1, z1);

        emitDoubleSidedQuad(matrix, consumer, v001, v101, v111, v011, argb);
        emitDoubleSidedQuad(matrix, consumer, v100, v000, v010, v110, argb);
        emitDoubleSidedQuad(matrix, consumer, v010, v011, v111, v110, argb);
        emitDoubleSidedQuad(matrix, consumer, v001, v000, v100, v101, argb);
        emitDoubleSidedQuad(matrix, consumer, v101, v100, v110, v111, argb);
        emitDoubleSidedQuad(matrix, consumer, v000, v001, v011, v010, argb);
    }

    private static void emitHorizontalQuad(
            Matrix4f matrix, VertexConsumer consumer, float x0, float z0, float x1, float z1, float y, int argb) {
        Vector3f a = new Vector3f(x0, y, z0);
        Vector3f b = new Vector3f(x0, y, z1);
        Vector3f c = new Vector3f(x1, y, z1);
        Vector3f d = new Vector3f(x1, y, z0);
        emitDoubleSidedQuad(matrix, consumer, a, b, c, d, argb);
    }

    private static void emitDoubleSidedQuad(
            Matrix4f matrix, VertexConsumer consumer, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int argb) {
        consumer.addVertex(matrix, a.x, a.y, a.z).setColor(argb);
        consumer.addVertex(matrix, b.x, b.y, b.z).setColor(argb);
        consumer.addVertex(matrix, c.x, c.y, c.z).setColor(argb);
        consumer.addVertex(matrix, d.x, d.y, d.z).setColor(argb);

        consumer.addVertex(matrix, d.x, d.y, d.z).setColor(argb);
        consumer.addVertex(matrix, c.x, c.y, c.z).setColor(argb);
        consumer.addVertex(matrix, b.x, b.y, b.z).setColor(argb);
        consumer.addVertex(matrix, a.x, a.y, a.z).setColor(argb);
    }

    private static double intersectAabb(
            double ox,
            double oy,
            double oz,
            double dx,
            double dy,
            double dz,
            double minX,
            double minY,
            double minZ,
            double maxX,
            double maxY,
            double maxZ) {
        double tMin = 0.0;
        double tMax = 1.0;

        double[][] axes = {{ox, dx, minX, maxX}, {oy, dy, minY, maxY}, {oz, dz, minZ, maxZ}};
        for (double[] axis : axes) {
            double o = axis[0];
            double d = axis[1];
            double lo = axis[2];
            double hi = axis[3];
            if (Math.abs(d) < 1e-8) {
                if (o < lo || o > hi) {
                    return -1.0;
                }
            } else {
                double invD = 1.0 / d;
                double t1 = (lo - o) * invD;
                double t2 = (hi - o) * invD;
                if (t1 > t2) {
                    double tmp = t1;
                    t1 = t2;
                    t2 = tmp;
                }
                tMin = Math.max(tMin, t1);
                tMax = Math.min(tMax, t2);
                if (tMin > tMax) {
                    return -1.0;
                }
            }
        }
        return tMin;
    }

    private static int scaleAlpha(int argb, float factor) {
        int a = Math.clamp(Math.round(((argb >>> 24) & 0xFF) * factor), 0, 255);
        return (a << 24) | (argb & 0x00FFFFFF);
    }
}
