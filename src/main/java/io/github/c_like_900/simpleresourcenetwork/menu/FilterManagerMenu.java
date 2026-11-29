package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.GridBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.filter.FilterFeature;
import io.github.c_like_900.simpleresourcenetwork.filter.FilterPackets;
import io.github.c_like_900.simpleresourcenetwork.filter.FilteredMenu;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilterState;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** A configuration menu: exposes player inventory for sampling without modifying or consuming items. */
public class FilterManagerMenu extends AbstractContainerMenu implements FilteredMenu {
    private static final double MAX_ACCESS_DISTANCE_SQUARED = 64.0;
    private static final int MAIN_INVENTORY_ROWS = 3;
    private static final int INVENTORY_COLUMNS = 9;
    private static final int SLOT_SPACING = 18;

    private final ControllerBlockEntity controller;
    private final Player owner;
    private final TerminalFilterState filterState = new TerminalFilterState();
    private WirelessTerminalSession wirelessSession;
    private @Nullable BlockPos gridAccessPos;
    private boolean isWireless;
    private TerminalData clientTerminalData = TerminalData.LEGACY;

    public FilterManagerMenu(int id, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(
                id,
                inventory,
                inventory.player.level().getBlockEntity(data.readBlockPos()) instanceof ControllerBlockEntity be
                        ? be
                        : null);
        FilterFeature.readOpeningData(data, filterState);
        isWireless = data.isReadable() && data.readBoolean();
        if (isWireless) {
            clientTerminalData = TerminalData.STREAM_CODEC.decode(data);
        } else if (data.isReadable() && data.readBoolean()) {
            gridAccessPos = data.readBlockPos();
        }
    }

    public FilterManagerMenu(int id, Inventory inventory, ControllerBlockEntity controller) {
        super(FilterFeature.FILTER_MANAGER.get(), id);
        this.controller = controller;
        this.owner = inventory.player;
        addPlayerInventorySlots(inventory);
    }

    private void addPlayerInventorySlots(Inventory playerInventory) {
        for (int row = 0; row < MAIN_INVENTORY_ROWS; row++) {
            for (int col = 0; col < INVENTORY_COLUMNS; col++) {
                addSlot(
                        new Slot(
                                playerInventory,
                                col + row * INVENTORY_COLUMNS + 9,
                                8 + col * SLOT_SPACING,
                                182 + row * SLOT_SPACING));
            }
        }
        for (int col = 0; col < INVENTORY_COLUMNS; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * SLOT_SPACING, 239));
        }
    }

    public static void open(ServerPlayer player, ControllerBlockEntity controller) {
        open(player, controller, null);
    }

    public static void open(ServerPlayer player, ControllerBlockEntity controller, WirelessTerminalSession session) {
        boolean remote = session != null;
        if (controller == null || controller.isRemoved() || !player.isAlive() || player.isSpectator()) {
            return;
        }
        if (remote
                ? !session.valid(player) || session.network() == null || session.network().getController() != controller
                : controller.getLevel() != player.level()
                        || player.distanceToSqr(
                                        controller.getBlockPos().getX() + .5,
                                        controller.getBlockPos().getY() + .5,
                                        controller.getBlockPos().getZ() + .5)
                                > MAX_ACCESS_DISTANCE_SQUARED) {
            return;
        }
        openInternal(player, controller, session, null);
    }

    public static void openFromGrid(ServerPlayer player, ControllerBlockEntity controller, GridBlockEntity grid) {
        if (controller == null
                || controller.isRemoved()
                || grid == null
                || grid.isRemoved()
                || !player.isAlive()
                || player.isSpectator()
                || grid.getLevel() != player.level()
                || grid.getNetwork() == null
                || grid.getNetwork().getController() != controller
                || player.distanceToSqr(
                                grid.getBlockPos().getX() + .5,
                                grid.getBlockPos().getY() + .5,
                                grid.getBlockPos().getZ() + .5)
                        > MAX_ACCESS_DISTANCE_SQUARED) {
            return;
        }
        openInternal(player, controller, null, grid.getBlockPos());
    }

    private static void openInternal(
            ServerPlayer player,
            ControllerBlockEntity controller,
            @Nullable WirelessTerminalSession session,
            @Nullable BlockPos gridPos) {
        boolean remote = session != null;
        var openedMenu =
                player.openMenu(
                        new MenuProvider() {
                            @Override
                            public Component getDisplayName() {
                                return Component.translatable("gui.simple_resource_network.filters.manager");
                            }

                            @Override
                            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player ignored) {
                                var menu = new FilterManagerMenu(id, inventory, controller);
                                menu.wirelessSession = session;
                                menu.isWireless = remote;
                                menu.gridAccessPos = gridPos;
                                return menu;
                            }
                        },
                        buf -> {
                            buf.writeBlockPos(controller.getBlockPos());
                            FilterFeature.writeOpeningData(buf, controller);
                            buf.writeBoolean(remote);
                            if (remote) {
                                TerminalData.STREAM_CODEC.encode(
                                        buf, WirelessTerminalItem.modeOpeningData(session.getTerminalData()));
                            } else {
                                buf.writeBoolean(gridPos != null);
                                if (gridPos != null) {
                                    buf.writeBlockPos(gridPos);
                                }
                            }
                        });
        FilterFeature.syncOpenedMenu(player, openedMenu, controller);
    }

    public boolean isWireless() {
        return isWireless;
    }

    public TerminalData getTerminalData() {
        return owner.level().isClientSide()
                ? clientTerminalData
                : wirelessSession == null ? TerminalData.LEGACY : wirelessSession.getTerminalData();
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        return player.containerMenu == this
                && stillValid(player)
                && wirelessSession != null
                && wirelessSession.switchMode(player, button);
    }

    @Override
    public TerminalFilterState terminalFilterState() {
        return filterState;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.level().isClientSide()) {
            return player == owner;
        }
        if (controller == null
                || controller.isRemoved()
                || player != owner
                || !player.isAlive()
                || player.isSpectator()) {
            return false;
        }
        if (isWireless) {
            return wirelessSession != null
                    && wirelessSession.valid(player)
                    && wirelessSession.network() != null
                    && wirelessSession.network().getController() == controller;
        }
        if (gridAccessPos != null) {
            return player.level().isLoaded(gridAccessPos)
                    && player.level().getBlockEntity(gridAccessPos) instanceof GridBlockEntity grid
                    && !grid.isRemoved()
                    && grid.getNetwork() != null
                    && grid.getNetwork().getController() == controller
                    && player.distanceToSqr(
                                    gridAccessPos.getX() + .5, gridAccessPos.getY() + .5, gridAccessPos.getZ() + .5)
                            <= MAX_ACCESS_DISTANCE_SQUARED;
        }
        return controller.getLevel() == player.level()
                && player.level().getBlockEntity(controller.getBlockPos()) == controller
                && player.distanceToSqr(
                                controller.getBlockPos().getX() + .5,
                                controller.getBlockPos().getY() + .5,
                                controller.getBlockPos().getZ() + .5)
                        <= MAX_ACCESS_DISTANCE_SQUARED;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (owner instanceof ServerPlayer player && stillValid(player)) {
            FilterFeature.sync(player, this, this, controller);
        }
    }

    public void handleEdit(ServerPlayer player, FilterPackets.Edit packet) {
        if (packet.containerId() != containerId || player.containerMenu != this || !stillValid(player)) {
            return;
        }
        if (packet.expectedRevision() != controller.getFilterRevision()) {
            sendResult(player, "Список изменён другим игроком. Загружена актуальная версия.");
            return;
        }
        List<TerminalFilter> next = new ArrayList<>(TerminalFilter.ordered(controller.getTerminalFilters()));
        int index = -1;
        for (int i = 0; i < next.size(); i++) {
            if (next.get(i).id().equals(packet.id())) {
                index = i;
                break;
            }
        }
        switch (packet.action()) {
            case FilterPackets.Edit.UPSERT -> {
                TerminalFilter filter = packet.filter();
                if (filter == null || !packet.id().equals(filter.id())) {
                    return;
                }
                Optional<String> error = filter.validateForServer();
                if (error.isPresent()) {
                    sendResult(player, error.get());
                    return;
                }
                if (index >= 0) {
                    next.remove(index);
                } else if (next.size() >= TerminalFilter.MAX_FILTERS) {
                    sendResult(player, "Достигнут лимит категорий.");
                    return;
                }
                next.add(Math.clamp(packet.targetOrder(), 0, next.size()), filter);
            }
            case FilterPackets.Edit.DELETE -> {
                if (index < 0) {
                    sendResult(player, "Категория уже удалена. Список обновлён.");
                    return;
                }
                next.remove(index);
            }
            case FilterPackets.Edit.MOVE -> {
                if (index < 0) {
                    sendResult(player, "Категория уже удалена. Список обновлён.");
                    return;
                }
                TerminalFilter moving = next.remove(index);
                next.add(Math.clamp(packet.targetOrder(), 0, next.size()), moving);
            }
            default -> {
                return;
            }
        }
        List<TerminalFilter> normalized = new ArrayList<>();
        for (int i = 0; i < next.size(); i++) {
            TerminalFilter f = next.get(i);
            normalized.add(new TerminalFilter(f.id(), f.name(), f.icon(), i, f.rules(), f.expression()));
        }
        Optional<String> error = TerminalFilter.validateAll(normalized);
        if (error.isPresent()) {
            sendResult(player, error.get());
            return;
        }
        controller.setTerminalFilters(List.copyOf(normalized));
        sendResult(player, "Фильтры сохранены для всей сети.");
    }

    private void sendResult(ServerPlayer player, String message) {
        String key = controller.getLevel().dimension().identifier() + "/" + controller.getBlockPos().toShortString();
        filterState.update(key, controller.getFilterRevision(), controller.getTerminalFilters(), message);
        PacketDistributor.sendToPlayer(
                player,
                new FilterPackets.Snapshot(
                        containerId, key, controller.getFilterRevision(), controller.getTerminalFilters(), message));
    }
}
