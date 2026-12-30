package io.github.c_like_900.simpleresourcenetwork.quarry.client;

import io.github.c_like_900.simpleresourcenetwork.quarry.SpatialQuarryBlockEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/** Renders a clean cyan/gold 3D wireframe mining shaft beneath loaded Spatial Quarries with «Рамка 3D» enabled. */
public final class QuarryBoundsOverlayRenderer {
    private static final int COLOR_EDGE = 0xD04BE5FF;

    private QuarryBoundsOverlayRenderer() {}

    public static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        CameraRenderState camera = event.getLevelRenderState().cameraRenderState;
        if (camera == null) {
            return;
        }
        Level level = mc.level;
        ChunkPos center = ChunkPos.containing(mc.player.blockPosition());
        DrawableGizmoPrimitives primitives = new DrawableGizmoPrimitives();
        boolean any = false;

        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(center.x() + dx, center.z() + dz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof SpatialQuarryBlockEntity quarry && quarry.getConfig().showBounds()) {
                        BlockPos bp = quarry.getBlockPos();
                        int r = quarry.getConfig().radius();
                        double x0 = bp.getX() - r;
                        double x1 = bp.getX() + r + 1.0;
                        double z0 = bp.getZ() - r;
                        double z1 = bp.getZ() + r + 1.0;
                        double yTop = bp.getY();
                        double yBot = Math.max(level.getMinY() + 1, bp.getY() - 24);
                        addWireBox(primitives, x0, yBot, z0, x1, yTop, z1, COLOR_EDGE, 2.0f);
                        any = true;
                    }
                }
            }
        }

        if (any) {
            primitives.submit(event.getSubmitNodeCollector(), camera, false);
        }
    }

    private static void addWireBox(
            DrawableGizmoPrimitives p,
            double x0,
            double y0,
            double z0,
            double x1,
            double y1,
            double z1,
            int col,
            float w) {
        Vec3 c000 = new Vec3(x0, y0, z0);
        Vec3 c100 = new Vec3(x1, y0, z0);
        Vec3 c110 = new Vec3(x1, y1, z0);
        Vec3 c010 = new Vec3(x0, y1, z0);
        Vec3 c001 = new Vec3(x0, y0, z1);
        Vec3 c101 = new Vec3(x1, y0, z1);
        Vec3 c111 = new Vec3(x1, y1, z1);
        Vec3 c011 = new Vec3(x0, y1, z1);

        p.addLine(c000, c100, col, w);
        p.addLine(c100, c101, col, w);
        p.addLine(c101, c001, col, w);
        p.addLine(c001, c000, col, w);
        p.addLine(c010, c110, col, w);
        p.addLine(c110, c111, col, w);
        p.addLine(c111, c011, col, w);
        p.addLine(c011, c010, col, w);
        p.addLine(c000, c010, col, w);
        p.addLine(c100, c110, col, w);
        p.addLine(c101, c111, col, w);
        p.addLine(c001, c011, col, w);
    }
}
