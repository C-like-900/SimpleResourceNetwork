package io.github.c_like_900.simpleresourcenetwork.deconstructor;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Quantum Deconstructor BlockEntity: takes items from 3 input slots (or piped via {@link Capabilities.Item#BLOCK}),
 * recovers 25%–50% of their crafting recipe ingredients scaled linearly by remaining durability (with deterministic
 * fractional credit conservation), routes output straight into the connected {@link ResourceNetwork} with a 9-slot
 * overflow buffer, and extracts enchantment XP directly into connected XP Obelisks when upgraded.
 */
public final class QuantumDeconstructorBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    public static final int INPUT_SLOTS = 3;
    public static final int OUTPUT_SLOTS = 9;
    public static final int TOTAL_SLOTS = INPUT_SLOTS + OUTPUT_SLOTS;
    private static final int MAX_STORED_CREDITS = 64;
    private static final int CONTROLLER_RESERVE_FE = 100;

    public static final int DATA_PROGRESS = 0;
    public static final int DATA_MAX_PROGRESS = 1;
    public static final int DATA_STATUS = 2;
    public static final int DATA_EFFICIENCY = 3;
    public static final int DATA_ENERGY_COST = 4;
    public static final int DATA_XP_UNLOCKED = 5;
    public static final int DATA_PAUSED = 6;
    public static final int DATA_NET_ACTIVE = 7;
    public static final int DATA_LAST_XP = 8;
    public static final int DATA_COUNT = 9;

    private @Nullable ResourceNetwork network;
    private boolean paused;
    private int progressTicks;
    private int activeInputSlot = -1;
    private DeconstructorStatus status = DeconstructorStatus.IDLE;
    private int lastExtractedXp;
    private final Map<Identifier, Double> fractionalCredits = new LinkedHashMap<>();

    private final SimpleContainer inventory =
            new SimpleContainer(TOTAL_SLOTS) {
                @Override
                public void setChanged() {
                    super.setChanged();
                    QuantumDeconstructorBlockEntity.this.setChanged();
                }
            };

    private final ResourceHandler<ItemResource> itemHandler = new DeconstructorItemHandler();

    private final ContainerData containerData =
            new ContainerData() {
                @Override
                public int get(int index) {
                    return switch (index) {
                        case DATA_PROGRESS -> progressTicks;
                        case DATA_MAX_PROGRESS -> getCycleTicks();
                        case DATA_STATUS -> status.code();
                        case DATA_EFFICIENCY -> getEfficiencyPercent();
                        case DATA_ENERGY_COST -> getEnergyPerOperation();
                        case DATA_XP_UNLOCKED -> isXpExtractionUnlocked() ? 1 : 0;
                        case DATA_PAUSED -> paused ? 1 : 0;
                        case DATA_NET_ACTIVE -> isNetworkActive() ? 1 : 0;
                        case DATA_LAST_XP -> lastExtractedXp;
                        default -> 0;
                    };
                }

                @Override
                public void set(int index, int value) {}

                @Override
                public int getCount() {
                    return DATA_COUNT;
                }
            };

    public QuantumDeconstructorBlockEntity(BlockPos pos, BlockState state) {
        super(DeconstructorFeature.BLOCK_ENTITY.get(), pos, state);
    }

    public Container getInventory() {
        return inventory;
    }

    public ContainerData getContainerData() {
        return containerData;
    }

    public ResourceHandler<ItemResource> getItemHandler(@Nullable Direction side) {
        return itemHandler;
    }

    public boolean isPaused() {
        return paused;
    }

    public void togglePaused() {
        if (level != null && !level.isClientSide()) {
            paused = !paused;
            if (paused) {
                status = DeconstructorStatus.PAUSED;
                updateActiveState(false);
            }
            setChanged();
            syncToClient();
        }
    }

    public DeconstructorStatus getStatus() {
        return status;
    }

    public int getProgressTicks() {
        return progressTicks;
    }

    public int getLastExtractedXp() {
        return lastExtractedXp;
    }

    public boolean isNetworkActive() {
        return network != null && network.isActive() && network.getController() != null;
    }

    public int getEfficiencyLevel() {
        ControllerBlockEntity controller = network != null ? network.getController() : null;
        return controller != null ? controller.getDevelopmentLevel(DevelopmentAttribute.DECONSTRUCTOR_EFFICIENCY) : 0;
    }

    public int getSpeedLevel() {
        ControllerBlockEntity controller = network != null ? network.getController() : null;
        return controller != null ? controller.getDevelopmentLevel(DevelopmentAttribute.DECONSTRUCTOR_SPEED) : 0;
    }

    public boolean isXpExtractionUnlocked() {
        ControllerBlockEntity controller = network != null ? network.getController() : null;
        return controller != null
                && DevelopmentConfig.effect(
                                DevelopmentAttribute.DECONSTRUCTOR_XP,
                                controller.getDevelopmentLevel(DevelopmentAttribute.DECONSTRUCTOR_XP))
                        > 0;
    }

    public int getEfficiencyPercent() {
        int raw = DevelopmentConfig.effect(DevelopmentAttribute.DECONSTRUCTOR_EFFICIENCY, getEfficiencyLevel());
        return DeconstructorMath.clampEfficiencyPercent(raw);
    }

    public int getCycleTicks() {
        return Math.max(1, DevelopmentConfig.effect(DevelopmentAttribute.DECONSTRUCTOR_SPEED, getSpeedLevel()));
    }

    public int getEnergyPerOperation() {
        return DeconstructorMath.energyCostForSpeedLevel(getSpeedLevel());
    }

    public double getFractionalCredit(Identifier itemId) {
        return fractionalCredits.getOrDefault(itemId, 0.0);
    }

    public void serverTick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        // Always flush overflow buffer into connected network when storage becomes available
        if (isNetworkActive()) {
            flushOverflowToNetwork();
        }

        if (paused) {
            setStatus(DeconstructorStatus.PAUSED, false);
            return;
        }
        if (!isNetworkActive()) {
            progressTicks = 0;
            setStatus(DeconstructorStatus.NO_NETWORK, false);
            return;
        }

        int candidateSlot = findProcessableSlot(serverLevel);
        if (candidateSlot < 0) {
            progressTicks = 0;
            activeInputSlot = -1;
            setStatus(diagnoseIdleReason(serverLevel), false);
            return;
        }
        if (candidateSlot != activeInputSlot) {
            activeInputSlot = candidateSlot;
            progressTicks = 0;
        }

        int energyCost = getEnergyPerOperation();
        if (!hasNetworkEnergy(energyCost)) {
            setStatus(DeconstructorStatus.NO_ENERGY, false);
            return;
        }

        int cycleTicks = getCycleTicks();
        progressTicks++;
        setStatus(DeconstructorStatus.WORKING, true);
        if (progressTicks < cycleTicks) {
            return;
        }

        // Complete deconstruction atomically
        ItemStack input = inventory.getItem(candidateSlot);
        DeconstructorRecipeResolver.DeconstructionRecipe recipe =
                DeconstructorRecipeResolver.resolve(serverLevel, input);
        int enchantXp = isXpExtractionUnlocked() ? DeconstructorMath.calculateEnchantmentXp(input) : 0;

        if (recipe == null && enchantXp <= 0) {
            progressTicks = 0;
            setStatus(DeconstructorStatus.UNSUPPORTED, false);
            return;
        }
        int consumeCount = recipe != null ? recipe.requiredInputCount() : 1;
        if (input.getCount() < consumeCount) {
            progressTicks = 0;
            setStatus(DeconstructorStatus.NEED_MORE_INPUT, false);
            return;
        }

        // Compute deterministic material outputs using КПД 25%–50% × durability factor + fractional credits
        List<ItemStack> outputs = new ArrayList<>();
        Map<Identifier, Double> nextCredits = new LinkedHashMap<>();
        if (recipe != null) {
            double yieldRatio =
                    DeconstructorMath.effectiveYieldRatio(
                            getEfficiencyPercent(), DeconstructorMath.durabilityFactor(input));
            for (DeconstructorRecipeResolver.IngredientAmount ing : recipe.ingredients()) {
                Identifier itemId = BuiltInRegistries.ITEM.getKey(ing.item());
                double prevCredit = fractionalCredits.getOrDefault(itemId, 0.0);
                DeconstructorMath.CreditStep step =
                        DeconstructorMath.applyFractionalYield(prevCredit, ing.count(), yieldRatio);
                nextCredits.put(itemId, step.nextCredit());
                int remaining = step.emittedWhole();
                while (remaining > 0) {
                    int maxStack = Math.max(1, ing.item().getDefaultMaxStackSize());
                    int batch = Math.min(remaining, maxStack);
                    outputs.add(new ItemStack(ing.item(), batch));
                    remaining -= batch;
                }
            }
        }

        // Ensure every produced stack fits either in network storage OR the 9-slot overflow buffer before consuming
        // input
        if (!canFitAllOutputs(outputs)) {
            progressTicks = cycleTicks;
            setStatus(DeconstructorStatus.OUTPUT_FULL, false);
            return;
        }

        if (!consumeNetworkEnergy(energyCost)) {
            progressTicks = cycleTicks;
            setStatus(DeconstructorStatus.NO_ENERGY, false);
            return;
        }

        // Commit consumption, fractional credits, material outputs, and XP extraction
        input.shrink(consumeCount);
        if (input.isEmpty()) {
            inventory.setItem(candidateSlot, ItemStack.EMPTY);
        }
        for (var entry : nextCredits.entrySet()) {
            if (entry.getValue() > 1e-6) {
                if (fractionalCredits.size() >= MAX_STORED_CREDITS && !fractionalCredits.containsKey(entry.getKey())) {
                    var oldest = fractionalCredits.keySet().iterator();
                    if (oldest.hasNext()) {
                        oldest.next();
                        oldest.remove();
                    }
                }
                fractionalCredits.put(entry.getKey(), entry.getValue());
            } else {
                fractionalCredits.remove(entry.getKey());
            }
        }

        for (ItemStack out : outputs) {
            deliverOutput(out);
        }

        lastExtractedXp = 0;
        if (enchantXp > 0 && network != null) {
            long insertedXp = network.insertPool(NetworkPoolType.EXPERIENCE, enchantXp);
            lastExtractedXp = (int) Math.min(Integer.MAX_VALUE, insertedXp);
        }

        progressTicks = 0;
        setChanged();
        serverLevel.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.35f, 1.25f);
        syncToClient();
    }

    private int findProcessableSlot(ServerLevel serverLevel) {
        boolean xpUnlocked = isXpExtractionUnlocked();
        for (int slot = 0; slot < INPUT_SLOTS; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty() || stack.is(DeconstructorFeature.NON_DECONSTRUCTABLE)) {
                continue;
            }
            var recipe = DeconstructorRecipeResolver.resolve(serverLevel, stack);
            if (recipe != null && stack.getCount() >= recipe.requiredInputCount()) {
                return slot;
            }
            if (recipe == null && xpUnlocked && DeconstructorMath.calculateEnchantmentXp(stack) > 0) {
                // Only process pure enchanted books/items if network has XP storage capacity
                if (network != null) {
                    ResourceNetwork.PoolSummary xpPool = network.getPoolSummary(NetworkPoolType.EXPERIENCE);
                    if (xpPool.capacity() > xpPool.stored()) {
                        return slot;
                    }
                }
            }
        }
        return -1;
    }

    private DeconstructorStatus diagnoseIdleReason(ServerLevel serverLevel) {
        boolean hasAnyItem = false;
        boolean needsMoreInput = false;
        boolean needsXpUpgrade = false;
        boolean xpUnlocked = isXpExtractionUnlocked();

        for (int slot = 0; slot < INPUT_SLOTS; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            hasAnyItem = true;
            if (stack.is(DeconstructorFeature.NON_DECONSTRUCTABLE)) {
                continue;
            }
            var recipe = DeconstructorRecipeResolver.resolve(serverLevel, stack);
            if (recipe != null && stack.getCount() < recipe.requiredInputCount()) {
                needsMoreInput = true;
            } else if (recipe == null && DeconstructorMath.calculateEnchantmentXp(stack) > 0) {
                if (!xpUnlocked) {
                    needsXpUpgrade = true;
                } else {
                    return DeconstructorStatus.OUTPUT_FULL;
                }
            }
        }
        if (!hasAnyItem) {
            return DeconstructorStatus.IDLE;
        }
        if (needsMoreInput) {
            return DeconstructorStatus.NEED_MORE_INPUT;
        }
        if (needsXpUpgrade) {
            return DeconstructorStatus.NEED_XP_UPGRADE;
        }
        return DeconstructorStatus.UNSUPPORTED;
    }

    private boolean hasNetworkEnergy(int required) {
        if (required <= 0) {
            return true;
        }
        if (network == null) {
            return false;
        }
        ControllerBlockEntity controller = network.getController();
        if (controller == null) {
            return false;
        }
        int ctrlAvail = Math.max(0, controller.getEnergyStorage().getEnergyStored() - CONTROLLER_RESERVE_FE);
        if (ctrlAvail >= required) {
            return true;
        }
        long poolAvail = network.getPoolSummary(NetworkPoolType.ENERGY).stored();
        return ctrlAvail + poolAvail >= required;
    }

    private boolean consumeNetworkEnergy(int required) {
        if (required <= 0) {
            return true;
        }
        if (!hasNetworkEnergy(required) || network == null) {
            return false;
        }
        int remaining = required;
        ControllerBlockEntity controller = network.getController();
        if (controller != null) {
            int ctrlAvail = Math.max(0, controller.getEnergyStorage().getEnergyStored() - CONTROLLER_RESERVE_FE);
            int takeFromCtrl = Math.min(remaining, ctrlAvail);
            if (takeFromCtrl > 0) {
                controller.getEnergyStorage().extractEnergy(takeFromCtrl, false);
                remaining -= takeFromCtrl;
            }
        }
        if (remaining > 0) {
            long takenFromPool = network.extractPool(NetworkPoolType.ENERGY, remaining);
            remaining -= (int) Math.min(remaining, takenFromPool);
        }
        return remaining == 0;
    }

    private boolean canFitAllOutputs(List<ItemStack> outputs) {
        if (outputs.isEmpty()) {
            return true;
        }
        // Simulate insertion into network first, then simulate remaining stacks into a copy of the 9 overflow slots
        List<ItemStack> overflowCopy = new ArrayList<>(OUTPUT_SLOTS);
        for (int i = 0; i < OUTPUT_SLOTS; i++) {
            overflowCopy.add(inventory.getItem(INPUT_SLOTS + i).copy());
        }
        for (ItemStack raw : outputs) {
            ItemStack remainder = raw.copy();
            if (network != null && network.isActive()) {
                remainder = network.insertItem(remainder, true);
            }
            if (!remainder.isEmpty() && !insertIntoBufferCopy(overflowCopy, remainder)) {
                return false;
            }
        }
        return true;
    }

    private static boolean insertIntoBufferCopy(List<ItemStack> slots, ItemStack stack) {
        int remaining = stack.getCount();
        int maxStack = Math.max(1, stack.getMaxStackSize());
        for (ItemStack existing : slots) {
            if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, stack)) {
                int space = maxStack - existing.getCount();
                if (space > 0) {
                    int add = Math.min(space, remaining);
                    existing.grow(add);
                    remaining -= add;
                    if (remaining <= 0) {
                        return true;
                    }
                }
            }
        }
        for (int i = 0; i < slots.size(); i++) {
            if (slots.get(i).isEmpty()) {
                int add = Math.min(maxStack, remaining);
                slots.set(i, stack.copyWithCount(add));
                remaining -= add;
                if (remaining <= 0) {
                    return true;
                }
            }
        }
        return remaining <= 0;
    }

    private void deliverOutput(ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        ItemStack remainder = stack.copy();
        if (network != null && network.isActive()) {
            remainder = network.insertItem(remainder, false);
        }
        if (remainder.isEmpty()) {
            return;
        }
        // Deposit any remainder into 9-slot internal overflow buffer
        int remaining = remainder.getCount();
        int maxStack = Math.max(1, remainder.getMaxStackSize());
        for (int i = 0; i < OUTPUT_SLOTS && remaining > 0; i++) {
            int slot = INPUT_SLOTS + i;
            ItemStack existing = inventory.getItem(slot);
            if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, remainder)) {
                int space = maxStack - existing.getCount();
                if (space > 0) {
                    int add = Math.min(space, remaining);
                    existing.grow(add);
                    remaining -= add;
                }
            }
        }
        for (int i = 0; i < OUTPUT_SLOTS && remaining > 0; i++) {
            int slot = INPUT_SLOTS + i;
            if (inventory.getItem(slot).isEmpty()) {
                int add = Math.min(maxStack, remaining);
                inventory.setItem(slot, remainder.copyWithCount(add));
                remaining -= add;
            }
        }
    }

    private void flushOverflowToNetwork() {
        if (network == null || !network.isActive()) {
            return;
        }
        for (int i = 0; i < OUTPUT_SLOTS; i++) {
            int slot = INPUT_SLOTS + i;
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack remainder = network.insertItem(stack.copy(), false);
            if (remainder.getCount() != stack.getCount()) {
                inventory.setItem(slot, remainder);
                setChanged();
            }
        }
    }

    private void setStatus(DeconstructorStatus nextStatus, boolean activeLight) {
        boolean changed = status != nextStatus;
        status = nextStatus;
        updateActiveState(activeLight);
        if (changed) {
            setChanged();
        }
    }

    private void updateActiveState(boolean active) {
        if (level != null && !level.isClientSide()) {
            BlockState state = getBlockState();
            if (state.hasProperty(QuantumDeconstructorBlock.ACTIVE)
                    && state.getValue(QuantumDeconstructorBlock.ACTIVE) != active) {
                level.setBlock(
                        worldPosition, state.setValue(QuantumDeconstructorBlock.ACTIVE, active), Block.UPDATE_ALL);
            }
        }
    }

    private void syncToClient() {
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) {
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.simple_resource_network.quantum_deconstructor");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new QuantumDeconstructorMenu(containerId, playerInventory, this);
    }

    @Override
    public Level getLevel() {
        return super.getLevel();
    }

    @Override
    public BlockPos getBlockPos() {
        return this.worldPosition;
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
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putBoolean("Paused", paused);
        output.putInt("Progress", progressTicks);
        output.putInt("LastXp", lastExtractedXp);
        for (int i = 0; i < TOTAL_SLOTS; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty()) {
                output.store("Slot" + i, ItemStack.CODEC, stack);
            }
        }
        int creditIdx = 0;
        for (var entry : fractionalCredits.entrySet()) {
            if (entry.getValue() > 1e-6 && creditIdx < MAX_STORED_CREDITS) {
                output.putString("CreditId" + creditIdx, entry.getKey().toString());
                output.putDouble("CreditVal" + creditIdx, entry.getValue());
                creditIdx++;
            }
        }
        output.putInt("CreditCount", creditIdx);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        paused = input.getBooleanOr("Paused", false);
        progressTicks = Math.max(0, input.getIntOr("Progress", 0));
        lastExtractedXp = Math.max(0, input.getIntOr("LastXp", 0));
        for (int i = 0; i < TOTAL_SLOTS; i++) {
            inventory.setItem(i, input.read("Slot" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY));
        }
        fractionalCredits.clear();
        int creditCount = Math.clamp(input.getIntOr("CreditCount", 0), 0, MAX_STORED_CREDITS);
        for (int i = 0; i < creditCount; i++) {
            String rawId = input.getStringOr("CreditId" + i, "");
            double val = input.getDoubleOr("CreditVal" + i, 0.0);
            Identifier id = Identifier.tryParse(rawId);
            if (id != null && val > 1e-6 && val < 1.0) {
                fractionalCredits.put(id, val);
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private final class DeconstructorItemHandler implements ResourceHandler<ItemResource> {
        private final SnapshotJournal<List<ItemStack>> journal =
                new SnapshotJournal<>() {
                    @Override
                    protected List<ItemStack> createSnapshot() {
                        List<ItemStack> copy = new ArrayList<>(TOTAL_SLOTS);
                        for (int i = 0; i < TOTAL_SLOTS; i++) {
                            copy.add(inventory.getItem(i).copy());
                        }
                        return copy;
                    }

                    @Override
                    protected void revertToSnapshot(List<ItemStack> snapshot) {
                        for (int i = 0; i < TOTAL_SLOTS; i++) {
                            inventory.setItem(i, snapshot.get(i).copy());
                        }
                    }

                    @Override
                    protected void onRootCommit(List<ItemStack> snapshot) {
                        setChanged();
                    }
                };

        @Override
        public int size() {
            return TOTAL_SLOTS;
        }

        @Override
        public ItemResource getResource(int slot) {
            if (slot < 0 || slot >= TOTAL_SLOTS) {
                return ItemResource.EMPTY;
            }
            ItemStack stack = inventory.getItem(slot);
            return stack.isEmpty() ? ItemResource.EMPTY : ItemResource.of(stack);
        }

        @Override
        public long getAmountAsLong(int slot) {
            if (slot < 0 || slot >= TOTAL_SLOTS) {
                return 0L;
            }
            return inventory.getItem(slot).getCount();
        }

        @Override
        public long getCapacityAsLong(int slot, ItemResource resource) {
            if (slot < 0 || slot >= TOTAL_SLOTS) {
                return 0L;
            }
            return resource == null || resource.isEmpty() ? 64L : resource.getMaxStackSize();
        }

        @Override
        public boolean isValid(int slot, ItemResource resource) {
            if (slot < 0 || slot >= INPUT_SLOTS || resource == null || resource.isEmpty()) {
                return false;
            }
            if (!(level instanceof ServerLevel serverLevel)) {
                return true;
            }
            return DeconstructorRecipeResolver.canDeconstructItem(
                    serverLevel, resource.toStack(1), isXpExtractionUnlocked());
        }

        @Override
        public int insert(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            if (!isValid(slot, resource) || amount <= 0) {
                return 0;
            }
            ItemStack existing = inventory.getItem(slot);
            int maxStack = Math.max(1, resource.getMaxStackSize());
            if (!existing.isEmpty() && !resource.matches(existing)) {
                return 0;
            }
            int space = maxStack - existing.getCount();
            int accepted = Math.min(amount, space);
            if (accepted <= 0) {
                return 0;
            }
            journal.updateSnapshots(transaction);
            if (existing.isEmpty()) {
                inventory.setItem(slot, resource.toStack(accepted));
            } else {
                existing.grow(accepted);
            }
            return accepted;
        }

        @Override
        public int extract(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            if (slot < INPUT_SLOTS || slot >= TOTAL_SLOTS || resource == null || resource.isEmpty() || amount <= 0) {
                return 0;
            }
            ItemStack existing = inventory.getItem(slot);
            if (existing.isEmpty() || !resource.matches(existing)) {
                return 0;
            }
            int extracted = Math.min(amount, existing.getCount());
            if (extracted <= 0) {
                return 0;
            }
            journal.updateSnapshots(transaction);
            existing.shrink(extracted);
            if (existing.isEmpty()) {
                inventory.setItem(slot, ItemStack.EMPTY);
            }
            return extracted;
        }
    }
}
