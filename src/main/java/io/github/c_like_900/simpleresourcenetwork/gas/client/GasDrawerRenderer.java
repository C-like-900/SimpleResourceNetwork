package io.github.c_like_900.simpleresourcenetwork.gas.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import io.github.c_like_900.simpleresourcenetwork.client.DisplayRenderTypes;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.GasDrawerBlock;
import io.github.c_like_900.simpleresourcenetwork.gas.GasDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFormat;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

/** Flat 2D front-panel renderer for GasDrawer (Газобаллон), visually aligned with FluidDrawerRenderer. */
public final class GasDrawerRenderer implements BlockEntityRenderer<GasDrawerBlockEntity, GasDrawerRenderState> {
    private static final int COLOR_DISPLAY_SURFACE = 0xFF101B19;
    private static final int COLOR_GAUGE_FRAME = 0xFF3E6156;
    private static final int COLOR_CYLINDER_METAL = 0xFF8AA39B;
    private static final int COLOR_OVER_CAPACITY_TEXT = 0xFFFFA070;
    private static final int COLOR_CAPACITY_TEXT = 0xFFB8DED1;
    private static final int COLOR_BAR_TRACK = 0xFF2D443D;
    private static final int COLOR_OVER_CAPACITY_BAR = 0xFFF0A060;
    private static final int COLOR_LOCK = 0xFFFFCC66;

    private static final float DISPLAY_PIXELS_PER_BLOCK = 96f;
    private static final int DISPLAY_WIDTH = 80;
    private static final float SURFACE_DEPTH = -0.02f;
    private static final float DETAIL_DEPTH = -0.015f;
    private static final float BAR_FILL_DEPTH = -0.01f;

    private final Font font;

    public GasDrawerRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.font();
    }

    @Override
    public GasDrawerRenderState createRenderState() {
        return new GasDrawerRenderState();
    }

    @Override
    public void extractRenderState(
            GasDrawerBlockEntity entity,
            GasDrawerRenderState state,
            float partialTick,
            Vec3 cameraPos,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay) {
        BlockEntityRenderState.extractBase(entity, state, crumblingOverlay);
        state.facing = entity.getBlockState().getValue(GasDrawerBlock.FACING);
        state.isLocked = entity.isLocked();
        ChemicalResource chemical = entity.getStoredChemical();
        long amount = entity.getStoredAmount();
        long capacity = entity.getCapacityMb();
        state.hasGas = !chemical.isEmpty();
        state.gasShortName = state.hasGas ? chemical.getHoverName().getString() : "";
        state.amountText = GasFormat.formatAmount(amount);
        state.capacityText = GasFormat.formatCapacity(capacity);
        state.fill = GasFormat.fill(amount, capacity);
        state.overCapacity = amount > capacity;
        state.gasColor = GasVisuals.accentColor(chemical);

        if (entity.getLevel() != null) {
            state.lightCoords =
                    LightCoordsUtil.getLightCoords(entity.getLevel(), entity.getBlockPos().relative(state.facing));
        }
    }

    @Override
    public void submit(
            GasDrawerRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState cameraRenderState) {
        poseStack.pushPose();
        poseStack.translate(0.5f, 0.5f, 0.5f);
        poseStack.mulPose(Axis.YP.rotationDegrees(-state.facing.toYRot()));

        submitGasVisual(state, poseStack, collector);
        submitVolumeDisplay(state, poseStack, collector);
        submitLock(state, poseStack, collector);

        poseStack.popPose();
    }

    private static void quad(
            PoseStack poses,
            SubmitNodeCollector collector,
            float x1,
            float y1,
            float x2,
            float y2,
            int colour,
            float depth) {
        collector.submitCustomGeometry(
                poses,
                DisplayRenderTypes.SURFACE,
                (pose, vertices) -> {
                    vertices.addVertex(pose.pose(), x1, y1, depth).setColor(colour);
                    vertices.addVertex(pose.pose(), x1, y2, depth).setColor(colour);
                    vertices.addVertex(pose.pose(), x2, y2, depth).setColor(colour);
                    vertices.addVertex(pose.pose(), x2, y1, depth).setColor(colour);
                });
    }

    private void submitGasVisual(GasDrawerRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        if (!state.hasGas) {
            return;
        }
        // Flat 2D pressure gauge + stylized pressurized gas canister flushed onto the front display plane.
        poseStack.pushPose();
        poseStack.translate(-34f / DISPLAY_PIXELS_PER_BLOCK, 0.34f, 0.506f);
        float scale = 1f / DISPLAY_PIXELS_PER_BLOCK;
        poseStack.scale(scale, -scale, scale);

        // Left pressure bar
        quad(poseStack, collector, 0, 0, 14, 34, COLOR_GAUGE_FRAME, SURFACE_DEPTH);
        quad(poseStack, collector, 2, 2, 12, 32, COLOR_DISPLAY_SURFACE, DETAIL_DEPTH);
        if (state.fill > 0f) {
            float fillHeight = Math.max(2f, 30f * state.fill);
            quad(poseStack, collector, 2, 32 - fillHeight, 12, 32, state.gasColor, BAR_FILL_DEPTH);
            quad(
                    poseStack,
                    collector,
                    3,
                    32 - fillHeight + 1,
                    5,
                    31,
                    GasVisuals.lighten(state.gasColor, 0.35f),
                    BAR_FILL_DEPTH + 0.002f);
        }

        // Stylized gas canister emblem on the right
        int cx = 28;
        quad(poseStack, collector, cx + 6, 1, cx + 16, 4, COLOR_CYLINDER_METAL, SURFACE_DEPTH);
        quad(poseStack, collector, cx + 9, 4, cx + 13, 7, COLOR_CYLINDER_METAL, SURFACE_DEPTH);
        quad(poseStack, collector, cx + 2, 7, cx + 20, 33, COLOR_GAUGE_FRAME, SURFACE_DEPTH);
        quad(poseStack, collector, cx + 4, 9, cx + 18, 31, COLOR_DISPLAY_SURFACE, DETAIL_DEPTH);
        quad(poseStack, collector, cx + 4, 11, cx + 18, 29, state.gasColor, BAR_FILL_DEPTH);
        quad(
                poseStack,
                collector,
                cx + 6,
                12,
                cx + 8,
                28,
                GasVisuals.lighten(state.gasColor, 0.4f),
                BAR_FILL_DEPTH + 0.002f);
        quad(
                poseStack,
                collector,
                cx + 4,
                18,
                cx + 18,
                20,
                GasVisuals.darken(state.gasColor, 0.25f),
                BAR_FILL_DEPTH + 0.002f);

        poseStack.popPose();
    }

    private void submitVolumeDisplay(GasDrawerRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        if (state.amountText == null || state.amountText.isEmpty()) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(-40f / DISPLAY_PIXELS_PER_BLOCK, -0.15f, 0.506f);
        float scale = 1f / DISPLAY_PIXELS_PER_BLOCK;
        poseStack.scale(scale, -scale, scale);
        quad(poseStack, collector, 0, 0, DISPLAY_WIDTH, 27, COLOR_DISPLAY_SURFACE, SURFACE_DEPTH);
        float textWidth = font.width(state.amountText);
        collector.submitText(
                poseStack,
                (DISPLAY_WIDTH - textWidth) / 2f,
                2,
                FormattedCharSequence.forward(state.amountText, Style.EMPTY),
                false,
                Font.DisplayMode.NORMAL,
                LightCoordsUtil.FULL_BRIGHT,
                state.overCapacity ? COLOR_OVER_CAPACITY_TEXT : 0xFFFFFFFF,
                0,
                0);
        float capacityWidth = font.width(state.capacityText);
        collector.submitText(
                poseStack,
                (DISPLAY_WIDTH - capacityWidth) / 2f,
                13,
                FormattedCharSequence.forward(state.capacityText, Style.EMPTY),
                false,
                Font.DisplayMode.NORMAL,
                LightCoordsUtil.FULL_BRIGHT,
                COLOR_CAPACITY_TEXT,
                0,
                0);
        quad(poseStack, collector, 3, 24, 77, 26, COLOR_BAR_TRACK, DETAIL_DEPTH);
        if (state.fill > 0f) {
            int barColor = state.overCapacity ? COLOR_OVER_CAPACITY_BAR : state.gasColor;
            quad(poseStack, collector, 3, 24, 3 + 74 * state.fill, 26, barColor, BAR_FILL_DEPTH);
        }
        poseStack.popPose();
    }

    private void submitLock(GasDrawerRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        if (!state.isLocked) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.25f, 0.34f, 0.506f);
        float scale = 1f / DISPLAY_PIXELS_PER_BLOCK;
        poseStack.scale(scale, -scale, scale);
        quad(poseStack, collector, 0, 0, 11, 13, COLOR_DISPLAY_SURFACE, SURFACE_DEPTH);
        quad(poseStack, collector, 3, 1, 8, 3, COLOR_LOCK, DETAIL_DEPTH);
        quad(poseStack, collector, 2, 2, 4, 7, COLOR_LOCK, DETAIL_DEPTH);
        quad(poseStack, collector, 7, 2, 9, 7, COLOR_LOCK, DETAIL_DEPTH);
        quad(poseStack, collector, 1, 6, 10, 12, COLOR_LOCK, DETAIL_DEPTH);
        poseStack.popPose();
    }
}
