package io.github.c_like_900.simpleresourcenetwork.quarry.client;

import com.mojang.blaze3d.platform.InputConstants;

import io.github.c_like_900.simpleresourcenetwork.block.DimensionalTransceiverBlock;
import io.github.c_like_900.simpleresourcenetwork.block.WirelessTransceiverBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.network.payload.RememberRelayPayload;
import io.github.c_like_900.simpleresourcenetwork.quarry.QuarryFeature;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;

import org.lwjgl.glfw.GLFW;

/** Client hooks for Stage X: Spatial Quarry screen, 3D mining-bounds wireframe, and Ctrl+RMB linker relay memory. */
public final class QuarryClient {
    private static boolean eventsRegistered;

    private QuarryClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(QuarryFeature.MENU.get(), SpatialQuarryScreen::new);
        if (!eventsRegistered) {
            eventsRegistered = true;
            NeoForge.EVENT_BUS.addListener(QuarryBoundsOverlayRenderer::onSubmitCustomGeometry);
            NeoForge.EVENT_BUS.addListener(QuarryClient::onInteractionKey);
        }
    }

    /** Handles Ctrl+RMB with the Network Linker on a wireless/dimensional transceiver to remember it permanently. */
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
        if (!mc.player.getItemInHand(event.getHand()).is(ModItems.NETWORK_LINKER.get())) {
            return;
        }
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        BlockState state = mc.level.getBlockState(pos);
        if (!(state.getBlock() instanceof WirelessTransceiverBlock
                || state.getBlock() instanceof DimensionalTransceiverBlock)) {
            return;
        }
        ClientPacketDistributor.sendToServer(new RememberRelayPayload(pos));
        event.setCanceled(true);
        event.setSwingHand(true);
    }

    private static boolean isControlDown(Minecraft mc) {
        var window = mc.getWindow();
        return InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_CONTROL)
                || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_CONTROL);
    }
}
