package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.block.CraftingCableBlock;
import io.github.c_like_900.simpleresourcenetwork.block.PatternStorageBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.menu.CrafterMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * Pattern Provider (Поставщик шаблонов / Автокрафтер).
 * Holds 27 local crafting patterns; the controller unlocks 9, 18 or 27 active slots.
 * Features:
 * - Upfront ingredient reservation into memoryBuffer to eliminate parallel craft race conditions/deadlocks.
 * - Crafting Table recipes: pushes 3x3 items into an adjacent vanilla minecraft:crafter, pulses redstone.
 * - Processing recipes: pushes ingredients into external machines/furnaces.
 * - Craft completion verification: craft step is counted ONLY when the crafted item returns into this provider.
 * - Universal receiving: implements Container and exposes Capabilities.Item.BLOCK.
 */
public class CrafterBlockEntity extends BlockEntity implements INetworkNode, MenuProvider, Container {
    private ResourceNetwork network;

    private final ItemStackHandler patternInventory = new ItemStackHandler(27) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot >= 0 && slot < getActivePatternSlots() && stack.is(ModItems.CRAFTING_PATTERN.get());
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private final ItemStackHandler returnInventory = new ItemStackHandler(9) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private ItemStack lastSentInput = ItemStack.EMPTY;

    public record QueuedCraft(int jobId, PatternData pattern, int count, int totalCount) {
        public QueuedCraft(int jobId, PatternData pattern, int count) {
            this(jobId, pattern, count, count);
        }
    }
    private final Deque<QueuedCraft> jobQueue = new ArrayDeque<>();

    private int currentJobId = 0;
    private PatternData currentJob = null;
    private int remainingCount = 0;
    private int totalCount = 0;
    private int progress = 0;
    private int partialOutputCount = 0;

    // Upfront memory buffer: holds reserved ingredients for the current job
    private final List<ItemStack> memoryBuffer = new ArrayList<>();

    // Status flags
    private boolean itemsLoadedInCrafter = false;
    private boolean waitingForOutput = false;
    private boolean waitingForMachine = false;
    private boolean waitingForResources = false;
    private boolean jobReserved = false;

    // Redstone pulse emission
    private boolean emittingRedstone = false;
    private int redstonePulseTicks = 0;

    private final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> progress;
                case 1 -> getSpeedDelay();
                case 2 -> remainingCount;
                case 3 -> totalCount;
                case 4 -> getStatusCode();
                case 5 -> getActivePatternSlots();
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            switch (index) {
                case 0 -> progress = value;
                case 2 -> remainingCount = value;
                case 3 -> totalCount = value;
            }
        }

        @Override
        public int getCount() {
            return CrafterMenu.DATA_COUNT;
        }
    };

    public CrafterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CRAFTER.get(), pos, state);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.crafter");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new CrafterMenu(containerId, playerInventory, this, dataAccess);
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

    public ItemStackHandler getPatternInventory() {
        return patternInventory;
    }

    public int getActivePatternSlots() {
        ControllerBlockEntity controller = network != null ? network.getController() : null;
        return controller != null ? controller.getCraftingPatternSlots() : 9;
    }

    public ItemStackHandler getReturnInventory() {
        return returnInventory;
    }

    public List<ItemStack> getInputsForDisplay() {
        if (currentJob == null || !currentJob.isValid()) return List.of();
        Map<String, ItemStack> consolidated = new LinkedHashMap<>();
        for (ItemStack in : currentJob.inputs()) {
            if (in != null && !in.isEmpty()) {
                String key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(in.getItem()).toString();
                if (consolidated.containsKey(key)) {
                    consolidated.get(key).grow(in.getCount());
                } else {
                    consolidated.put(key, in.copy());
                }
            }
        }
        return new ArrayList<>(consolidated.values());
    }

    public ItemStack getExpectedOutput() {
        if (currentJob == null || !currentJob.isValid()) return ItemStack.EMPTY;
        return currentJob.output();
    }

    public int getSpeedDelay() {
        if (network != null && network.getController() != null) {
            return network.getController().getCraftingInterval();
        }
        return 40;
    }

    public int getTransferRate() {
        if (network != null && network.getController() != null) {
            return network.getController().getCraftingStackSize();
        }
        return 4;
    }

    public PatternData getCurrentJob() {
        return currentJob;
    }

    public int getRemainingCount() {
        return remainingCount;
    }

    public int getProgress() {
        return progress;
    }

    public boolean isBusy() {
        return currentJob != null && remainingCount > 0;
    }

    public boolean isWaitingForOutput() {
        return waitingForOutput;
    }

    public boolean isWaitingForMachine() {
        return waitingForMachine;
    }

    public boolean isWaitingForResources() {
        return waitingForResources;
    }

    public boolean isEmittingRedstone() {
        return emittingRedstone;
    }

    public int getStatusCode() {
        if (currentJob == null || !currentJob.isValid() || remainingCount <= 0) return 0;
        if (waitingForResources) return 2;
        if (waitingForMachine) return 3;
        if (waitingForOutput) return 4;
        return 1;
    }

    public record ReferencedPatternRecord(BlockPos sourcePos, ItemStack patternStack) {}

    private final Set<BlockPos> connectedPatternStorages = new HashSet<>();
    private boolean craftingCablesDirty = true;
    private int cableCheckCooldown = 0;

    public void invalidateCraftingCables() {
        this.craftingCablesDirty = true;
    }

    public Set<BlockPos> getConnectedPatternStorages() {
        if (level == null) return Collections.emptySet();
        if (craftingCablesDirty || connectedPatternStorages.isEmpty() || --cableCheckCooldown <= 0) {
            cableCheckCooldown = 40;
            craftingCablesDirty = false;
            rebuildConnectedPatternStorages();
        }
        return connectedPatternStorages;
    }

    private void rebuildConnectedPatternStorages() {
        connectedPatternStorages.clear();
        if (level == null) return;

        Queue<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();

        for (Direction dir : Direction.values()) {
            BlockPos neighborPos = worldPosition.relative(dir);
            BlockState state = level.getBlockState(neighborPos);
            if (state.getBlock() instanceof PatternStorageBlock) {
                connectedPatternStorages.add(neighborPos);
            } else if (state.getBlock() instanceof CraftingCableBlock) {
                queue.add(neighborPos);
                visited.add(neighborPos);
            }
        }

        int maxTraverse = 512;
        while (!queue.isEmpty() && visited.size() < maxTraverse) {
            BlockPos current = queue.poll();
            for (Direction dir : Direction.values()) {
                BlockPos next = current.relative(dir);
                if (visited.contains(next) || next.equals(worldPosition)) continue;

                BlockState state = level.getBlockState(next);
                if (state.getBlock() instanceof PatternStorageBlock) {
                    connectedPatternStorages.add(next);
                    visited.add(next);
                } else if (state.getBlock() instanceof CraftingCableBlock) {
                    visited.add(next);
                    queue.add(next);
                }
            }
        }
    }

    public List<ReferencedPatternRecord> getReferencedPatternRecords() {
        if (level == null) return Collections.emptyList();
        List<ReferencedPatternRecord> list = new ArrayList<>();
        for (BlockPos storagePos : getConnectedPatternStorages()) {
            if (level.isLoaded(storagePos) && level.getBlockEntity(storagePos) instanceof PatternStorageBlockEntity storage) {
                for (int i = 0; i < storage.getInventory().getSlots(); i++) {
                    ItemStack stack = storage.getInventory().getStackInSlot(i);
                    if (stack.is(ModItems.CRAFTING_PATTERN.get())) {
                        PatternData data = CraftingPatternItem.getPatternData(stack);
                        if (data.isValid()) {
                            list.add(new ReferencedPatternRecord(storagePos, stack.copy()));
                        }
                    }
                }
            }
        }
        return list;
    }

    public boolean hasConnectedMachineFor(PatternData pattern) {
        if (level == null || pattern == null) return false;
        Direction facing = getBlockState().getValue(CrafterBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing);
        if (!pattern.isProcessing()) {
            return getConnectedVanillaCrafter(targetPos, facing) != null;
        } else {
            BlockEntity be = level.getBlockEntity(targetPos);
            if (be instanceof AbstractFurnaceBlockEntity || (be instanceof Container && !(be instanceof net.minecraft.world.level.block.entity.CrafterBlockEntity))) {
                return true;
            }
            return level.getCapability(Capabilities.Item.BLOCK, targetPos, facing.getOpposite()) != null
                || level.getCapability(Capabilities.Item.BLOCK, targetPos, Direction.UP) != null;
        }
    }

    public List<PatternData> getReferencedPatterns() {
        List<PatternData> list = new ArrayList<>();
        if (network != null) {
            for (PatternStorageBlockEntity storage : network.getPatternStorages()) {
                if (storage != null && !storage.isRemoved()) {
                    for (PatternData p : storage.getValidPatterns()) {
                        if (!list.contains(p)) {
                            list.add(p);
                        }
                    }
                }
            }
        }
        for (ReferencedPatternRecord rec : getReferencedPatternRecords()) {
            PatternData data = CraftingPatternItem.getPatternData(rec.patternStack());
            if (data.isValid() && !list.contains(data)) {
                list.add(data);
            }
        }
        return list;
    }

    public List<PatternData> getAvailablePatterns() {
        List<PatternData> list = new ArrayList<>();
        // 1. Local patterns
        for (int i = 0; i < getActivePatternSlots(); i++) {
            ItemStack stack = patternInventory.getStackInSlot(i);
            if (stack.is(ModItems.CRAFTING_PATTERN.get())) {
                PatternData data = CraftingPatternItem.getPatternData(stack);
                if (data.isValid()) {
                    list.add(data);
                }
            }
        }
        // 2. Referenced patterns from connected Pattern Storages
        list.addAll(getReferencedPatterns());
        return list;
    }

    public boolean canCraft(PatternData pattern) {
        if (pattern == null || !pattern.isValid()) return false;
        if (!hasConnectedMachineFor(pattern)) return false;
        return hasAvailablePattern(pattern);
    }

    private boolean hasAvailablePattern(PatternData pattern) {
        for (PatternData available : getAvailablePatterns()) {
            if (available.isProcessing() == pattern.isProcessing()
                    && ItemStack.listMatches(available.inputs(), pattern.inputs())
                    && ItemStack.listMatches(available.outputs(), pattern.outputs())) return true;
        }
        return false;
    }

    public int getTotalCount() {
        return Math.max(totalCount, remainingCount);
    }

    public Deque<QueuedCraft> getJobQueue() {
        return jobQueue;
    }

    public int getCurrentJobId() {
        return currentJobId;
    }

    public boolean startCraft(int jobId, PatternData pattern, int count) {
        if (count <= 0 || pattern == null || !pattern.isValid()) return false;
        if (!hasAvailablePattern(pattern)) return false;
        if (isBusy()) {
            jobQueue.add(new QueuedCraft(jobId, pattern, count));
            setChanged();
            return true;
        }
        this.currentJobId = jobId;
        this.currentJob = pattern;
        this.remainingCount = count;
        this.totalCount = count;
        this.progress = getSpeedDelay();
        this.itemsLoadedInCrafter = false;
        this.waitingForOutput = false;
        this.waitingForMachine = false;
        this.waitingForResources = false;
        this.memoryBuffer.clear();
        this.partialOutputCount = 0;

        this.jobReserved = tryReserveUpfront();
        setChanged();
        return true;
    }

    public boolean startCraft(PatternData pattern, int count) {
        return startCraft(0, pattern, count);
    }

    public boolean canExecute(PatternData pattern, int count) {
        if (network == null || !network.isActive() || pattern == null || !pattern.isValid() || count <= 0) return false;
        if (!hasAvailablePattern(pattern)) return false;
        Map<String, ItemStack> sampleInputs = new LinkedHashMap<>();
        Map<String, Integer> neededCounts = new LinkedHashMap<>();
        for (ItemStack input : pattern.inputs()) {
            if (input != null && !input.isEmpty()) {
                String key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(input.getItem()).toString();
                sampleInputs.putIfAbsent(key, input.copyWithCount(1));
                neededCounts.put(key, neededCounts.getOrDefault(key, 0) + input.getCount() * count);
            }
        }
        for (Map.Entry<String, Integer> entry : neededCounts.entrySet()) {
            ItemStack sample = sampleInputs.get(entry.getKey());
            int reqCount = entry.getValue();
            ItemStack extracted = network.extractItem(sample, reqCount, true);
            if (extracted.getCount() < reqCount) {
                return false;
            }
        }
        return true;
    }

    public boolean canExecute(PatternData pattern) {
        return canExecute(pattern, 1);
    }

    /**
     * Reserves/buffers ingredients from the network for ongoing crafting.
     * Buffers up to 16 cycles (or remainingCount) at a time.
     * Returns true if memoryBuffer contains at least 1 cycle's worth of ingredients.
     */
    public boolean tryReserveUpfront() {
        if (currentJob == null || !currentJob.isValid() || remainingCount <= 0) return false;
        if (network == null || !network.isActive()) return false;
        if (!hasAvailablePattern(currentJob)) return false;

        // 1. If buffer already has enough for at least 1 cycle, we are ready!
        if (hasBufferedIngredientsForOneCycle()) {
            this.waitingForResources = false;
            return true;
        }

        // 2. Calculate needed inputs for 1 craft cycle
        Map<String, ItemStack> sampleInputs = new LinkedHashMap<>();
        Map<String, Integer> neededPerCycle = new LinkedHashMap<>();
        for (ItemStack input : currentJob.inputs()) {
            if (input != null && !input.isEmpty()) {
                String key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(input.getItem()).toString();
                sampleInputs.putIfAbsent(key, input.copyWithCount(1));
                neededPerCycle.put(key, neededPerCycle.getOrDefault(key, 0) + input.getCount());
            }
        }

        // 3. Verify if network can provide at least enough for 1 cycle (including what's already in buffer)
        for (Map.Entry<String, Integer> entry : neededPerCycle.entrySet()) {
            ItemStack sample = sampleInputs.get(entry.getKey());
            int neededForOne = entry.getValue();
            int inBuf = countInBufferedMemory(sample);
            int deficitForOne = Math.max(0, neededForOne - inBuf);
            if (deficitForOne > 0) {
                ItemStack sim = network.extractItem(sample, deficitForOne, true);
                if (sim.getCount() < deficitForOne) {
                    this.waitingForResources = true;
                    return false;
                }
            }
        }

        // 4. Network has enough for at least 1 cycle. Fetch a batch (up to 16 cycles or remainingCount)
        this.waitingForResources = false;
        int targetCycles = Math.min(remainingCount, 16);
        for (Map.Entry<String, Integer> entry : neededPerCycle.entrySet()) {
            ItemStack sample = sampleInputs.get(entry.getKey());
            int neededTarget = entry.getValue() * targetCycles;
            int inBuf = countInBufferedMemory(sample);
            int toExtract = Math.max(0, neededTarget - inBuf);

            while (toExtract > 0) {
                int batch = Math.min(toExtract, sample.getMaxStackSize());
                ItemStack extracted = network.extractItem(sample, batch, false);
                if (extracted.isEmpty()) break;
                memoryBuffer.add(extracted);
                if (currentJobId > 0 && network != null) {
                    network.recordResourceTakenForJob(currentJobId, extracted, extracted.getCount());
                }
                toExtract -= extracted.getCount();
            }
        }

        setChanged();

        // 5. Final check that buffer has at least 1 cycle
        if (!hasBufferedIngredientsForOneCycle()) {
            this.waitingForResources = true;
            return false;
        }

        this.waitingForResources = false;
        return true;
    }

    public void returnMemoryBufferToNetwork() {
        if (memoryBuffer.isEmpty()) return;
        for (ItemStack st : memoryBuffer) {
            if (st != null && !st.isEmpty()) {
                if (network != null && network.isActive()) {
                    ItemStack rem = network.insertItem(st, false);
                    if (!rem.isEmpty() && level != null) {
                        Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, rem);
                    }
                } else if (level != null) {
                    Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, st);
                }
            }
        }
        memoryBuffer.clear();
        setChanged();
    }

    private void clearItemsFromVanillaCrafter() {
        if (level == null || !itemsLoadedInCrafter) return;
        Direction facing = getBlockState().getValue(CrafterBlock.FACING);
        net.minecraft.world.level.block.entity.CrafterBlockEntity vanillaCrafter = getConnectedVanillaCrafter(worldPosition.relative(facing), facing);
        if (vanillaCrafter != null) {
            for (int i = 0; i < vanillaCrafter.getContainerSize(); i++) {
                ItemStack st = vanillaCrafter.getItem(i);
                if (!st.isEmpty()) {
                    if (network != null && network.isActive()) {
                        ItemStack rem = network.insertItem(st, false);
                        vanillaCrafter.setItem(i, rem);
                    }
                }
            }
            vanillaCrafter.setChanged();
        }
        itemsLoadedInCrafter = false;
    }

    private void advanceQueue() {
        clearItemsFromVanillaCrafter();
        returnMemoryBufferToNetwork();
        this.partialOutputCount = 0;
        if (!jobQueue.isEmpty()) {
            QueuedCraft chosen = null;
            Iterator<QueuedCraft> it = jobQueue.iterator();
            while (it.hasNext()) {
                QueuedCraft q = it.next();
                if (canExecute(q.pattern(), 1)) {
                    chosen = q;
                    it.remove();
                    break;
                }
            }
            if (chosen == null) {
                chosen = jobQueue.poll();
            }
            currentJobId = chosen.jobId();
            currentJob = chosen.pattern();
            remainingCount = chosen.count();
            totalCount = chosen.totalCount();
            progress = getSpeedDelay();
            itemsLoadedInCrafter = false;
            waitingForOutput = false;
            waitingForMachine = false;
            waitingForResources = false;
            memoryBuffer.clear();
            lastSentInput = ItemStack.EMPTY;
            jobReserved = tryReserveUpfront();
        } else {
            currentJobId = 0;
            currentJob = null;
            remainingCount = 0;
            totalCount = 0;
            progress = 0;
            itemsLoadedInCrafter = false;
            waitingForOutput = false;
            waitingForMachine = false;
            waitingForResources = false;
            memoryBuffer.clear();
            lastSentInput = ItemStack.EMPTY;
            jobReserved = false;
        }
        setChanged();
    }

    public void cancelCraft() {
        clearItemsFromVanillaCrafter();
        returnMemoryBufferToNetwork();
        this.partialOutputCount = 0;
        this.jobQueue.clear();
        this.currentJobId = 0;
        this.currentJob = null;
        this.remainingCount = 0;
        this.totalCount = 0;
        this.progress = 0;
        this.itemsLoadedInCrafter = false;
        this.waitingForOutput = false;
        this.waitingForMachine = false;
        this.waitingForResources = false;
        this.lastSentInput = ItemStack.EMPTY;
        this.jobReserved = false;
        setChanged();
    }

    public void cancelJob(int jobId) {
        jobQueue.removeIf(q -> q.jobId() == jobId);
        if (currentJobId == jobId) {
            clearItemsFromVanillaCrafter();
            returnMemoryBufferToNetwork();
            this.jobReserved = false;
            advanceQueue();
            setChanged();
        }
    }

    public void dropContents() {
        if (level == null) return;
        clearItemsFromVanillaCrafter();
        returnMemoryBufferToNetwork();
        for (int i = 0; i < patternInventory.getSlots(); i++) {
            ItemStack stack = patternInventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, stack);
                patternInventory.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
        for (int i = 0; i < returnInventory.getSlots(); i++) {
            ItemStack stack = returnInventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, stack);
                returnInventory.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    private boolean matchesReq(ItemStack bufferStack, ItemStack req) {
        if (bufferStack == null || bufferStack.isEmpty() || req == null || req.isEmpty()) return false;
        return ItemStack.isSameItemSameComponents(bufferStack, req) ||
               (req.isComponentsPatchEmpty() && bufferStack.is(req.getItem()));
    }

    private int countInBufferedMemory(ItemStack req) {
        if (req == null || req.isEmpty()) return 0;
        int total = 0;
        for (ItemStack st : memoryBuffer) {
            if (matchesReq(st, req)) {
                total += st.getCount();
            }
        }
        return total;
    }

    private boolean hasBufferedIngredientsForOneCycle() {
        if (currentJob == null || !currentJob.isValid()) return false;
        Map<Item, Integer> neededPerCycle = new HashMap<>();
        for (ItemStack input : currentJob.inputs()) {
            if (input != null && !input.isEmpty()) {
                neededPerCycle.put(input.getItem(), neededPerCycle.getOrDefault(input.getItem(), 0) + input.getCount());
            }
        }
        for (Map.Entry<Item, Integer> entry : neededPerCycle.entrySet()) {
            ItemStack sample = new ItemStack(entry.getKey());
            if (countInBufferedMemory(sample) < entry.getValue()) {
                return false;
            }
        }
        return true;
    }

    private boolean hasInBufferedMemory(ItemStack req, int count) {
        return countInBufferedMemory(req) >= count;
    }

    private ItemStack takeFromBufferedMemory(ItemStack req, int count) {
        int needed = count;
        ItemStack result = ItemStack.EMPTY;
        Iterator<ItemStack> it = memoryBuffer.iterator();
        while (it.hasNext() && needed > 0) {
            ItemStack st = it.next();
            if (matchesReq(st, req)) {
                int take = Math.min(needed, st.getCount());
                if (result.isEmpty()) {
                    result = st.copyWithCount(take);
                } else {
                    result.grow(take);
                }
                st.shrink(take);
                needed -= take;
                if (st.isEmpty()) {
                    it.remove();
                }
            }
        }
        return result;
    }

    private boolean tryRotateQueueIfStuck() {
        if (jobQueue.isEmpty()) return false;
        Iterator<QueuedCraft> it = jobQueue.iterator();
        QueuedCraft readyCraft = null;
        while (it.hasNext()) {
            QueuedCraft q = it.next();
            if (canExecute(q.pattern(), 1)) {
                readyCraft = q;
                it.remove();
                break;
            }
        }
        if (readyCraft != null) {
            jobQueue.addFirst(new QueuedCraft(currentJobId, currentJob, remainingCount, totalCount));
            currentJobId = readyCraft.jobId();
            currentJob = readyCraft.pattern();
            remainingCount = readyCraft.count();
            totalCount = readyCraft.totalCount();
            progress = 0;
            itemsLoadedInCrafter = false;
            waitingForOutput = false;
            waitingForMachine = false;
            waitingForResources = false;
            returnMemoryBufferToNetwork();
            lastSentInput = ItemStack.EMPTY;
            tryReserveUpfront();
            setChanged();
            return true;
        }
        return false;
    }

    private net.minecraft.world.level.block.entity.CrafterBlockEntity getConnectedVanillaCrafter(BlockPos targetPos, Direction facing) {
        if (level == null) return null;
        BlockEntity be = level.getBlockEntity(targetPos);
        if (be instanceof net.minecraft.world.level.block.entity.CrafterBlockEntity vc) {
            return vc;
        }
        for (Direction dir : Direction.values()) {
            if (dir != facing) {
                BlockEntity adjBe = level.getBlockEntity(worldPosition.relative(dir));
                if (adjBe instanceof net.minecraft.world.level.block.entity.CrafterBlockEntity vc) {
                    return vc;
                }
            }
        }
        return null;
    }

    private boolean isVanillaCrafterReady(net.minecraft.world.level.block.entity.CrafterBlockEntity crafter) {
        for (int i = 0; i < crafter.getContainerSize(); i++) {
            ItemStack inSlot = crafter.getItem(i);
            if (!inSlot.isEmpty()) {
                if (network != null && network.isActive()) {
                    ItemStack rem = network.insertItem(inSlot, false);
                    crafter.setItem(i, rem);
                    if (!rem.isEmpty()) return false;
                } else {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean isVanillaCrafterEmpty(net.minecraft.world.level.block.entity.CrafterBlockEntity crafter) {
        for (int i = 0; i < crafter.getContainerSize(); i++) {
            if (!crafter.getItem(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private boolean isCraftOutputOrByproduct(ItemStack stack) {
        if (stack.isEmpty() || currentJob == null || !currentJob.isValid()) return false;

        if (ItemStack.isSameItemSameComponents(stack, currentJob.output()) ||
            (currentJob.output().isComponentsPatchEmpty() && stack.is(currentJob.output().getItem()))) {
            return true;
        }
        for (ItemStack out : currentJob.outputs()) {
            if (ItemStack.isSameItemSameComponents(stack, out) ||
                (out.isComponentsPatchEmpty() && stack.is(out.getItem()))) {
                return true;
            }
        }

        for (ItemStack in : currentJob.inputs()) {
            if (in != null && !in.isEmpty()) {
                var template = in.getItem().getCraftingRemainder();
                if (template != null) {
                    ItemStack remainder = template.create();
                    if (!remainder.isEmpty() && (ItemStack.isSameItemSameComponents(stack, remainder) ||
                        (remainder.isComponentsPatchEmpty() && stack.is(remainder.getItem())))) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private void vacuumVanillaCrafterOutputs(net.minecraft.world.level.block.entity.CrafterBlockEntity vanillaCrafter) {
        if (level == null || currentJob == null || !currentJob.isValid()) return;
        BlockPos crafterPos = vanillaCrafter.getBlockPos();
        Direction front = vanillaCrafter.getBlockState().getValue(BlockStateProperties.ORIENTATION).front();
        BlockPos frontPos = crafterPos.relative(front);

        // Targeted search strictly in front of this specific vanilla crafter (+0.15 margin) to prevent stealing neighbor outputs
        AABB searchBox = new AABB(
                Math.min(crafterPos.getX(), frontPos.getX()),
                Math.min(crafterPos.getY(), frontPos.getY()),
                Math.min(crafterPos.getZ(), frontPos.getZ()),
                Math.max(crafterPos.getX() + 1, frontPos.getX() + 1),
                Math.max(crafterPos.getY() + 1, frontPos.getY() + 1),
                Math.max(crafterPos.getZ() + 1, frontPos.getZ() + 1)
        ).inflate(0.15);

        List<ItemEntity> nearbyItems = level.getEntitiesOfClass(ItemEntity.class, searchBox);
        for (ItemEntity itemEntity : nearbyItems) {
            if (currentJob == null || !currentJob.isValid()) break;
            if (!itemEntity.isAlive()) continue;
            ItemStack stack = itemEntity.getItem();
            if (stack.isEmpty()) continue;

            if (isCraftOutputOrByproduct(stack)) {
                ItemStack toInsert = stack.copy();
                ItemStack rem = receiveCraftedOutput(toInsert);
                if (rem.isEmpty()) {
                    itemEntity.discard();
                } else {
                    itemEntity.setItem(rem);
                }
                level.playSound(null, crafterPos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.25F, (level.getRandom().nextFloat() - level.getRandom().nextFloat()) * 0.2F + 1.0F);
            }
        }
    }

    private void checkFrontContainerOutputs(net.minecraft.world.level.block.entity.CrafterBlockEntity vanillaCrafter) {
        if (level == null || currentJob == null || !currentJob.isValid()) return;
        BlockPos crafterPos = vanillaCrafter.getBlockPos();
        Direction front = vanillaCrafter.getBlockState().getValue(BlockStateProperties.ORIENTATION).front();
        BlockPos frontPos = crafterPos.relative(front);

        if (frontPos.equals(worldPosition)) return;

        BlockEntity be = level.getBlockEntity(frontPos);
        if (be == null) return;

        // 1. NeoForge Capabilities.Item.BLOCK
        ResourceHandler<ItemResource> handler = level.getCapability(Capabilities.Item.BLOCK, frontPos, front.getOpposite());
        if (handler != null) {
            for (int slot = 0; slot < handler.size(); slot++) {
                if (currentJob == null || !currentJob.isValid()) break;
                ItemResource res = handler.getResource(slot);
                if (res == null || res.isEmpty()) continue;
                ItemStack sample = ItemUtil.getStack(handler, slot);
                if (sample.isEmpty() || !isCraftOutputOrByproduct(sample)) continue;

                int toExtract = sample.getCount();
                int extractedAmount = 0;
                try (Transaction tx = Transaction.openRoot()) {
                    extractedAmount = handler.extract(slot, res, toExtract, tx);
                    if (extractedAmount > 0) {
                        tx.commit();
                    }
                }
                if (extractedAmount > 0) {
                    ItemStack extracted = res.toStack(extractedAmount);
                    ItemStack rem = receiveCraftedOutput(extracted);
                    if (!rem.isEmpty()) {
                        try (Transaction tx = Transaction.openRoot()) {
                            handler.insert(slot, ItemResource.of(rem), rem.getCount(), tx);
                            tx.commit();
                        }
                    }
                }
            }
            return;
        }

        // 2. Generic Container fallback (Chest, Barrel, Hopper, etc.)
        if (be instanceof Container container && !(be instanceof net.minecraft.world.level.block.entity.CrafterBlockEntity)) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                if (currentJob == null || !currentJob.isValid()) break;
                ItemStack inSlot = container.getItem(slot);
                if (!inSlot.isEmpty() && isCraftOutputOrByproduct(inSlot)) {
                    ItemStack extracted = container.removeItem(slot, inSlot.getCount());
                    if (!extracted.isEmpty()) {
                        container.setChanged();
                        ItemStack rem = receiveCraftedOutput(extracted);
                        if (!rem.isEmpty()) {
                            container.setItem(slot, rem);
                            container.setChanged();
                        }
                    }
                }
            }
        }
    }

    private boolean pushRecipeToVanillaCrafter(net.minecraft.world.level.block.entity.CrafterBlockEntity crafter, List<ItemStack> inputs) {
        int limit = Math.min(9, inputs.size());
        Map<Item, Integer> totalNeeded = new HashMap<>();
        for (int slot = 0; slot < limit; slot++) {
            ItemStack req = inputs.get(slot);
            if (req != null && !req.isEmpty()) {
                totalNeeded.put(req.getItem(), totalNeeded.getOrDefault(req.getItem(), 0) + req.getCount());
            }
        }

        for (Map.Entry<Item, Integer> entry : totalNeeded.entrySet()) {
            ItemStack sample = new ItemStack(entry.getKey());
            if (countInBufferedMemory(sample) < entry.getValue()) {
                return false;
            }
        }

        for (int slot = 0; slot < limit; slot++) {
            ItemStack req = inputs.get(slot);
            if (req != null && !req.isEmpty()) {
                ItemStack taken = takeFromBufferedMemory(req, req.getCount());
                crafter.setItem(slot, taken);
                if (lastSentInput.isEmpty()) {
                    lastSentInput = taken.copy();
                }
            } else {
                crafter.setItem(slot, ItemStack.EMPTY);
            }
        }
        crafter.setChanged();
        return true;
    }

    public void triggerRedstonePulse(BlockPos targetPos) {
        this.emittingRedstone = true;
        this.redstonePulseTicks = 2;
        if (level != null) {
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
            level.updateNeighborsAt(targetPos, getBlockState().getBlock());
            for (Direction dir : Direction.values()) {
                level.updateNeighborsAt(worldPosition.relative(dir), getBlockState().getBlock());
            }
        }
    }

    private int tryInsertIntoMachine(BlockPos targetPos, Direction facing, ItemStack input, boolean simulate) {
        if (level == null || input.isEmpty()) return 0;
        BlockEntity be = level.getBlockEntity(targetPos);

        // 1. Vanilla Furnace direct check (Slot 0 is input)
        if (be instanceof AbstractFurnaceBlockEntity furnace) {
            ItemStack slot0 = furnace.getItem(0);
            if (slot0.isEmpty()) {
                int toInsert = Math.min(input.getCount(), input.getMaxStackSize());
                if (!simulate) {
                    furnace.setItem(0, input.copyWithCount(toInsert));
                    furnace.setChanged();
                }
                return toInsert;
            } else if (ItemStack.isSameItemSameComponents(slot0, input)) {
                int space = slot0.getMaxStackSize() - slot0.getCount();
                int toInsert = Math.min(input.getCount(), space);
                if (toInsert > 0) {
                    if (!simulate) {
                        slot0.grow(toInsert);
                        furnace.setChanged();
                    }
                    return toInsert;
                }
            }
            return 0;
        }

        // 2. NeoForge Capabilities.Item.BLOCK
        Direction[] facesToTry = new Direction[] { facing.getOpposite(), Direction.UP, null };
        for (Direction side : facesToTry) {
            ResourceHandler<ItemResource> handler = level.getCapability(Capabilities.Item.BLOCK, targetPos, side);
            if (handler != null) {
                ItemStack remainder = ItemUtil.insertItemReturnRemaining(handler, input.copy(), true, null);
                int inserted = input.getCount() - remainder.getCount();
                if (inserted > 0) {
                    if (!simulate) {
                        ItemUtil.insertItemReturnRemaining(handler, input.copyWithCount(inserted), false, null);
                    }
                    return inserted;
                }
            }
        }

        // 3. Generic Container fallback (excluding CrafterBlockEntity)
        if (be instanceof Container container && !(be instanceof net.minecraft.world.level.block.entity.CrafterBlockEntity)) {
            int insertedTotal = 0;
            int remaining = input.getCount();
            for (int i = 0; i < container.getContainerSize() && remaining > 0; i++) {
                ItemStack inSlot = container.getItem(i);
                if (inSlot.isEmpty()) {
                    int toPut = Math.min(remaining, input.getMaxStackSize());
                    if (!simulate) {
                        container.setItem(i, input.copyWithCount(toPut));
                        container.setChanged();
                    }
                    insertedTotal += toPut;
                    remaining -= toPut;
                } else if (ItemStack.isSameItemSameComponents(inSlot, input)) {
                    int space = inSlot.getMaxStackSize() - inSlot.getCount();
                    int toPut = Math.min(remaining, space);
                    if (toPut > 0) {
                        if (!simulate) {
                            inSlot.grow(toPut);
                            container.setChanged();
                        }
                        insertedTotal += toPut;
                        remaining -= toPut;
                    }
                }
            }
            return insertedTotal;
        }

        return 0;
    }

    private boolean trySupplyToProcessingMachine(BlockPos targetPos, Direction facing) {
        if (level == null || currentJob == null || !currentJob.isValid() || memoryBuffer.isEmpty()) {
            return false;
        }

        // Calculate how many craft batches we can push based on getTransferRate()
        int totalInputsPerCraft = 0;
        for (ItemStack in : currentJob.inputs()) {
            if (in != null && !in.isEmpty()) {
                totalInputsPerCraft += in.getCount();
            }
        }
        if (totalInputsPerCraft <= 0) totalInputsPerCraft = 1;

        int maxBatches = Math.max(1, getTransferRate() / totalInputsPerCraft);

        int batchesPushed = 0;
        while (batchesPushed < maxBatches) {
            // 1. Check if memoryBuffer has at least 1 craft's inputs
            Map<Item, Integer> neededForOne = new HashMap<>();
            for (ItemStack in : currentJob.inputs()) {
                if (in != null && !in.isEmpty()) {
                    neededForOne.put(in.getItem(), neededForOne.getOrDefault(in.getItem(), 0) + in.getCount());
                }
            }
            boolean hasInputs = true;
            for (Map.Entry<Item, Integer> entry : neededForOne.entrySet()) {
                ItemStack sample = new ItemStack(entry.getKey());
                if (countInBufferedMemory(sample) < entry.getValue()) {
                    hasInputs = false;
                    break;
                }
            }
            if (!hasInputs) break;

            // 2. Simulate insertion of all inputs for this craft set
            boolean canAcceptAll = true;
            for (ItemStack in : currentJob.inputs()) {
                if (in != null && !in.isEmpty()) {
                    if (tryInsertIntoMachine(targetPos, facing, in, true) < in.getCount()) {
                        canAcceptAll = false;
                        break;
                    }
                }
            }
            if (!canAcceptAll) break;

            // 3. Actually insert all inputs for this craft set
            for (ItemStack in : currentJob.inputs()) {
                if (in != null && !in.isEmpty()) {
                    tryInsertIntoMachine(targetPos, facing, in, false);
                    takeFromBufferedMemory(in, in.getCount());
                    if (lastSentInput.isEmpty()) {
                        lastSentInput = in.copy();
                    }
                }
            }
            batchesPushed++;
        }

        return batchesPushed > 0;
    }

    /**
     * Actively extracts output items from the machine at targetPos into this pattern provider.
     * Extraction batch size is governed by getTransferRate().
     */
    private boolean tryExtractFromMachine(BlockPos targetPos, Direction facing) {
        if (level == null) return false;
        BlockEntity be = level.getBlockEntity(targetPos);
        if (be == null) return false;

        int maxExtract = getTransferRate();
        int totalExtracted = 0;

        // 1. Vanilla Furnace direct check (Furnace, Blast Furnace, Smoker)
        if (be instanceof AbstractFurnaceBlockEntity furnace) {
            ItemStack outputSlot = furnace.getItem(2);
            if (!outputSlot.isEmpty() && isValidOutputToExtract(outputSlot)) {
                int toTake = Math.min(maxExtract, outputSlot.getCount());
                ItemStack extracted = furnace.removeItem(2, toTake);
                if (!extracted.isEmpty()) {
                    furnace.setChanged();
                    receiveCraftedOutput(extracted);
                    return true;
                }
            }
            return false;
        }

        // 2. NeoForge Capabilities.Item.BLOCK
        Direction[] facesToTry = new Direction[] { facing.getOpposite(), Direction.DOWN, null };
        Set<ResourceHandler<ItemResource>> triedHandlers = new HashSet<>();

        for (Direction side : facesToTry) {
            ResourceHandler<ItemResource> handler = level.getCapability(Capabilities.Item.BLOCK, targetPos, side);
            if (handler == null || !triedHandlers.add(handler)) continue;

            for (int slot = 0; slot < handler.size() && totalExtracted < maxExtract; slot++) {
                ItemResource res = handler.getResource(slot);
                if (res == null || res.isEmpty()) continue;

                ItemStack sample = ItemUtil.getStack(handler, slot);
                if (sample.isEmpty() || !isValidOutputToExtract(sample)) continue;

                int toExtract = Math.min(maxExtract - totalExtracted, sample.getCount());
                int extractedAmount = 0;
                try (Transaction tx = Transaction.openRoot()) {
                    extractedAmount = handler.extract(slot, res, toExtract, tx);
                    if (extractedAmount > 0) {
                        tx.commit();
                    }
                }
                if (extractedAmount > 0) {
                    ItemStack extracted = res.toStack(extractedAmount);
                    receiveCraftedOutput(extracted);
                    totalExtracted += extractedAmount;
                }
            }
            if (totalExtracted > 0) {
                return true;
            }
        }

        // 3. Generic Container fallback
        if (be instanceof Container container && !(be instanceof net.minecraft.world.level.block.entity.CrafterBlockEntity)) {
            for (int slot = 0; slot < container.getContainerSize() && totalExtracted < maxExtract; slot++) {
                ItemStack inSlot = container.getItem(slot);
                if (!inSlot.isEmpty() && isValidOutputToExtract(inSlot)) {
                    int toTake = Math.min(maxExtract - totalExtracted, inSlot.getCount());
                    ItemStack extracted = container.removeItem(slot, toTake);
                    if (!extracted.isEmpty()) {
                        container.setChanged();
                        receiveCraftedOutput(extracted);
                        totalExtracted += extracted.getCount();
                    }
                }
            }
            if (totalExtracted > 0) {
                return true;
            }
        }

        return false;
    }

    private boolean isValidOutputToExtract(ItemStack stack) {
        if (stack.isEmpty()) return false;

        if (currentJob != null && currentJob.isValid()) {
            for (ItemStack out : currentJob.outputs()) {
                if (ItemStack.isSameItemSameComponents(out, stack)) return true;
            }
            for (ItemStack in : currentJob.inputs()) {
                if (ItemStack.isSameItemSameComponents(in, stack)) return false;
            }
            return true;
        }

        for (PatternData p : getAvailablePatterns()) {
            for (ItemStack out : p.outputs()) {
                if (ItemStack.isSameItemSameComponents(out, stack)) return true;
            }
        }

        return false;
    }

    public void serverTick() {
        if (level == null || level.isClientSide()) return;

        // Drain any overflow items in return slots into network storage
        if (network != null && network.isActive()) {
            for (int i = 0; i < returnInventory.getSlots(); i++) {
                ItemStack inReturn = returnInventory.getStackInSlot(i);
                if (!inReturn.isEmpty()) {
                    ItemStack remainder = network.insertItem(inReturn, false);
                    returnInventory.setStackInSlot(i, remainder);
                    setChanged();
                }
            }
        }

        if (redstonePulseTicks > 0) {
            redstonePulseTicks--;
            if (redstonePulseTicks == 0) {
                emittingRedstone = false;
                level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
                for (Direction dir : Direction.values()) {
                    level.updateNeighborsAt(worldPosition.relative(dir), getBlockState().getBlock());
                }
            }
        }

        boolean busy = isBusy();
        boolean stateCrafting = getBlockState().getValue(CrafterBlock.CRAFTING);

        if (busy) {
            if (!stateCrafting) {
                level.setBlock(worldPosition, getBlockState().setValue(CrafterBlock.CRAFTING, true), 3);
            }

            if (network == null || !network.isActive()) {
                return;
            }

            // Processing must keep collecting already submitted work even when no new inputs are available.
            // Its branch below retries reservation after polling the machine's output.
            if (waitingForResources && !currentJob.isProcessing()) {
                if (tryReserveUpfront()) {
                    waitingForResources = false;
                } else {
                    tryRotateQueueIfStuck();
                    return;
                }
            }

            Direction facing = getBlockState().getValue(CrafterBlock.FACING);
            BlockPos targetPos = worldPosition.relative(facing);

            if (!currentJob.isProcessing()) {
                net.minecraft.world.level.block.entity.CrafterBlockEntity vanillaCrafter = getConnectedVanillaCrafter(targetPos, facing);
                if (vanillaCrafter == null) {
                    waitingForMachine = true;
                    return;
                }
                waitingForMachine = false;

                // Phase 3: Waiting for vanilla crafter to fire and dispense the crafted output
                if (waitingForOutput) {
                    progress++;
                    BlockPos crafterPos = vanillaCrafter.getBlockPos();

                    vacuumVanillaCrafterOutputs(vanillaCrafter);
                    checkFrontContainerOutputs(vanillaCrafter);

                    if (!waitingForOutput) {
                        progress = 0;
                        setChanged();
                        return;
                    }

                    // Safety timeout (5 seconds = 100 ticks):
                    if (progress >= 100) {
                        if (!isVanillaCrafterEmpty(vanillaCrafter)) {
                            // Ingredients are still inside the crafter; retry pulsing
                            triggerRedstonePulse(crafterPos);
                            progress = 0;
                        } else {
                            // Crafter empty and no output arrived; clear wait state so it doesn't deadlock
                            waitingForOutput = false;
                            progress = 0;
                        }
                        setChanged();
                    }
                    return;
                }

                // Phase 1: Ready to load ingredients into vanilla crafter
                if (!itemsLoadedInCrafter) {
                    // A closed local slot cannot start another cycle; already submitted output is still collected above.
                    if (!hasAvailablePattern(currentJob)) return;

                    // Wait for redstone pulse to finish so the crafter is cleanly unpowered
                    if (redstonePulseTicks > 0) {
                        return;
                    }

                    if (!isVanillaCrafterReady(vanillaCrafter)) {
                        return;
                    }

                    if (!hasBufferedIngredientsForOneCycle()) {
                        if (!tryReserveUpfront()) {
                            waitingForResources = true;
                            tryRotateQueueIfStuck();
                            return;
                        }
                    }

                    boolean pushed = pushRecipeToVanillaCrafter(vanillaCrafter, currentJob.inputs());
                    if (pushed) {
                        itemsLoadedInCrafter = true;
                        progress = 0;
                        waitingForResources = false;
                        waitingForOutput = false;
                        setChanged();
                    } else {
                        waitingForResources = true;
                        tryRotateQueueIfStuck();
                    }
                    return;
                }

                // Phase 2: Ingredients sit visibly inside the vanilla crafter; count delay slowly
                progress++;
                if (progress >= getSpeedDelay()) {
                    BlockPos crafterPos = vanillaCrafter.getBlockPos();
                    triggerRedstonePulse(crafterPos);
                    itemsLoadedInCrafter = false;
                    waitingForOutput = true;
                    progress = 0;
                    setChanged();
                }
                return;
            }

            progress++;
            if (progress >= getSpeedDelay()) {
                progress = 0;

                // 1. Actively extract any finished products from the machine
                tryExtractFromMachine(targetPos, facing);

                // 2. If the craft is still active, supply next batch of inputs from memoryBuffer to machine
                if (isBusy() && currentJob != null && currentJob.isProcessing() && hasAvailablePattern(currentJob)) {
                    if (!hasBufferedIngredientsForOneCycle()) {
                        tryReserveUpfront();
                    }
                    if (!memoryBuffer.isEmpty()) {
                        boolean pushed = trySupplyToProcessingMachine(targetPos, facing);
                        if (pushed) {
                            waitingForMachine = false;
                            waitingForOutput = true;
                            waitingForResources = false;
                        } else {
                            waitingForMachine = true;
                        }
                    } else {
                        if (hasBufferedIngredientsForOneCycle() || tryReserveUpfront()) {
                            waitingForResources = false;
                        } else {
                            waitingForResources = true;
                            tryRotateQueueIfStuck();
                        }
                        waitingForMachine = false;
                        waitingForOutput = true;
                    }
                }
                setChanged();
            }
        } else {
            if (stateCrafting) {
                level.setBlock(worldPosition, getBlockState().setValue(CrafterBlock.CRAFTING, false), 3);
            }
            // Idle extraction check: if machine in front still has leftover products matching installed patterns, pull them!
            progress++;
            if (progress >= 20) {
                progress = 0;
                Direction facing = getBlockState().getValue(CrafterBlock.FACING);
                BlockPos targetPos = worldPosition.relative(facing);
                tryExtractFromMachine(targetPos, facing);
            }
        }
    }

    /**
     * Called when crafted output returns into this Pattern Provider.
     * Routes items into network storage, and decrements remainingCount for active jobs.
     */
    public ItemStack receiveCraftedOutput(ItemStack stack) {
        if (stack.isEmpty()) return ItemStack.EMPTY;

        // If this matches the expected output of the active craft job, count the finished cycles:
        if (currentJob != null && currentJob.isValid() &&
            (ItemStack.isSameItemSameComponents(stack, currentJob.output()) ||
             (currentJob.output().isComponentsPatchEmpty() && stack.is(currentJob.output().getItem())))) {
            int outputCount = Math.max(1, currentJob.output().getCount());
            partialOutputCount += stack.getCount();
            int cyclesFinished = partialOutputCount / outputCount;
            partialOutputCount %= outputCount;

            if (cyclesFinished > 0) {
                remainingCount = Math.max(0, remainingCount - cyclesFinished);
            }

            if (remainingCount <= 0) {
                waitingForOutput = false;
                waitingForMachine = false;
                partialOutputCount = 0;
                returnMemoryBufferToNetwork();
                advanceQueue();
            } else {
                if (currentJob.isProcessing()) {
                    if (memoryBuffer.isEmpty()) {
                        waitingForOutput = true;
                        waitingForMachine = false;
                    } else {
                        waitingForOutput = false;
                        waitingForMachine = false;
                    }
                } else {
                    waitingForOutput = false;
                    waitingForMachine = false;
                }
            }
        }

        // Always store received items into network storage
        ItemStack rem = stack.copy();
        if (network != null && network.isActive()) {
            rem = network.insertItem(rem, false);
        }

        if (!rem.isEmpty()) {
            for (int i = 0; i < returnInventory.getSlots() && !rem.isEmpty(); i++) {
                rem = returnInventory.insertItem(i, rem, false);
            }
        }

        if (!rem.isEmpty() && level != null) {
            Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, rem);
            rem = ItemStack.EMPTY;
        }

        setChanged();
        return rem;
    }

    // ==========================================
    // Container Implementation (Receiving Output)
    // ==========================================

    @Override
    public int getContainerSize() {
        return returnInventory.getSlots();
    }

    @Override
    public boolean isEmpty() {
        for (int i = 0; i < returnInventory.getSlots(); i++) {
            if (!returnInventory.getStackInSlot(i).isEmpty()) return false;
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        if (slot >= 0 && slot < returnInventory.getSlots()) {
            return returnInventory.getStackInSlot(slot);
        }
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (slot >= 0 && slot < returnInventory.getSlots()) {
            ItemStack extracted = returnInventory.extractItem(slot, amount, false);
            setChanged();
            return extracted;
        }
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        if (slot >= 0 && slot < returnInventory.getSlots()) {
            ItemStack stack = returnInventory.getStackInSlot(slot);
            returnInventory.setStackInSlot(slot, ItemStack.EMPTY);
            setChanged();
            return stack;
        }
        return ItemStack.EMPTY;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (slot >= 0 && slot < returnInventory.getSlots()) {
            if (!stack.isEmpty()) {
                ItemStack rem = receiveCraftedOutput(stack);
                returnInventory.setStackInSlot(slot, rem);
            } else {
                returnInventory.setStackInSlot(slot, ItemStack.EMPTY);
            }
            setChanged();
        }
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return true; // Accept any item / byproduct into the return slots
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public void clearContent() {
        for (int i = 0; i < returnInventory.getSlots(); i++) {
            returnInventory.setStackInSlot(i, ItemStack.EMPTY);
        }
        setChanged();
    }

    // ==========================================
    // Serialization
    // ==========================================

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        for (int i = 0; i < patternInventory.getSlots(); i++) {
            ItemStack stack = patternInventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                output.store("Pattern_" + i, ItemStack.CODEC, stack);
            }
        }
        for (int i = 0; i < returnInventory.getSlots(); i++) {
            ItemStack stack = returnInventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                output.store("Return_" + i, ItemStack.CODEC, stack);
            }
        }
        if (!lastSentInput.isEmpty()) {
            output.store("LastSentInput", ItemStack.CODEC, lastSentInput);
        }
        output.putInt("RemainingCount", remainingCount);
        output.putInt("TotalCount", totalCount);
        output.putInt("Progress", progress);
        output.putBoolean("ItemsLoadedInCrafter", itemsLoadedInCrafter);
        output.putBoolean("WaitingForOutput", waitingForOutput);
        output.putBoolean("WaitingForMachine", waitingForMachine);
        output.putBoolean("WaitingForResources", waitingForResources);
        output.putBoolean("JobReserved", jobReserved);
        output.putInt("CurrentJobId", currentJobId);
        if (currentJob != null) {
            output.store("CurrentJob", PatternData.CODEC, currentJob);
        }

        output.putInt("MemoryBufferSize", memoryBuffer.size());
        for (int i = 0; i < memoryBuffer.size(); i++) {
            output.store("Memory_" + i, ItemStack.CODEC, memoryBuffer.get(i));
        }

        output.putInt("JobQueueSize", jobQueue.size());
        int qIdx = 0;
        for (QueuedCraft q : jobQueue) {
            output.putInt("QueueJobId_" + qIdx, q.jobId());
            output.putInt("QueueCount_" + qIdx, q.count());
            output.putInt("QueueTotalCount_" + qIdx, q.totalCount());
            output.store("QueuePattern_" + qIdx, PatternData.CODEC, q.pattern());
            qIdx++;
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        for (int i = 0; i < patternInventory.getSlots(); i++) {
            patternInventory.setStackInSlot(i, input.read("Pattern_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY));
        }
        for (int i = 0; i < returnInventory.getSlots(); i++) {
            returnInventory.setStackInSlot(i, input.read("Return_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY));
        }
        this.lastSentInput = input.read("LastSentInput", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        this.remainingCount = input.getIntOr("RemainingCount", 0);
        this.totalCount = input.getIntOr("TotalCount", this.remainingCount);
        this.progress = input.getIntOr("Progress", 0);
        this.itemsLoadedInCrafter = input.getBooleanOr("ItemsLoadedInCrafter", false);
        this.waitingForOutput = input.getBooleanOr("WaitingForOutput", false);
        this.waitingForMachine = input.getBooleanOr("WaitingForMachine", false);
        this.waitingForResources = input.getBooleanOr("WaitingForResources", false);
        this.jobReserved = input.getBooleanOr("JobReserved", false);
        this.currentJobId = input.getIntOr("CurrentJobId", 0);
        this.currentJob = input.read("CurrentJob", PatternData.CODEC).orElse(null);

        this.memoryBuffer.clear();
        int memSize = input.getIntOr("MemoryBufferSize", 0);
        for (int i = 0; i < memSize; i++) {
            input.read("Memory_" + i, ItemStack.CODEC).ifPresent(memoryBuffer::add);
        }

        this.jobQueue.clear();
        int qSize = input.getIntOr("JobQueueSize", 0);
        for (int i = 0; i < qSize; i++) {
            int qJobId = input.getIntOr("QueueJobId_" + i, 0);
            int qCount = input.getIntOr("QueueCount_" + i, 0);
            int qTotal = input.getIntOr("QueueTotalCount_" + i, qCount);
            Optional<PatternData> pOpt = input.read("QueuePattern_" + i, PatternData.CODEC);
            if (pOpt.isPresent() && qCount > 0) {
                jobQueue.add(new QueuedCraft(qJobId, pOpt.get(), qCount, qTotal));
            }
        }
    }
}
