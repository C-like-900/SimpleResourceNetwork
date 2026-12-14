package io.github.c_like_900.simpleresourcenetwork.pipe;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Block entity backing all 8 logistic pipe variants. Stores per-face Wrench disconnects, per-(face, channel) routing
 * and filter configs, round-robin cursors, and optional controller network sync for progression scaling.
 */
public final class LogisticPipeBlockEntity extends BlockEntity {
    public enum ArmAccent {
        NONE,
        EXTRACT,
        PULL,
        NETWORK_SYNC
    }

    private final Set<Direction> disconnectedSides = EnumSet.noneOf(Direction.class);
    private final Map<Direction, Map<PipeChannel, PipeChannelConfig>> configs = new EnumMap<>(Direction.class);
    private final Map<Direction, Map<PipeChannel, Integer>> roundRobinCursors = new EnumMap<>(Direction.class);
    private final Random random = new Random();

    private @Nullable ResourceNetwork syncedNetwork;
    private boolean clientSyncedToActiveNetwork;
    private int tickCount;
    private int revision;

    public LogisticPipeBlockEntity(BlockPos pos, BlockState state) {
        super(PipeFeature.BLOCK_ENTITY.get(), pos, state);
    }

    public PipeType getPipeType() {
        return getBlockState().getBlock() instanceof LogisticPipeBlock pipeBlock
                ? pipeBlock.getPipeType()
                : PipeType.ITEM;
    }

    public boolean isSideDisconnected(Direction side) {
        return disconnectedSides.contains(side);
    }

    public boolean toggleSideDisconnected(Direction side) {
        if (level == null || level.isClientSide() || side == null) {
            return false;
        }
        boolean nowDisconnected;
        if (disconnectedSides.contains(side)) {
            disconnectedSides.remove(side);
            nowDisconnected = false;
        } else {
            disconnectedSides.add(side);
            nowDisconnected = true;
        }
        revision++;
        setChanged();
        if (getBlockState().getBlock() instanceof LogisticPipeBlock block) {
            block.refreshConnections(level, worldPosition);
        }
        syncToClient();
        return nowDisconnected;
    }

    public void setSideDisconnected(Direction side, boolean disconnected) {
        if (level == null || level.isClientSide() || side == null) {
            return;
        }
        boolean changed = disconnected ? disconnectedSides.add(side) : disconnectedSides.remove(side);
        if (changed) {
            revision++;
            setChanged();
            if (getBlockState().getBlock() instanceof LogisticPipeBlock block) {
                block.refreshConnections(level, worldPosition);
            }
            syncToClient();
        }
    }

    public PipeChannelConfig getChannelConfig(Direction face, PipeChannel channel) {
        Map<PipeChannel, PipeChannelConfig> byChannel = configs.get(face);
        if (byChannel == null) {
            return PipeChannelConfig.DEFAULT;
        }
        return byChannel.getOrDefault(channel, PipeChannelConfig.DEFAULT);
    }

    public void setChannelConfig(Direction face, PipeChannel channel, PipeChannelConfig config) {
        if (face == null || channel == null || !getPipeType().supports(channel)) {
            return;
        }
        PipeChannelConfig sanitized = config == null ? PipeChannelConfig.DEFAULT : config;
        if (sanitized.isDefault()) {
            Map<PipeChannel, PipeChannelConfig> byChannel = configs.get(face);
            if (byChannel != null) {
                byChannel.remove(channel);
                if (byChannel.isEmpty()) {
                    configs.remove(face);
                }
            }
        } else {
            configs.computeIfAbsent(face, ignored -> new EnumMap<>(PipeChannel.class)).put(channel, sanitized);
        }
        revision++;
        setChanged();
        if (level != null && !level.isClientSide()) {
            LogisticPipeBlock.rebuildNearbyNetworks(level, worldPosition);
            syncToClient();
        }
    }

    public int countActiveDriverChannels() {
        int active = 0;
        for (Direction dir : Direction.values()) {
            if (isSideDisconnected(dir)) {
                continue;
            }
            Map<PipeChannel, PipeChannelConfig> byChannel = configs.get(dir);
            if (byChannel == null) {
                continue;
            }
            for (Map.Entry<PipeChannel, PipeChannelConfig> entry : byChannel.entrySet()) {
                if (getPipeType().supports(entry.getKey()) && entry.getValue().mode().isActiveDriver()) {
                    active++;
                }
            }
        }
        return active;
    }

    public @Nullable ResourceNetwork getSyncedNetwork() {
        return syncedNetwork;
    }

    public void setSyncedNetwork(@Nullable ResourceNetwork network) {
        boolean prevActive = hasActiveNetworkSync();
        this.syncedNetwork = network;
        boolean nowActive = hasActiveNetworkSync();
        if (prevActive != nowActive && level != null && !level.isClientSide()) {
            revision++;
            syncToClient();
        }
    }

    public boolean hasActiveNetworkSync() {
        if (level != null && level.isClientSide()) {
            return clientSyncedToActiveNetwork;
        }
        return syncedNetwork != null && syncedNetwork.isActive() && syncedNetwork.getController() != null;
    }

    public @Nullable ControllerBlockEntity getSyncedController() {
        if (!hasActiveNetworkSync() || syncedNetwork == null) {
            return null;
        }
        ControllerBlockEntity controller = syncedNetwork.getController();
        if (controller == null || controller.isRemoved()) {
            return null;
        }
        return controller;
    }

    public int getEffectiveSpeedLevel() {
        ControllerBlockEntity controller = getSyncedController();
        return controller == null ? 0 : controller.getDevelopmentLevel(DevelopmentAttribute.PIPE_SPEED);
    }

    public int getEffectiveThroughputLevel() {
        ControllerBlockEntity controller = getSyncedController();
        return controller == null ? 0 : controller.getDevelopmentLevel(DevelopmentAttribute.PIPE_THROUGHPUT);
    }

    public boolean isPullModeUnlocked() {
        ControllerBlockEntity controller = getSyncedController();
        return controller != null && controller.getDevelopmentLevel(DevelopmentAttribute.PIPE_PULL_MODE) > 0;
    }

    public boolean isSmartLogisticsUnlocked() {
        ControllerBlockEntity controller = getSyncedController();
        return controller != null && controller.getDevelopmentLevel(DevelopmentAttribute.PIPE_SMART_LOGISTICS) > 0;
    }

    public int getRevision() {
        return revision;
    }

    public boolean canPlayerUse(Player player) {
        return !isRemoved()
                && level != null
                && level.getBlockEntity(worldPosition) == this
                && player.distanceToSqr(
                                worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5)
                        <= 64.0;
    }

    /** Visual accent collar rendered on a pipe arm by LogisticPipeRenderer. */
    public ArmAccent getArmAccent(Direction face) {
        if (level == null || isSideDisconnected(face)) {
            return ArmAccent.NONE;
        }
        BlockState neighborState = level.getBlockState(worldPosition.relative(face));
        if (LogisticPipeBlock.isNetworkSyncNeighbor(neighborState)) {
            return hasActiveNetworkSync() ? ArmAccent.NETWORK_SYNC : ArmAccent.NONE;
        }
        Map<PipeChannel, PipeChannelConfig> byChannel = configs.get(face);
        if (byChannel == null || byChannel.isEmpty()) {
            return ArmAccent.NONE;
        }
        boolean hasExtract = false;
        boolean hasPull = false;
        for (PipeChannel channel : getPipeType().channels()) {
            PipeChannelConfig cfg = byChannel.get(channel);
            if (cfg == null) {
                continue;
            }
            if (cfg.mode() == PipeFaceMode.EXTRACT) {
                hasExtract = true;
            } else if (cfg.mode() == PipeFaceMode.PULL) {
                hasPull = true;
            }
        }
        if (hasPull) {
            return ArmAccent.PULL;
        }
        if (hasExtract) {
            return ArmAccent.EXTRACT;
        }
        return ArmAccent.NONE;
    }

    public void serverTick() {
        if (level == null || level.isClientSide() || isRemoved()) {
            return;
        }
        tickCount++;
        // Early-exit with near-zero cost on passive transit segments.
        if (configs.isEmpty()) {
            return;
        }
        int interval = PipeEnergyCalculator.intervalTicks(getEffectiveSpeedLevel());
        if (tickCount % interval != 0) {
            return;
        }

        int throughputLevel = getEffectiveThroughputLevel();
        boolean pullUnlocked = isPullModeUnlocked();
        boolean smartUnlocked = isSmartLogisticsUnlocked();
        boolean powered = level.hasNeighborSignal(worldPosition);
        ControllerBlockEntity controller = getSyncedController();

        for (Direction face : Direction.values()) {
            if (isSideDisconnected(face)) {
                continue;
            }
            Map<PipeChannel, PipeChannelConfig> byChannel = configs.get(face);
            if (byChannel == null || byChannel.isEmpty()) {
                continue;
            }
            BlockPos localTarget = worldPosition.relative(face);
            if (!level.isLoaded(localTarget)) {
                continue;
            }

            for (PipeChannel channel : getPipeType().channels()) {
                PipeChannelConfig cfg = byChannel.get(channel);
                if (cfg == null || !cfg.mode().isActiveDriver()) {
                    continue;
                }
                if (cfg.mode() == PipeFaceMode.PULL && !pullUnlocked) {
                    continue;
                }
                if (!cfg.redstone().allows(powered)) {
                    continue;
                }
                if (!PipeResourceAdapter.supportsChannel(level, localTarget, face.getOpposite(), channel)) {
                    continue;
                }
                long budget = PipeEnergyCalculator.transferAmount(channel, throughputLevel);
                if (budget <= 0L) {
                    continue;
                }
                if (cfg.mode() == PipeFaceMode.EXTRACT) {
                    runExtract(face, localTarget, channel, cfg, budget, smartUnlocked, controller);
                } else if (cfg.mode() == PipeFaceMode.PULL) {
                    runPull(face, localTarget, channel, cfg, budget, smartUnlocked, controller);
                }
            }
        }
    }

    private void runExtract(
            Direction face,
            BlockPos sourcePos,
            PipeChannel channel,
            PipeChannelConfig sourceCfg,
            long budget,
            boolean smartUnlocked,
            @Nullable ControllerBlockEntity controller) {
        List<PipeGraph.Endpoint> all = PipeGraph.findEndpoints(level, worldPosition, channel);
        List<PipeGraph.Endpoint> targets = new ArrayList<>();
        for (PipeGraph.Endpoint ep : all) {
            if (ep.targetPos().equals(sourcePos)) {
                continue;
            }
            if (ep.config().mode() == PipeFaceMode.PASSIVE) {
                targets.add(ep);
            }
        }
        if (targets.isEmpty()) {
            return;
        }
        List<PipeGraph.Endpoint> ordered = orderCandidates(face, channel, sourceCfg.routing(), targets, smartUnlocked);
        TerminalFilter srcNetFilter = resolveNetworkFilter(controller, sourceCfg, smartUnlocked);
        long remaining = budget;
        int chosenIndex = -1;
        for (int i = 0; i < ordered.size() && remaining > 0L; i++) {
            PipeGraph.Endpoint dst = ordered.get(i);
            TerminalFilter dstNetFilter = resolveNetworkFilter(controller, dst.config(), smartUnlocked);
            long moved =
                    PipeResourceAdapter.transfer(
                            level,
                            channel,
                            sourcePos,
                            face.getOpposite(),
                            sourceCfg,
                            srcNetFilter,
                            dst.targetPos(),
                            dst.accessSide(),
                            dst.config(),
                            dstNetFilter,
                            remaining,
                            smartUnlocked);
            if (moved > 0L) {
                remaining -= moved;
                if (chosenIndex < 0) {
                    chosenIndex = i;
                }
                // In ROUND_ROBIN, advance cursor after the first successful delivery and split fairly across targets.
                if (sourceCfg.routing() == PipeRoutingMode.ROUND_ROBIN) {
                    advanceRoundRobin(face, channel, targets.size());
                    break;
                }
            }
        }
        if (chosenIndex < 0 && sourceCfg.routing() == PipeRoutingMode.ROUND_ROBIN) {
            advanceRoundRobin(face, channel, targets.size());
        }
    }

    private void runPull(
            Direction face,
            BlockPos destPos,
            PipeChannel channel,
            PipeChannelConfig destCfg,
            long budget,
            boolean smartUnlocked,
            @Nullable ControllerBlockEntity controller) {
        List<PipeGraph.Endpoint> all = PipeGraph.findEndpoints(level, worldPosition, channel);
        List<PipeGraph.Endpoint> sources = new ArrayList<>();
        for (PipeGraph.Endpoint ep : all) {
            if (ep.targetPos().equals(destPos)) {
                continue;
            }
            // Pull draws from passive endpoints only — never steals from another active PULL endpoint.
            if (ep.config().mode() == PipeFaceMode.PASSIVE) {
                sources.add(ep);
            }
        }
        if (sources.isEmpty()) {
            return;
        }
        List<PipeGraph.Endpoint> ordered = orderCandidates(face, channel, destCfg.routing(), sources, smartUnlocked);
        TerminalFilter dstNetFilter = resolveNetworkFilter(controller, destCfg, smartUnlocked);
        long remaining = budget;
        int chosenIndex = -1;
        for (int i = 0; i < ordered.size() && remaining > 0L; i++) {
            PipeGraph.Endpoint src = ordered.get(i);
            TerminalFilter srcNetFilter = resolveNetworkFilter(controller, src.config(), smartUnlocked);
            long moved =
                    PipeResourceAdapter.transfer(
                            level,
                            channel,
                            src.targetPos(),
                            src.accessSide(),
                            src.config(),
                            srcNetFilter,
                            destPos,
                            face.getOpposite(),
                            destCfg,
                            dstNetFilter,
                            remaining,
                            smartUnlocked);
            if (moved > 0L) {
                remaining -= moved;
                if (chosenIndex < 0) {
                    chosenIndex = i;
                }
                if (destCfg.routing() == PipeRoutingMode.ROUND_ROBIN) {
                    advanceRoundRobin(face, channel, sources.size());
                    break;
                }
            }
        }
        if (chosenIndex < 0 && destCfg.routing() == PipeRoutingMode.ROUND_ROBIN) {
            advanceRoundRobin(face, channel, sources.size());
        }
    }

    private List<PipeGraph.Endpoint> orderCandidates(
            Direction face,
            PipeChannel channel,
            PipeRoutingMode routing,
            List<PipeGraph.Endpoint> raw,
            boolean smartUnlocked) {
        List<PipeGraph.Endpoint> sorted = new ArrayList<>(raw);
        Comparator<PipeGraph.Endpoint> byPos =
                Comparator.comparingInt((PipeGraph.Endpoint e) -> e.targetPos().getX())
                        .thenComparingInt(e -> e.targetPos().getY())
                        .thenComparingInt(e -> e.targetPos().getZ())
                        .thenComparingInt(e -> e.face().ordinal());

        Comparator<PipeGraph.Endpoint> priorityCmp =
                smartUnlocked ? Comparator.comparingInt((PipeGraph.Endpoint e) -> -e.config().priority()) : (a, b) -> 0;

        switch (routing) {
            case NEAREST ->
                    sorted.sort(priorityCmp.thenComparingInt(PipeGraph.Endpoint::distance).thenComparing(byPos));
            case FURTHEST ->
                    sorted.sort(
                            priorityCmp.thenComparingInt((PipeGraph.Endpoint e) -> -e.distance()).thenComparing(byPos));
            case ROUND_ROBIN -> {
                sorted.sort(priorityCmp.thenComparingInt(PipeGraph.Endpoint::distance).thenComparing(byPos));
                int cursor = roundRobinCursors.getOrDefault(face, Map.of()).getOrDefault(channel, 0);
                int shift = Math.floorMod(cursor, sorted.size());
                if (shift > 0) {
                    List<PipeGraph.Endpoint> rotated = new ArrayList<>(sorted.size());
                    rotated.addAll(sorted.subList(shift, sorted.size()));
                    rotated.addAll(sorted.subList(0, shift));
                    sorted = rotated;
                }
            }
            case RANDOM -> {
                // Shuffle within equal priority tiers so priorities still dominate when smart logistics is unlocked.
                for (int i = sorted.size() - 1; i > 0; i--) {
                    int j = random.nextInt(i + 1);
                    PipeGraph.Endpoint tmp = sorted.get(i);
                    sorted.set(i, sorted.get(j));
                    sorted.set(j, tmp);
                }
                if (smartUnlocked) {
                    sorted.sort(priorityCmp);
                }
            }
        }
        return sorted;
    }

    private void advanceRoundRobin(Direction face, PipeChannel channel, int mod) {
        if (mod <= 0) {
            return;
        }
        Map<PipeChannel, Integer> map =
                roundRobinCursors.computeIfAbsent(face, ignored -> new EnumMap<>(PipeChannel.class));
        map.put(channel, (map.getOrDefault(channel, 0) + 1) % mod);
    }

    private static @Nullable TerminalFilter resolveNetworkFilter(
            @Nullable ControllerBlockEntity controller, PipeChannelConfig config, boolean smartUnlocked) {
        if (!smartUnlocked || controller == null || config.networkFilterId().isEmpty()) {
            return null;
        }
        String targetId = config.networkFilterId();
        for (TerminalFilter filter : controller.getTerminalFilters()) {
            if (filter.id().equals(targetId)) {
                return filter;
            }
        }
        return null;
    }

    public void syncToClient() {
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        int disconnectedMask = 0;
        for (Direction dir : disconnectedSides) {
            disconnectedMask |= 1 << dir.ordinal();
        }
        output.putInt("DisconnectedMask", disconnectedMask);
        output.putBoolean("ClientSynced", hasActiveNetworkSync());
        for (Direction dir : Direction.values()) {
            Map<PipeChannel, PipeChannelConfig> byChannel = configs.get(dir);
            if (byChannel == null || byChannel.isEmpty()) {
                continue;
            }
            for (Map.Entry<PipeChannel, PipeChannelConfig> entry : byChannel.entrySet()) {
                if (!entry.getValue().isDefault()) {
                    String key = "Cfg_" + dir.getSerializedName() + "_" + entry.getKey().key();
                    output.store(key, PipeChannelConfig.CODEC, entry.getValue());
                }
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        disconnectedSides.clear();
        int disconnectedMask = input.getIntOr("DisconnectedMask", 0);
        for (Direction dir : Direction.values()) {
            if ((disconnectedMask & (1 << dir.ordinal())) != 0) {
                disconnectedSides.add(dir);
            }
        }
        clientSyncedToActiveNetwork = input.getBooleanOr("ClientSynced", false);
        configs.clear();
        for (Direction dir : Direction.values()) {
            for (PipeChannel channel : PipeChannel.values()) {
                String key = "Cfg_" + dir.getSerializedName() + "_" + channel.key();
                input.read(key, PipeChannelConfig.CODEC)
                        .ifPresent(
                                cfg -> {
                                    if (!cfg.isDefault()) {
                                        configs.computeIfAbsent(dir, ignored -> new EnumMap<>(PipeChannel.class))
                                                .put(channel, cfg);
                                    }
                                });
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
