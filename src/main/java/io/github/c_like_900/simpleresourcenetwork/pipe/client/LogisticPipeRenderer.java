package io.github.c_like_900.simpleresourcenetwork.pipe.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import io.github.c_like_900.simpleresourcenetwork.pipe.LogisticPipeBlockEntity;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;

/**
 * Lightweight renderer drawing glowing connector collars on active logistic pipe arms: orange = EXTRACT, cyan = PULL,
 * gold = active Controller network sync. Plain transit segments skip submission completely.
 */
public final class LogisticPipeRenderer
        implements BlockEntityRenderer<LogisticPipeBlockEntity, LogisticPipeRenderState> {
    private static final int COLOR_EXTRACT = 0xFFF59A3D;
    private static final int COLOR_PULL = 0xFF42D6F0;
    private static final int COLOR_NETWORK = 0xFFF2C84B;

    public LogisticPipeRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public LogisticPipeRenderState createRenderState() {
        return new LogisticPipeRenderState();
    }

    @Override
    public void extractRenderState(
            LogisticPipeBlockEntity entity,
            LogisticPipeRenderState state,
            float partialTick,
            Vec3 cameraPos,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay) {
        BlockEntityRenderState.extractBase(entity, state, crumblingOverlay);
        boolean any = false;
        for (Direction dir : Direction.values()) {
            LogisticPipeBlockEntity.ArmAccent accent = entity.getArmAccent(dir);
            state.accents[dir.ordinal()] = accent;
            if (accent != LogisticPipeBlockEntity.ArmAccent.NONE) {
                any = true;
            }
        }
        state.hasAnyAccent = any;
    }

    @Override
    public void submit(
            LogisticPipeRenderState state,
            PoseStack poses,
            SubmitNodeCollector collector,
            CameraRenderState cameraState) {
        if (!state.hasAnyAccent) {
            return;
        }
        collector.submitCustomGeometry(
                poses,
                RenderTypes.debugQuads(),
                (pose, consumer) -> {
                    Matrix4f m = pose.pose();
                    for (Direction dir : Direction.values()) {
                        LogisticPipeBlockEntity.ArmAccent accent = state.accents[dir.ordinal()];
                        if (accent == LogisticPipeBlockEntity.ArmAccent.NONE) {
                            continue;
                        }
                        int color =
                                switch (accent) {
                                    case EXTRACT -> COLOR_EXTRACT;
                                    case PULL -> COLOR_PULL;
                                    case NETWORK_SYNC -> COLOR_NETWORK;
                                    case NONE -> 0;
                                };
                        drawCollar(m, consumer, dir, color);
                    }
                });
    }

    private static void drawCollar(Matrix4f m, VertexConsumer consumer, Direction dir, int argb) {
        // Collar sleeve near the block face: 8x8 cross-section (4..12) and 2.5px thick near the outer face
        float minX = 4.0f / 16.0f;
        float maxX = 12.0f / 16.0f;
        float minY = 4.0f / 16.0f;
        float maxY = 12.0f / 16.0f;
        float minZ = 4.0f / 16.0f;
        float maxZ = 12.0f / 16.0f;
        switch (dir) {
            case NORTH -> {
                minZ = 0.01f;
                maxZ = 2.6f / 16.0f;
            }
            case SOUTH -> {
                minZ = 13.4f / 16.0f;
                maxZ = 0.99f;
            }
            case WEST -> {
                minX = 0.01f;
                maxX = 2.6f / 16.0f;
            }
            case EAST -> {
                minX = 13.4f / 16.0f;
                maxX = 0.99f;
            }
            case DOWN -> {
                minY = 0.01f;
                maxY = 2.6f / 16.0f;
            }
            case UP -> {
                minY = 13.4f / 16.0f;
                maxY = 0.99f;
            }
        }
        drawBox(m, consumer, minX, minY, minZ, maxX, maxY, maxZ, argb);
    }

    private static void drawBox(
            Matrix4f m, VertexConsumer c, float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        quad(m, c, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, a);
        quad(m, c, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, a);
        quad(m, c, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, r, g, b, a);
        quad(m, c, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1, r, g, b, a);
        quad(m, c, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, r, g, b, a);
        quad(m, c, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, r, g, b, a);
    }

    private static void quad(
            Matrix4f m,
            VertexConsumer c,
            float x0,
            float y0,
            float z0,
            float x1,
            float y1,
            float z1,
            float x2,
            float y2,
            float z2,
            float x3,
            float y3,
            float z3,
            int r,
            int g,
            int b,
            int a) {
        c.addVertex(m, x0, y0, z0).setColor(r, g, b, a);
        c.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        c.addVertex(m, x2, y2, z2).setColor(r, g, b, a);
        c.addVertex(m, x3, y3, z3).setColor(r, g, b, a);
    }
}
