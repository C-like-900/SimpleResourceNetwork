package io.github.c_like_900.simpleresourcenetwork.ponder;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Hardware-accelerated 3D isometric diorama renderer for Ponder scenes using MC 26.2's PictureInPictureRenderer.
 * Renders real Minecraft block models, moving 3D items, glowing energy/data beams with traveling pulses, selection
 * highlight boxes, and rising particles with exact 3D-to-2D projection parity for floating callout cards.
 */
public final class PonderDioramaRenderer extends PictureInPictureRenderer<PonderDioramaRenderState> {
    private static final float HIGHLIGHT_EDGE_RADIUS = 0.022f;

    @Override
    public Class<PonderDioramaRenderState> getRenderStateClass() {
        return PonderDioramaRenderState.class;
    }

    @Override
    protected boolean textureIsReadyToBlit(PonderDioramaRenderState state) {
        return false;
    }

    @Override
    protected float getTranslateY(int height, int guiScale) {
        return height / 2.0f;
    }

    @Override
    protected String getTextureLabel() {
        return "srn_ponder_diorama";
    }

    @Override
    protected void renderToTexture(PonderDioramaRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        Minecraft mc = Minecraft.getInstance();
        mc.gameRenderer.lighting().setupFor(Lighting.Entry.ITEMS_3D);

        PonderTimeline.Frame frame = state.frame();
        poseStack.pushPose();
        // Pure right-handed rotation converting MC world (+Y up, +Z front) to GUI ortho (+Y down, -Z front)
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0f + state.pitch()));
        poseStack.mulPose(Axis.YP.rotationDegrees(state.yaw()));
        poseStack.translate((float) -frame.centerX(), (float) -frame.centerY(), (float) -frame.centerZ());

        var blockModels = mc.getModelManager().getBlockModelSet();
        BlockDisplayContext displayContext = BlockDisplayContext.create();
        BlockModelRenderState blockRenderState = new BlockModelRenderState();

        // 1. Render all visible 3D blocks with their real models and smooth entry/exit offsets
        for (PonderTimeline.EvaluatedBlock block : frame.blocks()) {
            blockRenderState.clear();
            var model = blockModels.get(block.state());
            long seed = block.pos().asLong();
            model.update(blockRenderState, block.state(), displayContext, seed);
            if (blockRenderState.isEmpty()) {
                continue;
            }
            poseStack.pushPose();
            poseStack.translate(
                    block.pos().getX() + block.offsetX(),
                    block.pos().getY() + block.offsetY(),
                    block.pos().getZ() + block.offsetZ());
            if (block.alpha() < 0.99f) {
                float s = 0.72f + 0.28f * block.alpha();
                poseStack.translate(0.5f, 0.5f, 0.5f);
                poseStack.scale(s, s, s);
                poseStack.translate(-0.5f, -0.5f, -0.5f);
            }
            blockRenderState.submit(poseStack, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }

        // 2. Render moving and floating 3D items
        if (!frame.items().isEmpty()) {
            var itemResolver = mc.getItemModelResolver();
            ItemStackRenderState itemState = new ItemStackRenderState();
            for (PonderTimeline.EvaluatedItem item : frame.items()) {
                if (item.stack().isEmpty() || item.alpha() <= 0.02f) {
                    continue;
                }
                itemState.clear();
                itemResolver.updateForTopItem(itemState, item.stack(), ItemDisplayContext.FIXED, mc.level, null, 0);
                if (itemState.isEmpty()) {
                    continue;
                }
                float s = item.scale() * (0.65f + 0.35f * item.alpha());
                poseStack.pushPose();
                poseStack.translate((float) item.pos().x, (float) item.pos().y, (float) item.pos().z);
                poseStack.mulPose(Axis.YP.rotationDegrees(item.spinAngle()));
                poseStack.scale(s, s, s);
                itemState.submit(poseStack, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
                poseStack.popPose();
            }
        }

        // 3. Render volumetric glowing 3D beams, highlight frames, hovered block box, and particles
        boolean hasCustom =
                !frame.beams().isEmpty()
                        || !frame.highlights().isEmpty()
                        || !frame.particles().isEmpty()
                        || state.hoveredBlock() != null;
        if (hasCustom) {
            collector.submitCustomGeometry(
                    poseStack,
                    RenderTypes.debugQuads(),
                    (pose, consumer) -> {
                        Matrix4f matrix = pose.pose();
                        for (PonderTimeline.EvaluatedBeam beam : frame.beams()) {
                            drawVolumetricBeam(matrix, consumer, beam);
                        }
                        for (PonderTimeline.EvaluatedHighlight hl : frame.highlights()) {
                            drawWireframeBox(
                                    matrix,
                                    consumer,
                                    (float) hl.min().x - 0.02f,
                                    (float) hl.min().y - 0.02f,
                                    (float) hl.min().z - 0.02f,
                                    (float) hl.max().x + 0.02f,
                                    (float) hl.max().y + 0.02f,
                                    (float) hl.max().z + 0.02f,
                                    HIGHLIGHT_EDGE_RADIUS,
                                    scaleAlpha(hl.color(), hl.alpha()));
                            drawTranslucentBox(
                                    matrix,
                                    consumer,
                                    (float) hl.min().x - 0.01f,
                                    (float) hl.min().y - 0.01f,
                                    (float) hl.min().z - 0.01f,
                                    (float) hl.max().x + 0.01f,
                                    (float) hl.max().y + 0.01f,
                                    (float) hl.max().z + 0.01f,
                                    scaleAlpha(hl.color(), hl.alpha() * 0.16f));
                        }
                        if (state.hoveredBlock() != null) {
                            BlockPos hp = state.hoveredBlock();
                            int color = state.identifyMode() ? 0xFFFFFFFF : 0xAA88F2FF;
                            drawWireframeBox(
                                    matrix,
                                    consumer,
                                    hp.getX() - 0.025f,
                                    hp.getY() - 0.025f,
                                    hp.getZ() - 0.025f,
                                    hp.getX() + 1.025f,
                                    hp.getY() + 1.025f,
                                    hp.getZ() + 1.025f,
                                    0.026f,
                                    color);
                        }
                        for (PonderTimeline.EvaluatedParticle p : frame.particles()) {
                            float r = p.size() * 0.5f;
                            drawSolidBox(
                                    matrix,
                                    consumer,
                                    (float) p.pos().x - r,
                                    (float) p.pos().y - r,
                                    (float) p.pos().z - r,
                                    (float) p.pos().x + r,
                                    (float) p.pos().y + r,
                                    (float) p.pos().z + r,
                                    scaleAlpha(p.color(), p.alpha()));
                        }
                    });
        }

        poseStack.popPose();
    }

    /** Exact 3D world-space to 2D GUI-pixel projection matching renderToTexture's matrix chain. */
    public static Vec3 projectToScreen(
            Vec3 worldPos,
            PonderTimeline.Frame frame,
            float yaw,
            float pitch,
            float scale,
            int x0,
            int y0,
            int x1,
            int y1) {
        Matrix4f m = buildViewMatrix(frame, yaw, pitch);
        Vector4f v = m.transform(new Vector4f((float) worldPos.x, (float) worldPos.y, (float) worldPos.z, 1.0f));
        double sx = (x0 + x1) * 0.5 + v.x * scale;
        double sy = (y0 + y1) * 0.5 + v.y * scale;
        return new Vec3(sx, sy, v.z);
    }

    /** Exact orthographic ray-box intersection picking the closest non-baseplate visible block under the cursor. */
    public static @Nullable PonderTimeline.EvaluatedBlock pickBlock(
            double mouseX,
            double mouseY,
            PonderTimeline.Frame frame,
            float yaw,
            float pitch,
            float scale,
            int x0,
            int y0,
            int x1,
            int y1,
            boolean includeBasePlate) {
        if (mouseX < x0 || mouseX > x1 || mouseY < y0 || mouseY > y1 || scale <= 0.1f) {
            return null;
        }
        float vx = (float) ((mouseX - (x0 + x1) * 0.5) / scale);
        float vy = (float) ((mouseY - (y0 + y1) * 0.5) / scale);

        Matrix4f inv = buildViewMatrix(frame, yaw, pitch).invert();
        Vector4f nearPt = inv.transform(new Vector4f(vx, vy, -50.0f, 1.0f));
        Vector4f farPt = inv.transform(new Vector4f(vx, vy, 50.0f, 1.0f));
        double ox = nearPt.x;
        double oy = nearPt.y;
        double oz = nearPt.z;
        double dx = farPt.x - ox;
        double dy = farPt.y - oy;
        double dz = farPt.z - oz;

        PonderTimeline.EvaluatedBlock best = null;
        double bestT = Double.MAX_VALUE;
        for (PonderTimeline.EvaluatedBlock block : frame.blocks()) {
            if (!includeBasePlate && block.basePlate()) {
                continue;
            }
            double minX = block.pos().getX() + block.offsetX();
            double minY = block.pos().getY() + block.offsetY();
            double minZ = block.pos().getZ() + block.offsetZ();
            double t = intersectAabb(ox, oy, oz, dx, dy, dz, minX, minY, minZ, minX + 1.0, minY + 1.0, minZ + 1.0);
            if (t >= 0.0 && t < bestT) {
                bestT = t;
                best = block;
            }
        }
        return best;
    }

    private static Matrix4f buildViewMatrix(PonderTimeline.Frame frame, float yaw, float pitch) {
        return new Matrix4f()
                .rotateX((float) Math.toRadians(180.0f + pitch))
                .rotateY((float) Math.toRadians(yaw))
                .translate((float) -frame.centerX(), (float) -frame.centerY(), (float) -frame.centerZ());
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

    private static void drawVolumetricBeam(
            Matrix4f matrix, VertexConsumer consumer, PonderTimeline.EvaluatedBeam beam) {
        int outerColor = scaleAlpha(beam.color(), beam.alpha() * 0.72f);
        int coreColor = scaleAlpha(brighten(beam.color()), beam.alpha() * 0.95f);
        drawBeamPrism(matrix, consumer, beam.from(), beam.to(), beam.thickness() * 0.5f, outerColor);
        drawBeamPrism(matrix, consumer, beam.from(), beam.to(), beam.thickness() * 0.22f, coreColor);

        // Endpoint glowing spheres/nodes
        float nodeR = beam.thickness() * 0.9f;
        drawSolidBox(
                matrix,
                consumer,
                (float) beam.from().x - nodeR,
                (float) beam.from().y - nodeR,
                (float) beam.from().z - nodeR,
                (float) beam.from().x + nodeR,
                (float) beam.from().y + nodeR,
                (float) beam.from().z + nodeR,
                coreColor);
        drawSolidBox(
                matrix,
                consumer,
                (float) beam.to().x - nodeR,
                (float) beam.to().y - nodeR,
                (float) beam.to().z - nodeR,
                (float) beam.to().x + nodeR,
                (float) beam.to().y + nodeR,
                (float) beam.to().z + nodeR,
                coreColor);

        // Traveling bright data/energy pulse beads along the beam
        if (beam.pulses()) {
            for (int i = 0; i < 3; i++) {
                float p = (beam.phase() + i / 3.0f) % 1.0f;
                double px = beam.from().x + (beam.to().x - beam.from().x) * p;
                double py = beam.from().y + (beam.to().y - beam.from().y) * p;
                double pz = beam.from().z + (beam.to().z - beam.from().z) * p;
                float pr = beam.thickness() * 1.15f;
                drawSolidBox(
                        matrix,
                        consumer,
                        (float) px - pr,
                        (float) py - pr,
                        (float) pz - pr,
                        (float) px + pr,
                        (float) py + pr,
                        (float) pz + pr,
                        scaleAlpha(0xFFFFFFFF, beam.alpha()));
            }
        }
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
        // 4 X-edges
        drawSolidBox(matrix, consumer, x0, y0 - r, z0 - r, x1, y0 + r, z0 + r, argb);
        drawSolidBox(matrix, consumer, x0, y1 - r, z0 - r, x1, y1 + r, z0 + r, argb);
        drawSolidBox(matrix, consumer, x0, y0 - r, z1 - r, x1, y0 + r, z1 + r, argb);
        drawSolidBox(matrix, consumer, x0, y1 - r, z1 - r, x1, y1 + r, z1 + r, argb);
        // 4 Y-edges
        drawSolidBox(matrix, consumer, x0 - r, y0, z0 - r, x0 + r, y1, z0 + r, argb);
        drawSolidBox(matrix, consumer, x1 - r, y0, z0 - r, x1 + r, y1, z0 + r, argb);
        drawSolidBox(matrix, consumer, x0 - r, y0, z1 - r, x0 + r, y1, z1 + r, argb);
        drawSolidBox(matrix, consumer, x1 - r, y0, z1 - r, x1 + r, y1, z1 + r, argb);
        // 4 Z-edges
        drawSolidBox(matrix, consumer, x0 - r, y0 - r, z0, x0 + r, y0 + r, z1, argb);
        drawSolidBox(matrix, consumer, x1 - r, y0 - r, z0, x1 + r, y0 + r, z1, argb);
        drawSolidBox(matrix, consumer, x0 - r, y1 - r, z0, x0 + r, y1 + r, z1, argb);
        drawSolidBox(matrix, consumer, x1 - r, y1 - r, z0, x1 + r, y1 + r, z1, argb);
    }

    private static void drawTranslucentBox(
            Matrix4f matrix,
            VertexConsumer consumer,
            float x0,
            float y0,
            float z0,
            float x1,
            float y1,
            float z1,
            int argb) {
        drawSolidBox(matrix, consumer, x0, y0, z0, x1, y1, z1, argb);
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

        emitDoubleSidedQuad(matrix, consumer, v001, v101, v111, v011, argb); // +Z
        emitDoubleSidedQuad(matrix, consumer, v100, v000, v010, v110, argb); // -Z
        emitDoubleSidedQuad(matrix, consumer, v010, v011, v111, v110, argb); // +Y
        emitDoubleSidedQuad(matrix, consumer, v001, v000, v100, v101, argb); // -Y
        emitDoubleSidedQuad(matrix, consumer, v101, v100, v110, v111, argb); // +X
        emitDoubleSidedQuad(matrix, consumer, v000, v001, v011, v010, argb); // -X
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

    private static int scaleAlpha(int argb, float factor) {
        int a = Math.clamp(Math.round(((argb >>> 24) & 0xFF) * factor), 0, 255);
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    private static int brighten(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.min(255, ((argb >> 16) & 0xFF) + 75);
        int g = Math.min(255, ((argb >> 8) & 0xFF) + 75);
        int b = Math.min(255, (argb & 0xFF) + 75);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
