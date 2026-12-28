package io.github.c_like_900.simpleresourcenetwork.topology;

import java.util.function.Consumer;

/** Dist-safe client callback hook installed by {@code TopologyClient}. */
public final class TopologyClientBridge {
    private static Consumer<NetworkTopologySnapshot> snapshotHandler = snapshot -> {};

    private TopologyClientBridge() {}

    public static void install(Consumer<NetworkTopologySnapshot> handler) {
        snapshotHandler = handler == null ? snapshot -> {} : handler;
    }

    public static void onSnapshot(NetworkTopologySnapshot snapshot) {
        snapshotHandler.accept(snapshot);
    }
}
