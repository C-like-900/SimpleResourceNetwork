package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.menu.AutocraftTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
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

/** Block entity for the Autocrafting Terminal (Терминал автокрафта). */
public class AutocraftTerminalBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private ResourceNetwork network;

    public AutocraftTerminalBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AUTOCRAFT_TERMINAL.get(), pos, state);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.autocraft_terminal");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        if (network == null && level != null && !level.isClientSide()) {
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
        return new AutocraftTerminalMenu(containerId, playerInventory, this);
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
}
