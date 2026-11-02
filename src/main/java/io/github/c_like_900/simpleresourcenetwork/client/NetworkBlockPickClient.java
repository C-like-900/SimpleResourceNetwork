package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.network.payload.PickNetworkBlockPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Hooks the normal pick-block key mapping, including a player-defined replacement for the middle mouse button. */
public final class NetworkBlockPickClient {
    private static final int MAIN_INVENTORY_SIZE = 36;

    private NetworkBlockPickClient() {}

    public static void onPickBlock(InputEvent.InteractionKeyMappingTriggered event) {
        var minecraft = Minecraft.getInstance();
        if (!event.isPickBlock()
                || minecraft.player == null
                || minecraft.level == null
                || minecraft.gui.screen() != null
                || minecraft.player.isSpectator()
                || minecraft.player.hasInfiniteMaterials()
                || !hasTerminal()
                || !(minecraft.hitResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
        ClientPacketDistributor.sendToServer(new PickNetworkBlockPayload(hit.getBlockPos()));
    }

    private static boolean hasTerminal() {
        var player = Minecraft.getInstance().player;
        for (int slot = 0; slot < MAIN_INVENTORY_SIZE; slot++) {
            if (player.getInventory().getItem(slot).getItem() instanceof WirelessTerminalItem) {
                return true;
            }
        }
        return player.getOffhandItem().getItem() instanceof WirelessTerminalItem;
    }
}
