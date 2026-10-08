package io.github.c_like_900.simpleresourcenetwork.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.c_like_900.simpleresourcenetwork.block.StorageDrawerBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageDrawerBlockEntity;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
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
 * BlockEntityRenderer for the Deep Storage Drawer.
 * Renders the stored item and formatted item count directly on the front face of the block in-world.
 */
public class StorageDrawerRenderer implements BlockEntityRenderer<StorageDrawerBlockEntity, StorageDrawerRenderState> {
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
    public void extractRenderState(StorageDrawerBlockEntity entity, StorageDrawerRenderState state, float partialTick, Vec3 cameraPos, ModelFeatureRenderer.CrumblingOverlay crumblingOverlay) {
        BlockEntityRenderState.extractBase(entity, state, crumblingOverlay);
        state.facing = entity.getBlockState().getValue(StorageDrawerBlock.FACING);
        state.isLocked = entity.isLocked();
        state.countText = entity.getFormattedCount();

        if (entity.getLevel() != null) {
            state.lightCoords = net.minecraft.util.LightCoordsUtil.getLightCoords(entity.getLevel(), entity.getBlockPos().relative(state.facing));
        }

        if (!entity.getStoredResource().isEmpty()) {
            ItemStack stack = entity.getStoredResource().toStack(1);
            itemModelResolver.updateForTopItem(state.itemRenderState, stack, ItemDisplayContext.FIXED, entity.getLevel(), null, 0);
        } else {
            state.itemRenderState.clear();
        }
    }

    @Override
    public void submit(StorageDrawerRenderState state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CameraRenderState cameraRenderState) {
        poseStack.pushPose();
        poseStack.translate(0.5f, 0.5f, 0.5f);
        poseStack.mulPose(Axis.YP.rotationDegrees(-state.facing.toYRot()));

        // 1. Render 3D item hovering on front face
        if (!state.itemRenderState.isEmpty()) {
            poseStack.pushPose();
            poseStack.translate(0.0f, 0.08f, 0.505f);
            poseStack.scale(0.42f, 0.42f, 0.42f);
            state.itemRenderState.submit(poseStack, submitNodeCollector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }

        // 2. Render text count
        if (state.countText != null && !state.countText.isEmpty()) {
            poseStack.pushPose();
            poseStack.translate(0.0f, -0.22f, 0.505f);
            float scale = 0.012f;
            poseStack.scale(scale, -scale, scale);
            float textWidth = font.width(state.countText);
            submitNodeCollector.submitText(poseStack, -textWidth / 2.0f, 0,
                    FormattedCharSequence.forward(state.countText, Style.EMPTY),
                    false, Font.DisplayMode.NORMAL, 0, state.lightCoords, 0xFFFFFFFF, 0);
            poseStack.popPose();
        }

        // 3. Render lock icon if locked
        if (state.isLocked) {
            poseStack.pushPose();
            poseStack.translate(0.32f, 0.30f, 0.505f);
            float scale = 0.010f;
            poseStack.scale(scale, -scale, scale);
            String lockStr = "🔒";
            float lockW = font.width(lockStr);
            submitNodeCollector.submitText(poseStack, -lockW / 2.0f, 0,
                    FormattedCharSequence.forward(lockStr, Style.EMPTY),
                    false, Font.DisplayMode.NORMAL, 0, state.lightCoords, 0xFFFFAA00, 0);
            poseStack.popPose();
        }

        poseStack.popPose();
    }
}
