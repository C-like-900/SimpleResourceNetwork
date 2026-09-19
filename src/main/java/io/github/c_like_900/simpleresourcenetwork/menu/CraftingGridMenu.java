package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.CraftingGridBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.Collections;
import java.util.List;

/**
 * Menu for the Crafting Terminal combining network inventory with a 3x3 crafting grid.
 */
public class CraftingGridMenu extends AbstractContainerMenu {
    private final CraftingGridBlockEntity blockEntity;
    private final ContainerLevelAccess access;
    private final Player player;
    private final TransientCraftingContainer craftSlots = new TransientCraftingContainer(this, 3, 3);
    private final ResultContainer resultSlots = new ResultContainer();

    // Client constructor
    public CraftingGridMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory,
                (CraftingGridBlockEntity) playerInventory.player.level().getBlockEntity(extraData.readBlockPos()));
    }

    // Server constructor
    public CraftingGridMenu(int containerId, Inventory playerInventory, CraftingGridBlockEntity blockEntity) {
        super(ModMenuTypes.CRAFTING_GRID_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.player = playerInventory.player;
        this.access = blockEntity != null && blockEntity.getLevel() != null
                ? ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos())
                : ContainerLevelAccess.NULL;

        // Slot 0: Crafting Result Slot
        this.addSlot(new ResultSlot(playerInventory.player, this.craftSlots, this.resultSlots, 0, 102, 80));

        // Slots 1-9: 3x3 Crafting Grid Slots
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                this.addSlot(new Slot(this.craftSlots, col + row * 3, 20 + col * 18, 62 + row * 18));
            }
        }

        // Player Inventory (3 rows x 9 cols)
        int startX = 20;
        int startY = 128;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, startX + col * 18, startY + row * 18));
            }
        }

        // Player Hotbar (1 row x 9 cols)
        int hotbarY = startY + 58;
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, startX + col * 18, hotbarY));
        }

        // Populate crafting slots from blockEntity AFTER all slots are added!
        if (blockEntity != null) {
            for (int i = 0; i < 9; i++) {
                craftSlots.setItem(i, blockEntity.getCraftMatrix().getStackInSlot(i));
            }
        }

        // Trigger initial recipe check
        slotsChanged(this.craftSlots);

        if (!player.level().isClientSide() && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            syncToPlayer(serverPlayer);
        }
    }

    private List<ItemStack> clientStoredItems = new java.util.ArrayList<>();
    private int syncTicks = 0;

    public CraftingGridBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public void setClientStoredItems(List<ItemStack> items) {
        this.clientStoredItems = items;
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

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (!this.player.level().isClientSide() && this.player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            syncTicks++;
            if (syncTicks >= 10 || syncTicks == 1) {
                syncTicks = 1;
                syncToPlayer(serverPlayer);
            }
        }
    }

    public void syncToPlayer(net.minecraft.server.level.ServerPlayer serverPlayer) {
        if (this.blockEntity != null && this.blockEntity.getNetwork() != null) {
            List<ItemStack> items = this.blockEntity.getNetwork().getAllStoredItems();
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(serverPlayer, new io.github.c_like_900.simpleresourcenetwork.network.payload.SyncGridItemsPayload(items));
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
    public void slotsChanged(Container container) {
        super.slotsChanged(container);
        Level level = this.player.level();
        if (!level.isClientSide() && level instanceof ServerLevel serverLevel) {
            net.minecraft.world.item.crafting.CraftingInput craftInput = this.craftSlots.asCraftInput();
            net.minecraft.server.level.ServerPlayer serverPlayer = (net.minecraft.server.level.ServerPlayer) this.player;
            ItemStack result = ItemStack.EMPTY;
            java.util.Optional<net.minecraft.world.item.crafting.RecipeHolder<net.minecraft.world.item.crafting.CraftingRecipe>> optional =
                    serverLevel.getServer().getRecipeManager().getRecipeFor(
                            net.minecraft.world.item.crafting.RecipeType.CRAFTING,
                            craftInput,
                            serverLevel);
            if (optional.isPresent()) {
                net.minecraft.world.item.crafting.RecipeHolder<net.minecraft.world.item.crafting.CraftingRecipe> recipeHolder = optional.get();
                net.minecraft.world.item.crafting.CraftingRecipe recipe = recipeHolder.value();
                if (this.resultSlots.setRecipeUsed(serverPlayer, recipeHolder)) {
                    ItemStack assembled = recipe.assemble(craftInput);
                    if (assembled.isItemEnabled(serverLevel.enabledFeatures())) {
                        result = assembled;
                    }
                }
            }
            this.resultSlots.setItem(0, result);
            this.setRemoteSlot(0, result);
            serverPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket(
                    this.containerId,
                    this.incrementStateId(),
                    0,
                    result
            ));

            if (blockEntity != null) {
                for (int i = 0; i < 9; i++) {
                    blockEntity.getCraftMatrix().setStackInSlot(i, craftSlots.getItem(i));
                }
            }
        }
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        // Persist items into block entity rather than dropping
        if (blockEntity != null && !player.level().isClientSide()) {
            for (int i = 0; i < 9; i++) {
                blockEntity.getCraftMatrix().setStackInSlot(i, craftSlots.getItem(i));
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            itemstack = stackInSlot.copy();

            if (index == 0) {
                // Result slot: craft into inventory
                if (!this.moveItemStackTo(stackInSlot, 10, 46, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stackInSlot, itemstack);
            } else if (index >= 1 && index < 10) {
                // From craft matrix to inventory
                if (!this.moveItemStackTo(stackInSlot, 10, 46, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (index >= 10) {
                // From player inventory: shift click sends to network or crafting matrix
                if (blockEntity != null && blockEntity.getNetwork() != null) {
                    ItemStack remaining = blockEntity.getNetwork().insertItem(stackInSlot, false);
                    slot.set(remaining);
                    if (remaining.isEmpty()) {
                        slot.onTake(player, stackInSlot);
                    }
                    if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                        syncToPlayer(serverPlayer);
                    }
                    return itemstack;
                }
            }

            if (stackInSlot.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }

            if (stackInSlot.getCount() == itemstack.getCount()) {
                return ItemStack.EMPTY;
            }

            slot.onTake(player, stackInSlot);
        }
        return itemstack;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(this.access, player, ModBlocks.CRAFTING_GRID.get());
    }
}
