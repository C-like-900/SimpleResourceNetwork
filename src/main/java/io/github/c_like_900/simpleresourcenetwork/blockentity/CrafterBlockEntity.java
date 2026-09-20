package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.UpgradeItem;
import io.github.c_like_900.simpleresourcenetwork.menu.CrafterMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * Block entity for the Autocrafter (Автокрафтер).
 * Holds up to 9 crafting patterns. Executes automated crafting jobs for the network.
 * Supports both internal Crafting Table jobs and Processing jobs (pushing ingredients to external machines/furnaces).
 */
public class CrafterBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private ResourceNetwork network;

    private final ItemStackHandler patternInventory = new ItemStackHandler(9) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.is(ModItems.CRAFTING_PATTERN.get());
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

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
    private boolean waitingForProcessing = false;
    private boolean waitingForResources = false;

    private final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> progress;
                case 1 -> getSpeedDelay();
                case 2 -> remainingCount;
                case 3 -> totalCount;
                case 4 -> (currentJob != null && currentJob.isValid()) ? (waitingForResources ? 2 : 1) : 0;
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
            return 5;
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

    public int getSpeedDelay() {
        if (network != null && network.getController() != null) {
            return network.getController().getCraftingInterval();
        }
        return 40;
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

    public boolean isWaitingForProcessing() {
        return waitingForProcessing;
    }

    public boolean isWaitingForResources() {
        return waitingForResources;
    }

    public List<PatternData> getAvailablePatterns() {
        List<PatternData> list = new ArrayList<>();
        for (int i = 0; i < patternInventory.getSlots(); i++) {
            ItemStack stack = patternInventory.getStackInSlot(i);
            if (stack.is(ModItems.CRAFTING_PATTERN.get())) {
                PatternData data = CraftingPatternItem.getPatternData(stack);
                if (data.isValid()) {
                    list.add(data);
                }
            }
        }
        return list;
    }

    public boolean canCraft(PatternData pattern) {
        for (int i = 0; i < patternInventory.getSlots(); i++) {
            ItemStack stack = patternInventory.getStackInSlot(i);
            PatternData data = CraftingPatternItem.getPatternData(stack);
            if (data.isValid() && ItemStack.isSameItemSameComponents(data.output(), pattern.output())) {
                return true;
            }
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
        if (isBusy()) {
            jobQueue.add(new QueuedCraft(jobId, pattern, count));
            setChanged();
            return true;
        }
        this.currentJobId = jobId;
        this.currentJob = pattern;
        this.remainingCount = count;
        this.totalCount = count;
        this.progress = 0;
        this.waitingForProcessing = false;
        this.waitingForResources = false;
        setChanged();
        return true;
    }

    public boolean startCraft(PatternData pattern, int count) {
        return startCraft(0, pattern, count);
    }

    public boolean canExecute(PatternData pattern) {
        if (network == null || !network.isActive() || pattern == null || !pattern.isValid()) return false;
        Map<String, ItemStack> neededInputs = new LinkedHashMap<>();
        Map<String, Integer> neededCounts = new LinkedHashMap<>();
        for (ItemStack input : pattern.inputs()) {
            if (input != null && !input.isEmpty()) {
                String key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(input.getItem()).toString();
                neededInputs.putIfAbsent(key, input.copyWithCount(1));
                neededCounts.put(key, neededCounts.getOrDefault(key, 0) + input.getCount());
            }
        }
        for (Map.Entry<String, Integer> entry : neededCounts.entrySet()) {
            ItemStack sample = neededInputs.get(entry.getKey());
            int reqCount = entry.getValue();
            ItemStack extracted = network.extractItem(sample, reqCount, true);
            if (extracted.getCount() < reqCount) {
                return false;
            }
        }
        return true;
    }

    private void advanceQueue() {
        if (!jobQueue.isEmpty()) {
            QueuedCraft chosen = null;
            Iterator<QueuedCraft> it = jobQueue.iterator();
            while (it.hasNext()) {
                QueuedCraft q = it.next();
                if (canExecute(q.pattern())) {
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
            progress = 0;
            waitingForProcessing = false;
            waitingForResources = false;
        } else {
            currentJobId = 0;
            currentJob = null;
            remainingCount = 0;
            totalCount = 0;
            progress = 0;
            waitingForProcessing = false;
            waitingForResources = false;
        }
        setChanged();
    }

    public void cancelCraft() {
        this.jobQueue.clear();
        this.currentJobId = 0;
        this.currentJob = null;
        this.remainingCount = 0;
        this.totalCount = 0;
        this.progress = 0;
        this.waitingForProcessing = false;
        this.waitingForResources = false;
        setChanged();
    }

    public void cancelJob(int jobId) {
        jobQueue.removeIf(q -> q.jobId() == jobId);
        if (currentJobId == jobId) {
            advanceQueue();
            setChanged();
        }
    }

    private boolean tryInsertIntoMachine(BlockPos targetPos, Direction facing, ItemStack input) {
        if (level == null) return false;
        BlockEntity be = level.getBlockEntity(targetPos);

        // Vanilla Furnace direct check
        if (be instanceof AbstractFurnaceBlockEntity furnace) {
            ItemStack slot0 = furnace.getItem(0);
            if (slot0.isEmpty()) {
                furnace.setItem(0, input.copy());
                furnace.setChanged();
                return true;
            } else if (ItemStack.isSameItemSameComponents(slot0, input) && slot0.getCount() + input.getCount() <= slot0.getMaxStackSize()) {
                slot0.grow(input.getCount());
                furnace.setChanged();
                return true;
            }
            return false;
        }

        // NeoForge Transfer API (ResourceHandler<ItemResource>)
        ResourceHandler<ItemResource> handler = level.getCapability(Capabilities.Item.BLOCK, targetPos, facing.getOpposite());
        if (handler == null) {
            handler = level.getCapability(Capabilities.Item.BLOCK, targetPos, null);
        }

        if (handler != null) {
            ItemStack remainder = ItemUtil.insertItemReturnRemaining(handler, input.copy(), true, null);
            if (remainder.getCount() == input.getCount()) {
                return false; // Target machine full / not accepting
            }
            ItemUtil.insertItemReturnRemaining(handler, input.copy(), false, null);
            return true;
        }

        // Vanilla Container fallback
        if (be instanceof Container container) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack inSlot = container.getItem(i);
                if (inSlot.isEmpty()) {
                    container.setItem(i, input.copy());
                    container.setChanged();
                    return true;
                } else if (ItemStack.isSameItemSameComponents(inSlot, input) && inSlot.getCount() + input.getCount() <= inSlot.getMaxStackSize()) {
                    inSlot.grow(input.getCount());
                    container.setChanged();
                    return true;
                }
            }
        }
        return false;
    }

    private ItemStack tryExtractOutputFromMachine(BlockPos targetPos, Direction facing, ItemStack expectedOutput) {
        if (level == null) return ItemStack.EMPTY;
        BlockEntity be = level.getBlockEntity(targetPos);

        // If furnace, check slot 2 (smelting result)
        if (be instanceof AbstractFurnaceBlockEntity furnace) {
            ItemStack slot2 = furnace.getItem(2);
            if (!slot2.isEmpty() && ItemStack.isSameItemSameComponents(slot2, expectedOutput)) {
                int toTake = Math.min(slot2.getCount(), expectedOutput.getCount());
                ItemStack taken = slot2.split(toTake);
                furnace.setChanged();
                return taken;
            }
        }

        // NeoForge Transfer API
        ResourceHandler<ItemResource> handler = level.getCapability(Capabilities.Item.BLOCK, targetPos, facing.getOpposite());
        if (handler == null) {
            handler = level.getCapability(Capabilities.Item.BLOCK, targetPos, null);
        }

        if (handler != null) {
            for (int slot = 0; slot < handler.size(); slot++) {
                ItemResource res = handler.getResource(slot);
                if (res != null && !res.isEmpty()) {
                    ItemStack st = ItemUtil.getStack(handler, slot);
                    if (!st.isEmpty() && ItemStack.isSameItemSameComponents(st, expectedOutput)) {
                        int toExtract = Math.min(st.getCount(), expectedOutput.getCount());
                        try (Transaction tx = Transaction.openRoot()) {
                            int extracted = handler.extract(slot, res, toExtract, tx);
                            if (extracted > 0) {
                                tx.commit();
                                return res.toStack(extracted);
                            }
                        }
                    }
                }
            }
        }

        return ItemStack.EMPTY;
    }

    public void serverTick() {
        if (level == null || level.isClientSide()) return;

        boolean busy = isBusy();
        boolean stateCrafting = getBlockState().getValue(CrafterBlock.CRAFTING);

        if (busy) {
            if (!stateCrafting) {
                level.setBlock(worldPosition, getBlockState().setValue(CrafterBlock.CRAFTING, true), 3);
            }

            if (network == null || !network.isActive()) {
                return;
            }

            // Handle Processing Pattern (feeding external machine / furnace)
            if (currentJob.isProcessing()) {
                Direction facing = getBlockState().getValue(CrafterBlock.FACING);
                BlockPos targetPos = worldPosition.relative(facing);

                if (!waitingForProcessing) {
                    java.util.Map<String, ItemStack> neededInputs = new java.util.LinkedHashMap<>();
                    java.util.Map<String, Integer> neededCounts = new java.util.LinkedHashMap<>();
                    for (ItemStack input : currentJob.inputs()) {
                        if (input != null && !input.isEmpty()) {
                            String key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(input.getItem()).toString();
                            neededInputs.putIfAbsent(key, input.copyWithCount(1));
                            neededCounts.put(key, neededCounts.getOrDefault(key, 0) + input.getCount());
                        }
                    }

                    boolean allAvailable = true;
                    for (java.util.Map.Entry<String, Integer> entry : neededCounts.entrySet()) {
                        ItemStack sample = neededInputs.get(entry.getKey());
                        int reqCount = entry.getValue();
                        ItemStack extracted = network.extractItem(sample, reqCount, true);
                        if (extracted.getCount() < reqCount) {
                            allAvailable = false;
                            break;
                        }
                    }

                    if (!allAvailable) {
                        waitingForResources = true;
                        if (!jobQueue.isEmpty()) {
                            Iterator<QueuedCraft> it = jobQueue.iterator();
                            QueuedCraft readyCraft = null;
                            while (it.hasNext()) {
                                QueuedCraft q = it.next();
                                if (canExecute(q.pattern())) {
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
                                waitingForProcessing = false;
                                waitingForResources = false;
                                setChanged();
                            }
                        }
                        return;
                    }

                    waitingForResources = false;

                    // Push inputs into machine
                    for (ItemStack input : currentJob.inputs()) {
                        if (input != null && !input.isEmpty()) {
                            boolean accepted = tryInsertIntoMachine(targetPos, facing, input);
                            if (accepted) {
                                network.extractItem(input, input.getCount(), false);
                                waitingForProcessing = true;
                            } else {
                                return; // Wait until machine is ready
                            }
                        }
                    }
                } else {
                    // Check if machine finished and produced output
                    ItemStack extracted = tryExtractOutputFromMachine(targetPos, facing, currentJob.output());
                    if (!extracted.isEmpty()) {
                        network.insertItem(extracted, false);
                        remainingCount--;
                        waitingForProcessing = false;
                        progress = 0;

                        if (remainingCount <= 0) {
                            advanceQueue();
                        }
                        setChanged();
                    }
                }
                return;
            }

            // Standard Crafting Table recipe
            if (progress == 0) {
                java.util.Map<String, ItemStack> neededInputs = new java.util.LinkedHashMap<>();
                java.util.Map<String, Integer> neededCounts = new java.util.LinkedHashMap<>();
                for (ItemStack input : currentJob.inputs()) {
                    if (input != null && !input.isEmpty()) {
                        String key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(input.getItem()).toString();
                        neededInputs.putIfAbsent(key, input.copyWithCount(1));
                        neededCounts.put(key, neededCounts.getOrDefault(key, 0) + input.getCount());
                    }
                }

                boolean allAvailable = true;
                for (java.util.Map.Entry<String, Integer> entry : neededCounts.entrySet()) {
                    ItemStack sample = neededInputs.get(entry.getKey());
                    int reqCount = entry.getValue();
                    ItemStack extracted = network.extractItem(sample, reqCount, true);
                    if (extracted.getCount() < reqCount) {
                        allAvailable = false;
                        break;
                    }
                }

                if (!allAvailable) {
                    waitingForResources = true;
                    // Deadlock resolution: if current craft is blocked waiting for ingredients,
                    // check if jobQueue has any craft that CAN execute right now (e.g. Logs -> Planks)
                    if (!jobQueue.isEmpty()) {
                        Iterator<QueuedCraft> it = jobQueue.iterator();
                        QueuedCraft readyCraft = null;
                        while (it.hasNext()) {
                            QueuedCraft q = it.next();
                            if (canExecute(q.pattern())) {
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
                            waitingForProcessing = false;
                            waitingForResources = false;
                            setChanged();
                        }
                    }
                    return;
                }

                waitingForResources = false;

                // Extract ingredients for real
                for (java.util.Map.Entry<String, Integer> entry : neededCounts.entrySet()) {
                    ItemStack sample = neededInputs.get(entry.getKey());
                    int reqCount = entry.getValue();
                    network.extractItem(sample, reqCount, false);
                }
            }

            progress++;
            if (progress >= getSpeedDelay()) {
                ItemStack result = currentJob.output().copy();
                ItemStack remaining = network.insertItem(result, false);

                if (!remaining.isEmpty()) {
                    net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, remaining);
                }

                remainingCount--;
                progress = 0;

                if (remainingCount <= 0) {
                    advanceQueue();
                }
                setChanged();
            }
        } else {
            if (stateCrafting) {
                level.setBlock(worldPosition, getBlockState().setValue(CrafterBlock.CRAFTING, false), 3);
            }
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        for (int i = 0; i < patternInventory.getSlots(); i++) {
            ItemStack stack = patternInventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                output.store("Pattern_" + i, ItemStack.CODEC, stack);
            }
        }
        output.putInt("RemainingCount", remainingCount);
        output.putInt("TotalCount", totalCount);
        output.putInt("Progress", progress);
        output.putBoolean("WaitingForProcessing", waitingForProcessing);
        if (currentJob != null) {
            output.store("CurrentJob", PatternData.CODEC, currentJob);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        for (int i = 0; i < patternInventory.getSlots(); i++) {
            patternInventory.setStackInSlot(i, input.read("Pattern_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY));
        }
        this.remainingCount = input.getIntOr("RemainingCount", 0);
        this.totalCount = input.getIntOr("TotalCount", this.remainingCount);
        this.progress = input.getIntOr("Progress", 0);
        this.waitingForProcessing = input.getBooleanOr("WaitingForProcessing", false);
        this.currentJob = input.read("CurrentJob", PatternData.CODEC).orElse(null);
    }
}
