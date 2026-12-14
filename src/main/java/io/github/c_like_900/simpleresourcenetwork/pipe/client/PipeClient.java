package io.github.c_like_900.simpleresourcenetwork.pipe.client;

import com.mojang.blaze3d.platform.InputConstants;

import io.github.c_like_900.simpleresourcenetwork.pipe.LogisticPipeBlock;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeFeature;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeOpenConfigPayload;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import org.lwjgl.glfw.GLFW;

/** Client-only screen, block-entity renderer, and Ctrl + RMB Wrench config hooks for autonomous logistic pipes. */
public final class PipeClient {
    private PipeClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(PipeFeature.ENDPOINT_MENU.get(), PipeEndpointScreen::new);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(PipeFeature.BLOCK_ENTITY.get(), LogisticPipeRenderer::new);
    }

    /** Handles Ctrl + RMB with the SRN Wrench on a logistic pipe face connected to a functional block. */
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (!event.isUseItem()
                || mc.player == null
                || mc.level == null
                || mc.gui.screen() != null
                || mc.player.isSpectator()
                || mc.player.isShiftKeyDown()) {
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
        if (!(state.getBlock() instanceof LogisticPipeBlock pipeBlock)) {
            return;
        }

        Direction configurableFace =
                LogisticPipeBlock.resolveConfigurableFace(
                        mc.level, pos, hit.getLocation(), hit.getDirection(), pipeBlock.getPipeType());
        if (isControlDown(mc)) {
            if (configurableFace != null) {
                ClientPacketDistributor.sendToServer(new PipeOpenConfigPayload(pos, configurableFace.ordinal()));
                event.setCanceled(true);
                event.setSwingHand(true);
            } else {
                // Fallback for mods whose capabilities exist only server-side: still send a visually connected non-pipe
                // arm so the server performs the authoritative check.
                Direction targeted =
                        LogisticPipeBlock.resolveTargetedFace(
                                mc.level, pos, hit.getLocation(), hit.getDirection(), pipeBlock.getPipeType());
                BlockState neighborState = mc.level.getBlockState(pos.relative(targeted));
                boolean visualNonPipeArm =
                        state.getValue(LogisticPipeBlock.PROPERTY_BY_DIRECTION.get(targeted))
                                && !(neighborState.getBlock() instanceof LogisticPipeBlock)
                                && !LogisticPipeBlock.isNetworkSyncNeighbor(neighborState);
                if (visualNonPipeArm) {
                    ClientPacketDistributor.sendToServer(new PipeOpenConfigPayload(pos, targeted.ordinal()));
                    event.setCanceled(true);
                    event.setSwingHand(true);
                } else {
                    mc.player.sendOverlayMessage(
                            Component.literal("Настройка доступна только у стороны, подключённой к блоку")
                                    .withStyle(ChatFormatting.YELLOW));
                    event.setCanceled(true);
                    event.setSwingHand(false);
                }
            }
            return;
        }

        // Plain RMB (without Ctrl and without Shift) does not open pipe settings; show a subtle hint.
        if (configurableFace != null) {
            mc.player.sendOverlayMessage(
                    Component.literal("Настройка трубы: Ctrl + ПКМ (Shift + ПКМ — разрыв стыка)")
                            .withStyle(ChatFormatting.GRAY));
        } else {
            mc.player.sendOverlayMessage(
                    Component.literal("Настройка доступна только у стороны, подключённой к блоку")
                            .withStyle(ChatFormatting.DARK_GRAY));
        }
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    private static boolean isControlDown(Minecraft mc) {
        var window = mc.getWindow();
        return InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_CONTROL)
                || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_CONTROL);
    }
}
