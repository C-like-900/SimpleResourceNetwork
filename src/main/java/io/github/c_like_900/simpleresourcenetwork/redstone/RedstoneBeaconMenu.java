package io.github.c_like_900.simpleresourcenetwork.redstone;

import io.github.c_like_900.simpleresourcenetwork.item.PatternResourceEntry;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import org.jetbrains.annotations.Nullable;

/** Configuration-only container menu for the Logic Beacon (no inventory slots; live server telemetry sync). */
public final class RedstoneBeaconMenu extends AbstractContainerMenu {
    public static final int WIDTH = 296;
    public static final int HEIGHT = 228;

    private final ContainerLevelAccess access;
    private final BlockPos beaconPos;
    private final @Nullable RedstoneBeaconBlockEntity serverBeacon;
    private final @Nullable ServerPlayer serverViewer;
    private LogicBeaconConfig config;
    private boolean active;
    private int effectiveSignal;
    private boolean networkActive;
    private String liveReading;
    private int stateSerial;
    private int syncTicker;

    public RedstoneBeaconMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf buf) {
        super(RedstoneFeature.MENU.get(), containerId);
        this.beaconPos = buf.readBlockPos();
        this.access = ContainerLevelAccess.create(playerInventory.player.level(), this.beaconPos);
        this.serverBeacon = null;
        this.serverViewer = null;
        this.config = LogicBeaconConfig.read(buf);
        this.active = buf.readBoolean();
        this.effectiveSignal = Math.clamp(buf.readVarInt(), 0, RedstoneBeaconBlockEntity.MAX_STRENGTH);
        this.networkActive = buf.readBoolean();
        this.liveReading = buf.readUtf(RedstoneBeaconStatePayload.MAX_READING_LENGTH);
    }

    public RedstoneBeaconMenu(int containerId, Inventory playerInventory, RedstoneBeaconBlockEntity beacon) {
        super(RedstoneFeature.MENU.get(), containerId);
        this.beaconPos = beacon.getBlockPos().immutable();
        this.access = ContainerLevelAccess.create(beacon.getLevel(), this.beaconPos);
        this.serverBeacon = beacon;
        this.serverViewer = playerInventory.player instanceof ServerPlayer sp ? sp : null;
        applyState(beacon.createStatePayload(containerId));
    }

    public BlockPos getBeaconPos() {
        return beaconPos;
    }

    public LogicBeaconConfig getConfig() {
        return config;
    }

    public String getChannel() {
        return config.channel();
    }

    public RedstoneBeaconMode getMode() {
        return config.manualMode();
    }

    public int getStrength() {
        return config.strength();
    }

    public boolean isActive() {
        return active;
    }

    public int getEffectiveSignal() {
        return effectiveSignal;
    }

    public boolean isNetworkActive() {
        return networkActive;
    }

    public String getLiveReading() {
        return liveReading;
    }

    public int getStateSerial() {
        return stateSerial;
    }

    public void receive(RedstoneBeaconStatePayload payload) {
        if (payload == null || !payload.pos().equals(beaconPos)) {
            return;
        }
        applyState(payload);
        stateSerial++;
    }

    private void applyState(RedstoneBeaconStatePayload payload) {
        this.config = payload.config();
        this.active = payload.active();
        this.effectiveSignal = Math.clamp(payload.effectiveSignal(), 0, RedstoneBeaconBlockEntity.MAX_STRENGTH);
        this.networkActive = payload.networkActive();
        this.liveReading = payload.liveReading() == null ? "" : payload.liveReading();
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (serverBeacon != null && serverViewer != null && serverViewer.connection != null && ++syncTicker % 10 == 0) {
            RedstoneBeaconStatePayload latest = serverBeacon.createStatePayload(containerId);
            if (latest.active() != active
                    || latest.effectiveSignal() != effectiveSignal
                    || latest.networkActive() != networkActive
                    || !latest.liveReading().equals(liveReading)) {
                applyState(latest);
                PacketDistributor.sendToPlayer(serverViewer, latest);
            }
        }
    }

    public void handleAction(RedstoneBeaconActionPayload payload, ServerPlayer player) {
        if (payload == null || !payload.pos().equals(beaconPos) || !stillValid(player)) {
            return;
        }
        if (player.level().isLoaded(beaconPos)
                && player.level().getBlockEntity(beaconPos) instanceof RedstoneBeaconBlockEntity beacon) {
            if (payload.action() == RedstoneBeaconActionPayload.ACTION_SAVE) {
                beacon.applyLogicConfig(payload.config(), player.getUUID());
            } else if (payload.action() == RedstoneBeaconActionPayload.ACTION_TOGGLE) {
                beacon.trigger();
            } else if (payload.action() == RedstoneBeaconActionPayload.ACTION_PICK_FROM_HAND) {
                LogicBeaconConfig picked = pickFromHeldItem(payload.config(), player);
                beacon.applyLogicConfig(picked, player.getUUID());
            }
            RedstoneBeaconStatePayload updated = beacon.createStatePayload(containerId);
            applyState(updated);
            if (player.connection != null) {
                PacketDistributor.sendToPlayer(player, updated);
            }
        }
    }

    private static LogicBeaconConfig pickFromHeldItem(LogicBeaconConfig base, ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            stack = player.getOffhandItem();
        }
        if (stack.isEmpty()) {
            return base;
        }
        LogicBeaconResourceType nextType = LogicBeaconResourceType.ITEM;
        String nextId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        PatternResourceEntry containerEntry = PatternResourceEntry.fromContainerItem(stack, null);
        if (containerEntry != null) {
            if (containerEntry.kind() == PatternResourceEntry.Kind.FLUID) {
                nextType = LogicBeaconResourceType.FLUID;
                nextId = containerEntry.resourceId().toString();
            } else if (containerEntry.kind() == PatternResourceEntry.Kind.GAS) {
                nextType = LogicBeaconResourceType.GAS;
                nextId = containerEntry.resourceId().toString();
            }
        }
        return new LogicBeaconConfig(
                base.channel(),
                base.manualMode(),
                base.strength(),
                LogicBeaconKind.RESOURCE,
                nextType,
                nextId,
                base.threshold(),
                base.compareOp(),
                base.analog(),
                base.inverted(),
                base.minPercent(),
                base.maxPercent(),
                base.subMode(),
                base.radius());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return AbstractContainerMenu.stillValid(access, player, RedstoneFeature.BLOCK.get());
    }
}
