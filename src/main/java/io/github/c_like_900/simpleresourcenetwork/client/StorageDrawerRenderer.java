package io.github.c_like_900.simpleresourcenetwork.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import io.github.c_like_900.simpleresourcenetwork.block.StorageDrawerBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.util.DrawerDisplay;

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
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * BlockEntityRenderer for the Deep Storage Drawer. Renders the stored item and formatted item count directly on the
 * front face of the block in-world.
 */
public class StorageDrawerRenderer implements BlockEntityRenderer<StorageDrawerBlockEntity, StorageDrawerRenderState> {
    private static final int COLOR_DISPLAY_SURFACE = 0xFF101820;
    private static final int COLOR_OVER_CAPACITY_TEXT = 0xFFFFA070;
    private static final int COLOR_CAPACITY_TEXT = 0xFFB9D5DE;
    private static final int COLOR_BAR_TRACK = 0xFF34424E;
    private static final int COLOR_OVER_CAPACITY_BAR = 0xFFF0A060;
    private static final int COLOR_BAR_FILL = 0xFF48D3AD;
    private static final int COLOR_LOCK = 0xFFFFCC66;

    private static final float DISPLAY_PIXELS_PER_BLOCK = 96f;
    private static final int DISPLAY_WIDTH = 80;
    private static final float SURFACE_DEPTH = -.02f;
    private static final float DETAIL_DEPTH = -.015f;
    private static final float BAR_FILL_DEPTH = -.01f;

    private static final int FULL_BRIGHT = 0x00F000F0;
    private final Font font;
    private final ItemModelResolver itemModelResolver;

    public StorageDrawerRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.font();
        this.itemModelResolver = context.itemModelResolver();
    }

    @Override
    public StorageDrawerRenderState createRenderState() {
        return new StorageDrawerRenderState();
    }

    @Override
    public void extractRenderState(
            StorageDrawerBlockEntity entity,
            StorageDrawerRenderState state,
            float partialTick,
            Vec3 cameraPos,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay) {
        BlockEntityRenderState.extractBase(entity, state, crumblingOverlay);
        state.facing = entity.getBlockState().getValue(StorageDrawerBlock.FACING);
        state.isLocked = entity.isLocked();
        int count = entity.getStoredCount(), capacity = entity.getCapacity();
        state.countText = DrawerDisplay.quantity(count);
        state.capacityText = DrawerDisplay.capacity(capacity);
        state.fill = DrawerDisplay.fill(count, capacity);
        state.overCapacity = count > capacity;

        if (entity.getLevel() != null) {
            state.lightCoords =
                    net.minecraft.util.LightCoordsUtil.getLightCoords(
                            entity.getLevel(), entity.getBlockPos().relative(state.facing));
        }

        if (!entity.getStoredResource().isEmpty()) {
            ItemStack stack = entity.getStoredResource().toStack(1);
            itemModelResolver.updateForTopItem(
                    state.itemRenderState, stack, ItemDisplayContext.GUI, entity.getLevel(), null, 0);
        } else {
            state.itemRenderState.clear();
        }
    }

    @Override
    public void submit(
            StorageDrawerRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            CameraRenderState cameraRenderState) {
        poseStack.pushPose();
        poseStack.translate(0.5f, 0.5f, 0.5f);
        poseStack.mulPose(Axis.YP.rotationDegrees(-state.facing.toYRot()));

        submitStoredItem(state, poseStack, submitNodeCollector);

        submitQuantityDisplay(state, poseStack, submitNodeCollector);

        submitLock(state, poseStack, submitNodeCollector);

        poseStack.popPose();
    }

    private static void quad(
            PoseStack poses, SubmitNodeCollector collector, float x1, float y1, float x2, float y2, int colour) {
        quad(poses, collector, x1, y1, x2, y2, colour, SURFACE_DEPTH);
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

    private void submitStoredItem(
            StorageDrawerRenderState state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector) {
        // Render flat 2D GUI-style icon flushed against the drawer's front display plane.
        if (!state.itemRenderState.isEmpty()) {
            poseStack.pushPose();
            poseStack.translate(0.0f, 0.11f, 0.506f);
            poseStack.scale(0.38f, 0.38f, 0.38f);
            poseStack.last().pose().scale(1f, 1f, 0.01f);
            state.itemRenderState.submit(poseStack, submitNodeCollector, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }
    }

    private void submitQuantityDisplay(
            StorageDrawerRenderState state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector) {
        // 2. Render text count
        if (state.countText != null && !state.countText.isEmpty()) {
            poseStack.pushPose();
            poseStack.translate(-40f / DISPLAY_PIXELS_PER_BLOCK, -0.15f, 0.506f);
            float scale = 1f / DISPLAY_PIXELS_PER_BLOCK;
            poseStack.scale(scale, -scale, scale);
            quad(poseStack, submitNodeCollector, 0, 0, DISPLAY_WIDTH, 27, COLOR_DISPLAY_SURFACE);
            float textWidth = font.width(state.countText);
            // Modern API order: packed light, ARGB text colour, background, outline.
            // The former call used the packed-light number as ARGB (alpha zero).
            submitNodeCollector.submitText(
                    poseStack,
                    (DISPLAY_WIDTH - textWidth) / 2f,
                    2,
                    FormattedCharSequence.forward(state.countText, Style.EMPTY),
                    false,
                    Font.DisplayMode.NORMAL,
                    FULL_BRIGHT,
                    state.overCapacity ? COLOR_OVER_CAPACITY_TEXT : 0xFFFFFFFF,
                    0,
                    0);
            float capacityWidth = font.width(state.capacityText);
            submitNodeCollector.submitText(
                    poseStack,
                    (DISPLAY_WIDTH - capacityWidth) / 2f,
                    13,
                    FormattedCharSequence.forward(state.capacityText, Style.EMPTY),
                    false,
                    Font.DisplayMode.NORMAL,
                    FULL_BRIGHT,
                    COLOR_CAPACITY_TEXT,
                    0,
                    0);
            quad(poseStack, submitNodeCollector, 3, 24, 77, 26, COLOR_BAR_TRACK, DETAIL_DEPTH);
            if (state.fill > 0) {
                quad(
                        poseStack,
                        submitNodeCollector,
                        3,
                        24,
                        3 + 74 * state.fill,
                        26,
                        state.overCapacity ? COLOR_OVER_CAPACITY_BAR : COLOR_BAR_FILL,
                        BAR_FILL_DEPTH);
            }
            poseStack.popPose();
        }
    }

    private void submitLock(
            StorageDrawerRenderState state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector) {
        // 3. Render lock icon if locked
        if (state.isLocked) {
            poseStack.pushPose();
            poseStack.translate(0.25f, 0.34f, 0.506f);
            float scale = 1f / DISPLAY_PIXELS_PER_BLOCK;
            poseStack.scale(scale, -scale, scale);
            // A geometric padlock also works with fonts that lack emoji glyphs.
            quad(poseStack, submitNodeCollector, 0, 0, 11, 13, COLOR_DISPLAY_SURFACE);
            quad(poseStack, submitNodeCollector, 3, 1, 8, 3, COLOR_LOCK, DETAIL_DEPTH);
            quad(poseStack, submitNodeCollector, 2, 2, 4, 7, COLOR_LOCK, DETAIL_DEPTH);
            quad(poseStack, submitNodeCollector, 7, 2, 9, 7, COLOR_LOCK, DETAIL_DEPTH);
            quad(poseStack, submitNodeCollector, 1, 6, 10, 12, COLOR_LOCK, DETAIL_DEPTH);
            poseStack.popPose();
        }
    }
}
