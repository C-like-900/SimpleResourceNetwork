package io.github.c_like_900.simpleresourcenetwork.essence;

import io.github.c_like_900.simpleresourcenetwork.compat.ArsNouveauBridge;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import org.jetbrains.annotations.Nullable;

/** Menu for SourceVessel (Сосуд истока). */
public final class SourceVesselMenu extends AbstractContainerMenu {
    public static final int WIDTH = 246;
    public static final int HEIGHT = 228;
    public static final int CATALYST_X = 96;
    public static final int CATALYST_Y = 86;
    public static final int PLAYER_X = 43;
    public static final int PLAYER_Y = 128;
    public static final int HOTBAR_Y = 186;
    public static final int SLOT_SPACING = 18;
    public static final int BUTTON_CYCLE_MODE = 0;
    private static final int SYNC_INTERVAL_TICKS = 5;

    private final @Nullable SourceVesselBlockEntity blockEntity;
    private final Player owner;
    private long clientStored;
    private long clientCapacity = SourceVesselBlockEntity.BASE_CAPACITY;
    private long clientNetRate;
    private EssenceTransferMode clientMode = EssenceTransferMode.BUFFER;
    private int clientRadius = SourceVesselBlockEntity.BASE_RADIUS;
    private int clientUpgradeLevel;
    private boolean clientHasNetwork;
    private boolean clientArsLoaded;
    private int syncTicks;
    private int lastSyncedRevision = -1;

    public SourceVesselMenu(int id, Inventory playerInventory, RegistryFriendlyByteBuf extra) {
        this(
                id,
                playerInventory,
                playerInventory.player.level().getBlockEntity(extra.readBlockPos())
                                instanceof SourceVesselBlockEntity vessel
                        ? vessel
                        : null);
    }

    public SourceVesselMenu(int id, Inventory playerInventory, @Nullable SourceVesselBlockEntity vessel) {
        super(EssenceFeature.SOURCE_MENU.get(), id);
        owner = playerInventory.player;
        blockEntity = vessel;
        Container container =
                vessel != null ? vessel.getInventory() : new SimpleContainer(SourceVesselBlockEntity.INVENTORY_SIZE);
        clientArsLoaded = ArsNouveauBridge.isModLoaded();
        if (vessel != null) {
            clientStored = vessel.getStoredSource();
            clientCapacity = vessel.getCapacity();
            clientNetRate = vessel.getNetRatePerTick();
            clientMode = vessel.getMode();
            clientRadius = vessel.getCollectRadius();
            clientUpgradeLevel = vessel.getCapacityUpgradeLevel();
            clientHasNetwork = vessel.hasActiveNetwork();
        }
        addSlot(
                new Slot(container, SourceVesselBlockEntity.CATALYST_SLOT, CATALYST_X, CATALYST_Y) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return SourceVesselBlockEntity.catalystValue(stack) > 0L;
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

    public long getStoredSource() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.getStoredSource() : clientStored;
    }

    public long getCapacity() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.getCapacity() : clientCapacity;
    }

    public long getNetRate() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.getNetRatePerTick() : clientNetRate;
    }

    public EssenceTransferMode getMode() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.getMode() : clientMode;
    }

    public int getCollectRadius() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.getCollectRadius() : clientRadius;
    }

    public int getUpgradeLevel() {
        return blockEntity != null && !owner.level().isClientSide()
                ? blockEntity.getCapacityUpgradeLevel()
                : clientUpgradeLevel;
    }

    public boolean hasActiveNetwork() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.hasActiveNetwork() : clientHasNetwork;
    }

    public boolean isArsLoaded() {
        return clientArsLoaded;
    }

    public void applySnapshot(SourceVesselSnapshotPayload payload) {
        if (payload.containerId() == containerId) {
            clientStored = payload.storedSource();
            clientCapacity = payload.capacity();
            clientNetRate = payload.netRatePerTick();
            clientMode = EssenceTransferMode.byId(payload.mode());
            clientRadius = payload.collectRadius();
            clientUpgradeLevel = payload.upgradeLevel();
            clientHasNetwork = payload.hasNetwork();
            clientArsLoaded = payload.arsLoaded();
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
        if (buttonId == BUTTON_CYCLE_MODE) {
            blockEntity.cycleMode();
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
        if (index == 0) {
            if (!moveItemStackTo(stack, 1, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (SourceVesselBlockEntity.catalystValue(stack) <= 0L || !moveItemStackTo(stack, 0, 1, false)) {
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
                new SourceVesselSnapshotPayload(
                        containerId,
                        blockEntity.getStoredSource(),
                        blockEntity.getCapacity(),
                        blockEntity.getNetRatePerTick(),
                        blockEntity.getMode().ordinal(),
                        blockEntity.getCollectRadius(),
                        blockEntity.getCapacityUpgradeLevel(),
                        blockEntity.hasActiveNetwork(),
                        ArsNouveauBridge.isModLoaded()));
    }
}
