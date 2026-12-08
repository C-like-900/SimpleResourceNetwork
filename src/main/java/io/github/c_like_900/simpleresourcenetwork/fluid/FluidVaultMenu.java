package io.github.c_like_900.simpleresourcenetwork.fluid;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.resource.ResourceStack;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/** Server-authoritative menu for FluidVault; fluid transfers execute inside atomic NeoForge transactions. */
public final class FluidVaultMenu extends AbstractContainerMenu {
    public static final int WIDTH = 240;
    public static final int HEIGHT = 270;
    public static final int CELL_X = 39;
    public static final int CELL_Y = 25;
    public static final int PLAYER_X = 39;
    public static final int PLAYER_Y = 166;
    public static final int HOTBAR_Y = 224;
    public static final int CELL_COUNT = FluidVaultData.MAX_CELLS;
    public static final int SLOT_SPACING = 18;

    private final @Nullable FluidVaultBlockEntity blockEntity;
    private final Player owner;
    private final FluidResource[] clientFluids = new FluidResource[CELL_COUNT];
    private final int[] clientAmounts = new int[CELL_COUNT];
    private int clientActiveSlots = FluidVaultBlockEntity.BASE_CELLS;
    private int clientCellCapacityMb = FluidVaultBlockEntity.BASE_CELL_CAPACITY_MB;
    private boolean clientHasNetwork;
    private int lastSyncedRevision = -1;

    public FluidVaultMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(
                id,
                inventory,
                inventory.player.level().getBlockEntity(extra.readBlockPos()) instanceof FluidVaultBlockEntity vault
                        ? vault
                        : null);
    }

    public FluidVaultMenu(int id, Inventory inventory, @Nullable FluidVaultBlockEntity vault) {
        super(FluidFeature.VAULT_MENU.get(), id);
        owner = inventory.player;
        blockEntity = vault;
        Arrays.fill(clientFluids, FluidResource.EMPTY);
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

    public @Nullable FluidVaultBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public int getActiveSlots() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.getActiveSlots() : clientActiveSlots;
    }

    public int getCellCapacityMb() {
        return blockEntity != null && !owner.level().isClientSide()
                ? blockEntity.getCellCapacityMb()
                : clientCellCapacityMb;
    }

    public boolean hasActiveNetwork() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.hasActiveNetwork() : clientHasNetwork;
    }

    public FluidResource getCellFluid(int cell) {
        if (cell < 0 || cell >= CELL_COUNT) {
            return FluidResource.EMPTY;
        }
        return blockEntity != null && !owner.level().isClientSide()
                ? blockEntity.getCellFluid(cell)
                : clientFluids[cell];
    }

    public int getCellAmount(int cell) {
        if (cell < 0 || cell >= CELL_COUNT) {
            return 0;
        }
        return blockEntity != null && !owner.level().isClientSide()
                ? blockEntity.getCellAmount(cell)
                : clientAmounts[cell];
    }

    public void applySnapshot(FluidVaultSnapshotPayload payload) {
        if (payload.containerId() == containerId) {
            applyVaultSnapshot(payload.activeSlots(), payload.cellCapacityMb(), payload.hasNetwork(), payload.data());
        }
    }

    private void applyVaultSnapshot(int slots, int capacityMb, boolean network, FluidVaultData data) {
        clientActiveSlots = slots;
        clientCellCapacityMb = capacityMb;
        clientHasNetwork = network;
        Arrays.fill(clientFluids, FluidResource.EMPTY);
        Arrays.fill(clientAmounts, 0);
        for (FluidVaultData.Cell cell : data.cells()) {
            clientFluids[cell.slot()] = cell.fluid();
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
        ItemAccess cursorAccess = ItemAccess.forPlayerCursor(player, this).oneByOne();
        ResourceHandler<FluidResource> itemFluid = cursorAccess.getCapability(Capabilities.Fluid.ITEM);
        if (itemFluid == null) {
            return false;
        }
        ResourceHandler<FluidResource> targetHandler =
                shift ? blockEntity.getFluidHandler() : blockEntity.getSingleCellHandler(cell);
        boolean preferFillItem = button == 1;
        ResourceStack<FluidResource> moved = null;
        boolean filledItem = false;
        try (Transaction transaction = Transaction.openRoot()) {
            if (preferFillItem) {
                moved =
                        ResourceHandlerUtil.moveFirst(
                                targetHandler, itemFluid, r -> true, Integer.MAX_VALUE, transaction);
                if (moved != null) {
                    filledItem = true;
                } else {
                    moved =
                            ResourceHandlerUtil.moveFirst(
                                    itemFluid, targetHandler, r -> true, Integer.MAX_VALUE, transaction);
                }
            } else {
                moved =
                        ResourceHandlerUtil.moveFirst(
                                itemFluid, targetHandler, r -> true, Integer.MAX_VALUE, transaction);
                if (moved == null) {
                    moved =
                            ResourceHandlerUtil.moveFirst(
                                    targetHandler, itemFluid, r -> true, Integer.MAX_VALUE, transaction);
                    if (moved != null) {
                        filledItem = true;
                    }
                }
            }
            if (moved == null || moved.isEmpty()) {
                return false;
            }
            transaction.commit();
        }
        FluidUtil.triggerSoundAndGameEvent(moved.resource(), player.level(), player.position(), player, filledItem);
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
        ItemAccess access = ItemAccess.forPlayerSlot(player, slot.getContainerSlot()).oneByOne();
        ResourceHandler<FluidResource> itemFluid = access.getCapability(Capabilities.Fluid.ITEM);
        if (itemFluid == null) {
            return ItemStack.EMPTY;
        }
        ResourceStack<FluidResource> moved;
        try (Transaction transaction = Transaction.openRoot()) {
            moved =
                    ResourceHandlerUtil.moveFirst(
                            itemFluid, blockEntity.getFluidHandler(), r -> true, Integer.MAX_VALUE, transaction);
            if (moved == null || moved.isEmpty()) {
                return ItemStack.EMPTY;
            }
            transaction.commit();
        }
        FluidUtil.triggerSoundAndGameEvent(moved.resource(), player.level(), player.position(), player, false);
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
                new FluidVaultSnapshotPayload(
                        containerId,
                        blockEntity.getActiveSlots(),
                        blockEntity.getCellCapacityMb(),
                        blockEntity.hasActiveNetwork(),
                        blockEntity.getVaultData()));
    }
}
