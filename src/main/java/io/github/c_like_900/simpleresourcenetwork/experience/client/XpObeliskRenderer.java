package io.github.c_like_900.simpleresourcenetwork.experience.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskBlockEntity;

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
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Renders the levitating rotating experience crystal above XpObelisk, lit by world light or full glow when charged. */
public final class XpObeliskRenderer implements BlockEntityRenderer<XpObeliskBlockEntity, XpObeliskRenderState> {
    private static final double ROTATION_TICKS = 90.0;
    private static final double BOB_TICKS = 60.0;
    private static final float BASE_HEIGHT = 0.88f;
    private static final float BOB_HEIGHT = 0.045f;
    private ItemStack xpIcon;

    private final ItemModelResolver itemModelResolver;

    public XpObeliskRenderer(BlockEntityRendererProvider.Context context) {
        itemModelResolver = context.itemModelResolver();
    }

    @Override
    public XpObeliskRenderState createRenderState() {
        return new XpObeliskRenderState();
    }

    @Override
    public void extractRenderState(
            XpObeliskBlockEntity entity,
            XpObeliskRenderState state,
            float partialTick,
            Vec3 cameraPos,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay) {
        BlockEntityRenderState.extractBase(entity, state, crumblingOverlay);
        if (entity.getLevel() == null) {
            state.crystal.clear();
            return;
        }
        state.lightCoords =
                LightCoordsUtil.max(
                        state.lightCoords,
                        LightCoordsUtil.getLightCoords(entity.getLevel(), entity.getBlockPos().above()));
        long xp = entity.getStoredXp();
        long capacity = Math.max(1L, entity.getCapacity());
        float fill = Math.clamp((float) ((double) xp / capacity), 0f, 1f);
        state.luminous = xp > 0L;
        state.scale = 0.34f + 0.14f * fill;
        if (xpIcon == null) {
            xpIcon = new ItemStack(Items.EXPERIENCE_BOTTLE);
        }
        itemModelResolver.updateForTopItem(state.crystal, xpIcon, ItemDisplayContext.FIXED, entity.getLevel(), null, 0);
        double time = entity.getLevel().getGameTime() + (double) partialTick;
        state.angleY = (float) (time % ROTATION_TICKS / ROTATION_TICKS * 360.0);
        state.bob = (float) Math.sin(time % BOB_TICKS / BOB_TICKS * Math.TAU) * BOB_HEIGHT;
    }

    @Override
    public void submit(
            XpObeliskRenderState state, PoseStack poses, SubmitNodeCollector collector, CameraRenderState cameraState) {
        if (state.crystal.isEmpty()) {
            return;
        }
        poses.pushPose();
        poses.translate(0.5f, BASE_HEIGHT + state.bob, 0.5f);
        poses.mulPose(Axis.YP.rotationDegrees(state.angleY));
        poses.scale(state.scale, state.scale, state.scale);
        int light = state.luminous ? LightCoordsUtil.FULL_BRIGHT : state.lightCoords;
        state.crystal.submit(poses, collector, light, OverlayTexture.NO_OVERLAY, 0);
        poses.popPose();
    }
}
