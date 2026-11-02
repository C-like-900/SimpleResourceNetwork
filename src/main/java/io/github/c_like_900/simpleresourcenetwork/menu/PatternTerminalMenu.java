package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;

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
 * Container Menu for Pattern Terminal (Стол кодирования шаблонов). Supports symmetrical slot positioning, custom
 * ingredient counts, and up to 3 outputs in Processing Mode.
 */
public class PatternTerminalMenu extends AbstractContainerMenu {
    private static final int PATTERN_CONTAINER_SLOTS = 2;
    private static final int INPUT_PATTERN_CONTAINER_SLOT = 0;
    private static final int OUTPUT_PATTERN_CONTAINER_SLOT = 1;
    private static final int GHOST_INPUT_SLOTS = 81;
    private static final int GHOST_OUTPUT_SLOTS = 27;
    private static final int GHOST_SLOT_COUNT = GHOST_INPUT_SLOTS + GHOST_OUTPUT_SLOTS;
    private static final int INPUT_PATTERN_MENU_SLOT = GHOST_SLOT_COUNT;
    private static final int OUTPUT_PATTERN_MENU_SLOT = INPUT_PATTERN_MENU_SLOT + 1;
    private static final int PLAYER_INVENTORY_START = OUTPUT_PATTERN_MENU_SLOT + 1;
    private static final int PLAYER_HOTBAR_START = PLAYER_INVENTORY_START + 27;
    private static final int PLAYER_INVENTORY_END = PLAYER_HOTBAR_START + 9;
    private static final int CRAFTING_GRID_WIDTH = 3;
    private static final int CRAFTING_GRID_SLOTS = CRAFTING_GRID_WIDTH * CRAFTING_GRID_WIDTH;
    private static final int INPUT_COLUMNS = 9;
    private static final int OUTPUT_COLUMNS = 3;
    private static final int VISIBLE_RECIPE_ROWS = 3;
    private static final int PLAYER_INVENTORY_ROWS = 3;
    private static final int PLAYER_INVENTORY_COLUMNS = 9;
    private static final int SLOT_SPACING = 18;
    private static final int HIDDEN_SLOT_Y = -2000;
    private static final int SHIFT_GHOST_COUNT_STEP = 10;
    private static final int ENCODE_BUTTON = 0;
    private static final int CLEAR_BUTTON = 1;
    private static final int TOGGLE_PROCESSING_BUTTON = 2;
    private static final int FIRST_WIRELESS_MODE_BUTTON = 100;
    private static final int LAST_WIRELESS_MODE_BUTTON = 104;

    private final PatternTerminalBlockEntity blockEntity;
    private final Container patternContainer = new SimpleContainer(PATTERN_CONTAINER_SLOTS);
    private final Container ghostCraftContainer = new SimpleContainer(GHOST_SLOT_COUNT);
    private final DataSlot processingModeData = DataSlot.standalone();
    private final boolean isWireless;
    private final Player owner;
    private WirelessTerminalSession wirelessSession;
    private TerminalData clientTerminalData = TerminalData.LEGACY;

    private static PatternTerminalBlockEntity clientEntity(Inventory inventory, RegistryFriendlyByteBuf buf) {
        buf.readBlockPos();
        return null; // Physical contents and mode arrive via the normal slot/data synchronization.
    }

    public PatternTerminalMenu(
            int containerId, Inventory inventory, PatternTerminalBlockEntity entity, WirelessTerminalSession session) {
        this(containerId, inventory, entity, true);
        this.wirelessSession = session;
    }

    // Client constructor
    public PatternTerminalMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(
                containerId,
                playerInventory,
                clientEntity(playerInventory, extraData),
                extraData.readableBytes() > 0 && extraData.readBoolean());
        if (isWireless) {
            clientTerminalData = TerminalData.STREAM_CODEC.decode(extraData);
        }
    }

    // Server constructor
    public PatternTerminalMenu(int containerId, Inventory playerInventory, PatternTerminalBlockEntity blockEntity) {
        this(containerId, playerInventory, blockEntity, false);
    }

    public PatternTerminalMenu(
            int containerId, Inventory playerInventory, PatternTerminalBlockEntity blockEntity, boolean isWireless) {
        super(ModMenuTypes.PATTERN_TERMINAL_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.isWireless = isWireless;
        this.owner = playerInventory.player;
        this.wirelessSession =
                isWireless && blockEntity != null && !owner.level().isClientSide()
                        ? WirelessTerminalSession.capture(owner, blockEntity.getLevel(), blockEntity.getBlockPos())
                        : null;

        addDataSlot(
                new DataSlot() {
                    @Override
                    public int get() {
                        return blockEntity != null
                                ? (blockEntity.isProcessingMode() ? 1 : 0)
                                : processingModeData.get();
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
            patternContainer.setItem(INPUT_PATTERN_CONTAINER_SLOT, blockEntity.getInputPattern());
            patternContainer.setItem(OUTPUT_PATTERN_CONTAINER_SLOT, blockEntity.getOutputPattern());
            for (int i = 0; i < GHOST_INPUT_SLOTS; i++) {
                ghostCraftContainer.setItem(i, blockEntity.getGhostSlot(i));
            }
            for (int i = 0; i < GHOST_OUTPUT_SLOTS; i++) {
                ghostCraftContainer.setItem(GHOST_INPUT_SLOTS + i, blockEntity.getOutputPreview(i));
            }
            if (!blockEntity.isProcessingMode()) {
                updateRecipeResult(playerInventory.player);
            }
        }

        // Slots 0..80: 81 Ghost Input Slots (9 columns x 9 rows)
        // In constructor, visible rows 0..2 are at y = 22 + row * SLOT_SPACING, rows 3..8 at y = -2000
        for (int i = 0; i < GHOST_INPUT_SLOTS; i++) {
            int row = i / INPUT_COLUMNS;
            int col = i % INPUT_COLUMNS;
            int yPos = (row < VISIBLE_RECIPE_ROWS) ? (22 + row * SLOT_SPACING) : HIDDEN_SLOT_Y;
            this.addSlot(
                    new Slot(ghostCraftContainer, i, 8 + col * SLOT_SPACING, yPos) {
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
        // In constructor, visible rows 0..2 are at y = 22 + row * SLOT_SPACING, rows 3..8 at y = -2000
        for (int i = 0; i < GHOST_OUTPUT_SLOTS; i++) {
            int row = i / OUTPUT_COLUMNS;
            int col = i % OUTPUT_COLUMNS;
            int yPos = (row < VISIBLE_RECIPE_ROWS) ? (22 + row * SLOT_SPACING) : HIDDEN_SLOT_Y;
            this.addSlot(
                    new Slot(ghostCraftContainer, GHOST_INPUT_SLOTS + i, 199 + col * SLOT_SPACING, yPos) {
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
        this.addSlot(
                new Slot(patternContainer, INPUT_PATTERN_CONTAINER_SLOT, 192, 101) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return stack.is(ModItems.BLANK_PATTERN.get()) || stack.is(ModItems.CRAFTING_PATTERN.get());
                    }

                    @Override
                    public void setChanged() {
                        super.setChanged();
                        if (blockEntity != null) {
                            ItemStack patternStack = patternContainer.getItem(INPUT_PATTERN_CONTAINER_SLOT);
                            blockEntity.setInputPattern(patternStack);
                            if (patternStack.is(ModItems.CRAFTING_PATTERN.get())) {
                                for (int i = 0; i < GHOST_INPUT_SLOTS; i++) {
                                    ghostCraftContainer.setItem(i, blockEntity.getGhostSlot(i));
                                }
                                for (int i = 0; i < GHOST_OUTPUT_SLOTS; i++) {
                                    ghostCraftContainer.setItem(GHOST_INPUT_SLOTS + i, blockEntity.getOutputPreview(i));
                                }
                                if (!blockEntity.isProcessingMode()) {
                                    updateRecipeResult(playerInventory.player);
                                }
                            }
                        }
                    }
                });

        // Slot 109: Encoded Pattern Output Slot (at x=228, y=101)
        this.addSlot(
                new Slot(patternContainer, OUTPUT_PATTERN_CONTAINER_SLOT, 228, 101) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return false;
                    }

                    @Override
                    public void setChanged() {
                        super.setChanged();
                        if (blockEntity != null) {
                            blockEntity.setOutputPattern(patternContainer.getItem(OUTPUT_PATTERN_CONTAINER_SLOT));
                        }
                    }
                });

        // Slots 110..136: Player Inventory (3 rows x 9 columns at x=8, y=99)
        for (int row = 0; row < PLAYER_INVENTORY_ROWS; row++) {
            for (int col = 0; col < PLAYER_INVENTORY_COLUMNS; col++) {
                this.addSlot(
                        new Slot(
                                playerInventory,
                                col + row * PLAYER_INVENTORY_COLUMNS + PLAYER_INVENTORY_COLUMNS,
                                8 + col * SLOT_SPACING,
                                99 + row * SLOT_SPACING));
            }
        }

        // Slots 137..145: Player Hotbar (1 row x 9 columns at x=8, y=161)
        for (int col = 0; col < PLAYER_INVENTORY_COLUMNS; col++) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * SLOT_SPACING, 161));
        }
        for (int i = 0; i < slots.size(); i++) {
            var position = PatternTerminalLayout.position(i, isProcessingMode(), 0, 0);
            SlotPositioner.setSlotPosition(slots.get(i), position.x(), position.y());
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
        if (!player.level().isClientSide() && (player != owner || !stillValid(player))) {
            return;
        }
        // Handle Ghost Inputs (0..80) and Ghost Outputs (81..107)
        if (slotId >= 0 && slotId < GHOST_SLOT_COUNT) {
            boolean isOutput = (slotId >= GHOST_INPUT_SLOTS);
            if (clickType == ContainerInput.THROW && (!isOutput || isProcessingMode())) {
                ghostCraftContainer.setItem(slotId, ItemStack.EMPTY);
                if (blockEntity != null) {
                    if (isOutput) {
                        blockEntity.setOutputPreview(slotId - GHOST_INPUT_SLOTS, ItemStack.EMPTY);
                    } else {
                        blockEntity.setGhostSlot(slotId, ItemStack.EMPTY);
                    }
                }
                if (!isProcessingMode()) {
                    updateRecipeResult(player);
                }
                broadcastChanges();
                return;
            }
            if (!isProcessingMode()) {
                if (isOutput) {
                    // In crafting mode, outputs are strictly read-only
                    return;
                }
                if (slotId >= CRAFTING_GRID_SLOTS) {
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
                        int countIncrement = (clickType == ContainerInput.QUICK_MOVE) ? SHIFT_GHOST_COUNT_STEP : 1;
                        int newCount = Math.min(current.getMaxStackSize(), current.getCount() + countIncrement);
                        current.setCount(newCount);
                    } else if (button == 1) { // Right click: -1 (-10 with Shift)
                        int countDecrement = (clickType == ContainerInput.QUICK_MOVE) ? SHIFT_GHOST_COUNT_STEP : 1;
                        int newCount = current.getCount() - countDecrement;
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
                    blockEntity.setOutputPreview(slotId - GHOST_INPUT_SLOTS, ghostCraftContainer.getItem(slotId));
                } else {
                    blockEntity.setGhostSlot(slotId, ghostCraftContainer.getItem(slotId));
                }
            }
            broadcastChanges();
            return;
        }

        super.clicked(slotId, button, clickType, player);

        // Sync patterns to block entity after real slot modifications
        if (blockEntity != null && (slotId == INPUT_PATTERN_MENU_SLOT || slotId == OUTPUT_PATTERN_MENU_SLOT)) {
            blockEntity.setInputPattern(patternContainer.getItem(INPUT_PATTERN_CONTAINER_SLOT));
            blockEntity.setOutputPattern(patternContainer.getItem(OUTPUT_PATTERN_CONTAINER_SLOT));
        }
    }

    public void updateRecipeResult(Player player) {
        if (isProcessingMode()) {
            return;
        }

        Level level = player.level();
        // Keep all nine positions, including empty ones, for shaped recipe matching.
        List<ItemStack> craftingIngredients = new ArrayList<>(CRAFTING_GRID_SLOTS);
        boolean hasIngredients = false;
        for (int i = 0; i < CRAFTING_GRID_SLOTS; i++) {
            ItemStack ingredient = ghostCraftContainer.getItem(i);
            craftingIngredients.add(ingredient);
            if (!ingredient.isEmpty()) {
                hasIngredients = true;
            }
        }
        if (!hasIngredients) {
            for (int i = 0; i < GHOST_OUTPUT_SLOTS; i++) {
                ghostCraftContainer.setItem(GHOST_INPUT_SLOTS + i, ItemStack.EMPTY);
                if (blockEntity != null) {
                    blockEntity.setOutputPreview(i, ItemStack.EMPTY);
                }
            }
            return;
        }
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            CraftingInput input = CraftingInput.of(CRAFTING_GRID_WIDTH, CRAFTING_GRID_WIDTH, craftingIngredients);
            Optional<RecipeHolder<CraftingRecipe>> match =
                    serverLevel.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, serverLevel);
            if (match.isPresent()) {
                ItemStack recipeResult = match.get().value().assemble(input);
                ghostCraftContainer.setItem(GHOST_INPUT_SLOTS, recipeResult);
                if (blockEntity != null) {
                    blockEntity.setOutputPreview(0, recipeResult);
                }
            } else {
                ghostCraftContainer.setItem(GHOST_INPUT_SLOTS, ItemStack.EMPTY);
                if (blockEntity != null) {
                    blockEntity.setOutputPreview(0, ItemStack.EMPTY);
                }
            }
            for (int i = 1; i < GHOST_OUTPUT_SLOTS; i++) {
                ghostCraftContainer.setItem(GHOST_INPUT_SLOTS + i, ItemStack.EMPTY);
                if (blockEntity != null) {
                    blockEntity.setOutputPreview(i, ItemStack.EMPTY);
                }
            }
        }
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (player.level().isClientSide() || player != owner || !stillValid(player)) {
            return false;
        }
        if (id >= FIRST_WIRELESS_MODE_BUTTON && id <= LAST_WIRELESS_MODE_BUTTON) {
            return wirelessSession != null && wirelessSession.switchMode(player, id);
        }
        if (id == ENCODE_BUTTON) { // Encode
            if (blockEntity != null) {
                boolean success = blockEntity.encodePattern();
                if (success) {
                    patternContainer.setItem(INPUT_PATTERN_CONTAINER_SLOT, blockEntity.getInputPattern());
                    patternContainer.setItem(OUTPUT_PATTERN_CONTAINER_SLOT, blockEntity.getOutputPattern());
                    broadcastChanges();
                }
                return success;
            }
        } else if (id == CLEAR_BUTTON) { // Clear
            if (blockEntity != null) {
                blockEntity.clearGrid();
            }
            for (int i = 0; i < GHOST_SLOT_COUNT; i++) {
                ghostCraftContainer.setItem(i, ItemStack.EMPTY);
            }
            broadcastChanges();
            return true;
        } else if (id == TOGGLE_PROCESSING_BUTTON) { // Toggle Processing Mode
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
        if (player != owner || !stillValid(player)) {
            return ItemStack.EMPTY;
        }
        if (index < 0 || index >= slots.size()) {
            return ItemStack.EMPTY;
        }
        ItemStack originalStack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);

        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            originalStack = stackInSlot.copy();

            // From Pattern slots (108 or 109) to player inventory
            if (index == INPUT_PATTERN_MENU_SLOT || index == OUTPUT_PATTERN_MENU_SLOT) {
                if (!this.moveItemStackTo(stackInSlot, PLAYER_INVENTORY_START, PLAYER_INVENTORY_END, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stackInSlot, originalStack);
            }
            // From Player Inventory or Hotbar (110..145) to Pattern Input slot (108)
            else if (index >= PLAYER_INVENTORY_START && index < PLAYER_INVENTORY_END) {
                if (stackInSlot.is(ModItems.BLANK_PATTERN.get()) || stackInSlot.is(ModItems.CRAFTING_PATTERN.get())) {
                    if (!this.moveItemStackTo(stackInSlot, INPUT_PATTERN_MENU_SLOT, OUTPUT_PATTERN_MENU_SLOT, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (index < PLAYER_HOTBAR_START) { // Player inventory (110..136) -> move to hotbar (137..145)
                    if (!this.moveItemStackTo(stackInSlot, PLAYER_HOTBAR_START, PLAYER_INVENTORY_END, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (!this.moveItemStackTo(
                        stackInSlot,
                        PLAYER_INVENTORY_START,
                        PLAYER_HOTBAR_START,
                        false)) { // Hotbar (137..145) -> move to inventory (110..136)
                    return ItemStack.EMPTY;
                }
            }

            if (stackInSlot.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }

            if (stackInSlot.getCount() == originalStack.getCount()) {
                return ItemStack.EMPTY;
            }

            slot.onTake(player, stackInSlot);
        }

        return originalStack;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player != owner) {
            return false;
        }
        if (isWireless) {
            return player.level().isClientSide()
                    || wirelessSession != null && wirelessSession.valid(player) && wirelessSession.canMode(1);
        }
        return stillValid(
                this.blockEntity != null
                        ? net.minecraft.world.inventory.ContainerLevelAccess.create(
                                blockEntity.getLevel(), blockEntity.getBlockPos())
                        : net.minecraft.world.inventory.ContainerLevelAccess.NULL,
                player,
                ModBlocks.PATTERN_TERMINAL.get());
    }

    public boolean isWireless() {
        return isWireless;
    }

    public TerminalData getTerminalData() {
        return owner.level().isClientSide()
                ? clientTerminalData
                : wirelessSession == null
                        ? isWireless ? TerminalData.FRESH : TerminalData.LEGACY
                        : wirelessSession.getTerminalData();
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (isWireless && !player.level().isClientSide()) {
            clearContainer(player, patternContainer);
            if (blockEntity != null) {
                blockEntity.setInputPattern(ItemStack.EMPTY);
                blockEntity.setOutputPattern(ItemStack.EMPTY);
            }
        }
    }

    @Override
    public void broadcastChanges() {
        if (blockEntity != null && blockEntity.getLevel() != null && !blockEntity.getLevel().isClientSide()) {
            for (int i = 0; i < GHOST_INPUT_SLOTS; i++) {
                ghostCraftContainer.setItem(i, blockEntity.getGhostSlot(i));
            }
            for (int i = 0; i < GHOST_OUTPUT_SLOTS; i++) {
                ghostCraftContainer.setItem(GHOST_INPUT_SLOTS + i, blockEntity.getOutputPreview(i));
            }
            patternContainer.setItem(INPUT_PATTERN_CONTAINER_SLOT, blockEntity.getInputPattern());
            patternContainer.setItem(OUTPUT_PATTERN_CONTAINER_SLOT, blockEntity.getOutputPattern());
        }
        super.broadcastChanges();
    }
}
