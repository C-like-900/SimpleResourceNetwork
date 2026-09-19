package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.network.IStorageNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jetbrains.annotations.Nullable;

/**
 * Tile entity for Storage Bus reading connected inventories via NeoForge Capabilities.
 */
public class StorageBusBlockEntity extends BlockEntity implements IStorageNode {

    private ResourceNetwork network;
    private int priority = 0;

    public StorageBusBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STORAGE_BUS.get(), pos, state);
    }

    @Override
    public int getPriority() {
        return priority;
    }

    @Override
    public void setPriority(int priority) {
        this.priority = priority;
        if (network != null) {
            network.sortStorageNodes();
        }
        setChanged();
    }

    @Nullable
    @Override
    public ResourceHandler<ItemResource> getItemHandler() {
        if (level == null || level.isClientSide()) return null;

        Direction facing = getBlockState().getValue(StorageBusBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing);

        return level.getCapability(Capabilities.Item.BLOCK, targetPos, facing.getOpposite());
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

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("Priority", priority);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.priority = input.getIntOr("Priority", 0);
    }
}
