package io.github.c_like_900.simpleresourcenetwork.redstone;

import net.minecraft.network.RegistryFriendlyByteBuf;

import org.jetbrains.annotations.Nullable;

/**
 * Immutable, bounded configuration of a Logic Beacon across all 5 operating modes: Manual/Monitor, Network Resource
 * (all 7 types), Energy Hysteresis %, Autocraft monitor, and Player Proximity sensor.
 */
public record LogicBeaconConfig(
        String channel,
        RedstoneBeaconMode manualMode,
        int strength,
        LogicBeaconKind kind,
        LogicBeaconResourceType resourceType,
        String targetId,
        long threshold,
        int compareOp,
        boolean analog,
        boolean inverted,
        int minPercent,
        int maxPercent,
        int subMode,
        int radius) {

    public static final int MAX_CHANNEL_LENGTH = 32;
    public static final String DEFAULT_CHANNEL = "Канал 1";
    public static final int MIN_STRENGTH = 1;
    public static final int MAX_STRENGTH = 15;
    public static final int MAX_TARGET_ID_LENGTH = 128;
    public static final long MIN_THRESHOLD = 1L;
    public static final long MAX_THRESHOLD = 1_000_000_000L;
    public static final int MIN_RADIUS = 3;
    public static final int MAX_RADIUS = 32;

    /** Resource compareOp: signal active while stored &lt; threshold. */
    public static final int OP_LESS = 0;

    /** Resource compareOp: signal active while stored &gt;= threshold. */
    public static final int OP_AT_LEAST = 1;

    /** Autocraft subMode: any active crafting job. */
    public static final int CRAFT_ANY_ACTIVE = 0;

    /** Autocraft subMode: at least one queued / waiting step. */
    public static final int CRAFT_STALLED_OR_QUEUED = 1;

    /** Proximity subMode: any living non-spectator player in radius. */
    public static final int PROXIMITY_ANY_PLAYER = 0;

    /** Proximity subMode: only the player who placed or saved the beacon. */
    public static final int PROXIMITY_OWNER_ONLY = 1;

    public static final LogicBeaconConfig DEFAULT =
            new LogicBeaconConfig(
                    DEFAULT_CHANNEL,
                    RedstoneBeaconMode.TOGGLE,
                    MAX_STRENGTH,
                    LogicBeaconKind.MANUAL,
                    LogicBeaconResourceType.ITEM,
                    "minecraft:iron_ingot",
                    64L,
                    OP_LESS,
                    false,
                    false,
                    20,
                    90,
                    CRAFT_ANY_ACTIVE,
                    12);

    public LogicBeaconConfig {
        channel = sanitizeChannel(channel);
        manualMode = manualMode == null ? RedstoneBeaconMode.TOGGLE : manualMode;
        strength = Math.clamp(strength, MIN_STRENGTH, MAX_STRENGTH);
        kind = kind == null ? LogicBeaconKind.MANUAL : kind;
        resourceType = resourceType == null ? LogicBeaconResourceType.ITEM : resourceType;
        targetId = sanitizeTargetId(targetId);
        threshold = Math.clamp(threshold, MIN_THRESHOLD, MAX_THRESHOLD);
        compareOp = compareOp == OP_AT_LEAST ? OP_AT_LEAST : OP_LESS;
        minPercent = Math.clamp(minPercent, 0, 99);
        maxPercent = Math.clamp(maxPercent, minPercent + 1, 100);
        subMode = subMode == 1 ? 1 : 0;
        radius = Math.clamp(radius, MIN_RADIUS, MAX_RADIUS);
    }

    public static String sanitizeChannel(@Nullable String raw) {
        if (raw == null) {
            return DEFAULT_CHANNEL;
        }
        String cleaned = raw.replace('\n', ' ').replace('\r', ' ').strip();
        if (cleaned.length() > MAX_CHANNEL_LENGTH) {
            cleaned = cleaned.substring(0, MAX_CHANNEL_LENGTH).strip();
        }
        return cleaned.isEmpty() ? DEFAULT_CHANNEL : cleaned;
    }

    public static String sanitizeTargetId(@Nullable String raw) {
        if (raw == null) {
            return "";
        }
        String cleaned = raw.replace('\n', ' ').replace('\r', ' ').strip();
        if (cleaned.length() > MAX_TARGET_ID_LENGTH) {
            cleaned = cleaned.substring(0, MAX_TARGET_ID_LENGTH).strip();
        }
        return cleaned;
    }

    public LogicBeaconConfig withManual(String newChannel, RedstoneBeaconMode newMode, int newStrength) {
        return new LogicBeaconConfig(
                newChannel,
                newMode,
                newStrength,
                LogicBeaconKind.MANUAL,
                resourceType,
                targetId,
                threshold,
                compareOp,
                analog,
                inverted,
                minPercent,
                maxPercent,
                subMode,
                radius);
    }

    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(channel, MAX_CHANNEL_LENGTH);
        buf.writeVarInt(manualMode.id());
        buf.writeVarInt(strength);
        buf.writeVarInt(kind.id());
        buf.writeVarInt(resourceType.id());
        buf.writeUtf(targetId, MAX_TARGET_ID_LENGTH);
        buf.writeVarLong(threshold);
        buf.writeVarInt(compareOp);
        buf.writeBoolean(analog);
        buf.writeBoolean(inverted);
        buf.writeVarInt(minPercent);
        buf.writeVarInt(maxPercent);
        buf.writeVarInt(subMode);
        buf.writeVarInt(radius);
    }

    public static LogicBeaconConfig read(RegistryFriendlyByteBuf buf) {
        return new LogicBeaconConfig(
                buf.readUtf(MAX_CHANNEL_LENGTH),
                RedstoneBeaconMode.byId(buf.readVarInt()),
                buf.readVarInt(),
                LogicBeaconKind.byId(buf.readVarInt()),
                LogicBeaconResourceType.byId(buf.readVarInt()),
                buf.readUtf(MAX_TARGET_ID_LENGTH),
                buf.readVarLong(),
                buf.readVarInt(),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt());
    }
}
