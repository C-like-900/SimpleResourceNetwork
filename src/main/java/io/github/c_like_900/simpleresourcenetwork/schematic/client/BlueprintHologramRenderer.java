package io.github.c_like_900.simpleresourcenetwork.schematic.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintData;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintItem;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintTransform;
import io.github.c_like_900.simpleresourcenetwork.schematic.MatterProjectorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.schematic.ScannerSelectionData;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicContent;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicFeature;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicMaterialMapper;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3fc;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * High-FPS 3D Holographic Blueprint &amp; Scanner renderer using MC 26.2 {@link SubmitCustomGeometryEvent}:
 *
 * <ul>
 *   <li>Translucent emissive textured block holograms ({@link RenderTypes#entityTranslucentEmissive}) with cyan-aqua
 *       tint, rising holographic scanline wave, internal solid-face culling, and live world-diff coloring (matching
 *       blocks hidden, obstructed blocks pulsed amber-coral, active beam target pulsed bright aqua-white).
 *   <li>3D Tiling wireframe grid highlighting the primary (0,0,0) base module in gold-cyan, tiled dividers in soft
 *       aqua, and the aimed face in glowing translucent highlight when holding Ctrl/Alt.
 *   <li>Volumetric energy materialization beam from active Matter Projectors to their current target block.
 * </ul>
 */
public final class BlueprintHologramRenderer {
    private static final int MAX_HOLO_BLOCKS_RENDERED = 10_000;
    private static final double MAX_HOLO_BLOCK_DISTANCE_SQ = 72.0 * 72.0;
    private static final int PROJECTOR_SCAN_RADIUS_CHUNKS = 5;

    private static final Direction[] ALL_DIRECTIONS = Direction.values();

    private static final class CachedExpansion {
        final String key;
        final Map<BlockPos, BlockState> blocks;

        CachedExpansion(String key, Map<BlockPos, BlockState> blocks) {
            this.key = key;
            this.blocks = blocks;
        }
    }

    private static final Map<String, CachedExpansion> EXPANSION_CACHE = new HashMap<>();

    private BlueprintHologramRenderer() {}

    public static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        CameraRenderState camera = event.getLevelRenderState().cameraRenderState;
        if (camera == null) {
            return;
        }
        Player player = mc.player;
        Level level = mc.level;
        PoseStack poseStack = event.getPoseStack();
        SubmitNodeCollector collector = event.getSubmitNodeCollector();
        Vec3 camPos = camera.pos;
        float time = (float) (level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));

        boolean ctrlDown = isCtrlDown(mc);
        boolean altDown = isAltDown(mc);

        // 1. Blank Blueprint 3D selection box
        ItemStack blank = BlueprintItem.findHeldBlank(player);
        if (!blank.isEmpty()) {
            ScannerSelectionData sel = BlueprintItem.getSelection(blank);
            String dimKey = level.dimension().identifier().toString();
            if ((sel.hasPos1() || sel.hasPos2()) && (sel.dimension().isEmpty() || sel.dimension().equals(dimKey))) {
                renderScannerSelection(poseStack, collector, camPos, player, sel, ctrlDown, time);
            }
        }

        // Track rendered hologram keys so a projector + held blueprint for the exact same placement aren't double-drawn
        Set<String> renderedKeys = new HashSet<>();

        // 2. Held Blueprint 3D hologram
        ItemStack heldBlueprint = findHeld(player, SchematicFeature.BLUEPRINT.get());
        if (!heldBlueprint.isEmpty()) {
            BlueprintData data = BlueprintItem.getData(heldBlueprint);
            if (data.hasSchematic() && data.placed()) {
                String key = hologramKey(data);
                renderedKeys.add(key);
                Direction aimedFace = (ctrlDown || altDown) ? pickAimedFace(player, data.tiledBounds()) : null;
                renderHologram(
                        mc,
                        level,
                        poseStack,
                        collector,
                        camPos,
                        data,
                        null,
                        aimedFace,
                        ctrlDown ? 0x5548F5D8 : 0x55FFCC44,
                        time);
            }
        }

        // 3. Nearby Matter Projectors with showHologram enabled + active materialization beams
        int pChunkX = player.blockPosition().getX() >> 4;
        int pChunkZ = player.blockPosition().getZ() >> 4;
        for (int cx = pChunkX - PROJECTOR_SCAN_RADIUS_CHUNKS; cx <= pChunkX + PROJECTOR_SCAN_RADIUS_CHUNKS; cx++) {
            for (int cz = pChunkZ - PROJECTOR_SCAN_RADIUS_CHUNKS; cz <= pChunkZ + PROJECTOR_SCAN_RADIUS_CHUNKS; cz++) {
                if (!level.hasChunk(cx, cz)) {
                    continue;
                }
                LevelChunk chunk = level.getChunk(cx, cz);
                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    if (!(entry.getValue() instanceof MatterProjectorBlockEntity projector)) {
                        continue;
                    }
                    BlockPos beamTarget = projector.getActiveBeamTarget();
                    if (beamTarget != null) {
                        renderMaterializationBeam(
                                poseStack, collector, camPos, projector.getBlockPos(), beamTarget, time);
                    }
                    if (projector.isShowHologram()) {
                        BlueprintData bp = projector.getBlueprintData();
                        if (bp.hasSchematic() && bp.placed()) {
                            String key = hologramKey(bp);
                            if (renderedKeys.add(key)) {
                                renderHologram(mc, level, poseStack, collector, camPos, bp, beamTarget, null, 0, time);
                            }
                        }
                    }
                }
            }
        }
    }

    private static void renderScannerSelection(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            Vec3 camPos,
            Player player,
            ScannerSelectionData sel,
            boolean ctrlDown,
            float time) {
        BlockPos min = sel.minPos();
        BlockPos max = sel.maxPos();
        float x0 = (float) (min.getX() - camPos.x);
        float y0 = (float) (min.getY() - camPos.y);
        float z0 = (float) (min.getZ() - camPos.z);
        float x1 = (float) (max.getX() + 1 - camPos.x);
        float y1 = (float) (max.getY() + 1 - camPos.y);
        float z1 = (float) (max.getZ() + 1 - camPos.z);

        boolean fits = !sel.isComplete() || sel.fitsCaptureLimits();
        int edgeColor = fits ? 0xE844E2FF : 0xF0FF5544;
        int fillColor = fits ? 0x1A38D8F5 : 0x26FF4433;
        Direction aimedFace = (ctrlDown && sel.isComplete()) ? pickAimedFace(player, min, max) : null;

        collector.submitCustomGeometry(
                poseStack,
                RenderTypes.debugQuads(),
                (pose, consumer) -> {
                    Matrix4f m = pose.pose();
                    drawTranslucentBox(m, consumer, x0, y0, z0, x1, y1, z1, fillColor);
                    drawWireframeBox(m, consumer, x0, y0, z0, x1, y1, z1, 0.025f, edgeColor);
                    if (sel.hasPos1()) {
                        float px = (float) (sel.pos1().getX() - camPos.x);
                        float py = (float) (sel.pos1().getY() - camPos.y);
                        float pz = (float) (sel.pos1().getZ() - camPos.z);
                        drawWireframeBox(
                                m,
                                consumer,
                                px - 0.02f,
                                py - 0.02f,
                                pz - 0.02f,
                                px + 1.02f,
                                py + 1.02f,
                                pz + 1.02f,
                                0.03f,
                                0xFFFFCC44);
                    }
                    if (sel.hasPos2()) {
                        float px = (float) (sel.pos2().getX() - camPos.x);
                        float py = (float) (sel.pos2().getY() - camPos.y);
                        float pz = (float) (sel.pos2().getZ() - camPos.z);
                        drawWireframeBox(
                                m,
                                consumer,
                                px - 0.02f,
                                py - 0.02f,
                                pz - 0.02f,
                                px + 1.02f,
                                py + 1.02f,
                                pz + 1.02f,
                                0.03f,
                                0xFF48F0C8);
                    }
                    if (aimedFace != null) {
                        float pulse = 0.28f + 0.14f * (float) Math.sin(time * 0.25f);
                        int faceColor = ((int) (pulse * 255) << 24) | 0x55FFF0;
                        drawFaceQuad(m, consumer, x0, y0, z0, x1, y1, z1, aimedFace, faceColor);
                    }
                });
    }

    private static void renderHologram(
            Minecraft mc,
            Level level,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            Vec3 camPos,
            BlueprintData data,
            @Nullable BlockPos beamTarget,
            @Nullable Direction aimedFace,
            int aimedFaceColor,
            float time) {
        BlueprintTransform.TiledBounds bounds = data.tiledBounds();

        // 1. Always draw holographic bounding frame, base module highlight, and 3D tile divider grid
        collector.submitCustomGeometry(
                poseStack,
                RenderTypes.debugQuads(),
                (pose, consumer) -> {
                    Matrix4f m = pose.pose();
                    float bx0 = (float) (bounds.minX() - camPos.x);
                    float by0 = (float) (bounds.minY() - camPos.y);
                    float bz0 = (float) (bounds.minZ() - camPos.z);
                    float bx1 = (float) (bounds.maxX() + 1 - camPos.x);
                    float by1 = (float) (bounds.maxY() + 1 - camPos.y);
                    float bz1 = (float) (bounds.maxZ() + 1 - camPos.z);

                    // Outer footprint wireframe in glowing cyan
                    drawWireframeBox(m, consumer, bx0, by0, bz0, bx1, by1, bz1, 0.028f, 0xD848E5FF);

                    // Base (0,0,0) anchor module highlighted in warm gold-aqua
                    float ax0 = (float) (data.anchorPos().getX() - camPos.x);
                    float ay0 = (float) (data.anchorPos().getY() - camPos.y);
                    float az0 = (float) (data.anchorPos().getZ() - camPos.z);
                    float ax1 = ax0 + bounds.moduleX();
                    float ay1 = ay0 + bounds.moduleY();
                    float az1 = az0 + bounds.moduleZ();
                    drawWireframeBox(
                            m,
                            consumer,
                            ax0 - 0.01f,
                            ay0 - 0.01f,
                            az0 - 0.01f,
                            ax1 + 0.01f,
                            ay1 + 0.01f,
                            az1 + 0.01f,
                            0.022f,
                            bounds.isTiled() ? 0xEEFFCC55 : 0xCC70F2FF);

                    // Tile divider grid lines when tiled
                    if (bounds.isTiled()) {
                        BlueprintTransform t = data.transform();
                        int divColor = 0x5548D8F5;
                        for (int tx = -t.repeatNegX(); tx <= t.repeatPosX(); tx++) {
                            float x = (float) (data.anchorPos().getX() + tx * bounds.strideX() - camPos.x);
                            if (x > bx0 + 0.05f && x < bx1 - 0.05f) {
                                drawEdge(m, consumer, x, by0, bz0, x, by0, bz1, 0.012f, divColor);
                                drawEdge(m, consumer, x, by1, bz0, x, by1, bz1, 0.012f, divColor);
                                drawEdge(m, consumer, x, by0, bz0, x, by1, bz0, 0.012f, divColor);
                                drawEdge(m, consumer, x, by0, bz1, x, by1, bz1, 0.012f, divColor);
                            }
                        }
                        for (int ty = -t.repeatNegY(); ty <= t.repeatPosY(); ty++) {
                            float y = (float) (data.anchorPos().getY() + ty * bounds.strideY() - camPos.y);
                            if (y > by0 + 0.05f && y < by1 - 0.05f) {
                                drawEdge(m, consumer, bx0, y, bz0, bx1, y, bz0, 0.012f, divColor);
                                drawEdge(m, consumer, bx0, y, bz1, bx1, y, bz1, 0.012f, divColor);
                                drawEdge(m, consumer, bx0, y, bz0, bx0, y, bz1, 0.012f, divColor);
                                drawEdge(m, consumer, bx1, y, bz0, bx1, y, bz1, 0.012f, divColor);
                            }
                        }
                        for (int tz = -t.repeatNegZ(); tz <= t.repeatPosZ(); tz++) {
                            float z = (float) (data.anchorPos().getZ() + tz * bounds.strideZ() - camPos.z);
                            if (z > bz0 + 0.05f && z < bz1 - 0.05f) {
                                drawEdge(m, consumer, bx0, by0, z, bx1, by0, z, 0.012f, divColor);
                                drawEdge(m, consumer, bx0, by1, z, bx1, by1, z, 0.012f, divColor);
                                drawEdge(m, consumer, bx0, by0, z, bx0, by1, z, 0.012f, divColor);
                                drawEdge(m, consumer, bx1, by0, z, bx1, by1, z, 0.012f, divColor);
                            }
                        }
                    }

                    // Highlight aimed face for Ctrl+Scroll tiling or Alt+Scroll moving
                    if (aimedFace != null && aimedFaceColor != 0) {
                        drawFaceQuad(m, consumer, bx0, by0, bz0, bx1, by1, bz1, aimedFace, aimedFaceColor);
                    }
                });

        // 2. Fetch parsed schematic content (triggers automatic C2S chunk download if missing locally)
        SchematicContent content = SchematicClientSync.ensureClientLoaded(data.contentHash());
        if (content == null || content.blocks().isEmpty()) {
            return;
        }

        // 3. Cached tiled expansion (rebuilt only on hash/anchor/transform/slice change)
        Map<BlockPos, BlockState> expanded = getOrBuildExpansion(data, content);
        if (expanded.isEmpty()) {
            return;
        }

        // 4. Submit semi-transparent emissive holographic textured blocks with rising scanline wave!
        var blockModelSet = mc.getModelManager().getBlockStateModelSet();
        collector.submitCustomGeometry(
                poseStack,
                RenderTypes.entityTranslucentEmissive(TextureAtlas.LOCATION_BLOCKS, false),
                (pose, consumer) -> {
                    Matrix4f matrix = pose.pose();
                    RandomSource rand = RandomSource.create(42L);
                    List<BlockStateModelPart> parts = new ArrayList<>(4);
                    int rendered = 0;

                    for (Map.Entry<BlockPos, BlockState> entry : expanded.entrySet()) {
                        if (rendered >= MAX_HOLO_BLOCKS_RENDERED) {
                            break;
                        }
                        BlockPos pos = entry.getKey();
                        double distSq =
                                (pos.getX() + 0.5 - camPos.x) * (pos.getX() + 0.5 - camPos.x)
                                        + (pos.getY() + 0.5 - camPos.y) * (pos.getY() + 0.5 - camPos.y)
                                        + (pos.getZ() + 0.5 - camPos.z) * (pos.getZ() + 0.5 - camPos.z);
                        if (distSq > MAX_HOLO_BLOCK_DISTANCE_SQ) {
                            continue;
                        }

                        BlockState targetState = entry.getValue();
                        BlockState worldState = level.isLoaded(pos) ? level.getBlockState(pos) : null;
                        // Smart world diff: already matching blocks (and grass turned to dirt under logs) disappear
                        // cleanly
                        if (worldState != null
                                && SchematicMaterialMapper.statesEquivalentAt(level, pos, worldState, targetState)) {
                            continue;
                        }

                        boolean isBeamFocus = beamTarget != null && beamTarget.equals(pos);
                        boolean isObstructed = worldState != null && !worldState.isAir() && !worldState.canBeReplaced();

                        // Smooth rising holographic scanline wave + gentle shimmer
                        float wave = 0.5f + 0.5f * (float) Math.sin(pos.getY() * 1.45f - time * 0.16f);
                        float fineScan =
                                0.5f + 0.5f * (float) Math.sin((pos.getY() + pos.getX() * 0.15f) * 3.8f - time * 0.35f);
                        float r;
                        float g;
                        float b;
                        float a;
                        if (isBeamFocus) {
                            r = 0.85f;
                            g = 1.00f;
                            b = 1.00f;
                            a = 0.82f;
                        } else if (isObstructed) {
                            float warnPulse = 0.48f + 0.18f * (float) Math.sin(time * 0.3f);
                            r = 1.00f;
                            g = 0.42f;
                            b = 0.28f;
                            a = warnPulse;
                        } else {
                            // Classic SRN sci-fi holographic cyan-aqua with subtle scanline highlight
                            r = 0.36f + 0.22f * wave;
                            g = 0.86f + 0.14f * wave;
                            b = 0.98f;
                            a = 0.36f + 0.15f * wave + 0.05f * fineScan;
                        }

                        BlockStateModel model = blockModelSet.get(targetState);
                        parts.clear();
                        rand.setSeed(pos.asLong());
                        model.collectParts(rand, parts);
                        if (parts.isEmpty()) {
                            continue;
                        }

                        float ox = (float) (pos.getX() - camPos.x);
                        float oy = (float) (pos.getY() - camPos.y);
                        float oz = (float) (pos.getZ() - camPos.z);

                        for (BlockStateModelPart part : parts) {
                            for (Direction dir : ALL_DIRECTIONS) {
                                // Cull internal opaque faces between adjacent blueprint blocks for crisp holograms!
                                if (targetState.isSolidRender()) {
                                    BlockState neighbor = expanded.get(pos.relative(dir));
                                    if (neighbor != null && neighbor.isSolidRender()) {
                                        continue;
                                    }
                                }
                                emitHologramQuads(matrix, consumer, part.getQuads(dir), ox, oy, oz, r, g, b, a, dir);
                            }
                            emitHologramQuads(matrix, consumer, part.getQuads(null), ox, oy, oz, r, g, b, a, null);
                        }
                        rendered++;
                    }
                });
    }

    private static void emitHologramQuads(
            Matrix4f matrix,
            VertexConsumer consumer,
            List<BakedQuad> quads,
            float ox,
            float oy,
            float oz,
            float r,
            float g,
            float b,
            float a,
            @Nullable Direction cullDir) {
        if (quads.isEmpty()) {
            return;
        }
        // Subtle directional contrast so 3D depth of stairs/corners stays crisp even with emissive rendering
        float shade =
                cullDir == null
                        ? 0.95f
                        : switch (cullDir) {
                            case UP -> 1.00f;
                            case DOWN -> 0.72f;
                            case NORTH, SOUTH -> 0.86f;
                            case EAST, WEST -> 0.79f;
                        };
        int ir = Math.clamp(Math.round(r * shade * 255f), 0, 255);
        int ig = Math.clamp(Math.round(g * shade * 255f), 0, 255);
        int ib = Math.clamp(Math.round(b * shade * 255f), 0, 255);
        int ia = Math.clamp(Math.round(a * 255f), 0, 255);

        for (BakedQuad quad : quads) {
            Direction dir = quad.direction();
            float nx = dir != null ? dir.getStepX() : 0f;
            float ny = dir != null ? dir.getStepY() : 1f;
            float nz = dir != null ? dir.getStepZ() : 0f;
            for (int v = 0; v < 4; v++) {
                Vector3fc p = quad.position(v);
                long uv = quad.packedUV(v);
                float u = UVPair.unpackU(uv);
                float vCoord = UVPair.unpackV(uv);
                consumer.addVertex(matrix, ox + p.x(), oy + p.y(), oz + p.z())
                        .setColor(ir, ig, ib, ia)
                        .setUv(u, vCoord)
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(LightCoordsUtil.FULL_BRIGHT)
                        .setNormal(nx, ny, nz);
            }
        }
    }

    private static void renderMaterializationBeam(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            Vec3 camPos,
            BlockPos projectorPos,
            BlockPos targetPos,
            float time) {
        float sx = (float) (projectorPos.getX() + 0.5 - camPos.x);
        float sy = (float) (projectorPos.getY() + 1.08 - camPos.y);
        float sz = (float) (projectorPos.getZ() + 0.5 - camPos.z);
        float tx = (float) (targetPos.getX() + 0.5 - camPos.x);
        float ty = (float) (targetPos.getY() + 0.5 - camPos.y);
        float tz = (float) (targetPos.getZ() + 0.5 - camPos.z);

        float pulse = 0.78f + 0.22f * (float) Math.sin(time * 0.65f);
        int outerBeam = ((int) (pulse * 120) << 24) | 0x3EE8FF;
        int innerBeam = ((int) (pulse * 225) << 24) | 0xDCFFFF;

        collector.submitCustomGeometry(
                poseStack,
                RenderTypes.debugQuads(),
                (pose, consumer) -> {
                    Matrix4f m = pose.pose();
                    drawEdge(m, consumer, sx, sy, sz, tx, ty, tz, 0.065f, outerBeam);
                    drawEdge(m, consumer, sx, sy, sz, tx, ty, tz, 0.026f, innerBeam);
                    // Glowing materialization cube around active target block
                    float bx0 = (float) (targetPos.getX() - camPos.x) - 0.02f;
                    float by0 = (float) (targetPos.getY() - camPos.y) - 0.02f;
                    float bz0 = (float) (targetPos.getZ() - camPos.z) - 0.02f;
                    drawWireframeBox(
                            m, consumer, bx0, by0, bz0, bx0 + 1.04f, by0 + 1.04f, bz0 + 1.04f, 0.028f, innerBeam);
                });
    }

    private static Map<BlockPos, BlockState> getOrBuildExpansion(BlueprintData data, SchematicContent content) {
        String key = hologramKey(data);
        CachedExpansion existing = EXPANSION_CACHE.get(data.contentHash());
        if (existing != null && existing.key.equals(key)) {
            return existing.blocks;
        }
        BlueprintTransform t = data.transform();
        BlueprintTransform.TiledBounds bounds = data.tiledBounds();
        int sliceWorldY = data.sliceY() >= 0 ? bounds.minY() + data.sliceY() : Integer.MIN_VALUE;

        Map<BlockPos, BlockState> map = new LinkedHashMap<>();
        for (int ty = -t.repeatNegY(); ty <= t.repeatPosY(); ty++) {
            for (int tz = -t.repeatNegZ(); tz <= t.repeatPosZ(); tz++) {
                for (int tx = -t.repeatNegX(); tx <= t.repeatPosX(); tx++) {
                    for (SchematicContent.BlockEntry entry : content.blocks()) {
                        BlockState raw = content.stateAt(entry.paletteIndex());
                        if (raw.isAir() || SchematicMaterialMapper.isIgnorable(raw)) {
                            continue;
                        }
                        BlockPos worldPos =
                                t.toWorldPos(
                                        data.anchorPos(),
                                        content.sizeX(),
                                        content.sizeY(),
                                        content.sizeZ(),
                                        entry.x(),
                                        entry.y(),
                                        entry.z(),
                                        tx,
                                        ty,
                                        tz);
                        if (sliceWorldY != Integer.MIN_VALUE && worldPos.getY() != sliceWorldY) {
                            continue;
                        }
                        BlockState state = SchematicMaterialMapper.sanitizeForPlacement(t.transformState(raw, tx, tz));
                        map.putIfAbsent(worldPos, state);
                    }
                }
            }
        }
        if (EXPANSION_CACHE.size() > 16) {
            EXPANSION_CACHE.clear();
        }
        EXPANSION_CACHE.put(data.contentHash(), new CachedExpansion(key, map));
        return map;
    }

    private static String hologramKey(BlueprintData data) {
        return data.contentHash() + "|" + data.anchorPos().asLong() + "|" + data.transform() + "|" + data.sliceY();
    }

    /** Picks the face of a bounding box that best matches the player's current look ray / dominant direction. */
    public static Direction pickAimedFace(Player player, BlueprintTransform.TiledBounds bounds) {
        return pickAimedFace(
                player,
                new BlockPos(bounds.minX(), bounds.minY(), bounds.minZ()),
                new BlockPos(bounds.maxX(), bounds.maxY(), bounds.maxZ()));
    }

    /**
     * Picks the exact face of the 3D bounding box intersected by the player's eye ray (entry face when outside the box,
     * exit face when standing inside it), falling back to the dominant look axis only when the ray misses the box.
     */
    public static Direction pickAimedFace(Player player, BlockPos min, BlockPos max) {
        Vec3 eye = player.getEyePosition();
        Vec3 dir = player.getLookAngle();
        double minX = min.getX();
        double minY = min.getY();
        double minZ = min.getZ();
        double maxX = max.getX() + 1.0;
        double maxY = max.getY() + 1.0;
        double maxZ = max.getZ() + 1.0;

        boolean inside =
                eye.x >= minX && eye.x <= maxX && eye.y >= minY && eye.y <= maxY && eye.z >= minZ && eye.z <= maxZ;

        double tMin = Double.NEGATIVE_INFINITY;
        double tMax = Double.POSITIVE_INFINITY;
        Direction enterFace = null;
        Direction exitFace = null;

        // X slab
        if (Math.abs(dir.x) < 1e-8) {
            if (eye.x < minX || eye.x > maxX) {
                return Direction.getApproximateNearest((float) dir.x, (float) dir.y, (float) dir.z);
            }
        } else {
            double t1 = (minX - eye.x) / dir.x;
            double t2 = (maxX - eye.x) / dir.x;
            Direction fNear = dir.x > 0 ? Direction.WEST : Direction.EAST;
            Direction fFar = dir.x > 0 ? Direction.EAST : Direction.WEST;
            if (t1 > t2) {
                double tmp = t1;
                t1 = t2;
                t2 = tmp;
            }
            if (t1 > tMin) {
                tMin = t1;
                enterFace = fNear;
            }
            if (t2 < tMax) {
                tMax = t2;
                exitFace = fFar;
            }
        }

        // Y slab
        if (Math.abs(dir.y) < 1e-8) {
            if (eye.y < minY || eye.y > maxY) {
                return Direction.getApproximateNearest((float) dir.x, (float) dir.y, (float) dir.z);
            }
        } else {
            double t1 = (minY - eye.y) / dir.y;
            double t2 = (maxY - eye.y) / dir.y;
            Direction fNear = dir.y > 0 ? Direction.DOWN : Direction.UP;
            Direction fFar = dir.y > 0 ? Direction.UP : Direction.DOWN;
            if (t1 > t2) {
                double tmp = t1;
                t1 = t2;
                t2 = tmp;
            }
            if (t1 > tMin) {
                tMin = t1;
                enterFace = fNear;
            }
            if (t2 < tMax) {
                tMax = t2;
                exitFace = fFar;
            }
        }

        // Z slab
        if (Math.abs(dir.z) < 1e-8) {
            if (eye.z < minZ || eye.z > maxZ) {
                return Direction.getApproximateNearest((float) dir.x, (float) dir.y, (float) dir.z);
            }
        } else {
            double t1 = (minZ - eye.z) / dir.z;
            double t2 = (maxZ - eye.z) / dir.z;
            Direction fNear = dir.z > 0 ? Direction.NORTH : Direction.SOUTH;
            Direction fFar = dir.z > 0 ? Direction.SOUTH : Direction.NORTH;
            if (t1 > t2) {
                double tmp = t1;
                t1 = t2;
                t2 = tmp;
            }
            if (t1 > tMin) {
                tMin = t1;
                enterFace = fNear;
            }
            if (t2 < tMax) {
                tMax = t2;
                exitFace = fFar;
            }
        }

        if (tMax >= Math.max(0.0, tMin)) {
            if (inside && exitFace != null) {
                return exitFace;
            }
            if (!inside && enterFace != null && tMin >= 0.0) {
                return enterFace;
            }
        }
        return Direction.getApproximateNearest((float) dir.x, (float) dir.y, (float) dir.z);
    }

    private static ItemStack findHeld(Player player, net.minecraft.world.item.Item item) {
        ItemStack main = player.getMainHandItem();
        if (main.is(item)) {
            return main;
        }
        ItemStack off = player.getOffhandItem();
        if (off.is(item)) {
            return off;
        }
        return ItemStack.EMPTY;
    }

    public static boolean isCtrlDown(Minecraft mc) {
        var w = mc.getWindow();
        return InputConstants.isKeyDown(w, GLFW.GLFW_KEY_LEFT_CONTROL)
                || InputConstants.isKeyDown(w, GLFW.GLFW_KEY_RIGHT_CONTROL);
    }

    public static boolean isAltDown(Minecraft mc) {
        var w = mc.getWindow();
        return InputConstants.isKeyDown(w, GLFW.GLFW_KEY_LEFT_ALT)
                || InputConstants.isKeyDown(w, GLFW.GLFW_KEY_RIGHT_ALT);
    }

    // =========================================================================
    // Low-level Geometry Primitives (Wireframe, Translucent Box, Highlight Face)
    // =========================================================================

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
        drawEdge(m, c, x0, y0, z0, x1, y0, z0, r, argb);
        drawEdge(m, c, x0, y1, z0, x1, y1, z0, r, argb);
        drawEdge(m, c, x0, y0, z1, x1, y0, z1, r, argb);
        drawEdge(m, c, x0, y1, z1, x1, y1, z1, r, argb);

        drawEdge(m, c, x0, y0, z0, x0, y1, z0, r, argb);
        drawEdge(m, c, x1, y0, z0, x1, y1, z0, r, argb);
        drawEdge(m, c, x0, y0, z1, x0, y1, z1, r, argb);
        drawEdge(m, c, x1, y0, z1, x1, y1, z1, r, argb);

        drawEdge(m, c, x0, y0, z0, x0, y0, z1, r, argb);
        drawEdge(m, c, x1, y0, z0, x1, y0, z1, r, argb);
        drawEdge(m, c, x0, y1, z0, x0, y1, z1, r, argb);
        drawEdge(m, c, x1, y1, z0, x1, y1, z1, r, argb);
    }

    private static void drawEdge(
            Matrix4f m,
            VertexConsumer c,
            float x0,
            float y0,
            float z0,
            float x1,
            float y1,
            float z1,
            float radius,
            int argb) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float dz = z1 - z0;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-4f) {
            return;
        }
        float ux = dx / len;
        float uy = dy / len;
        float uz = dz / len;
        // Orthogonal basis
        float ax = Math.abs(uy) < 0.9f ? 0f : 1f;
        float ay = Math.abs(uy) < 0.9f ? 1f : 0f;
        float az = 0f;
        float px = uy * az - uz * ay;
        float py = uz * ax - ux * az;
        float pz = ux * ay - uy * ax;
        float plen = (float) Math.sqrt(px * px + py * py + pz * pz);
        px = px / plen * radius;
        py = py / plen * radius;
        pz = pz / plen * radius;
        float qx = (uy * pz - uz * py);
        float qy = (uz * px - ux * pz);
        float qz = (ux * py - uy * px);

        quad(
                m, c, x0 - px, y0 - py, z0 - pz, x0 + px, y0 + py, z0 + pz, x1 + px, y1 + py, z1 + pz, x1 - px, y1 - py,
                z1 - pz, argb);
        quad(
                m, c, x0 + px, y0 + py, z0 + pz, x0 - px, y0 - py, z0 - pz, x1 - px, y1 - py, z1 - pz, x1 + px, y1 + py,
                z1 + pz, argb);
        quad(
                m, c, x0 - qx, y0 - qy, z0 - qz, x0 + qx, y0 + qy, z0 + qz, x1 + qx, y1 + qy, z1 + qz, x1 - qx, y1 - qy,
                z1 - qz, argb);
        quad(
                m, c, x0 + qx, y0 + qy, z0 + qz, x0 - qx, y0 - qy, z0 - qz, x1 - qx, y1 - qy, z1 - qz, x1 + qx, y1 + qy,
                z1 + qz, argb);
    }

    private static void drawTranslucentBox(
            Matrix4f m, VertexConsumer c, float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
        for (Direction d : ALL_DIRECTIONS) {
            drawFaceQuad(m, c, x0, y0, z0, x1, y1, z1, d, argb);
        }
    }

    private static void drawFaceQuad(
            Matrix4f m,
            VertexConsumer c,
            float x0,
            float y0,
            float z0,
            float x1,
            float y1,
            float z1,
            Direction face,
            int argb) {
        switch (face) {
            case DOWN -> {
                quad(m, c, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, argb);
                quad(m, c, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, argb);
            }
            case UP -> {
                quad(m, c, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, argb);
                quad(m, c, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, argb);
            }
            case NORTH -> {
                quad(m, c, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, argb);
                quad(m, c, x1, y0, z0, x1, y1, z0, x0, y1, z0, x0, y0, z0, argb);
            }
            case SOUTH -> {
                quad(m, c, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1, argb);
                quad(m, c, x0, y0, z1, x0, y1, z1, x1, y1, z1, x1, y0, z1, argb);
            }
            case WEST -> {
                quad(m, c, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, argb);
                quad(m, c, x0, y0, z0, x0, y1, z0, x0, y1, z1, x0, y0, z1, argb);
            }
            case EAST -> {
                quad(m, c, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, argb);
                quad(m, c, x1, y0, z1, x1, y1, z1, x1, y1, z0, x1, y0, z0, argb);
            }
        }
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
            int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        c.addVertex(m, x0, y0, z0).setColor(r, g, b, a);
        c.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        c.addVertex(m, x2, y2, z2).setColor(r, g, b, a);
        c.addVertex(m, x3, y3, z3).setColor(r, g, b, a);
    }
}
