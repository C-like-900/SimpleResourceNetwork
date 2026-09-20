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
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Block entity for the Autocrafter (Автокрафтер).
 * Holds up to 9 crafting patterns and 1 upgrade slot. Executes automated crafting jobs for the network.
 */
public class CrafterBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private ResourceNetwork network;

    private final ItemStackHandler patternInventory = new ItemStackHandler(9) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.is(ModItems.CRAFTING_PATTERN.get());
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

    public record QueuedCraft(int jobId, PatternData pattern, int count) {}

    private final java.util.Deque<QueuedCraft> jobQueue = new java.util.ArrayDeque<>();
    private int currentJobId = 0;
    private PatternData currentJob = null;
    private int remainingCount = 0;
    private int totalCount = 0;
    private int progress = 0;

    protected final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> progress;
                case 1 -> getSpeedDelay();
                case 2 -> remainingCount;
                case 3 -> isBusy() ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            if (index == 0) progress = value;
            if (index == 2) remainingCount = value;
        }

        @Override
        public int getCount() {
            return 4;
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
        return 10;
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

    public java.util.Deque<QueuedCraft> getJobQueue() {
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
        setChanged();
        return true;
    }

    public boolean startCraft(PatternData pattern, int count) {
        return startCraft(0, pattern, count);
    }

    public void cancelCraft() {
        this.jobQueue.clear();
        this.currentJobId = 0;
        this.currentJob = null;
        this.remainingCount = 0;
        this.totalCount = 0;
        this.progress = 0;
        setChanged();
    }

    public void cancelJob(int jobId) {
        jobQueue.removeIf(q -> q.jobId() == jobId);
        if (currentJobId == jobId) {
            if (!jobQueue.isEmpty()) {
                QueuedCraft next = jobQueue.poll();
                currentJobId = next.jobId();
                currentJob = next.pattern();
                remainingCount = next.count();
                totalCount = next.count();
                progress = 0;
            } else {
                currentJobId = 0;
                currentJob = null;
                remainingCount = 0;
                totalCount = 0;
                progress = 0;
            }
            setChanged();
        }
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
                // Network unavailable or unpowered
                return;
            }

            // Beginning of craft cycle: pull ingredients
            if (progress == 0) {
                boolean allAvailable = true;
                for (ItemStack input : currentJob.inputs()) {
                    if (input != null && !input.isEmpty()) {
                        ItemStack extracted = network.extractItem(input, input.getCount(), true);
                        if (extracted.getCount() < input.getCount()) {
                            allAvailable = false;
                            break;
                        }
                    }
                }

                if (!allAvailable) {
                    // Cannot craft next item, wait until resources are available
                    return;
                }

                // Extract ingredients for real
                for (ItemStack input : currentJob.inputs()) {
                    if (input != null && !input.isEmpty()) {
                        network.extractItem(input, input.getCount(), false);
                    }
                }
            }

            progress++;
            if (progress >= getSpeedDelay()) {
                // Completed one craft cycle
                ItemStack result = currentJob.output().copy();
                ItemStack remaining = network.insertItem(result, false);

                // If network storage full, drop remaining
                if (!remaining.isEmpty()) {
                    net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, remaining);
                }

                remainingCount--;
                progress = 0;

                if (remainingCount <= 0) {
                    if (!jobQueue.isEmpty()) {
                        QueuedCraft next = jobQueue.poll();
                        currentJobId = next.jobId();
                        currentJob = next.pattern();
                        remainingCount = next.count();
                        totalCount = next.count();
                        progress = 0;
                    } else {
                        currentJobId = 0;
                        currentJob = null;
                        totalCount = 0;
                    }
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
        this.currentJob = input.read("CurrentJob", PatternData.CODEC).orElse(null);
    }
}
