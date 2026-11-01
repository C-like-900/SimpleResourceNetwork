package io.github.c_like_900.simpleresourcenetwork.monitor;

import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jetbrains.annotations.Nullable;

import java.util.*;

/** One server-side anchor samples the network; the renderer consumes its cached snapshot only. */
public class MonitorBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private static final int MAX_COMPONENT_SCAN = 1024;
    private static final int GEOMETRY_RECOVERY_INTERVAL_TICKS = 40;
    private static final int SNAPSHOT_INTERVAL_TICKS = 20;
    private ResourceNetwork network;
    private MonitorSettings settings = MonitorSettings.preset(0);
    private int settingsRevision;
    private BlockPos anchor;
    private int panelWidth = 1, panelHeight = 1;
    private boolean rectangular = true, geometryDirty = true, sampleDirty = true;
    private MonitorSnapshot snapshot = MonitorSnapshot.offline("Подключите сетевую трубу");
    private @Nullable BlockPos lastController;
    private List<BlockPos> members = List.of();

    public MonitorBlockEntity(BlockPos pos, BlockState state) {
        super(MonitorFeature.BLOCK_ENTITY.get(), pos, state);
        anchor = pos.immutable();
    }

    public MonitorSettings getSettings() {
        return settings;
    }

    public int getSettingsRevision() {
        return settingsRevision;
    }

    public MonitorSnapshot getSnapshot() {
        return snapshot;
    }

    public BlockPos getAnchorPos() {
        return anchor;
    }

    public int getPanelWidth() {
        return panelWidth;
    }

    public int getPanelHeight() {
        return panelHeight;
    }

    public boolean isRectangular() {
        return rectangular;
    }

    public boolean isAnchor() {
        return worldPosition.equals(anchor);
    }

    public void markGeometryDirty() {
        geometryDirty = true;
    }

    @Override
    public @Nullable ResourceNetwork getNetwork() {
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork value) {
        network = value;
    }

    @Override
    public Component getDisplayName() {
        return Component.literal("Информационный монитор");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new MonitorMenu(id, inventory, this);
    }

    public MonitorBlockEntity resolveAnchor() {
        if (level != null
                && level.isLoaded(anchor)
                && level.getBlockEntity(anchor) instanceof MonitorBlockEntity monitor) {
            return monitor;
        }
        return this;
    }

    public void serverTick() {
        if (level == null || level.isClientSide()) {
            return;
        }
        if (geometryDirty
                || (isAnchor() && level.getGameTime() % GEOMETRY_RECOVERY_INTERVAL_TICKS == 0)
                || !level.isLoaded(anchor)
                || !(level.getBlockEntity(anchor) instanceof MonitorBlockEntity)) {
            rebuildPanel();
        }
        if (!isAnchor() || (!sampleDirty && level.getGameTime() % SNAPSHOT_INTERVAL_TICKS != 0)) {
            return;
        }
        sampleDirty = false;
        MonitorSnapshot next;
        if (!rectangular) {
            next = MonitorSnapshot.offline("Нужен прямоугольник до 8×8");
        } else {
            ResourceNetwork source = getPanelNetwork();
            if (source == null) {
                next =
                        MonitorSnapshot.offline(
                                lastController == null ? "Подключите сетевую трубу" : "Контроллер недоступен");
            } else {
                lastController = source.getControllerPos();
                next = MonitorSamples.collect(source, settings);
            }
        }
        if (!next.equals(snapshot)) {
            snapshot = next;
            changedAndSync();
        }
    }

    private ResourceNetwork getPanelNetwork() {
        if (network != null && network.getController() != null) {
            return network;
        }
        if (level != null) {
            for (BlockPos pos : members) {
                if (level.isLoaded(pos)
                        && level.getBlockEntity(pos) instanceof MonitorBlockEntity monitor
                        && monitor.network != null
                        && monitor.network.getController() != null) {
                    return monitor.network;
                }
            }
        }
        return null;
    }

    // Project the horizontal block coordinate onto this screen's own right-hand axis.
    private int horizontalCoordinate(BlockPos pos, Direction right) {
        return pos.getX() * right.getStepX() + pos.getZ() * right.getStepZ();
    }

    private void rebuildPanel() {
        if (level == null) {
            return;
        }
        Direction facing = getBlockState().getValue(MonitorBlock.FACING);
        Direction right = facing.getCounterClockWise();
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> pending = new ArrayDeque<>();
        List<MonitorBlockEntity> nodes = new ArrayList<>();
        pending.add(worldPosition);
        while (!pending.isEmpty() && visited.size() <= MAX_COMPONENT_SCAN) {
            BlockPos pos = pending.removeFirst();
            if (!visited.add(pos) || !level.isLoaded(pos)) {
                continue;
            }
            if (!(level.getBlockEntity(pos) instanceof MonitorBlockEntity monitor)
                    || monitor.getBlockState().getValue(MonitorBlock.FACING) != facing) {
                continue;
            }
            nodes.add(monitor);
            for (Direction step : new Direction[] {right, right.getOpposite(), Direction.UP, Direction.DOWN}) {
                BlockPos adjacent = pos.relative(step);
                if (!visited.contains(adjacent)) {
                    pending.add(adjacent);
                }
            }
        }
        if (nodes.isEmpty()) {
            return;
        }
        var rectangle =
                MonitorPanelLayout.measure(
                        nodes.stream()
                                .map(
                                        monitor ->
                                                new MonitorPanelLayout.Cell(
                                                        horizontalCoordinate(monitor.worldPosition, right),
                                                        monitor.worldPosition.getY()))
                                .toList());
        MonitorBlockEntity leader =
                nodes.stream()
                        .filter(
                                monitor ->
                                        horizontalCoordinate(monitor.worldPosition, right) == rectangle.anchor().u()
                                                && monitor.worldPosition.getY() == rectangle.anchor().v())
                        .findFirst()
                        .orElseThrow();
        nodes.sort(
                Comparator.<MonitorBlockEntity>comparingInt(monitor -> monitor.settingsRevision)
                        .reversed()
                        .thenComparingInt(monitor -> -monitor.worldPosition.getY())
                        .thenComparingInt(monitor -> horizontalCoordinate(monitor.worldPosition, right)));
        // The newest settings follow the panel when adding/removing blocks moves its anchor.
        MonitorSettings inherited = nodes.getFirst().settings;
        int revision = nodes.getFirst().settingsRevision;
        List<BlockPos> positions = nodes.stream().map(monitor -> monitor.worldPosition.immutable()).toList();
        for (MonitorBlockEntity node : nodes) {
            boolean changed =
                    !node.anchor.equals(leader.worldPosition)
                            || node.panelWidth != rectangle.width()
                            || node.panelHeight != rectangle.height()
                            || node.rectangular != rectangle.rectangular()
                            || !node.settings.equals(inherited)
                            || node.settingsRevision != revision;
            node.anchor = leader.worldPosition.immutable();
            node.panelWidth = rectangle.width();
            node.panelHeight = rectangle.height();
            node.rectangular = rectangle.rectangular();
            node.settings = inherited;
            node.settingsRevision = revision;
            node.geometryDirty = false;
            node.members = node == leader ? positions : List.of();
            if (changed) {
                node.sampleDirty = true;
                node.changedAndSync();
            }
        }
    }

    public boolean updateSettings(MonitorSettings value, int expectedRevision) {
        if (level == null || level.isClientSide() || expectedRevision != settingsRevision || !value.registryValid()) {
            return false;
        }
        rebuildPanel();
        MonitorBlockEntity leader = resolveAnchor();
        if (leader != this || expectedRevision != settingsRevision) {
            return false;
        }
        int nextRevision = settingsRevision == Integer.MAX_VALUE ? 0 : settingsRevision + 1;
        for (BlockPos pos : members) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof MonitorBlockEntity node) {
                node.settings = value;
                node.settingsRevision = nextRevision;
                node.sampleDirty = true;
                node.changedAndSync();
            }
        }
        return true;
    }

    private void changedAndSync() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("MonitorSettings", MonitorSettings.CODEC, settings);
        output.putInt("MonitorRevision", settingsRevision);
        output.putInt("AnchorX", anchor.getX());
        output.putInt("AnchorY", anchor.getY());
        output.putInt("AnchorZ", anchor.getZ());
        output.putInt("PanelWidth", panelWidth);
        output.putInt("PanelHeight", panelHeight);
        output.putBoolean("Rectangular", rectangular);
        output.store("MonitorSnapshot", MonitorSnapshot.CODEC, snapshot);
        if (lastController != null) {
            output.putInt("ControllerX", lastController.getX());
            output.putInt("ControllerY", lastController.getY());
            output.putInt("ControllerZ", lastController.getZ());
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        settings = input.read("MonitorSettings", MonitorSettings.CODEC).orElseGet(() -> MonitorSettings.preset(0));
        settingsRevision = Math.max(0, input.getIntOr("MonitorRevision", 0));
        anchor =
                new BlockPos(
                        input.getIntOr("AnchorX", worldPosition.getX()),
                        input.getIntOr("AnchorY", worldPosition.getY()),
                        input.getIntOr("AnchorZ", worldPosition.getZ()));
        panelWidth = Math.clamp(input.getIntOr("PanelWidth", 1), 1, MonitorPanelLayout.MAX_SIDE);
        panelHeight = Math.clamp(input.getIntOr("PanelHeight", 1), 1, MonitorPanelLayout.MAX_SIDE);
        rectangular = input.getBooleanOr("Rectangular", true);
        snapshot =
                input.read("MonitorSnapshot", MonitorSnapshot.CODEC)
                        .orElseGet(() -> MonitorSnapshot.offline("Ожидание данных"));
        if (input.getInt("ControllerX").isPresent()) {
            lastController =
                    new BlockPos(
                            input.getIntOr("ControllerX", 0),
                            input.getIntOr("ControllerY", 0),
                            input.getIntOr("ControllerZ", 0));
        }
        geometryDirty = true;
        sampleDirty = true;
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
