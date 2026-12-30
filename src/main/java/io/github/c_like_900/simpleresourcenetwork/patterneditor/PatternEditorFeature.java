package io.github.c_like_900.simpleresourcenetwork.patterneditor;

import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Common payload registration deliberately avoids loading the client popup on a dedicated server. */
public final class PatternEditorFeature {
    private PatternEditorFeature() {}

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("2");
        registrar.playToServer(
                PatternEditPayload.TYPE,
                PatternEditPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player().containerMenu instanceof PatternTerminalMenu menu
                                            && menu.containerId == payload.containerId()) {
                                        menu.applyEdit(payload, context.player());
                                    }
                                }));
        registrar.playToClient(
                PatternEditorStatePayload.TYPE,
                PatternEditorStatePayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player().containerMenu instanceof PatternTerminalMenu menu
                                            && menu.containerId == payload.containerId()) {
                                        menu.receiveEditorState(payload);
                                    }
                                }));
        registrar.playToServer(
                PatternResourceEditPayload.TYPE,
                PatternResourceEditPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player().containerMenu instanceof PatternTerminalMenu menu
                                            && menu.containerId == payload.containerId()) {
                                        menu.applyResourceEdit(payload, context.player());
                                    }
                                }));
        registrar.playToClient(
                PatternResourceStatePayload.TYPE,
                PatternResourceStatePayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player().containerMenu instanceof PatternTerminalMenu menu
                                            && menu.containerId == payload.containerId()) {
                                        menu.receiveResourceState(payload);
                                    }
                                }));
        registrar.playToServer(
                JeiTransferPatternPayload.TYPE,
                JeiTransferPatternPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player().containerMenu instanceof PatternTerminalMenu menu
                                            && menu.containerId == payload.containerId()) {
                                        menu.applyJeiTransfer(payload, context.player());
                                    }
                                }));
    }
}
