package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.menu.AutocraftTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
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

        registrar.playToClient(
                SyncCraftablePayload.TYPE,
                SyncCraftablePayload.STREAM_CODEC,
                ModNetworking::handleSyncCraftable
        );

        registrar.playToServer(
                RequestCraftPayload.TYPE,
                RequestCraftPayload.STREAM_CODEC,
                ModNetworking::handleRequestCraft
        );

        registrar.playToClient(
                SyncActiveJobsPayload.TYPE,
                SyncActiveJobsPayload.STREAM_CODEC,
                ModNetworking::handleSyncActiveJobs
        );

        registrar.playToServer(
                CancelCraftPayload.TYPE,
                CancelCraftPayload.STREAM_CODEC,
                ModNetworking::handleCancelCraft
        );

        registrar.playToServer(
                ClearCraftingGridPayload.TYPE,
                ClearCraftingGridPayload.STREAM_CODEC,
                ModNetworking::handleClearCraftingGrid
        );

        registrar.playToServer(
                SwitchTerminalModePayload.TYPE,
                SwitchTerminalModePayload.STREAM_CODEC,
                ModNetworking::handleSwitchTerminalMode
        );
    }

    public static void handleSyncGridItems(SyncGridItemsPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof GridMenu menu) {
                menu.setClientStoredItems(payload.items());
            }
        });
    }

    public static void handleSyncCraftable(SyncCraftablePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof GridMenu gridMenu) {
                gridMenu.setClientCraftablePatterns(payload.patterns());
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
                }
            }
        });
    }

    public static void handleRequestCraft(RequestCraftPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer serverPlayer) {
                if (serverPlayer.containerMenu instanceof GridMenu gridMenu) {
                    gridMenu.handleRequestCraft(payload.pattern(), payload.count(), serverPlayer);
                } else if (serverPlayer.containerMenu instanceof AutocraftTerminalMenu autoMenu) {
                    autoMenu.handleRequestCraft(payload.pattern(), payload.count(), serverPlayer);
                }
            }
        });
    }

    public static void handleSyncActiveJobs(SyncActiveJobsPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof AutocraftTerminalMenu autoMenu) {
                autoMenu.setClientData(payload.jobs(), payload.resources());
            }
        });
    }

    public static void handleCancelCraft(CancelCraftPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer serverPlayer) {
                if (serverPlayer.containerMenu instanceof AutocraftTerminalMenu autoMenu) {
                    autoMenu.handleCancelCraft(payload.jobId(), payload.crafterPos(), serverPlayer);
                }
            }
        });
    }

    public static void handleClearCraftingGrid(ClearCraftingGridPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer serverPlayer) {
                if (serverPlayer.containerMenu instanceof io.github.c_like_900.simpleresourcenetwork.menu.CraftingGridMenu menu) {
                    menu.clearCraftingGrid(serverPlayer);
                }
            }
        });
    }

    public static void handleSwitchTerminalMode(SwitchTerminalModePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer serverPlayer) {
                ItemStack stack = serverPlayer.getMainHandItem();
                if (!(stack.getItem() instanceof io.github.c_like_900.simpleresourcenetwork.item.WirelessUniversalTerminalItem)) {
                    stack = serverPlayer.getOffhandItem();
                    if (!(stack.getItem() instanceof io.github.c_like_900.simpleresourcenetwork.item.WirelessUniversalTerminalItem)) {
                        return;
                    }
                }
                int mode = Math.max(0, Math.min(3, payload.mode()));
                stack.set(io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents.TERMINAL_MODE.get(), mode);
                io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData link = stack.get(io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents.NETWORK_LINK.get());
                if (link != null) {
                    io.github.c_like_900.simpleresourcenetwork.item.WirelessUniversalTerminalItem.openMode(serverPlayer, stack, link.pos(), mode);
                }
            }
        });
    }
}
