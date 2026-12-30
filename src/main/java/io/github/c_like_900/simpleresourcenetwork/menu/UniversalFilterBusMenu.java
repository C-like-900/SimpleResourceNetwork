package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.network.BusFilterEntry;
import io.github.c_like_900.simpleresourcenetwork.network.UniversalBusFilter;
import io.github.c_like_900.simpleresourcenetwork.network.payload.BusFilterClickPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.SyncBusFilterPayload;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.transfer.access.ItemAccess;

import java.util.List;

/** Shared server/client contract and helpers for bus menus exposing 9 universal resource filter slots. */
public interface UniversalFilterBusMenu {
    int menuContainerId();

    BusFilterEntry getFilterEntry(int slot);

    void applyClientFilterEntries(List<BusFilterEntry> entries);

    void handleFilterClick(ServerPlayer player, BusFilterClickPayload payload);

    static void applyFilterClick(
            AbstractContainerMenu menu, ServerPlayer player, UniversalBusFilter filter, BusFilterClickPayload payload) {
        if (filter == null || player == null || !menu.stillValid(player)) {
            return;
        }
        int slot = payload.slotIndex();
        switch (payload.action()) {
            case BusFilterClickPayload.ACTION_TOGGLE_ESSENCE -> {
                if (payload.explicitEntry() != null && payload.explicitEntry().toPoolType() != null) {
                    filter.toggleEssence(payload.explicitEntry().toPoolType());
                }
            }
            case BusFilterClickPayload.ACTION_CLEAR_SLOT -> filter.set(slot, BusFilterEntry.EMPTY);
            case BusFilterClickPayload.ACTION_SET_EXACT ->
                    filter.set(slot, payload.explicitEntry() == null ? BusFilterEntry.EMPTY : payload.explicitEntry());
            case BusFilterClickPayload.ACTION_LEFT_CLICK -> {
                ItemStack carried = menu.getCarried();
                if (carried.isEmpty()) {
                    filter.set(slot, BusFilterEntry.EMPTY);
                } else {
                    filter.set(slot, BusFilterEntry.ofItem(carried));
                }
            }
            case BusFilterClickPayload.ACTION_RIGHT_CLICK -> {
                ItemStack carried = menu.getCarried();
                if (carried.isEmpty()) {
                    filter.set(slot, BusFilterEntry.EMPTY);
                } else {
                    ItemAccess cursorAccess = ItemAccess.forPlayerCursor(player, menu).oneByOne();
                    BusFilterEntry snapshot = BusFilterEntry.fromContainerItem(carried, cursorAccess);
                    filter.set(slot, snapshot);
                }
            }
            default -> {}
        }
        sendFilterSnapshot(player, menu.containerId, filter);
    }

    static void addQuickMoveItem(UniversalBusFilter filter, ItemStack stackInSlot) {
        if (filter == null || stackInSlot == null || stackInSlot.isEmpty()) {
            return;
        }
        BusFilterEntry entry = BusFilterEntry.ofItem(stackInSlot);
        for (int i = 0; i < UniversalBusFilter.SLOTS; i++) {
            if (filter.get(i).sameTarget(entry)) {
                return;
            }
        }
        for (int i = 0; i < UniversalBusFilter.SLOTS; i++) {
            if (filter.get(i).isEmpty()) {
                filter.set(i, entry);
                return;
            }
        }
    }

    static void sendFilterSnapshot(ServerPlayer player, int containerId, UniversalBusFilter filter) {
        if (player != null && filter != null) {
            PacketDistributor.sendToPlayer(player, new SyncBusFilterPayload(containerId, filter.snapshot()));
        }
    }
}
