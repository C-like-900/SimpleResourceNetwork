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
 * - Adjacent blocks: Center-to-center line and both endpoint dots are clearly visible through solid cubes.
 * - Distinct endpoint points: Distinct dots and 3D node markers at the linked blocks.
 * - Active intra-dimensional links: Sculk cyan line and endpoint node dots.
 * - Active cross-dimensional links: Glowing 3D gyroscopic core, ascending dimensional rift tether beam,
 *   and expanding portal vortex rings rendered in the TARGET DIMENSION'S COLOR!
 * - Pending setup: Amber/gold line and dots (turning warning red if > 16 blocks), or dimensional portal beam.
 * - Atmospheric particles matching dimension colors on top of linked blocks.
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
                boolean outOfRange = dist > 16.0;
                int setupColor = outOfRange ? COLOR_SETUP_WARN_RED : COLOR_SETUP_AMBER;

                Vec3 startPoint = Vec3.atCenterOf(sourcePos);
                lines.add(new DrawableGizmoPrimitives.Line(startPoint, targetPoint, setupColor, 4.0F));

                // Endpoint dots
                addEndpointMarker(lines, points, startPoint, setupColor, 12.0F);
                addEndpointMarker(lines, points, targetPoint, setupColor, 9.0F);
            } else {
                // Cross-dimensional pending link!
                Identifier srcDimId = Identifier.tryParse(pending.dimension());
                ResourceKey<Level> srcDimKey = srcDimId != null ? ResourceKey.create(Registries.DIMENSION, srcDimId) : Level.OVERWORLD;
                int setupColor = getDimensionColor(srcDimKey);

                renderCrossDimensionalLink(lines, points, targetPoint, setupColor, true);
            }
        } else {
            // Hover highlight: If player is aiming at a transceiver, show a node marker on it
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
                    addEndpointMarker(lines, points, aimCenter, aimColor, 10.0F);
                }
            }
        }

        // 2. Active established links in player radius
        BlockPos playerPos = player.blockPosition();
        int searchRadius = 32;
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
                                String key = bPos.compareTo(tPos) <= 0 ? (bPos + "<->" + tPos) : (tPos + "<->" + bPos);
                                if (drawnLinks.add(key)) {
                                    Vec3 p2 = Vec3.atCenterOf(tPos);

                                    int linkColor = active ? COLOR_SCULK_CYAN : 0xFF557788;
                                    float lineWidth = active ? 3.5F : 2.0F;

                                    lines.add(new DrawableGizmoPrimitives.Line(p1, p2, linkColor, lineWidth));
                                    addEndpointMarker(lines, points, p1, linkColor, active ? 12.0F : 8.0F);
                                    addEndpointMarker(lines, points, p2, linkColor, active ? 12.0F : 8.0F);
                                }
                            } else {
                                // Cross-dimensional link to another dimension!
                                String crossKey = "CROSS:" + bPos + "->" + target.dimension().identifier() + "@" + target.pos();
                                if (drawnLinks.add(crossKey)) {
                                    int dimColor = getDimensionColor(target.dimension());
                                    renderCrossDimensionalLink(lines, points, p1, dimColor, active);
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
     * Renders an interdimensional portal link reaching across dimensions.
     * Consists of:
     * - A glowing 3D gyroscopic core (3 perpendicular orbital rings) at the transceiver.
     * - A vertical dimensional rift beam shooting upwards into the higher realm.
     * - 3 ascending portal vortex rings expanding along the beam.
     * - A rift apex star node at the top of the beam.
     */
    private static void renderCrossDimensionalLink(
            List<DrawableGizmoPrimitives.Line> lines,
            List<DrawableGizmoPrimitives.Point> points,
            Vec3 pos,
            int color,
            boolean active
    ) {
        float lineWidth = active ? 3.5F : 2.0F;
        float corePointSize = active ? 14.0F : 8.0F;

        // 1. Center glowing point
        points.add(new DrawableGizmoPrimitives.Point(pos, color, corePointSize));

        // 2. 3D Gyroscopic Core (3 perpendicular diamond rings at pos, radius 0.28)
        double r = 0.28;
        // Horizontal ring (XZ plane)
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(r, 0, 0), pos.add(0, 0, r), color, lineWidth));
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(0, 0, r), pos.add(-r, 0, 0), color, lineWidth));
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(-r, 0, 0), pos.add(0, 0, -r), color, lineWidth));
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(0, 0, -r), pos.add(r, 0, 0), color, lineWidth));

        // Vertical ring 1 (XY plane)
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(r, 0, 0), pos.add(0, r, 0), color, 2.0F));
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(0, r, 0), pos.add(-r, 0, 0), color, 2.0F));
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(-r, 0, 0), pos.add(0, -r, 0), color, 2.0F));
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(0, -r, 0), pos.add(r, 0, 0), color, 2.0F));

        // Vertical ring 2 (YZ plane)
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(0, 0, r), pos.add(0, r, 0), color, 2.0F));
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(0, r, 0), pos.add(0, 0, -r), color, 2.0F));
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(0, 0, -r), pos.add(0, -r, 0), color, 2.0F));
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(0, -r, 0), pos.add(0, 0, r), color, 2.0F));

        // 3. Vertical dimensional rift tether beam (height 4.0 blocks)
        double beamHeight = 4.0;
        Vec3 topPoint = pos.add(0, beamHeight, 0);
        lines.add(new DrawableGizmoPrimitives.Line(pos, topPoint, color, lineWidth));

        // 4. Ascending portal vortex rings along the beam
        renderHorizontalRing(lines, pos.add(0, 1.2, 0), 0.35, color, 2.0F);
        renderHorizontalRing(lines, pos.add(0, 2.4, 0), 0.50, color, 2.5F);
        renderHorizontalRing(lines, pos.add(0, 3.6, 0), 0.65, color, 2.5F);

        // 5. Apex rift node marker
        addEndpointMarker(lines, points, topPoint, color, active ? 12.0F : 7.0F);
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
        // Large central point
        points.add(new DrawableGizmoPrimitives.Point(pos, color, pointSize));

        // 3D cross axes (0.2 blocks in each direction)
        double r = 0.20;
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(-r, 0, 0), pos.add(r, 0, 0), color, 3.0F));
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(0, -r, 0), pos.add(0, r, 0), color, 3.0F));
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(0, 0, -r), pos.add(0, 0, r), color, 3.0F));

        // Diamond ring in the horizontal plane around the point
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(r, 0, 0), pos.add(0, 0, r), color, 2.0F));
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(0, 0, r), pos.add(-r, 0, 0), color, 2.0F));
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(-r, 0, 0), pos.add(0, 0, -r), color, 2.0F));
        lines.add(new DrawableGizmoPrimitives.Line(pos.add(0, 0, -r), pos.add(r, 0, 0), color, 2.0F));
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

                            List<ResourceKey<Level>> crossDims = new ArrayList<>();
                            boolean hasSameDim = false;
                            for (WirelessTransceiverBlockEntity.TargetLink target : transceiver.getTargets()) {
                                if (target.dimension().equals(level.dimension())) {
                                    hasSameDim = true;
                                } else {
                                    crossDims.add(target.dimension());
                                }
                            }

                            // Emit colored particles for cross-dimensional links
                            if (!crossDims.isEmpty()) {
                                for (ResourceKey<Level> cDim : crossDims) {
                                    int dimRgb = getDimensionColor(cDim) & 0x00FFFFFF;
                                    DustParticleOptions dimDust = new DustParticleOptions(dimRgb, 0.9F);
                                    level.addParticle(
                                            dimDust,
                                            bPos.getX() + 0.5 + (level.getRandom().nextDouble() - 0.5) * 0.45,
                                            bPos.getY() + 1.05,
                                            bPos.getZ() + 0.5 + (level.getRandom().nextDouble() - 0.5) * 0.45,
                                            0.0, 0.04, 0.0
                                    );
                                }
                            }

                            // Emit standard sculk cyan particles for same-dimension or default
                            if (hasSameDim || crossDims.isEmpty()) {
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
