package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ExportBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.network.BusFilterEntry;
import io.github.c_like_900.simpleresourcenetwork.network.UniversalBusFilter;
import io.github.c_like_900.simpleresourcenetwork.network.payload.BusFilterClickPayload;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.List;

/** Menu for the universal Export Bus (9 universal resource filter slots and player inventory). */
public class ExportBusMenu extends AbstractContainerMenu implements UniversalFilterBusMenu {
    private static final int DATA_BLACKLIST = 0;
    private static final int DATA_REDSTONE_MODE = 1;
    private static final int DATA_FILTER_MODE = 2;
    private static final int DATA_COUNT = 3;
    private static final int REDSTONE_MODE_COUNT = 3;
    private static final int TOGGLE_BLACKLIST_BUTTON = 0;
    private static final int CYCLE_FILTER_BUTTON = 1;
    private static final int CYCLE_REDSTONE_BUTTON = 2;

    private static final int INVENTORY_COLUMNS = 9;
    private static final int INVENTORY_ROWS = 3;
    private static final int SLOT_SPACING = 18;
    private static final int FILTER_MODE_COUNT = 3;

    public static final int FILTER_ROW_Y = 33;
    public static final int INVENTORY_START_Y = 88;
    public static final int HOTBAR_Y = INVENTORY_START_Y + 58;

    private final ExportBusBlockEntity blockEntity;
    private final Player owner;
    private final ContainerLevelAccess access;
    private final ContainerData data;
    private final BusFilterEntry[] clientFilter = new BusFilterEntry[UniversalBusFilter.SLOTS];
    private int lastSyncedFilterRevision = -1;

    // Client constructor
    public ExportBusMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(
                containerId,
                playerInventory,
                (ExportBusBlockEntity) playerInventory.player.level().getBlockEntity(extraData.readBlockPos()),
                new SimpleContainerData(DATA_COUNT));
    }

    // Server constructor
    public ExportBusMenu(
            int containerId, Inventory playerInventory, ExportBusBlockEntity blockEntity, ContainerData data) {
        super(ModMenuTypes.EXPORT_BUS_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.owner = playerInventory.player;
        this.access =
                blockEntity != null && blockEntity.getLevel() != null
                        ? ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos())
                        : ContainerLevelAccess.NULL;
        this.data = data;
        Arrays.fill(clientFilter, BusFilterEntry.EMPTY);
        if (blockEntity != null) {
            applyClientFilterEntries(blockEntity.getUniversalFilter().snapshot());
        }

        int startX = 8;
        for (int row = 0; row < INVENTORY_ROWS; row++) {
            for (int col = 0; col < INVENTORY_COLUMNS; col++) {
                this.addSlot(
                        new Slot(
                                playerInventory,
                                col + row * INVENTORY_COLUMNS + INVENTORY_COLUMNS,
                                startX + col * SLOT_SPACING,
                                INVENTORY_START_Y + row * SLOT_SPACING));
            }
        }
        for (int col = 0; col < INVENTORY_COLUMNS; col++) {
            this.addSlot(new Slot(playerInventory, col, startX + col * SLOT_SPACING, HOTBAR_Y));
        }

        addDataSlots(data);
    }

    public ExportBusBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public boolean isBlacklist() {
        return data.get(DATA_BLACKLIST) == 1;
    }

    public int getRedstoneMode() {
        return data.get(DATA_REDSTONE_MODE);
    }

    public int getFilterMode() {
        return data.get(DATA_FILTER_MODE);
    }

    @Override
    public int menuContainerId() {
        return containerId;
    }

    @Override
    public BusFilterEntry getFilterEntry(int slot) {
        if (blockEntity != null && !owner.level().isClientSide()) {
            return blockEntity.getUniversalFilter().get(slot);
        }
        return slot >= 0 && slot < clientFilter.length ? clientFilter[slot] : BusFilterEntry.EMPTY;
    }

    @Override
    public void applyClientFilterEntries(List<BusFilterEntry> entries) {
        Arrays.fill(clientFilter, BusFilterEntry.EMPTY);
        if (entries != null) {
            for (int i = 0; i < Math.min(clientFilter.length, entries.size()); i++) {
                clientFilter[i] = entries.get(i);
            }
        }
    }

    @Override
    public void handleFilterClick(ServerPlayer player, BusFilterClickPayload payload) {
        if (blockEntity != null && player == owner) {
            UniversalFilterBusMenu.applyFilterClick(this, player, blockEntity.getUniversalFilter(), payload);
            lastSyncedFilterRevision = blockEntity.getUniversalFilter().getRevision();
        }
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (blockEntity != null && owner instanceof ServerPlayer serverPlayer) {
            int rev = blockEntity.getUniversalFilter().getRevision();
            if (rev != lastSyncedFilterRevision) {
                lastSyncedFilterRevision = rev;
                UniversalFilterBusMenu.sendFilterSnapshot(serverPlayer, containerId, blockEntity.getUniversalFilter());
            }
        }
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (blockEntity != null) {
            if (id == TOGGLE_BLACKLIST_BUTTON) {
                blockEntity.setBlacklist(!blockEntity.isBlacklist());
                return true;
            } else if (id == CYCLE_FILTER_BUTTON) {
                blockEntity.setFilterMode((blockEntity.getFilterMode() + 1) % FILTER_MODE_COUNT);
                return true;
            } else if (id == CYCLE_REDSTONE_BUTTON) {
                blockEntity.setRedstoneMode((blockEntity.getRedstoneMode() + 1) % REDSTONE_MODE_COUNT);
                return true;
            }
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem() || blockEntity == null) {
            return ItemStack.EMPTY;
        }
        if (!player.level().isClientSide()) {
            UniversalFilterBusMenu.addQuickMoveItem(blockEntity.getUniversalFilter(), slot.getItem());
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(this.access, player, ModBlocks.EXPORT_BUS.get());
    }
}
