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
import net.minecraft.world.inventory.DataSlot;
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
 * Container Menu for Pattern Terminal (Стол кодирования шаблонов).
 * Supports symmetrical slot positioning, custom ingredient counts, and up to 3 outputs in Processing Mode.
 */
public class PatternTerminalMenu extends AbstractContainerMenu {
    private final PatternTerminalBlockEntity blockEntity;
    private final Container patternContainer = new SimpleContainer(2);
    private final Container ghostCraftContainer = new SimpleContainer(12);
    private final DataSlot processingModeData = DataSlot.standalone();

    // Client constructor
    public PatternTerminalMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, (PatternTerminalBlockEntity) playerInventory.player.level().getBlockEntity(extraData.readBlockPos()));
    }

    // Server constructor
    public PatternTerminalMenu(int containerId, Inventory playerInventory, PatternTerminalBlockEntity blockEntity) {
        super(ModMenuTypes.PATTERN_TERMINAL_MENU.get(), containerId);
        this.blockEntity = blockEntity;

        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return (blockEntity != null && blockEntity.isProcessingMode()) ? 1 : 0;
            }

            @Override
            public void set(int value) {
                if (blockEntity != null) {
                    blockEntity.setProcessingMode(value == 1);
                }
                processingModeData.set(value);
            }
        });

        if (blockEntity != null) {
            patternContainer.setItem(0, blockEntity.getInputPattern());
            patternContainer.setItem(1, blockEntity.getOutputPattern());
            for (int i = 0; i < 9; i++) {
                ghostCraftContainer.setItem(i, blockEntity.getGhostSlot(i));
            }
            for (int i = 0; i < 3; i++) {
                ghostCraftContainer.setItem(9 + i, blockEntity.getOutputPreview(i));
            }
            if (!blockEntity.isProcessingMode()) {
                updateRecipeResult(playerInventory.player);
            }
        }

        // Slots 0..8: 3x3 Ghost Crafting Grid (at x=18, y=22)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int slotIndex = col + row * 3;
                this.addSlot(new Slot(ghostCraftContainer, slotIndex, 18 + col * 18, 22 + row * 18) {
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

        // Slots 9..11: 3 Output Slots vertically at x=96 (y=22, 40, 58)
        int[] outY = new int[]{22, 40, 58};
        for (int i = 0; i < 3; i++) {
            this.addSlot(new Slot(ghostCraftContainer, 9 + i, 96, outY[i]) {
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

        // Slot 12: Blank Pattern Input Slot (at x=156, y=22)
        this.addSlot(new Slot(patternContainer, 0, 156, 22) {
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
                        for (int i = 0; i < 3; i++) {
                            ghostCraftContainer.setItem(9 + i, blockEntity.getOutputPreview(i));
                        }
                        if (!blockEntity.isProcessingMode()) {
                            updateRecipeResult(playerInventory.player);
                        }
                    }
                }
            }
        });

        // Slot 13: Encoded Pattern Output Slot (at x=156, y=58)
        this.addSlot(new Slot(patternContainer, 1, 156, 58) {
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

        // Slots 14..40: Player Inventory (3 rows x 9 columns at x=17, y=101)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 17 + col * 18, 101 + row * 18));
            }
        }

        // Slots 41..49: Player Hotbar (1 row x 9 columns at x=17, y=159)
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 17 + col * 18, 159));
        }
    }

    public boolean isProcessingMode() {
        if (blockEntity != null) {
            return blockEntity.isProcessingMode();
        }
        return processingModeData.get() == 1;
    }

    public PatternTerminalBlockEntity getBlockEntity() {
        return blockEntity;
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput clickType, Player player) {
        // Handle Ghost 3x3 Inputs (0..8) and Outputs (9..11)
        if (slotId >= 0 && slotId < 12) {
            boolean isOutput = (slotId >= 9);
            if (!isProcessingMode()) {
                if (isOutput) {
                    // In crafting mode, outputs are strictly read-only
                    return;
                }
                // Crafting mode 3x3 inputs: standard 1-item behavior
                ItemStack carried = getCarried();
                if (button == 1) { // Right click: clear ghost slot
                    ghostCraftContainer.setItem(slotId, ItemStack.EMPTY);
                } else { // Left click: set 1 item or clear if empty
                    ghostCraftContainer.setItem(slotId, carried.isEmpty() ? ItemStack.EMPTY : carried.copyWithCount(1));
                }
                if (blockEntity != null) {
                    blockEntity.setGhostSlot(slotId, ghostCraftContainer.getItem(slotId));
                }
                updateRecipeResult(player);
                broadcastChanges();
                return;
            }

            // Processing mode: custom stack counts for inputs and 3 output slots!
            ItemStack carried = getCarried();
            ItemStack current = ghostCraftContainer.getItem(slotId);

            if (!carried.isEmpty()) {
                if (button == 0) { // Left click: set carried count or add
                    if (current.isEmpty() || !ItemStack.isSameItemSameComponents(current, carried)) {
                        ghostCraftContainer.setItem(slotId, carried.copy());
                    } else {
                        int newCount = Math.min(current.getMaxStackSize(), current.getCount() + carried.getCount());
                        current.setCount(newCount);
                    }
                } else if (button == 1) { // Right click: set 1 or increment by 1
                    if (current.isEmpty() || !ItemStack.isSameItemSameComponents(current, carried)) {
                        ghostCraftContainer.setItem(slotId, carried.copyWithCount(1));
                    } else {
                        int newCount = Math.min(current.getMaxStackSize(), current.getCount() + 1);
                        current.setCount(newCount);
                    }
                }
            } else { // Empty hand
                if (!current.isEmpty()) {
                    if (button == 0) { // Left click: +1 (+10 with Shift)
                        int add = (clickType == ContainerInput.QUICK_MOVE) ? 10 : 1;
                        int newCount = Math.min(current.getMaxStackSize(), current.getCount() + add);
                        current.setCount(newCount);
                    } else if (button == 1) { // Right click: -1 (-10 with Shift)
                        int sub = (clickType == ContainerInput.QUICK_MOVE) ? 10 : 1;
                        int newCount = current.getCount() - sub;
                        if (newCount <= 0) {
                            ghostCraftContainer.setItem(slotId, ItemStack.EMPTY);
                        } else {
                            current.setCount(newCount);
                        }
                    } else if (clickType == ContainerInput.THROW) { // Drop key: clear slot
                        ghostCraftContainer.setItem(slotId, ItemStack.EMPTY);
                    }
                }
            }

            if (blockEntity != null) {
                if (isOutput) {
                    blockEntity.setOutputPreview(slotId - 9, ghostCraftContainer.getItem(slotId));
                } else {
                    blockEntity.setGhostSlot(slotId, ghostCraftContainer.getItem(slotId));
                }
            }
            broadcastChanges();
            return;
        }

        super.clicked(slotId, button, clickType, player);

        // Sync patterns to block entity after real slot modifications
        if (blockEntity != null && (slotId == 12 || slotId == 13)) {
            blockEntity.setInputPattern(patternContainer.getItem(0));
            blockEntity.setOutputPattern(patternContainer.getItem(1));
        }
    }

    public void updateRecipeResult(Player player) {
        if (isProcessingMode()) return;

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
            ghostCraftContainer.setItem(10, ItemStack.EMPTY);
            ghostCraftContainer.setItem(11, ItemStack.EMPTY);
            if (blockEntity != null) {
                blockEntity.setOutputPreview(0, ItemStack.EMPTY);
                blockEntity.setOutputPreview(1, ItemStack.EMPTY);
                blockEntity.setOutputPreview(2, ItemStack.EMPTY);
            }
            return;
        }
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            CraftingInput input = CraftingInput.of(3, 3, list);
            Optional<RecipeHolder<CraftingRecipe>> match = serverLevel.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, serverLevel);
            if (match.isPresent()) {
                ItemStack res = match.get().value().assemble(input);
                ghostCraftContainer.setItem(9, ItemStack.EMPTY);
                ghostCraftContainer.setItem(10, res); // Middle slot for crafting mode
                ghostCraftContainer.setItem(11, ItemStack.EMPTY);
                if (blockEntity != null) {
                    blockEntity.setOutputPreview(0, ItemStack.EMPTY);
                    blockEntity.setOutputPreview(1, res);
                    blockEntity.setOutputPreview(2, ItemStack.EMPTY);
                }
            } else {
                ghostCraftContainer.setItem(9, ItemStack.EMPTY);
                ghostCraftContainer.setItem(10, ItemStack.EMPTY);
                ghostCraftContainer.setItem(11, ItemStack.EMPTY);
                if (blockEntity != null) {
                    blockEntity.setOutputPreview(0, ItemStack.EMPTY);
                    blockEntity.setOutputPreview(1, ItemStack.EMPTY);
                    blockEntity.setOutputPreview(2, ItemStack.EMPTY);
                }
            }
        }
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == 0) { // Encode
            if (blockEntity != null) {
                boolean success = blockEntity.encodePattern();
                if (success) {
                    patternContainer.setItem(0, blockEntity.getInputPattern());
                    patternContainer.setItem(1, blockEntity.getOutputPattern());
                    broadcastChanges();
                }
                return success;
            }
        } else if (id == 1) { // Clear
            if (blockEntity != null) {
                blockEntity.clearGrid();
            }
            for (int i = 0; i < 12; i++) {
                ghostCraftContainer.setItem(i, ItemStack.EMPTY);
            }
            broadcastChanges();
            return true;
        } else if (id == 2) { // Toggle Processing Mode
            boolean next = !isProcessingMode();
            if (blockEntity != null) {
                blockEntity.setProcessingMode(next);
            }
            processingModeData.set(next ? 1 : 0);
            if (!next) {
                updateRecipeResult(player);
            }
            broadcastChanges();
            return true;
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

            // From Pattern slots (12 or 13) to player inventory
            if (index == 12 || index == 13) {
                if (!this.moveItemStackTo(stackInSlot, 14, 50, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stackInSlot, itemstack);
            }
            // From Player Inventory to Pattern Input slot (index 12)
            else if (index >= 14 && index < 50) {
                if (stackInSlot.is(ModItems.BLANK_PATTERN.get()) || stackInSlot.is(ModItems.CRAFTING_PATTERN.get())) {
                    if (!this.moveItemStackTo(stackInSlot, 12, 13, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (index < 41) {
                    if (!this.moveItemStackTo(stackInSlot, 41, 50, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (!this.moveItemStackTo(stackInSlot, 14, 41, false)) {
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
        return stillValid(this.blockEntity != null ? net.minecraft.world.inventory.ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos()) : net.minecraft.world.inventory.ContainerLevelAccess.NULL, player, io.github.c_like_900.simpleresourcenetwork.init.ModBlocks.PATTERN_TERMINAL.get());
    }
}
