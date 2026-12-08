package io.github.c_like_900.simpleresourcenetwork.anchor.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import java.util.Set;

/**
 * Renders clean world-aligned sky-blue/cyan 3D chunk boundary grids for chunks actively force-loaded by any Network
 * Anchor with overlay highlighting enabled.
 */
public final class AnchorOverlayRenderer {
    private static final int MAX_RENDER_CHUNK_DISTANCE = 16;
    private static final int VERTICAL_BELOW_PLAYER = 32;
    private static final int VERTICAL_ABOVE_PLAYER = 48;
    private static final int MINOR_RING_STEP = 4;
    private static final int MAJOR_RING_STEP = 8;
    private static final double BORDER_INSET = 0.02;

    private static final int COLOR_CORNER_PILLAR = 0xE838C8FF;
    private static final int COLOR_MAJOR_RING = 0xD84CC9FF;
    private static final int COLOR_MINOR_RING = 0x7838A5FF;
    private static final int COLOR_INNER_GRID = 0x5538A5FF;

    private AnchorOverlayRenderer() {}

    public static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }
        Level level = minecraft.level;
        Set<ChunkPos> highlighted = AnchorClientCache.getHighlightedChunks(level.dimension().identifier());
        if (highlighted.isEmpty()) {
            return;
        }
        CameraRenderState camera = event.getLevelRenderState().cameraRenderState;
        if (camera == null) {
            return;
        }

        Player player = minecraft.player;
        ChunkPos playerChunk = ChunkPos.containing(player.blockPosition());
        int playerBlockY = player.blockPosition().getY();
        int minY = Math.max(level.getMinY(), playerBlockY - VERTICAL_BELOW_PLAYER);
        int maxY = Math.min(level.getMaxY(), playerBlockY + VERTICAL_ABOVE_PLAYER);
        if (maxY <= minY) {
            return;
        }

        DrawableGizmoPrimitives primitives = new DrawableGizmoPrimitives();
        boolean renderedAny = false;

        for (ChunkPos chunk : highlighted) {
            if (chunk.getChessboardDistance(playerChunk) > MAX_RENDER_CHUNK_DISTANCE) {
                continue;
            }
            renderedAny = true;
            renderChunkOverlay(primitives, chunk, highlighted, minY, maxY);
        }

        if (renderedAny) {
            primitives.submit(event.getSubmitNodeCollector(), camera, false);
        }
    }

    private static void renderChunkOverlay(
            DrawableGizmoPrimitives primitives, ChunkPos chunk, Set<ChunkPos> allChunks, int minY, int maxY) {
        double x0 = chunk.getMinBlockX() + BORDER_INSET;
        double x1 = chunk.getMaxBlockX() + 1.0 - BORDER_INSET;
        double z0 = chunk.getMinBlockZ() + BORDER_INSET;
        double z1 = chunk.getMaxBlockZ() + 1.0 - BORDER_INSET;

        boolean northOuter = !allChunks.contains(new ChunkPos(chunk.x(), chunk.z() - 1));
        boolean southOuter = !allChunks.contains(new ChunkPos(chunk.x(), chunk.z() + 1));
        boolean westOuter = !allChunks.contains(new ChunkPos(chunk.x() - 1, chunk.z()));
        boolean eastOuter = !allChunks.contains(new ChunkPos(chunk.x() + 1, chunk.z()));

        // Four vertical corner pillars spanning the visible vertical range.
        primitives.addLine(new Vec3(x0, minY, z0), new Vec3(x0, maxY, z0), COLOR_CORNER_PILLAR, 2.4F);
        primitives.addLine(new Vec3(x1, minY, z0), new Vec3(x1, maxY, z0), COLOR_CORNER_PILLAR, 2.4F);
        primitives.addLine(new Vec3(x1, minY, z1), new Vec3(x1, maxY, z1), COLOR_CORNER_PILLAR, 2.4F);
        primitives.addLine(new Vec3(x0, minY, z1), new Vec3(x0, maxY, z1), COLOR_CORNER_PILLAR, 2.4F);

        // World-aligned horizontal perimeter rings every 4 blocks, emphasized every 8 blocks.
        int firstRingY = Math.floorDiv(minY + MINOR_RING_STEP - 1, MINOR_RING_STEP) * MINOR_RING_STEP;
        for (int y = firstRingY; y <= maxY; y += MINOR_RING_STEP) {
            boolean major = Math.floorMod(y, MAJOR_RING_STEP) == 0;
            int outerColor = major ? COLOR_MAJOR_RING : COLOR_MINOR_RING;
            float outerWidth = major ? 2.0F : 1.2F;
            addPerimeterRing(
                    primitives,
                    x0,
                    x1,
                    z0,
                    z1,
                    y,
                    northOuter,
                    southOuter,
                    westOuter,
                    eastOuter,
                    outerColor,
                    outerWidth,
                    major);
        }
    }

    private static void addPerimeterRing(
            DrawableGizmoPrimitives primitives,
            double x0,
            double x1,
            double z0,
            double z1,
            double y,
            boolean northOuter,
            boolean southOuter,
            boolean westOuter,
            boolean eastOuter,
            int outerColor,
            float outerWidth,
            boolean drawSharedEdges) {
        if (northOuter || drawSharedEdges) {
            primitives.addLine(
                    new Vec3(x0, y, z0),
                    new Vec3(x1, y, z0),
                    northOuter ? outerColor : COLOR_INNER_GRID,
                    northOuter ? outerWidth : 1.0F);
        }
        if (southOuter || drawSharedEdges) {
            primitives.addLine(
                    new Vec3(x1, y, z1),
                    new Vec3(x0, y, z1),
                    southOuter ? outerColor : COLOR_INNER_GRID,
                    southOuter ? outerWidth : 1.0F);
        }
        if (westOuter || drawSharedEdges) {
            primitives.addLine(
                    new Vec3(x0, y, z1),
                    new Vec3(x0, y, z0),
                    westOuter ? outerColor : COLOR_INNER_GRID,
                    westOuter ? outerWidth : 1.0F);
        }
        if (eastOuter || drawSharedEdges) {
            primitives.addLine(
                    new Vec3(x1, y, z0),
                    new Vec3(x1, y, z1),
                    eastOuter ? outerColor : COLOR_INNER_GRID,
                    eastOuter ? outerWidth : 1.0F);
        }
    }
}
