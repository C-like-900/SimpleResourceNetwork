package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Tile entity for the Grid Terminal opening the inventory viewing menu.
 */
public class GridBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private ResourceNetwork network;

    public GridBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.GRID.get(), pos, state);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.grid");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        getNetwork();
        return new GridMenu(containerId, playerInventory, this);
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
}
