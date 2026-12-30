package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellFeature;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorFeature;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;
import io.github.c_like_900.simpleresourcenetwork.topology.NetworkTopologyBuilder;
import io.github.c_like_900.simpleresourcenetwork.topology.NetworkTopologySnapshot;
import io.netty.buffer.Unpooled;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/**
 * Dedicated-server integration checks for the Controller's Network Topology Blueprint: verifies real node discovery,
 * category classification, cable corridor collapsing, crafting cable edges, wireless links, and StreamCodec round-trip.
 */
final class NetworkTopologyChecks {
    private static final BlockPos ORIGIN = new BlockPos(28_000, 120, 28_000);
    private int checks;

    static int run(ServerLevel level) {
        var suite = new NetworkTopologyChecks();
        suite.runAll(level);
        return suite.checks;
    }

    private void runAll(ServerLevel level) {
        for (BlockPos p : BlockPos.betweenClosed(ORIGIN.offset(-2, -1, -2), ORIGIN.offset(16, 6, 10))) {
            level.getChunkAt(p);
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }

        // Multi-floor fixture: Controller + L-bend cables + BulkStorage + EnergyCell + Crafter + CraftingCable +
        // PatternStorage + Synthesizer + linked WirelessTransceiver pair
        BlockPos ctrlPos = ORIGIN;
        level.setBlock(ctrlPos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        for (int x = 1; x <= 4; x++) {
            level.setBlock(ORIGIN.offset(x, 0, 0), ModBlocks.CABLE.get().defaultBlockState(), 3);
        }
        for (int z = 1; z <= 3; z++) {
            level.setBlock(ORIGIN.offset(4, 0, z), ModBlocks.CABLE.get().defaultBlockState(), 3);
        }
        level.setBlock(ORIGIN.offset(4, 0, 4), BulkStorageFeature.BLOCK.get().defaultBlockState(), 3);
        level.setBlock(ORIGIN.offset(0, 1, 0), EnergyCellFeature.BLOCK.get().defaultBlockState(), 3);
        level.setBlock(ORIGIN.offset(0, 0, 1), ModBlocks.CRAFTER.get().defaultBlockState(), 3);
        level.setBlock(ORIGIN.offset(0, 0, 2), ModBlocks.CRAFTING_CABLE.get().defaultBlockState(), 3);
        level.setBlock(ORIGIN.offset(0, 0, 3), ModBlocks.PATTERN_STORAGE.get().defaultBlockState(), 3);
        level.setBlock(ORIGIN.offset(4, 1, 4), GeneratorFeature.BLOCK.get().defaultBlockState(), 3);

        // Wireless relay pair
        BlockPos relayA = ORIGIN.offset(0, 2, 0);
        BlockPos relayB = ORIGIN.offset(10, 2, 0);
        level.setBlock(relayA, ModBlocks.WIRELESS_TRANSCEIVER.get().defaultBlockState(), 3);
        level.setBlock(relayB, ModBlocks.WIRELESS_TRANSCEIVER.get().defaultBlockState(), 3);
        level.setBlock(relayB.below(), ModBlocks.STORAGE_DRAWER.get().defaultBlockState(), 3);
        var rA = (WirelessTransceiverBlockEntity) level.getBlockEntity(relayA);
        var rB = (WirelessTransceiverBlockEntity) level.getBlockEntity(relayB);
        rA.addConnection(level.dimension(), relayB);
        rB.addConnection(level.dimension(), relayA);

        var controller = (ControllerBlockEntity) level.getBlockEntity(ctrlPos);
        controller.getEnergyStorage().setEnergyDirectly(100_000);
        NetworkGraph.rebuildNetwork(level, ctrlPos, controller.getNetwork());
        controller.serverTick();

        NetworkTopologySnapshot snap = NetworkTopologyBuilder.build(controller, 77);
        check(snap.containerId() == 77, "snapshot preserves containerId");
        check(snap.networkActive() && !snap.hasConflict(), "snapshot reports active conflict-free network");
        check(snap.totalCables() == 7, "snapshot counts exact 7 physical cables (got " + snap.totalCables() + ")");
        check(
                snap.nodes().size() >= 9,
                "snapshot captures controller + bulk + energy + crafter + vault + synth + 2 relays + drawer (got "
                        + snap.nodes().size()
                        + ")");
        check(
                snap.nodes().stream().anyMatch(n -> n.category() == NetworkTopologySnapshot.CAT_CORE)
                        && snap.nodes().stream().anyMatch(n -> n.category() == NetworkTopologySnapshot.CAT_STORAGE)
                        && snap.nodes().stream().anyMatch(n -> n.category() == NetworkTopologySnapshot.CAT_CRAFTING)
                        && snap.nodes().stream().anyMatch(n -> n.category() == NetworkTopologySnapshot.CAT_MACHINE)
                        && snap.nodes().stream().anyMatch(n -> n.category() == NetworkTopologySnapshot.CAT_RELAY),
                "snapshot classifies devices into all expected categories");
        check(
                snap.segments().stream().anyMatch(s -> s.kind() == NetworkTopologySnapshot.EDGE_CABLE),
                "snapshot contains compressed physical cable segments");
        check(
                snap.segments().stream().anyMatch(s -> s.kind() == NetworkTopologySnapshot.EDGE_CRAFTING_CABLE),
                "snapshot contains crafting cable segment");
        check(
                snap.segments().stream().anyMatch(s -> s.kind() == NetworkTopologySnapshot.EDGE_WIRELESS),
                "snapshot contains wireless link segment between transceivers");

        // Verify full StreamCodec encode/decode round-trip
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            NetworkTopologySnapshot.STREAM_CODEC.encode(buf, snap);
            NetworkTopologySnapshot decoded = NetworkTopologySnapshot.STREAM_CODEC.decode(buf);
            check(
                    decoded.nodes().size() == snap.nodes().size()
                            && decoded.segments().size() == snap.segments().size()
                            && decoded.controllerPos().equals(ctrlPos)
                            && decoded.totalCables() == snap.totalCables(),
                    "NetworkTopologySnapshot StreamCodec round-trips cleanly");
            for (int i = 0; i < snap.nodes().size(); i++) {
                check(
                        decoded.nodes().get(i).visualFlags() == snap.nodes().get(i).visualFlags(),
                        "node visualFlags (facing/lit) survives StreamCodec round-trip");
            }
        } finally {
            buf.release();
        }
    }

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("NetworkTopologyChecks: " + msg);
        }
    }
}
