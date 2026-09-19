package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.AutocraftTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.network.payload.SyncCraftablePayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.SyncGridItemsPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Menu for the Autocrafting Terminal (Терминал автокрафта).
 * Displays both physical stored network items and craftable patterns.
 */
public class AutocraftTerminalMenu extends AbstractContainerMenu {
    private final AutocraftTerminalBlockEntity blockEntity;
    private final Player player;
    private List<ItemStack> clientStoredItems = new ArrayList<>();
    private List<PatternData> clientCraftablePatterns = new ArrayList<>();
    private int syncTicks = 0;

    // Client constructor
    public AutocraftTerminalMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory,
                (AutocraftTerminalBlockEntity) playerInventory.player.level().getBlockEntity(extraData.readBlockPos()));
    }

    // Server constructor
    public AutocraftTerminalMenu(int containerId, Inventory playerInventory, AutocraftTerminalBlockEntity blockEntity) {
        super(ModMenuTypes.AUTOCRAFT_TERMINAL_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.player = playerInventory.player;

        // Player Inventory (3 rows x 9 columns) at y=184
        int startX = 18;
        int startY = 184;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, startX + col * 18, startY + row * 18));
            }
        }

        // Player Hotbar (1 row x 9 columns) at y=242
        int hotbarY = 242;
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, startX + col * 18, hotbarY));
        }

        if (!player.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
            syncToPlayer(serverPlayer);
        }
    }

    public AutocraftTerminalBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public void setClientStoredItems(List<ItemStack> items) {
        this.clientStoredItems = items;
    }

    public void setClientCraftablePatterns(List<PatternData> patterns) {
        this.clientCraftablePatterns = patterns;
    }

    public List<ItemStack> getStoredItems() {
        if (this.player.level().isClientSide()) {
            return clientStoredItems;
        }
        if (blockEntity != null && blockEntity.getNetwork() != null) {
            return blockEntity.getNetwork().getAllStoredItems();
        }
        return Collections.emptyList();
    }

    public List<PatternData> getCraftablePatterns() {
        if (this.player.level().isClientSide()) {
            return clientCraftablePatterns;
        }
        if (blockEntity != null && blockEntity.getNetwork() != null) {
            return blockEntity.getNetwork().getAllAvailablePatterns();
        }
        return Collections.emptyList();
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (!this.player.level().isClientSide() && this.player instanceof ServerPlayer serverPlayer) {
            syncTicks++;
            if (syncTicks >= 10 || syncTicks == 1) {
                syncTicks = 1;
                syncToPlayer(serverPlayer);
            }
        }
    }

    public void syncToPlayer(ServerPlayer serverPlayer) {
        if (this.blockEntity != null && this.blockEntity.getNetwork() != null) {
            List<ItemStack> items = this.blockEntity.getNetwork().getAllStoredItems();
            List<PatternData> patterns = this.blockEntity.getNetwork().getAllAvailablePatterns();
            PacketDistributor.sendToPlayer(serverPlayer, new SyncGridItemsPayload(items));
            PacketDistributor.sendToPlayer(serverPlayer, new SyncCraftablePayload(patterns));
        }
    }

    public void handleRequestCraft(PatternData pattern, int count, ServerPlayer serverPlayer) {
        if (blockEntity != null && blockEntity.getNetwork() != null) {
            boolean started = blockEntity.getNetwork().requestCraft(pattern, count);
            if (started) {
                syncToPlayer(serverPlayer);
            }
        }
    }

    public void insertFromHand(Player player) {
        if (blockEntity == null || blockEntity.getNetwork() == null) return;
        ItemStack carried = getCarried();
        if (!carried.isEmpty()) {
            ItemStack remaining = blockEntity.getNetwork().insertItem(carried, false);
            setCarried(remaining);
        }
    }

    public void extractToHand(ItemStack target, int amount) {
        if (blockEntity == null || blockEntity.getNetwork() == null) return;
        ItemStack carried = getCarried();
        if (carried.isEmpty()) {
            ItemStack extracted = blockEntity.getNetwork().extractItem(target, amount, false);
            setCarried(extracted);
        } else if (ItemStack.isSameItemSameComponents(carried, target)) {
            int toExtract = Math.min(amount, carried.getMaxStackSize() - carried.getCount());
            if (toExtract > 0) {
                ItemStack extracted = blockEntity.getNetwork().extractItem(target, toExtract, false);
                carried.grow(extracted.getCount());
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            if (blockEntity != null && blockEntity.getNetwork() != null) {
                ItemStack remaining = blockEntity.getNetwork().insertItem(stackInSlot, false);
                slot.set(remaining);
                if (remaining.isEmpty()) {
                    slot.onTake(player, stackInSlot);
                }
                if (player instanceof ServerPlayer serverPlayer) {
                    syncToPlayer(serverPlayer);
                }
            }
            return ItemStack.EMPTY;
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return blockEntity != null && !blockEntity.isRemoved();
    }
}
