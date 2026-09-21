package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.GridBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.payload.SyncCraftablePayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.SyncGridItemsPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Container menu for the Storage Grid Terminal (both stationary block and wireless handheld item).
 */
public class GridMenu extends AbstractContainerMenu {
    protected final GridBlockEntity blockEntity;
    protected final BlockPos targetPos;
    protected final boolean isWireless;
    protected final boolean isUniversal;
    protected final ContainerLevelAccess access;
    protected final Player player;
    private List<ItemStack> clientStoredItems = new ArrayList<>();
    private List<PatternData> clientCraftablePatterns = new ArrayList<>();
    private int syncTicks = 0;

    // Client constructor
    public GridMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(ModMenuTypes.GRID_MENU.get(), containerId, playerInventory, null, extraData.readBlockPos(),
                extraData.readableBytes() > 0 && extraData.readBoolean(),
                extraData.readableBytes() > 0 && extraData.readBoolean());
    }

    // Server constructor for Block
    public GridMenu(int containerId, Inventory playerInventory, GridBlockEntity blockEntity) {
        this(ModMenuTypes.GRID_MENU.get(), containerId, playerInventory, blockEntity,
                blockEntity != null ? blockEntity.getBlockPos() : BlockPos.ZERO, false, false);
    }

    // Server constructor for Wireless Item
    public GridMenu(int containerId, Inventory playerInventory, BlockPos controllerPos, boolean isWireless, boolean isUniversal) {
        this(ModMenuTypes.GRID_MENU.get(), containerId, playerInventory, null, controllerPos, isWireless, isUniversal);
    }

    // Master constructor
    protected GridMenu(MenuType<?> menuType, int containerId, Inventory playerInventory,
                       @Nullable GridBlockEntity blockEntity, BlockPos targetPos,
                       boolean isWireless, boolean isUniversal) {
        super(menuType, containerId);
        this.blockEntity = blockEntity;
        this.targetPos = targetPos;
        this.isWireless = isWireless;
        this.isUniversal = isUniversal;
        this.player = playerInventory.player;
        this.access = !isWireless && blockEntity != null && blockEntity.getLevel() != null
                ? ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos())
                : ContainerLevelAccess.NULL;

        addInventorySlots(playerInventory);

        if (!player.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
            syncToPlayer(serverPlayer);
        }
    }

    protected void addInventorySlots(Inventory playerInventory) {
        // Player Inventory (3 rows x 9 columns) at startY = 176, centered in width 254 (startX = 46)
        int startX = 46;
        int startY = 176;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, startX + col * 18, startY + row * 18));
            }
        }

        // Player Hotbar (1 row x 9 columns) at hotbarY = 234
        int hotbarY = 234;
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, startX + col * 18, hotbarY));
        }
    }

    public @Nullable ResourceNetwork getNetwork() {
        if (this.player.level().isClientSide()) {
            return null;
        }
        if (blockEntity != null && blockEntity.getNetwork() != null) {
            return blockEntity.getNetwork();
        }
        if (targetPos != null && player.level() != null) {
            BlockEntity be = player.level().getBlockEntity(targetPos);
            if (be instanceof ControllerBlockEntity controller) {
                return controller.getNetwork();
            } else if (be instanceof GridBlockEntity gridBe) {
                return gridBe.getNetwork();
            }
        }
        return null;
    }

    public GridBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public BlockPos getTargetPos() {
        return targetPos;
    }

    public boolean isWireless() {
        return isWireless;
    }

    public boolean isUniversal() {
        return isUniversal;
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
        ResourceNetwork net = getNetwork();
        if (net != null) {
            return net.getAllStoredItems();
        }
        return Collections.emptyList();
    }

    public List<PatternData> getCraftablePatterns() {
        if (this.player.level().isClientSide()) {
            return clientCraftablePatterns;
        }
        ResourceNetwork net = getNetwork();
        if (net != null) {
            return net.getAllAvailablePatterns();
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
        ResourceNetwork net = getNetwork();
        if (net != null) {
            List<ItemStack> items = net.getAllStoredItems();
            List<PatternData> patterns = net.getAllAvailablePatterns();
            PacketDistributor.sendToPlayer(serverPlayer, new SyncGridItemsPayload(items));
            PacketDistributor.sendToPlayer(serverPlayer, new SyncCraftablePayload(patterns));
        }
    }

    public void handleRequestCraft(PatternData pattern, int count, ServerPlayer serverPlayer) {
        ResourceNetwork net = getNetwork();
        if (net != null) {
            boolean started = net.requestCraft(pattern, count);
            if (started) {
                syncToPlayer(serverPlayer);
            }
        }
    }

    public void insertFromHand(Player player) {
        ResourceNetwork net = getNetwork();
        if (net == null) return;
        ItemStack carried = getCarried();
        if (!carried.isEmpty()) {
            ItemStack remaining = net.insertItem(carried, false);
            setCarried(remaining);
        }
    }

    public void extractToHand(ItemStack target, int amount) {
        ResourceNetwork net = getNetwork();
        if (net == null) return;
        ItemStack carried = getCarried();
        if (carried.isEmpty()) {
            ItemStack extracted = net.extractItem(target, amount, false);
            setCarried(extracted);
        } else if (ItemStack.isSameItemSameComponents(carried, target)) {
            int toExtract = Math.min(amount, carried.getMaxStackSize() - carried.getCount());
            if (toExtract > 0) {
                ItemStack extracted = net.extractItem(target, toExtract, false);
                carried.grow(extracted.getCount());
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            ItemStack copy = stackInSlot.copy();

            // Quick move (Shift-Click) from player inventory into the resource network!
            ResourceNetwork net = getNetwork();
            if (net != null) {
                ItemStack remaining = net.insertItem(stackInSlot, false);
                if (remaining.getCount() == copy.getCount()) {
                    return ItemStack.EMPTY;
                }
                slot.set(remaining);
                if (remaining.isEmpty()) {
                    slot.onTake(player, stackInSlot);
                } else {
                    slot.setChanged();
                }
                if (player instanceof ServerPlayer serverPlayer) {
                    syncToPlayer(serverPlayer);
                }
                return copy;
            }
        }
        return ItemStack.EMPTY;
    }

    protected boolean isHoldingWirelessTerminal(Player player) {
        return player.getMainHandItem().getItem() instanceof WirelessTerminalItem
                || player.getOffhandItem().getItem() instanceof WirelessTerminalItem;
    }

    @Override
    public boolean stillValid(Player player) {
        if (isWireless) {
            ResourceNetwork net = getNetwork();
            return net != null && net.isActive() && isHoldingWirelessTerminal(player);
        }
        return stillValid(this.access, player, ModBlocks.GRID.get());
    }
}
