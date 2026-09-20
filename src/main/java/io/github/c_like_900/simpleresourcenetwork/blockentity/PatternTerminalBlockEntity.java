package io.github.c_like_900.simpleresourcenetwork.blockentity;

import com.mojang.serialization.Codec;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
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
 * Block entity for the Pattern Terminal (Стол кодирования шаблонов).
 * Holds the 3x3 ghost crafting matrix and pattern input/output slots.
 * Supports Crafting Table recipes and Processing recipes (smelting/machines).
 */
public class PatternTerminalBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private ResourceNetwork network;
    private final ItemStack[] ghostGrid = new ItemStack[9];
    private ItemStack inputPattern = ItemStack.EMPTY;
    private ItemStack outputPattern = ItemStack.EMPTY;
    private ItemStack outputPreview = ItemStack.EMPTY;
    private boolean processingMode = false;

    public PatternTerminalBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PATTERN_TERMINAL.get(), pos, state);
        Arrays.fill(ghostGrid, ItemStack.EMPTY);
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
            updateOutputPreview();
        }
        setChanged();
    }

    public ItemStack getGhostSlot(int slot) {
        if (slot >= 0 && slot < 9) {
            return ghostGrid[slot];
        }
        return ItemStack.EMPTY;
    }

    public void setGhostSlot(int slot, ItemStack stack) {
        if (slot >= 0 && slot < 9) {
            ghostGrid[slot] = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
            if (!processingMode) {
                updateOutputPreview();
            }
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
            if (data.isValid() && data.inputs().size() == 9) {
                this.processingMode = data.isProcessing();
                for (int i = 0; i < 9; i++) {
                    ghostGrid[i] = data.inputs().get(i).copy();
                }
                if (processingMode) {
                    this.outputPreview = data.output().copy();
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

    public ItemStack getOutputPreview() {
        return outputPreview;
    }

    public void setOutputPreview(ItemStack preview) {
        this.outputPreview = preview != null ? preview : ItemStack.EMPTY;
        setChanged();
    }

    public void updateOutputPreview() {
        if (processingMode) return; // In processing mode, output preview is set manually by player
        if (level == null) return;

        List<ItemStack> list = new ArrayList<>(9);
        boolean anyPresent = false;
        for (ItemStack st : ghostGrid) {
            if (!st.isEmpty()) anyPresent = true;
            list.add(st);
        }

        if (!anyPresent) {
            outputPreview = ItemStack.EMPTY;
            return;
        }

        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            CraftingInput input = CraftingInput.of(3, 3, list);
            Optional<RecipeHolder<CraftingRecipe>> match = serverLevel.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, serverLevel);
            if (match.isPresent()) {
                outputPreview = match.get().value().assemble(input);
            } else {
                outputPreview = ItemStack.EMPTY;
            }
        }
    }

    public boolean encodePattern() {
        if (!processingMode) {
            updateOutputPreview();
        }
        if (outputPreview.isEmpty()) return false;
        if (inputPattern.isEmpty() || !inputPattern.is(ModItems.BLANK_PATTERN.get())) return false;
        if (!outputPattern.isEmpty()) return false;

        boolean hasAnyInput = false;
        for (ItemStack st : ghostGrid) {
            if (!st.isEmpty()) {
                hasAnyInput = true;
                break;
            }
        }
        if (!hasAnyInput) return false;

        inputPattern.shrink(1);

        ItemStack encoded = new ItemStack(ModItems.CRAFTING_PATTERN.get());
        List<ItemStack> copiedInputs = new ArrayList<>(9);
        for (ItemStack st : ghostGrid) {
            copiedInputs.add(st.isEmpty() ? ItemStack.EMPTY : st.copy());
        }

        CraftingPatternItem.setPatternData(encoded, new PatternData(copiedInputs, outputPreview.copy(), processingMode));
        outputPattern = encoded;

        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundSource.BLOCKS, 0.7f, 1.0f);
        }
        setChanged();
        return true;
    }

    public void clearGrid() {
        Arrays.fill(ghostGrid, ItemStack.EMPTY);
        outputPreview = ItemStack.EMPTY;
        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.BLOCKS, 0.5f, 1.2f);
        }
        setChanged();
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("ProcessingMode", Codec.BOOL, processingMode);
        for (int i = 0; i < 9; i++) {
            if (!ghostGrid[i].isEmpty()) {
                output.store("Ghost_" + i, ItemStack.CODEC, ghostGrid[i]);
            }
        }
        if (!inputPattern.isEmpty()) {
            output.store("InputPattern", ItemStack.CODEC, inputPattern);
        }
        if (!outputPattern.isEmpty()) {
            output.store("OutputPattern", ItemStack.CODEC, outputPattern);
        }
        if (processingMode && !outputPreview.isEmpty()) {
            output.store("OutputPreview", ItemStack.CODEC, outputPreview);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        processingMode = input.read("ProcessingMode", Codec.BOOL).orElse(false);
        for (int i = 0; i < 9; i++) {
            ghostGrid[i] = input.read("Ghost_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
        }
        inputPattern = input.read("InputPattern", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        outputPattern = input.read("OutputPattern", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        if (processingMode) {
            outputPreview = input.read("OutputPreview", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        } else {
            updateOutputPreview();
        }
    }
}
