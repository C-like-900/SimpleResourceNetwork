package io.github.c_like_900.simpleresourcenetwork.capsule.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleMath;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleSerializer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Hardware-accelerated GPU 3D renderer for Quantum Capsule contents using MC 26.2's native {@link
 * PictureInPictureRenderer}. Renders real Minecraft 3D block models with FBO texture caching, Y-layer slicing, live
 * rotation, holographic containment grid, and click-to-highlight selection boxes.
 */
public final class Capsule3DRenderer extends PictureInPictureRenderer<Capsule3DRenderState> {
    private static final float MAX_CLIP_DEPTH = 450.0f;

    private @Nullable Capsule3DRenderState.RenderKey lastRenderedKey;

    @Override
    public Class<Capsule3DRenderState> getRenderStateClass() {
        return Capsule3DRenderState.class;
    }

    @Override
    protected boolean textureIsReadyToBlit(Capsule3DRenderState state) {
        return lastRenderedKey != null && lastRenderedKey.equals(state.renderKey());
    }

    @Override
    protected float getTranslateY(int height, int guiScale) {
        return height / 2.0f;
    }

    @Override
    protected String getTextureLabel() {
        return "srn_quantum_capsule_3d";
    }

    @Override
    protected void renderToTexture(Capsule3DRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        lastRenderedKey = state.renderKey();
        Minecraft mc = Minecraft.getInstance();
        mc.gameRenderer.lighting().setupFor(Lighting.Entry.ITEMS_3D);

        QuantumCapsuleSerializer.DecodedCapsule capsule = state.capsule();
        if (capsule.isEmpty()) {
            return;
        }

        int rotSteps = state.rotationSteps();
        Rotation mcRot = QuantumCapsuleSerializer.toMinecraftRotation(rotSteps);
        int rotSX = QuantumCapsuleMath.rotatedSizeX(capsule.sizeX(), capsule.sizeZ(), rotSteps);
        int rotSY = capsule.sizeY();
        int rotSZ = QuantumCapsuleMath.rotatedSizeZ(capsule.sizeX(), capsule.sizeZ(), rotSteps);

        float centerX = rotSX * 0.5f;
        float centerY = rotSY * 0.5f;
        float centerZ = rotSZ * 0.5f;
        float maxRadius = (float) Math.sqrt(rotSX * rotSX + rotSY * rotSY + rotSZ * rotSZ) * 0.5f + 2.0f;
        float guiScale = Math.max(1.0f, (float) mc.getWindow().getGuiScale());
        float zSquash = Math.min(1.0f, MAX_CLIP_DEPTH / Math.max(1.0f, guiScale * state.scale() * (maxRadius + 3.0f)));

        poseStack.pushPose();
        poseStack.last().pose().scale(1.0f, 1.0f, zSquash);
        poseStack.translate(state.panBlocksX(), state.panBlocksY(), 0.0f);
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0f + state.pitch()));
        poseStack.mulPose(Axis.YP.rotationDegrees(state.yaw()));
        poseStack.translate(-centerX, -centerY, -centerZ);

        var blockModels = mc.getModelManager().getBlockModelSet();
        BlockDisplayContext displayContext = BlockDisplayContext.create();
        BlockModelRenderState modelRenderState = new BlockModelRenderState();
        String highlightId = state.highlightedBlockId();
        int maxY = state.maxSliceY();

        List<BlockPos> highlightedPositions = new ArrayList<>();
        List<BlockPos> bePositions = new ArrayList<>();

        for (QuantumCapsuleSerializer.CapturedBlock block : capsule.blocks()) {
            if (block.y() > maxY) {
                continue;
            }
            int[] rot =
                    QuantumCapsuleMath.rotateLocal(
                            block.x(), block.y(), block.z(), capsule.sizeX(), capsule.sizeZ(), rotSteps);
            BlockState rotatedState = block.state().rotate(mcRot);
            int rx = rot[0];
            int ry = rot[1];
            int rz = rot[2];

            String blockId = BuiltInRegistries.BLOCK.getKey(rotatedState.getBlock()).toString();
            if (!highlightId.isEmpty() && highlightId.equals(blockId)) {
                highlightedPositions.add(new BlockPos(rx, ry, rz));
            }
            if (block.blockEntityTag() != null) {
                bePositions.add(new BlockPos(rx, ry, rz));
            }

            modelRenderState.clear();
            var model = blockModels.get(rotatedState);
            model.update(modelRenderState, rotatedState, displayContext, BlockPos.asLong(rx, ry, rz));
            if (modelRenderState.isEmpty()) {
                continue;
            }
            poseStack.pushPose();
            poseStack.translate(rx, ry, rz);
            modelRenderState.submit(poseStack, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }

        // Single batched custom geometry pass: base platform grid, containment bounding box, BE accents, highlights
        collector.submitCustomGeometry(
                poseStack,
                RenderTypes.debugQuads(),
                (pose, consumer) -> {
                    Matrix4f m = pose.pose();
                    drawPlatformGrid(m, consumer, rotSX, rotSZ);
                    drawWireframeBox(
                            m,
                            consumer,
                            -0.02f,
                            -0.02f,
                            -0.02f,
                            rotSX + 0.02f,
                            rotSY + 0.02f,
                            rotSZ + 0.02f,
                            0.018f,
                            0x8862D5FF);

                    // Subtle violet accent corners on blocks carrying saved BlockEntity NBT
                    for (BlockPos p : bePositions) {
                        drawWireframeBox(
                                m,
                                consumer,
                                p.getX() - 0.015f,
                                p.getY() - 0.015f,
                                p.getZ() - 0.015f,
                                p.getX() + 1.015f,
                                p.getY() + 1.015f,
                                p.getZ() + 1.015f,
                                0.016f,
                                0x99C084FC);
                    }

                    // Bright cyan highlight for sidebar-selected block type
                    for (BlockPos p : highlightedPositions) {
                        drawWireframeBox(
                                m,
                                consumer,
                                p.getX() - 0.03f,
                                p.getY() - 0.03f,
                                p.getZ() - 0.03f,
                                p.getX() + 1.03f,
                                p.getY() + 1.03f,
                                p.getZ() + 1.03f,
                                0.028f,
                                0xEE5BF2FF);
                        drawSolidBox(
                                m,
                                consumer,
                                p.getX() - 0.01f,
                                p.getY() - 0.01f,
                                p.getZ() - 0.01f,
                                p.getX() + 1.01f,
                                p.getY() + 1.01f,
                                p.getZ() + 1.01f,
                                0x385BF2FF);
                    }
                });

        poseStack.popPose();
    }

    private static void drawPlatformGrid(Matrix4f m, VertexConsumer c, int sizeX, int sizeZ) {
        float y = -0.025f;
        emitHorizontalQuad(m, c, -0.4f, -0.4f, sizeX + 0.4f, sizeZ + 0.4f, y - 0.01f, 0x30142234);
        int lineColor = 0x553B7EA1;
        float halfW = 0.014f;
        for (int x = 0; x <= sizeX; x++) {
            emitHorizontalQuad(m, c, x - halfW, 0.0f, x + halfW, sizeZ, y, lineColor);
        }
        for (int z = 0; z <= sizeZ; z++) {
            emitHorizontalQuad(m, c, 0.0f, z - halfW, sizeX, z + halfW, y, lineColor);
        }
        // Subtle North (-Z) orientation marker arrow on the platform edge
        float cx = sizeX * 0.5f;
        emitHorizontalQuad(m, c, cx - 0.14f, -0.34f, cx + 0.14f, -0.10f, y + 0.005f, 0xCC4BE5FF);
    }

    private static void drawWireframeBox(
            Matrix4f m,
            VertexConsumer c,
            float x0,
            float y0,
            float z0,
            float x1,
            float y1,
            float z1,
            float r,
            int argb) {
        drawSolidBox(m, c, x0, y0 - r, z0 - r, x1, y0 + r, z0 + r, argb);
        drawSolidBox(m, c, x0, y1 - r, z0 - r, x1, y1 + r, z0 + r, argb);
        drawSolidBox(m, c, x0, y0 - r, z1 - r, x1, y0 + r, z1 + r, argb);
        drawSolidBox(m, c, x0, y1 - r, z1 - r, x1, y1 + r, z1 + r, argb);

        drawSolidBox(m, c, x0 - r, y0, z0 - r, x0 + r, y1, z0 + r, argb);
        drawSolidBox(m, c, x1 - r, y0, z0 - r, x1 + r, y1, z0 + r, argb);
        drawSolidBox(m, c, x0 - r, y0, z1 - r, x0 + r, y1, z1 + r, argb);
        drawSolidBox(m, c, x1 - r, y0, z1 - r, x1 + r, y1, z1 + r, argb);

        drawSolidBox(m, c, x0 - r, y0 - r, z0, x0 + r, y0 + r, z1, argb);
        drawSolidBox(m, c, x1 - r, y0 - r, z0, x1 + r, y0 + r, z1, argb);
        drawSolidBox(m, c, x0 - r, y1 - r, z0, x0 + r, y1 + r, z1, argb);
        drawSolidBox(m, c, x1 - r, y1 - r, z0, x1 + r, y1 + r, z1, argb);
    }

    private static void drawSolidBox(
            Matrix4f m, VertexConsumer c, float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
        Vector3f v000 = new Vector3f(x0, y0, z0);
        Vector3f v100 = new Vector3f(x1, y0, z0);
        Vector3f v110 = new Vector3f(x1, y1, z0);
        Vector3f v010 = new Vector3f(x0, y1, z0);
        Vector3f v001 = new Vector3f(x0, y0, z1);
        Vector3f v101 = new Vector3f(x1, y0, z1);
        Vector3f v111 = new Vector3f(x1, y1, z1);
        Vector3f v011 = new Vector3f(x0, y1, z1);

        emitDoubleSidedQuad(m, c, v001, v101, v111, v011, argb);
        emitDoubleSidedQuad(m, c, v100, v000, v010, v110, argb);
        emitDoubleSidedQuad(m, c, v010, v011, v111, v110, argb);
        emitDoubleSidedQuad(m, c, v001, v000, v100, v101, argb);
        emitDoubleSidedQuad(m, c, v101, v100, v110, v111, argb);
        emitDoubleSidedQuad(m, c, v000, v001, v011, v010, argb);
    }

    private static void emitHorizontalQuad(
            Matrix4f m, VertexConsumer c, float x0, float z0, float x1, float z1, float y, int argb) {
        emitDoubleSidedQuad(
                m,
                c,
                new Vector3f(x0, y, z0),
                new Vector3f(x0, y, z1),
                new Vector3f(x1, y, z1),
                new Vector3f(x1, y, z0),
                argb);
    }

    private static void emitDoubleSidedQuad(
            Matrix4f m, VertexConsumer c, Vector3f a, Vector3f b, Vector3f v, Vector3f d, int argb) {
        c.addVertex(m, a.x, a.y, a.z).setColor(argb);
        c.addVertex(m, b.x, b.y, b.z).setColor(argb);
        c.addVertex(m, v.x, v.y, v.z).setColor(argb);
        c.addVertex(m, d.x, d.y, d.z).setColor(argb);

        c.addVertex(m, d.x, d.y, d.z).setColor(argb);
        c.addVertex(m, v.x, v.y, v.z).setColor(argb);
        c.addVertex(m, b.x, b.y, b.z).setColor(argb);
        c.addVertex(m, a.x, a.y, a.z).setColor(argb);
    }
}
