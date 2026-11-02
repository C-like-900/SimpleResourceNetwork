package io.github.c_like_900.simpleresourcenetwork.storage;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import org.jetbrains.annotations.Nullable;

/** Ghost slots only carry count-one samples. Every real transfer is performed by the server transaction. */
public final class BulkStorageMenu extends AbstractContainerMenu {
    public static final int WIDTH = 240;
    public static final int HEIGHT = 270;
    public static final int CELL_X = 39;
    public static final int CELL_Y = 25;
    public static final int PLAYER_X = 39;
    public static final int PLAYER_Y = 166;
    public static final int HOTBAR_Y = 224;
    public static final int CELL_COUNT = BulkStorageData.MAX_CELLS;
    public static final int FIRST_PLAYER_SLOT = CELL_COUNT;
    public static final int PLAYER_SLOT_COUNT = 36;
    public static final int SLOT_SPACING = 18;
    private static final int ACTIVE_SLOTS = CELL_COUNT;
    private static final int CELL_CAPACITY = CELL_COUNT + 1;
    private static final int NETWORK = CELL_COUNT + 2;
    private static final int EXPOSED = CELL_COUNT + 3;
    public static final int DATA_COUNT = CELL_COUNT + 4;
    private static final int WORD_MASK = 0xFFFF;

    private final @Nullable BulkStorageBlockEntity blockEntity;
    private final Player owner;
    private final Inventory inventory;
    private final SimpleContainer samples = new SimpleContainer(CELL_COUNT);
    private final ContainerData data;
    private final SnapshotJournal<ItemStack> cursorJournal =
            new SnapshotJournal<>() {
                @Override
                protected ItemStack createSnapshot() {
                    return getCarried().copy();
                }

                @Override
                protected void revertToSnapshot(ItemStack previous) {
                    setCarried(previous);
                }
            };

    public BulkStorageMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(
                id,
                inventory,
                inventory.player.level().getBlockEntity(extra.readBlockPos()) instanceof BulkStorageBlockEntity storage
                        ? storage
                        : null);
    }

    public BulkStorageMenu(int id, Inventory inventory, @Nullable BulkStorageBlockEntity storage) {
        super(BulkStorageFeature.MENU.get(), id);
        this.inventory = inventory;
        owner = inventory.player;
        blockEntity = storage;
        data =
                storage != null && !owner.level().isClientSide()
                        ? new ServerData(storage)
                        : new SimpleContainerData(DATA_COUNT);
        refreshSamples();
        for (int cell = 0; cell < CELL_COUNT; cell++) {
            addSlot(
                    new Slot(samples, cell, CELL_X + cell % 9 * SLOT_SPACING, CELL_Y + cell / 9 * SLOT_SPACING) {
                        @Override
                        public boolean mayPlace(ItemStack stack) {
                            return false;
                        }

                        @Override
                        public boolean mayPickup(Player player) {
                            return false;
                        }
                    });
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(
                        new Slot(
                                inventory,
                                column + row * 9 + 9,
                                PLAYER_X + column * SLOT_SPACING,
                                PLAYER_Y + row * SLOT_SPACING));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, PLAYER_X + column * SLOT_SPACING, HOTBAR_Y));
        }
        addDataSlots(data);
    }

    public @Nullable BulkStorageBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public int getActiveSlots() {
        return data.get(ACTIVE_SLOTS) & WORD_MASK;
    }

    public int getCellCapacity() {
        return data.get(CELL_CAPACITY) & WORD_MASK;
    }

    public int getCellCount(int cell) {
        return cell >= 0 && cell < CELL_COUNT ? data.get(cell) & WORD_MASK : 0;
    }

    public ItemStack getCellStack(int cell) {
        return cell >= 0 && cell < CELL_COUNT ? samples.getItem(cell).copy() : ItemStack.EMPTY;
    }

    public boolean hasActiveNetwork() {
        return data.get(NETWORK) != 0;
    }

    public boolean isExposedToNetwork() {
        return data.get(EXPOSED) != 0;
    }

    public int getUsedCells() {
        int used = 0;
        for (int cell = 0; cell < CELL_COUNT; cell++) {
            if (getCellCount(cell) > 0) {
                used++;
            }
        }
        return used;
    }

    public int getTotalStored() {
        int total = 0;
        for (int cell = 0; cell < CELL_COUNT; cell++) {
            total += getCellCount(cell);
        }
        return total;
    }

    @Override
    public boolean stillValid(Player player) {
        return player == owner
                && (player.level().isClientSide() || blockEntity != null && blockEntity.canPlayerUse(player));
    }

    private boolean canMutate(Player player) {
        return !player.level().isClientSide()
                && player.containerMenu == this
                && stillValid(player)
                && player.level().getServer() != null
                && player.level().getServer().isSameThread();
    }

    @Override
    public void clicked(int slot, int button, ContainerInput clickType, Player player) {
        if (!player.level().isClientSide() && !canMutate(player)) {
            return;
        }
        if (slot >= 0 && slot < CELL_COUNT) {
            if (player.level().isClientSide()) {
                return;
            }
            if (clickType == ContainerInput.QUICK_MOVE && (button == 0 || button == 1)) {
                quickMoveStack(player, slot);
            } else if (clickType == ContainerInput.PICKUP && (button == 0 || button == 1)) {
                clickCell(slot, button);
            }
            broadcastChanges();
            return;
        }
        super.clicked(slot, button, clickType, player);
    }

    private void clickCell(int cell, int button) {
        if (blockEntity == null) {
            return;
        }
        ResourceHandler<ItemResource> handler = blockEntity.getItemHandler();
        ItemStack carried = getCarried();
        try (Transaction transaction = Transaction.openRoot()) {
            if (carried.isEmpty()) {
                ItemResource resource = handler.getResource(cell);
                if (resource.isEmpty()) {
                    return;
                }
                int normalStack = Math.min(blockEntity.getCellCount(cell), resource.getMaxStackSize());
                int amount = button == 1 ? (normalStack + 1) / 2 : normalStack;
                int extracted = handler.extract(cell, resource, amount, transaction);
                if (extracted <= 0) {
                    return;
                }
                cursorJournal.updateSnapshots(transaction);
                setCarried(resource.toStack(extracted));
            } else {
                if (carried.getCount() > carried.getMaxStackSize()) {
                    return;
                }
                int accepted =
                        handler.insert(
                                cell, ItemResource.of(carried), button == 1 ? 1 : carried.getCount(), transaction);
                if (accepted <= 0) {
                    return;
                }
                cursorJournal.updateSnapshots(transaction);
                ItemStack remaining = carried.copy();
                remaining.shrink(accepted);
                setCarried(remaining);
            }
            transaction.commit();
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (!canMutate(player) || blockEntity == null || index < 0 || index >= slots.size()) {
            return ItemStack.EMPTY;
        }
        return index < CELL_COUNT ? moveCellToPlayer(index) : movePlayerToCells(index);
    }

    private ItemStack moveCellToPlayer(int cell) {
        if (blockEntity == null) {
            return ItemStack.EMPTY;
        }
        ItemResource resource = blockEntity.getResource(cell);
        int requested = Math.min(blockEntity.getCellCount(cell), resource.getMaxStackSize());
        if (resource.isEmpty() || requested <= 0) {
            return ItemStack.EMPTY;
        }
        ResourceHandler<ItemResource> playerHandler = VanillaContainerWrapper.of(inventory);
        try (Transaction transaction = Transaction.openRoot()) {
            int remaining = requested;
            for (int pass = 0; pass < 2; pass++) {
                for (int slot = 0; slot < PLAYER_SLOT_COUNT && remaining > 0; slot++) {
                    boolean empty = playerHandler.getResource(slot).isEmpty();
                    if ((pass == 0 && empty) || (pass == 1 && !empty)) {
                        continue;
                    }
                    remaining -= playerHandler.insert(slot, resource, remaining, transaction);
                }
            }
            int moved = requested - remaining;
            if (moved == 0 || blockEntity.getItemHandler().extract(cell, resource, moved, transaction) != moved) {
                return ItemStack.EMPTY;
            }
            transaction.commit();
            return resource.toStack(moved);
        }
    }

    private ItemStack movePlayerToCells(int index) {
        if (blockEntity == null) {
            return ItemStack.EMPTY;
        }
        Slot source = slots.get(index);
        ItemStack original = source.getItem().copy();
        if (original.isEmpty() || original.getCount() > original.getMaxStackSize()) {
            return ItemStack.EMPTY;
        }
        ItemResource resource = ItemResource.of(original);
        ResourceHandler<ItemResource> storage = blockEntity.getItemHandler();
        ResourceHandler<ItemResource> playerHandler = VanillaContainerWrapper.of(inventory);
        try (Transaction transaction = Transaction.openRoot()) {
            int remaining = original.getCount();
            for (int pass = 0; pass < 2; pass++) {
                for (int cell = 0; cell < blockEntity.getActiveSlots() && remaining > 0; cell++) {
                    boolean empty = storage.getResource(cell).isEmpty();
                    if ((pass == 0 && empty) || (pass == 1 && !empty)) {
                        continue;
                    }
                    remaining -= storage.insert(cell, resource, remaining, transaction);
                }
            }
            int moved = original.getCount() - remaining;
            if (moved == 0 || playerHandler.extract(source.getContainerSlot(), resource, moved, transaction) != moved) {
                return ItemStack.EMPTY;
            }
            transaction.commit();
            return original;
        }
    }

    @Override
    public void broadcastChanges() {
        refreshSamples();
        super.broadcastChanges();
    }

    private void refreshSamples() {
        if (blockEntity != null && !owner.level().isClientSide()) {
            for (int cell = 0; cell < CELL_COUNT; cell++) {
                samples.setItem(cell, blockEntity.getCellStack(cell));
            }
        }
    }

    private static final class ServerData implements ContainerData {
        private final BulkStorageBlockEntity storage;

        private ServerData(BulkStorageBlockEntity storage) {
            this.storage = storage;
        }

        @Override
        public int get(int index) {
            if (index >= 0 && index < CELL_COUNT) {
                return storage.getCellCount(index);
            }
            return switch (index) {
                case ACTIVE_SLOTS -> storage.getActiveSlots();
                case CELL_CAPACITY -> storage.getCellCapacity();
                case NETWORK -> storage.hasActiveNetwork() ? 1 : 0;
                case EXPOSED -> storage.isExposedToNetwork() ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            // Container properties only carry server state to the screen.
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    }
}
