package io.github.c_like_900.simpleresourcenetwork.generator.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerBlockEntity;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class MatterSynthesizerRenderer
        implements BlockEntityRenderer<MatterSynthesizerBlockEntity, MatterSynthesizerRenderState> {
    private static final double ROTATION_X_TICKS = 157.0;
    private static final double ROTATION_Y_TICKS = 113.0;
    private static final double ROTATION_Z_TICKS = 211.0;
    private static final double BOB_TICKS = 80.0;
    private static final float ITEM_SCALE = 0.34f;
    private static final float ITEM_HEIGHT = 0.76f;
    private static final float BOB_HEIGHT = 0.035f;
    private final ItemModelResolver itemModelResolver;

    public MatterSynthesizerRenderer(BlockEntityRendererProvider.Context context) {
        itemModelResolver = context.itemModelResolver();
    }

    @Override
    public MatterSynthesizerRenderState createRenderState() {
        return new MatterSynthesizerRenderState();
    }

    @Override
    public void extractRenderState(
            MatterSynthesizerBlockEntity entity,
            MatterSynthesizerRenderState state,
            float partialTick,
            Vec3 cameraPos,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay) {
        BlockEntityRenderState.extractBase(entity, state, crumblingOverlay);
        state.running = entity.isRunning();
        if (entity.getLevel() != null) {
            // The sample floats near the top of the plinth; take the brighter light of this block and the space above.
            state.lightCoords =
                    LightCoordsUtil.max(
                            state.lightCoords,
                            LightCoordsUtil.getLightCoords(entity.getLevel(), entity.getBlockPos().above()));
        }
        ItemStack sample = entity.getSample();
        if (sample.isEmpty() || entity.getLevel() == null) {
            state.sample.clear();
            state.angleX = 0;
            state.angleY = 0;
            state.angleZ = 0;
            state.bob = 0;
            return;
        }
        itemModelResolver.updateForTopItem(state.sample, sample, ItemDisplayContext.FIXED, entity.getLevel(), null, 0);
        // Time comes from the synchronized client level; extraction never changes machine state.
        double time = entity.getLevel().getGameTime() + (double) partialTick;
        state.angleX = rotation(time, ROTATION_X_TICKS);
        state.angleY = rotation(time, ROTATION_Y_TICKS);
        state.angleZ = rotation(time, ROTATION_Z_TICKS);
        state.bob = (float) Math.sin(time % BOB_TICKS / BOB_TICKS * Math.TAU) * BOB_HEIGHT;
    }

    private static float rotation(double time, double period) {
        return (float) (time % period / period * 360.0);
    }

    public static int itemLightCoords(MatterSynthesizerRenderState state) {
        return state.running ? LightCoordsUtil.FULL_BRIGHT : state.lightCoords;
    }

    @Override
    public void submit(
            MatterSynthesizerRenderState state,
            PoseStack poses,
            SubmitNodeCollector collector,
            CameraRenderState cameraState) {
        if (state.sample.isEmpty()) {
            return;
        }
        poses.pushPose();
        poses.translate(0.5f, ITEM_HEIGHT + state.bob, 0.5f);
        poses.mulPose(Axis.XP.rotationDegrees(state.angleX));
        poses.mulPose(Axis.YP.rotationDegrees(state.angleY));
        poses.mulPose(Axis.ZP.rotationDegrees(state.angleZ));
        poses.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
        state.sample.submit(poses, collector, itemLightCoords(state), OverlayTexture.NO_OVERLAY, 0);
        poses.popPose();
    }
}
