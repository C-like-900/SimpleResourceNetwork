package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.block.ExportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.menu.ExportBusMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import org.jetbrains.annotations.Nullable;

/**
 * Export Bus: pushes filtered items from the network into attached container.
 * Speed and stack size scale with network Controller upgrades.
 */
public class ExportBusBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private final ItemStackHandler filterInventory = new ItemStackHandler(9) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private ResourceNetwork network;
    private int tickCount = 0;

    public ExportBusBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.EXPORT_BUS.get(), pos, state);
    }

    public ItemStackHandler getFilterInventory() {
        return filterInventory;
    }

    public void serverTick() {
        if (level == null || level.isClientSide()) return;
        if (getNetwork() == null || !getNetwork().isActive()) return;

        ControllerBlockEntity controller = network.getController();
        int interval = controller != null ? controller.getTransferInterval() : 20;
        int stackLimit = controller != null ? controller.getTransferStackSize() : 4;

        tickCount++;
        if (tickCount % interval != 0) return;

        Direction facing = getBlockState().getValue(ExportBusBlock.FACING);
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
        if (handler == null) return;

        for (int i = 0; i < filterInventory.getSlots(); i++) {
            ItemStack filter = filterInventory.getStackInSlot(i);
            if (filter.isEmpty()) continue;

            ItemStack simulatedExtract = network.extractItem(filter, stackLimit, true);
            if (simulatedExtract.isEmpty()) continue;

            ItemStack remainder = ItemUtil.insertItemReturnRemaining(handler, simulatedExtract, true, null);
            int accepted = simulatedExtract.getCount() - remainder.getCount();
            if (accepted > 0) {
                ItemStack actualExtract = network.extractItem(filter, accepted, false);
                if (!actualExtract.isEmpty()) {
                    ItemUtil.insertItemReturnRemaining(handler, actualExtract, false, null);
                    break;
                }
            }
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.export_bus");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ExportBusMenu(containerId, playerInventory, this);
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
        for (int i = 0; i < filterInventory.getSlots(); i++) {
            ItemStack stack = input.read("Filter_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            filterInventory.setStackInSlot(i, stack);
        }
    }
}
