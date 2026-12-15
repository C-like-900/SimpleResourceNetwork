package io.github.c_like_900.simpleresourcenetwork.blockentity;

import com.mojang.serialization.Codec;

import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternResourceEntry;
import io.github.c_like_900.simpleresourcenetwork.item.PatternStep;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.patterneditor.PatternResourceStatePayload;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Block entity for the Pattern Terminal (Стол кодирования шаблонов). Holds the 3x3 ghost crafting matrix and pattern
 * input/output slots. Supports Crafting Table recipes and Processing recipes (smelting/machines).
 */
public class PatternTerminalBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private static final int GHOST_INPUT_SLOTS = 81;
    private static final int OUTPUT_PREVIEW_SLOTS = 27;
    public static final int RESOURCE_INPUT_SLOTS = PatternResourceStatePayload.INPUT_SLOTS;
    public static final int RESOURCE_OUTPUT_SLOTS = PatternResourceStatePayload.OUTPUT_SLOTS;
    private static final int CRAFTING_GRID_WIDTH = 3;
    private static final int CRAFTING_GRID_SLOTS = CRAFTING_GRID_WIDTH * CRAFTING_GRID_WIDTH;

    private ResourceNetwork network;
    private final ItemStack[] ghostGrid = new ItemStack[GHOST_INPUT_SLOTS];
    private final PatternStep[] ghostSteps = new PatternStep[GHOST_INPUT_SLOTS];
    private final @Nullable PatternResourceEntry[] resourceInputs = new PatternResourceEntry[RESOURCE_INPUT_SLOTS];
    private final @Nullable PatternResourceEntry[] resourceOutputs = new PatternResourceEntry[RESOURCE_OUTPUT_SLOTS];
    private ItemStack inputPattern = ItemStack.EMPTY;
    private ItemStack outputPattern = ItemStack.EMPTY;
    private final ItemStack[] outputPreviews = new ItemStack[OUTPUT_PREVIEW_SLOTS];
    private boolean processingMode = false;

    public PatternTerminalBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PATTERN_TERMINAL.get(), pos, state);
        Arrays.fill(ghostGrid, ItemStack.EMPTY);
        Arrays.fill(ghostSteps, PatternStep.DEFAULT);
        Arrays.fill(outputPreviews, ItemStack.EMPTY);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.pattern_terminal");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new PatternTerminalMenu(containerId, playerInventory, this);
    }

    @Override
    public Level getLevel() {
        return super.getLevel();
    }

    @Override
    public BlockPos getBlockPos() {
        return this.worldPosition;
    }

    @Nullable
    @Override
    public ResourceNetwork getNetwork() {
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
    }

    public boolean isProcessingMode() {
        return processingMode;
    }

    public void setProcessingMode(boolean processingMode) {
        this.processingMode = processingMode;
        if (!processingMode) {
            for (int i = 0; i < ghostGrid.length; i++) {
                if (!ghostGrid[i].isEmpty()) {
                    ghostGrid[i] = ghostGrid[i].copyWithCount(1);
                }
            }
            Arrays.fill(ghostSteps, PatternStep.DEFAULT);
            Arrays.fill(outputPreviews, ItemStack.EMPTY);
            Arrays.fill(resourceInputs, null);
            Arrays.fill(resourceOutputs, null);
            updateOutputPreview();
        }
        setChanged();
    }

    public @Nullable PatternResourceEntry getResourceInput(int slot) {
        return slot >= 0 && slot < RESOURCE_INPUT_SLOTS ? resourceInputs[slot] : null;
    }

    public void setResourceInput(int slot, @Nullable PatternResourceEntry entry) {
        if (slot >= 0 && slot < RESOURCE_INPUT_SLOTS) {
            resourceInputs[slot] = processingMode ? entry : null;
            setChanged();
        }
    }

    public @Nullable PatternResourceEntry getResourceOutput(int slot) {
        return slot >= 0 && slot < RESOURCE_OUTPUT_SLOTS ? resourceOutputs[slot] : null;
    }

    public void setResourceOutput(int slot, @Nullable PatternResourceEntry entry) {
        if (slot >= 0 && slot < RESOURCE_OUTPUT_SLOTS) {
            resourceOutputs[slot] = processingMode ? entry : null;
            setChanged();
        }
    }

    public List<Optional<PatternResourceEntry>> getResourceInputsSnapshot() {
        List<Optional<PatternResourceEntry>> list = new ArrayList<>(RESOURCE_INPUT_SLOTS);
        for (int i = 0; i < RESOURCE_INPUT_SLOTS; i++) {
            list.add(Optional.ofNullable(resourceInputs[i]));
        }
        return List.copyOf(list);
    }

    public List<Optional<PatternResourceEntry>> getResourceOutputsSnapshot() {
        List<Optional<PatternResourceEntry>> list = new ArrayList<>(RESOURCE_OUTPUT_SLOTS);
        for (int i = 0; i < RESOURCE_OUTPUT_SLOTS; i++) {
            list.add(Optional.ofNullable(resourceOutputs[i]));
        }
        return List.copyOf(list);
    }

    public boolean hasAnyResourceInput() {
        if (!processingMode) {
            return false;
        }
        for (PatternResourceEntry entry : resourceInputs) {
            if (entry != null) {
                return true;
            }
        }
        return false;
    }

    public boolean hasAnyResourceOutput() {
        if (!processingMode) {
            return false;
        }
        for (PatternResourceEntry entry : resourceOutputs) {
            if (entry != null) {
                return true;
            }
        }
        return false;
    }

    public ItemStack getGhostSlot(int slot) {
        if (slot >= 0 && slot < GHOST_INPUT_SLOTS) {
            return ghostGrid[slot];
        }
        return ItemStack.EMPTY;
    }

    public void setGhostSlot(int slot, ItemStack stack) {
        if (slot >= 0 && slot < GHOST_INPUT_SLOTS) {
            ghostGrid[slot] =
                    stack.isEmpty()
                            ? ItemStack.EMPTY
                            : stack.copyWithCount(
                                    processingMode ? Math.clamp(stack.getCount(), 1, PatternData.MAX_AMOUNT) : 1);
            if (stack.isEmpty()) {
                ghostSteps[slot] = PatternStep.DEFAULT;
            }
            if (!processingMode) {
                updateOutputPreview();
            }
            setChanged();
        }
    }

    public PatternStep getGhostStep(int slot) {
        return slot >= 0 && slot < GHOST_INPUT_SLOTS ? ghostSteps[slot] : PatternStep.DEFAULT;
    }

    public void setGhostStep(int slot, PatternStep step) {
        if (slot >= 0 && slot < GHOST_INPUT_SLOTS) {
            ghostSteps[slot] = processingMode && !ghostGrid[slot].isEmpty() ? step : PatternStep.DEFAULT;
            setChanged();
        }
    }

    public ItemStack getInputPattern() {
        return inputPattern;
    }

    public void setInputPattern(ItemStack stack) {
        this.inputPattern = stack;
        // If an encoded pattern is inserted into the input slot, load its recipe into the ghost grid!
        if (stack.is(ModItems.CRAFTING_PATTERN.get())) {
            PatternData data = CraftingPatternItem.getPatternData(stack);
            if (data.isValid()) {
                this.processingMode = data.isProcessing();
                Arrays.fill(ghostGrid, ItemStack.EMPTY);
                Arrays.fill(ghostSteps, PatternStep.DEFAULT);
                Arrays.fill(outputPreviews, ItemStack.EMPTY);
                Arrays.fill(resourceInputs, null);
                Arrays.fill(resourceOutputs, null);
                List<ItemStack> patternInputs = data.inputs();
                for (int i = 0; i < Math.min(GHOST_INPUT_SLOTS, patternInputs.size()); i++) {
                    ghostGrid[i] = processingMode ? patternInputs.get(i).copy() : patternInputs.get(i).copyWithCount(1);
                    ghostSteps[i] = data.step(i);
                }
                List<ItemStack> patternOutputs = data.outputs();
                if (processingMode) {
                    for (int i = 0; i < Math.min(OUTPUT_PREVIEW_SLOTS, patternOutputs.size()); i++) {
                        outputPreviews[i] = patternOutputs.get(i).copy();
                    }
                    List<PatternResourceEntry> resIn = data.resourceInputs();
                    for (int i = 0; i < Math.min(RESOURCE_INPUT_SLOTS, resIn.size()); i++) {
                        resourceInputs[i] = resIn.get(i);
                    }
                    List<PatternResourceEntry> resOut = data.resourceOutputs();
                    for (int i = 0; i < Math.min(RESOURCE_OUTPUT_SLOTS, resOut.size()); i++) {
                        resourceOutputs[i] = resOut.get(i);
                    }
                } else {
                    updateOutputPreview();
                }
            }
        }
        setChanged();
    }

    public ItemStack getOutputPattern() {
        return outputPattern;
    }

    public void setOutputPattern(ItemStack stack) {
        this.outputPattern = stack;
        setChanged();
    }

    public ItemStack getOutputPreview(int index) {
        if (index >= 0 && index < OUTPUT_PREVIEW_SLOTS) {
            return outputPreviews[index];
        }
        return ItemStack.EMPTY;
    }

    public void setOutputPreview(int index, ItemStack preview) {
        if (index >= 0 && index < OUTPUT_PREVIEW_SLOTS) {
            this.outputPreviews[index] = preview != null ? preview : ItemStack.EMPTY;
            setChanged();
        }
    }

    public ItemStack getOutputPreview() {
        return outputPreviews[0];
    }

    public void setOutputPreview(ItemStack preview) {
        setOutputPreview(0, preview);
    }

    public void updateOutputPreview() {
        if (processingMode) {
            return;
        } // In processing mode, output previews are set manually by player
        if (level == null) {
            return;
        }

        List<ItemStack> list = new ArrayList<>(CRAFTING_GRID_SLOTS);
        boolean anyPresent = false;
        for (int i = 0; i < CRAFTING_GRID_SLOTS; i++) {
            ItemStack ingredient = ghostGrid[i];
            if (!ingredient.isEmpty()) {
                anyPresent = true;
            }
            list.add(ingredient);
        }

        if (!anyPresent) {
            Arrays.fill(outputPreviews, ItemStack.EMPTY);
            return;
        }

        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            CraftingInput input = CraftingInput.of(CRAFTING_GRID_WIDTH, CRAFTING_GRID_WIDTH, list);
            Optional<RecipeHolder<CraftingRecipe>> match =
                    serverLevel.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, serverLevel);
            if (match.isPresent()) {
                outputPreviews[0] = match.get().value().assemble(input);
            } else {
                outputPreviews[0] = ItemStack.EMPTY;
            }
            for (int i = 1; i < 27; i++) {
                outputPreviews[i] = ItemStack.EMPTY;
            }
        }
    }

    public boolean encodePattern() {
        if (!processingMode) {
            updateOutputPreview();
        }
        List<ItemStack> nonNullOutputs = new ArrayList<>();
        if (processingMode) {
            for (ItemStack out : outputPreviews) {
                if (out != null && !out.isEmpty()) {
                    nonNullOutputs.add(out.copy());
                }
            }
        } else {
            if (!outputPreviews[0].isEmpty()) {
                nonNullOutputs.add(outputPreviews[0].copy());
            }
        }
        List<PatternResourceEntry> copiedResInputs = new ArrayList<>();
        List<PatternResourceEntry> copiedResOutputs = new ArrayList<>();
        if (processingMode) {
            for (PatternResourceEntry entry : resourceInputs) {
                if (entry != null) {
                    copiedResInputs.add(entry);
                }
            }
            for (PatternResourceEntry entry : resourceOutputs) {
                if (entry != null) {
                    copiedResOutputs.add(entry);
                }
            }
        }
        if (nonNullOutputs.isEmpty() && copiedResOutputs.isEmpty()) {
            return false;
        }
        if (inputPattern.isEmpty()
                || (!inputPattern.is(ModItems.BLANK_PATTERN.get())
                        && !inputPattern.is(ModItems.CRAFTING_PATTERN.get()))) {
            return false;
        }
        if (!outputPattern.isEmpty()) {
            return false;
        }

        boolean hasAnyInput = !copiedResInputs.isEmpty();
        int checkLimit = processingMode ? 81 : 9;
        for (int i = 0; i < checkLimit && !hasAnyInput; i++) {
            if (!ghostGrid[i].isEmpty()) {
                hasAnyInput = true;
            }
        }
        if (!hasAnyInput) {
            return false;
        }

        inputPattern.shrink(1);

        ItemStack encoded = new ItemStack(ModItems.CRAFTING_PATTERN.get());
        List<ItemStack> copiedInputs = new ArrayList<>();
        List<PatternStep> copiedSteps = new ArrayList<>();
        if (processingMode) {
            for (int i = 0; i < 81; i++) {
                ItemStack ingredient = ghostGrid[i];
                if (!ingredient.isEmpty()) {
                    copiedInputs.add(ingredient.copy());
                    copiedSteps.add(ghostSteps[i]);
                }
            }
        } else {
            for (int i = 0; i < CRAFTING_GRID_SLOTS; i++) {
                ItemStack ingredient = ghostGrid[i];
                copiedInputs.add(ingredient.isEmpty() ? ItemStack.EMPTY : ingredient.copyWithCount(1));
            }
        }

        CraftingPatternItem.setPatternData(
                encoded,
                new PatternData(
                        copiedInputs, nonNullOutputs, processingMode, copiedSteps, copiedResInputs, copiedResOutputs));
        outputPattern = encoded;

        if (level != null) {
            level.playSound(
                    null, worldPosition, SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundSource.BLOCKS, 0.7f, 1.0f);
        }
        setChanged();
        return true;
    }

    public void clearGrid() {
        Arrays.fill(ghostGrid, ItemStack.EMPTY);
        Arrays.fill(ghostSteps, PatternStep.DEFAULT);
        Arrays.fill(outputPreviews, ItemStack.EMPTY);
        Arrays.fill(resourceInputs, null);
        Arrays.fill(resourceOutputs, null);
        if (level != null) {
            level.playSound(
                    null, worldPosition, SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.BLOCKS, 0.5f, 1.2f);
        }
        setChanged();
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("ProcessingMode", Codec.BOOL, processingMode);
        for (int i = 0; i < 81; i++) {
            if (!ghostGrid[i].isEmpty()) {
                output.store("Ghost_" + i, PatternData.GHOST_STACK_CODEC, ghostGrid[i]);
                if (!ghostSteps[i].equals(PatternStep.DEFAULT)) {
                    output.store("Step_" + i, PatternStep.CODEC, ghostSteps[i]);
                }
            }
        }
        if (!inputPattern.isEmpty()) {
            output.store("InputPattern", ItemStack.CODEC, inputPattern);
        }
        if (!outputPattern.isEmpty()) {
            output.store("OutputPattern", ItemStack.CODEC, outputPattern);
        }
        if (processingMode) {
            for (int i = 0; i < 27; i++) {
                if (!outputPreviews[i].isEmpty()) {
                    output.store("OutputPreview_" + i, PatternData.GHOST_STACK_CODEC, outputPreviews[i]);
                }
            }
            for (int i = 0; i < RESOURCE_INPUT_SLOTS; i++) {
                if (resourceInputs[i] != null) {
                    output.store("ResourceInput_" + i, PatternResourceEntry.CODEC, resourceInputs[i]);
                }
            }
            for (int i = 0; i < RESOURCE_OUTPUT_SLOTS; i++) {
                if (resourceOutputs[i] != null) {
                    output.store("ResourceOutput_" + i, PatternResourceEntry.CODEC, resourceOutputs[i]);
                }
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        processingMode = input.read("ProcessingMode", Codec.BOOL).orElse(false);
        for (int i = 0; i < 81; i++) {
            ghostGrid[i] = input.read("Ghost_" + i, PatternData.GHOST_STACK_CODEC).orElse(ItemStack.EMPTY);
            if (!processingMode && !ghostGrid[i].isEmpty()) {
                ghostGrid[i] = ghostGrid[i].copyWithCount(1);
            }
            ghostSteps[i] =
                    processingMode && !ghostGrid[i].isEmpty()
                            ? input.read("Step_" + i, PatternStep.CODEC).orElse(PatternStep.DEFAULT)
                            : PatternStep.DEFAULT;
        }
        inputPattern = input.read("InputPattern", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        outputPattern = input.read("OutputPattern", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        Arrays.fill(outputPreviews, ItemStack.EMPTY);
        Arrays.fill(resourceInputs, null);
        Arrays.fill(resourceOutputs, null);
        if (processingMode) {
            for (int i = 0; i < 27; i++) {
                outputPreviews[i] =
                        input.read("OutputPreview_" + i, PatternData.GHOST_STACK_CODEC).orElse(ItemStack.EMPTY);
            }
            if (outputPreviews[0].isEmpty()) {
                outputPreviews[0] = input.read("OutputPreview", ItemStack.CODEC).orElse(ItemStack.EMPTY);
            }
            for (int i = 0; i < RESOURCE_INPUT_SLOTS; i++) {
                resourceInputs[i] = input.read("ResourceInput_" + i, PatternResourceEntry.CODEC).orElse(null);
            }
            for (int i = 0; i < RESOURCE_OUTPUT_SLOTS; i++) {
                resourceOutputs[i] = input.read("ResourceOutput_" + i, PatternResourceEntry.CODEC).orElse(null);
            }
        } else {
            updateOutputPreview();
        }
    }
}
