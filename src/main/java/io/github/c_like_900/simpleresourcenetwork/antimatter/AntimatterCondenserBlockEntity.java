package io.github.c_like_900.simpleresourcenetwork.antimatter;

import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.NetworkDevelopment;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Fixed-size, server-owned destruction buffer with exact credit conservation. */
public final class AntimatterCondenserBlockEntity extends BlockEntity implements MenuProvider, INetworkNode {
    public static final int INPUT_COUNT = AntimatterCondenserData.INPUT_COUNT;
    public static final int OUTPUT_SLOT = INPUT_COUNT;
    public static final int INVENTORY_SIZE = INPUT_COUNT + 1;
    private List<ItemStack> inputs = emptyInputs();
    private ItemStack output = ItemStack.EMPTY;
    private long progress;
    private long required = AntimatterConfig.requiredItems();
    private boolean paused;
    private @Nullable ResourceNetwork network;
    private final Container inventory = new MachineInventory();
    private final ResourceHandler<ItemResource> handler = new MachineHandler(null);
    private final ResourceHandler<ItemResource> topHandler = new MachineHandler(Direction.UP);
    private final ResourceHandler<ItemResource> bottomHandler = new MachineHandler(Direction.DOWN);
    private final SnapshotJournal<AntimatterCondenserData> journal =
            new SnapshotJournal<>() {
                @Override
                protected AntimatterCondenserData createSnapshot() {
                    return getCondenserData();
                }

                @Override
                protected void revertToSnapshot(AntimatterCondenserData snapshot) {
                    applyData(snapshot);
                }

                @Override
                protected void onRootCommit(AntimatterCondenserData previous) {
                    changedAndSync();
                }
            };

    public AntimatterCondenserBlockEntity(BlockPos pos, BlockState state) {
        super(AntimatterFeature.BLOCK_ENTITY.get(), pos, state);
    }

    private static List<ItemStack> emptyInputs() {
        return new ArrayList<>(List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY));
    }

    public Container getInventory() {
        return inventory;
    }

    public ResourceHandler<ItemResource> getItemHandler(@Nullable Direction side) {
        return side == Direction.UP ? topHandler : side == Direction.DOWN ? bottomHandler : handler;
    }

    public long getProgress() {
        return progress;
    }

    public long getRequired() {
        return required;
    }

    public boolean isPaused() {
        return paused;
    }

    public boolean hasOutputSpace() {
        return output.isEmpty()
                || (ItemStack.isSameItemSameComponents(output, AntimatterFeature.ANTIMATTER.get().getDefaultInstance())
                        && output.getCount() < Math.min(64, output.getMaxStackSize()));
    }

    public void togglePaused() {
        if (onServerThread() && Transaction.getLifecycle() == Transaction.Lifecycle.NONE) {
            paused = !paused;
            changedAndSync();
        }
    }

    @Override
    public @Nullable ResourceNetwork getNetwork() {
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) {
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
    }

    public int getItemsPerTick() {
        return (int)
                Math.min(
                        32767,
                        (long) AntimatterConfig.itemsPerTick()
                                * NetworkDevelopment.effect(network, DevelopmentAttribute.CONDENSER_SPEED));
    }

    public int getCreditPerItem() {
        return NetworkDevelopment.effect(network, DevelopmentAttribute.CONDENSER_YIELD);
    }

    private boolean passFinishedAntimatter() {
        boolean moved = false;
        for (ItemStack stack : inputs) {
            if (!AntimatterCondenserData.isAntimatter(stack)
                    || (!output.isEmpty() && !ItemStack.isSameItemSameComponents(stack, output))) {
                continue;
            }
            int room = Math.min(64, stack.getMaxStackSize()) - output.getCount();
            int amount = Math.min(room, stack.getCount());
            if (amount <= 0) {
                continue;
            }
            if (output.isEmpty()) {
                output = stack.copyWithCount(amount);
            } else {
                output.grow(amount);
            }
            stack.shrink(amount);
            moved = true;
        }
        return moved;
    }

    public void serverTick() {
        if (!onServerThread() || paused || Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            return;
        }
        boolean passed = passFinishedAntimatter();
        if (passed) {
            setChanged();
        }
        if (!hasOutputSpace()) {
            return;
        }
        int outputRoom = output.isEmpty() ? 64 : Math.min(64, output.getMaxStackSize()) - output.getCount();
        // Never destroy input that cannot be represented by an output item or the saved remainder.
        long creditRoom = outputRoom * required - progress;
        int credit = getCreditPerItem();
        // Process only enough whole inputs for the available output. A fractional upgrade remainder is retained.
        long neededInputs = (creditRoom + credit - 1) / credit;
        long representableInputs = (creditRoom + required - 1) / credit;
        int budget = (int) Math.min(getItemsPerTick(), Math.min(neededInputs, representableInputs));
        int consumed = 0;
        for (int slot = 0; slot < INPUT_COUNT && budget > 0; slot++) {
            ItemStack stack = inputs.get(slot);
            if (AntimatterCondenserData.isAntimatter(stack)) {
                continue;
            }
            int amount = Math.min(budget, stack.getCount());
            if (amount == 0) {
                continue;
            }
            stack.shrink(amount);
            progress += (long) amount * credit;
            budget -= amount;
            consumed += amount;
        }
        if (consumed == 0) {
            return;
        }
        int produced = (int) (progress / required);
        progress %= required;
        if (produced > 0) {
            if (output.isEmpty()) {
                output = new ItemStack(AntimatterFeature.ANTIMATTER.get(), produced);
            } else {
                output.grow(produced);
            }
        }
        setChanged();
    }

    private boolean onServerThread() {
        return level != null
                && !level.isClientSide()
                && level.getServer() != null
                && level.getServer().isSameThread()
                && !isRemoved()
                && level.getBlockEntity(worldPosition) == this;
    }

    private void changedAndSync() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public AntimatterCondenserData getCondenserData() {
        return new AntimatterCondenserData(inputs, output, progress, required, paused);
    }

    public void restoreData(AntimatterCondenserData data) {
        if (onServerThread() && Transaction.getLifecycle() == Transaction.Lifecycle.NONE) {
            applyData(data);
            changedAndSync();
        }
    }

    private void applyData(AntimatterCondenserData data) {
        inputs = new ArrayList<>(data.inputs());
        output = data.output();
        progress = data.progress();
        required = data.required();
        paused = data.paused();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.simple_resource_network.antimatter_condenser");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new AntimatterCondenserMenu(id, playerInventory, this);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("AntimatterCondenser", AntimatterCondenserData.CODEC, getCondenserData());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        applyData(
                input.read("AntimatterCondenser", AntimatterCondenserData.CODEC)
                        .orElseGet(() -> AntimatterCondenserData.empty(AntimatterConfig.requiredItems())));
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        components.set(AntimatterFeature.DATA.get(), getCondenserData());
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        AntimatterCondenserData data = components.get(AntimatterFeature.DATA.get());
        if (data != null) {
            applyData(data);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private final class MachineInventory implements Container {
        @Override
        public int getContainerSize() {
            return INVENTORY_SIZE;
        }

        @Override
        public boolean isEmpty() {
            return inputs.stream().allMatch(ItemStack::isEmpty) && output.isEmpty();
        }

        @Override
        public ItemStack getItem(int slot) {
            return slot >= 0 && slot < INPUT_COUNT ? inputs.get(slot) : slot == OUTPUT_SLOT ? output : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack result = getItem(slot).split(Math.max(0, amount));
            if (!result.isEmpty()) {
                setChanged();
            }
            return result;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack result = getItem(slot);
            if (slot >= 0 && slot < INPUT_COUNT) {
                inputs.set(slot, ItemStack.EMPTY);
            } else if (slot == OUTPUT_SLOT) {
                output = ItemStack.EMPTY;
            }
            return result;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (slot >= 0 && slot < INPUT_COUNT) {
                inputs.set(slot, stack);
            } else if (slot == OUTPUT_SLOT) {
                output = stack;
            }
            setChanged();
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return slot >= 0 && slot < INPUT_COUNT && !stack.isEmpty();
        }

        @Override
        public void setChanged() {
            changedAndSync();
        }

        @Override
        public boolean stillValid(Player player) {
            return !isRemoved()
                    && level != null
                    && level.getBlockEntity(worldPosition) == AntimatterCondenserBlockEntity.this
                    && player.distanceToSqr(
                                    worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5)
                            <= 64;
        }

        @Override
        public void clearContent() {
            inputs = emptyInputs();
            output = ItemStack.EMPTY;
            setChanged();
        }
    }

    private final class MachineHandler implements ResourceHandler<ItemResource> {
        private final @Nullable Direction side;

        private MachineHandler(@Nullable Direction side) {
            this.side = side;
        }

        @Override
        public int size() {
            return INVENTORY_SIZE;
        }

        @Override
        public ItemResource getResource(int slot) {
            return ItemResource.of(inventory.getItem(slot));
        }

        @Override
        public long getAmountAsLong(int slot) {
            return inventory.getItem(slot).getCount();
        }

        @Override
        public long getCapacityAsLong(int slot, ItemResource resource) {
            if (slot < 0 || slot >= INVENTORY_SIZE) {
                return 0;
            }
            return resource == null || resource.isEmpty() ? 64 : Math.min(64, resource.toStack().getMaxStackSize());
        }

        @Override
        public boolean isValid(int slot, ItemResource resource) {
            return slot >= 0 && slot < INPUT_COUNT && side != Direction.DOWN && resource != null && !resource.isEmpty();
        }

        @Override
        public int insert(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            if (!onServerThread() || amount <= 0 || !isValid(slot, resource)) {
                return 0;
            }
            ItemStack present = inputs.get(slot);
            if (!present.isEmpty() && !resource.matches(present)) {
                return 0;
            }
            int accepted = Math.min(amount, (int) getCapacityAsLong(slot, resource) - present.getCount());
            if (accepted > 0) {
                journal.updateSnapshots(transaction);
                if (present.isEmpty()) {
                    inputs.set(slot, resource.toStack(accepted));
                } else {
                    present.grow(accepted);
                }
            }
            return Math.max(0, accepted);
        }

        @Override
        public int extract(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            if (!onServerThread()
                    || amount <= 0
                    || slot < 0
                    || slot >= INVENTORY_SIZE
                    || (side == Direction.UP && slot == OUTPUT_SLOT)
                    || (side == Direction.DOWN && slot != OUTPUT_SLOT)) {
                return 0;
            }
            ItemStack present = inventory.getItem(slot);
            if (present.isEmpty() || resource == null || !resource.matches(present)) {
                return 0;
            }
            int extracted = Math.min(amount, present.getCount());
            journal.updateSnapshots(transaction);
            present.shrink(extracted);
            return extracted;
        }
    }
}
