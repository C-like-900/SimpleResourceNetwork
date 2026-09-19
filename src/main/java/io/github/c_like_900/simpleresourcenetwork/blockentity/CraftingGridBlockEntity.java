package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.menu.CraftingGridMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

/**
 * Tile entity for the Crafting Terminal.
 * Retains 3x3 crafting matrix contents and connects to Resource Network.
 */
public class CraftingGridBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private final ItemStackHandler craftMatrix = new ItemStackHandler(9) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private ResourceNetwork network;

    public CraftingGridBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CRAFTING_GRID.get(), pos, state);
    }

    public ItemStackHandler getCraftMatrix() {
        return craftMatrix;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.crafting_grid");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        getNetwork();
        return new CraftingGridMenu(containerId, playerInventory, this);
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
        if (network == null && level != null && !level.isClientSide()) {
            io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        for (int i = 0; i < craftMatrix.getSlots(); i++) {
            ItemStack stack = craftMatrix.getStackInSlot(i);
            if (!stack.isEmpty()) {
                output.store("Craft_" + i, ItemStack.CODEC, stack);
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        for (int i = 0; i < craftMatrix.getSlots(); i++) {
            ItemStack stack = input.read("Craft_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            craftMatrix.setStackInSlot(i, stack);
        }
    }
}
