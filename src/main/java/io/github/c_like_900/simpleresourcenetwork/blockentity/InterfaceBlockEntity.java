package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.IChemicalStorageHandler;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.menu.InterfaceMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jetbrains.annotations.Nullable;

/**
 * Network Interface Block Entity: Maintains filtered items in its local buffer pulled from the network. External pipes
 * and machines can extract from or push into the buffer. Unwanted items or excess pushed into the buffer are
 * automatically imported into the network.
 */
public class InterfaceBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private static final int BUFFER_SLOTS = 9;
    private static final int DEFAULT_TRANSFER_INTERVAL_TICKS = 5;
    private static final int DEFAULT_TRANSFER_BATCH = 4;

    private final SimpleContainer filterInventory =
            new SimpleContainer(BUFFER_SLOTS) {
                @Override
                public void setChanged() {
                    super.setChanged();
                    InterfaceBlockEntity.this.setChanged();
                }
            };

    private final SimpleContainer bufferInventory =
            new SimpleContainer(BUFFER_SLOTS) {
                @Override
                public void setChanged() {
                    super.setChanged();
                    InterfaceBlockEntity.this.setChanged();
                }
            };

    private ResourceNetwork network;
    private int tickCount = 0;

    private long pendingEnergyInsert;
    private final SnapshotJournal<Long> energyInsertJournal =
            new SnapshotJournal<>() {
                @Override
                protected Long createSnapshot() {
                    return pendingEnergyInsert;
                }

                @Override
                protected void revertToSnapshot(Long snapshot) {
                    pendingEnergyInsert = snapshot;
                }

                @Override
                protected void onRootCommit(Long snapshot) {
                    long toInsert = pendingEnergyInsert;
                    pendingEnergyInsert = 0L;
                    if (toInsert > 0L && isNetworkOnline()) {
                        network.insertPool(NetworkPoolType.ENERGY, toInsert);
                    }
                }
            };

    private final ResourceHandler<FluidResource> fluidSink =
            new ResourceHandler<>() {
                @Override
                public int size() {
                    return isNetworkOnline() ? 1 : 0;
                }

                @Override
                public FluidResource getResource(int slot) {
                    return FluidResource.EMPTY;
                }

                @Override
                public long getAmountAsLong(int slot) {
                    return 0L;
                }

                @Override
                public long getCapacityAsLong(int slot, FluidResource resource) {
                    return isNetworkOnline() && slot == 0 ? Integer.MAX_VALUE : 0L;
                }

                @Override
                public boolean isValid(int slot, FluidResource resource) {
                    return isNetworkOnline() && slot == 0 && resource != null && !resource.isEmpty();
                }

                @Override
                public int insert(int slot, FluidResource resource, int amount, TransactionContext transaction) {
                    if (!isValid(slot, resource) || amount <= 0) {
                        return 0;
                    }
                    return network.insertFluid(resource, amount, transaction);
                }

                @Override
                public int extract(int slot, FluidResource resource, int amount, TransactionContext transaction) {
                    return 0;
                }
            };

    private final EnergyHandler energySink =
            new EnergyHandler() {
                @Override
                public long getAmountAsLong() {
                    return 0L;
                }

                @Override
                public long getCapacityAsLong() {
                    if (!isNetworkOnline()) {
                        return 0L;
                    }
                    ResourceNetwork.PoolSummary summary = network.getPoolSummary(NetworkPoolType.ENERGY);
                    return Math.max(0L, summary.capacity() - summary.stored() - pendingEnergyInsert);
                }

                @Override
                public int insert(int amount, TransactionContext transaction) {
                    if (!isNetworkOnline() || amount <= 0) {
                        return 0;
                    }
                    ResourceNetwork.PoolSummary summary = network.getPoolSummary(NetworkPoolType.ENERGY);
                    long free = Math.max(0L, summary.capacity() - summary.stored() - pendingEnergyInsert);
                    int accepted = (int) Math.min(amount, free);
                    if (accepted > 0) {
                        energyInsertJournal.updateSnapshots(transaction);
                        pendingEnergyInsert += accepted;
                    }
                    return accepted;
                }

                @Override
                public int extract(int amount, TransactionContext transaction) {
                    return 0;
                }
            };

    private final IChemicalStorageHandler chemicalSink =
            new IChemicalStorageHandler() {
                @Override
                public int size() {
                    return isNetworkOnline() ? 1 : 0;
                }

                @Override
                public ChemicalResource getResource(int slot) {
                    return ChemicalResource.EMPTY;
                }

                @Override
                public long getAmount(int slot) {
                    return 0L;
                }

                @Override
                public long getCapacity(int slot, ChemicalResource resource) {
                    return isNetworkOnline() && slot == 0 ? Integer.MAX_VALUE : 0L;
                }

                @Override
                public boolean isValid(int slot, ChemicalResource resource) {
                    return isNetworkOnline() && slot == 0 && resource != null && !resource.isEmpty();
                }

                @Override
                public long insert(int slot, ChemicalResource resource, long amount, boolean simulate) {
                    if (!isNetworkOnline() || slot != 0 || resource == null || resource.isEmpty() || amount <= 0L) {
                        return 0L;
                    }
                    return network.insertChemical(resource, amount, simulate);
                }

                @Override
                public long extract(int slot, ChemicalResource resource, long amount, boolean simulate) {
                    return 0L;
                }
            };

    public InterfaceBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.INTERFACE.get(), pos, state);
    }

    private boolean isNetworkOnline() {
        return level != null && !level.isClientSide() && !isRemoved() && network != null && network.isActive();
    }

    public ResourceHandler<FluidResource> getFluidHandler(@Nullable Direction side) {
        return fluidSink;
    }

    public EnergyHandler getEnergyHandler(@Nullable Direction side) {
        return energySink;
    }

    public IChemicalStorageHandler getChemicalHandler() {
        return chemicalSink;
    }

    public SimpleContainer getFilterInventory() {
        return filterInventory;
    }

    public SimpleContainer getBufferInventory() {
        return bufferInventory;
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

    public void serverTick() {
        if (level == null || level.isClientSide()) {
            return;
        }
        if (network == null || !network.isActive()) {
            return;
        }

        tickCount++;
        ControllerBlockEntity controller = network.getController();
        int interval = controller != null ? controller.getInterfaceInterval() : DEFAULT_TRANSFER_INTERVAL_TICKS;
        if (tickCount % interval != 0) {
            return;
        }
        int batchSize = controller != null ? controller.getInterfaceBatchSize() : DEFAULT_TRANSFER_BATCH;

        for (int i = 0; i < BUFFER_SLOTS; i++) {
            ItemStack filter = filterInventory.getItem(i);
            ItemStack buffer = bufferInventory.getItem(i);

            if (filter.isEmpty()) {
                // No filter configured: push any buffer items into network
                if (!buffer.isEmpty()) {
                    returnBufferItems(i, buffer.getCount(), batchSize);
                }
            } else {
                // Filter configured
                if (!buffer.isEmpty() && !ItemStack.isSameItemSameComponents(filter, buffer)) {
                    // Buffer has wrong item: push it into network
                    returnBufferItems(i, buffer.getCount(), batchSize);
                } else {
                    int currentCount = buffer.isEmpty() ? 0 : buffer.getCount();
                    int desiredCount = filter.getCount();

                    if (currentCount < desiredCount) {
                        int needed = Math.min(desiredCount - currentCount, batchSize);
                        ItemStack extracted = network.extractItem(filter, needed, false);
                        if (!extracted.isEmpty()) {
                            if (buffer.isEmpty()) {
                                bufferInventory.setItem(i, extracted);
                            } else {
                                buffer.grow(extracted.getCount());
                                bufferInventory.setItem(i, buffer);
                            }
                        }
                    } else if (currentCount > desiredCount) {
                        returnBufferItems(i, currentCount - desiredCount, batchSize);
                    }
                }
            }
        }
    }

    private void returnBufferItems(int slot, int requested, int batchSize) {
        ItemStack buffer = bufferInventory.getItem(slot);
        int toReturn = Math.min(requested, Math.min(buffer.getCount(), batchSize));
        if (toReturn <= 0) {
            return;
        }
        ItemStack remainder = network.insertItem(buffer.copyWithCount(toReturn), false);
        int returned = toReturn - remainder.getCount();
        if (returned > 0) {
            // Keep the untouched part of the stack and any rejected part of this batch in the buffer.
            buffer.shrink(returned);
            bufferInventory.setItem(slot, buffer);
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.simple_resource_network.interface");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new InterfaceMenu(containerId, playerInventory, this);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        for (int i = 0; i < filterInventory.getContainerSize(); i++) {
            ItemStack stack = filterInventory.getItem(i);
            if (!stack.isEmpty()) {
                output.store("Filter_" + i, ItemStack.CODEC, stack);
            }
        }
        for (int i = 0; i < bufferInventory.getContainerSize(); i++) {
            ItemStack stack = bufferInventory.getItem(i);
            if (!stack.isEmpty()) {
                output.store("Buffer_" + i, ItemStack.CODEC, stack);
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        for (int i = 0; i < filterInventory.getContainerSize(); i++) {
            ItemStack stack = input.read("Filter_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            filterInventory.setItem(i, stack);
        }
        for (int i = 0; i < bufferInventory.getContainerSize(); i++) {
            ItemStack stack = input.read("Buffer_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            bufferInventory.setItem(i, stack);
        }
    }
}
