package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.block.ExportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.block.ImportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ExportBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ImportBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternStep;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlock;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorFeature;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorSettings;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.processing.ProcessingEndpoint;
import io.github.c_like_900.simpleresourcenetwork.processing.ProcessingInteractions;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Real ChunkMap save/unload/promotion, plus a fixture deliberately carried into the next server process. */
final class ChunkLifecycleChecks {
    private static final BlockPos ROOT = new BlockPos(32770, 160, 32770);
    private static final BlockPos PEER = ROOT.east(1024);
    private static final BlockPos CRAFTER = PEER.east(2);
    private static final BlockPos MACHINE = PEER.east(3);
    private static final BlockPos STOCK = PEER.south(2);
    private static final BlockPos MONITOR = PEER.north();
    private static final BlockPos MARKER = ROOT.south(3);
    private static final BlockPos BORDER_CRAFTER = new BlockPos(32783, 160, 32776);
    private static final int TIMEOUT_TICKS = 1200;
    private static final MonitorSettings SETTINGS =
            new MonitorSettings(
                    List.of(
                            new MonitorSettings.Widget(
                                    MonitorSettings.ITEM,
                                    MonitorSettings.BAR,
                                    "minecraft:diamond",
                                    "После выгрузки",
                                    117)),
                    175);

    private enum Phase {
        PEER_UNLOAD,
        COMPLETE_CYCLES,
        CANCEL_PEER_UNLOAD,
        ALL_UNLOAD
    }

    private final MinecraftServer server;
    private final ServerLevel level;
    private final IntConsumer success;
    private final Consumer<Throwable> failure;
    private final Consumer<ServerTickEvent.Post> listener = this::tick;
    private final Set<Long> originalForcedChunks;
    private ControllerBlockEntity controller;
    private ResourceNetwork network;
    private WirelessTransceiverBlockEntity rootRelay;
    private CrafterBlockEntity oldCrafter;
    private WirelessTransceiverBlockEntity oldPeer;
    private MonitorBlockEntity oldMonitor;
    private Phase phase = Phase.PEER_UNLOAD;
    private int ticks;
    private int checks;
    private int completedCycles;
    private boolean finished;
    private final String snapshotRun = Long.toString(System.currentTimeMillis());
    private int snapshotIndex;

    private ChunkLifecycleChecks(MinecraftServer server, IntConsumer success, Consumer<Throwable> failure) {
        this.server = server;
        this.level = server.overworld();
        this.success = success;
        this.failure = failure;
        this.originalForcedChunks = Set.copyOf(level.getChunkSource().getForceLoadedChunks());
    }

    static void start(MinecraftServer server, IntConsumer success, Consumer<Throwable> failure) {
        var suite = new ChunkLifecycleChecks(server, success, failure);
        try {
            suite.setup();
            NeoForge.EVENT_BUS.addListener(suite.listener);
        } catch (Throwable problem) {
            suite.finish(problem);
        }
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Chunk lifecycle: " + message);
        }
    }

    private void hold(BlockPos pos, boolean loaded) {
        if (loaded) {
            level.getChunkSource()
                    .addTicketWithRadius(TicketType.PLAYER_LOADING, new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4), 0);
        } else {
            level.getChunkSource()
                    .removeTicketWithRadius(
                            TicketType.PLAYER_LOADING, new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4), 0);
        }
    }

    private void setup() {
        hold(ROOT, true);
        hold(PEER, true);
        level.getChunkAt(ROOT);
        level.getChunkAt(PEER);
        if (level.getBlockState(MARKER).is(Blocks.DIAMOND_BLOCK)) {
            snapshot("previous-ready-before-restart-verification");
            verifyPrepared("actual server restart", false);
        } else if (level.getBlockState(MARKER).is(Blocks.EMERALD_BLOCK)) {
            // Preserve evidence before resetting a synthetic fixture that did not finish its previous process.
            snapshot("previous-incomplete-before-reset");
        }
        for (BlockPos origin : List.of(ROOT, PEER)) {
            for (BlockPos point : BlockPos.betweenClosed(origin.offset(-1, 0, -1), origin.offset(12, 1, 10))) {
                level.setBlock(point, Blocks.AIR.defaultBlockState(), 2);
            }
        }
        controller = (ControllerBlockEntity) place(ROOT, ModBlocks.CONTROLLER.get().defaultBlockState());
        rootRelay =
                (WirelessTransceiverBlockEntity)
                        place(ROOT.east(), ModBlocks.DIMENSIONAL_TRANSCEIVER.get().defaultBlockState());
        oldPeer =
                (WirelessTransceiverBlockEntity)
                        place(PEER, ModBlocks.DIMENSIONAL_TRANSCEIVER.get().defaultBlockState());
        place(PEER.east(), ModBlocks.CABLE.get().defaultBlockState());
        oldCrafter =
                (CrafterBlockEntity)
                        place(
                                CRAFTER,
                                ModBlocks.CRAFTER
                                        .get()
                                        .defaultBlockState()
                                        .setValue(CrafterBlock.FACING, Direction.EAST));
        place(MACHINE, Blocks.BARREL.defaultBlockState());
        place(
                PEER.south(),
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.SOUTH));
        place(STOCK, Blocks.BARREL.defaultBlockState());
        oldMonitor =
                (MonitorBlockEntity)
                        place(
                                MONITOR,
                                MonitorFeature.BLOCK
                                        .get()
                                        .defaultBlockState()
                                        .setValue(MonitorBlock.FACING, Direction.NORTH));
        place(
                BORDER_CRAFTER,
                ModBlocks.CRAFTER.get().defaultBlockState().setValue(CrafterBlock.FACING, Direction.EAST));
        place(
                BORDER_CRAFTER.north(),
                ModBlocks.IMPORT_BUS.get().defaultBlockState().setValue(ImportBusBlock.FACING, Direction.EAST));
        place(
                BORDER_CRAFTER.south(),
                ModBlocks.EXPORT_BUS.get().defaultBlockState().setValue(ExportBusBlock.FACING, Direction.EAST));
        rootRelay.setUpgradeLevel(3);
        oldPeer.setUpgradeLevel(2);
        check(WirelessTransceiverBlockEntity.linkBidirectional(rootRelay, oldPeer), "remote dimensional pair links");
        controller.getEnergyStorage().setEnergyDirectly(50_000);
        network = controller.getNetwork();
        NetworkGraph.rebuildNetwork(level, ROOT, network);
        network.setActive(true);
        ItemStack mutable = new ItemStack(Items.IRON_INGOT, 3);
        var keys = new HashMap<ResourceNetwork.ItemKey, Integer>();
        var frozen = new ResourceNetwork.ItemKey(mutable);
        keys.put(frozen, 3);
        mutable.shrink(3);
        frozen.stack().shrink(1);
        check(
                keys.getOrDefault(new ResourceNetwork.ItemKey(new ItemStack(Items.IRON_INGOT)), 0) == 3,
                "consuming a reserved stack or its key sample cannot invalidate inventory hash keys");
        check(
                oldCrafter.getNetwork() == network && oldMonitor.getNetwork() == network,
                "loaded peer exposes real storage, crafter and monitor");
        oldMonitor.serverTick();
        check(
                oldMonitor.updateSettings(SETTINGS, oldMonitor.getSettingsRevision()),
                "monitor accepts persistent settings");
        stock().setItem(0, new ItemStack(Items.IRON_INGOT, 8));
        ItemStack template = new ItemStack(ModItems.CRAFTING_PATTERN.get());
        CraftingPatternItem.setPatternData(template, pattern());
        oldCrafter.getPatternInventory().setStackInSlot(0, template);
        check(network.requestCraft(pattern(), 6), "first root order schedules three cycles");
        check(
                network.requestCraft(pattern(), 2) && oldCrafter.getJobQueue().size() == 1,
                "second root order queues independently on the same crafter");
        oldCrafter.serverTick();
        check(
                inputCursor(oldCrafter) == 1 && count(machine(), Items.IRON_INGOT) == 1,
                "first ordered input commits before the actual chunk save");
        check(
                memoryCount(oldCrafter) == 1 && count(stock(), Items.IRON_INGOT) == 6,
                "exactly one cycle is split between machine and reserved memory");
        check(
                network.getActiveJobsMap().get(1).rootTotal == 6 && network.getActiveJobsMap().get(2).rootTotal == 2,
                "controller owns two distinct original root totals");
        snapshot("first-peer-before-unload");
        hold(PEER, false);
        System.out.println("SRN_CHUNK_LIFECYCLE awaiting actual remote chunk unload");
    }

    private BlockEntity place(BlockPos pos, BlockState state) {
        level.setBlock(pos, state, 3);
        return level.getBlockEntity(pos);
    }

    private static PatternData pattern() {
        return new PatternData(
                List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_INGOT)),
                List.of(new ItemStack(Items.DIAMOND, 2)),
                true,
                List.of(new PatternStep(PatternStep.Mode.INSERT, true, false, PatternStep.AUTO), PatternStep.DEFAULT));
    }

    private Container stock() {
        return (Container) level.getBlockEntity(STOCK);
    }

    private Container machine() {
        return (Container) level.getBlockEntity(MACHINE);
    }

    private CrafterBlockEntity crafter() {
        return (CrafterBlockEntity) level.getBlockEntity(CRAFTER);
    }

    private static int count(Container inventory, Item item) {
        int result = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (inventory.getItem(slot).is(item)) {
                result += inventory.getItem(slot).getCount();
            }
        }
        return result;
    }

    private int inputCursor(CrafterBlockEntity crafter) {
        return crafter.saveCustomOnly(level.registryAccess()).getIntOr("ProcessingInput", -1);
    }

    private int memoryCount(CrafterBlockEntity crafter) {
        CompoundTag saved = crafter.saveCustomOnly(level.registryAccess());
        int total = 0;
        for (int i = 0; i < saved.getIntOr("MemoryBufferSize", 0); i++) {
            total += saved.getCompoundOrEmpty("Memory_" + i).getIntOr("count", 1);
        }
        return total;
    }

    private static String inventorySummary(Container inventory) {
        var result = new StringBuilder();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty()) {
                if (!result.isEmpty()) {
                    result.append(", ");
                }
                result.append(slot).append('=').append(stack);
            }
        }
        return result.isEmpty() ? "empty" : result.toString();
    }

    /** Full NBT and compact slot ownership snapshots remain inside the isolated smoke run's Temp ChatGPT folder. */
    private void snapshot(String stage) {
        var details =
                new StringBuilder("stage=")
                        .append(stage)
                        .append("\nphase=")
                        .append(phase)
                        .append("\nticks=")
                        .append(ticks)
                        .append("\nrootLoaded=")
                        .append(level.isLoaded(ROOT))
                        .append("\npeerLoaded=")
                        .append(level.isLoaded(PEER))
                        .append('\n');
        String stockSummary = "unloaded";
        for (BlockPos pos : List.of(ROOT, ROOT.east(), PEER, CRAFTER, MACHINE, STOCK, MONITOR, MARKER)) {
            details.append("\nposition=").append(pos.toShortString()).append('\n');
            if (!level.isLoaded(pos)) {
                details.append("unloaded\n");
                continue;
            }
            details.append("state=").append(level.getBlockState(pos)).append('\n');
            BlockEntity entity = level.getBlockEntity(pos);
            if (entity instanceof Container container) {
                String inventory = inventorySummary(container);
                details.append("slots=").append(inventory).append('\n');
                if (pos.equals(STOCK)) {
                    stockSummary = inventory;
                }
            }
            if (entity != null) {
                details.append("nbt=").append(entity.saveWithoutMetadata(level.registryAccess())).append('\n');
            }
        }
        Path runDirectory = Path.of("").toAbsolutePath();
        Path directory =
                runDirectory.getFileName().toString().equals("server-smoke")
                        ? runDirectory.getParent().resolve("chunk-lifecycle-snapshots")
                        : runDirectory.resolve("Temp ChatGPT").resolve("chunk-lifecycle-snapshots");
        Path target = directory.resolve(snapshotRun + "-" + (++snapshotIndex) + "-" + stage + ".txt");
        try {
            Files.createDirectories(directory);
            Files.writeString(target, details);
        } catch (IOException failedSnapshot) {
            throw new UncheckedIOException(failedSnapshot);
        }
        System.out.println("SRN_CHUNK_SNAPSHOT " + stage + " stock=[" + stockSummary + "] file=" + target);
    }

    private void tick(ServerTickEvent.Post event) {
        if (finished || event.getServer() != server) {
            return;
        }
        try {
            if (++ticks > TIMEOUT_TICKS) {
                throw new AssertionError(
                        "Chunk lifecycle timed out in "
                                + phase
                                + "; rootLoaded="
                                + level.isLoaded(ROOT)
                                + ", peerLoaded="
                                + level.isLoaded(PEER)
                                + ", removedCrafter="
                                + oldCrafter.isRemoved());
            }
            switch (phase) {
                case PEER_UNLOAD -> pollPeerUnload();
                case COMPLETE_CYCLES -> completeCycles();
                case CANCEL_PEER_UNLOAD -> pollCancellationUnload();
                case ALL_UNLOAD -> pollAllUnload();
            }
        } catch (Throwable problem) {
            finish(problem);
        }
    }

    private void pollPeerUnload() {
        if (level.isLoaded(PEER) || !oldCrafter.isRemoved() || level.isLoaded(BORDER_CRAFTER.east())) {
            return;
        }
        check(level.isLoaded(ROOT), "controller chunk remains loaded while its remote crafter unloads");
        snapshot("first-peer-unloaded");
        rootRelay.reconcileLinks();
        NetworkGraph.rebuildNetwork(level, ROOT, network);
        network.setActive(true);
        for (int repeat = 0; repeat < 20; repeat++) {
            network.getActiveCraftJobs();
            network.getAllStoredItems();
            rootRelay.resolveTargets(server);
            NetworkGraph.findControllerAndRebuild(level, PEER);
        }
        check(
                network.getActiveJobsMap().get(1).rootTotal == 6 && network.getActiveJobsMap().get(2).rootTotal == 2,
                "terminal sampling cannot erase unloaded root job metadata");
        check(
                network.getStoredCount(new ItemStack(Items.IRON_INGOT)) == 0
                        && network.extractItem(new ItemStack(Items.IRON_INGOT), 1, false).isEmpty()
                        && network.insertItem(new ItemStack(Items.GOLD_INGOT, 3), false).getCount() == 3,
                "unloaded storage cannot be counted, extracted or receive items");
        check(
                rootRelay.hasTarget(level.dimension(), PEER) && rootRelay.resolveTargets(server).isEmpty(),
                "unloaded reciprocal relay remains recorded and unavailable");
        CrafterBlockEntity border = (CrafterBlockEntity) level.getBlockEntity(BORDER_CRAFTER);
        check(!border.hasConnectedMachineFor(pattern()), "processing lookup skips an unloaded neighbor");
        check(
                !border.hasConnectedMachineFor(
                        new PatternData(List.of(new ItemStack(Items.IRON_INGOT)), new ItemStack(Items.IRON_NUGGET))),
                "vanilla crafter lookup skips every unloaded neighbor");
        for (int tick = 0; tick < 21; tick++) {
            border.serverTick();
        }
        var importer = (ImportBusBlockEntity) level.getBlockEntity(BORDER_CRAFTER.north());
        var exporter = (ExportBusBlockEntity) level.getBlockEntity(BORDER_CRAFTER.south());
        importer.setNetwork(network);
        exporter.setNetwork(network);
        for (int tick = 0; tick < 25; tick++) {
            importer.serverTick();
            exporter.serverTick();
        }
        var missingProvider = new ProcessingEndpoint(level, BORDER_CRAFTER.east(), BORDER_CRAFTER, Direction.EAST);
        check(
                ProcessingInteractions.inventory(missingProvider) == null,
                "cached processing endpoints require their provider chunk to remain loaded");
        var blocked =
                ProcessingInteractions.click(
                        missingProvider,
                        new ItemStack(Items.IRON_INGOT),
                        new PatternStep(PatternStep.Mode.RIGHT_CLICK, false, false, PatternStep.AUTO));
        ProcessingInteractions.pulse(missingProvider);
        check(
                blocked.delivered() == 0 && blocked.returned().getFirst().getCount() == 1,
                "unloaded provider actions preserve the offered item and skip fake-player interaction");
        ResourceNetwork unavailableRoot = new ResourceNetwork(level, PEER);
        NetworkGraph.rebuildNetwork(level, PEER, unavailableRoot);
        check(
                !unavailableRoot.isActive() && !level.isLoaded(PEER) && !level.isLoaded(BORDER_CRAFTER.east()),
                "graph, bus, interaction and idle output queries never force-load absent chunks");
        hold(PEER, true);
        level.getChunkAt(PEER);
        check(
                crafter() != oldCrafter
                        && level.getBlockEntity(PEER) != oldPeer
                        && level.getBlockEntity(MONITOR) != oldMonitor,
                "ChunkMap reload creates fresh crafter, relay and monitor block entities");
        NetworkGraph.rebuildNetwork(level, ROOT, network);
        network.setActive(true);
        check(
                inputCursor(crafter()) == 1
                        && memoryCount(crafter()) == 1
                        && count(machine(), Items.IRON_INGOT) == 1
                        && count(stock(), Items.IRON_INGOT) == 6,
                "actual peer reload preserves ordered cursor and each physical/reserved input exactly once");
        check(
                crafter().getJobQueue().size() == 1 && crafter().getCurrentJobId() == 1,
                "active and queued orders survive remote chunk reload");
        check(
                ((MonitorBlockEntity) level.getBlockEntity(MONITOR)).getSettings().equals(SETTINGS),
                "monitor label, target and scale survive actual chunk reload");
        var reloadedPeer = (WirelessTransceiverBlockEntity) level.getBlockEntity(PEER);
        check(
                reloadedPeer.getLinkCapacity() == 8
                        && reloadedPeer.hasTarget(level.dimension(), ROOT.east())
                        && controller.getDevelopmentLevel(DevelopmentAttribute.RELAY_CONNECTIONS) == 3
                        && rootRelay.resolveTargets(server).size() == 1,
                "relay development and reciprocal links recover without relinking");
        snapshot("first-peer-reloaded");
        phase = Phase.COMPLETE_CYCLES;
        System.out.println("SRN_CHUNK_LIFECYCLE peer reloaded; finishing ordered cycles");
    }

    private void completeCycles() {
        network.setActive(true);
        for (int tick = 0; tick < 41; tick++) {
            crafter().serverTick();
        }
        if (count(machine(), Items.IRON_INGOT) > 0) {
            check(
                    count(machine(), Items.IRON_INGOT) <= 2,
                    "resuming an ordered cursor never repeats an already committed input");
        }
        if (count(machine(), Items.IRON_INGOT) == 2) {
            completedCycles++;
            machine().clearContent();
            machine().setItem(0, new ItemStack(Items.DIAMOND, 2));
        }
        if (crafter().isBusy() || !crafter().getJobQueue().isEmpty()) {
            return;
        }
        check(
                completedCycles == 4
                        && count(stock(), Items.IRON_INGOT) == 0
                        && count(stock(), Items.DIAMOND) == 8
                        && memoryCount(crafter()) == 0,
                "all four resumed cycles conserve eight real inputs and eight machine-produced outputs");
        network.getActiveCraftJobs();
        check(network.getActiveJobsMap().isEmpty(), "completed loaded orders release their metadata");
        snapshot("completed-four-cycles-before-restock");
        // Generated diamonds may occupy any slot, including the one that originally held input iron.
        check(
                network.insertItem(new ItemStack(Items.IRON_INGOT, 6), false).isEmpty(),
                "restocking inserts all six real inputs without replacing an occupied output slot");
        check(
                count(stock(), Items.IRON_INGOT) == 6 && count(stock(), Items.DIAMOND) == 8,
                "restocking itself preserves all eight completed diamonds before any unload begins");
        snapshot("restocked-without-overwrite");
        check(network.requestCraft(pattern(), 10), "next root order is prepared for full unload and restart");
        for (int tick = 0; tick < 41 && inputCursor(crafter()) == 0; tick++) {
            crafter().serverTick();
        }
        check(
                inputCursor(crafter()) == 1 && memoryCount(crafter()) == 1 && count(machine(), Items.IRON_INGOT) == 1,
                "restart fixture stops between its two ordered inputs");
        check(
                network.requestCraft(pattern(), 2) && crafter().getJobQueue().size() == 1,
                "a second queued order is prepared for cancellation while its chunk is absent");
        check(
                count(stock(), Items.IRON_INGOT) == 4 && count(stock(), Items.DIAMOND) == 8,
                "preparing the restart reserves exactly two new inputs while retaining all eight completed outputs");
        level.setBlock(MARKER, Blocks.EMERALD_BLOCK.defaultBlockState(), 2);
        oldCrafter = crafter();
        snapshot("restart-prepared-before-peer-unload");
        hold(PEER, false);
        phase = Phase.CANCEL_PEER_UNLOAD;
    }

    private void pollCancellationUnload() {
        if (level.isLoaded(PEER) || !oldCrafter.isRemoved()) {
            return;
        }
        snapshot("second-peer-unloaded-before-cancellation");
        check(
                network.cancelJob(4) && network.getActiveJobsMap().get(4).cancelled,
                "cancelling an unloaded order retains its deferred cancellation owner");
        check(!level.isLoaded(PEER), "cancelling an unloaded order does not fetch its chunk");
        snapshot("second-peer-unloaded-after-cancellation");
        hold(ROOT, false);
        phase = Phase.ALL_UNLOAD;
        System.out.println("SRN_CHUNK_LIFECYCLE awaiting actual controller and peer unload");
    }

    private void pollAllUnload() {
        if (level.isLoaded(ROOT) || level.isLoaded(PEER) || !controller.isRemoved() || !oldCrafter.isRemoved()) {
            return;
        }
        check(
                !network.isActive() && network.getAllStoredItems().isEmpty(),
                "unloading the controller invalidates every stale network reference");
        snapshot("both-unloaded");
        hold(ROOT, true);
        hold(PEER, true);
        level.getChunkAt(ROOT);
        level.getChunkAt(PEER);
        check(
                level.getBlockEntity(ROOT) != controller && crafter() != oldCrafter,
                "complete chunk reload creates fresh controller and crafter owners");
        snapshot("both-reloaded-before-verification");
        verifyPrepared("complete controller and crafter chunk unload/reload", true);
        var reloaded = (ControllerBlockEntity) level.getBlockEntity(ROOT);
        NetworkGraph.rebuildNetwork(level, ROOT, reloaded.getNetwork());
        reloaded.getNetwork().setActive(true);
        crafter().serverTick();
        check(
                crafter().getJobQueue().isEmpty()
                        && crafter().getCurrentJobId() == 3
                        && reloaded.getNetwork().getActiveJobsMap().size() == 1,
                "saved cancellation removes only its queued order before any processing step can resume");
        var records = reloaded.getNetwork().getActiveCraftJobs();
        check(
                !records.isEmpty() && records.stream().allMatch(record -> record.rootTotal() == 10),
                "sampling a restored job retains its requested root total rather than the current subtask");
        check(
                originalForcedChunks.equals(Set.copyOf(level.getChunkSource().getForceLoadedChunks())),
                "network activity adds no force-loaded chunk tickets");
        verifyPrepared("verified fixture before actual server restart", false);
        // Only a completely verified fixture is eligible for the next process's restart assertions.
        level.setBlock(MARKER, Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
        snapshot("ready-for-server-restart");
        finish(null);
    }

    private void verifyPrepared(String context, boolean pendingCancellation) {
        check(level.getBlockEntity(ROOT) instanceof ControllerBlockEntity, context + ": controller survives");
        var restored = (ControllerBlockEntity) level.getBlockEntity(ROOT);
        var jobs = restored.getNetwork().getActiveJobsMap();
        check(
                jobs.size() == (pendingCancellation ? 2 : 1)
                        && jobs.get(3) != null
                        && jobs.get(3).rootTotal == 10
                        && jobs.get(3).rootRemaining == 10
                        && restored.getNetwork().getNextJobId() == 5,
                context + ": root ID, total, remaining and next allocator ID survive load-before-setLevel");
        if (pendingCancellation) {
            check(
                    jobs.get(4) != null && jobs.get(4).cancelled && jobs.get(4).participants.size() == 1,
                    context + ": unloaded cancellation and its pending owner survive controller unload");
        }
        check(
                jobs.get(3).participants.size() == 1 && !jobs.get(3).getTakenResourceRecords().isEmpty(),
                context + ": participant positions and already reserved resource history persist");
        check(
                crafter().getCurrentJobId() == 3
                        && crafter().getRemainingCount() == 5
                        && inputCursor(crafter()) == 1
                        && memoryCount(crafter()) == 1
                        && crafter().getJobQueue().size() == (pendingCancellation ? 1 : 0),
                context + ": ordered job owner, count, cursor and reserved memory survive");
        check(
                count(stock(), Items.IRON_INGOT) == 4
                        && count(stock(), Items.DIAMOND) == 8
                        && count(machine(), Items.IRON_INGOT) == 1,
                context + ": each physical item remains in exactly its saved owner");
        check(
                ((MonitorBlockEntity) level.getBlockEntity(MONITOR)).getSettings().equals(SETTINGS),
                context + ": monitor settings persist");
        var a = (WirelessTransceiverBlockEntity) level.getBlockEntity(ROOT.east());
        var b = (WirelessTransceiverBlockEntity) level.getBlockEntity(PEER);
        check(
                restored.getDevelopmentLevel(DevelopmentAttribute.RELAY_CONNECTIONS) == 3
                        && a.getLinkCapacity() == 8
                        && b.getLinkCapacity() == 8
                        && a.hasTarget(level.dimension(), PEER)
                        && b.hasTarget(level.dimension(), ROOT.east()),
                context + ": both relay endpoints and progression survive");
    }

    private void finish(Throwable problem) {
        if (finished) {
            return;
        }
        finished = true;
        if (problem != null) {
            try {
                snapshot("failure-" + phase.name().toLowerCase(java.util.Locale.ROOT));
            } catch (Throwable snapshotFailure) {
                problem.addSuppressed(snapshotFailure);
            }
        }
        NeoForge.EVENT_BUS.unregister(listener);
        hold(ROOT, false);
        hold(PEER, false);
        if (problem == null) {
            success.accept(checks);
        } else {
            failure.accept(problem);
        }
    }
}
