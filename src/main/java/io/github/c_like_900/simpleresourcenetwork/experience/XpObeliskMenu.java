package io.github.c_like_900.simpleresourcenetwork.experience;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import org.jetbrains.annotations.Nullable;

/** Server-authoritative menu for XpObelisk with level exchange, orb magnet toggle, and XP bottle conversion. */
public final class XpObeliskMenu extends AbstractContainerMenu {
    public static final int WIDTH = 248;
    public static final int HEIGHT = 224;
    public static final int INPUT_SLOT_X = 154;
    public static final int OUTPUT_SLOT_X = 206;
    public static final int BOTTLE_SLOT_Y = 110;
    public static final int PLAYER_X = 44;
    public static final int PLAYER_Y = 142;
    public static final int HOTBAR_Y = 200;
    public static final int SLOT_SPACING = 18;

    public static final int BUTTON_DEPOSIT_1 = 0;
    public static final int BUTTON_DEPOSIT_10 = 1;
    public static final int BUTTON_DEPOSIT_ALL = 2;
    public static final int BUTTON_WITHDRAW_1 = 3;
    public static final int BUTTON_WITHDRAW_10 = 4;
    public static final int BUTTON_WITHDRAW_TO_30 = 5;
    public static final int BUTTON_WITHDRAW_ALL = 6;
    public static final int BUTTON_TOGGLE_MAGNET = 7;
    public static final int BUTTON_FILL_BOTTLE = 8;

    private static final int SYNC_INTERVAL_TICKS = 5;

    private final @Nullable XpObeliskBlockEntity blockEntity;
    private final Player owner;
    private long clientStoredXp;
    private long clientCapacity = XpObeliskBlockEntity.BASE_CAPACITY;
    private boolean clientMagnetEnabled = true;
    private int clientCollectRadius = XpObeliskBlockEntity.BASE_RADIUS;
    private boolean clientHasNetwork;
    private int syncTicks;
    private int lastSyncedRevision = -1;

    public XpObeliskMenu(int id, Inventory playerInventory, RegistryFriendlyByteBuf extra) {
        this(
                id,
                playerInventory,
                playerInventory.player.level().getBlockEntity(extra.readBlockPos())
                                instanceof XpObeliskBlockEntity obelisk
                        ? obelisk
                        : null);
    }

    public XpObeliskMenu(int id, Inventory playerInventory, @Nullable XpObeliskBlockEntity obelisk) {
        super(XpObeliskFeature.MENU.get(), id);
        owner = playerInventory.player;
        blockEntity = obelisk;
        Container container =
                obelisk != null ? obelisk.getInventory() : new SimpleContainer(XpObeliskBlockEntity.INVENTORY_SIZE);
        if (obelisk != null) {
            clientStoredXp = obelisk.getStoredXp();
            clientCapacity = obelisk.getCapacity();
            clientMagnetEnabled = obelisk.isMagnetEnabled();
            clientCollectRadius = obelisk.getCollectRadius();
            clientHasNetwork = obelisk.hasActiveNetwork();
        }
        addSlot(
                new Slot(container, XpObeliskBlockEntity.INPUT_SLOT, INPUT_SLOT_X, BOTTLE_SLOT_Y) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return stack.is(Items.GLASS_BOTTLE) || stack.is(Items.EXPERIENCE_BOTTLE);
                    }
                });
        addSlot(
                new Slot(container, XpObeliskBlockEntity.OUTPUT_SLOT, OUTPUT_SLOT_X, BOTTLE_SLOT_Y) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return false;
                    }
                });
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

    public long getStoredXp() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.getStoredXp() : clientStoredXp;
    }

    public long getCapacity() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.getCapacity() : clientCapacity;
    }

    public boolean isMagnetEnabled() {
        return blockEntity != null && !owner.level().isClientSide()
                ? blockEntity.isMagnetEnabled()
                : clientMagnetEnabled;
    }

    public int getCollectRadius() {
        return blockEntity != null && !owner.level().isClientSide()
                ? blockEntity.getCollectRadius()
                : clientCollectRadius;
    }

    public boolean hasActiveNetwork() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.hasActiveNetwork() : clientHasNetwork;
    }

    public void applySnapshot(XpObeliskSnapshotPayload payload) {
        if (payload.containerId() == containerId) {
            clientStoredXp = payload.storedXp();
            clientCapacity = payload.capacity();
            clientMagnetEnabled = payload.magnetEnabled();
            clientCollectRadius = payload.collectRadius();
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
        boolean handled =
                switch (buttonId) {
                    case BUTTON_DEPOSIT_1 -> {
                        blockEntity.depositFromPlayer(serverPlayer, 1);
                        yield true;
                    }
                    case BUTTON_DEPOSIT_10 -> {
                        blockEntity.depositFromPlayer(serverPlayer, 10);
                        yield true;
                    }
                    case BUTTON_DEPOSIT_ALL -> {
                        blockEntity.depositFromPlayer(serverPlayer, -1);
                        yield true;
                    }
                    case BUTTON_WITHDRAW_1 -> {
                        blockEntity.withdrawToPlayer(serverPlayer, 1);
                        yield true;
                    }
                    case BUTTON_WITHDRAW_10 -> {
                        blockEntity.withdrawToPlayer(serverPlayer, 10);
                        yield true;
                    }
                    case BUTTON_WITHDRAW_TO_30 -> {
                        blockEntity.withdrawToTargetLevel(serverPlayer, 30);
                        yield true;
                    }
                    case BUTTON_WITHDRAW_ALL -> {
                        blockEntity.withdrawToPlayer(serverPlayer, -1);
                        yield true;
                    }
                    case BUTTON_TOGGLE_MAGNET -> {
                        blockEntity.toggleMagnet();
                        yield true;
                    }
                    case BUTTON_FILL_BOTTLE -> {
                        blockEntity.fillBottleFromSlot();
                        yield true;
                    }
                    default -> false;
                };
        if (handled) {
            sendSnapshot(serverPlayer);
            broadcastChanges();
        }
        return handled;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < XpObeliskBlockEntity.INVENTORY_SIZE) {
            if (!moveItemStackTo(stack, XpObeliskBlockEntity.INVENTORY_SIZE, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (!(stack.is(Items.GLASS_BOTTLE) || stack.is(Items.EXPERIENCE_BOTTLE))
                    || !moveItemStackTo(stack, 0, 1, false)) {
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
                new XpObeliskSnapshotPayload(
                        containerId,
                        blockEntity.getStoredXp(),
                        blockEntity.getCapacity(),
                        blockEntity.isMagnetEnabled(),
                        blockEntity.getCollectRadius(),
                        blockEntity.hasActiveNetwork()));
    }
}
