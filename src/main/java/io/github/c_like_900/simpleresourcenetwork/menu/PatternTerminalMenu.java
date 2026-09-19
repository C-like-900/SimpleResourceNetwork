package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Menu for the Pattern Terminal (Стол кодирования шаблонов).
 * Handles the 3x3 ghost crafting matrix, preview slot, blank/encoded pattern slots, and player inventory.
 */
public class PatternTerminalMenu extends AbstractContainerMenu {
    private final PatternTerminalBlockEntity blockEntity;
    private final Container patternContainer = new SimpleContainer(2);
    private final Container ghostCraftContainer = new SimpleContainer(10);

    // Client constructor
    public PatternTerminalMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, (PatternTerminalBlockEntity) playerInventory.player.level().getBlockEntity(extraData.readBlockPos()));
    }

    // Server constructor
    public PatternTerminalMenu(int containerId, Inventory playerInventory, PatternTerminalBlockEntity blockEntity) {
        super(ModMenuTypes.PATTERN_TERMINAL_MENU.get(), containerId);
        this.blockEntity = blockEntity;

        if (blockEntity != null) {
            patternContainer.setItem(0, blockEntity.getInputPattern());
            patternContainer.setItem(1, blockEntity.getOutputPattern());
            for (int i = 0; i < 9; i++) {
                ghostCraftContainer.setItem(i, blockEntity.getGhostSlot(i));
            }
            ghostCraftContainer.setItem(9, blockEntity.getOutputPreview());
            updateRecipeResult(playerInventory.player);
        }

        // Slots 0..8: 3x3 Ghost Crafting Grid (at x=26, y=20)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int slotIndex = col + row * 3;
                this.addSlot(new Slot(ghostCraftContainer, slotIndex, 26 + col * 18, 20 + row * 18) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return false;
                    }

                    @Override
                    public boolean mayPickup(Player player) {
                        return false;
                    }
                });
            }
        }

        // Slot 9: Output Preview Slot (at x=100, y=38)
        this.addSlot(new Slot(ghostCraftContainer, 9, 100, 38) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public boolean mayPickup(Player player) {
                return false;
            }
        });

        // Slot 10: Blank Pattern Input Slot (at x=142, y=20)
        this.addSlot(new Slot(patternContainer, 0, 142, 20) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(ModItems.BLANK_PATTERN.get()) || stack.is(ModItems.CRAFTING_PATTERN.get());
            }

            @Override
            public void setChanged() {
                super.setChanged();
                if (blockEntity != null) {
                    ItemStack st = patternContainer.getItem(0);
                    blockEntity.setInputPattern(st);
                    if (st.is(ModItems.CRAFTING_PATTERN.get())) {
                        for (int i = 0; i < 9; i++) {
                            ghostCraftContainer.setItem(i, blockEntity.getGhostSlot(i));
                        }
                        updateRecipeResult(playerInventory.player);
                    }
                }
            }
        });

        // Slot 11: Encoded Pattern Output Slot (at x=142, y=56)
        this.addSlot(new Slot(patternContainer, 1, 142, 56) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public void setChanged() {
                super.setChanged();
                if (blockEntity != null) {
                    blockEntity.setOutputPattern(patternContainer.getItem(1));
                }
            }
        });

        // Player Inventory (3 rows x 9 columns at y=94)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 94 + row * 18));
            }
        }

        // Player Hotbar (1 row x 9 columns at y=152)
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * 18, 152));
        }
    }

    public PatternTerminalBlockEntity getBlockEntity() {
        return blockEntity;
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput clickType, Player player) {
        // Handle Ghost 3x3 Grid (Slots 0..8)
        if (slotId >= 0 && slotId < 9) {
            ItemStack carried = getCarried();
            if (button == 1) { // Right click: clear ghost slot
                ghostCraftContainer.setItem(slotId, ItemStack.EMPTY);
            } else { // Left click: set ghost slot or clear if empty
                ghostCraftContainer.setItem(slotId, carried.isEmpty() ? ItemStack.EMPTY : carried.copyWithCount(1));
            }
            if (blockEntity != null) {
                blockEntity.setGhostSlot(slotId, ghostCraftContainer.getItem(slotId));
            }
            updateRecipeResult(player);
            broadcastChanges();
            return;
        }

        // Slot 9 is Output Preview: cannot be clicked
        if (slotId == 9) {
            return;
        }

        super.clicked(slotId, button, clickType, player);

        // Sync patterns to block entity after real slot modifications
        if (blockEntity != null && (slotId == 10 || slotId == 11)) {
            blockEntity.setInputPattern(patternContainer.getItem(0));
            blockEntity.setOutputPattern(patternContainer.getItem(1));
        }
    }

    public void updateRecipeResult(Player player) {
        Level level = player.level();
        List<ItemStack> list = new ArrayList<>(9);
        boolean any = false;
        for (int i = 0; i < 9; i++) {
            ItemStack st = ghostCraftContainer.getItem(i);
            list.add(st);
            if (!st.isEmpty()) any = true;
        }
        if (!any) {
            ghostCraftContainer.setItem(9, ItemStack.EMPTY);
            if (blockEntity != null) blockEntity.setOutputPreview(ItemStack.EMPTY);
            return;
        }
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            CraftingInput input = CraftingInput.of(3, 3, list);
            Optional<RecipeHolder<CraftingRecipe>> match = serverLevel.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, serverLevel);
            if (match.isPresent()) {
                ItemStack res = match.get().value().assemble(input);
                ghostCraftContainer.setItem(9, res);
                if (blockEntity != null) blockEntity.setOutputPreview(res);
            } else {
                ghostCraftContainer.setItem(9, ItemStack.EMPTY);
                if (blockEntity != null) blockEntity.setOutputPreview(ItemStack.EMPTY);
            }
        }
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (blockEntity != null) {
            if (id == 0) { // Encode
                boolean success = blockEntity.encodePattern();
                if (success) {
                    patternContainer.setItem(0, blockEntity.getInputPattern());
                    patternContainer.setItem(1, blockEntity.getOutputPattern());
                    broadcastChanges();
                }
                return success;
            } else if (id == 1) { // Clear
                blockEntity.clearGrid();
                for (int i = 0; i < 10; i++) {
                    ghostCraftContainer.setItem(i, ItemStack.EMPTY);
                }
                broadcastChanges();
                return true;
            }
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);

        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            itemstack = stackInSlot.copy();

            // From Pattern slots (10 or 11) to player inventory
            if (index == 10 || index == 11) {
                if (!this.moveItemStackTo(stackInSlot, 12, 48, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stackInSlot, itemstack);
            }
            // From Player Inventory to Pattern Input slot (index 10)
            else if (index >= 12 && index < 48) {
                if (stackInSlot.is(ModItems.BLANK_PATTERN.get()) || stackInSlot.is(ModItems.CRAFTING_PATTERN.get())) {
                    if (!this.moveItemStackTo(stackInSlot, 10, 11, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (index < 39) {
                    if (!this.moveItemStackTo(stackInSlot, 39, 48, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (!this.moveItemStackTo(stackInSlot, 12, 39, false)) {
                    return ItemStack.EMPTY;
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
        return blockEntity != null && !blockEntity.isRemoved();
    }
}
