package io.github.c_like_900.simpleresourcenetwork.telemetry;

import java.util.function.Consumer;

/** Dist-safe bridge allowing common payload registration to forward telemetry snapshots to the open client screen. */
public final class TelemetryClientBridge {
    private static volatile Consumer<NetworkTelemetrySnapshot> receiver = snapshot -> {};

    private TelemetryClientBridge() {}

    public static void install(Consumer<NetworkTelemetrySnapshot> handler) {
        receiver = handler == null ? snapshot -> {} : handler;
    }

    public static void deliver(NetworkTelemetrySnapshot snapshot) {
        receiver.accept(snapshot);
    }
}
