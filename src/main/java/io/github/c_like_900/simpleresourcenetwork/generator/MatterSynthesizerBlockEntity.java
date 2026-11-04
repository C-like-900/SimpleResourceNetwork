package io.github.c_like_900.simpleresourcenetwork.generator;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.AtomicResourcePayment;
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
import net.minecraft.server.level.ServerPlayer;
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
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/** Permanent resource investment and a finite output buffer; deliberately never an IStorageNode. */
public final class MatterSynthesizerBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    public static final int INPUT_SLOT = 0;
    public static final int OUTPUT_SLOT = 1;
    public static final int ENERGY_CAPACITY = MatterSynthesizerData.ENERGY_CAPACITY;
    private static final int INVENTORY_SIZE = 2;
    private static final int OUTPUT_PUSH_INTERVAL = 10;
    private static final int CLIENT_SYNC_INTERVAL = 20;

    private ItemStack sample = ItemStack.EMPTY;
    private ItemStack input = ItemStack.EMPTY;
    private ItemStack output = ItemStack.EMPTY;
    private long contributed;
    private long required;
    private boolean unlocked;
    private boolean paused;
    private int progressTicks;
    private int tickCount;
    private GeneratorStatus lastSyncedStatus;
    private boolean lastSyncedNetwork;
    private GeneratorStatus displayStatus = GeneratorStatus.NO_SAMPLE;
    private boolean displayNetwork;
    private int displayCycleTicks = GeneratorConfig.DEFAULT_CYCLE_TICKS;
    private int displayEnergyPerItem = GeneratorConfig.DEFAULT_ENERGY_PER_ITEM;
    private @Nullable ResourceNetwork network;
    private final GeneratorEnergyStorage energy = new GeneratorEnergyStorage();

    private final SnapshotJournal<MatterSynthesizerData> journal =
            new SnapshotJournal<>() {
                @Override
                protected MatterSynthesizerData createSnapshot() {
                    return getSynthesizerData();
                }

                @Override
                protected void revertToSnapshot(MatterSynthesizerData snapshot) {
                    // FE has its own journal. Restoring it here would overlap journals when an
                    // external transaction touches both capabilities, making rollback order matter.
                    applyMachineData(snapshot);
                }

                @Override
                protected void onRootCommit(MatterSynthesizerData previous) {
                    changedAndSync();
                }
            };
    private final Container inventory = new MachineInventory();
    private final ResourceHandler<ItemResource> itemHandler = new MachineItemHandler(null);
    private final ResourceHandler<ItemResource> topHandler = new MachineItemHandler(Direction.UP);
    private final ResourceHandler<ItemResource> bottomHandler = new MachineItemHandler(Direction.DOWN);

    public MatterSynthesizerBlockEntity(BlockPos pos, BlockState state) {
        super(GeneratorFeature.BLOCK_ENTITY.get(), pos, state);
    }

    public ItemStack getSample() {
        return sample.copy();
    }

    public long getContributed() {
        return contributed;
    }

    public long getRequired() {
        return required;
    }

    public boolean isUnlocked() {
        return unlocked;
    }

    public boolean isPaused() {
        return paused;
    }

    public int getEnergy() {
        return energy.getAmountAsInt();
    }

    public int getEnergyCapacity() {
        return ENERGY_CAPACITY;
    }

    public int getProgressTicks() {
        return progressTicks;
    }

    public int getCycleTicks() {
        if (level != null && level.isClientSide()) {
            return displayCycleTicks;
        }
        return Math.max(
                1,
                (int)
                        ((long) GeneratorConfig.cycleTicks()
                                * NetworkDevelopment.effect(network, DevelopmentAttribute.SYNTHESIS_SPEED)
                                / 100));
    }

    public int getEnergyPerItem() {
        if (level != null && level.isClientSide()) {
            return displayEnergyPerItem;
        }
        return Math.max(
                1,
                (int)
                        ((long) GeneratorConfig.energyPerItem()
                                * (100 - NetworkDevelopment.effect(network, DevelopmentAttribute.SYNTHESIS_EFFICIENCY))
                                / 100));
    }

    public boolean hasActiveNetwork() {
        if (level != null && level.isClientSide()) {
            return displayNetwork;
        }
        return network != null && network.isActive() && network.getController() != null;
    }

    public boolean isRunning() {
        return getStatus() == GeneratorStatus.READY;
    }

    public GeneratorStatus getStatus() {
        if (level != null && level.isClientSide()) {
            return displayStatus;
        }
        if (sample.isEmpty()) {
            return GeneratorStatus.NO_SAMPLE;
        }
        if (paused) {
            return GeneratorStatus.PAUSED;
        }
        if (!unlocked) {
            return GeneratorStatus.COLLECTING;
        }
        if (!hasOutputSpace()) {
            return GeneratorStatus.OUTPUT_FULL;
        }
        return hasEnergyForItem() ? GeneratorStatus.READY : GeneratorStatus.NO_ENERGY;
    }

    public Container getInventory() {
        return inventory;
    }

    public ResourceHandler<ItemResource> getItemHandler() {
        return itemHandler;
    }

    public ResourceHandler<ItemResource> getItemHandler(@Nullable Direction side) {
        return side == Direction.UP ? topHandler : side == Direction.DOWN ? bottomHandler : itemHandler;
    }

    public GeneratorEnergyStorage getEnergyStorage() {
        return energy;
    }

    /** Only accepts a server-owned cursor/held stack. This method never removes the sample item. */
    public boolean selectSample(ItemStack candidate) {
        if (!onServerThread() || contributed > 0 || unlocked) {
            return false;
        }
        if (candidate.isEmpty()) {
            sample = ItemStack.EMPTY;
            required = 0;
        } else {
            if (!MatterSynthesizerData.isOrdinarySample(candidate)) {
                return false;
            }
            ItemStack selected = candidate.copyWithCount(1);
            // Re-clicking a selection must not recalculate a threshold after a config reload.
            if (ItemStack.isSameItemSameComponents(sample, selected)) {
                return true;
            }
            sample = selected;
            required = GeneratorConfig.threshold(selected);
        }
        progressTicks = 0;
        changedAndSync();
        return true;
    }

    public void togglePaused() {
        if (onServerThread()) {
            paused = !paused;
            changedAndSync();
        }
    }

    /** The normal contribution button may finish research for its creative server-side owner. */
    boolean completeCreativeTraining(ServerPlayer player) {
        if (!onServerThread()
                || !player.isCreative()
                || !(player.containerMenu instanceof MatterSynthesizerMenu menu)
                || menu.getBlockEntity() != this
                || !menu.stillValid(player)
                || sample.isEmpty()
                || unlocked
                || required <= contributed
                || Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            return false;
        }
        // Preserve real input remainders, output, FE and the selected pause state. Only research is bypassed.
        credit(required - contributed);
        changedAndSync();
        return true;
    }

    /** A button action, never a tick scan. Extraction and permanent credit share the same transaction. */
    public long donateFromNetwork() {
        if (!onServerThread()
                || sample.isEmpty()
                || unlocked
                || paused
                || !hasActiveNetwork()
                || Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            return 0;
        }
        List<AtomicResourcePayment.Source<ItemResource>> sources;
        try {
            sources = network.getContributionSources();
        } catch (RuntimeException unavailableHandler) {
            return 0;
        }
        long accepted = 0;
        ItemResource target = ItemResource.of(sample);
        Set<ResourceHandler<ItemResource>> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        try (Transaction transaction = Transaction.openRoot()) {
            try {
                for (AtomicResourcePayment.Source<ItemResource> source : sources) {
                    ResourceHandler<ItemResource> handler = source.handler();
                    if (!source.permitsExtraction().test(target) || !seen.add(handler)) {
                        continue;
                    }
                    for (int slot = 0, size = handler.size();
                            slot < size && contributed + accepted < required;
                            slot++) {
                        ItemResource resource = handler.getResource(slot);
                        if (!target.equals(resource)) {
                            continue;
                        }
                        long missing = required - contributed - accepted;
                        int requested = (int) Math.min(Integer.MAX_VALUE, missing);
                        int extracted = handler.extract(slot, target, requested, transaction);
                        if (extracted < 0 || extracted > requested) {
                            return 0;
                        }
                        accepted += extracted;
                    }
                    if (contributed + accepted >= required) {
                        break;
                    }
                }
                if (accepted == 0) {
                    return 0;
                }
                journal.updateSnapshots(transaction);
                credit(accepted);
            } catch (RuntimeException unavailableHandler) {
                return 0;
            }
            // A broken commit callback is an integration error, not a failed/refundable donation.
            transaction.commit();
        }
        return accepted;
    }

    public void serverTick() {
        if (!onServerThread()) {
            return;
        }
        tickCount++;
        if (tickCount % OUTPUT_PUSH_INTERVAL == 0) {
            pushOutput();
        }
        if (!paused) {
            consumeInput();
            if (unlocked && hasOutputSpace() && hasEnergyForItem()) {
                progressTicks = Math.min(getCycleTicks(), progressTicks + 1);
                setChanged();
                if (progressTicks >= getCycleTicks()) {
                    produceItem();
                }
            }
        }
        GeneratorStatus status = getStatus();
        boolean activeNetwork = hasActiveNetwork();
        boolean lit = status == GeneratorStatus.READY;
        if (getBlockState().getValue(MatterSynthesizerBlock.LIT) != lit) {
            level.setBlock(worldPosition, getBlockState().setValue(MatterSynthesizerBlock.LIT, lit), Block.UPDATE_ALL);
        }
        if (status != lastSyncedStatus || activeNetwork != lastSyncedNetwork || tickCount % CLIENT_SYNC_INTERVAL == 0) {
            syncToClient();
        }
    }

    private void consumeInput() {
        if (sample.isEmpty() || unlocked || input.isEmpty() || !ItemStack.isSameItemSameComponents(sample, input)) {
            return;
        }
        int amount = (int) Math.min(input.getCount(), required - contributed);
        if (amount > 0) {
            input.shrink(amount);
            credit(amount);
            changedAndSync();
        }
    }

    private void credit(long amount) {
        if (amount <= 0 || amount > required - contributed) {
            throw new IllegalArgumentException("Contribution exceeds the saved threshold");
        }
        contributed += amount;
        unlocked = contributed == required;
    }

    private boolean hasOutputSpace() {
        return !sample.isEmpty()
                && (output.isEmpty()
                        || (ItemStack.isSameItemSameComponents(sample, output)
                                && output.getCount() < Math.min(64, output.getMaxStackSize())));
    }

    private int availableNetworkEnergy() {
        ControllerBlockEntity controller = hasActiveNetwork() ? network.getController() : null;
        return GeneratorConfig.allowNetworkEnergy() && controller != null
                ? controller.getEnergyStorage().getEnergyStored()
                : 0;
    }

    private boolean hasEnergyForItem() {
        return (long) getEnergy() + availableNetworkEnergy() >= getEnergyPerItem();
    }

    private void produceItem() {
        if (!hasOutputSpace()) {
            return;
        }
        int unitCost = getEnergyPerItem();
        int room = Math.min(64, sample.getMaxStackSize()) - output.getCount();
        int energyBudget = (int) Math.min(Integer.MAX_VALUE, (long) getEnergy() + availableNetworkEnergy());
        int amount =
                Math.min(
                        room,
                        Math.min(
                                NetworkDevelopment.effect(network, DevelopmentAttribute.SYNTHESIS_BATCH),
                                energyBudget / unitCost));
        if (amount <= 0) {
            return;
        }
        int cost = amount * unitCost;
        try (Transaction transaction = Transaction.openRoot()) {
            journal.updateSnapshots(transaction);
            int local = energy.consume(Math.min(cost, getEnergy()), transaction);
            int missing = cost - local;
            if (missing > 0) {
                ControllerBlockEntity controller = hasActiveNetwork() ? network.getController() : null;
                if (!GeneratorConfig.allowNetworkEnergy()
                        || controller == null
                        || controller.getEnergyStorage().extract(missing, transaction) != missing) {
                    return;
                }
            }
            if (output.isEmpty()) {
                output = sample.copyWithCount(amount);
            } else {
                output.grow(amount);
            }
            progressTicks = 0;
            transaction.commit();
        }
    }

    private void pushOutput() {
        if (output.isEmpty() || !hasActiveNetwork()) {
            return;
        }
        try (Transaction transaction = Transaction.openRoot()) {
            try {
                journal.updateSnapshots(transaction);
                ItemStack remaining = network.insertItem(output.copy(), transaction);
                if (remaining.getCount() == output.getCount()) {
                    return;
                }
                output = remaining;
            } catch (RuntimeException unavailableHandler) {
                return;
            }
            transaction.commit();
        }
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
        syncToClient();
    }

    private void syncToClient() {
        if (level != null && !level.isClientSide()) {
            lastSyncedStatus = getStatus();
            lastSyncedNetwork = hasActiveNetwork();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public MatterSynthesizerData getSynthesizerData() {
        return new MatterSynthesizerData(
                sample, contributed, required, unlocked, paused, getEnergy(), progressTicks, input, output);
    }

    public void restoreData(MatterSynthesizerData data) {
        if (onServerThread()) {
            applyData(data);
            changedAndSync();
        }
    }

    private void applyData(MatterSynthesizerData data) {
        applyMachineData(data);
        energy.restore(data.energy());
    }

    private void applyMachineData(MatterSynthesizerData data) {
        sample = data.sample();
        contributed = data.contributed();
        required = data.required();
        unlocked = data.unlocked();
        paused = data.paused();
        progressTicks = data.progressTicks();
        input = data.input();
        output = data.output();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) {
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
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
    public Component getDisplayName() {
        return Component.translatable("block.simple_resource_network.matter_synthesizer");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new MatterSynthesizerMenu(id, playerInventory, this);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("MatterSynthesizer", MatterSynthesizerData.CODEC, getSynthesizerData());
        output.putInt("DisplayStatus", getStatus().ordinal());
        output.putBoolean("DisplayNetwork", hasActiveNetwork());
        output.putInt("DisplayCycle", getCycleTicks());
        output.putInt("DisplayEnergyCost", getEnergyPerItem());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        applyData(input.read("MatterSynthesizer", MatterSynthesizerData.CODEC).orElse(MatterSynthesizerData.EMPTY));
        displayStatus = GeneratorStatus.fromId(input.getIntOr("DisplayStatus", GeneratorStatus.NO_SAMPLE.ordinal()));
        displayNetwork = input.getBooleanOr("DisplayNetwork", false);
        displayCycleTicks =
                Math.clamp(
                        input.getIntOr("DisplayCycle", GeneratorConfig.DEFAULT_CYCLE_TICKS),
                        1,
                        GeneratorConfig.MAX_CYCLE_TICKS);
        displayEnergyPerItem =
                Math.clamp(
                        input.getIntOr("DisplayEnergyCost", GeneratorConfig.DEFAULT_ENERGY_PER_ITEM),
                        1,
                        ENERGY_CAPACITY);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        components.set(GeneratorFeature.DATA.get(), getSynthesizerData());
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        MatterSynthesizerData data = components.get(GeneratorFeature.DATA.get());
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

    /** Exposed FE capability accepts energy only; generator consumption stays inside its output transaction. */
    public final class GeneratorEnergyStorage extends SimpleEnergyHandler {
        private GeneratorEnergyStorage() {
            super(ENERGY_CAPACITY, ENERGY_CAPACITY, ENERGY_CAPACITY);
        }

        @Override
        public int extract(int amount, TransactionContext transaction) {
            return 0;
        }

        private int consume(int amount, TransactionContext transaction) {
            return super.extract(amount, transaction);
        }

        private void restore(int amount) {
            this.energy = amount;
        }

        @Override
        protected void onEnergyChanged(int previousAmount) {
            MatterSynthesizerBlockEntity.this.setChanged();
        }
    }

    private final class MachineInventory implements Container {
        @Override
        public int getContainerSize() {
            return INVENTORY_SIZE;
        }

        @Override
        public boolean isEmpty() {
            return input.isEmpty() && output.isEmpty();
        }

        @Override
        public ItemStack getItem(int slot) {
            return slot == INPUT_SLOT ? input : slot == OUTPUT_SLOT ? output : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            if (amount <= 0) {
                return ItemStack.EMPTY;
            }
            ItemStack removed = getItem(slot).split(amount);
            if (!removed.isEmpty()) {
                setChanged();
            }
            return removed;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack stack = getItem(slot);
            if (slot == INPUT_SLOT) {
                input = ItemStack.EMPTY;
            } else if (slot == OUTPUT_SLOT) {
                output = ItemStack.EMPTY;
            }
            return stack;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (slot == INPUT_SLOT) {
                input = stack;
            } else if (slot == OUTPUT_SLOT) {
                output = stack;
            }
            setChanged();
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return slot == INPUT_SLOT
                    && !unlocked
                    && !sample.isEmpty()
                    && ItemStack.isSameItemSameComponents(sample, stack);
        }

        @Override
        public void setChanged() {
            changedAndSync();
        }

        @Override
        public boolean stillValid(Player player) {
            return !isRemoved()
                    && level != null
                    && level.getBlockEntity(worldPosition) == MatterSynthesizerBlockEntity.this
                    && player.distanceToSqr(
                                    worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5)
                            <= 64;
        }

        @Override
        public void clearContent() {
            input = ItemStack.EMPTY;
            output = ItemStack.EMPTY;
            setChanged();
        }
    }

    private final class MachineItemHandler implements ResourceHandler<ItemResource> {
        private final @Nullable Direction side;

        private MachineItemHandler(@Nullable Direction side) {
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
            return resource == null || resource.isEmpty() ? 64 : Math.min(64, resource.toStack().getMaxStackSize());
        }

        @Override
        public boolean isValid(int slot, ItemResource resource) {
            return resource != null
                    && !resource.isEmpty()
                    && slot == INPUT_SLOT
                    && side != Direction.DOWN
                    && inventory.canPlaceItem(slot, resource.toStack());
        }

        @Override
        public int insert(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            if (amount <= 0 || !isValid(slot, resource)) {
                return 0;
            }
            ItemStack present = inventory.getItem(slot);
            if (!present.isEmpty() && !resource.matches(present)) {
                return 0;
            }
            int accepted = Math.min(amount, (int) getCapacityAsLong(slot, resource) - present.getCount());
            if (accepted > 0) {
                journal.updateSnapshots(transaction);
                if (input.isEmpty()) {
                    input = resource.toStack(accepted);
                } else {
                    input.grow(accepted);
                }
            }
            return Math.max(0, accepted);
        }

        @Override
        public int extract(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            if (amount <= 0
                    || (slot != INPUT_SLOT && slot != OUTPUT_SLOT)
                    || (side == Direction.UP && slot == OUTPUT_SLOT)
                    || (side == Direction.DOWN && slot == INPUT_SLOT)) {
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
