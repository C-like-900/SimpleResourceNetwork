package io.github.c_like_900.simpleresourcenetwork.essence;

import io.github.c_like_900.simpleresourcenetwork.compat.IndustrialForegoingSoulsBridge;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import org.jetbrains.annotations.Nullable;

/** Menu for SoulPhylactery (Филактерия). */
public final class SoulPhylacteryMenu extends AbstractContainerMenu {
    public static final int WIDTH = 246;
    public static final int HEIGHT = 224;
    public static final int PLAYER_X = 43;
    public static final int PLAYER_Y = 126;
    public static final int HOTBAR_Y = 184;
    public static final int SLOT_SPACING = 18;
    public static final int BUTTON_TOGGLE_HARVEST = 0;
    public static final int BUTTON_CYCLE_MODE = 1;
    private static final int SYNC_INTERVAL_TICKS = 5;

    private final @Nullable SoulPhylacteryBlockEntity blockEntity;
    private final Player owner;
    private long clientStored;
    private long clientCapacity = SoulPhylacteryBlockEntity.BASE_CAPACITY;
    private long clientNetRate;
    private EssenceTransferMode clientMode = EssenceTransferMode.BUFFER;
    private boolean clientHarvestEnabled = true;
    private int clientRadius = SoulPhylacteryBlockEntity.BASE_RADIUS;
    private boolean clientHasNetwork;
    private boolean clientSoulsModLoaded;
    private int syncTicks;
    private int lastSyncedRevision = -1;

    public SoulPhylacteryMenu(int id, Inventory playerInventory, RegistryFriendlyByteBuf extra) {
        this(
                id,
                playerInventory,
                playerInventory.player.level().getBlockEntity(extra.readBlockPos())
                                instanceof SoulPhylacteryBlockEntity phylactery
                        ? phylactery
                        : null);
    }

    public SoulPhylacteryMenu(int id, Inventory playerInventory, @Nullable SoulPhylacteryBlockEntity phylactery) {
        super(EssenceFeature.SOUL_MENU.get(), id);
        owner = playerInventory.player;
        blockEntity = phylactery;
        clientSoulsModLoaded = IndustrialForegoingSoulsBridge.isModLoaded();
        if (phylactery != null) {
            clientStored = phylactery.getStoredSouls();
            clientCapacity = phylactery.getCapacity();
            clientNetRate = phylactery.getNetRatePerTick();
            clientMode = phylactery.getMode();
            clientHarvestEnabled = phylactery.isHarvestEnabled();
            clientRadius = phylactery.getCollectRadius();
            clientHasNetwork = phylactery.hasActiveNetwork();
        }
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

    public long getStoredSouls() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.getStoredSouls() : clientStored;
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

    public boolean isHarvestEnabled() {
        return blockEntity != null && !owner.level().isClientSide()
                ? blockEntity.isHarvestEnabled()
                : clientHarvestEnabled;
    }

    public int getCollectRadius() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.getCollectRadius() : clientRadius;
    }

    public boolean hasActiveNetwork() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.hasActiveNetwork() : clientHasNetwork;
    }

    public boolean isSoulsModLoaded() {
        return clientSoulsModLoaded;
    }

    public void applySnapshot(SoulPhylacterySnapshotPayload payload) {
        if (payload.containerId() == containerId) {
            clientStored = payload.storedSouls();
            clientCapacity = payload.capacity();
            clientNetRate = payload.netRatePerTick();
            clientMode = EssenceTransferMode.byId(payload.mode());
            clientHarvestEnabled = payload.harvestEnabled();
            clientRadius = payload.collectRadius();
            clientHasNetwork = payload.hasNetwork();
            clientSoulsModLoaded = payload.soulsModLoaded();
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
        if (buttonId == BUTTON_TOGGLE_HARVEST) {
            blockEntity.toggleHarvest();
            sendSnapshot(serverPlayer);
            return true;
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
        return ItemStack.EMPTY;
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
                new SoulPhylacterySnapshotPayload(
                        containerId,
                        blockEntity.getStoredSouls(),
                        blockEntity.getCapacity(),
                        blockEntity.getNetRatePerTick(),
                        blockEntity.getMode().ordinal(),
                        blockEntity.isHarvestEnabled(),
                        blockEntity.getCollectRadius(),
                        blockEntity.hasActiveNetwork(),
                        IndustrialForegoingSoulsBridge.isModLoaded()));
    }
}
