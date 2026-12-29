package io.github.c_like_900.simpleresourcenetwork.monitor;

import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterCondenserBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gateway.GatewayMode;
import io.github.c_like_900.simpleresourcenetwork.gateway.NetworkGatewayBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.schematic.MatterProjectorBlockEntity;

import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;

import org.jetbrains.annotations.Nullable;

import java.util.*;

/** One server-side anchor samples the network; the renderer consumes its cached snapshot only. */
public class MonitorBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private static final int MAX_COMPONENT_SCAN = 1024;
    private static final int GEOMETRY_RECOVERY_INTERVAL_TICKS = 40;
    private static final int SNAPSHOT_INTERVAL_TICKS = 20;
    private static final int BUTTON_FLASH_TICKS = 8;
    private ResourceNetwork network;
    private MonitorSettings settings = MonitorSettings.preset(0);
    private int settingsRevision;
    private BlockPos anchor;
    private int panelWidth = 1, panelHeight = 1;
    private boolean rectangular = true, geometryDirty = true, sampleDirty = true;
    private MonitorSnapshot snapshot = MonitorSnapshot.offline("Подключите сетевую трубу");
    private @Nullable BlockPos lastController;
    private List<BlockPos> members = List.of();
    private int pressedWidgetIndex = -1;
    private long pressedUntilTick = 0L;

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
        if (isAnchor() && pressedWidgetIndex >= 0 && level.getGameTime() >= pressedUntilTick) {
            pressedWidgetIndex = -1;
            sampleDirty = true;
        }
        if (!isAnchor() || (!sampleDirty && level.getGameTime() % SNAPSHOT_INTERVAL_TICKS != 0)) {
            return;
        }
        refreshSnapshotNow();
    }

    public void refreshSnapshotNow() {
        if (level == null || level.isClientSide() || !isAnchor()) {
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
                next = MonitorSamples.collect(source, settings, pressedWidgetIndex);
            }
        }
        if (!next.equals(snapshot)) {
            snapshot = next;
            changedAndSync();
        }
    }

    /**
     * Handles a direct right-click on the front screen face of any block belonging to this multi-block monitor. Returns
     * {@code true} if an interactive button row was hit and triggered (suppressing settings GUI), or {@code false} to
     * open the Monitor configuration screen.
     */
    public boolean handleTouchClick(@Nullable ServerPlayer player, BlockHitResult hit) {
        if (level == null || level.isClientSide() || hit == null) {
            return false;
        }
        MonitorBlockEntity leader = resolveAnchor();
        if (leader != this) {
            return leader.handleTouchClick(player, hit);
        }
        if (geometryDirty) {
            rebuildPanel();
        }
        if (!rectangular) {
            return false;
        }
        Direction facing = getBlockState().getValue(MonitorBlock.FACING);
        if (hit.getDirection() != facing) {
            return false;
        }
        refreshSnapshotNow();
        List<MonitorSnapshot.Row> rows = snapshot.rows();
        if (rows.isEmpty()) {
            return false;
        }
        int[] rowHeights = new int[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            MonitorSnapshot.Row row = rows.get(i);
            rowHeights[i] = MonitorTextLayout.rowHeight(row.style(), row.isButton());
        }
        int hitRow =
                MonitorTouchHit.findHitRow(
                        worldPosition,
                        facing,
                        panelWidth,
                        panelHeight,
                        settings.scalePercent(),
                        rowHeights,
                        hit.getLocation(),
                        hit.getDirection());
        if (hitRow < 0 || hitRow >= rows.size()) {
            return false;
        }
        MonitorSnapshot.Row row = rows.get(hitRow);
        if (!row.isButton() || row.widgetIndex() < 0 || row.widgetIndex() >= settings.widgets().size()) {
            return false;
        }
        return triggerActionWidget(player, row.widgetIndex());
    }

    /**
     * Executes an interactive action widget by index, updates button feedback state, and immediately syncs the screen.
     */
    public boolean triggerActionWidget(@Nullable ServerPlayer player, int widgetIndex) {
        if (level == null || level.isClientSide()) {
            return false;
        }
        MonitorBlockEntity leader = resolveAnchor();
        if (leader != this) {
            return leader.triggerActionWidget(player, widgetIndex);
        }
        if (widgetIndex < 0 || widgetIndex >= settings.widgets().size()) {
            return false;
        }
        MonitorSettings.Widget widget = settings.widgets().get(widgetIndex);
        if (!MonitorSettings.isActionSource(widget.source())) {
            return false;
        }
        ResourceNetwork source = getPanelNetwork();
        if (source == null || !source.isActive()) {
            notifyTouch(player, "Сеть неактивна", false);
            return true;
        }

        boolean ok = true;
        String feedback;
        switch (widget.source()) {
            case MonitorSettings.ACTION_REDSTONE -> {
                String channel = widget.label().strip();
                ResourceNetwork.RedstoneChannelSummary result = source.toggleRedstoneChannel(channel);
                if (result.matchedBeacons() == 0) {
                    ok = false;
                    feedback =
                            channel.isEmpty()
                                    ? "В сети нет редстоун-маячков"
                                    : "Маячки канала «" + channel + "» не найдены";
                } else {
                    String chLabel = channel.isEmpty() ? "все каналы" : "«" + channel + "»";
                    feedback =
                            "Редстоун "
                                    + chLabel
                                    + ": "
                                    + (result.activeBeacons() > 0 ? "ВКЛ" : "ВЫКЛ")
                                    + " ("
                                    + result.activeBeacons()
                                    + "/"
                                    + result.matchedBeacons()
                                    + ")";
                }
            }
            case MonitorSettings.ACTION_CRAFT -> {
                int count = Math.clamp(widget.target(), 1, ResourceNetwork.MAX_CRAFT_REQUEST_COUNT);
                Identifier itemId = Identifier.tryParse(widget.item());
                Item targetItem =
                        itemId != null && BuiltInRegistries.ITEM.containsKey(itemId)
                                ? BuiltInRegistries.ITEM.getValue(itemId)
                                : null;
                PatternData matched = null;
                if (targetItem != null) {
                    for (PatternData pattern : source.getAllAvailablePatterns()) {
                        if (pattern != null
                                && pattern.isValid()
                                && pattern.hasItemOutputs()
                                && pattern.output().getItem() == targetItem) {
                            matched = pattern;
                            break;
                        }
                    }
                }
                if (matched == null) {
                    ok = false;
                    feedback = "Нет шаблона автокрафта для «" + MonitorSamples.itemName(widget.item()) + "»";
                } else if (source.requestCraft(matched, count)) {
                    feedback = "Заказано: " + MonitorSamples.itemName(widget.item()) + " ×" + count;
                } else {
                    ok = false;
                    feedback = "Недостаточно ресурсов для «" + MonitorSamples.itemName(widget.item()) + "» ×" + count;
                }
            }
            case MonitorSettings.ACTION_SYNTHESIZER -> {
                List<MatterSynthesizerBlockEntity> synths = new ArrayList<>();
                boolean anyRunning = false;
                for (INetworkNode node : source.getAllNodesSnapshot()) {
                    if (node instanceof MatterSynthesizerBlockEntity s && !s.isRemoved()) {
                        synths.add(s);
                        if (!s.isPaused()) {
                            anyRunning = true;
                        }
                    }
                }
                if (synths.isEmpty()) {
                    ok = false;
                    feedback = "Синтезаторы материи не подключены";
                } else {
                    for (MatterSynthesizerBlockEntity s : synths) {
                        if (s.isPaused() != anyRunning) {
                            s.togglePaused();
                        }
                    }
                    feedback =
                            anyRunning
                                    ? "Синтезаторы на паузе (" + synths.size() + ")"
                                    : "Синтезаторы запущены (" + synths.size() + ")";
                }
            }
            case MonitorSettings.ACTION_CONDENSER -> {
                List<AntimatterCondenserBlockEntity> condensers = new ArrayList<>();
                boolean anyRunning = false;
                for (INetworkNode node : source.getAllNodesSnapshot()) {
                    if (node instanceof AntimatterCondenserBlockEntity c && !c.isRemoved()) {
                        condensers.add(c);
                        if (!c.isPaused()) {
                            anyRunning = true;
                        }
                    }
                }
                if (condensers.isEmpty()) {
                    ok = false;
                    feedback = "Конденсаторы антиматерии не подключены";
                } else {
                    for (AntimatterCondenserBlockEntity c : condensers) {
                        if (c.isPaused() != anyRunning) {
                            c.togglePaused();
                        }
                    }
                    feedback =
                            anyRunning
                                    ? "Конденсаторы на паузе (" + condensers.size() + ")"
                                    : "Конденсаторы запущены (" + condensers.size() + ")";
                }
            }
            case MonitorSettings.ACTION_PROJECTOR -> {
                List<MatterProjectorBlockEntity> projectors = new ArrayList<>();
                boolean anyBuilding = false;
                for (INetworkNode node : source.getAllNodesSnapshot()) {
                    if (node instanceof MatterProjectorBlockEntity p && !p.isRemoved()) {
                        projectors.add(p);
                        if (p.getStatus() == MatterProjectorBlockEntity.STATUS_BUILDING) {
                            anyBuilding = true;
                        }
                    }
                }
                if (projectors.isEmpty()) {
                    ok = false;
                    feedback = "Проекторы материи не подключены";
                } else if (anyBuilding) {
                    for (MatterProjectorBlockEntity p : projectors) {
                        if (p.getStatus() == MatterProjectorBlockEntity.STATUS_BUILDING) {
                            p.pauseBuilding();
                        }
                    }
                    feedback = "Проекторы поставлены на паузу";
                } else {
                    int started = 0;
                    for (MatterProjectorBlockEntity p : projectors) {
                        if (p.startBuilding()) {
                            started++;
                        }
                    }
                    ok = started > 0;
                    feedback =
                            started > 0
                                    ? "Проекторы запущены (" + started + "/" + projectors.size() + ")"
                                    : "Нет готового чертежа в проекторе";
                }
            }
            case MonitorSettings.ACTION_GATEWAY -> {
                List<NetworkGatewayBlockEntity> gateways = new ArrayList<>();
                boolean anyExtract = false;
                for (INetworkNode node : source.getAllNodesSnapshot()) {
                    if (node instanceof NetworkGatewayBlockEntity gw && !gw.isRemoved()) {
                        gateways.add(gw);
                        if (gw.getMode() == GatewayMode.EXTRACT) {
                            anyExtract = true;
                        }
                    }
                }
                if (gateways.isEmpty()) {
                    ok = false;
                    feedback = "Сетевые шлюзы не подключены";
                } else {
                    GatewayMode nextMode = anyExtract ? GatewayMode.INSERT : GatewayMode.EXTRACT;
                    for (NetworkGatewayBlockEntity gw : gateways) {
                        gw.setMode(nextMode);
                    }
                    feedback =
                            "Шлюзы ("
                                    + gateways.size()
                                    + "): "
                                    + (nextMode == GatewayMode.EXTRACT ? "Выдача из сети" : "Приём в сеть");
                }
            }
            default -> {
                return false;
            }
        }

        pressedWidgetIndex = widgetIndex;
        pressedUntilTick = level.getGameTime() + BUTTON_FLASH_TICKS;
        notifyTouch(player, feedback, ok);
        refreshSnapshotNow();
        return true;
    }

    private void notifyTouch(@Nullable ServerPlayer player, String feedback, boolean success) {
        if (level != null) {
            level.playSound(
                    null,
                    worldPosition,
                    SoundEvents.UI_BUTTON_CLICK.value(),
                    SoundSource.BLOCKS,
                    0.45f,
                    success ? 1.15f : 0.65f);
        }
        if (player != null) {
            player.sendOverlayMessage(Component.literal(feedback));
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
