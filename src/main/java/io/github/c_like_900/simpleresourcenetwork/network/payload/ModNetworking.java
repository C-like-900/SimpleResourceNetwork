package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.menu.CraftingGridMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Handles payload registration and packet execution for Simple Resource Network.
 */
public class ModNetworking {

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");

        registrar.playToClient(
                SyncGridItemsPayload.TYPE,
                SyncGridItemsPayload.STREAM_CODEC,
                ModNetworking::handleSyncGridItems
        );

        registrar.playToServer(
                GridActionPayload.TYPE,
                GridActionPayload.STREAM_CODEC,
                ModNetworking::handleGridAction
        );
    }

    public static void handleSyncGridItems(SyncGridItemsPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof GridMenu menu) {
                menu.setClientStoredItems(payload.items());
            } else if (context.player().containerMenu instanceof CraftingGridMenu menu) {
                menu.setClientStoredItems(payload.items());
            }
        });
    }

    public static void handleGridAction(GridActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer serverPlayer) {
                if (serverPlayer.containerMenu instanceof GridMenu menu) {
                    if (payload.isExtract()) {
                        menu.extractToHand(payload.stack(), payload.amount());
                    } else {
                        menu.insertFromHand(serverPlayer);
                    }
                    menu.syncToPlayer(serverPlayer);
                } else if (serverPlayer.containerMenu instanceof CraftingGridMenu menu) {
                    if (payload.isExtract()) {
                        menu.extractToHand(payload.stack(), payload.amount());
                    } else {
                        menu.insertFromHand(serverPlayer);
                    }
                    menu.syncToPlayer(serverPlayer);
                }
            }
        });
    }
}
