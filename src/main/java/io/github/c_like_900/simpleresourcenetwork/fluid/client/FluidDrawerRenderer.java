package io.github.c_like_900.simpleresourcenetwork.fluid.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import io.github.c_like_900.simpleresourcenetwork.client.DisplayRenderTypes;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidDrawerBlock;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFormat;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

/** Flat 2D front-panel renderer for FluidDrawer (Резервуар), visually aligned with StorageDrawerRenderer. */
public final class FluidDrawerRenderer implements BlockEntityRenderer<FluidDrawerBlockEntity, FluidDrawerRenderState> {
    private static final int COLOR_DISPLAY_SURFACE = 0xFF101820;
    private static final int COLOR_GAUGE_FRAME = 0xFF3E5261;
    private static final int COLOR_OVER_CAPACITY_TEXT = 0xFFFFA070;
    private static final int COLOR_CAPACITY_TEXT = 0xFFB9D5DE;
    private static final int COLOR_BAR_TRACK = 0xFF34424E;
    private static final int COLOR_OVER_CAPACITY_BAR = 0xFFF0A060;
    private static final int COLOR_LOCK = 0xFFFFCC66;

    private static final float DISPLAY_PIXELS_PER_BLOCK = 96f;
    private static final int DISPLAY_WIDTH = 80;
    private static final float SURFACE_DEPTH = -0.02f;
    private static final float DETAIL_DEPTH = -0.015f;
    private static final float BAR_FILL_DEPTH = -0.01f;

    private final Font font;
    private final ItemModelResolver itemModelResolver;

    public FluidDrawerRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.font();
        this.itemModelResolver = context.itemModelResolver();
    }

    @Override
    public FluidDrawerRenderState createRenderState() {
        return new FluidDrawerRenderState();
    }

    @Override
    public void extractRenderState(
            FluidDrawerBlockEntity entity,
            FluidDrawerRenderState state,
            float partialTick,
            Vec3 cameraPos,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay) {
        BlockEntityRenderState.extractBase(entity, state, crumblingOverlay);
        state.facing = entity.getBlockState().getValue(FluidDrawerBlock.FACING);
        state.isLocked = entity.isLocked();
        FluidResource fluid = entity.getStoredFluid();
        int amount = entity.getStoredAmount();
        int capacity = entity.getCapacityMb();
        state.hasFluid = !fluid.isEmpty();
        state.amountText = FluidFormat.formatAmount(amount);
        state.capacityText = FluidFormat.formatCapacity(capacity);
        state.fill = FluidFormat.fill(amount, capacity);
        state.overCapacity = amount > capacity;
        state.fluidColor = FluidVisuals.accentColor(fluid);

        if (entity.getLevel() != null) {
            state.lightCoords =
                    LightCoordsUtil.getLightCoords(entity.getLevel(), entity.getBlockPos().relative(state.facing));
        }

        if (state.hasFluid) {
            Item bucket = fluid.getFluid().getBucket();
            if (bucket != Items.AIR) {
                itemModelResolver.updateForTopItem(
                        state.iconRenderState,
                        new ItemStack(bucket),
                        ItemDisplayContext.GUI,
                        entity.getLevel(),
                        null,
                        0);
            } else {
                state.iconRenderState.clear();
            }
        } else {
            state.iconRenderState.clear();
        }
    }

    @Override
    public void submit(
            FluidDrawerRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState cameraRenderState) {
        poseStack.pushPose();
        poseStack.translate(0.5f, 0.5f, 0.5f);
        poseStack.mulPose(Axis.YP.rotationDegrees(-state.facing.toYRot()));

        submitFluidVisual(state, poseStack, collector);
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

    private void submitFluidVisual(FluidDrawerRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        if (!state.hasFluid) {
            return;
        }
        // Flat 2D gauge + bucket icon flushed onto the front display plane.
        poseStack.pushPose();
        poseStack.translate(-34f / DISPLAY_PIXELS_PER_BLOCK, 0.34f, 0.506f);
        float scale = 1f / DISPLAY_PIXELS_PER_BLOCK;
        poseStack.scale(scale, -scale, scale);
        quad(poseStack, collector, 0, 0, 14, 34, COLOR_GAUGE_FRAME, SURFACE_DEPTH);
        quad(poseStack, collector, 2, 2, 12, 32, COLOR_DISPLAY_SURFACE, DETAIL_DEPTH);
        if (state.fill > 0f) {
            float fillHeight = Math.max(2f, 30f * state.fill);
            quad(poseStack, collector, 2, 32 - fillHeight, 12, 32, state.fluidColor, BAR_FILL_DEPTH);
        }
        poseStack.popPose();

        if (!state.iconRenderState.isEmpty()) {
            poseStack.pushPose();
            poseStack.translate(0.06f, 0.14f, 0.506f);
            poseStack.scale(0.36f, 0.36f, 0.36f);
            poseStack.last().pose().scale(1f, 1f, 0.01f);
            state.iconRenderState.submit(
                    poseStack, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }
    }

    private void submitVolumeDisplay(FluidDrawerRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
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
            int barColor = state.overCapacity ? COLOR_OVER_CAPACITY_BAR : state.fluidColor;
            quad(poseStack, collector, 3, 24, 3 + 74 * state.fill, 26, barColor, BAR_FILL_DEPTH);
        }
        poseStack.popPose();
    }

    private void submitLock(FluidDrawerRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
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
