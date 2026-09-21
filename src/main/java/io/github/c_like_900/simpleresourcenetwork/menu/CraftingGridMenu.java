package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.GridBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessCraftingTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessUniversalTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Menu for the Crafting Grid Terminal: extends GridMenu with a 3x3 crafting matrix and result slot.
 */
public class CraftingGridMenu extends GridMenu {
    public static final int MATRIX_START = 0;
    public static final int MATRIX_SIZE = 9;
    public static final int RESULT_SLOT = 9;
    public static final int INV_START = 10;
    public static final int INV_END = 46;

    private SimpleContainer craftSlots;
    private SimpleContainer resultSlots;

    // Client constructor
    public CraftingGridMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, null, extraData.readBlockPos(),
                extraData.readableBytes() > 0 && extraData.readBoolean(),
                extraData.readableBytes() > 0 && extraData.readBoolean());
    }

    // Server constructor for Wireless Item
    public CraftingGridMenu(int containerId, Inventory playerInventory, BlockPos controllerPos, boolean isWireless, boolean isUniversal) {
        this(containerId, playerInventory, null, controllerPos, isWireless, isUniversal);
    }

    // Master constructor
    public CraftingGridMenu(int containerId, Inventory playerInventory,
                            @Nullable GridBlockEntity blockEntity, BlockPos targetPos,
                            boolean isWireless, boolean isUniversal) {
        super(ModMenuTypes.CRAFTING_GRID_MENU.get(), containerId, playerInventory, blockEntity, targetPos, isWireless, isUniversal);
    }

    @Override
    protected void addInventorySlots(Inventory playerInventory) {
        if (this.craftSlots == null) {
            this.craftSlots = new SimpleContainer(9) {
                @Override
                public void setChanged() {
                    super.setChanged();
                    updateCraftingResult();
                }
            };
        }
        if (this.resultSlots == null) {
            this.resultSlots = new SimpleContainer(1);
        }

        // 1. 3x3 Crafting Matrix slots (0..8) - initial dummy layout, repositioned by Screen
        int craftX = 30;
        int craftY = 110;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                this.addSlot(new Slot(this.craftSlots, c + r * 3, craftX + c * 18, craftY + r * 18) {
                    @Override
                    public void setChanged() {
                        super.setChanged();
                        updateCraftingResult();
                    }
                });
            }
        }

        // 2. Crafting Result slot (index 9)
        this.addSlot(new Slot(this.resultSlots, 0, craftX + 90, craftY + 18) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public void onTake(Player player, ItemStack stack) {
                onCraftTake(player, stack);
                super.onTake(player, stack);
            }
        });

        // 3. Player Inventory (3 rows x 9 cols, indices 10..36)
        int pStartX = 7;
        int pStartY = 174;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, pStartX + col * 18, pStartY + row * 18));
            }
        }

        // 4. Player Hotbar (1 row x 9 cols, indices 37..45)
        int hotbarY = 232;
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, pStartX + col * 18, hotbarY));
        }
    }

    public Container getCraftSlots() {
        return craftSlots;
    }

    public Container getResultSlots() {
        return resultSlots;
    }

    public void updateCraftingResult() {
        if (craftSlots == null || resultSlots == null) return;
        List<ItemStack> list = new ArrayList<>(9);
        boolean hasAny = false;
        for (int i = 0; i < 9; i++) {
            ItemStack st = craftSlots.getItem(i);
            list.add(st);
            if (!st.isEmpty()) hasAny = true;
        }

        if (!hasAny) {
            resultSlots.setItem(0, ItemStack.EMPTY);
            return;
        }

        if (player.level() instanceof ServerLevel serverLevel) {
            CraftingInput input = CraftingInput.of(3, 3, list);
            Optional<RecipeHolder<CraftingRecipe>> match = serverLevel.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, serverLevel);
            if (match.isPresent()) {
                ItemStack res = match.get().value().assemble(input);
                resultSlots.setItem(0, res);
            } else {
                resultSlots.setItem(0, ItemStack.EMPTY);
            }
        }
    }

    public void onCraftTake(Player player, ItemStack crafted) {
        List<ItemStack> list = new ArrayList<>(9);
        for (int i = 0; i < 9; i++) {
            list.add(craftSlots.getItem(i));
        }
        CraftingInput input = CraftingInput.of(3, 3, list);

        if (player.level() instanceof ServerLevel serverLevel) {
            Optional<RecipeHolder<CraftingRecipe>> match = serverLevel.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, serverLevel);
            if (match.isPresent()) {
                NonNullList<ItemStack> remaining = match.get().value().getRemainingItems(input);
                for (int i = 0; i < 9; i++) {
                    ItemStack slotItem = craftSlots.getItem(i);
                    ItemStack remItem = remaining.get(i);
                    if (!slotItem.isEmpty()) {
                        craftSlots.removeItem(i, 1);
                        slotItem = craftSlots.getItem(i);
                    }
                    if (!remItem.isEmpty()) {
                        if (slotItem.isEmpty()) {
                            craftSlots.setItem(i, remItem);
                        } else if (ItemStack.isSameItemSameComponents(slotItem, remItem)) {
                            remItem.grow(slotItem.getCount());
                            craftSlots.setItem(i, remItem);
                        } else if (!player.getInventory().add(remItem)) {
                            player.drop(remItem, false);
                        }
                    }
                }
            }
        }
        updateCraftingResult();
    }

    public void clearCraftingGrid(ServerPlayer serverPlayer) {
        ResourceNetwork net = getNetwork();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = craftSlots.getItem(i);
            if (!stack.isEmpty()) {
                if (net != null) {
                    ItemStack rem = net.insertItem(stack, false);
                    if (!rem.isEmpty()) {
                        if (!serverPlayer.getInventory().add(rem)) {
                            serverPlayer.drop(rem, false);
                        }
                    }
                } else {
                    if (!serverPlayer.getInventory().add(stack)) {
                        serverPlayer.drop(stack, false);
                    }
                }
                craftSlots.setItem(i, ItemStack.EMPTY);
            }
        }
        updateCraftingResult();
        broadcastChanges();
        if (net != null) {
            syncToPlayer(serverPlayer);
        }
    }

    public void restoreCraftingMatrix(ItemStack held) {
        List<ItemStack> saved = held.get(ModDataComponents.CRAFTING_MATRIX.get());
        if (saved != null) {
            for (int i = 0; i < Math.min(9, saved.size()); i++) {
                craftSlots.setItem(i, saved.get(i).copy());
            }
            updateCraftingResult();
        }
    }

    public void saveCraftingMatrix(Player player) {
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof WirelessCraftingTerminalItem || held.getItem() instanceof WirelessUniversalTerminalItem)) {
            held = player.getOffhandItem();
        }
        if (held.getItem() instanceof WirelessCraftingTerminalItem || held.getItem() instanceof WirelessUniversalTerminalItem) {
            List<ItemStack> list = new ArrayList<>(9);
            for (int i = 0; i < 9; i++) {
                list.add(craftSlots.getItem(i).copy());
            }
            held.set(ModDataComponents.CRAFTING_MATRIX.get(), list);
        }
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        saveCraftingMatrix(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stackInSlot = slot.getItem();
        ItemStack copy = stackInSlot.copy();

        if (index == RESULT_SLOT) {
            // Quick-craft into player inventory (10..45)
            if (!this.moveItemStackTo(stackInSlot, INV_START, INV_END, true)) {
                return ItemStack.EMPTY;
            }
            slot.onQuickCraft(stackInSlot, copy);
            slot.onTake(player, stackInSlot);
            return copy;
        } else if (index < RESULT_SLOT) {
            // From crafting matrix (0..8) to player inventory
            if (!this.moveItemStackTo(stackInSlot, INV_START, INV_END, false)) {
                return ItemStack.EMPTY;
            }
            if (stackInSlot.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            updateCraftingResult();
            return copy;
        } else {
            // From player inventory (10..45): Shift-click sends item into network storage!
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
}
