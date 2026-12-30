package io.github.c_like_900.simpleresourcenetwork.autocraft;

import io.github.c_like_900.simpleresourcenetwork.menu.AutocraftTerminalMenu;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Common payload registration for HUD-pinned autocraft progress tracking. */
public final class AutocraftFeature {
    private AutocraftFeature() {}

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(
                PinCraftHudPayload.TYPE,
                PinCraftHudPayload.STREAM_CODEC,
                (payload, ctx) ->
                        ctx.enqueueWork(
                                () -> {
                                    if (ctx.player() instanceof ServerPlayer sp
                                            && sp.containerMenu instanceof AutocraftTerminalMenu menu
                                            && menu.containerId == payload.containerId()
                                            && menu.stillValid(sp)) {
                                        AutocraftPinnedTracker.setPin(
                                                sp, menu.getNetwork(), payload.jobId(), payload.pin());
                                    }
                                }));
        registrar.playToClient(
                SyncPinnedCraftsPayload.TYPE,
                SyncPinnedCraftsPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> AutocraftClientBridge.deliver(payload)));
    }
}
