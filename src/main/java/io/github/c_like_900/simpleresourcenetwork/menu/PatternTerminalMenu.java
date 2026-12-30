package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternResourceEntry;
import io.github.c_like_900.simpleresourcenetwork.item.PatternStep;
import io.github.c_like_900.simpleresourcenetwork.patterneditor.JeiTransferPatternPayload;
import io.github.c_like_900.simpleresourcenetwork.patterneditor.PatternEditPayload;
import io.github.c_like_900.simpleresourcenetwork.patterneditor.PatternEditorStatePayload;
import io.github.c_like_900.simpleresourcenetwork.patterneditor.PatternResourceEditPayload;
import io.github.c_like_900.simpleresourcenetwork.patterneditor.PatternResourceStatePayload;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.transfer.access.ItemAccess;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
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
    public static final int GHOST_INPUT_SLOTS = 81;
    public static final int GHOST_OUTPUT_SLOTS = 27;
    public static final int GHOST_SLOT_COUNT = GHOST_INPUT_SLOTS + GHOST_OUTPUT_SLOTS;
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
    private static final int ENCODE_BUTTON = 0;
    private static final int CLEAR_BUTTON = 1;
    private static final int TOGGLE_PROCESSING_BUTTON = 2;
    private static final int FIRST_WIRELESS_MODE_BUTTON = 100;
    private static final int LAST_WIRELESS_MODE_BUTTON = 105;

    private final PatternTerminalBlockEntity blockEntity;
    private final Container patternContainer = new SimpleContainer(PATTERN_CONTAINER_SLOTS);
    private final Container ghostCraftContainer =
            new SimpleContainer(GHOST_SLOT_COUNT) {
                @Override
                public int getMaxStackSize() {
                    return PatternData.MAX_AMOUNT;
                }

                @Override
                public int getMaxStackSize(ItemStack sample) {
                    return PatternData.MAX_AMOUNT;
                }
            };
    private final DataSlot processingModeData = DataSlot.standalone();
    private final boolean isWireless;
    private final Player owner;
    private WirelessTerminalSession wirelessSession;
    private TerminalData clientTerminalData = TerminalData.LEGACY;
    private final List<PatternStep> editorSteps =
            new ArrayList<>(Collections.nCopies(GHOST_INPUT_SLOTS, PatternStep.DEFAULT));
    private final List<Optional<PatternResourceEntry>> clientResourceInputs =
            new ArrayList<>(Collections.nCopies(PatternResourceStatePayload.INPUT_SLOTS, Optional.empty()));
    private final List<Optional<PatternResourceEntry>> clientResourceOutputs =
            new ArrayList<>(Collections.nCopies(PatternResourceStatePayload.OUTPUT_SLOTS, Optional.empty()));
    private List<Optional<PatternResourceEntry>> lastSyncedResourceInputs;
    private List<Optional<PatternResourceEntry>> lastSyncedResourceOutputs;
    private ItemStack ghostCursor = ItemStack.EMPTY;
    private PatternStep cursorStep = PatternStep.DEFAULT;
    private boolean ghostCursorOutput;
    private int editorRevision;
    private PatternData lastEditorRecipe;
    private ItemStack lastGhostCursor = ItemStack.EMPTY;
    private PatternStep lastCursorStep = PatternStep.DEFAULT;
    private boolean lastGhostCursorOutput;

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
        if (!player.level().isClientSide()
                && (player != owner || player.containerMenu != this || !stillValid(player))) {
            return;
        }
        refreshFromBlockEntity();
        if (slotId >= 0 && slotId < GHOST_SLOT_COUNT) {
            boolean output = slotId >= GHOST_INPUT_SLOTS;
            if (!isProcessingMode() && (output || slotId >= CRAFTING_GRID_SLOTS)) {
                return;
            }
            // Ghosts never enter vanilla pickup, clone, quick-craft, throw or real cursor code.
            if (clickType == ContainerInput.THROW
                    || ((clickType == ContainerInput.PICKUP || clickType == ContainerInput.QUICK_MOVE)
                            && button == 1)) {
                setGhostSample(slotId, ItemStack.EMPTY, PatternStep.DEFAULT);
            } else if ((clickType == ContainerInput.PICKUP || clickType == ContainerInput.QUICK_MOVE) && button == 0) {
                ItemStack current = ghostCraftContainer.getItem(slotId).copy();
                PatternStep currentStep = output ? PatternStep.DEFAULT : getGhostStep(slotId);
                if (!ghostCursor.isEmpty()) {
                    if (ghostCursorOutput != output) {
                        if (!player.level().isClientSide()) {
                            player.sendOverlayMessage(
                                    Component.literal(
                                            "Входы можно переносить только во входы, выходы — только в выходы."));
                        }
                        return;
                    }
                    ItemStack placing = ghostCursor;
                    PatternStep placingStep = cursorStep;
                    ghostCursor = current;
                    cursorStep = currentStep;
                    ghostCursorOutput = !current.isEmpty() && output;
                    setGhostSample(slotId, placing, placingStep);
                } else if (!current.isEmpty()) {
                    ghostCursor = current;
                    cursorStep = currentStep;
                    ghostCursorOutput = output;
                    setGhostSample(slotId, ItemStack.EMPTY, PatternStep.DEFAULT);
                } else if (!getCarried().isEmpty()) {
                    setGhostSample(slotId, getCarried(), PatternStep.DEFAULT);
                }
            }
            if (!isProcessingMode()) {
                updateRecipeResult(player);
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

    private void setGhostSample(int slot, ItemStack sample, PatternStep step) {
        ItemStack copy =
                sample.isEmpty()
                        ? ItemStack.EMPTY
                        : sample.copyWithCount(
                                isProcessingMode() ? Math.clamp(sample.getCount(), 1, PatternData.MAX_AMOUNT) : 1);
        ghostCraftContainer.setItem(slot, copy);
        if (slot < GHOST_INPUT_SLOTS) {
            PatternStep normalized = isProcessingMode() && !copy.isEmpty() ? step : PatternStep.DEFAULT;
            editorSteps.set(slot, normalized);
            if (blockEntity != null) {
                blockEntity.setGhostSlot(slot, copy);
                blockEntity.setGhostStep(slot, normalized);
            }
        } else if (blockEntity != null) {
            blockEntity.setOutputPreview(slot - GHOST_INPUT_SLOTS, copy);
        }
    }

    public ItemStack getGhostCursor() {
        return ghostCursor;
    }

    public PatternStep getGhostStep(int index) {
        if (index < 0 || index >= GHOST_INPUT_SLOTS) {
            return PatternStep.DEFAULT;
        }
        return blockEntity != null ? blockEntity.getGhostStep(index) : editorSteps.get(index);
    }

    public @Nullable PatternResourceEntry getResourceInput(int slot) {
        if (slot < 0 || slot >= PatternResourceStatePayload.INPUT_SLOTS) {
            return null;
        }
        return blockEntity != null ? blockEntity.getResourceInput(slot) : clientResourceInputs.get(slot).orElse(null);
    }

    public @Nullable PatternResourceEntry getResourceOutput(int slot) {
        if (slot < 0 || slot >= PatternResourceStatePayload.OUTPUT_SLOTS) {
            return null;
        }
        return blockEntity != null ? blockEntity.getResourceOutput(slot) : clientResourceOutputs.get(slot).orElse(null);
    }

    public int resourceInputCount() {
        int count = 0;
        for (int i = 0; i < PatternResourceStatePayload.INPUT_SLOTS; i++) {
            if (getResourceInput(i) != null) {
                count++;
            }
        }
        return count;
    }

    public int resourceOutputCount() {
        int count = 0;
        for (int i = 0; i < PatternResourceStatePayload.OUTPUT_SLOTS; i++) {
            if (getResourceOutput(i) != null) {
                count++;
            }
        }
        return count;
    }

    public void receiveResourceState(PatternResourceStatePayload payload) {
        if (!owner.level().isClientSide() || payload.containerId() != containerId) {
            return;
        }
        for (int i = 0; i < PatternResourceStatePayload.INPUT_SLOTS; i++) {
            clientResourceInputs.set(
                    i, i < payload.resourceInputs().size() ? payload.resourceInputs().get(i) : Optional.empty());
        }
        for (int i = 0; i < PatternResourceStatePayload.OUTPUT_SLOTS; i++) {
            clientResourceOutputs.set(
                    i, i < payload.resourceOutputs().size() ? payload.resourceOutputs().get(i) : Optional.empty());
        }
    }

    public boolean applyResourceEdit(PatternResourceEditPayload payload, Player player) {
        if (player.level().isClientSide()
                || player != owner
                || player.containerMenu != this
                || payload.containerId() != containerId
                || !stillValid(player)
                || blockEntity == null
                || !isProcessingMode()) {
            return false;
        }
        int limit =
                payload.isOutput() ? PatternResourceStatePayload.OUTPUT_SLOTS : PatternResourceStatePayload.INPUT_SLOTS;
        if (payload.slot() < 0 || payload.slot() >= limit) {
            return false;
        }
        PatternResourceEntry next;
        switch (payload.action()) {
            case PatternResourceEditPayload.ACTION_CLEAR -> next = null;
            case PatternResourceEditPayload.ACTION_FROM_CURSOR -> {
                ItemStack carried = getCarried();
                if (carried.isEmpty()) {
                    return false;
                }
                ItemAccess cursorAccess =
                        player instanceof ServerPlayer sp ? ItemAccess.forPlayerCursor(sp, this) : null;
                next = PatternResourceEntry.fromContainerItem(carried, cursorAccess);
                if (next == null) {
                    return false;
                }
            }
            case PatternResourceEditPayload.ACTION_SET_EXACT -> {
                PatternResourceEntry.Kind kind = PatternResourceEntry.Kind.byKey(payload.kind());
                Identifier id = Identifier.tryParse(payload.resourceId());
                if (kind == null
                        || id == null
                        || payload.amount() < PatternResourceEntry.MIN_AMOUNT
                        || payload.amount() > PatternResourceEntry.MAX_AMOUNT) {
                    return false;
                }
                if (kind == PatternResourceEntry.Kind.FLUID) {
                    if (!BuiltInRegistries.FLUID.containsKey(id)) {
                        return false;
                    }
                    Fluid fluid = BuiltInRegistries.FLUID.getValue(id);
                    if (fluid == null || fluid == Fluids.EMPTY) {
                        return false;
                    }
                } else {
                    ChemicalResource chemical = ChemicalResource.of(id);
                    if (chemical.isEmpty()) {
                        return false;
                    }
                }
                next = new PatternResourceEntry(kind, id, payload.amount());
            }
            default -> {
                return false;
            }
        }
        if (payload.isOutput()) {
            blockEntity.setResourceOutput(payload.slot(), next);
        } else {
            blockEntity.setResourceInput(payload.slot(), next);
        }
        broadcastChanges();
        return true;
    }

    public int editorRevision() {
        return editorRevision;
    }

    public void receiveEditorState(PatternEditorStatePayload payload) {
        if (!owner.level().isClientSide()
                || payload.containerId() != containerId
                || payload.revision() < editorRevision) {
            return;
        }
        editorRevision = payload.revision();
        for (int i = 0; i < GHOST_INPUT_SLOTS; i++) {
            editorSteps.set(i, i < payload.steps().size() ? payload.steps().get(i) : PatternStep.DEFAULT);
        }
        ghostCursor = payload.ghostCursor().copy();
        cursorStep = payload.cursorStep();
        ghostCursorOutput = payload.cursorOutput();
    }

    public boolean applyEdit(PatternEditPayload payload, Player player) {
        if (player.level().isClientSide()
                || player != owner
                || player.containerMenu != this
                || payload.containerId() != containerId
                || !stillValid(player)) {
            return false;
        }
        broadcastChanges(); // Observe another user's physical-terminal edits before checking the popup revision.
        int slot = payload.slot();
        boolean isOutput = slot >= GHOST_INPUT_SLOTS;
        if (payload.revision() != editorRevision
                || slot < 0
                || slot >= GHOST_SLOT_COUNT
                || (!isProcessingMode() && (isOutput || slot >= CRAFTING_GRID_SLOTS))
                || payload.amount() < 1
                || payload.amount() > PatternData.MAX_AMOUNT
                || payload.sample().isEmpty()
                || !ItemStack.matches(payload.sample(), ghostCraftContainer.getItem(slot))
                || payload.step() == null
                || (isOutput && !payload.step().equals(PatternStep.DEFAULT))
                || (!isProcessingMode() && (payload.amount() != 1 || !payload.step().equals(PatternStep.DEFAULT)))) {
            return false;
        }
        setGhostSample(
                slot,
                ghostCraftContainer.getItem(slot).copyWithCount(payload.amount()),
                isOutput ? PatternStep.DEFAULT : payload.step());
        if (!isProcessingMode()) {
            updateRecipeResult(player);
        }
        broadcastChanges();
        return true;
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
        if (player.level().isClientSide() || player != owner || player.containerMenu != this || !stillValid(player)) {
            return false;
        }
        refreshFromBlockEntity();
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
            ghostCursor = ItemStack.EMPTY;
            cursorStep = PatternStep.DEFAULT;
            ghostCursorOutput = false;
            Collections.fill(editorSteps, PatternStep.DEFAULT);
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
            ghostCursor = ItemStack.EMPTY;
            cursorStep = PatternStep.DEFAULT;
            ghostCursorOutput = false;
            if (!next) {
                Collections.fill(editorSteps, PatternStep.DEFAULT);
            }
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
        if (player != owner || player.containerMenu != this || !stillValid(player)) {
            return ItemStack.EMPTY;
        }
        if (index < 0 || index >= slots.size()) {
            return ItemStack.EMPTY;
        }
        refreshFromBlockEntity();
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
        if (player != owner || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (player.level().isClientSide()) {
            return true;
        }
        if (isWireless) {
            return wirelessSession != null && wirelessSession.valid(player) && wirelessSession.canMode(1);
        }
        return blockEntity != null
                && !blockEntity.isRemoved()
                && blockEntity.getLevel() == player.level()
                && player.level().getBlockEntity(blockEntity.getBlockPos()) == blockEntity
                && stillValid(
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

    /** Populates Pattern Terminal ghost slots directly from a JEI recipe transfer (crafting 3x3 or processing). */
    public void applyJeiTransfer(JeiTransferPatternPayload payload, Player player) {
        if (player.level().isClientSide() || player != owner || player.containerMenu != this || !stillValid(player)) {
            return;
        }
        if (blockEntity == null) {
            return;
        }
        refreshFromBlockEntity();
        ghostCursor = ItemStack.EMPTY;
        cursorStep = PatternStep.DEFAULT;
        ghostCursorOutput = false;
        Collections.fill(editorSteps, PatternStep.DEFAULT);

        boolean processing = payload.processing();
        blockEntity.clearGrid();
        blockEntity.setProcessingMode(processing);
        processingModeData.set(processing ? 1 : 0);

        for (int i = 0; i < GHOST_SLOT_COUNT; i++) {
            ghostCraftContainer.setItem(i, ItemStack.EMPTY);
        }

        List<ItemStack> inItems = payload.inputItems();
        int inLimit = processing ? GHOST_INPUT_SLOTS : CRAFTING_GRID_SLOTS;
        for (int i = 0; i < Math.min(inItems.size(), inLimit); i++) {
            ItemStack st = inItems.get(i);
            if (st != null && !st.isEmpty()) {
                ItemStack cleaned =
                        st.copyWithCount(processing ? Math.clamp(st.getCount(), 1, PatternData.MAX_AMOUNT) : 1);
                blockEntity.setGhostSlot(i, cleaned);
                ghostCraftContainer.setItem(i, cleaned);
            }
        }

        if (processing) {
            List<ItemStack> outItems = payload.outputItems();
            for (int i = 0; i < Math.min(outItems.size(), GHOST_OUTPUT_SLOTS); i++) {
                ItemStack st = outItems.get(i);
                if (st != null && !st.isEmpty()) {
                    ItemStack cleaned = st.copyWithCount(Math.clamp(st.getCount(), 1, PatternData.MAX_AMOUNT));
                    blockEntity.setOutputPreview(i, cleaned);
                    ghostCraftContainer.setItem(GHOST_INPUT_SLOTS + i, cleaned);
                }
            }
            List<PatternResourceEntry> resIn = payload.inputResources();
            for (int i = 0; i < Math.min(resIn.size(), PatternTerminalBlockEntity.RESOURCE_INPUT_SLOTS); i++) {
                blockEntity.setResourceInput(i, resIn.get(i));
            }
            List<PatternResourceEntry> resOut = payload.outputResources();
            for (int i = 0; i < Math.min(resOut.size(), PatternTerminalBlockEntity.RESOURCE_OUTPUT_SLOTS); i++) {
                blockEntity.setResourceOutput(i, resOut.get(i));
            }
        } else {
            updateRecipeResult(player);
        }
        broadcastChanges();
    }

    @Override
    public void broadcastChanges() {
        refreshFromBlockEntity();
        super.broadcastChanges();
        syncEditorState();
    }

    /** Each action reads shared slots before mutation, including two packets processed within one server tick. */
    private void refreshFromBlockEntity() {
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
    }

    private void syncEditorState() {
        if (owner instanceof ServerPlayer serverPlayer && blockEntity != null) {
            List<ItemStack> inputs = new ArrayList<>(GHOST_INPUT_SLOTS);
            List<ItemStack> outputs = new ArrayList<>(GHOST_OUTPUT_SLOTS);
            List<PatternStep> steps = new ArrayList<>(GHOST_INPUT_SLOTS);
            for (int i = 0; i < GHOST_INPUT_SLOTS; i++) {
                inputs.add(ghostCraftContainer.getItem(i));
                steps.add(getGhostStep(i));
            }
            for (int i = 0; i < GHOST_OUTPUT_SLOTS; i++) {
                outputs.add(ghostCraftContainer.getItem(GHOST_INPUT_SLOTS + i));
            }
            PatternData state = new PatternData(inputs, outputs, isProcessingMode(), steps);
            if (!state.sameRecipe(lastEditorRecipe)
                    || !ItemStack.matches(ghostCursor, lastGhostCursor)
                    || !cursorStep.equals(lastCursorStep)
                    || ghostCursorOutput != lastGhostCursorOutput) {
                editorRevision++;
                lastEditorRecipe = state;
                lastGhostCursor = ghostCursor.copy();
                lastCursorStep = cursorStep;
                lastGhostCursorOutput = ghostCursorOutput;
                PacketDistributor.sendToPlayer(
                        serverPlayer,
                        new PatternEditorStatePayload(
                                containerId, editorRevision, steps, ghostCursor.copy(), cursorStep, ghostCursorOutput));
            }
            List<Optional<PatternResourceEntry>> curResIn = blockEntity.getResourceInputsSnapshot();
            List<Optional<PatternResourceEntry>> curResOut = blockEntity.getResourceOutputsSnapshot();
            if (!curResIn.equals(lastSyncedResourceInputs) || !curResOut.equals(lastSyncedResourceOutputs)) {
                lastSyncedResourceInputs = curResIn;
                lastSyncedResourceOutputs = curResOut;
                PacketDistributor.sendToPlayer(
                        serverPlayer, new PatternResourceStatePayload(containerId, curResIn, curResOut));
            }
        }
    }
}
