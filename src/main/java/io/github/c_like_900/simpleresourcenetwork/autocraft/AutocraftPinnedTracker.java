package io.github.c_like_900.simpleresourcenetwork.autocraft;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight server-side tracker for player-pinned autocraft HUD cards (max 3 per player). Ticks at 2 Hz only for
 * players with active pins, automatically notifies completion when a job finishes, and cleans up on logout.
 */
public final class AutocraftPinnedTracker {
    private static final int SYNC_INTERVAL_TICKS = 10;

    private record PinnedRef(
            ResourceKey<Level> dimension, BlockPos controllerPos, int jobId, ItemStack cachedOutput, int cachedTotal) {}

    private static final Map<UUID, List<PinnedRef>> PLAYER_PINS = new ConcurrentHashMap<>();
    private static boolean eventsRegistered;
    private static int tickCounter;

    private AutocraftPinnedTracker() {}

    public static void registerEvents() {
        if (!eventsRegistered) {
            eventsRegistered = true;
            NeoForge.EVENT_BUS.addListener(AutocraftPinnedTracker::onServerTick);
            NeoForge.EVENT_BUS.addListener(AutocraftPinnedTracker::onPlayerLoggedOut);
        }
    }

    public static void clearAll() {
        PLAYER_PINS.clear();
    }

    public static void setPin(ServerPlayer player, ResourceNetwork network, int jobId, boolean pin) {
        if (player == null) {
            return;
        }
        List<PinnedRef> list = PLAYER_PINS.computeIfAbsent(player.getUUID(), k -> new ArrayList<>());
        if (!pin) {
            list.removeIf(r -> r.jobId() == jobId);
            if (list.isEmpty()) {
                PLAYER_PINS.remove(player.getUUID());
            }
            pushSync(player);
            return;
        }
        if (network == null || network.getLevel() == null || network.getControllerPos() == null) {
            return;
        }
        List<ActiveCraftRecord> active = network.getActiveCraftJobs();
        ActiveCraftRecord match = null;
        for (ActiveCraftRecord rec : active) {
            if (rec.jobId() == jobId) {
                match = rec;
                break;
            }
        }
        if (match == null) {
            return;
        }
        list.removeIf(r -> r.jobId() == jobId);
        while (list.size() >= SyncPinnedCraftsPayload.MAX_PINNED) {
            list.removeFirst();
        }
        list.add(
                new PinnedRef(
                        network.getLevel().dimension(),
                        network.getControllerPos().immutable(),
                        jobId,
                        match.rootOutput().copy(),
                        match.rootTotal()));
        pushSync(player);
    }

    private static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        PLAYER_PINS.remove(event.getEntity().getUUID());
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        if (PLAYER_PINS.isEmpty() || ++tickCounter % SYNC_INTERVAL_TICKS != 0) {
            return;
        }
        MinecraftServer server = event.getServer();
        for (UUID uuid : List.copyOf(PLAYER_PINS.keySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null) {
                PLAYER_PINS.remove(uuid);
                continue;
            }
            pushSync(player);
        }
    }

    public static void pushSync(ServerPlayer player) {
        if (player == null || player.connection == null) {
            return;
        }
        List<PinnedRef> refs = PLAYER_PINS.get(player.getUUID());
        if (refs == null || refs.isEmpty()) {
            PacketDistributor.sendToPlayer(player, new SyncPinnedCraftsPayload(List.of()));
            return;
        }
        MinecraftServer server = player.level().getServer();
        if (server == null) {
            return;
        }
        List<SyncPinnedCraftsPayload.PinnedCraftEntry> out = new ArrayList<>(refs.size());
        Iterator<PinnedRef> it = refs.iterator();
        while (it.hasNext()) {
            PinnedRef ref = it.next();
            ServerLevel targetLevel = server.getLevel(ref.dimension());
            if (targetLevel == null
                    || !targetLevel.isLoaded(ref.controllerPos())
                    || !(targetLevel.getBlockEntity(ref.controllerPos()) instanceof ControllerBlockEntity ctrl)) {
                it.remove();
                continue;
            }
            ResourceNetwork net = ctrl.getNetwork();
            List<ActiveCraftRecord> records = net == null ? List.of() : net.getActiveCraftJobs();
            ItemStack rootOut = ref.cachedOutput();
            int total = ref.cachedTotal();
            int remaining = 0;
            int steps = 0;
            int worstStatus = ActiveCraftRecord.STATUS_ACTIVE;
            boolean found = false;
            for (ActiveCraftRecord rec : records) {
                if (rec.jobId() != ref.jobId()) {
                    continue;
                }
                if (!found) {
                    found = true;
                    rootOut = rec.rootOutput().copy();
                    total = rec.rootTotal();
                    remaining = rec.rootRemaining();
                }
                steps++;
                if (rec.status() == ActiveCraftRecord.STATUS_WAITING_RESOURCES) {
                    worstStatus = ActiveCraftRecord.STATUS_WAITING_RESOURCES;
                } else if (worstStatus != ActiveCraftRecord.STATUS_WAITING_RESOURCES
                        && rec.status() == ActiveCraftRecord.STATUS_WAITING_MACHINE) {
                    worstStatus = ActiveCraftRecord.STATUS_WAITING_MACHINE;
                } else if (worstStatus == ActiveCraftRecord.STATUS_ACTIVE
                        && rec.status() == ActiveCraftRecord.STATUS_PROCESSING_MACHINE) {
                    worstStatus = ActiveCraftRecord.STATUS_PROCESSING_MACHINE;
                }
            }
            if (!found) {
                // Emit one final completion card so the client overlay shows a crisp green "Готово!" toast!
                out.add(
                        new SyncPinnedCraftsPayload.PinnedCraftEntry(
                                ref.jobId(), rootOut, Math.max(1, total), 0, ActiveCraftRecord.STATUS_ACTIVE, 0, true));
                it.remove();
            } else {
                out.add(
                        new SyncPinnedCraftsPayload.PinnedCraftEntry(
                                ref.jobId(),
                                rootOut,
                                Math.max(1, total),
                                Math.max(0, remaining),
                                worstStatus,
                                steps,
                                false));
            }
        }
        if (refs.isEmpty()) {
            PLAYER_PINS.remove(player.getUUID());
        }
        PacketDistributor.sendToPlayer(player, new SyncPinnedCraftsPayload(out));
    }
}
