package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkerItem;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.menu.AutocraftTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.UniversalFilterBusMenu;
import io.github.c_like_900.simpleresourcenetwork.network.WirelessBlockPick;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Handles payload registration and packet execution for Simple Resource Network. */
public class ModNetworking {
    private static final String PROTOCOL_VERSION = "16";

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToServer(
                PickNetworkBlockPayload.TYPE,
                PickNetworkBlockPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() instanceof ServerPlayer player) {
                                        WirelessBlockPick.handle(player, payload.pos());
                                    }
                                }));
        registrar.playToServer(
                OpenWirelessTerminalPayload.TYPE,
                OpenWirelessTerminalPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() instanceof ServerPlayer player) {
                                        WirelessTerminalItem.openFromHotkey(player);
                                    }
                                }));
        registrar.playToServer(
                RememberRelayPayload.TYPE,
                RememberRelayPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() instanceof ServerPlayer player) {
                                        NetworkLinkerItem.rememberRelayOnServer(player, payload.pos());
                                    }
                                }));
        registrar.playToClient(
                ControllerSnapshotPayload.TYPE,
                ControllerSnapshotPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player().containerMenu instanceof ControllerMenu menu
                                            && menu.containerId == payload.containerId()) {
                                        menu.applySnapshot(payload);
                                    }
                                }));

        registrar.playToClient(
                SyncGridItemsPayload.TYPE, SyncGridItemsPayload.STREAM_CODEC, ModNetworking::handleSyncGridItems);

        registrar.playToServer(GridActionPayload.TYPE, GridActionPayload.STREAM_CODEC, ModNetworking::handleGridAction);

        registrar.playToClient(
                SyncCraftablePayload.TYPE, SyncCraftablePayload.STREAM_CODEC, ModNetworking::handleSyncCraftable);

        registrar.playToServer(
                RequestCraftPayload.TYPE, RequestCraftPayload.STREAM_CODEC, ModNetworking::handleRequestCraft);

        registrar.playToClient(
                SyncActiveJobsPayload.TYPE, SyncActiveJobsPayload.STREAM_CODEC, ModNetworking::handleSyncActiveJobs);

        registrar.playToServer(
                CancelCraftPayload.TYPE, CancelCraftPayload.STREAM_CODEC, ModNetworking::handleCancelCraft);

        registrar.playToClient(
                SyncNetworkResourcesPayload.TYPE,
                SyncNetworkResourcesPayload.STREAM_CODEC,
                ModNetworking::handleSyncNetworkResources);

        registrar.playToServer(
                TerminalFluidClickPayload.TYPE,
                TerminalFluidClickPayload.STREAM_CODEC,
                ModNetworking::handleTerminalFluidClick);

        registrar.playToServer(
                TerminalChemicalClickPayload.TYPE,
                TerminalChemicalClickPayload.STREAM_CODEC,
                ModNetworking::handleTerminalChemicalClick);

        registrar.playToServer(
                TerminalPoolClickPayload.TYPE,
                TerminalPoolClickPayload.STREAM_CODEC,
                ModNetworking::handleTerminalPoolClick);

        registrar.playToClient(
                SyncBusFilterPayload.TYPE,
                SyncBusFilterPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() != null
                                            && context.player().containerMenu instanceof UniversalFilterBusMenu menu
                                            && menu.menuContainerId() == payload.containerId()) {
                                        menu.applyClientFilterEntries(payload.entries());
                                    }
                                }));

        registrar.playToServer(
                BusFilterClickPayload.TYPE,
                BusFilterClickPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() instanceof ServerPlayer player
                                            && player.containerMenu instanceof UniversalFilterBusMenu menu
                                            && menu.menuContainerId() == payload.containerId()) {
                                        menu.handleFilterClick(player, payload);
                                    }
                                }));

        registrar.playToClient(
                SyncStockKeepPayload.TYPE,
                SyncStockKeepPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() != null
                                            && context.player().containerMenu instanceof AutocraftTerminalMenu menu
                                            && menu.containerId == payload.containerId()) {
                                        menu.applyStockKeepSnapshot(payload);
                                    }
                                }));

        registrar.playToServer(
                UpdateStockKeepRulePayload.TYPE,
                UpdateStockKeepRulePayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() instanceof ServerPlayer player
                                            && player.containerMenu instanceof AutocraftTerminalMenu menu
                                            && menu.containerId == payload.containerId()) {
                                        menu.handleUpdateStockRule(payload, player);
                                    }
                                }));
    }

    public static void handleSyncGridItems(SyncGridItemsPayload payload, IPayloadContext context) {
        context.enqueueWork(
                () -> {
                    if (context.player().containerMenu instanceof GridMenu menu
                            && menu.containerId == payload.containerId()) {
                        menu.setClientStoredItems(payload.items());
                    }
                });
    }

    public static void handleSyncCraftable(SyncCraftablePayload payload, IPayloadContext context) {
        context.enqueueWork(
                () -> {
                    if (context.player().containerMenu instanceof GridMenu gridMenu
                            && gridMenu.containerId == payload.containerId()) {
                        gridMenu.setClientCraftablePatterns(payload.patterns());
                    }
                });
    }

    public static void handleGridAction(GridActionPayload payload, IPayloadContext context) {
        context.enqueueWork(
                () -> {
                    if (context.player() instanceof ServerPlayer serverPlayer) {
                        if (serverPlayer.containerMenu instanceof GridMenu menu
                                && menu.containerId == payload.containerId()
                                && menu.stillValid(serverPlayer)) {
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
        context.enqueueWork(
                () -> {
                    if (context.player() instanceof ServerPlayer serverPlayer) {
                        if (serverPlayer.containerMenu instanceof GridMenu gridMenu
                                && gridMenu.containerId == payload.containerId()) {
                            gridMenu.handleRequestCraft(payload.pattern(), payload.count(), serverPlayer);
                        } else if (serverPlayer.containerMenu instanceof AutocraftTerminalMenu autoMenu
                                && autoMenu.containerId == payload.containerId()) {
                            autoMenu.handleRequestCraft(payload.pattern(), payload.count(), serverPlayer);
                        }
                    }
                });
    }

    public static void handleSyncActiveJobs(SyncActiveJobsPayload payload, IPayloadContext context) {
        context.enqueueWork(
                () -> {
                    if (context.player().containerMenu instanceof AutocraftTerminalMenu autoMenu
                            && autoMenu.containerId == payload.containerId()) {
                        autoMenu.setClientData(payload.jobs(), payload.resources());
                    }
                });
    }

    public static void handleCancelCraft(CancelCraftPayload payload, IPayloadContext context) {
        context.enqueueWork(
                () -> {
                    if (context.player() instanceof ServerPlayer serverPlayer) {
                        if (serverPlayer.containerMenu instanceof AutocraftTerminalMenu autoMenu
                                && autoMenu.containerId == payload.containerId()) {
                            autoMenu.handleCancelCraft(payload.jobId(), payload.crafterPos(), serverPlayer);
                        }
                    }
                });
    }

    public static void handleSyncNetworkResources(SyncNetworkResourcesPayload payload, IPayloadContext context) {
        context.enqueueWork(
                () -> {
                    if (context.player().containerMenu instanceof GridMenu menu
                            && menu.containerId == payload.containerId()) {
                        menu.setClientNetworkResources(payload.fluids(), payload.chemicals(), payload.pools());
                    }
                });
    }

    public static void handleTerminalFluidClick(TerminalFluidClickPayload payload, IPayloadContext context) {
        context.enqueueWork(
                () -> {
                    if (context.player() instanceof ServerPlayer serverPlayer
                            && serverPlayer.containerMenu instanceof GridMenu menu
                            && menu.containerId == payload.containerId()
                            && menu.stillValid(serverPlayer)) {
                        menu.handleFluidClick(serverPlayer, payload.fluid(), payload.button());
                    }
                });
    }

    public static void handleTerminalChemicalClick(TerminalChemicalClickPayload payload, IPayloadContext context) {
        context.enqueueWork(
                () -> {
                    if (context.player() instanceof ServerPlayer serverPlayer
                            && serverPlayer.containerMenu instanceof GridMenu menu
                            && menu.containerId == payload.containerId()
                            && menu.stillValid(serverPlayer)) {
                        menu.handleChemicalClick(serverPlayer, payload.chemical(), payload.button());
                    }
                });
    }

    public static void handleTerminalPoolClick(TerminalPoolClickPayload payload, IPayloadContext context) {
        context.enqueueWork(
                () -> {
                    if (context.player() instanceof ServerPlayer serverPlayer
                            && serverPlayer.containerMenu instanceof GridMenu menu
                            && menu.containerId == payload.containerId()
                            && menu.stillValid(serverPlayer)) {
                        menu.handlePoolClick(serverPlayer, payload.poolType(), payload.button(), payload.shift());
                    }
                });
    }
}
