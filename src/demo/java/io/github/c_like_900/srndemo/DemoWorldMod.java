package io.github.c_like_900.srndemo;

import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;

/** One-shot builder in an isolated copied world. No client or player connection is opened. */
@Mod("srn_demo_world")
public final class DemoWorldMod {
    private static final int SETTLE_TICKS = 120;
    private static final int VALIDATE_TICKS = 900;
    private MinecraftServer server;
    private boolean building;
    private boolean patching;
    private boolean finished;
    private int ticks;

    public DemoWorldMod(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener(this::started);
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void started(ServerStartedEvent event) {
        server = event.getServer();
        try {
            if (!Files.isRegularFile(Path.of("world/level.dat"))) {
                throw new IllegalStateException("Prepared world copy missing");
            }
            String mode = System.getProperty("srn.demo.mode", "verify");
            if (!mode.equals("build") && !mode.equals("verify") && !mode.equals("patch")) {
                throw new IllegalArgumentException("Unknown showcase mode: " + mode);
            }
            building = mode.equals("build");
            patching = mode.equals("patch");
            var nether = server.getLevel(net.minecraft.world.level.Level.NETHER);
            if (nether != null) {
                // One explicitly documented demo ticket keeps the dimensional exhibit available.
                nether.setChunkForced(1, 1, true);
            }
            for (int chunkX = 1; chunkX <= 3; chunkX++) {
                for (int chunkZ = 1; chunkZ <= 3; chunkZ++) {
                    server.overworld().setChunkForced(chunkX, chunkZ, true);
                }
            }
            if (building) {
                EndgameShowcaseBuilder.build(server);
            } else if (patching) {
                EndgameShowcaseBuilder.patchShowcase(server);
            }
            System.out.println("SRN_DEMO: " + mode + " prepared; waiting for real server ticks");
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void tick(ServerTickEvent.Post event) {
        if (finished || server == null || event.getServer() != server) {
            return;
        }
        try {
            ticks++;
            if (building && ticks == SETTLE_TICKS) {
                EndgameShowcaseBuilder.startDemonstrations(server);
            }
            if (patching && ticks == SETTLE_TICKS) {
                EndgameShowcaseBuilder.verifyPatch(server);
                finish(null);
                return;
            }
            if (!patching && ticks == (building ? VALIDATE_TICKS : SETTLE_TICKS)) {
                EndgameShowcaseBuilder.verify(server);
                finish(null);
            }
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void finish(Throwable failure) {
        if (finished) {
            return;
        }
        finished = true;
        String result =
                "PASS: endgame showcase "
                        + (building ? "build" : patching ? "patch" : "restart verification")
                        + "; real server ticks="
                        + ticks
                        + "\n";
        if (failure != null) {
            StringWriter trace = new StringWriter();
            failure.printStackTrace(new PrintWriter(trace));
            result = "FAIL: endgame showcase\n" + trace;
        }
        try {
            Files.writeString(Path.of("demo-result.txt"), result);
        } catch (IOException writeFailure) {
            throw new IllegalStateException(writeFailure);
        } finally {
            // The original showcase owned these nine tickets; the rebuilt base uses normal player loading.
            for (int chunkX = 1; chunkX <= 3; chunkX++) {
                for (int chunkZ = 1; chunkZ <= 3; chunkZ++) {
                    server.overworld().setChunkForced(chunkX, chunkZ, false);
                }
            }
            System.out.println("SRN_DEMO_RESULT " + result);
            server.halt(false);
        }
    }
}
