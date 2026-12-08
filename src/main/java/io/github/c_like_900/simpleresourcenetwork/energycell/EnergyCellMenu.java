package io.github.c_like_900.simpleresourcenetwork.energycell;

import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.transfer.access.ItemAccess;

import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;

/** Menu for EnergyCell (Энергоячейка) with charge/discharge item slots and side/redstone buttons. */
public final class EnergyCellMenu extends AbstractContainerMenu {
    public static final int WIDTH = 246;
    public static final int HEIGHT = 224;
    public static final int CHARGE_SLOT_X = 96;
    public static final int CHARGE_SLOT_Y = 92;
    public static final int DISCHARGE_SLOT_X = 122;
    public static final int DISCHARGE_SLOT_Y = 92;
    public static final int PLAYER_X = 43;
    public static final int PLAYER_Y = 124;
    public static final int HOTBAR_Y = 182;
    public static final int SLOT_SPACING = 18;
    public static final int BUTTON_SIDE_BASE = 0;
    public static final int BUTTON_REDSTONE = 6;
    private static final int SYNC_INTERVAL_TICKS = 5;

    private final @Nullable EnergyCellBlockEntity blockEntity;
    private final Player owner;
    private long clientStored;
    private long clientCapacity = EnergyCellBlockEntity.BASE_CAPACITY;
    private int clientMaxTransfer = EnergyCellBlockEntity.BASE_TRANSFER;
    private long clientNetRate;
    private List<Integer> clientSideModes = Collections.nCopies(EnergyCellData.SIDE_COUNT, 0);
    private int clientRedstoneMode;
    private boolean clientHasNetwork;
    private int syncTicks;
    private int lastSyncedRevision = -1;

    public EnergyCellMenu(int id, Inventory playerInventory, RegistryFriendlyByteBuf extra) {
        this(
                id,
                playerInventory,
                playerInventory.player.level().getBlockEntity(extra.readBlockPos())
                                instanceof EnergyCellBlockEntity cell
                        ? cell
                        : null);
    }

    public EnergyCellMenu(int id, Inventory playerInventory, @Nullable EnergyCellBlockEntity cell) {
        super(EnergyCellFeature.MENU.get(), id);
        owner = playerInventory.player;
        blockEntity = cell;
        Container container =
                cell != null ? cell.getInventory() : new SimpleContainer(EnergyCellBlockEntity.INVENTORY_SIZE);
        if (cell != null) {
            clientStored = cell.getStoredEnergy();
            clientCapacity = cell.getCapacity();
            clientMaxTransfer = cell.getMaxTransfer();
            clientNetRate = cell.getNetRatePerTick();
            clientSideModes = cell.getSideModeIds();
            clientRedstoneMode = cell.getRedstoneMode();
            clientHasNetwork = cell.hasActiveNetwork();
        }
        addSlot(new EnergyItemSlot(container, EnergyCellBlockEntity.CHARGE_SLOT, CHARGE_SLOT_X, CHARGE_SLOT_Y));
        addSlot(
                new EnergyItemSlot(
                        container, EnergyCellBlockEntity.DISCHARGE_SLOT, DISCHARGE_SLOT_X, DISCHARGE_SLOT_Y));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(
                        new Slot(
                                playerInventory,
                                col + row * 9 + 9,
                                PLAYER_X + col * SLOT_SPACING,
                                PLAYER_Y + row * SLOT_SPACING));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, PLAYER_X + col * SLOT_SPACING, HOTBAR_Y));
        }
    }

    public long getStored() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.getStoredEnergy() : clientStored;
    }

    public long getCapacity() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.getCapacity() : clientCapacity;
    }

    public int getMaxTransfer() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.getMaxTransfer() : clientMaxTransfer;
    }

    public long getNetRate() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.getNetRatePerTick() : clientNetRate;
    }

    public EnergySideMode getSideMode(Direction side) {
        if (blockEntity != null && !owner.level().isClientSide()) {
            return blockEntity.getSideMode(side);
        }
        int ord = side.ordinal();
        return ord < clientSideModes.size() ? EnergySideMode.byId(clientSideModes.get(ord)) : EnergySideMode.BOTH;
    }

    public int getRedstoneMode() {
        return blockEntity != null && !owner.level().isClientSide()
                ? blockEntity.getRedstoneMode()
                : clientRedstoneMode;
    }

    public boolean hasActiveNetwork() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.hasActiveNetwork() : clientHasNetwork;
    }

    public void applySnapshot(EnergyCellSnapshotPayload payload) {
        if (payload.containerId() == containerId) {
            clientStored = payload.stored();
            clientCapacity = payload.capacity();
            clientMaxTransfer = payload.maxTransfer();
            clientNetRate = payload.netRatePerTick();
            clientSideModes = payload.sideModes();
            clientRedstoneMode = payload.redstoneMode();
            clientHasNetwork = payload.hasNetwork();
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return player == owner
                && (player.level().isClientSide() || blockEntity != null && blockEntity.canPlayerUse(player));
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || blockEntity == null
                || player.containerMenu != this
                || !stillValid(player)) {
            return false;
        }
        if (buttonId >= BUTTON_SIDE_BASE && buttonId < BUTTON_SIDE_BASE + EnergyCellData.SIDE_COUNT) {
            blockEntity.cycleSideMode(Direction.values()[buttonId - BUTTON_SIDE_BASE]);
            sendSnapshot(serverPlayer);
            return true;
        }
        if (buttonId == BUTTON_REDSTONE) {
            blockEntity.cycleRedstoneMode();
            sendSnapshot(serverPlayer);
            return true;
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < EnergyCellBlockEntity.INVENTORY_SIZE) {
            if (!moveItemStackTo(stack, EnergyCellBlockEntity.INVENTORY_SIZE, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (!isEnergyItem(stack) || !moveItemStackTo(stack, 0, EnergyCellBlockEntity.INVENTORY_SIZE, false)) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (owner instanceof ServerPlayer serverPlayer && blockEntity != null && stillValid(owner)) {
            syncTicks++;
            int rev = blockEntity.getRevision();
            if (rev != lastSyncedRevision || syncTicks % SYNC_INTERVAL_TICKS == 0) {
                sendSnapshot(serverPlayer);
            }
        }
    }

    private void sendSnapshot(ServerPlayer target) {
        if (blockEntity == null) {
            return;
        }
        lastSyncedRevision = blockEntity.getRevision();
        PacketDistributor.sendToPlayer(
                target,
                new EnergyCellSnapshotPayload(
                        containerId,
                        blockEntity.getStoredEnergy(),
                        blockEntity.getCapacity(),
                        blockEntity.getMaxTransfer(),
                        blockEntity.getNetRatePerTick(),
                        blockEntity.getSideModeIds(),
                        blockEntity.getRedstoneMode(),
                        blockEntity.hasActiveNetwork()));
    }

    private static boolean isEnergyItem(ItemStack stack) {
        return !stack.isEmpty() && ItemAccess.forStack(stack).getCapability(Capabilities.Energy.ITEM) != null;
    }

    private static final class EnergyItemSlot extends Slot {
        private EnergyItemSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return isEnergyItem(stack);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }
}
