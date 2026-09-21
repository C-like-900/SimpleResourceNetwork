package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkerItem;
import net.minecraft.client.Minecraft;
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

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Handles client-side particle rendering when the player is holding the Network Linker tool.
 * - Active links: shows a streaming sculk-cyan particle line between linked transceivers.
 * - Pending setup: shows a streaming amber/gold particle line from the selected 1st transceiver
 *   to where the player is aiming (turning warning-red if > 16 blocks away).
 */
public class NetworkLinkerParticleHandler {

    private static int tickCounter = 0;

    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        Player player = mc.player;
        Level level = mc.level;

        // Check if player holds the Network Linker in either hand
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof NetworkLinkerItem)) {
            held = player.getOffhandItem();
            if (!(held.getItem() instanceof NetworkLinkerItem)) {
                return;
            }
        }

        tickCounter++;
        // Spawn particles every other tick for a fluid particle stream
        if (tickCounter % 2 != 0) return;

        // 1. Pending link setup mode (source transceiver selected)
        NetworkLinkData pending = held.get(ModDataComponents.NETWORK_LINK.get());
        if (pending != null && pending.dimension().equals(level.dimension().identifier().toString())) {
            BlockPos sourcePos = pending.pos();
            Vec3 targetPoint;
            HitResult hit = mc.hitResult;
            if (hit instanceof BlockHitResult bHit && bHit.getType() != HitResult.Type.MISS) {
                targetPoint = Vec3.atCenterOf(bHit.getBlockPos());
            } else {
                targetPoint = player.getEyePosition().add(player.getLookAngle().scale(3.0));
            }

            double dist = Math.sqrt(sourcePos.distToCenterSqr(targetPoint));
            boolean outOfRange = dist > 16.0;

            // Distinct amber/gold color when tuning; red warning if exceeding 16 blocks
            int setupColor = outOfRange ? 0xFF3333 : 0xFFA500;

            Vec3 startPoint = Vec3.atCenterOf(sourcePos);
            spawnParticleLine(level, startPoint, targetPoint, setupColor, 0.9F);
        }

        // 2. Active established links in player radius
        BlockPos playerPos = player.blockPosition();
        int searchRadius = 24;
        int minChunkX = (playerPos.getX() - searchRadius) >> 4;
        int maxChunkX = (playerPos.getX() + searchRadius) >> 4;
        int minChunkZ = (playerPos.getZ() - searchRadius) >> 4;
        int maxChunkZ = (playerPos.getZ() + searchRadius) >> 4;

        Set<String> drawnLinks = new HashSet<>();
        int sculkColor = 0x00F5D8; // Authentic Sculk Cyan / Soul Teal

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                LevelChunk chunk = level.getChunk(cx, cz);
                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    if (entry.getValue() instanceof WirelessTransceiverBlockEntity transceiver) {
                        BlockPos tPos = transceiver.getTargetPos();
                        if (tPos != null && transceiver.getTargetDim() != null && transceiver.getTargetDim().equals(level.dimension())) {
                            BlockPos bPos = entry.getKey();
                            // Avoid duplicating lines in bidirectional links
                            String key = bPos.compareTo(tPos) <= 0 ? (bPos + "<->" + tPos) : (tPos + "<->" + bPos);
                            if (drawnLinks.add(key)) {
                                Vec3 p1 = Vec3.atCenterOf(bPos);
                                Vec3 p2 = Vec3.atCenterOf(tPos);
                                spawnParticleLine(level, p1, p2, sculkColor, 0.75F);
                            }
                        }
                    }
                }
            }
        }
    }

    private static void spawnParticleLine(Level level, Vec3 from, Vec3 to, int color, float size) {
        double dist = from.distanceTo(to);
        if (dist < 0.2) return;

        int steps = Math.max(3, (int) (dist * 2.5));
        double flowOffset = (tickCounter % 20) / 20.0;
        DustParticleOptions dust = new DustParticleOptions(color, size);

        for (int i = 0; i < steps; i++) {
            double t = (i + flowOffset) / steps;
            if (t > 1.0) t -= 1.0;
            double px = from.x + (to.x - from.x) * t;
            double py = from.y + (to.y - from.y) * t;
            double pz = from.z + (to.z - from.z) * t;
            level.addParticle(dust, px, py, pz, 0.0, 0.0, 0.0);
        }
    }
}
