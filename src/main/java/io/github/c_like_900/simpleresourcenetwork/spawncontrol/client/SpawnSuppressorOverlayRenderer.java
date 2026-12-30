package io.github.c_like_900.simpleresourcenetwork.spawncontrol.client;

import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnSuppressorBlockEntity;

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

/** Renders crisp violet-cyan 3D boundary cages around loaded Spawn Suppressors with «Граница зоны» enabled. */
public final class SpawnSuppressorOverlayRenderer {
    private static final int COLOR_EDGE = 0xD8C084FC;

    private SpawnSuppressorOverlayRenderer() {}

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
                    if (be instanceof SpawnSuppressorBlockEntity sup && sup.getConfig().showBounds()) {
                        BlockPos bp = sup.getBlockPos();
                        double r = sup.getConfig().radius();
                        double cx = bp.getX() + 0.5;
                        double cy = bp.getY() + 0.5;
                        double cz = bp.getZ() + 0.5;
                        addWireBox(primitives, cx - r, cy - r, cz - r, cx + r, cy + r, cz + r, COLOR_EDGE, 2.2f);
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
