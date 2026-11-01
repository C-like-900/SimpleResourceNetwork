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
    private final Container ghostCraftContainer = new SimpleContainer(108); // 81 inputs + 27 outputs
    private final DataSlot processingModeData = DataSlot.standalone();
    private final boolean isWireless;
    private final Player owner;
    private WirelessTerminalSession wirelessSession;

    private static PatternTerminalBlockEntity clientEntity(Inventory inventory, RegistryFriendlyByteBuf buf) {
        buf.readBlockPos();
        return null; // Physical contents and mode arrive via the normal slot/data synchronization.
    }

    public PatternTerminalMenu(int containerId, Inventory inventory, PatternTerminalBlockEntity entity, WirelessTerminalSession session) {
        this(containerId,inventory,entity,true);
        this.wirelessSession=session;
    }

    // Client constructor
    public PatternTerminalMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory,
                clientEntity(playerInventory, extraData),
                extraData.readableBytes() > 0 && extraData.readBoolean());
    }

    // Server constructor
    public PatternTerminalMenu(int containerId, Inventory playerInventory, PatternTerminalBlockEntity blockEntity) {
        this(containerId, playerInventory, blockEntity, false);
    }

    public PatternTerminalMenu(int containerId, Inventory playerInventory, PatternTerminalBlockEntity blockEntity, boolean isWireless) {
        super(ModMenuTypes.PATTERN_TERMINAL_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.isWireless = isWireless;
        this.owner=playerInventory.player;
        this.wirelessSession=isWireless && blockEntity!=null && !owner.level().isClientSide()
                ? WirelessTerminalSession.capture(owner,blockEntity.getLevel(),blockEntity.getBlockPos()) : null;

        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return blockEntity != null ? (blockEntity.isProcessingMode() ? 1 : 0) : processingModeData.get();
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
            for (int i = 0; i < 81; i++) {
                ghostCraftContainer.setItem(i, blockEntity.getGhostSlot(i));
            }
            for (int i = 0; i < 27; i++) {
                ghostCraftContainer.setItem(81 + i, blockEntity.getOutputPreview(i));
            }
            if (!blockEntity.isProcessingMode()) {
                updateRecipeResult(playerInventory.player);
            }
        }

        // Slots 0..80: 81 Ghost Input Slots (9 columns x 9 rows)
        // In constructor, visible rows 0..2 are at y = 22 + row * 18, rows 3..8 at y = -2000
        for (int i = 0; i < 81; i++) {
            int row = i / 9;
            int col = i % 9;
            int yPos = (row < 3) ? (22 + row * 18) : -2000;
            this.addSlot(new Slot(ghostCraftContainer, i, 8 + col * 18, yPos) {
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

        // Slots 81..107: 27 Ghost Output Slots (3 columns x 9 rows)
        // In constructor, visible rows 0..2 are at y = 22 + row * 18, rows 3..8 at y = -2000
        for (int i = 0; i < 27; i++) {
            int row = i / 3;
            int col = i % 3;
            int yPos = (row < 3) ? (22 + row * 18) : -2000;
            this.addSlot(new Slot(ghostCraftContainer, 81 + i, 199 + col * 18, yPos) {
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

        // Slot 108: Blank Pattern Input Slot (at x=192, y=101)
        this.addSlot(new Slot(patternContainer, 0, 192, 101) {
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
                        for (int i = 0; i < 81; i++) {
                            ghostCraftContainer.setItem(i, blockEntity.getGhostSlot(i));
                        }
                        for (int i = 0; i < 27; i++) {
                            ghostCraftContainer.setItem(81 + i, blockEntity.getOutputPreview(i));
                        }
                        if (!blockEntity.isProcessingMode()) {
                            updateRecipeResult(playerInventory.player);
                        }
                    }
                }
            }
        });

        // Slot 109: Encoded Pattern Output Slot (at x=228, y=101)
        this.addSlot(new Slot(patternContainer, 1, 228, 101) {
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

        // Slots 110..136: Player Inventory (3 rows x 9 columns at x=8, y=99)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 99 + row * 18));
            }
        }

        // Slots 137..145: Player Hotbar (1 row x 9 columns at x=8, y=161)
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * 18, 161));
        }
        for(int i=0;i<slots.size();i++) {
            var p=PatternTerminalLayout.position(i,isProcessingMode(),0,0);
            SlotPositioner.setSlotPosition(slots.get(i),p.x(),p.y());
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
        if(!player.level().isClientSide() && (player!=owner || !stillValid(player))) return;
        // Handle Ghost Inputs (0..80) and Ghost Outputs (81..107)
        if (slotId >= 0 && slotId < 108) {
            boolean isOutput = (slotId >= 81);
            if(clickType==ContainerInput.THROW && (!isOutput || isProcessingMode())) {
                ghostCraftContainer.setItem(slotId,ItemStack.EMPTY);
                if(blockEntity!=null) {
                    if(isOutput) blockEntity.setOutputPreview(slotId-81,ItemStack.EMPTY);
                    else blockEntity.setGhostSlot(slotId,ItemStack.EMPTY);
                }
                if(!isProcessingMode()) updateRecipeResult(player);
                broadcastChanges();return;
            }
            if (!isProcessingMode()) {
                if (isOutput) {
                    // In crafting mode, outputs are strictly read-only
                    return;
                }
                if (slotId >= 9) {
                    // In crafting mode, ghost inputs are strictly 3x3 (slots 0..8)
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

            // Processing mode: custom stack counts for inputs (0..80) and outputs (81..107)!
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
                    blockEntity.setOutputPreview(slotId - 81, ghostCraftContainer.getItem(slotId));
                } else {
                    blockEntity.setGhostSlot(slotId, ghostCraftContainer.getItem(slotId));
                }
            }
            broadcastChanges();
            return;
        }

        super.clicked(slotId, button, clickType, player);

        // Sync patterns to block entity after real slot modifications
        if (blockEntity != null && (slotId == 108 || slotId == 109)) {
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
            for (int i = 0; i < 27; i++) {
                ghostCraftContainer.setItem(81 + i, ItemStack.EMPTY);
                if (blockEntity != null) {
                    blockEntity.setOutputPreview(i, ItemStack.EMPTY);
                }
            }
            return;
        }
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            CraftingInput input = CraftingInput.of(3, 3, list);
            Optional<RecipeHolder<CraftingRecipe>> match = serverLevel.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, serverLevel);
            if (match.isPresent()) {
                ItemStack res = match.get().value().assemble(input);
                ghostCraftContainer.setItem(81, res);
                if (blockEntity != null) {
                    blockEntity.setOutputPreview(0, res);
                }
            } else {
                ghostCraftContainer.setItem(81, ItemStack.EMPTY);
                if (blockEntity != null) {
                    blockEntity.setOutputPreview(0, ItemStack.EMPTY);
                }
            }
            for (int i = 1; i < 27; i++) {
                ghostCraftContainer.setItem(81 + i, ItemStack.EMPTY);
                if (blockEntity != null) {
                    blockEntity.setOutputPreview(i, ItemStack.EMPTY);
                }
            }
        }
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if(player.level().isClientSide() || player!=owner || !stillValid(player)) return false;
        if(id>=100 && id<=102) return wirelessSession!=null && wirelessSession.switchMode(player,id);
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
            for (int i = 0; i < 108; i++) {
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
        if(player!=owner || !stillValid(player)) return ItemStack.EMPTY;
        if(index<0 || index>=slots.size()) return ItemStack.EMPTY;
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);

        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            itemstack = stackInSlot.copy();

            // From Pattern slots (108 or 109) to player inventory
            if (index == 108 || index == 109) {
                if (!this.moveItemStackTo(stackInSlot, 110, 146, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stackInSlot, itemstack);
            }
            // From Player Inventory or Hotbar (110..145) to Pattern Input slot (108)
            else if (index >= 110 && index < 146) {
                if (stackInSlot.is(ModItems.BLANK_PATTERN.get()) || stackInSlot.is(ModItems.CRAFTING_PATTERN.get())) {
                    if (!this.moveItemStackTo(stackInSlot, 108, 109, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (index < 137) { // Player inventory (110..136) -> move to hotbar (137..145)
                    if (!this.moveItemStackTo(stackInSlot, 137, 146, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (!this.moveItemStackTo(stackInSlot, 110, 137, false)) { // Hotbar (137..145) -> move to inventory (110..136)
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
        if(player!=owner) return false;
        if (isWireless) {
            return player.level().isClientSide() || wirelessSession!=null && wirelessSession.valid(player);
        }
        return stillValid(this.blockEntity != null ? net.minecraft.world.inventory.ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos()) : net.minecraft.world.inventory.ContainerLevelAccess.NULL, player, io.github.c_like_900.simpleresourcenetwork.init.ModBlocks.PATTERN_TERMINAL.get());
    }

    public boolean isWireless() { return isWireless; }

    @Override public void removed(Player player) {
        super.removed(player);
        if(isWireless && !player.level().isClientSide()) {
            clearContainer(player,patternContainer);
            if(blockEntity!=null) {
                blockEntity.setInputPattern(ItemStack.EMPTY);
                blockEntity.setOutputPattern(ItemStack.EMPTY);
            }
        }
    }

    @Override public void broadcastChanges() {
        if(blockEntity!=null && blockEntity.getLevel()!=null && !blockEntity.getLevel().isClientSide()) {
            for(int i=0;i<81;i++) ghostCraftContainer.setItem(i,blockEntity.getGhostSlot(i));
            for(int i=0;i<27;i++) ghostCraftContainer.setItem(81+i,blockEntity.getOutputPreview(i));
            patternContainer.setItem(0,blockEntity.getInputPattern());
            patternContainer.setItem(1,blockEntity.getOutputPattern());
        }
        super.broadcastChanges();
    }
}
