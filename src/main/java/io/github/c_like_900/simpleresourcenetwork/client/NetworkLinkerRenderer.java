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
 * - Active links: Sculk cyan line and endpoint node dots.
 * - Pending setup: Amber/gold line and dots (turning warning red if > 16 blocks).
 * - Subtle rising sculk particles on top of linked blocks.
 */
public class NetworkLinkerRenderer {

    private static int tickCounter = 0;

    private static final int COLOR_SCULK_CYAN = 0xFF00F5D8;
    private static final int COLOR_SETUP_AMBER = 0xFFFFA500;
    private static final int COLOR_SETUP_WARN_RED = 0xFFFF3333;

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
        if (pending != null && pending.dimension().equals(level.dimension().identifier().toString())) {
            BlockPos sourcePos = pending.pos();
            Vec3 targetPoint;
            HitResult hit = mc.hitResult;
            if (hit instanceof BlockHitResult bHit && bHit.getType() != HitResult.Type.MISS) {
                targetPoint = Vec3.atCenterOf(bHit.getBlockPos());
            } else {
                targetPoint = player.getEyePosition().add(player.getLookAngle().scale(3.5));
            }

            double dist = Math.sqrt(sourcePos.distToCenterSqr(targetPoint));
            boolean outOfRange = dist > 16.0;
            int setupColor = outOfRange ? COLOR_SETUP_WARN_RED : COLOR_SETUP_AMBER;

            Vec3 startPoint = Vec3.atCenterOf(sourcePos);
            lines.add(new DrawableGizmoPrimitives.Line(startPoint, targetPoint, setupColor, 4.0F));

            // Endpoint dots
            addEndpointMarker(lines, points, startPoint, setupColor, 12.0F);
            addEndpointMarker(lines, points, targetPoint, setupColor, 9.0F);
        } else {
            // Hover highlight: If player is aiming at a transceiver, show a node marker on it
            HitResult hit = mc.hitResult;
            if (hit instanceof BlockHitResult bHit && bHit.getType() != HitResult.Type.MISS) {
                BlockPos aimPos = bHit.getBlockPos();
                if (level.getBlockEntity(aimPos) instanceof WirelessTransceiverBlockEntity) {
                    Vec3 aimCenter = Vec3.atCenterOf(aimPos);
                    addEndpointMarker(lines, points, aimCenter, 0xFF00F5D8, 10.0F);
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
                        for (WirelessTransceiverBlockEntity.TargetLink target : transceiver.getTargets()) {
                            if (target.dimension().equals(level.dimension())) {
                                BlockPos tPos = target.pos();
                                String key = bPos.compareTo(tPos) <= 0 ? (bPos + "<->" + tPos) : (tPos + "<->" + bPos);
                                if (drawnLinks.add(key)) {
                                    Vec3 p1 = Vec3.atCenterOf(bPos);
                                    Vec3 p2 = Vec3.atCenterOf(tPos);

                                    boolean active = transceiver.isNetworkActive();
                                    int linkColor = active ? COLOR_SCULK_CYAN : 0xFF557788;
                                    float lineWidth = active ? 3.5F : 2.0F;

                                    lines.add(new DrawableGizmoPrimitives.Line(p1, p2, linkColor, lineWidth));
                                    addEndpointMarker(lines, points, p1, linkColor, active ? 12.0F : 8.0F);
                                    addEndpointMarker(lines, points, p2, linkColor, active ? 12.0F : 8.0F);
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
     * Also spawns subtle rising sculk dust on top of transceiver blocks so they're visibly active.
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
                            // Spawn rising particle on top of the block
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
