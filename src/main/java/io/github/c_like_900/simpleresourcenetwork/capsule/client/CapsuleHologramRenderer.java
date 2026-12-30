package io.github.c_like_900.simpleresourcenetwork.capsule.client;

import io.github.c_like_900.simpleresourcenetwork.capsule.CapsuleClientBridge;
import io.github.c_like_900.simpleresourcenetwork.capsule.CapsuleFeature;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleData;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleItem;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleMath;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleSerializer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Live 3D wireframe drag-selection, locked capture frame, deployment hologram, and bottom HUD bar for the 3-tier
 * Quantum Capsules.
 */
public final class CapsuleHologramRenderer implements CapsuleClientBridge.DragHooks {
    public static final CapsuleHologramRenderer INSTANCE = new CapsuleHologramRenderer();

    private static final int COLOR_AIM_SINGLE = 0xB84BE5FF;
    private static final int COLOR_DRAG_FRAME = 0xF052ECFF;
    private static final int COLOR_DRAG_ANCHOR = 0xF0F5C451;
    private static final int COLOR_DRAG_TIP = 0xF0A855F7;
    private static final int COLOR_LOCKED_FRAME = 0xF0F5C451;
    private static final int COLOR_DEPLOY_OK = 0xE04ADE80;
    private static final int COLOR_DEPLOY_BLOCKED = 0xE8FF5A5F;
    private static final int COLOR_OBSTRUCTION = 0xF0FF3B30;
    private static final int COLOR_ARROW = 0xF0C084FC;

    private boolean dragging;
    private InteractionHand dragHand = InteractionHand.MAIN_HAND;
    private BlockPos dragAnchor = BlockPos.ZERO;
    private BlockPos dragLivePos2 = BlockPos.ZERO;
    private int dragMaxSide = QuantumCapsuleMath.TIER_MEDIUM_SIZE;
    private String dragDimension = "";

    private CapsuleHologramRenderer() {}

    @Override
    public void startDrag(InteractionHand hand, BlockPos anchorPos, int maxSide, String dimension) {
        this.dragging = true;
        this.dragHand = hand;
        this.dragAnchor = anchorPos.immutable();
        this.dragLivePos2 = anchorPos.immutable();
        this.dragMaxSide = maxSide;
        this.dragDimension = dimension;
    }

    @Override
    public @Nullable BlockPos finishDragAndConsume(InteractionHand hand) {
        if (!dragging || hand != dragHand) {
            return null;
        }
        Minecraft mc = Minecraft.getInstance();
        BlockPos finalPos2 = dragLivePos2;
        if (mc.player != null && mc.level != null) {
            finalPos2 = QuantumCapsuleItem.computeAimedSecondCorner(mc.player, mc.level, dragAnchor, dragMaxSide, 1.0f);
        }
        BlockPos p1 = dragAnchor;
        String dim = dragDimension;
        dragging = false;
        ClientPacketDistributor.sendToServer(
                new CapsuleFeature.SetSelectionPayload(hand == InteractionHand.OFF_HAND ? 1 : 0, p1, finalPos2, dim));
        return finalPos2;
    }

    /** Clears stale drag state if the player switches hotbar slots or opens a screen while holding RMB. */
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!INSTANCE.dragging) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            INSTANCE.dragging = false;
            return;
        }
        if (!mc.player.isUsingItem() || !(mc.player.getUseItem().getItem() instanceof QuantumCapsuleItem)) {
            INSTANCE.finishDragAndConsume(INSTANCE.dragHand);
            return;
        }
        INSTANCE.dragLivePos2 =
                QuantumCapsuleItem.computeAimedSecondCorner(
                        mc.player, mc.level, INSTANCE.dragAnchor, INSTANCE.dragMaxSide, 1.0f);
    }

    public static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        ItemStack held = findHeldCapsule(mc.player);
        if (held.isEmpty() || !(held.getItem() instanceof QuantumCapsuleItem capsuleItem)) {
            return;
        }
        CameraRenderState camera = event.getLevelRenderState().cameraRenderState;
        if (camera == null) {
            return;
        }

        String currentDim = mc.level.dimension().identifier().toString();
        QuantumCapsuleData data = QuantumCapsuleItem.getData(held);
        DrawableGizmoPrimitives primitives = new DrawableGizmoPrimitives();
        boolean any = false;

        if (!data.hasContent()) {
            // 1. Active RMB-drag selection: live stretching frame from Anchor -> aimed block OR open air!
            if (INSTANCE.dragging && currentDim.equals(INSTANCE.dragDimension)) {
                float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
                BlockPos liveP2 =
                        QuantumCapsuleItem.computeAimedSecondCorner(
                                mc.player, mc.level, INSTANCE.dragAnchor, INSTANCE.dragMaxSide, partial);
                INSTANCE.dragLivePos2 = liveP2;

                int x0 = Math.min(INSTANCE.dragAnchor.getX(), liveP2.getX());
                int y0 = Math.min(INSTANCE.dragAnchor.getY(), liveP2.getY());
                int z0 = Math.min(INSTANCE.dragAnchor.getZ(), liveP2.getZ());
                int x1 = Math.max(INSTANCE.dragAnchor.getX(), liveP2.getX()) + 1;
                int y1 = Math.max(INSTANCE.dragAnchor.getY(), liveP2.getY()) + 1;
                int z1 = Math.max(INSTANCE.dragAnchor.getZ(), liveP2.getZ()) + 1;

                addWireBox(
                        primitives,
                        x0 - 0.01,
                        y0 - 0.01,
                        z0 - 0.01,
                        x1 + 0.01,
                        y1 + 0.01,
                        z1 + 0.01,
                        COLOR_DRAG_FRAME,
                        2.8f);
                // Corner 1 (anchor) & Corner 2 (live cursor tip) small marker boxes
                addWireBox(
                        primitives,
                        INSTANCE.dragAnchor.getX() + 0.04,
                        INSTANCE.dragAnchor.getY() + 0.04,
                        INSTANCE.dragAnchor.getZ() + 0.04,
                        INSTANCE.dragAnchor.getX() + 0.96,
                        INSTANCE.dragAnchor.getY() + 0.96,
                        INSTANCE.dragAnchor.getZ() + 0.96,
                        COLOR_DRAG_ANCHOR,
                        2.4f);
                addWireBox(
                        primitives,
                        liveP2.getX() + 0.06,
                        liveP2.getY() + 0.06,
                        liveP2.getZ() + 0.06,
                        liveP2.getX() + 0.94,
                        liveP2.getY() + 0.94,
                        liveP2.getZ() + 0.94,
                        COLOR_DRAG_TIP,
                        2.4f);
                any = true;
            } else if (data.hasSelection() && currentDim.equals(data.selDimension())) {
                // 2. Locked selection awaiting Shift+RMB capture!
                BlockPos min = data.selMin();
                BlockPos max = data.selMax();
                addWireBox(
                        primitives,
                        min.getX() - 0.012,
                        min.getY() - 0.012,
                        min.getZ() - 0.012,
                        max.getX() + 1.012,
                        max.getY() + 1.012,
                        max.getZ() + 1.012,
                        COLOR_LOCKED_FRAME,
                        2.8f);
                any = true;
            } else if (mc.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
                // 3. No selection yet: highlight the aimed first corner block cleanly
                BlockPos hp = bhr.getBlockPos();
                addWireBox(
                        primitives,
                        hp.getX() - 0.01,
                        hp.getY() - 0.01,
                        hp.getZ() - 0.01,
                        hp.getX() + 1.01,
                        hp.getY() + 1.01,
                        hp.getZ() + 1.01,
                        COLOR_AIM_SINGLE,
                        2.2f);
                any = true;
            }
        } else if (mc.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
            // 4. Filled capsule deployment footprint + collision highlighting
            BlockPos hitPos = bhr.getBlockPos();
            Direction face = bhr.getDirection();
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
            primitives.addLine(new Vec3(cx, cy, cz), new Vec3(cx + dx, cy, cz + dz), COLOR_ARROW, 3.0f);
            any = true;
        }

        if (any) {
            primitives.submit(event.getSubmitNodeCollector(), camera, false);
        }
    }

    /** Compact HUD pill above hotbar showing live drag dimensions or locked capture instruction. */
    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.screen() != null) {
            return;
        }
        ItemStack held = findHeldCapsule(mc.player);
        if (held.isEmpty() || !(held.getItem() instanceof QuantumCapsuleItem capsuleItem)) {
            return;
        }
        QuantumCapsuleData data = QuantumCapsuleItem.getData(held);
        if (data.hasContent()) {
            return;
        }
        String currentDim = mc.level.dimension().identifier().toString();
        String line;
        int borderColor;
        if (INSTANCE.dragging && currentDim.equals(INSTANCE.dragDimension)) {
            int[] sz =
                    QuantumCapsuleMath.boundsSize(
                            INSTANCE.dragAnchor.getX(),
                            INSTANCE.dragAnchor.getY(),
                            INSTANCE.dragAnchor.getZ(),
                            INSTANCE.dragLivePos2.getX(),
                            INSTANCE.dragLivePos2.getY(),
                            INSTANCE.dragLivePos2.getZ());
            int vol = sz[0] * sz[1] * sz[2];
            line =
                    "Выделение: "
                            + sz[0]
                            + "×"
                            + sz[1]
                            + "×"
                            + sz[2]
                            + " ("
                            + vol
                            + " бл. / макс. "
                            + capsuleItem.getMaxSide()
                            + "³) · Отпустите ПКМ";
            borderColor = COLOR_DRAG_FRAME;
        } else if (data.hasSelection() && currentDim.equals(data.selDimension())) {
            line =
                    "Граница "
                            + data.selSizeX()
                            + "×"
                            + data.selSizeY()
                            + "×"
                            + data.selSizeZ()
                            + " · Shift+ПКМ: забрать · Зажать ПКМ: выделить заново";
            borderColor = COLOR_LOCKED_FRAME;
        } else {
            return;
        }

        GuiGraphicsExtractor g = event.getGuiGraphics();
        Font font = mc.font;
        int sw = g.guiWidth();
        int sh = g.guiHeight();
        int w = Math.min(sw - 24, font.width(line) + 18);
        int h = 16;
        int x = (sw - w) / 2;
        int y = sh - 56;
        g.fill(x, y, x + w, y + h, 0xD4101620);
        g.outline(x, y, w, h, borderColor);
        String fitted = font.plainSubstrByWidth(line, w - 10);
        g.text(font, Component.literal(fitted), x + (w - font.width(fitted)) / 2, y + 4, 0xFFEBF5FF, false);
    }

    private static ItemStack findHeldCapsule(net.minecraft.world.entity.player.Player player) {
        ItemStack main = player.getMainHandItem();
        if (main.getItem() instanceof QuantumCapsuleItem) {
            return main;
        }
        ItemStack off = player.getOffhandItem();
        if (off.getItem() instanceof QuantumCapsuleItem) {
            return off;
        }
        return ItemStack.EMPTY;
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
