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

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Renders network links and link points when the player holds the Network Linker tool. - Hardware X-ray rendering
 * (alwaysOnTop): Lines and endpoint node points are visible THROUGH solid blocks. - ONE thick solid line for links
 * (single volumetric glowing stroke, no ribs/cage). - Spheres for all connection nodes (3D spherical wireframe orbs
 * with glowing core). - Multiple connections share the relay data channel color. - Same dimension: Full thick solid
 * beam connecting the two nodes, cleanly clipped to the client's effective render distance for distant links (even
 * millions of blocks away). - Cross-dimensional link: Compact neat antenna with sphere node on top of the block
 * rendered in the target dimension's color. - Atmospheric colored particles rising from the antenna or transceiver top.
 */
public class NetworkLinkerRenderer {

    private static int tickCounter = 0;

    public static final int COLOR_ACTIVE_LIGHT_BLUE = 0xFF38A5FF; // Чистый яркий небесно-голубой (Sky Blue, #38A5FF)
    public static final int COLOR_INACTIVE_BLUE = 0xFF38A5FF; // Соединения всегда голубые (Sky Blue)
    public static final int COLOR_SETUP_ORANGE = 0xFFFF9500; // Яркий оранжевый при связывании
    public static final int COLOR_SETUP_WARN_RED = 0xFFFF2222; // Предупреждающий красный при превышении дальности

    // Backward-compatibility alias
    public static final int COLOR_SCULK_CYAN = COLOR_ACTIVE_LIGHT_BLUE;

    /**
     * Resolves a bright, vibrant glowing highlight for any line/point color. Prevents washing out to pure white by
     * preserving hue saturation.
     */
    public static int getHighlightColor(int color) {
        if (color == COLOR_ACTIVE_LIGHT_BLUE) {
            return 0xFF80CAFF;
        }
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int rHi = Math.min(255, (int) (r * 1.2 + 35));
        int gHi = Math.min(255, (int) (g * 1.2 + 35));
        int bHi = Math.min(255, (int) (b * 1.2 + 35));
        return 0xFF000000 | (rHi << 16) | (gHi << 8) | bHi;
    }

    /** Resolves a deeper, dimmer shade for inactive states while preserving color identity. */
    public static int getDimmerColor(int color) {
        if (color == COLOR_ACTIVE_LIGHT_BLUE) {
            return 0xFF2A84C8;
        }
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        return 0xFF000000 | ((int) (r * 0.65) << 16) | ((int) (g * 0.65) << 8) | (int) (b * 0.65);
    }

    /** Resolves the canonical theme color for any Minecraft or modded dimension. */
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

    /** Localized name for standard dimensions. */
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
     * Submits X-Ray lines and endpoint points during level rendering. With alwaysOnTop = true, depth buffer is cleared,
     * rendering geometry through solid blocks!
     */
    public static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }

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
        if (camera == null) {
            return;
        }

        DrawableGizmoPrimitives primitives = new DrawableGizmoPrimitives();

        // 1. Pending link setup: snap ONLY to other transceivers and render X-ray dots on every transceiver in range!
        NetworkLinkData pending = held.get(ModDataComponents.NETWORK_LINK.get());
        BlockPos aimedTransceiverPos = null;
        if (pending != null) {
            boolean sameDim = pending.dimension().equals(level.dimension().identifier().toString());
            BlockPos sourcePos = pending.pos();
            WirelessTransceiverBlockEntity sourceRelay =
                    sameDim && level.getBlockEntity(sourcePos) instanceof WirelessTransceiverBlockEntity relay
                            ? relay
                            : null;

            HitResult hit = mc.hitResult;
            if (hit instanceof BlockHitResult bHit
                    && bHit.getType() == HitResult.Type.BLOCK
                    && level.getBlockEntity(bHit.getBlockPos()) instanceof WirelessTransceiverBlockEntity
                    && !(sameDim && bHit.getBlockPos().equals(sourcePos))) {
                aimedTransceiverPos = bHit.getBlockPos();
            } else {
                aimedTransceiverPos =
                        NetworkLinkerItem.findAimedTransceiver(
                                level, player, pending, NetworkLinkerItem.THROUGH_BLOCK_LINK_RANGE);
            }

            if (sameDim) {
                int sourceColor = sourceRelay != null ? sourceRelay.getRelayChannel().color() : COLOR_ACTIVE_LIGHT_BLUE;
                Vec3 startPoint = Vec3.atCenterOf(sourcePos);
                renderSolidSphere(primitives, startPoint, 0.10, sourceColor, true);

                if (aimedTransceiverPos != null
                        && level.getBlockEntity(aimedTransceiverPos)
                                instanceof WirelessTransceiverBlockEntity aimedRelay) {
                    int previewColor =
                            resolveCandidateColor(level, sourcePos, sourceRelay, aimedTransceiverPos, aimedRelay, true);
                    renderThickLine(primitives, startPoint, Vec3.atCenterOf(aimedTransceiverPos), previewColor, true);
                }
            } else if (aimedTransceiverPos != null
                    && level.getBlockEntity(aimedTransceiverPos) instanceof WirelessTransceiverBlockEntity aimedRelay) {
                Identifier srcDimId = Identifier.tryParse(pending.dimension());
                ResourceKey<Level> srcDimKey =
                        srcDimId != null ? ResourceKey.create(Registries.DIMENSION, srcDimId) : Level.OVERWORLD;
                int setupColor = aimedRelay.isDimensional() ? getDimensionColor(srcDimKey) : COLOR_SETUP_WARN_RED;
                renderCompactAntenna(primitives, Vec3.atCenterOf(aimedTransceiverPos), setupColor, true);
            }
        } else {
            // Hover highlight: If player is aiming at a transceiver, show a glowing sphere node on it
            HitResult hit = mc.hitResult;
            if (hit instanceof BlockHitResult bHit && bHit.getType() != HitResult.Type.MISS) {
                BlockPos aimPos = bHit.getBlockPos();
                if (level.getBlockEntity(aimPos) instanceof WirelessTransceiverBlockEntity transceiver) {
                    Vec3 aimCenter = Vec3.atCenterOf(aimPos);
                    int aimColor = transceiver.getRelayChannel().color();
                    renderSolidSphere(primitives, aimCenter, 0.09, aimColor, true);
                }
            }
        }

        // 2. Active established links + X-ray target dots on all nearby transceivers while linking!
        BlockPos playerPos = player.blockPosition();
        double maxRenderDist = Math.max(32.0, mc.options.getEffectiveRenderDistance() * 16.0);
        int linkScanRadius = Math.clamp((int) maxRenderDist, 48, 128);
        int searchRadius = pending != null ? Math.max(96, linkScanRadius) : linkScanRadius;
        int minChunkX = (playerPos.getX() - searchRadius) >> 4;
        int maxChunkX = (playerPos.getX() + searchRadius) >> 4;
        int minChunkZ = (playerPos.getZ() - searchRadius) >> 4;
        int maxChunkZ = (playerPos.getZ() + searchRadius) >> 4;

        boolean pendingSameDim =
                pending != null && pending.dimension().equals(level.dimension().identifier().toString());
        BlockPos pendingSourcePos = pending != null ? pending.pos() : null;
        WirelessTransceiverBlockEntity pendingSourceRelay =
                pendingSameDim
                                && pendingSourcePos != null
                                && level.getBlockEntity(pendingSourcePos)
                                        instanceof WirelessTransceiverBlockEntity relay
                        ? relay
                        : null;

        Set<String> drawnLinks = new HashSet<>();

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                if (!level.hasChunk(cx, cz)) {
                    continue;
                }
                LevelChunk chunk = level.getChunk(cx, cz);
                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    if (entry.getValue() instanceof WirelessTransceiverBlockEntity transceiver) {
                        BlockPos bPos = entry.getKey();
                        Vec3 p1 = Vec3.atCenterOf(bPos);
                        boolean active = transceiver.isNetworkActive();

                        // While linking, every other transceiver renders a bright X-ray dot through blocks.
                        if (pending != null && !(pendingSameDim && bPos.equals(pendingSourcePos))) {
                            int dotColor =
                                    resolveCandidateColor(
                                            level,
                                            pendingSourcePos,
                                            pendingSourceRelay,
                                            bPos,
                                            transceiver,
                                            pendingSameDim);
                            double dotRadius = bPos.equals(aimedTransceiverPos) ? 0.135 : 0.095;
                            renderSolidSphere(primitives, p1, dotRadius, dotColor, true);
                        }

                        if (bPos.distSqr(playerPos) > (double) linkScanRadius * linkScanRadius) {
                            continue;
                        }

                        for (WirelessTransceiverBlockEntity.TargetLink target : transceiver.getTargets()) {
                            if (target.dimension().equals(level.dimension())) {
                                BlockPos tPos = target.pos();
                                Vec3 p2 = Vec3.atCenterOf(tPos);
                                double dist = p1.distanceTo(p2);
                                int linkColor = transceiver.getRelayChannel().color();

                                if (dist <= maxRenderDist) {
                                    // Within render distance: draw full solid beam between both node spheres
                                    String key =
                                            bPos.compareTo(tPos) <= 0 ? (bPos + "<->" + tPos) : (tPos + "<->" + bPos);
                                    if (drawnLinks.add(key)) {
                                        renderSolidSphere(primitives, p1, 0.08, linkColor, active);
                                        renderSolidSphere(primitives, p2, 0.08, linkColor, active);
                                        renderThickLine(primitives, p1, p2, linkColor, active);
                                    }
                                } else {
                                    // Beyond render distance (even millions of blocks away): draw full solid beam
                                    // straight toward the target clipped cleanly to client render distance!
                                    String key = "FAR:" + bPos + "->" + tPos;
                                    if (drawnLinks.add(key)) {
                                        Vec3 horizonEnd = clampLineToRenderDistance(p1, p2, maxRenderDist);
                                        renderSolidSphere(primitives, p1, 0.08, linkColor, active);
                                        renderThickLine(primitives, p1, horizonEnd, linkColor, active);
                                    }
                                }
                            } else {
                                // Cross-dimensional link: render neat compact antenna with sphere node on top of block
                                String crossKey =
                                        "ANTENNA:" + bPos + "->" + target.dimension().identifier() + "@" + target.pos();
                                if (drawnLinks.add(crossKey)) {
                                    int dimColor = transceiver.getRelayChannel().color();
                                    renderCompactAntenna(primitives, p1, dimColor, active);
                                }
                            }
                        }
                    }
                }
            }
        }

        primitives.submit(event.getSubmitNodeCollector(), camera, true);
    }

    private static int resolveCandidateColor(
            Level level,
            BlockPos sourcePos,
            WirelessTransceiverBlockEntity sourceRelay,
            BlockPos candidatePos,
            WirelessTransceiverBlockEntity candidate,
            boolean sameDim) {
        if (!sameDim) {
            return candidate.isDimensional() && candidate.canAddConnection()
                    ? candidate.getRelayChannel().color()
                    : COLOR_SETUP_WARN_RED;
        }
        if (sourceRelay != null
                && (sourceRelay.hasTarget(level.dimension(), candidatePos)
                        || candidate.hasTarget(level.dimension(), sourcePos))) {
            return 0xFFFFDD33; // Already linked -> clicking will toggle disconnect
        }
        boolean dimensional = sourceRelay != null && sourceRelay.isDimensional() && candidate.isDimensional();
        int maxRange = Math.max(sourceRelay != null ? sourceRelay.getLinkRange() : 16, candidate.getLinkRange());
        boolean inRange = dimensional || Math.sqrt(sourcePos.distSqr(candidatePos)) <= maxRange;
        boolean channelOk =
                sourceRelay == null || WirelessTransceiverBlockEntity.channelsCompatible(sourceRelay, candidate);
        boolean hasSlots = candidate.canAddConnection() && (sourceRelay == null || sourceRelay.canAddConnection());
        if (!inRange || !channelOk || !hasSlots) {
            return COLOR_SETUP_WARN_RED;
        }
        return sourceRelay != null ? sourceRelay.getRelayChannel().color() : candidate.getRelayChannel().color();
    }

    /** Renders a clean, opaque 3D solid sphere node with flat uniform glowing color (no shadows). */
    public static void renderSolidSphere(
            DrawableGizmoPrimitives primitives, Vec3 center, double radius, int color, boolean active) {
        int coreColor = active ? getHighlightColor(color) : color;

        // 3D solid sphere surface using filled quads (no shadows, flat uniform bright color)
        int latBands = 6;
        int lonSlices = 10;

        for (int i = 0; i < latBands; i++) {
            double lat0 = -Math.PI / 2.0 + (Math.PI * i) / latBands;
            double lat1 = -Math.PI / 2.0 + (Math.PI * (i + 1)) / latBands;

            double y0 = Math.sin(lat0) * radius;
            double r0 = Math.cos(lat0) * radius;
            double y1 = Math.sin(lat1) * radius;
            double r1 = Math.cos(lat1) * radius;

            for (int j = 0; j < lonSlices; j++) {
                double lon0 = (2.0 * Math.PI * j) / lonSlices;
                double lon1 = (2.0 * Math.PI * (j + 1)) / lonSlices;

                Vec3 p00 = center.add(r0 * Math.cos(lon0), y0, r0 * Math.sin(lon0));
                Vec3 p01 = center.add(r0 * Math.cos(lon1), y0, r0 * Math.sin(lon1));
                Vec3 p11 = center.add(r1 * Math.cos(lon1), y1, r1 * Math.sin(lon1));
                Vec3 p10 = center.add(r1 * Math.cos(lon0), y1, r1 * Math.sin(lon0));

                primitives.addQuad(p00, p01, p11, p10, color);
            }
        }
    }

    public static void renderSphere(
            DrawableGizmoPrimitives primitives, Vec3 center, double radius, int color, boolean active) {
        renderSolidSphere(primitives, center, radius, color, active);
    }

    private static void renderHorizontalCircle(
            DrawableGizmoPrimitives primitives, Vec3 center, double radius, int segments, int color, float width) {
        Vec3 prev = null;
        for (int i = 0; i <= segments; i++) {
            double theta = i * 2.0 * Math.PI / segments;
            Vec3 p = center.add(Math.cos(theta) * radius, 0, Math.sin(theta) * radius);
            if (prev != null) {
                primitives.addLine(prev, p, color, width);
            }
            prev = p;
        }
    }

    /** Clips a distant same-dimension link beam cleanly to the client's effective render distance. */
    public static Vec3 clampLineToRenderDistance(Vec3 start, Vec3 target, double maxRenderDist) {
        Vec3 diff = target.subtract(start);
        double len = diff.length();
        double limit = Math.max(16.0, maxRenderDist);
        if (len <= limit || len < 0.001) {
            return target;
        }
        return start.add(diff.scale(limit / len));
    }

    /**
     * Renders a real 3D solid volumetric cylindrical cable between two points. Uses an 8-sided 3D polygonal tube of
     * solid quads. Shadows are DISABLED: all faces render at uniform full brightness.
     */
    public static void renderThickLine(
            DrawableGizmoPrimitives primitives, Vec3 p1, Vec3 p2, int color, boolean active) {
        Vec3 diff = p2.subtract(p1);
        double len = diff.length();
        if (len < 0.001) {
            return;
        }
        Vec3 dir = diff.scale(1.0 / len);

        // Orthonormal basis perpendicular to the cable direction
        Vec3 up = Math.abs(dir.y) < 0.90 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 u = dir.cross(up).normalize();
        Vec3 v = dir.cross(u).normalize();

        // Solid cable radius: 0.038 blocks = 3.8 cm radius (7.6 cm thick cable)
        double radius = 0.038;

        int numSides = 8;
        Vec3[] ring1 = new Vec3[numSides];
        Vec3[] ring2 = new Vec3[numSides];

        for (int i = 0; i < numSides; i++) {
            double angle = (2.0 * Math.PI * i) / numSides;
            Vec3 offset = u.scale(Math.cos(angle) * radius).add(v.scale(Math.sin(angle) * radius));
            ring1[i] = p1.add(offset);
            ring2[i] = p2.add(offset);
        }

        // Render each face of the 8-sided 3D cylinder (no shadows: pure uniform color!)
        for (int i = 0; i < numSides; i++) {
            int next = (i + 1) % numSides;
            Vec3 a = ring1[i];
            Vec3 b = ring1[next];
            Vec3 c = ring2[next];
            Vec3 d = ring2[i];

            primitives.addQuad(a, b, c, d, color);
        }
    }

    /** Renders a directional vector arrow pointing towards a distant transceiver (> 16 blocks). */
    public static void renderDirectionVector(
            DrawableGizmoPrimitives primitives, Vec3 origin, Vec3 target, int color, boolean active) {
        Vec3 diff = target.subtract(origin);
        double len = diff.length();
        if (len < 0.001) {
            return;
        }
        Vec3 dir = diff.scale(1.0 / len);

        double arrowLength = 1.60;
        Vec3 tip = origin.add(dir.scale(arrowLength));

        // Node sphere at transceiver
        renderSolidSphere(primitives, origin, 0.08, color, active);

        // One thick line for the arrow shaft
        renderThickLine(primitives, origin, tip, color, active);

        // Orthonormal basis for arrowhead
        Vec3 up = Math.abs(dir.y) < 0.90 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 u = dir.cross(up).normalize();
        Vec3 v = dir.cross(u).normalize();

        double arrowHeadLen = 0.36;
        double arrowHeadWidth = 0.18;
        Vec3 base = tip.subtract(dir.scale(arrowHeadLen));

        // 4 fins flaring back from tip
        Vec3 fin1 = base.add(u.scale(arrowHeadWidth));
        Vec3 fin2 = base.add(u.scale(-arrowHeadWidth));
        Vec3 fin3 = base.add(v.scale(arrowHeadWidth));
        Vec3 fin4 = base.add(v.scale(-arrowHeadWidth));

        // Solid arrowhead faces (no shadows, pure uniform color)
        primitives.addQuad(tip, fin1, base, fin3, color);
        primitives.addQuad(tip, fin3, base, fin2, color);
        primitives.addQuad(tip, fin2, base, fin4, color);
        primitives.addQuad(tip, fin4, base, fin1, color);

        primitives.addLine(tip, fin1, color, 3.0F);
        primitives.addLine(tip, fin2, color, 3.0F);
        primitives.addLine(tip, fin3, color, 3.0F);
        primitives.addLine(tip, fin4, color, 3.0F);

        // Glowing small sphere at arrow tip
        renderSolidSphere(primitives, tip, 0.04, color, active);
    }

    /**
     * Renders a neat, compact antenna on top of the block when linked across dimensions. Features a sphere at the block
     * center, vertical mast, crossbars, dish, and a glowing node sphere at the top.
     */
    public static void renderCompactAntenna(
            DrawableGizmoPrimitives primitives, Vec3 blockCenter, int color, boolean active) {
        // Node sphere at the block center
        renderSolidSphere(primitives, blockCenter, 0.08, color, active);

        // Base on top face of the block
        Vec3 base = new Vec3(blockCenter.x, Math.floor(blockCenter.y) + 1.0, blockCenter.z);
        double mastHeight = 0.44;
        Vec3 tip = base.add(0, mastHeight, 0);

        // Thick mast (one thick line!)
        renderThickLine(primitives, base, tip, color, active);

        // Mounting ring
        renderHorizontalCircle(primitives, base.add(0, 0.08, 0), 0.09, 8, color, 2.0F);

        // Receiver dish
        renderHorizontalCircle(primitives, base.add(0, 0.28, 0), 0.14, 8, color, 2.5F);
        primitives.addLine(base.add(0.14, 0.28, 0), base.add(-0.14, 0.28, 0), color, 2.0F);
        primitives.addLine(base.add(0, 0.28, 0.14), base.add(0, 0.28, -0.14), color, 2.0F);

        // 4 reception whiskers
        double wLen = 0.07;
        primitives.addLine(tip, tip.add(wLen, 0.06, 0), color, 2.0F);
        primitives.addLine(tip, tip.add(-wLen, 0.06, 0), color, 2.0F);
        primitives.addLine(tip, tip.add(0, 0.06, wLen), color, 2.0F);
        primitives.addLine(tip, tip.add(0, 0.06, -wLen), color, 2.0F);

        // Glowing sphere node at the antenna tip!
        renderSolidSphere(primitives, tip, 0.05, color, active);
    }

    /**
     * Spawns atmospheric particles when holding the Network Linker. Spawns subtle rising particles on top of
     * transceiver blocks matching the connected dimension color!
     */
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.isPaused()) {
            return;
        }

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
        if (tickCounter % 3 != 0) {
            return;
        }

        BlockPos playerPos = player.blockPosition();
        int searchRadius = 24;
        int minChunkX = (playerPos.getX() - searchRadius) >> 4;
        int maxChunkX = (playerPos.getX() + searchRadius) >> 4;
        int minChunkZ = (playerPos.getZ() - searchRadius) >> 4;
        int maxChunkZ = (playerPos.getZ() + searchRadius) >> 4;

        DustParticleOptions sculkDust = new DustParticleOptions(0x00F5D8, 0.8F);

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                if (!level.hasChunk(cx, cz)) {
                    continue;
                }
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
                                int dimRgb = transceiver.getRelayChannel().color() & 0x00FFFFFF;
                                DustParticleOptions dimDust = new DustParticleOptions(dimRgb, 0.9F);
                                level.addParticle(
                                        dimDust,
                                        bPos.getX() + 0.5 + (level.getRandom().nextDouble() - 0.5) * 0.25,
                                        bPos.getY() + 1.48,
                                        bPos.getZ() + 0.5 + (level.getRandom().nextDouble() - 0.5) * 0.25,
                                        0.0,
                                        0.03,
                                        0.0);
                            } else if (sameDim) {
                                // Default sculk cyan particles
                                level.addParticle(
                                        new DustParticleOptions(
                                                transceiver.getRelayChannel().color() & 0x00FFFFFF, 0.8F),
                                        bPos.getX() + 0.5 + (level.getRandom().nextDouble() - 0.5) * 0.4,
                                        bPos.getY() + 1.05,
                                        bPos.getZ() + 0.5 + (level.getRandom().nextDouble() - 0.5) * 0.4,
                                        0.0,
                                        0.03,
                                        0.0);
                            }
                        }
                    }
                }
            }
        }
    }
}
