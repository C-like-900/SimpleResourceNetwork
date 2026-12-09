package io.github.c_like_900.simpleresourcenetwork.gas;

import io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/** Server-authoritative menu for GasVault (Газохранилище) supporting Mekanism chemical containers. */
public final class GasVaultMenu extends AbstractContainerMenu {
    public static final int WIDTH = 240;
    public static final int HEIGHT = 246;
    public static final int CELL_X = 39;
    public static final int CELL_Y = 25;
    public static final int PLAYER_X = 39;
    public static final int PLAYER_Y = 166;
    public static final int HOTBAR_Y = 224;
    public static final int CELL_COUNT = GasVaultData.MAX_CELLS;
    public static final int SLOT_SPACING = 18;

    private final @Nullable GasVaultBlockEntity blockEntity;
    private final Player owner;
    private final ChemicalResource[] clientChemicals = new ChemicalResource[CELL_COUNT];
    private final long[] clientAmounts = new long[CELL_COUNT];
    private int clientActiveSlots = GasVaultBlockEntity.BASE_CELLS;
    private long clientCellCapacityMb = GasVaultBlockEntity.BASE_CELL_CAPACITY_MB;
    private boolean clientHasNetwork;
    private int lastSyncedRevision = -1;

    public GasVaultMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(
                id,
                inventory,
                inventory.player.level().getBlockEntity(extra.readBlockPos()) instanceof GasVaultBlockEntity vault
                        ? vault
                        : null);
    }

    public GasVaultMenu(int id, Inventory inventory, @Nullable GasVaultBlockEntity vault) {
        super(GasFeature.VAULT_MENU.get(), id);
        owner = inventory.player;
        blockEntity = vault;
        Arrays.fill(clientChemicals, ChemicalResource.EMPTY);
        if (vault != null) {
            applyVaultSnapshot(
                    vault.getActiveSlots(), vault.getCellCapacityMb(), vault.hasActiveNetwork(), vault.getVaultData());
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
    }

    public @Nullable GasVaultBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public int getActiveSlots() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.getActiveSlots() : clientActiveSlots;
    }

    public long getCellCapacityMb() {
        return blockEntity != null && !owner.level().isClientSide()
                ? blockEntity.getCellCapacityMb()
                : clientCellCapacityMb;
    }

    public boolean hasActiveNetwork() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.hasActiveNetwork() : clientHasNetwork;
    }

    public ChemicalResource getCellChemical(int cell) {
        if (cell < 0 || cell >= CELL_COUNT) {
            return ChemicalResource.EMPTY;
        }
        return blockEntity != null && !owner.level().isClientSide()
                ? blockEntity.getCellChemical(cell)
                : clientChemicals[cell];
    }

    public long getCellAmount(int cell) {
        if (cell < 0 || cell >= CELL_COUNT) {
            return 0L;
        }
        return blockEntity != null && !owner.level().isClientSide()
                ? blockEntity.getCellAmount(cell)
                : clientAmounts[cell];
    }

    public void applySnapshot(GasVaultSnapshotPayload payload) {
        if (payload.containerId() == containerId) {
            applyVaultSnapshot(payload.activeSlots(), payload.cellCapacityMb(), payload.hasNetwork(), payload.data());
        }
    }

    private void applyVaultSnapshot(int slots, long capacityMb, boolean network, GasVaultData data) {
        clientActiveSlots = slots;
        clientCellCapacityMb = capacityMb;
        clientHasNetwork = network;
        Arrays.fill(clientChemicals, ChemicalResource.EMPTY);
        Arrays.fill(clientAmounts, 0L);
        for (GasVaultData.Cell cell : data.cells()) {
            clientChemicals[cell.slot()] = cell.chemical();
            clientAmounts[cell.slot()] = cell.amount();
        }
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

    public boolean handleCellClick(ServerPlayer player, int cell, int button, boolean shift) {
        if (!canMutate(player) || blockEntity == null || cell < 0 || cell >= CELL_COUNT) {
            return false;
        }
        if (button != 0 && button != 1) {
            return false;
        }
        ItemStack carried = getCarried();
        if (carried.isEmpty()) {
            return false;
        }
        IChemicalStorageHandler itemChemical = MekanismChemicalBridge.getItemHandler(carried);
        if (itemChemical == null) {
            return false;
        }
        IChemicalStorageHandler targetHandler =
                shift ? blockEntity.getChemicalHandler() : blockEntity.getSingleCellHandler(cell);
        MekanismChemicalBridge.TransferResult moved;
        if (button == 1) {
            moved =
                    MekanismChemicalBridge.moveFirst(
                            targetHandler, itemChemical, ChemicalResource.EMPTY, Long.MAX_VALUE);
            if (!moved.moved()) {
                moved =
                        MekanismChemicalBridge.moveFirst(
                                itemChemical, targetHandler, ChemicalResource.EMPTY, Long.MAX_VALUE);
            }
        } else {
            moved =
                    MekanismChemicalBridge.moveFirst(
                            itemChemical, targetHandler, ChemicalResource.EMPTY, Long.MAX_VALUE);
            if (!moved.moved()) {
                moved =
                        MekanismChemicalBridge.moveFirst(
                                targetHandler, itemChemical, ChemicalResource.EMPTY, Long.MAX_VALUE);
            }
        }
        if (!moved.moved()) {
            return false;
        }
        player.level()
                .playSound(null, player.blockPosition(), SoundEvents.BREEZE_IDLE_AIR, SoundSource.PLAYERS, 0.5f, 1.25f);
        sendSnapshot(player);
        broadcastChanges();
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (!canMutate(player) || blockEntity == null || index < 0 || index >= slots.size()) {
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        IChemicalStorageHandler itemChemical = MekanismChemicalBridge.getItemHandler(slot.getItem());
        if (itemChemical == null) {
            return ItemStack.EMPTY;
        }
        var moved =
                MekanismChemicalBridge.moveFirst(
                        itemChemical, blockEntity.getChemicalHandler(), ChemicalResource.EMPTY, Long.MAX_VALUE);
        if (!moved.moved()) {
            return ItemStack.EMPTY;
        }
        slot.setChanged();
        player.level()
                .playSound(null, player.blockPosition(), SoundEvents.BREEZE_IDLE_AIR, SoundSource.PLAYERS, 0.5f, 1.25f);
        if (player instanceof ServerPlayer serverPlayer) {
            sendSnapshot(serverPlayer);
        }
        broadcastChanges();
        return ItemStack.EMPTY;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (owner instanceof ServerPlayer serverPlayer && blockEntity != null && stillValid(owner)) {
            int rev = blockEntity.getRevision();
            if (rev != lastSyncedRevision) {
                lastSyncedRevision = rev;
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
                new GasVaultSnapshotPayload(
                        containerId,
                        blockEntity.getActiveSlots(),
                        blockEntity.getCellCapacityMb(),
                        blockEntity.hasActiveNetwork(),
                        blockEntity.getVaultData()));
    }
}
