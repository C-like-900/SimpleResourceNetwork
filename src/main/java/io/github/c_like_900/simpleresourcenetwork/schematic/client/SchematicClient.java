package io.github.c_like_900.simpleresourcenetwork.schematic.client;

import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintData;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintItem;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintScannerItem;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintTransform;
import io.github.c_like_900.simpleresourcenetwork.schematic.ScannerSelectionData;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicClientBridge;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicFeature;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicPayloads;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client-only wiring for the Holographic Blueprint &amp; Matter Projector system: registers screens, dist-safe bridge
 * callbacks, 3D hologram rendering, bottom HUD overlay, and Ctrl/Alt mouse-wheel face extension &amp; nudging.
 */
public final class SchematicClient {
    private static boolean eventsRegistered;

    private SchematicClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(SchematicFeature.PROJECTOR_MENU.get(), MatterProjectorScreen::new);

        SchematicClientBridge.install(
                data -> Minecraft.getInstance().gui.setScreen(new ScannerSaveScreen(data)),
                (targetProjector, projectorPos) ->
                        Minecraft.getInstance()
                                .gui
                                .setScreen(new SchematicFilePickerScreen(targetProjector, projectorPos, null)),
                data -> Minecraft.getInstance().gui.setScreen(new BlueprintConfigScreen(data)),
                SchematicClientSync::handleUploadAck,
                SchematicClientSync::handleDownloadChunk);

        if (!eventsRegistered) {
            eventsRegistered = true;
            NeoForge.EVENT_BUS.addListener(BlueprintHologramRenderer::onSubmitCustomGeometry);
            NeoForge.EVENT_BUS.addListener(SchematicHudOverlay::onRenderGuiPost);
            NeoForge.EVENT_BUS.addListener(SchematicClient::onMouseScroll);
        }
    }

    /**
     * Handles live in-world Ctrl+Scroll (extend/shrink 3D-tiling copies or scanner face) and Alt+Scroll (nudge placed
     * blueprint anchor by 1 block along aimed face).
     */
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null
                || mc.level == null
                || mc.gui.screen() != null
                || mc.player.isSpectator()
                || event.getScrollDeltaY() == 0.0) {
            return;
        }
        boolean ctrl = BlueprintHologramRenderer.isCtrlDown(mc);
        boolean alt = BlueprintHologramRenderer.isAltDown(mc);
        if (!ctrl && !alt) {
            return;
        }

        Player player = mc.player;
        int delta = event.getScrollDeltaY() > 0.0 ? 1 : -1;

        // 1. Blueprint Scanner: Ctrl+Scroll nudges aimed face of the 3D capture box
        ItemStack scanner = findHeld(player, SchematicFeature.BLUEPRINT_SCANNER.get());
        if (!scanner.isEmpty() && ctrl) {
            ScannerSelectionData sel = BlueprintScannerItem.getSelection(scanner);
            if (sel.isComplete()) {
                Direction face = BlueprintHologramRenderer.pickAimedFace(player, sel.minPos(), sel.maxPos());
                ClientPacketDistributor.sendToServer(
                        new SchematicPayloads.ScannerActionPayload(
                                SchematicPayloads.ScannerActionPayload.ACTION_NUDGE_FACE,
                                BlockPos.ZERO,
                                face.ordinal(),
                                delta,
                                false));
                event.setCanceled(true);
                return;
            }
        }

        // 2. Placed Written Blueprint: Ctrl+Scroll extends/shrinks 3D tiling; Alt+Scroll nudges anchor
        ItemStack blueprint = findHeld(player, SchematicFeature.BLUEPRINT.get());
        if (!blueprint.isEmpty()) {
            BlueprintData data = BlueprintItem.getData(blueprint);
            if (data.hasSchematic() && data.placed()) {
                BlueprintTransform.TiledBounds bounds = data.tiledBounds();
                Direction face = BlueprintHologramRenderer.pickAimedFace(player, bounds);
                BlueprintData updated;
                if (ctrl) {
                    updated = data.withTransform(data.transform().adjustRepeat(face, delta));
                } else {
                    BlockPos shifted =
                            data.anchorPos()
                                    .offset(face.getStepX() * delta, face.getStepY() * delta, face.getStepZ() * delta);
                    updated = data.withPlacement(shifted, true);
                }
                ClientPacketDistributor.sendToServer(new SchematicPayloads.BlueprintUpdatePayload(updated));
                event.setCanceled(true);
            }
        }
    }

    private static ItemStack findHeld(Player player, net.minecraft.world.item.Item item) {
        if (player.getMainHandItem().is(item)) {
            return player.getMainHandItem();
        }
        if (player.getOffhandItem().is(item)) {
            return player.getOffhandItem();
        }
        return ItemStack.EMPTY;
    }
}
