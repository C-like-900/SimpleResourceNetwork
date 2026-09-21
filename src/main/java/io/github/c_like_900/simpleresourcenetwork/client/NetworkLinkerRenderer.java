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
 * - ONE thick solid line for links (single volumetric glowing stroke, no ribs/cage).
 * - Spheres for all connection nodes (3D spherical wireframe orbs with glowing core).
 * - Single 1-to-1 connections per transceiver.
 * - Same dimension &lt;= 16 blocks: Single thick solid cable connecting the two node spheres.
 * - Same dimension &gt; 16 blocks (Dimensional Transceiver): Directional vector arrow pointing towards target block.
 * - Cross-dimensional link: Compact neat antenna with sphere node on top of the block rendered in the target dimension's color.
 * - Atmospheric colored particles rising from the antenna or transceiver top.
 */
public class NetworkLinkerRenderer {

    private static int tickCounter = 0;

    public static final int COLOR_SCULK_CYAN = 0xFF00F5D8;
    public static final int COLOR_SCULK_ELECTRIC = 0xFF00FFE5;
    public static final int COLOR_SCULK_TEAL = 0xFF00A896;
    public static final int COLOR_SCULK_DARK_TEAL = 0xFF006B62;
    public static final int COLOR_SETUP_WARN_RED = 0xFFFF3333;

    /**
     * Resolves a bright, vibrant glowing highlight for any line/point color.
     * Prevents washing out to pure white by preserving hue saturation.
     */
    public static int getHighlightColor(int color) {
        if (color == COLOR_SCULK_CYAN || color == COLOR_SCULK_TEAL || color == COLOR_SCULK_DARK_TEAL) {
            return COLOR_SCULK_ELECTRIC;
        }
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int rHi = Math.min(255, (int)(r * 1.3 + 40));
        int gHi = Math.min(255, (int)(g * 1.3 + 40));
        int bHi = Math.min(255, (int)(b * 1.3 + 40));
        return 0xFF000000 | (rHi << 16) | (gHi << 8) | bHi;
    }

    /**
     * Resolves a deeper, dimmer shade for inactive states while preserving color identity.
     */
    public static int getDimmerColor(int color) {
        if (color == COLOR_SCULK_CYAN || color == COLOR_SCULK_ELECTRIC) {
            return COLOR_SCULK_DARK_TEAL;
        }
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        return 0xFF000000 | ((int)(r * 0.65) << 16) | ((int)(g * 0.65) << 8) | (int)(b * 0.65);
    }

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
                int setupColor = outOfRange ? COLOR_SETUP_WARN_RED : COLOR_SCULK_CYAN;

                Vec3 startPoint = Vec3.atCenterOf(sourcePos);
                renderSphere(lines, points, startPoint, 0.18, setupColor, true);
                renderSphere(lines, points, targetPoint, 0.14, setupColor, true);
                renderThickLine(lines, points, startPoint, targetPoint, setupColor, true);
            } else {
                // Cross-dimensional pending link: render compact antenna at target in source dimension color
                Identifier srcDimId = Identifier.tryParse(pending.dimension());
                ResourceKey<Level> srcDimKey = srcDimId != null ? ResourceKey.create(Registries.DIMENSION, srcDimId) : Level.OVERWORLD;
                int setupColor = getDimensionColor(srcDimKey);

                renderCompactAntenna(lines, points, targetPoint, setupColor, true);
            }
        } else {
            // Hover highlight: If player is aiming at a transceiver, show a glowing sphere node on it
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
                    renderSphere(lines, points, aimCenter, 0.20, aimColor, true);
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
                                    // Near connection (<= 16 blocks): draw one thick line between two spheres
                                    String key = bPos.compareTo(tPos) <= 0 ? (bPos + "<->" + tPos) : (tPos + "<->" + bPos);
                                    if (drawnLinks.add(key)) {
                                        Vec3 p2 = Vec3.atCenterOf(tPos);
                                        int linkColor = active ? COLOR_SCULK_CYAN : COLOR_SCULK_TEAL;
                                        renderSphere(lines, points, p1, 0.18, linkColor, active);
                                        renderSphere(lines, points, p2, 0.18, linkColor, active);
                                        renderThickLine(lines, points, p1, p2, linkColor, active);
                                    }
                                } else {
                                    // Far connection (> 16 blocks): draw direction vector arrow
                                    String key = "VEC:" + bPos + "->" + tPos;
                                    if (drawnLinks.add(key)) {
                                        Vec3 p2 = Vec3.atCenterOf(tPos);
                                        int linkColor = active ? COLOR_SCULK_CYAN : COLOR_SCULK_TEAL;
                                        renderDirectionVector(lines, points, p1, p2, linkColor, active);
                                    }
                                }
                            } else {
                                // Cross-dimensional link: render neat compact antenna with sphere node on top of block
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
     * Renders a 3D spherical node using horizontal latitude rings and vertical meridians.
     */
    public static void renderSphere(
            List<DrawableGizmoPrimitives.Line> lines,
            List<DrawableGizmoPrimitives.Point> points,
            Vec3 center,
            double radius,
            int color,
            boolean active
    ) {
        int coreColor = active ? getHighlightColor(color) : color;
        int ringColor = active ? color : getDimmerColor(color);

        // 1. Central glowing core point
        points.add(new DrawableGizmoPrimitives.Point(center, ringColor, active ? 16.0F : 10.0F));
        points.add(new DrawableGizmoPrimitives.Point(center, coreColor, active ? 8.0F : 5.0F));

        int segments = 12;

        // 2. Latitude rings (horizontal circles)
        // Equator
        renderHorizontalCircle(lines, center, radius, segments, ringColor, active ? 3.0F : 2.0F);
        // Mid-latitudes (+/- 0.6 R)
        double rMid = radius * 0.80;
        double yMid = radius * 0.60;
        renderHorizontalCircle(lines, center.add(0, yMid, 0), rMid, segments, ringColor, active ? 2.5F : 1.5F);
        renderHorizontalCircle(lines, center.add(0, -yMid, 0), rMid, segments, ringColor, active ? 2.5F : 1.5F);

        // 3. Meridians (vertical circles through poles)
        // 4 meridians rotated by 0, 45, 90, 135 degrees around Y axis
        for (int m = 0; m < 4; m++) {
            double angle = m * Math.PI / 4.0;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);

            Vec3 prev = null;
            for (int i = 0; i <= segments; i++) {
                double theta = i * 2.0 * Math.PI / segments;
                double localR = radius * Math.cos(theta);
                double localY = radius * Math.sin(theta);
                Vec3 p = center.add(localR * cos, localY, localR * sin);
                if (prev != null) {
                    lines.add(new DrawableGizmoPrimitives.Line(prev, p, ringColor, active ? 2.5F : 1.5F));
                }
                prev = p;
            }
        }
    }

    private static void renderHorizontalCircle(List<DrawableGizmoPrimitives.Line> lines, Vec3 center, double radius, int segments, int color, float width) {
        Vec3 prev = null;
        for (int i = 0; i <= segments; i++) {
            double theta = i * 2.0 * Math.PI / segments;
            Vec3 p = center.add(Math.cos(theta) * radius, 0, Math.sin(theta) * radius);
            if (prev != null) {
                lines.add(new DrawableGizmoPrimitives.Line(prev, p, color, width));
            }
            prev = p;
        }
    }

    /**
     * Renders ONE thick solid connection line between two points.
     * Uses tightly packed parallel strands (radius ~0.024) with central core,
     * so they fuse into a single continuous solid cylindrical cable.
     * No ribs, no collars, no wire cage effect.
     */
    public static void renderThickLine(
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

        // Orthonormal basis
        Vec3 up = Math.abs(dir.y) < 0.90 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 u = dir.cross(up).normalize();
        Vec3 v = dir.cross(u).normalize();

        double cableRadius = 0.024; // ~2.4 cm radius (solid thick line)

        int coreColor = active ? getHighlightColor(color) : color;
        int strandColor = active ? color : getDimmerColor(color);

        // 1. Center glowing core wire (electric sculk cyan when active, NEVER pure white)
        lines.add(new DrawableGizmoPrimitives.Line(p1, p2, coreColor, 3.5F));

        // 2. Outer tightly-packed strands fusing into a single thick line
        int numStrands = 8;
        for (int i = 0; i < numStrands; i++) {
            double angle = (2.0 * Math.PI * i) / numStrands;
            Vec3 offset = u.scale(Math.cos(angle) * cableRadius).add(v.scale(Math.sin(angle) * cableRadius));
            lines.add(new DrawableGizmoPrimitives.Line(p1.add(offset), p2.add(offset), strandColor, 3.5F));
        }

        // 3. Inner fill strands
        for (int i = 0; i < 4; i++) {
            double angle = (i * Math.PI / 2.0) + (Math.PI / 8.0);
            Vec3 offset = u.scale(Math.cos(angle) * cableRadius * 0.5).add(v.scale(Math.sin(angle) * cableRadius * 0.5));
            lines.add(new DrawableGizmoPrimitives.Line(p1.add(offset), p2.add(offset), strandColor, 3.0F));
        }
    }

    /**
     * Renders a directional vector arrow pointing towards a distant transceiver (> 16 blocks).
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

        // Node sphere at transceiver
        renderSphere(lines, points, origin, 0.18, color, active);

        // One thick line for the arrow shaft
        renderThickLine(lines, points, origin, tip, color, active);

        // Orthonormal basis for arrowhead
        Vec3 up = Math.abs(dir.y) < 0.90 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 u = dir.cross(up).normalize();
        Vec3 v = dir.cross(u).normalize();

        double arrowHeadLen = 0.42;
        double arrowHeadWidth = 0.24;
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

        // Glowing sphere at the arrow tip
        renderSphere(lines, points, tip, 0.06, color, active);
    }

    /**
     * Renders a neat, compact antenna on top of the block when linked across dimensions.
     * Features a sphere at the block center, vertical mast, crossbars, dish, and a glowing node sphere at the top.
     */
    public static void renderCompactAntenna(
            List<DrawableGizmoPrimitives.Line> lines,
            List<DrawableGizmoPrimitives.Point> points,
            Vec3 blockCenter,
            int color,
            boolean active
    ) {
        // Node sphere at the block center
        renderSphere(lines, points, blockCenter, 0.18, color, active);

        // Base on top face of the block
        Vec3 base = new Vec3(blockCenter.x, Math.floor(blockCenter.y) + 1.0, blockCenter.z);
        double mastHeight = 0.48;
        Vec3 tip = base.add(0, mastHeight, 0);

        // Thick mast
        int mastHighlight = active ? getHighlightColor(color) : color;
        lines.add(new DrawableGizmoPrimitives.Line(base, tip, color, 4.0F));
        lines.add(new DrawableGizmoPrimitives.Line(base, tip, mastHighlight, 2.0F));

        // Mounting ring
        renderHorizontalCircle(lines, base.add(0, 0.08, 0), 0.10, 8, color, 2.5F);

        // Receiver dish
        renderHorizontalCircle(lines, base.add(0, 0.30, 0), 0.16, 8, color, 3.0F);
        lines.add(new DrawableGizmoPrimitives.Line(base.add(0.16, 0.30, 0), base.add(-0.16, 0.30, 0), color, 2.0F));
        lines.add(new DrawableGizmoPrimitives.Line(base.add(0, 0.30, 0.16), base.add(0, 0.30, -0.16), color, 2.0F));

        // 4 reception whiskers
        double wLen = 0.08;
        lines.add(new DrawableGizmoPrimitives.Line(tip, tip.add(wLen, 0.07, 0), color, 2.5F));
        lines.add(new DrawableGizmoPrimitives.Line(tip, tip.add(-wLen, 0.07, 0), color, 2.5F));
        lines.add(new DrawableGizmoPrimitives.Line(tip, tip.add(0, 0.07, wLen), color, 2.5F));
        lines.add(new DrawableGizmoPrimitives.Line(tip, tip.add(0, 0.07, -wLen), color, 2.5F));

        // Glowing sphere node at the antenna tip!
        renderSphere(lines, points, tip, 0.09, color, active);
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
