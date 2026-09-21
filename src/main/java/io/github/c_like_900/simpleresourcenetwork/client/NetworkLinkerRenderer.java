package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkerItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Renders network links and link points when the player holds the Network Linker tool.
 * - Hardware X-ray rendering (alwaysOnTop): Lines and endpoint node points are visible THROUGH solid blocks.
 * - Thick volumetric cables styled after Scrap Mechanic's Connect Tool.
 * - Single 1-to-1 connections per transceiver.
 * - Same dimension &lt;= 16 blocks: Full Scrap Mechanic 3D cable connecting the two blocks.
 * - Same dimension &gt; 16 blocks (Dimensional Transceiver): Directional vector arrow pointing towards the target block.
 * - Cross-dimensional link: Compact neat antenna on top of the block rendered in the target dimension's color.
 * - Atmospheric colored particles rising from the antenna or transceiver top.
 */
public class NetworkLinkerRenderer {

    private static int tickCounter = 0;

    public static final int COLOR_SCULK_CYAN = 0xFF00F5D8;
    public static final int COLOR_SETUP_AMBER = 0xFFFFA500;
    public static final int COLOR_SETUP_WARN_RED = 0xFFFF3333;

    /**
     * Resolves the canonical theme color for any Minecraft or modded dimension.
     */
    public static int getDimensionColor(ResourceKey<Level> dim) {
        if (dim.equals(Level.NETHER)) {
            return 0xFFFF3333; // Nether Crimson Red
        } else if (dim.equals(Level.END)) {
            return 0xFFBA38FF; // End Mystic Void Purple
        } else if (dim.equals(Level.OVERWORLD)) {
            return 0xFF2BD465; // Lush Emerald Overworld Green
        } else {
            // Deterministic vibrant color for modded dimensions
            int hash = dim.identifier().toString().hashCode();
            float hue = Math.abs(hash % 360) / 360.0F;
            int rgb = java.awt.Color.HSBtoRGB(hue, 0.85F, 1.0F);
            return 0xFF000000 | (rgb & 0x00FFFFFF);
        }
    }

    /**
     * Localized name for standard dimensions.
     */
    public static String getDimensionName(ResourceKey<Level> dim) {
        if (dim.equals(Level.NETHER)) {
            return "Нижний мир";
        } else if (dim.equals(Level.END)) {
            return "Энд";
        } else if (dim.equals(Level.OVERWORLD)) {
            return "Обычный мир";
        } else {
            return dim.identifier().getPath();
        }
    }

    /**
     * Submits X-Ray lines and endpoint points during level rendering.
     * With alwaysOnTop = true, depth buffer is cleared, rendering geometry through solid blocks!
     */
    public static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        Player player = mc.player;
        Level level = mc.level;

        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof NetworkLinkerItem)) {
            held = player.getOffhandItem();
            if (!(held.getItem() instanceof NetworkLinkerItem)) {
                return;
            }
        }

        CameraRenderState camera = event.getLevelRenderState().cameraRenderState;
        if (camera == null) return;

        List<DrawableGizmoPrimitives.Line> lines = new ArrayList<>();
        List<DrawableGizmoPrimitives.Point> points = new ArrayList<>();

        // 1. Pending link setup (source transceiver is selected, aiming at target)
        NetworkLinkData pending = held.get(ModDataComponents.NETWORK_LINK.get());
        if (pending != null) {
            boolean sameDim = pending.dimension().equals(level.dimension().identifier().toString());
            HitResult hit = mc.hitResult;
            Vec3 targetPoint;
            if (hit instanceof BlockHitResult bHit && bHit.getType() != HitResult.Type.MISS) {
                targetPoint = Vec3.atCenterOf(bHit.getBlockPos());
            } else {
                targetPoint = player.getEyePosition().add(player.getLookAngle().scale(3.5));
            }

            if (sameDim) {
                BlockPos sourcePos = pending.pos();
                double dist = Math.sqrt(sourcePos.distToCenterSqr(targetPoint));
                boolean isDimensional = level.getBlockEntity(sourcePos) instanceof WirelessTransceiverBlockEntity be && be.isDimensional();
                boolean outOfRange = !isDimensional && dist > 16.0;
                int setupColor = outOfRange ? COLOR_SETUP_WARN_RED : COLOR_SETUP_AMBER;

                Vec3 startPoint = Vec3.atCenterOf(sourcePos);
                renderScrapMechanicCable(lines, points, startPoint, targetPoint, setupColor, true);
            } else {
                // Cross-dimensional pending link: render compact antenna at target in source dimension color
                Identifier srcDimId = Identifier.tryParse(pending.dimension());
                ResourceKey<Level> srcDimKey = srcDimId != null ? ResourceKey.create(Registries.DIMENSION, srcDimId) : Level.OVERWORLD;
                int setupColor = getDimensionColor(srcDimKey);

                renderCompactAntenna(lines, points, targetPoint, setupColor, true);
            }
        } else {
            // Hover highlight: If player is aiming at a transceiver, show a node socket on it
            HitResult hit = mc.hitResult;
            if (hit instanceof BlockHitResult bHit && bHit.getType() != HitResult.Type.MISS) {
                BlockPos aimPos = bHit.getBlockPos();
                if (level.getBlockEntity(aimPos) instanceof WirelessTransceiverBlockEntity transceiver) {
                    Vec3 aimCenter = Vec3.atCenterOf(aimPos);
                    int aimColor = COLOR_SCULK_CYAN;
                    for (WirelessTransceiverBlockEntity.TargetLink target : transceiver.getTargets()) {
                        if (!target.dimension().equals(level.dimension())) {
                            aimColor = getDimensionColor(target.dimension());
                            break;
                        }
                    }
                    addEndpointMarker(lines, points, aimCenter, aimColor, 12.0F);
                }
            }
        }

        // 2. Active established links in player radius
        BlockPos playerPos = player.blockPosition();
        int searchRadius = 36;
        int minChunkX = (playerPos.getX() - searchRadius) >> 4;
        int maxChunkX = (playerPos.getX() + searchRadius) >> 4;
        int minChunkZ = (playerPos.getZ() - searchRadius) >> 4;
        int maxChunkZ = (playerPos.getZ() + searchRadius) >> 4;

        Set<String> drawnLinks = new HashSet<>();

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                LevelChunk chunk = level.getChunk(cx, cz);
                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    if (entry.getValue() instanceof WirelessTransceiverBlockEntity transceiver) {
                        BlockPos bPos = entry.getKey();
                        Vec3 p1 = Vec3.atCenterOf(bPos);
                        boolean active = transceiver.isNetworkActive();

                        for (WirelessTransceiverBlockEntity.TargetLink target : transceiver.getTargets()) {
                            if (target.dimension().equals(level.dimension())) {
                                BlockPos tPos = target.pos();
                                double dist = Math.sqrt(bPos.distSqr(tPos));

                                if (dist <= 16.0) {
                                    // Near connection (<= 16 blocks): draw full Scrap Mechanic cable
                                    String key = bPos.compareTo(tPos) <= 0 ? (bPos + "<->" + tPos) : (tPos + "<->" + bPos);
                                    if (drawnLinks.add(key)) {
                                        Vec3 p2 = Vec3.atCenterOf(tPos);
                                        int linkColor = active ? COLOR_SCULK_CYAN : 0xFF557788;
                                        renderScrapMechanicCable(lines, points, p1, p2, linkColor, active);
                                    }
                                } else {
                                    // Far connection (> 16 blocks): draw direction vector arrow
                                    String key = "VEC:" + bPos + "->" + tPos;
                                    if (drawnLinks.add(key)) {
                                        Vec3 p2 = Vec3.atCenterOf(tPos);
                                        int linkColor = active ? COLOR_SCULK_CYAN : 0xFF557788;
                                        renderDirectionVector(lines, points, p1, p2, linkColor, active);
                                    }
                                }
                            } else {
                                // Cross-dimensional link: render neat compact antenna on top of block
                                String crossKey = "ANTENNA:" + bPos + "->" + target.dimension().identifier() + "@" + target.pos();
                                if (drawnLinks.add(crossKey)) {
                                    int dimColor = getDimensionColor(target.dimension());
                                    renderCompactAntenna(lines, points, p1, dimColor, active);
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!lines.isEmpty() || !points.isEmpty()) {
            DrawableGizmoPrimitives.Group group = new DrawableGizmoPrimitives.Group(
                    false, // translucent line pipeline
                    lines,
                    List.of(),
                    List.of(),
                    List.of(),
                    points
            );
            // Submit with alwaysOnTop = true -> depth buffer cleared, visible through blocks!
            event.getSubmitNodeCollector().submitGizmoPrimitives(group, camera, true);
        }
    }

    /**
     * Renders a thick, volumetric 3D cable between two points, inspired by Scrap Mechanic's connection tool.
     * Features:
     * - Volumetric cylindrical wire bundle (6 outer lines at radius r + 1 glowing core line).
     * - Circumferential rings/collars spaced along the cable length.
     * - Terminal socket rings and plugs at both endpoints.
     */
    public static void renderScrapMechanicCable(
            List<DrawableGizmoPrimitives.Line> lines,
            List<DrawableGizmoPrimitives.Point> points,
            Vec3 p1,
            Vec3 p2,
            int color,
            boolean active
    ) {
        Vec3 diff = p2.subtract(p1);
        double len = diff.length();
        if (len < 0.001) return;
        Vec3 dir = diff.scale(1.0 / len);

        // Orthonormal basis (u, v, dir)
        Vec3 up = Math.abs(dir.y) < 0.90 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 u = dir.cross(up).normalize();
        Vec3 v = dir.cross(u).normalize();

        double cableRadius = 0.045; // 4.5 cm thick cable
        int numSides = 6;

        // 1. Center glowing core wire
        int coreColor = active ? 0xFFFFFFFF : color;
        lines.add(new DrawableGizmoPrimitives.Line(p1, p2, coreColor, 3.0F));

        // 2. Outer cylindrical strands
        Vec3[] ring1 = new Vec3[numSides];
        Vec3[] ring2 = new Vec3[numSides];

        for (int i = 0; i < numSides; i++) {
            double angle = (2.0 * Math.PI * i) / numSides;
            Vec3 offset = u.scale(Math.cos(angle) * cableRadius).add(v.scale(Math.sin(angle) * cableRadius));
            ring1[i] = p1.add(offset);
            ring2[i] = p2.add(offset);
            lines.add(new DrawableGizmoPrimitives.Line(ring1[i], ring2[i], color, 3.5F));
        }

        // 3. Connect perimeter rings at endpoints (sockets)
        for (int i = 0; i < numSides; i++) {
            int next = (i + 1) % numSides;
            lines.add(new DrawableGizmoPrimitives.Line(ring1[i], ring1[next], color, 2.5F));
            lines.add(new DrawableGizmoPrimitives.Line(ring2[i], ring2[next], color, 2.5F));
        }

        // 4. Circumferential cable rings / collars spaced along the cable
        int intermediateRings = (int) Math.floor(len / 0.75);
        for (int s = 1; s <= intermediateRings; s++) {
            double t = (double) s / (intermediateRings + 1);
            Vec3 centerOnCable = p1.add(diff.scale(t));
            for (int i = 0; i < numSides; i++) {
                int next = (i + 1) % numSides;
                double a1 = (2.0 * Math.PI * i) / numSides;
                double a2 = (2.0 * Math.PI * next) / numSides;
                Vec3 pA = centerOnCable.add(u.scale(Math.cos(a1) * (cableRadius * 1.15)).add(v.scale(Math.sin(a1) * (cableRadius * 1.15))));
                Vec3 pB = centerOnCable.add(u.scale(Math.cos(a2) * (cableRadius * 1.15)).add(v.scale(Math.sin(a2) * (cableRadius * 1.15))));
                lines.add(new DrawableGizmoPrimitives.Line(pA, pB, color, 2.0F));
            }
        }

        // 5. Solid terminal plugs at both ends
        points.add(new DrawableGizmoPrimitives.Point(p1, color, 14.0F));
        points.add(new DrawableGizmoPrimitives.Point(p2, color, 14.0F));
        points.add(new DrawableGizmoPrimitives.Point(p1, 0xFFFFFFFF, 8.0F));
        points.add(new DrawableGizmoPrimitives.Point(p2, 0xFFFFFFFF, 8.0F));
    }

    /**
     * Renders a directional vector arrow pointing towards a distant transceiver (> 16 blocks).
     * Compact ~1.8 block arrow shaft + 3D arrowhead.
     */
    public static void renderDirectionVector(
            List<DrawableGizmoPrimitives.Line> lines,
            List<DrawableGizmoPrimitives.Point> points,
            Vec3 origin,
            Vec3 target,
            int color,
            boolean active
    ) {
        Vec3 diff = target.subtract(origin);
        double len = diff.length();
        if (len < 0.001) return;
        Vec3 dir = diff.scale(1.0 / len);

        double arrowLength = 1.80; // 1.8 blocks long
        Vec3 tip = origin.add(dir.scale(arrowLength));

        // Shaft as a thick Scrap Mechanic cable
        renderScrapMechanicCable(lines, points, origin, tip, color, active);

        // Orthonormal basis for arrowhead
        Vec3 up = Math.abs(dir.y) < 0.90 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 u = dir.cross(up).normalize();
        Vec3 v = dir.cross(u).normalize();

        double arrowHeadLen = 0.40;
        double arrowHeadWidth = 0.22;
        Vec3 base = tip.subtract(dir.scale(arrowHeadLen));

        // 4 fins flaring back from tip
        Vec3 fin1 = base.add(u.scale(arrowHeadWidth));
        Vec3 fin2 = base.add(u.scale(-arrowHeadWidth));
        Vec3 fin3 = base.add(v.scale(arrowHeadWidth));
        Vec3 fin4 = base.add(v.scale(-arrowHeadWidth));

        lines.add(new DrawableGizmoPrimitives.Line(tip, fin1, color, 4.0F));
        lines.add(new DrawableGizmoPrimitives.Line(tip, fin2, color, 4.0F));
        lines.add(new DrawableGizmoPrimitives.Line(tip, fin3, color, 4.0F));
        lines.add(new DrawableGizmoPrimitives.Line(tip, fin4, color, 4.0F));

        // Cross braces connecting fins
        lines.add(new DrawableGizmoPrimitives.Line(fin1, fin3, color, 2.5F));
        lines.add(new DrawableGizmoPrimitives.Line(fin3, fin2, color, 2.5F));
        lines.add(new DrawableGizmoPrimitives.Line(fin2, fin4, color, 2.5F));
        lines.add(new DrawableGizmoPrimitives.Line(fin4, fin1, color, 2.5F));

        // Tip glowing point
        points.add(new DrawableGizmoPrimitives.Point(tip, 0xFFFFFFFF, 10.0F));
    }

    /**
     * Renders a neat, compact antenna on top of the block when linked across dimensions.
     * Height: ~0.50 blocks above the block top face.
     * Features mast, crossbars, dish, and glowing beacon tip in the target dimension's color.
     */
    public static void renderCompactAntenna(
            List<DrawableGizmoPrimitives.Line> lines,
            List<DrawableGizmoPrimitives.Point> points,
            Vec3 blockCenter,
            int color,
            boolean active
    ) {
        // Base on top face of the block
        Vec3 base = new Vec3(blockCenter.x, Math.floor(blockCenter.y) + 1.0, blockCenter.z);
        double mastHeight = 0.50;
        Vec3 tip = base.add(0, mastHeight, 0);

        // 1. Vertical central antenna mast
        lines.add(new DrawableGizmoPrimitives.Line(base, tip, color, 4.0F));
        lines.add(new DrawableGizmoPrimitives.Line(base, tip, 0xFFFFFFFF, 2.0F));

        // 2. Base socket ring
        renderHorizontalRing(lines, base.add(0, 0.04, 0), 0.12, color, 2.5F);

        // 3. Lower crossbar at height +0.18 (radius 0.10)
        renderHorizontalRing(lines, base.add(0, 0.18, 0), 0.10, color, 2.5F);

        // 4. Middle receiver dish at height +0.34 (radius 0.18)
        renderHorizontalRing(lines, base.add(0, 0.34, 0), 0.18, color, 3.0F);
        // Diagonal cross struts on dish
        lines.add(new DrawableGizmoPrimitives.Line(base.add(0.18, 0.34, 0), base.add(-0.18, 0.34, 0), color, 2.0F));
        lines.add(new DrawableGizmoPrimitives.Line(base.add(0, 0.34, 0.18), base.add(0, 0.34, -0.18), color, 2.0F));

        // 5. 4 angled reception whiskers at tip (length 0.10, angled up and out)
        double wLen = 0.09;
        lines.add(new DrawableGizmoPrimitives.Line(tip, tip.add(wLen, 0.08, 0), color, 2.5F));
        lines.add(new DrawableGizmoPrimitives.Line(tip, tip.add(-wLen, 0.08, 0), color, 2.5F));
        lines.add(new DrawableGizmoPrimitives.Line(tip, tip.add(0, 0.08, wLen), color, 2.5F));
        lines.add(new DrawableGizmoPrimitives.Line(tip, tip.add(0, 0.08, -wLen), color, 2.5F));

        // 6. Glowing antenna beacon tip
        points.add(new DrawableGizmoPrimitives.Point(tip, color, active ? 13.0F : 8.0F));
        points.add(new DrawableGizmoPrimitives.Point(tip, 0xFFFFFFFF, active ? 7.0F : 4.0F));

        // Base node point at block center
        points.add(new DrawableGizmoPrimitives.Point(blockCenter, color, 10.0F));
    }

    private static void renderHorizontalRing(List<DrawableGizmoPrimitives.Line> lines, Vec3 center, double radius, int color, float width) {
        Vec3 pE = center.add(radius, 0, 0);
        Vec3 pS = center.add(0, 0, radius);
        Vec3 pW = center.add(-radius, 0, 0);
        Vec3 pN = center.add(0, 0, -radius);
        lines.add(new DrawableGizmoPrimitives.Line(pE, pS, color, width));
        lines.add(new DrawableGizmoPrimitives.Line(pS, pW, color, width));
        lines.add(new DrawableGizmoPrimitives.Line(pW, pN, color, width));
        lines.add(new DrawableGizmoPrimitives.Line(pN, pE, color, width));
    }

    /**
     * Adds an endpoint marker consisting of a central point and a 3D node star/cross.
     */
    private static void addEndpointMarker(List<DrawableGizmoPrimitives.Line> lines, List<DrawableGizmoPrimitives.Point> points, Vec3 pos, int color, float pointSize) {
        points.add(new DrawableGizmoPrimitives.Point(pos, color, pointSize));
        points.add(new DrawableGizmoPrimitives.Point(pos, 0xFFFFFFFF, pointSize * 0.55F));

        double r = 0.20;
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(-r, 0, 0), pos.add(r, 0, 0), color, 3.0F));
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(0, -r, 0), pos.add(0, r, 0), color, 3.0F));
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(0, 0, -r), pos.add(0, 0, r), color, 3.0F));

        renderHorizontalRing(lines, pos, r, color, 2.0F);
    }

    /**
     * Spawns atmospheric particles when holding the Network Linker.
     * Spawns subtle rising particles on top of transceiver blocks matching the connected dimension color!
     */
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.isPaused()) return;

        Player player = mc.player;
        Level level = mc.level;

        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof NetworkLinkerItem)) {
            held = player.getOffhandItem();
            if (!(held.getItem() instanceof NetworkLinkerItem)) {
                return;
            }
        }

        tickCounter++;
        if (tickCounter % 3 != 0) return;

        BlockPos playerPos = player.blockPosition();
        int searchRadius = 24;
        int minChunkX = (playerPos.getX() - searchRadius) >> 4;
        int maxChunkX = (playerPos.getX() + searchRadius) >> 4;
        int minChunkZ = (playerPos.getZ() - searchRadius) >> 4;
        int maxChunkZ = (playerPos.getZ() + searchRadius) >> 4;

        DustParticleOptions sculkDust = new DustParticleOptions(0x00F5D8, 0.8F);

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                LevelChunk chunk = level.getChunk(cx, cz);
                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    if (entry.getValue() instanceof WirelessTransceiverBlockEntity transceiver) {
                        if (transceiver.isNetworkActive()) {
                            BlockPos bPos = entry.getKey();

                            ResourceKey<Level> crossDim = null;
                            boolean sameDim = false;
                            for (WirelessTransceiverBlockEntity.TargetLink target : transceiver.getTargets()) {
                                if (target.dimension().equals(level.dimension())) {
                                    sameDim = true;
                                } else {
                                    crossDim = target.dimension();
                                }
                            }

                            // Emit colored particles from the antenna if cross-dimensional
                            if (crossDim != null) {
                                int dimRgb = getDimensionColor(crossDim) & 0x00FFFFFF;
                                DustParticleOptions dimDust = new DustParticleOptions(dimRgb, 0.9F);
                                level.addParticle(
                                        dimDust,
                                        bPos.getX() + 0.5 + (level.getRandom().nextDouble() - 0.5) * 0.25,
                                        bPos.getY() + 1.48,
                                        bPos.getZ() + 0.5 + (level.getRandom().nextDouble() - 0.5) * 0.25,
                                        0.0, 0.03, 0.0
                                );
                            } else if (sameDim) {
                                // Default sculk cyan particles
                                level.addParticle(
                                        sculkDust,
                                        bPos.getX() + 0.5 + (level.getRandom().nextDouble() - 0.5) * 0.4,
                                        bPos.getY() + 1.05,
                                        bPos.getZ() + 0.5 + (level.getRandom().nextDouble() - 0.5) * 0.4,
                                        0.0, 0.03, 0.0
                                );
                            }
                        }
                    }
                }
            }
        }
    }
}
