package io.github.c_like_900.simpleresourcenetwork.redstone;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFormat;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFormat;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Network Logic Beacon (Логический маяк): emits configurable digital (1–15) or analog (0–15) redstone signals driven
 * either manually from a Monitor touch button or automatically by live network conditions (all 7 resource domains,
 * energy % hysteresis, autocraft activity/stalls, or player proximity).
 */
public final class RedstoneBeaconBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    public static final int MAX_CHANNEL_LENGTH = 32;
    public static final String DEFAULT_CHANNEL = "Канал 1";
    public static final int MIN_STRENGTH = 1;
    public static final int MAX_STRENGTH = 15;
    private static final int AUTO_EVAL_INTERVAL_TICKS = 10;

    private @Nullable ResourceNetwork network;
    private LogicBeaconConfig config = LogicBeaconConfig.DEFAULT;
    private boolean active;
    private int effectiveSignal;
    private int pulseTicksRemaining;
    private boolean hysteresisLatched;
    private int transmittedRadioSignal;
    private int radioHoldTicks;
    private int heldRadioSignal;
    private @Nullable UUID ownerUuid;
    private String liveReading = "";
    private int lastBroadcastSignal = -1;

    public RedstoneBeaconBlockEntity(BlockPos pos, BlockState state) {
        super(RedstoneFeature.BLOCK_ENTITY.get(), pos, state);
    }

    public static String sanitizeChannel(@Nullable String raw) {
        return LogicBeaconConfig.sanitizeChannel(raw);
    }

    public LogicBeaconConfig getConfig() {
        return config;
    }

    public LogicBeaconKind getLogicKind() {
        return config.kind();
    }

    public String getChannel() {
        return config.channel();
    }

    public RedstoneBeaconMode getMode() {
        return config.manualMode();
    }

    public int getSignalStrength() {
        return config.strength();
    }

    public boolean isActive() {
        return active;
    }

    public int getPulseTicksRemaining() {
        return pulseTicksRemaining;
    }

    public boolean isHysteresisLatched() {
        return hysteresisLatched;
    }

    public String getLiveReading() {
        return liveReading;
    }

    public void setOwner(@Nullable UUID uuid) {
        if (uuid != null) {
            this.ownerUuid = uuid;
            setChanged();
        }
    }

    public boolean isNetworkActive() {
        return network != null && network.isActive();
    }

    /**
     * Effective redstone output: shuts down cleanly if attached to a powerless network (except blackout-safe modes).
     */
    public boolean isEffectivelyPowered() {
        return getEffectiveSignal() > 0;
    }

    public int getTransmittedRadioSignal() {
        return config.kind() == LogicBeaconKind.RADIO_TRANSMITTER
                ? Math.clamp(transmittedRadioSignal, 0, MAX_STRENGTH)
                : 0;
    }

    public boolean listensToRadioChannel(String channelName) {
        if (config.kind() != LogicBeaconKind.RADIO_RECEIVER || channelName == null || channelName.isBlank()) {
            return false;
        }
        if (config.channel().equalsIgnoreCase(channelName)) {
            return true;
        }
        return config.radioLogicOp() != LogicBeaconConfig.RADIO_OP_DIRECT
                && !config.secondaryChannel().isEmpty()
                && config.secondaryChannel().equalsIgnoreCase(channelName);
    }

    public void onNeighborRedstoneChanged() {
        if (level == null || level.isClientSide() || config.kind() != LogicBeaconKind.RADIO_TRANSMITTER) {
            return;
        }
        evaluateAutomaticNow(false);
    }

    public int getEffectiveSignal() {
        if (config.kind() == LogicBeaconKind.RADIO_TRANSMITTER) {
            return 0;
        }
        if (config.kind() == LogicBeaconKind.MANUAL) {
            if (!active) {
                return 0;
            }
            return (network == null || network.isActive()) ? config.strength() : 0;
        }
        if (config.kind() == LogicBeaconKind.RESOURCE
                || config.kind() == LogicBeaconKind.AUTOCRAFT
                || config.kind() == LogicBeaconKind.RADIO_RECEIVER) {
            if (network == null || !network.isActive()) {
                return 0;
            }
        }
        return active ? Math.clamp(effectiveSignal, 0, MAX_STRENGTH) : 0;
    }

    public boolean matchesChannel(@Nullable String filter) {
        if (filter == null || filter.isBlank()) {
            return true;
        }
        return config.channel().equalsIgnoreCase(filter.strip());
    }

    /** Backward-compatible manual configuration helper used by tests and Monitor presets. */
    public void applyConfig(String newChannel, RedstoneBeaconMode newMode, int newStrength) {
        applyLogicConfig(config.withManual(newChannel, newMode, newStrength), null);
    }

    /** Applies full Logic Beacon configuration and immediately re-evaluates automatic rules. */
    public void applyLogicConfig(LogicBeaconConfig newConfig, @Nullable UUID editorUuid) {
        if (level == null || level.isClientSide() || newConfig == null) {
            return;
        }
        LogicBeaconKind prevKind = this.config.kind();
        String prevChannel = this.config.channel();
        this.config = newConfig;
        if (editorUuid != null && this.ownerUuid == null) {
            this.ownerUuid = editorUuid;
        }
        if (prevKind == LogicBeaconKind.RADIO_TRANSMITTER && newConfig.kind() != LogicBeaconKind.RADIO_TRANSMITTER) {
            this.transmittedRadioSignal = 0;
            if (network != null) {
                network.notifyRadioChannelChanged(prevChannel);
            }
        }
        if (newConfig.kind() == LogicBeaconKind.MANUAL) {
            if (!newConfig.manualMode().isPulse()) {
                this.pulseTicksRemaining = 0;
            }
            this.hysteresisLatched = false;
            this.radioHoldTicks = 0;
            this.heldRadioSignal = 0;
            this.effectiveSignal = active ? newConfig.strength() : 0;
            this.liveReading = "";
            syncPowerAndState(true);
        } else {
            this.pulseTicksRemaining = 0;
            if (prevKind != newConfig.kind()) {
                this.hysteresisLatched = false;
                this.radioHoldTicks = 0;
                this.heldRadioSignal = 0;
            }
            evaluateAutomaticNow(true);
            if (prevKind == LogicBeaconKind.RADIO_TRANSMITTER
                    && !prevChannel.equalsIgnoreCase(newConfig.channel())
                    && network != null) {
                network.notifyRadioChannelChanged(prevChannel);
            }
        }
    }

    /** Toggles or fires a timed pulse depending on configured manual mode. */
    public boolean trigger() {
        if (level == null || level.isClientSide() || config.kind() != LogicBeaconKind.MANUAL) {
            return false;
        }
        if (config.manualMode().isPulse()) {
            active = true;
            pulseTicksRemaining = config.manualMode().pulseTicks();
        } else {
            active = !active;
            pulseTicksRemaining = 0;
        }
        effectiveSignal = active ? config.strength() : 0;
        syncPowerAndState(true);
        playClickSound(active);
        return active;
    }

    /** Forces a synchronized state for multi-beacon manual channels toggled from a Monitor button. */
    public void setSynchronizedState(boolean targetActive) {
        if (level == null || level.isClientSide() || config.kind() != LogicBeaconKind.MANUAL) {
            return;
        }
        if (config.manualMode().isPulse()) {
            active = true;
            pulseTicksRemaining = config.manualMode().pulseTicks();
        } else {
            active = targetActive;
            pulseTicksRemaining = 0;
        }
        effectiveSignal = active ? config.strength() : 0;
        syncPowerAndState(true);
        playClickSound(active);
    }

    private void playClickSound(boolean enabled) {
        if (level != null) {
            level.playSound(
                    null,
                    worldPosition,
                    SoundEvents.COMPARATOR_CLICK,
                    SoundSource.BLOCKS,
                    0.5f,
                    enabled ? 1.15f : 0.8f);
        }
    }

    public void serverTick() {
        if (level == null || level.isClientSide()) {
            return;
        }
        if (config.kind() == LogicBeaconKind.MANUAL) {
            if (pulseTicksRemaining > 0) {
                pulseTicksRemaining--;
                if (pulseTicksRemaining == 0 && active) {
                    active = false;
                    effectiveSignal = 0;
                    syncPowerAndState(true);
                    return;
                }
            }
            boolean desiredPowered = isEffectivelyPowered();
            int curSig = getEffectiveSignal();
            if ((getBlockState().hasProperty(RedstoneBeaconBlock.POWERED)
                            && getBlockState().getValue(RedstoneBeaconBlock.POWERED) != desiredPowered)
                    || curSig != lastBroadcastSignal) {
                syncPowerAndState(true);
            }
            return;
        }

        // Radio receiver hold timer counts down smoothly every tick when active
        if (config.kind() == LogicBeaconKind.RADIO_RECEIVER && radioHoldTicks > 0) {
            radioHoldTicks--;
            if (radioHoldTicks == 0) {
                evaluateAutomaticNow(false);
                return;
            }
        }

        // Stagger automatic evaluations across beacons so large bases stay fast.
        long tick = level.getGameTime();
        if (Math.floorMod(tick + worldPosition.hashCode(), AUTO_EVAL_INTERVAL_TICKS) == 0) {
            evaluateAutomaticNow(false);
        }
    }

    /** Immediately evaluates the configured automatic rule and updates neighbors if signal changed. */
    public void evaluateAutomaticNow(boolean forceSync) {
        if (level == null || level.isClientSide() || config.kind() == LogicBeaconKind.MANUAL) {
            return;
        }
        if (config.kind() == LogicBeaconKind.RADIO_TRANSMITTER) {
            evaluateRadioTransmitterLive(forceSync);
            return;
        }
        LogicBeaconEvaluator.EvalResult result;
        switch (config.kind()) {
            case RESOURCE -> result = evaluateResourceLive();
            case ENERGY_HYSTERESIS -> result = evaluateEnergyLive();
            case AUTOCRAFT -> result = evaluateAutocraftLive();
            case PLAYER_PROXIMITY -> result = evaluateProximityLive();
            case RADIO_RECEIVER -> result = evaluateRadioReceiverLive();
            default -> result = LogicBeaconEvaluator.EvalResult.OFF;
        }

        boolean changed =
                forceSync
                        || this.active != result.powered()
                        || this.effectiveSignal != result.signal()
                        || this.hysteresisLatched != result.nextHysteresisState();
        this.active = result.powered();
        this.effectiveSignal = result.signal();
        this.hysteresisLatched = result.nextHysteresisState();

        boolean desiredPowered = isEffectivelyPowered();
        int sig = getEffectiveSignal();
        boolean blockMismatch =
                getBlockState().hasProperty(RedstoneBeaconBlock.POWERED)
                        && getBlockState().getValue(RedstoneBeaconBlock.POWERED) != desiredPowered;
        if (changed || blockMismatch || sig != lastBroadcastSignal) {
            syncPowerAndState(sig != lastBroadcastSignal || forceSync);
        }
    }

    private LogicBeaconEvaluator.EvalResult evaluateResourceLive() {
        if (network == null || !network.isActive()) {
            liveReading = "Нет активной сети";
            return LogicBeaconEvaluator.EvalResult.OFF;
        }
        long amount = queryResourceAmount(network, config.resourceType(), config.targetId());
        liveReading = formatResourceReading(config.resourceType(), amount);
        return LogicBeaconEvaluator.evaluateResource(config, amount);
    }

    private LogicBeaconEvaluator.EvalResult evaluateEnergyLive() {
        if (network == null || network.getController() == null || network.getController().isRemoved()) {
            liveReading = "Нет контроллера";
            return LogicBeaconEvaluator.EvalResult.OFF;
        }
        ControllerBlockEntity controller = network.getController();
        if (controller.hasConflict()) {
            liveReading = "Конфликт контроллеров";
            return LogicBeaconEvaluator.EvalResult.OFF;
        }
        long stored = controller.getEnergyStorage().getEnergyStored();
        long capacity = controller.getEnergyStorage().getMaxEnergyStored();
        if (network.isActive()) {
            ResourceNetwork.PoolSummary pool = network.getPoolSummary(NetworkPoolType.ENERGY);
            stored = addSaturated(stored, pool.stored());
            capacity = addSaturated(capacity, pool.capacity());
        }
        int pct = capacity <= 0L ? 0 : (int) Math.round(Math.clamp(stored / (double) capacity, 0.0, 1.0) * 100.0);
        liveReading = pct + "% (" + compact(stored) + " / " + compact(capacity) + " FE)";
        return LogicBeaconEvaluator.evaluateEnergyHysteresis(config, stored, capacity, hysteresisLatched);
    }

    private LogicBeaconEvaluator.EvalResult evaluateAutocraftLive() {
        if (network == null || !network.isActive()) {
            liveReading = "Нет активной сети";
            return LogicBeaconEvaluator.EvalResult.OFF;
        }
        List<ActiveCraftRecord> records = network.getActiveCraftJobs();
        int jobs = (int) records.stream().map(ActiveCraftRecord::jobId).distinct().count();
        int queued = (int) records.stream().filter(r -> r.status() == ActiveCraftRecord.STATUS_QUEUED).count();
        liveReading = jobs == 0 ? "Заказов нет" : ("Заказов: " + jobs + (queued > 0 ? " (ожид.: " + queued + ")" : ""));
        return LogicBeaconEvaluator.evaluateAutocraft(config, jobs, queued);
    }

    private int readExternalRedstoneInput() {
        if (level == null) {
            return 0;
        }
        int maxSig = 0;
        for (Direction dir : Direction.values()) {
            BlockPos nPos = worldPosition.relative(dir);
            if (level.getBlockEntity(nPos) instanceof RedstoneBeaconBlockEntity other
                    && other.getLogicKind() == LogicBeaconKind.RADIO_RECEIVER
                    && other.listensToRadioChannel(config.channel())) {
                continue;
            }
            maxSig = Math.max(maxSig, level.getSignal(nPos, dir));
        }
        return Math.clamp(maxSig, 0, MAX_STRENGTH);
    }

    private void evaluateRadioTransmitterLive(boolean forceSync) {
        if (level == null) {
            return;
        }
        int incoming = readExternalRedstoneInput();
        boolean prevChanged = incoming != transmittedRadioSignal;
        transmittedRadioSignal = incoming;
        this.active = incoming > 0;
        this.effectiveSignal = 0;
        this.liveReading =
                (network == null || !network.isActive())
                        ? "Нет активной сети"
                        : ("Канал «" + config.channel() + "» · Вход: " + incoming + "/15");

        boolean desiredLit = incoming > 0 && network != null && network.isActive();
        BlockState st = getBlockState();
        if (st.hasProperty(RedstoneBeaconBlock.POWERED) && st.getValue(RedstoneBeaconBlock.POWERED) != desiredLit) {
            level.setBlock(worldPosition, st.setValue(RedstoneBeaconBlock.POWERED, desiredLit), Block.UPDATE_CLIENTS);
        } else if (prevChanged || forceSync) {
            level.sendBlockUpdated(worldPosition, st, st, Block.UPDATE_CLIENTS);
        }
        if (prevChanged || forceSync) {
            setChanged();
            if (network != null) {
                network.notifyRadioChannelChanged(config.channel());
            }
        }
    }

    private LogicBeaconEvaluator.EvalResult evaluateRadioReceiverLive() {
        if (network == null || !network.isActive()) {
            liveReading = "Нет активной сети";
            radioHoldTicks = 0;
            heldRadioSignal = 0;
            return LogicBeaconEvaluator.EvalResult.OFF;
        }
        int s1 = network.getRadioChannelSignal(config.channel());
        int s2 =
                config.radioLogicOp() == LogicBeaconConfig.RADIO_OP_DIRECT
                        ? 0
                        : network.getRadioChannelSignal(config.secondaryChannel());
        LogicBeaconEvaluator.EvalResult raw = LogicBeaconEvaluator.evaluateRadioReceiver(config, s1, s2);
        LogicBeaconEvaluator.EvalResult finalRes = raw;
        if (config.delaySeconds() > 0) {
            if (raw.powered()) {
                radioHoldTicks = config.delaySeconds() * 20;
                heldRadioSignal = raw.signal();
            } else if (radioHoldTicks > 0 && heldRadioSignal > 0) {
                finalRes = new LogicBeaconEvaluator.EvalResult(true, heldRadioSignal, false);
            } else {
                heldRadioSignal = 0;
            }
        } else {
            radioHoldTicks = 0;
            heldRadioSignal = 0;
        }

        if (config.radioLogicOp() == LogicBeaconConfig.RADIO_OP_DIRECT) {
            liveReading = "Радио «" + config.channel() + "»: " + s1 + "/15";
        } else {
            String opSym = config.radioLogicOp() == LogicBeaconConfig.RADIO_OP_AND ? " И " : " ИЛИ ";
            liveReading = config.channel() + "(" + s1 + ")" + opSym + config.secondaryChannel() + "(" + s2 + ")";
        }
        return finalRes;
    }

    private LogicBeaconEvaluator.EvalResult evaluateProximityLive() {
        if (level == null) {
            liveReading = "Нет мира";
            return LogicBeaconEvaluator.EvalResult.OFF;
        }
        double r = config.radius();
        Vec3 center = Vec3.atCenterOf(worldPosition);
        AABB box = new AABB(center, center).inflate(r);
        List<Player> players =
                level.getEntitiesOfClass(
                        Player.class,
                        box,
                        p ->
                                p.isAlive()
                                        && !p.isSpectator()
                                        && (config.subMode() == LogicBeaconConfig.PROXIMITY_ANY_PLAYER
                                                || ownerUuid == null
                                                || ownerUuid.equals(p.getUUID())));
        double nearest = Double.POSITIVE_INFINITY;
        for (Player p : players) {
            double dist = p.position().distanceTo(center);
            if (dist < nearest) {
                nearest = dist;
            }
        }
        liveReading =
                Double.isFinite(nearest) && nearest <= r
                        ? String.format(Locale.ROOT, "Игрок: %.1f бл.", nearest)
                        : ("Никого в радиусе " + config.radius() + " бл.");
        return LogicBeaconEvaluator.evaluatePlayerProximity(config, nearest);
    }

    private static long queryResourceAmount(ResourceNetwork net, LogicBeaconResourceType type, String targetId) {
        return switch (type) {
            case ITEM -> {
                Identifier id = Identifier.tryParse(targetId);
                yield id == null ? 0L : net.getMonitorItemCount(id);
            }
            case FLUID -> {
                Identifier id = Identifier.tryParse(targetId);
                yield id == null ? 0L : net.getMonitorFluidAmount(id);
            }
            case GAS -> {
                Identifier id = Identifier.tryParse(targetId);
                yield id == null ? 0L : net.getMonitorChemicalAmount(id);
            }
            case ENERGY -> {
                ControllerBlockEntity ctrl = net.getController();
                long ctrlFe = ctrl == null ? 0L : ctrl.getEnergyStorage().getEnergyStored();
                yield addSaturated(ctrlFe, net.getPoolSummary(NetworkPoolType.ENERGY).stored());
            }
            case XP -> net.getPoolSummary(NetworkPoolType.EXPERIENCE).stored();
            case SOURCE -> net.getPoolSummary(NetworkPoolType.SOURCE).stored();
            case SOUL -> net.getPoolSummary(NetworkPoolType.SOULS).stored();
        };
    }

    private static String formatResourceReading(LogicBeaconResourceType type, long amount) {
        return switch (type) {
            case FLUID -> FluidFormat.formatAmount(amount);
            case GAS -> GasFormat.formatAmount(amount);
            default -> compact(amount) + " " + type.unit();
        };
    }

    private static String compact(long v) {
        if (v >= 1_000_000_000L) {
            return String.format(Locale.ROOT, "%.1fG", v / 1_000_000_000.0);
        }
        if (v >= 1_000_000L) {
            return String.format(Locale.ROOT, "%.1fM", v / 1_000_000.0);
        }
        if (v >= 10_000L) {
            return String.format(Locale.ROOT, "%.1fk", v / 1_000.0);
        }
        return Long.toString(v);
    }

    private static long addSaturated(long a, long b) {
        if (a > Long.MAX_VALUE - b) {
            return Long.MAX_VALUE;
        }
        return a + b;
    }

    public String describeForTopology() {
        int sig = getEffectiveSignal();
        String outStr = sig > 0 ? ("ВКЛ (" + sig + ")") : "ВЫКЛ";
        return switch (config.kind()) {
            case MANUAL -> "Канал «" + config.channel() + "» · " + outStr;
            case RESOURCE -> "Ресурс (" + config.resourceType().label() + ") · " + outStr;
            case ENERGY_HYSTERESIS -> "FE " + config.minPercent() + "–" + config.maxPercent() + "% · " + outStr;
            case AUTOCRAFT ->
                    (config.subMode() == LogicBeaconConfig.CRAFT_STALLED_OR_QUEUED ? "Затор крафта · " : "Автокрафт · ")
                            + outStr;
            case PLAYER_PROXIMITY -> "Игрок ≤" + config.radius() + " бл. · " + outStr;
            case RADIO_TRANSMITTER -> "Передатчик «" + config.channel() + "» · Вход " + transmittedRadioSignal + "/15";
            case RADIO_RECEIVER -> "Приём «" + config.channel() + "» · " + outStr;
        };
    }

    public void syncPowerAndState(boolean alwaysNotifyNeighbors) {
        setChanged();
        if (level == null || level.isClientSide()) {
            return;
        }
        BlockState state = getBlockState();
        int sig = getEffectiveSignal();
        boolean desired = sig > 0;
        boolean stateChanged = false;
        if (state.hasProperty(RedstoneBeaconBlock.POWERED) && state.getValue(RedstoneBeaconBlock.POWERED) != desired) {
            state = state.setValue(RedstoneBeaconBlock.POWERED, desired);
            level.setBlock(worldPosition, state, Block.UPDATE_ALL);
            stateChanged = true;
        } else {
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
        boolean signalChanged = sig != lastBroadcastSignal;
        lastBroadcastSignal = sig;
        if (stateChanged || signalChanged || alwaysNotifyNeighbors) {
            Block block = state.getBlock();
            level.updateNeighborsAt(worldPosition, block);
            if (state.hasProperty(RedstoneBeaconBlock.FACING)) {
                Direction attached = state.getValue(RedstoneBeaconBlock.FACING);
                level.updateNeighborsAt(worldPosition.relative(attached), block);
            }
        }
    }

    public void writeOpeningData(RegistryFriendlyByteBuf buf) {
        if (config.kind() != LogicBeaconKind.MANUAL) {
            evaluateAutomaticNow(false);
        }
        buf.writeBlockPos(worldPosition);
        config.write(buf);
        buf.writeBoolean(active);
        buf.writeVarInt(getEffectiveSignal());
        buf.writeBoolean(isNetworkActive());
        buf.writeUtf(liveReading == null ? "" : liveReading, RedstoneBeaconStatePayload.MAX_READING_LENGTH);
    }

    public RedstoneBeaconStatePayload createStatePayload(int containerId) {
        return new RedstoneBeaconStatePayload(
                containerId,
                worldPosition,
                config,
                active,
                getEffectiveSignal(),
                isNetworkActive(),
                liveReading == null ? "" : liveReading);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) {
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
    }

    @Override
    public void setRemoved() {
        String prevCh = config.channel();
        boolean wasTx = config.kind() == LogicBeaconKind.RADIO_TRANSMITTER;
        ResourceNetwork prevNet = network;
        super.setRemoved();
        if (wasTx && prevNet != null && level != null && !level.isClientSide()) {
            transmittedRadioSignal = 0;
            prevNet.notifyRadioChannelChanged(prevCh);
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.simple_resource_network.redstone_beacon");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new RedstoneBeaconMenu(containerId, playerInventory, this);
    }

    @Override
    public Level getLevel() {
        return super.getLevel();
    }

    @Override
    public BlockPos getBlockPos() {
        return this.worldPosition;
    }

    @Override
    public @Nullable ResourceNetwork getNetwork() {
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("Channel", config.channel());
        output.putString("Mode", config.manualMode().key());
        output.putInt("Strength", config.strength());
        output.putString("LogicKind", config.kind().key());
        output.putString("ResourceType", config.resourceType().key());
        output.putString("TargetId", config.targetId());
        output.putLong("Threshold", config.threshold());
        output.putInt("CompareOp", config.compareOp());
        output.putBoolean("Analog", config.analog());
        output.putBoolean("Inverted", config.inverted());
        output.putInt("MinPercent", config.minPercent());
        output.putInt("MaxPercent", config.maxPercent());
        output.putInt("SubMode", config.subMode());
        output.putInt("Radius", config.radius());
        output.putString("SecondaryChannel", config.secondaryChannel());
        output.putInt("RadioLogicOp", config.radioLogicOp());
        output.putInt("DelaySeconds", config.delaySeconds());
        output.putBoolean("Active", active);
        output.putInt("EffectiveSignal", effectiveSignal);
        output.putInt("PulseTicks", pulseTicksRemaining);
        output.putBoolean("HysteresisLatched", hysteresisLatched);
        if (ownerUuid != null) {
            output.putString("OwnerUuid", ownerUuid.toString());
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        String ch = sanitizeChannel(input.getStringOr("Channel", DEFAULT_CHANNEL));
        RedstoneBeaconMode m = RedstoneBeaconMode.byKey(input.getStringOr("Mode", RedstoneBeaconMode.TOGGLE.key()));
        int str = Math.clamp(input.getIntOr("Strength", MAX_STRENGTH), MIN_STRENGTH, MAX_STRENGTH);
        LogicBeaconKind kind = LogicBeaconKind.byKey(input.getStringOr("LogicKind", LogicBeaconKind.MANUAL.key()));
        LogicBeaconResourceType rType =
                LogicBeaconResourceType.byKey(input.getStringOr("ResourceType", LogicBeaconResourceType.ITEM.key()));
        String target = input.getStringOr("TargetId", LogicBeaconConfig.DEFAULT.targetId());
        long thresh = input.getLongOr("Threshold", LogicBeaconConfig.DEFAULT.threshold());
        int op = input.getIntOr("CompareOp", LogicBeaconConfig.OP_LESS);
        boolean analog = input.getBooleanOr("Analog", false);
        boolean inv = input.getBooleanOr("Inverted", false);
        int minP = input.getIntOr("MinPercent", 20);
        int maxP = input.getIntOr("MaxPercent", 90);
        int sub = input.getIntOr("SubMode", 0);
        int rad = input.getIntOr("Radius", 12);
        String secCh = input.getStringOr("SecondaryChannel", "");
        int rOp = input.getIntOr("RadioLogicOp", LogicBeaconConfig.RADIO_OP_DIRECT);
        int delaySec = input.getIntOr("DelaySeconds", 0);
        this.config =
                new LogicBeaconConfig(
                        ch, m, str, kind, rType, target, thresh, op, analog, inv, minP, maxP, sub, rad, secCh, rOp,
                        delaySec);
        this.active = input.getBooleanOr("Active", false);
        this.effectiveSignal = Math.clamp(input.getIntOr("EffectiveSignal", active ? str : 0), 0, MAX_STRENGTH);
        this.pulseTicksRemaining = Math.max(0, input.getIntOr("PulseTicks", 0));
        this.hysteresisLatched = input.getBooleanOr("HysteresisLatched", false);
        String rawOwner = input.getStringOr("OwnerUuid", "");
        if (!rawOwner.isEmpty()) {
            try {
                this.ownerUuid = UUID.fromString(rawOwner);
            } catch (IllegalArgumentException ignored) {
                this.ownerUuid = null;
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
