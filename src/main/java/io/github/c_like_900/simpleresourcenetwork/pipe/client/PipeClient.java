package io.github.c_like_900.simpleresourcenetwork.pipe.client;

import com.mojang.blaze3d.platform.InputConstants;

import io.github.c_like_900.simpleresourcenetwork.pipe.LogisticPipeBlock;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeFeature;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeToggleSeamPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import org.lwjgl.glfw.GLFW;

/** Client-only screen, block-entity renderer, and Ctrl + RMB seam-toggle hooks for autonomous logistic pipes. */
public final class PipeClient {
    private PipeClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(PipeFeature.ENDPOINT_MENU.get(), PipeEndpointScreen::new);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(PipeFeature.BLOCK_ENTITY.get(), LogisticPipeRenderer::new);
    }

    /**
     * Handles Ctrl + RMB with the SRN Wrench on a logistic pipe to toggle face/seam connections (so adjacent pipes can
     * be separated without touching). Plain RMB passes through to WrenchItem.useOn to open endpoint config on connected
     * functional-block faces, and Shift + RMB passes through to dismantle the pipe cleanly.
     */
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (!event.isUseItem()
                || mc.player == null
                || mc.level == null
                || mc.gui.screen() != null
                || mc.player.isSpectator()
                || mc.player.isShiftKeyDown()
                || !isControlDown(mc)) {
            return;
        }
        if (!mc.player.getItemInHand(event.getHand()).is(PipeFeature.WRENCH.get())) {
            return;
        }
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        BlockState state = mc.level.getBlockState(pos);
        if (!(state.getBlock() instanceof LogisticPipeBlock)) {
            return;
        }

        Direction targetFace = LogisticPipeBlock.resolveSeamToggleFace(pos, hit.getLocation(), hit.getDirection());
        ClientPacketDistributor.sendToServer(new PipeToggleSeamPayload(pos, targetFace.ordinal()));
        event.setCanceled(true);
        event.setSwingHand(true);
    }

    private static boolean isControlDown(Minecraft mc) {
        var window = mc.getWindow();
        return InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_CONTROL)
                || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_CONTROL);
    }
}
