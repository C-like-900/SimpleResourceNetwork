package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.menu.StorageBusMenu;
import io.github.c_like_900.simpleresourcenetwork.network.IStorageNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jetbrains.annotations.Nullable;

/**
 * Tile entity for Storage Bus reading connected inventories via NeoForge Capabilities.
 * Supports priority sorting, item filtering, and GUI.
 */
public class StorageBusBlockEntity extends BlockEntity implements IStorageNode, MenuProvider {

    private final ItemStackHandler filterInventory = new ItemStackHandler(9) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private ResourceNetwork network;
    private int priority = 0;
    private boolean isBlacklist = false;

    protected final ContainerData priorityData = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> priority & 0xFFFF;
                case 1 -> (priority >> 16) & 0xFFFF;
                case 2 -> isBlacklist ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            // Updated from server
        }

        @Override
        public int getCount() {
            return 3;
        }
    };

    public StorageBusBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STORAGE_BUS.get(), pos, state);
    }

    public ItemStackHandler getFilterInventory() {
        return filterInventory;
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

    @Override
    public boolean canInsert(ItemStack stack) {
        return matchesFilter(stack);
    }

    @Override
    public boolean canExtract(ItemStack stack) {
        return matchesFilter(stack);
    }

    public boolean isBlacklist() {
        return isBlacklist;
    }

    public void setBlacklist(boolean blacklist) {
        this.isBlacklist = blacklist;
        setChanged();
    }

    private boolean matchesFilter(ItemStack stack) {
        boolean hasAnyFilter = false;
        boolean matched = false;
        for (int i = 0; i < filterInventory.getSlots(); i++) {
            ItemStack filter = filterInventory.getStackInSlot(i);
            if (!filter.isEmpty()) {
                hasAnyFilter = true;
                if (ItemStack.isSameItemSameComponents(filter, stack)) {
                    matched = true;
                    break;
                }
            }
        }
        if (!hasAnyFilter) return true;
        return isBlacklist ? !matched : matched;
    }

    @Nullable
    @Override
    public ResourceHandler<ItemResource> getItemHandler() {
        if (level == null || level.isClientSide()) return null;

        Direction facing = getBlockState().getValue(StorageBusBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing);

        ResourceHandler<ItemResource> handler = level.getCapability(Capabilities.Item.BLOCK, targetPos, facing.getOpposite());
        if (handler == null) {
            handler = level.getCapability(Capabilities.Item.BLOCK, targetPos, null);
        }
        if (handler == null) {
            BlockPos oppPos = worldPosition.relative(facing.getOpposite());
            handler = level.getCapability(Capabilities.Item.BLOCK, oppPos, facing);
            if (handler == null) {
                handler = level.getCapability(Capabilities.Item.BLOCK, oppPos, null);
            }
        }
        return handler;
    }

    @Nullable
    public BlockPos getTargetInventoryPos() {
        if (level == null) return null;
        Direction facing = getBlockState().getValue(StorageBusBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing);
        if (level.getCapability(Capabilities.Item.BLOCK, targetPos, facing.getOpposite()) != null ||
            level.getCapability(Capabilities.Item.BLOCK, targetPos, null) != null) {
            return targetPos;
        }
        BlockPos oppPos = worldPosition.relative(facing.getOpposite());
        if (level.getCapability(Capabilities.Item.BLOCK, oppPos, facing) != null ||
            level.getCapability(Capabilities.Item.BLOCK, oppPos, null) != null) {
            return oppPos;
        }
        return null;
    }

    @Nullable
    @Override
    public BlockPos getCanonicalTargetPos() {
        BlockPos pos = getTargetInventoryPos();
        if (pos == null || level == null) return null;

        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof net.minecraft.world.level.block.ChestBlock) {
            if (state.hasProperty(net.minecraft.world.level.block.ChestBlock.TYPE)) {
                net.minecraft.world.level.block.state.properties.ChestType type = state.getValue(net.minecraft.world.level.block.ChestBlock.TYPE);
                if (type != net.minecraft.world.level.block.state.properties.ChestType.SINGLE) {
                    Direction connectedDir = net.minecraft.world.level.block.ChestBlock.getConnectedDirection(state);
                    BlockPos otherPos = pos.relative(connectedDir);
                    return pos.compareTo(otherPos) < 0 ? pos : otherPos;
                }
            }
        }
        return pos;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.storage_bus");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new StorageBusMenu(containerId, playerInventory, this, priorityData);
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
        output.putBoolean("IsBlacklist", isBlacklist);
        for (int i = 0; i < filterInventory.getSlots(); i++) {
            ItemStack stack = filterInventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                output.store("Filter_" + i, ItemStack.CODEC, stack);
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.priority = input.getIntOr("Priority", 0);
        this.isBlacklist = input.getBooleanOr("IsBlacklist", false);
        for (int i = 0; i < filterInventory.getSlots(); i++) {
            ItemStack stack = input.read("Filter_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            filterInventory.setStackInSlot(i, stack);
        }
    }
}
