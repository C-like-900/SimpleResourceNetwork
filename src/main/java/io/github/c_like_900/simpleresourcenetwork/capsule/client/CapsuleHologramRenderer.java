package io.github.c_like_900.simpleresourcenetwork.capsule.client;

import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleData;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleItem;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleMath;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleSerializer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import java.util.List;

/**
 * Lightweight zero-lag 3D wireframe hologram when holding a {@link QuantumCapsuleItem} in world:
 *
 * <ul>
 *   <li><b>Empty Capsule:</b> cyan capture cube matching {@link QuantumCapsuleMath#computeCaptureOrigin} 1:1.
 *   <li><b>Filled Capsule:</b> emerald deployment box with North orientation arrow; turns amber-red and highlights
 *       obstructed cells whenever any non-replaceable block overlaps the target region.
 * </ul>
 */
public final class CapsuleHologramRenderer {
    private static final int COLOR_CAPTURE = 0xE04BE5FF;
    private static final int COLOR_DEPLOY_OK = 0xE04ADE80;
    private static final int COLOR_DEPLOY_BLOCKED = 0xE8FF5A5F;
    private static final int COLOR_OBSTRUCTION = 0xF0FF3B30;
    private static final int COLOR_ARROW = 0xF0C084FC;

    private CapsuleHologramRenderer() {}

    public static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        ItemStack held = mc.player.getMainHandItem();
        if (!(held.getItem() instanceof QuantumCapsuleItem)) {
            held = mc.player.getOffhandItem();
            if (!(held.getItem() instanceof QuantumCapsuleItem)) {
                return;
            }
        }
        HitResult hitResult = mc.hitResult;
        if (!(hitResult instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) {
            return;
        }
        CameraRenderState camera = event.getLevelRenderState().cameraRenderState;
        if (camera == null) {
            return;
        }

        BlockPos hitPos = bhr.getBlockPos();
        Direction face = bhr.getDirection();
        QuantumCapsuleData data = QuantumCapsuleItem.getData(held);
        DrawableGizmoPrimitives primitives = new DrawableGizmoPrimitives();

        if (!data.hasContent()) {
            int s = data.captureSize();
            int[] org = QuantumCapsuleMath.computeCaptureOrigin(hitPos.getX(), hitPos.getY(), hitPos.getZ(), s);
            addWireBox(primitives, org[0], org[1], org[2], org[0] + s, org[1] + s, org[2] + s, COLOR_CAPTURE, 2.4f);
        } else {
            int rotSteps = data.rotationSteps();
            int rotSX = QuantumCapsuleMath.rotatedSizeX(data.sizeX(), data.sizeZ(), rotSteps);
            int rotSY = data.sizeY();
            int rotSZ = QuantumCapsuleMath.rotatedSizeZ(data.sizeX(), data.sizeZ(), rotSteps);
            int[] org =
                    QuantumCapsuleMath.computeDeployOrigin(
                            hitPos.getX(),
                            hitPos.getY(),
                            hitPos.getZ(),
                            face.getStepX(),
                            face.getStepY(),
                            face.getStepZ(),
                            rotSX,
                            rotSY,
                            rotSZ);
            BlockPos origin = new BlockPos(org[0], org[1], org[2]);

            QuantumCapsuleSerializer.DecodedCapsule decoded =
                    QuantumCapsuleSerializer.decode(data, mc.level.registryAccess());
            List<BlockPos> obstructions =
                    QuantumCapsuleSerializer.findDeployObstructions(mc.level, origin, decoded, rotSteps);

            int outerColor = obstructions.isEmpty() ? COLOR_DEPLOY_OK : COLOR_DEPLOY_BLOCKED;
            addWireBox(
                    primitives,
                    org[0],
                    org[1],
                    org[2],
                    org[0] + rotSX,
                    org[1] + rotSY,
                    org[2] + rotSZ,
                    outerColor,
                    2.6f);

            // Highlight up to 24 obstructed cells in crisp red so player immediately sees what blocks deployment
            int limit = Math.min(24, obstructions.size());
            for (int i = 0; i < limit; i++) {
                BlockPos ob = obstructions.get(i);
                addWireBox(
                        primitives,
                        ob.getX() + 0.04,
                        ob.getY() + 0.04,
                        ob.getZ() + 0.04,
                        ob.getX() + 0.96,
                        ob.getY() + 0.96,
                        ob.getZ() + 0.96,
                        COLOR_OBSTRUCTION,
                        2.8f);
            }

            // Orientation indicator arrow on the bottom face showing which direction the original North side points
            double cx = org[0] + rotSX * 0.5;
            double cy = org[1] + 0.08;
            double cz = org[2] + rotSZ * 0.5;
            double len = Math.max(0.45, Math.min(rotSX, rotSZ) * 0.38);
            double dx = 0;
            double dz = 0;
            switch (rotSteps) {
                case 0 -> dz = -len;
                case 1 -> dx = len;
                case 2 -> dz = len;
                default -> dx = -len;
            }
            Vec3 base = new Vec3(cx, cy, cz);
            Vec3 tip = new Vec3(cx + dx, cy, cz + dz);
            primitives.addLine(base, tip, COLOR_ARROW, 3.0f);
        }

        primitives.submit(event.getSubmitNodeCollector(), camera, false);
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
