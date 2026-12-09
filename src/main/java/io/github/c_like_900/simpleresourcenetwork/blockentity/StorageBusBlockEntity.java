package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge;
import io.github.c_like_900.simpleresourcenetwork.gas.IChemicalStorageHandler;
import io.github.c_like_900.simpleresourcenetwork.gateway.NetworkGatewayBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.menu.StorageBusMenu;
import io.github.c_like_900.simpleresourcenetwork.network.FilterMatching;
import io.github.c_like_900.simpleresourcenetwork.network.IChemicalStorageNode;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkStorageEndpoint;
import io.github.c_like_900.simpleresourcenetwork.network.IStorageNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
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
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;

import org.jetbrains.annotations.Nullable;

/**
 * Tile entity for Storage Bus reading connected inventories via NeoForge Capabilities. Supports priority sorting, item
 * filtering, and GUI.
 */
public class StorageBusBlockEntity extends BlockEntity implements IStorageNode, MenuProvider {
    private static final int FILTER_SLOTS = 9;
    private static final int DATA_PRIORITY_LOW = 0;
    private static final int DATA_PRIORITY_HIGH = 1;
    private static final int DATA_BLACKLIST = 2;
    private static final int DATA_FILTER_MODE = 3;
    private static final int DATA_COUNT = 4;
    private static final int DATA_WORD_BITS = 16;
    private static final int DATA_WORD_MASK = 0xFFFF;

    private final ItemStackHandler filterInventory =
            new ItemStackHandler(FILTER_SLOTS) {
                @Override
                protected void onContentsChanged(int slot) {
                    setChanged();
                }
            };

    private ResourceNetwork network;
    private int priority = 0;
    private boolean isBlacklist = false;
    private int filterMode = 0;

    // Vanilla menu data uses 16-bit words; preserve both halves of a signed int priority.
    protected final ContainerData priorityData =
            new ContainerData() {
                @Override
                public int get(int index) {
                    return switch (index) {
                        case DATA_PRIORITY_LOW -> priority & DATA_WORD_MASK;
                        case DATA_PRIORITY_HIGH -> (priority >> DATA_WORD_BITS) & DATA_WORD_MASK;
                        case DATA_BLACKLIST -> isBlacklist ? 1 : 0;
                        case DATA_FILTER_MODE -> filterMode;
                        default -> 0;
                    };
                }

                @Override
                public void set(int index, int value) {
                    if (index == DATA_FILTER_MODE) {
                        filterMode = value;
                    }
                }

                @Override
                public int getCount() {
                    return DATA_COUNT;
                }
            };

    public StorageBusBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STORAGE_BUS.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) {
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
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

    public int getFilterMode() {
        return filterMode;
    }

    public void setFilterMode(int filterMode) {
        this.filterMode = filterMode;
        setChanged();
    }

    private boolean matchesFilter(ItemStack stack) {
        boolean hasAnyFilter = false;
        boolean matched = false;
        for (int i = 0; i < filterInventory.getSlots(); i++) {
            ItemStack filter = filterInventory.getStackInSlot(i);
            if (!filter.isEmpty()) {
                hasAnyFilter = true;
                if (FilterMatching.matches(filter, stack, FilterMatching.FilterMode.byId(filterMode))) {
                    matched = true;
                    break;
                }
            }
        }
        if (!hasAnyFilter) {
            return true;
        }
        return isBlacklist ? !matched : matched;
    }

    @Override
    public boolean canConnectOnSide(Direction side) {
        Direction facing = getBlockState().getValue(StorageBusBlock.FACING);
        return side == facing.getOpposite();
    }

    @Nullable
    @Override
    public ResourceHandler<ItemResource> getItemHandler() {
        if (level == null || level.isClientSide()) {
            return null;
        }

        Direction facing = getBlockState().getValue(StorageBusBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing);

        if (!level.isLoaded(targetPos)) {
            return null;
        }
        BlockEntity targetEntity = level.getBlockEntity(targetPos);
        if (targetEntity instanceof NetworkGatewayBlockEntity gateway && gateway.getNetwork() == this.network) {
            return null;
        }
        if (targetEntity instanceof INetworkStorageEndpoint endpoint) {
            return endpoint.getItemHandler();
        }

        ResourceHandler<ItemResource> handler =
                level.getCapability(Capabilities.Item.BLOCK, targetPos, facing.getOpposite());
        if (handler == null) {
            handler = level.getCapability(Capabilities.Item.BLOCK, targetPos, null);
        }
        return handler;
    }

    @Nullable
    public BlockPos getTargetInventoryPos() {
        if (level == null) {
            return null;
        }
        Direction facing = getBlockState().getValue(StorageBusBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing);
        if (!level.isLoaded(targetPos)) {
            return null;
        }
        BlockEntity targetEntity = level.getBlockEntity(targetPos);
        if (targetEntity instanceof NetworkGatewayBlockEntity gateway && gateway.getNetwork() == this.network) {
            return null;
        }
        if (targetEntity instanceof INetworkStorageEndpoint) {
            return targetPos;
        }
        if (level.getCapability(Capabilities.Item.BLOCK, targetPos, facing.getOpposite()) != null
                || level.getCapability(Capabilities.Item.BLOCK, targetPos, null) != null) {
            return targetPos;
        }
        return null;
    }

    @Nullable
    public ResourceHandler<FluidResource> getFluidHandler() {
        if (level == null || level.isClientSide()) {
            return null;
        }
        Direction facing = getBlockState().getValue(StorageBusBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing);
        if (!level.isLoaded(targetPos)) {
            return null;
        }
        BlockEntity targetEntity = level.getBlockEntity(targetPos);
        if (targetEntity instanceof NetworkGatewayBlockEntity gateway && gateway.getNetwork() == this.network) {
            return null;
        }
        ResourceHandler<FluidResource> handler =
                level.getCapability(Capabilities.Fluid.BLOCK, targetPos, facing.getOpposite());
        if (handler == null) {
            handler = level.getCapability(Capabilities.Fluid.BLOCK, targetPos, null);
        }
        return handler;
    }

    @Nullable
    public BlockPos getFluidTargetPos() {
        if (level == null) {
            return null;
        }
        Direction facing = getBlockState().getValue(StorageBusBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing);
        if (!level.isLoaded(targetPos)) {
            return null;
        }
        return getFluidHandler() != null ? targetPos : null;
    }

    @Nullable
    public IChemicalStorageHandler getChemicalHandler() {
        if (level == null || level.isClientSide()) {
            return null;
        }
        Direction facing = getBlockState().getValue(StorageBusBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing);
        if (!level.isLoaded(targetPos)) {
            return null;
        }
        BlockEntity targetEntity = level.getBlockEntity(targetPos);
        if (targetEntity instanceof NetworkGatewayBlockEntity gateway && gateway.getNetwork() == this.network) {
            return null;
        }
        if (targetEntity instanceof IChemicalStorageNode nativeNode) {
            return nativeNode.getChemicalHandler();
        }
        return MekanismChemicalBridge.getBlockHandler(level, targetPos, facing.getOpposite());
    }

    @Nullable
    public BlockPos getChemicalTargetPos() {
        if (level == null) {
            return null;
        }
        Direction facing = getBlockState().getValue(StorageBusBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing);
        if (!level.isLoaded(targetPos)) {
            return null;
        }
        return getChemicalHandler() != null ? targetPos : null;
    }

    @Nullable
    public BlockPos getFacingTargetPos() {
        if (level == null) {
            return null;
        }
        Direction facing = getBlockState().getValue(StorageBusBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing);
        return level.isLoaded(targetPos) ? targetPos : null;
    }

    public Direction getTargetInputSide() {
        return getBlockState().getValue(StorageBusBlock.FACING).getOpposite();
    }

    @Nullable
    public EnergyHandler getEnergyHandler() {
        if (level == null || level.isClientSide()) {
            return null;
        }
        BlockPos targetPos = getFacingTargetPos();
        if (targetPos == null) {
            return null;
        }
        BlockEntity targetEntity = level.getBlockEntity(targetPos);
        if (targetEntity instanceof ControllerBlockEntity) {
            return null;
        }
        if (targetEntity instanceof NetworkGatewayBlockEntity gateway && gateway.getNetwork() == this.network) {
            return null;
        }
        Direction side = getTargetInputSide();
        EnergyHandler handler = level.getCapability(Capabilities.Energy.BLOCK, targetPos, side);
        if (handler == null) {
            handler = level.getCapability(Capabilities.Energy.BLOCK, targetPos, null);
        }
        return handler;
    }

    @Nullable
    @Override
    public BlockPos getCanonicalTargetPos() {
        BlockPos pos = getTargetInventoryPos();
        if (pos == null || level == null) {
            return null;
        }

        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof net.minecraft.world.level.block.ChestBlock) {
            if (state.hasProperty(net.minecraft.world.level.block.ChestBlock.TYPE)) {
                net.minecraft.world.level.block.state.properties.ChestType type =
                        state.getValue(net.minecraft.world.level.block.ChestBlock.TYPE);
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
        output.putInt("FilterMode", filterMode);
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
        this.filterMode = input.getIntOr("FilterMode", 0);
        for (int i = 0; i < filterInventory.getSlots(); i++) {
            ItemStack stack = input.read("Filter_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            filterInventory.setStackInSlot(i, stack);
        }
    }
}
