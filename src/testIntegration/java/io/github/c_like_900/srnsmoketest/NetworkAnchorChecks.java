package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorEnergyCalculator;
import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorFeature;
import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorStatus;
import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorToggleOverlayPayload;
import io.github.c_like_900.simpleresourcenetwork.anchor.NetworkAnchorBlock;
import io.github.c_like_900.simpleresourcenetwork.anchor.NetworkAnchorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.anchor.NetworkAnchorMenu;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;

import java.util.UUID;

/** Server integration checks for Network Anchor chunk forcing, energy scaling, power loss, duplicates, and overlay. */
final class NetworkAnchorChecks {
    // 28_000 is aligned to chunk coordinate 1750 (1750 * 16 = 28_000).
    private static final BlockPos ORIGIN = new BlockPos(28_000, 140, 28_000);
    private static final int CHUNK_0_X = ORIGIN.getX() >> 4;
    private static final int CHUNK_1_X = CHUNK_0_X + 1;
    private static final int CHUNK_2_X = CHUNK_0_X + 2;
    private static final int CHUNK_Z = ORIGIN.getZ() >> 4;

    private final ServerLevel level;
    private int checks;

    private NetworkAnchorChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new NetworkAnchorChecks(level);
        suite.executeAll();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Network Anchor: " + message);
        }
    }

    private boolean isChunkForcedByAnchor(ChunkPos chunk) {
        TicketStorage storage = level.getDataStorage().get(TicketStorage.TYPE);
        return storage != null
                && storage.shouldForceNaturalSpawning(chunk)
                && !storage.getTickets(chunk.pack()).isEmpty();
    }

    private void executeAll() {
        boolean baselineHasForced = ForcedChunkManager.hasForcedChunks(level);
        ChunkPos chunk0 = new ChunkPos(CHUNK_0_X, CHUNK_Z);
        ChunkPos chunk1 = new ChunkPos(CHUNK_1_X, CHUNK_Z);
        ChunkPos chunk2 = new ChunkPos(CHUNK_2_X, CHUNK_Z);

        clearFixtureArea();
        try {
            // (a) Place controller, anchor, and cables spanning 2 chunks; verify both chunks are force-loaded.
            level.setBlock(ORIGIN, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
            ControllerBlockEntity controller = (ControllerBlockEntity) level.getBlockEntity(ORIGIN);
            controller.getEnergyStorage().setEnergyDirectly(50_000);

            BlockPos primaryAnchorPos = ORIGIN.east();
            level.setBlock(primaryAnchorPos, AnchorFeature.BLOCK.get().defaultBlockState(), 3);
            NetworkAnchorBlockEntity anchor = (NetworkAnchorBlockEntity) level.getBlockEntity(primaryAnchorPos);

            // Extend cables from x = 28_002 to x = 28_017 (crosses into chunk 1751).
            for (int dx = 2; dx <= 17; dx++) {
                BlockPos cablePos = ORIGIN.east(dx);
                level.getChunkAt(cablePos);
                level.setBlock(cablePos, ModBlocks.CABLE.get().defaultBlockState(), 3);
            }

            NetworkGraph.rebuildNetwork(level, ORIGIN, controller.getNetwork());
            controller.serverTick();
            anchor.serverTick();

            check(anchor.computeStatus() == AnchorStatus.ACTIVE, "powered primary anchor is ACTIVE");
            check(
                    level.getBlockState(primaryAnchorPos).getValue(NetworkAnchorBlock.LIT),
                    "active anchor sets LIT blockstate to true");
            check(
                    controller.getNetwork().getNetworkChunkCount() == 2 && anchor.getForcedChunks().size() == 2,
                    "network across 2 chunks records and forces exactly 2 chunks");
            check(
                    ForcedChunkManager.hasForcedChunks(level)
                            && isChunkForcedByAnchor(chunk0)
                            && isChunkForcedByAnchor(chunk1),
                    "NeoForge TicketController force-loads both chunk 0 and chunk 1");

            // (b) Expand network into a 3rd chunk and verify dynamic energy drain increase.
            int expectedDrain2 = AnchorEnergyCalculator.calculateDrain(2);
            int drainAtTwoChunks = controller.getLastDrain();
            check(
                    controller.getNetwork().getAnchorDrain() == expectedDrain2,
                    "2-chunk anchor drain matches formula (" + expectedDrain2 + " FE/t)");

            for (int dx = 18; dx <= 33; dx++) {
                BlockPos cablePos = ORIGIN.east(dx);
                level.getChunkAt(cablePos);
                level.setBlock(cablePos, ModBlocks.CABLE.get().defaultBlockState(), 3);
            }
            NetworkGraph.rebuildNetwork(level, ORIGIN, controller.getNetwork());
            controller.serverTick();
            anchor.serverTick();

            int expectedDrain3 = AnchorEnergyCalculator.calculateDrain(3);
            check(
                    controller.getNetwork().getNetworkChunkCount() == 3 && anchor.getForcedChunks().size() == 3,
                    "expanding into chunk 2 updates network chunk count and forced chunks to 3");
            check(isChunkForcedByAnchor(chunk2), "chunk 2 is now force-loaded by the anchor");
            check(
                    controller.getNetwork().getAnchorDrain() == expectedDrain3
                            && controller.getLastDrain() > drainAtTwoChunks,
                    "expanding network from 2 to 3 chunks dynamically increases anchor and controller drain");

            // (c) Losing power releases all forced chunk tickets immediately.
            controller.getEnergyStorage().setEnergyDirectly(0);
            controller.serverTick();
            anchor.serverTick();

            check(anchor.computeStatus() == AnchorStatus.NO_POWER, "unpowered anchor reports NO_POWER");
            check(
                    !level.getBlockState(primaryAnchorPos).getValue(NetworkAnchorBlock.LIT),
                    "unpowered anchor sets LIT blockstate to false");
            check(anchor.getForcedChunks().isEmpty(), "unpowered anchor clears its forced chunk set");
            check(
                    !isChunkForcedByAnchor(chunk0)
                            && !isChunkForcedByAnchor(chunk1)
                            && !isChunkForcedByAnchor(chunk2)
                            && ForcedChunkManager.hasForcedChunks(level) == baselineHasForced,
                    "losing power releases all 3 chunk tickets from TicketStorage");

            // (d) Restoring power re-forces all 3 network chunks.
            controller.getEnergyStorage().setEnergyDirectly(50_000);
            controller.serverTick();
            anchor.serverTick();

            check(anchor.computeStatus() == AnchorStatus.ACTIVE, "repowered anchor returns to ACTIVE");
            check(anchor.getForcedChunks().size() == 3, "repowered anchor re-forces all 3 chunks");
            check(
                    ForcedChunkManager.hasForcedChunks(level)
                            && isChunkForcedByAnchor(chunk0)
                            && isChunkForcedByAnchor(chunk1)
                            && isChunkForcedByAnchor(chunk2),
                    "all 3 chunks are force-loaded again after restoring power");

            // (e) Second anchor on the same network reports DUPLICATE and does not double-charge anchor drain.
            BlockPos secondAnchorPos = primaryAnchorPos.south();
            level.setBlock(secondAnchorPos, AnchorFeature.BLOCK.get().defaultBlockState(), 3);
            NetworkAnchorBlockEntity secondAnchor = (NetworkAnchorBlockEntity) level.getBlockEntity(secondAnchorPos);
            NetworkGraph.rebuildNetwork(level, ORIGIN, controller.getNetwork());
            controller.serverTick();
            anchor.serverTick();
            secondAnchor.serverTick();

            NetworkAnchorBlockEntity primary = controller.getNetwork().getPrimaryAnchor();
            NetworkAnchorBlockEntity duplicate = primary == anchor ? secondAnchor : anchor;
            check(primary != null && primary != duplicate, "network picks one deterministic primary anchor");
            check(primary.computeStatus() == AnchorStatus.ACTIVE, "primary anchor remains ACTIVE");
            check(duplicate.computeStatus() == AnchorStatus.DUPLICATE, "second anchor reports DUPLICATE");
            check(duplicate.getForcedChunks().isEmpty(), "duplicate anchor holds zero forced chunk tickets");
            check(
                    !level.getBlockState(duplicate.getBlockPos()).getValue(NetworkAnchorBlock.LIT),
                    "duplicate anchor is not LIT");
            check(
                    controller.getNetwork().getAnchorDrain() == expectedDrain3,
                    "duplicate anchor does not double-charge anchor energy drain");

            // Remove the duplicate anchor and verify primary stays unaffected.
            level.setBlock(secondAnchorPos, Blocks.AIR.defaultBlockState(), 3);
            NetworkGraph.rebuildNetwork(level, ORIGIN, controller.getNetwork());
            controller.serverTick();
            anchor.serverTick();
            check(
                    anchor.computeStatus() == AnchorStatus.ACTIVE && anchor.getForcedChunks().size() == 3,
                    "breaking duplicate anchor leaves primary anchor active with all 3 chunks");

            // (g) Toggling overlay updates overlayEnabled via menu and persists across NBT save/load.
            check(!anchor.isOverlayEnabled(), "overlay starts disabled by default");
            FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "AnchorTester"));
            player.setPos(primaryAnchorPos.getX() + 0.5, primaryAnchorPos.getY(), primaryAnchorPos.getZ() + 1.5);
            NetworkAnchorMenu menu = new NetworkAnchorMenu(77, player.getInventory(), anchor);
            check(
                    menu.getStatus() == AnchorStatus.ACTIVE
                            && menu.getLoadedChunksTotal() == 3
                            && menu.getNetworkChunksTotal() == 3
                            && menu.getLoadedChunksInDim() == 3
                            && menu.getLoadedChunksOtherDims() == 0
                            && menu.getAnchorRawDrain() == expectedDrain3
                            && !menu.isOverlayEnabled(),
                    "NetworkAnchorMenu reports accurate initial status, chunk breakdown, drain, and overlay state");

            menu.handleToggleOverlay(new AnchorToggleOverlayPayload(menu.containerId, primaryAnchorPos), player);
            check(anchor.isOverlayEnabled() && menu.isOverlayEnabled(), "toggle payload enables overlay on server");

            var savedTag = anchor.saveCustomOnly(level.registryAccess());
            NetworkAnchorBlockEntity restored =
                    new NetworkAnchorBlockEntity(primaryAnchorPos, level.getBlockState(primaryAnchorPos));
            restored.loadWithComponents(
                    TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), savedTag));
            check(
                    restored.getAnchorId().equals(anchor.getAnchorId())
                            && restored.isOverlayEnabled()
                            && restored.getForcedChunks().size() == 3,
                    "anchor NBT save/load preserves UUID, overlayEnabled, and forced chunk list");

            menu.handleToggleOverlay(new AnchorToggleOverlayPayload(menu.containerId, primaryAnchorPos), player);
            check(!anchor.isOverlayEnabled() && !menu.isOverlayEnabled(), "second toggle payload disables overlay");

            // (f) Breaking the anchor releases all tickets cleanly.
            level.setBlock(primaryAnchorPos, Blocks.AIR.defaultBlockState(), 3);
            check(anchor.getForcedChunks().isEmpty(), "breaking anchor clears tracked forced chunks");
            check(
                    !isChunkForcedByAnchor(chunk0) && !isChunkForcedByAnchor(chunk1) && !isChunkForcedByAnchor(chunk2),
                    "breaking anchor releases all chunk tickets from TicketStorage");
            check(
                    ForcedChunkManager.hasForcedChunks(level) == baselineHasForced,
                    "NeoForge ForcedChunkManager returns to exact baseline after anchor removal");
        } finally {
            clearFixtureArea();
        }
    }

    private void clearFixtureArea() {
        for (BlockPos pos : BlockPos.betweenClosed(ORIGIN.offset(-1, -1, -1), ORIGIN.offset(34, 1, 2))) {
            level.getChunkAt(pos);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
    }
}
