package io.github.c_like_900.simpleresourcenetwork.autocraft;

import java.util.function.Consumer;

/** Dist-safe bridge delivering HUD-pinned autocraft updates to the client overlay. */
public final class AutocraftClientBridge {
    private static volatile Consumer<SyncPinnedCraftsPayload> receiver = payload -> {};

    private AutocraftClientBridge() {}

    public static void install(Consumer<SyncPinnedCraftsPayload> handler) {
        receiver = handler == null ? payload -> {} : handler;
    }

    public static void deliver(SyncPinnedCraftsPayload payload) {
        receiver.accept(payload);
    }
}
