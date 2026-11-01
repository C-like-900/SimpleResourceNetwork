package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.filter.*;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;

/** A configuration menu: it owns no items and cannot transfer or consume storage contents. */
public class FilterManagerMenu extends AbstractContainerMenu implements FilteredMenu {
    private static final double MAX_ACCESS_DISTANCE_SQUARED = 64.0;

    private final ControllerBlockEntity controller;
    private final Player owner;
    private final TerminalFilterState filterState = new TerminalFilterState();

    public FilterManagerMenu(int id, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(
                id,
                inventory,
                inventory.player.level().getBlockEntity(data.readBlockPos()) instanceof ControllerBlockEntity be
                        ? be
                        : null);
        FilterFeature.readOpeningData(data, filterState);
    }

    public FilterManagerMenu(int id, Inventory inventory, ControllerBlockEntity controller) {
        super(FilterFeature.FILTER_MANAGER.get(), id);
        this.controller = controller;
        this.owner = inventory.player;
    }

    public static void open(ServerPlayer player, ControllerBlockEntity controller) {
        if (controller.getLevel() != player.level()
                || controller.isRemoved()
                || player.distanceToSqr(
                                controller.getBlockPos().getX() + .5,
                                controller.getBlockPos().getY() + .5,
                                controller.getBlockPos().getZ() + .5)
                        > MAX_ACCESS_DISTANCE_SQUARED) {
            return;
        }
        var openedMenu =
                player.openMenu(
                        new MenuProvider() {
                            @Override
                            public Component getDisplayName() {
                                return Component.translatable("gui.simple_resource_network.filters.manager");
                            }

                            @Override
                            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player ignored) {
                                return new FilterManagerMenu(id, inventory, controller);
                            }
                        },
                        buf -> {
                            buf.writeBlockPos(controller.getBlockPos());
                            FilterFeature.writeOpeningData(buf, controller);
                        });
        FilterFeature.syncOpenedMenu(player, openedMenu, controller);
    }

    @Override
    public TerminalFilterState terminalFilterState() {
        return filterState;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.level().isClientSide()) {
            return true;
        }
        return controller != null
                && player == owner
                && !controller.isRemoved()
                && controller.getLevel() == player.level()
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
        if (player.containerMenu != this || !stillValid(player)) {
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
            normalized.add(new TerminalFilter(f.id(), f.name(), f.icon(), i, f.rules()));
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
