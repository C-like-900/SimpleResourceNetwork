package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledCableBlock;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.GasDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gas.GasVaultBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gas.IChemicalStorageHandler;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternResourceEntry;
import io.github.c_like_900.simpleresourcenetwork.menu.CrafterMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.RelayChannel;
import io.github.c_like_900.simpleresourcenetwork.network.RelayChannelSource;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.processing.ProcessingEmitter;
import io.github.c_like_900.simpleresourcenetwork.processing.ProcessingEndpoint;
import io.github.c_like_900.simpleresourcenetwork.processing.ProcessingInteractions;
import io.github.c_like_900.simpleresourcenetwork.processing.ProcessingSequence;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * Pattern Provider (Поставщик шаблонов / Автокрафтер). Holds 27 local crafting patterns; the controller unlocks 9, 18
 * or 27 active slots. Features: - Upfront ingredient reservation into memoryBuffer to eliminate parallel craft race
 * conditions/deadlocks. - Crafting Table recipes: pushes 3x3 items into an adjacent vanilla minecraft:crafter, pulses
 * redstone. - Processing recipes: pushes ingredients into external machines/furnaces. - Craft completion verification:
 * craft step is counted ONLY when the crafted item returns into this provider. - Universal receiving: implements
 * Container and exposes Capabilities.Item.BLOCK.
 */
public class CrafterBlockEntity extends BlockEntity
        implements INetworkNode, MenuProvider, Container, ProcessingEmitter {
    private static final int MAX_PATTERN_SLOTS = 27;
    private static final int INITIAL_PATTERN_SLOTS = 9;
    private static final int RETURN_BUFFER_SLOTS = 9;
    private static final int CRAFTING_GRID_SLOTS = 9;
    private static final int DEFAULT_CRAFT_INTERVAL_TICKS = 40;
    private static final int DEFAULT_TRANSFER_BATCH = 4;
    private static final int CABLE_RECHECK_INTERVAL_TICKS = 40;
    private static final int MAX_CRAFTING_CABLE_NODES = 512;
    private static final int MAX_RESERVED_CYCLES = 16;
    private static final int MAX_RESERVATION_STACKS_PER_PASS = 64;
    private static final int REDSTONE_PULSE_TICKS = 2;
    private static final int OUTPUT_RETRY_TIMEOUT_TICKS = 100;
    private static final int FURNACE_INPUT_SLOT = 0;
    private static final int FURNACE_OUTPUT_SLOT = 2;

    // ContainerData indices and status codes must match CrafterMenu's synchronized values.
    private static final int DATA_PROGRESS = 0;
    private static final int DATA_INTERVAL = 1;
    private static final int DATA_REMAINING = 2;
    private static final int DATA_TOTAL = 3;
    private static final int DATA_STATUS = 4;
    private static final int DATA_PATTERN_CAPACITY = 5;
    private static final int DATA_ENERGY_MODE = 6;
    private static final int DATA_ENERGY_UPGRADE_LEVEL = 7;
    private static final int CONTROLLER_ENERGY_RESERVE_MIN = 100;
    private static final int STATUS_IDLE = 0;
    private static final int STATUS_CRAFTING = 1;
    private static final int STATUS_WAITING_FOR_RESOURCES = 2;
    private static final int STATUS_WAITING_FOR_MACHINE = 3;
    private static final int STATUS_WAITING_FOR_OUTPUT = 4;
    private static final int STATUS_PROCESSING_FAILED = 5;

    private ResourceNetwork network;

    private final ItemStackHandler patternInventory;

    private ItemStackHandler createPatternInventory(int slots) {
        return new ItemStackHandler(slots) {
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
    }

    private final ItemStackHandler returnInventory =
            new ItemStackHandler(RETURN_BUFFER_SLOTS) {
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
    private long partialResourceOutput = 0L;

    // Upfront memory buffers: hold reserved ingredients (items, fluids, gases) for the current job
    private final List<ItemStack> memoryBuffer = new ArrayList<>();
    private final Map<FluidResource, Long> fluidMemoryBuffer = new LinkedHashMap<>();
    private final Map<ChemicalResource, Long> chemicalMemoryBuffer = new LinkedHashMap<>();

    // Status flags
    private boolean itemsLoadedInCrafter = false;
    private boolean waitingForOutput = false;
    private boolean waitingForMachine = false;
    private boolean waitingForResources = false;
    private boolean jobReserved = false;

    // Redstone pulse emission
    private boolean emittingRedstone = false;
    private int redstonePulseTicks = 0;
    private final ProcessingSequence processingSequence = new ProcessingSequence();

    private record ReturnedCredit(int jobId, ItemStack stack) {}

    private record ReturnedFluidCredit(int jobId, FluidResource resource, long amount) {}

    private final List<ReturnedCredit> returnedCredits = new ArrayList<>();
    private final List<ReturnedFluidCredit> returnedFluidCredits = new ArrayList<>();
    // Slot snapshots remain entirely reversible; completion logic runs only on the next server tick.
    private final ReturnTransferJournal returnTransfers = new ReturnTransferJournal();
    private final FluidReturnTransferJournal fluidReturnTransfers = new FluidReturnTransferJournal();

    private final class FluidReturnTransferJournal extends SnapshotJournal<Map<FluidResource, Long>> {
        private Map<FluidResource, Long> inserted = new LinkedHashMap<>();

        @Override
        protected Map<FluidResource, Long> createSnapshot() {
            return new LinkedHashMap<>(inserted);
        }

        @Override
        protected void revertToSnapshot(Map<FluidResource, Long> snapshot) {
            inserted = snapshot;
        }

        @Override
        protected void onRootCommit(Map<FluidResource, Long> initial) {
            inserted.forEach(CrafterBlockEntity.this::queueReturnedFluidCredit);
            inserted.clear();
        }

        void record(FluidResource resource, long amount, TransactionContext transaction) {
            if (resource == null || resource.isEmpty() || amount <= 0L) {
                return;
            }
            updateSnapshots(transaction);
            inserted.merge(resource, amount, Long::sum);
        }
    }

    private final ResourceHandler<FluidResource> fluidReturnHandler =
            new ResourceHandler<>() {
                @Override
                public int size() {
                    return isReturnSinkOnline() ? 1 : 0;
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
                    return isReturnSinkOnline() && slot == 0 ? Integer.MAX_VALUE : 0L;
                }

                @Override
                public boolean isValid(int slot, FluidResource resource) {
                    return isReturnSinkOnline() && slot == 0 && resource != null && !resource.isEmpty();
                }

                @Override
                public int insert(int slot, FluidResource resource, int amount, TransactionContext transaction) {
                    if (!isValid(slot, resource) || amount <= 0) {
                        return 0;
                    }
                    int inserted = network.insertFluid(resource, amount, transaction);
                    if (inserted > 0) {
                        fluidReturnTransfers.record(resource, inserted, transaction);
                    }
                    return inserted;
                }

                @Override
                public int extract(int slot, FluidResource resource, int amount, TransactionContext transaction) {
                    return 0;
                }
            };

    private final IChemicalStorageHandler chemicalReturnHandler =
            new IChemicalStorageHandler() {
                @Override
                public int size() {
                    return isReturnSinkOnline() ? 1 : 0;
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
                    return isReturnSinkOnline() && slot == 0 ? Integer.MAX_VALUE : 0L;
                }

                @Override
                public boolean isValid(int slot, ChemicalResource resource) {
                    return isReturnSinkOnline() && slot == 0 && resource != null && !resource.isEmpty();
                }

                @Override
                public long insert(int slot, ChemicalResource resource, long amount, boolean simulate) {
                    if (!isValid(slot, resource) || amount <= 0L) {
                        return 0L;
                    }
                    long inserted = network.insertChemical(resource, amount, simulate);
                    if (!simulate && inserted > 0L) {
                        creditReturnedChemical(resource, inserted);
                        setChanged();
                    }
                    return inserted;
                }

                @Override
                public long extract(int slot, ChemicalResource resource, long amount, boolean simulate) {
                    return 0L;
                }
            };

    private final class ReturnTransferJournal extends SnapshotJournal<Map<Integer, ItemStack>> {
        private Map<Integer, ItemStack> inserted = new HashMap<>();

        @Override
        protected Map<Integer, ItemStack> createSnapshot() {
            Map<Integer, ItemStack> copy = new HashMap<>();
            inserted.forEach((slot, stack) -> copy.put(slot, stack.copy()));
            return copy;
        }

        @Override
        protected void revertToSnapshot(Map<Integer, ItemStack> snapshot) {
            inserted = snapshot;
        }

        @Override
        protected void onRootCommit(Map<Integer, ItemStack> initial) {
            inserted.values().forEach(CrafterBlockEntity.this::queueReturnedCredit);
            inserted.clear();
        }

        void record(int slot, int change, TransactionContext transaction) {
            updateSnapshots(transaction);
            ItemStack previous = inserted.getOrDefault(slot, ItemStack.EMPTY);
            ItemStack current = getItem(slot);
            if (change > 0 && !current.isEmpty()) {
                int old = ItemStack.isSameItemSameComponents(previous, current) ? previous.getCount() : 0;
                inserted.put(slot, current.copyWithCount(old + change));
            } else if (change < 0 && !previous.isEmpty()) {
                int count = Math.max(0, previous.getCount() + change);
                if (count == 0) {
                    inserted.remove(slot);
                } else {
                    inserted.put(slot, previous.copyWithCount(count));
                }
            }
        }
    }

    private boolean executingProcessingInteraction;
    private int earlyProcessingOutput;
    private long earlyProcessingResourceOutput;
    private CrafterEnergyMode energyMode = CrafterEnergyMode.OFF;

    private final ContainerData energyDataAccess =
            new ContainerData() {
                @Override
                public int get(int index) {
                    return switch (index) {
                        case 0 -> energyMode.id();
                        case 1 -> getEnergyTransferUpgradeLevel();
                        default -> 0;
                    };
                }

                @Override
                public void set(int index, int value) {
                    if (index == 0) {
                        energyMode = CrafterEnergyMode.byId(value);
                    }
                }

                @Override
                public int getCount() {
                    return 2;
                }
            };

    private final ContainerData dataAccess =
            new ContainerData() {
                @Override
                public int get(int index) {
                    return switch (index) {
                        case DATA_PROGRESS -> progress;
                        case DATA_INTERVAL -> getSpeedDelay();
                        case DATA_REMAINING -> remainingCount;
                        case DATA_TOTAL -> totalCount;
                        case DATA_STATUS -> getStatusCode();
                        case DATA_PATTERN_CAPACITY -> getActivePatternSlots();
                        case DATA_ENERGY_MODE -> energyMode.id();
                        case DATA_ENERGY_UPGRADE_LEVEL -> getEnergyTransferUpgradeLevel();
                        default -> 0;
                    };
                }

                @Override
                public void set(int index, int value) {
                    switch (index) {
                        case DATA_PROGRESS -> progress = value;
                        case DATA_REMAINING -> remainingCount = value;
                        case DATA_TOTAL -> totalCount = value;
                        case DATA_ENERGY_MODE -> energyMode = CrafterEnergyMode.byId(value);
                    }
                }

                @Override
                public int getCount() {
                    return CrafterMenu.DATA_COUNT;
                }
            };

    public CrafterBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.CRAFTER.get(), pos, state, MAX_PATTERN_SLOTS);
    }

    protected CrafterBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int patternSlots) {
        super(type, pos, state);
        patternInventory = createPatternInventory(patternSlots);
    }

    protected boolean usesDistributedProcessing() {
        return false;
    }

    protected List<ProcessingEndpoint> getProcessingEndpoints() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return List.of();
        }
        Direction facing = getBlockState().getValue(CrafterBlock.FACING);
        BlockPos target = worldPosition.relative(facing);
        if (!serverLevel.isLoaded(target)) {
            return List.of();
        }
        return List.of(new ProcessingEndpoint(serverLevel, worldPosition, target, facing.getOpposite()));
    }

    private boolean usesOrderedProcessing() {
        return currentJob != null
                && currentJob.isProcessing()
                && (usesDistributedProcessing() || currentJob.hasInteractions());
    }

    @Override
    public void pulseForProcessing() {
        if (level != null && !level.isClientSide()) {
            emittingRedstone = true;
            redstonePulseTicks = REDSTONE_PULSE_TICKS;
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
            for (Direction direction : Direction.values()) {
                level.updateNeighborsAt(worldPosition.relative(direction), getBlockState().getBlock());
            }
        }
    }

    @Override
    public int processingPulseDuration() {
        return REDSTONE_PULSE_TICKS;
    }

    @Override
    public java.util.UUID processingOwner() {
        return java.util.UUID.nameUUIDFromBytes(
                ("srn:"
                                + (level == null ? "unassigned" : level.dimension().identifier())
                                + ":"
                                + worldPosition.asLong())
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** Green routing delegates execution and output collection to the central pattern storage. */
    public boolean isEntangledProcessingProvider() {
        if (level == null || this instanceof RelayChannelSource) {
            return false;
        }
        Direction machineFace = getBlockState().getValue(CrafterBlock.FACING);
        for (Direction side : Direction.values()) {
            BlockPos adjacent = worldPosition.relative(side);
            if (side == machineFace || !level.isLoaded(adjacent)) {
                continue;
            }
            if (level.getBlockState(adjacent).getBlock() instanceof EntangledCableBlock
                    || (level.getBlockEntity(adjacent) instanceof WirelessTransceiverBlockEntity relay
                            && relay.getRelayChannel() == RelayChannel.ENTANGLED)) {
                return true;
            }
        }
        return false;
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
        return controller != null ? controller.getCraftingPatternSlots() : INITIAL_PATTERN_SLOTS;
    }

    public ContainerData getEnergyDataAccess() {
        return energyDataAccess;
    }

    public CrafterEnergyMode getEnergyMode() {
        return energyMode;
    }

    public void setEnergyMode(CrafterEnergyMode mode) {
        CrafterEnergyMode resolved = mode == null ? CrafterEnergyMode.OFF : mode;
        if (this.energyMode != resolved) {
            this.energyMode = resolved;
            setChanged();
        }
    }

    public int getEnergyTransferUpgradeLevel() {
        ControllerBlockEntity controller = activeController();
        return controller == null ? 0 : controller.getCrafterEnergyTransferLevel();
    }

    public int getEnergyTransferRate() {
        ControllerBlockEntity controller = activeController();
        return controller == null ? 0 : controller.getCrafterEnergyTransferRate();
    }

    public boolean isEnergyTransferUnlocked() {
        ControllerBlockEntity controller = activeController();
        return controller != null && controller.isCrafterEnergyTransferUnlocked();
    }

    public boolean cycleEnergyMode() {
        if (level == null || level.isClientSide() || !isEnergyTransferUnlocked()) {
            return false;
        }
        energyMode = energyMode.next();
        setChanged();
        return true;
    }

    @Nullable
    private ControllerBlockEntity activeController() {
        return network != null && network.isActive() ? network.getController() : null;
    }

    protected boolean shouldSupplyEnergyNow() {
        return switch (energyMode) {
            case OFF -> false;
            case ALWAYS -> true;
            case WHILE_WORKING -> isBusy() && !processingSequence.hasFailed();
        };
    }

    private void tickEnergyTransfer() {
        if (!(level instanceof ServerLevel)
                || network == null
                || !network.isActive()
                || Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            return;
        }
        ControllerBlockEntity controller = network.getController();
        if (controller == null || !controller.isCrafterEnergyTransferUnlocked()) {
            return;
        }
        if (!shouldSupplyEnergyNow()) {
            return;
        }
        int ratePerEndpoint = controller.getCrafterEnergyTransferRate();
        if (ratePerEndpoint <= 0) {
            return;
        }
        List<ProcessingEndpoint> endpoints = getProcessingEndpoints();
        if (endpoints.isEmpty()) {
            return;
        }
        Set<NetworkGraph.NodeLocation> suppliedTargets = new HashSet<>();
        for (ProcessingEndpoint endpoint : endpoints) {
            ServerLevel targetLevel = endpoint.level();
            BlockPos targetPos = endpoint.targetPos();
            if (targetLevel == null || targetPos == null || !targetLevel.isLoaded(targetPos)) {
                continue;
            }
            NetworkGraph.NodeLocation targetLocation =
                    new NetworkGraph.NodeLocation(targetLevel.dimension(), targetPos);
            if (!suppliedTargets.add(targetLocation)) {
                continue;
            }
            supplyEnergyToEndpoint(controller, targetLevel, targetPos, endpoint.targetFace(), ratePerEndpoint);
        }
    }

    private void supplyEnergyToEndpoint(
            ControllerBlockEntity controller,
            ServerLevel targetLevel,
            BlockPos targetPos,
            Direction targetFace,
            int maxTransfer) {
        BlockEntity targetBe = targetLevel.getBlockEntity(targetPos);
        // Prevent self-feeding loops back into the same network or batteries read via a StorageBus.
        if (targetBe instanceof INetworkNode node && node.getNetwork() == network) {
            return;
        }
        if (network.isStorageBusEnergyTarget(targetLevel, targetPos)) {
            return;
        }
        EnergyHandler targetEnergy = targetLevel.getCapability(Capabilities.Energy.BLOCK, targetPos, targetFace);
        if (targetEnergy == null && targetFace != null) {
            targetEnergy = targetLevel.getCapability(Capabilities.Energy.BLOCK, targetPos, null);
        }
        if (targetEnergy == null) {
            return;
        }
        int demand;
        try (Transaction simulation = Transaction.openRoot()) {
            demand = Math.min(maxTransfer, targetEnergy.insert(maxTransfer, simulation));
        } catch (RuntimeException ignored) {
            return;
        }
        if (demand <= 0) {
            return;
        }

        int pulledFromPool = (int) Math.min(demand, Math.max(0L, network.extractPool(NetworkPoolType.ENERGY, demand)));
        int remainingDemand = demand - pulledFromPool;
        int pulledFromController = 0;
        if (remainingDemand > 0) {
            int reserve = Math.max(CONTROLLER_ENERGY_RESERVE_MIN, controller.getLastDrain() * 2);
            int available = Math.max(0, controller.getEnergyStorage().getEnergyStored() - reserve);
            int toPull = Math.min(remainingDemand, available);
            if (toPull > 0) {
                pulledFromController = controller.getEnergyStorage().extractEnergy(toPull, false);
            }
        }
        int totalPulled = pulledFromPool + pulledFromController;
        if (totalPulled <= 0) {
            return;
        }

        int delivered = 0;
        try (Transaction commitTx = Transaction.openRoot()) {
            delivered = targetEnergy.insert(totalPulled, commitTx);
            if (delivered > 0) {
                commitTx.commit();
            }
        } catch (RuntimeException ignored) {
            delivered = 0;
        }

        int unaccepted = Math.max(0, totalPulled - delivered);
        if (unaccepted > 0) {
            int toController = Math.min(unaccepted, pulledFromController);
            if (toController > 0) {
                int returned = controller.getEnergyStorage().receiveEnergy(toController, false);
                unaccepted -= returned;
            }
            if (unaccepted > 0) {
                network.insertPool(NetworkPoolType.ENERGY, unaccepted);
            }
        }
    }

    public ItemStackHandler getReturnInventory() {
        return returnInventory;
    }

    private boolean isReturnSinkOnline() {
        return level != null && !level.isClientSide() && !isRemoved() && network != null && network.isActive();
    }

    public ResourceHandler<FluidResource> getFluidReturnHandler(@Nullable Direction side) {
        return fluidReturnHandler;
    }

    public IChemicalStorageHandler getChemicalReturnHandler() {
        return chemicalReturnHandler;
    }

    public long getBufferedFluidAmount(@Nullable FluidResource fluid) {
        return fluid == null || fluid.isEmpty() ? 0L : fluidMemoryBuffer.getOrDefault(fluid, 0L);
    }

    public long getBufferedChemicalAmount(@Nullable ChemicalResource chemical) {
        return chemical == null || chemical.isEmpty() ? 0L : chemicalMemoryBuffer.getOrDefault(chemical, 0L);
    }

    public List<ItemStack> getInputsForDisplay() {
        if (currentJob == null || !currentJob.isValid()) {
            return List.of();
        }
        Map<String, ItemStack> consolidated = new LinkedHashMap<>();
        for (ItemStack ingredient : currentJob.inputs()) {
            if (ingredient != null && !ingredient.isEmpty()) {
                String key =
                        net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(ingredient.getItem()).toString();
                if (consolidated.containsKey(key)) {
                    consolidated.get(key).grow(ingredient.getCount());
                } else {
                    consolidated.put(key, ingredient.copy());
                }
            }
        }
        return new ArrayList<>(consolidated.values());
    }

    public ItemStack getExpectedOutput() {
        if (currentJob == null || !currentJob.isValid()) {
            return ItemStack.EMPTY;
        }
        return ResourceNetwork.representativeOutputStack(currentJob);
    }

    public int getSpeedDelay() {
        if (network != null && network.getController() != null) {
            return network.getController().getCraftingInterval();
        }
        return DEFAULT_CRAFT_INTERVAL_TICKS;
    }

    public int getTransferRate() {
        if (network != null && network.getController() != null) {
            return network.getController().getCraftingStackSize();
        }
        return DEFAULT_TRANSFER_BATCH;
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
        if (currentJob == null || !currentJob.isValid() || remainingCount <= 0) {
            return STATUS_IDLE;
        }
        if (processingSequence.hasFailed()) {
            return STATUS_PROCESSING_FAILED;
        }
        if (waitingForResources) {
            return STATUS_WAITING_FOR_RESOURCES;
        }
        if (waitingForMachine) {
            return STATUS_WAITING_FOR_MACHINE;
        }
        if (waitingForOutput) {
            return STATUS_WAITING_FOR_OUTPUT;
        }
        return STATUS_CRAFTING;
    }

    public record ReferencedPatternRecord(BlockPos sourcePos, ItemStack patternStack) {}

    private final Set<BlockPos> connectedPatternStorages = new HashSet<>();
    private List<PatternStorageBlockEntity> reachablePatternStorages = List.of();
    private boolean craftingCablesDirty = true;
    private int cableCheckCooldown = 0;

    public void invalidateCraftingCables() {
        this.craftingCablesDirty = true;
    }

    public Set<BlockPos> getConnectedPatternStorages() {
        if (level == null) {
            return Collections.emptySet();
        }
        if (craftingCablesDirty || connectedPatternStorages.isEmpty() || --cableCheckCooldown <= 0) {
            cableCheckCooldown = CABLE_RECHECK_INTERVAL_TICKS;
            craftingCablesDirty = false;
            rebuildConnectedPatternStorages();
        }
        return connectedPatternStorages;
    }

    private void rebuildConnectedPatternStorages() {
        connectedPatternStorages.clear();
        if (level == null) {
            return;
        }
        reachablePatternStorages =
                io.github.c_like_900.simpleresourcenetwork.relay.CraftingRelayRoutes.referencedStorages(
                        level, worldPosition);
        for (var storage : reachablePatternStorages) {
            connectedPatternStorages.add(storage.getBlockPos());
        }
    }

    public List<ReferencedPatternRecord> getReferencedPatternRecords() {
        if (level == null) {
            return Collections.emptyList();
        }
        List<ReferencedPatternRecord> list = new ArrayList<>();
        getConnectedPatternStorages();
        for (PatternStorageBlockEntity storage : reachablePatternStorages) {
            if (storage.getLevel() != null
                    && !storage.isRemoved()
                    && storage.getLevel().isLoaded(storage.getBlockPos())) {
                for (int i = 0; i < storage.getInventory().getSlots(); i++) {
                    ItemStack stack = storage.getInventory().getStackInSlot(i);
                    if (stack.is(ModItems.CRAFTING_PATTERN.get())) {
                        PatternData data = CraftingPatternItem.getPatternData(stack);
                        if (data.isValid()) {
                            list.add(new ReferencedPatternRecord(storage.getBlockPos(), stack.copy()));
                        }
                    }
                }
            }
        }
        return list;
    }

    public boolean hasConnectedMachineFor(PatternData pattern) {
        if (level == null || pattern == null) {
            return false;
        }
        if (pattern.isProcessing() && (usesDistributedProcessing() || pattern.hasInteractions())) {
            return !getProcessingEndpoints().isEmpty();
        }
        Direction facing = getBlockState().getValue(CrafterBlock.FACING);
        BlockPos targetPos = worldPosition.relative(facing);
        if (!pattern.isProcessing()) {
            return getConnectedVanillaCrafter(targetPos, facing) != null;
        } else {
            if (!level.isLoaded(targetPos)) {
                return false;
            }
            BlockEntity machineEntity = level.getBlockEntity(targetPos);
            if (machineEntity instanceof AbstractFurnaceBlockEntity
                    || (machineEntity instanceof Container
                            && !(machineEntity instanceof net.minecraft.world.level.block.entity.CrafterBlockEntity))) {
                return true;
            }
            if (level.getCapability(Capabilities.Item.BLOCK, targetPos, facing.getOpposite()) != null
                    || level.getCapability(Capabilities.Item.BLOCK, targetPos, Direction.UP) != null) {
                return true;
            }
            if (pattern.hasFluidOrGas()) {
                return resolveMachineFluidHandler(level, targetPos, facing.getOpposite(), false) != null
                        || resolveMachineChemicalHandler(level, targetPos, facing.getOpposite()) != null;
            }
            return false;
        }
    }

    public List<PatternData> getReferencedPatterns() {
        List<PatternData> list = new ArrayList<>();
        for (ReferencedPatternRecord referencedPattern : getReferencedPatternRecords()) {
            PatternData data = CraftingPatternItem.getPatternData(referencedPattern.patternStack());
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
        if (pattern == null || !pattern.isValid() || isEntangledProcessingProvider()) {
            return false;
        }
        if (!hasConnectedMachineFor(pattern)) {
            return false;
        }
        return hasAvailablePattern(pattern);
    }

    private boolean hasAvailablePattern(PatternData pattern) {
        for (PatternData available : getAvailablePatterns()) {
            if (available.sameRecipe(pattern)) {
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
        if (count <= 0 || pattern == null || !pattern.isValid()) {
            return false;
        }
        if (!hasAvailablePattern(pattern)) {
            return false;
        }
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
        this.fluidMemoryBuffer.clear();
        this.chemicalMemoryBuffer.clear();
        this.resetProcessingSequence();
        this.partialOutputCount = 0;
        this.partialResourceOutput = 0L;

        this.jobReserved = tryReserveUpfront();
        setChanged();
        return true;
    }

    public boolean startCraft(PatternData pattern, int count) {
        return startCraft(0, pattern, count);
    }

    public boolean canExecute(PatternData pattern, int count) {
        if (network == null || !network.isActive() || pattern == null || !pattern.isValid() || count <= 0) {
            return false;
        }
        if (!hasAvailablePattern(pattern)) {
            return false;
        }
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
            int requiredCount = entry.getValue();
            ItemStack extracted = network.extractItem(sample, requiredCount, true);
            if (extracted.getCount() < requiredCount) {
                return false;
            }
        }
        if (pattern.hasResourceInputs()) {
            Map<FluidResource, Long> neededFluids = new LinkedHashMap<>();
            Map<ChemicalResource, Long> neededChemicals = new LinkedHashMap<>();
            collectResourceInputs(pattern, count, neededFluids, neededChemicals);
            for (Map.Entry<FluidResource, Long> entry : neededFluids.entrySet()) {
                if (extractFluidFromNetwork(entry.getKey(), entry.getValue(), true) < entry.getValue()) {
                    return false;
                }
            }
            for (Map.Entry<ChemicalResource, Long> entry : neededChemicals.entrySet()) {
                if (network.extractChemical(entry.getKey(), entry.getValue(), true) < entry.getValue()) {
                    return false;
                }
            }
        }
        return true;
    }

    public boolean canExecute(PatternData pattern) {
        return canExecute(pattern, 1);
    }

    /**
     * Reserves/buffers ingredients from the network for ongoing crafting. Buffers up to 16 cycles (or remainingCount)
     * at a time. Returns true if memoryBuffer contains at least 1 cycle's worth of ingredients.
     */
    public boolean tryReserveUpfront() {
        if (currentJob == null || !currentJob.isValid() || remainingCount <= 0) {
            return false;
        }
        if (network == null || !network.isActive()) {
            return false;
        }
        if (!hasAvailablePattern(currentJob)) {
            return false;
        }

        // 1. If buffer already has enough for at least 1 cycle, we are ready!
        if (hasBufferedIngredientsForOneCycle()) {
            this.waitingForResources = false;
            return true;
        }

        // 2. Calculate needed inputs for 1 craft cycle
        Map<ItemResource, Integer> neededPerCycle = new LinkedHashMap<>();
        for (ItemStack input : currentJob.inputs()) {
            if (input != null && !input.isEmpty()) {
                ItemResource key = ItemResource.of(input);
                neededPerCycle.put(key, neededPerCycle.getOrDefault(key, 0) + input.getCount());
            }
        }
        Map<FluidResource, Long> neededFluidsPerCycle = new LinkedHashMap<>();
        Map<ChemicalResource, Long> neededChemicalsPerCycle = new LinkedHashMap<>();
        if (currentJob.hasResourceInputs()) {
            collectResourceInputs(currentJob, 1, neededFluidsPerCycle, neededChemicalsPerCycle);
        }

        // 3. Verify if network can provide at least enough for 1 cycle (including what's already in buffers)
        for (Map.Entry<ItemResource, Integer> entry : neededPerCycle.entrySet()) {
            ItemStack sample = entry.getKey().toStack();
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
        for (Map.Entry<FluidResource, Long> entry : neededFluidsPerCycle.entrySet()) {
            long inBuf = fluidMemoryBuffer.getOrDefault(entry.getKey(), 0L);
            long deficitForOne = Math.max(0L, entry.getValue() - inBuf);
            if (deficitForOne > 0L && extractFluidFromNetwork(entry.getKey(), deficitForOne, true) < deficitForOne) {
                this.waitingForResources = true;
                return false;
            }
        }
        for (Map.Entry<ChemicalResource, Long> entry : neededChemicalsPerCycle.entrySet()) {
            long inBuf = chemicalMemoryBuffer.getOrDefault(entry.getKey(), 0L);
            long deficitForOne = Math.max(0L, entry.getValue() - inBuf);
            if (deficitForOne > 0L && network.extractChemical(entry.getKey(), deficitForOne, true) < deficitForOne) {
                this.waitingForResources = true;
                return false;
            }
        }

        // 4. Network has enough for at least 1 cycle. Fetch a batch (up to 16 cycles or remainingCount)
        this.waitingForResources = false;
        int targetCycles = usesOrderedProcessing() ? 1 : Math.min(remainingCount, MAX_RESERVED_CYCLES);
        int reservationBatches = 0;
        for (Map.Entry<ItemResource, Integer> entry : neededPerCycle.entrySet()) {
            ItemStack sample = entry.getKey().toStack();
            int neededTarget = entry.getValue() * targetCycles;
            int inBuf = countInBufferedMemory(sample);
            int toExtract = Math.max(0, neededTarget - inBuf);

            while (toExtract > 0 && reservationBatches < MAX_RESERVATION_STACKS_PER_PASS) {
                reservationBatches++;
                int batch = Math.min(toExtract, sample.getMaxStackSize());
                ItemStack extracted = network.extractItem(sample, batch, false);
                if (extracted.isEmpty()) {
                    break;
                }
                memoryBuffer.add(extracted);
                if (currentJobId > 0 && network != null) {
                    network.recordResourceTakenForJob(currentJobId, extracted, extracted.getCount());
                }
                toExtract -= extracted.getCount();
            }
        }
        for (Map.Entry<FluidResource, Long> entry : neededFluidsPerCycle.entrySet()) {
            long neededTarget = entry.getValue() * (long) targetCycles;
            long inBuf = fluidMemoryBuffer.getOrDefault(entry.getKey(), 0L);
            long toExtract = Math.max(0L, neededTarget - inBuf);
            if (toExtract > 0L) {
                long extracted = extractFluidFromNetwork(entry.getKey(), toExtract, false);
                if (extracted > 0L) {
                    fluidMemoryBuffer.merge(entry.getKey(), extracted, Long::sum);
                }
            }
        }
        for (Map.Entry<ChemicalResource, Long> entry : neededChemicalsPerCycle.entrySet()) {
            long neededTarget = entry.getValue() * (long) targetCycles;
            long inBuf = chemicalMemoryBuffer.getOrDefault(entry.getKey(), 0L);
            long toExtract = Math.max(0L, neededTarget - inBuf);
            if (toExtract > 0L) {
                long extracted = network.extractChemical(entry.getKey(), toExtract, false);
                if (extracted > 0L) {
                    chemicalMemoryBuffer.merge(entry.getKey(), extracted, Long::sum);
                }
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
        if (memoryBuffer.isEmpty() && fluidMemoryBuffer.isEmpty() && chemicalMemoryBuffer.isEmpty()) {
            return;
        }
        for (ItemStack st : memoryBuffer) {
            if (st != null && !st.isEmpty()) {
                if (network != null && network.isActive()) {
                    ItemStack remainder = network.insertItem(st, false);
                    if (!remainder.isEmpty() && level != null) {
                        Containers.dropItemStack(
                                level,
                                worldPosition.getX() + 0.5,
                                worldPosition.getY() + 1.0,
                                worldPosition.getZ() + 0.5,
                                remainder);
                    }
                } else if (level != null) {
                    Containers.dropItemStack(
                            level,
                            worldPosition.getX() + 0.5,
                            worldPosition.getY() + 1.0,
                            worldPosition.getZ() + 0.5,
                            st);
                }
            }
        }
        memoryBuffer.clear();
        if (network != null && network.isActive()) {
            for (Map.Entry<FluidResource, Long> entry : fluidMemoryBuffer.entrySet()) {
                if (entry.getValue() > 0L) {
                    insertFluidIntoNetwork(entry.getKey(), entry.getValue());
                }
            }
            for (Map.Entry<ChemicalResource, Long> entry : chemicalMemoryBuffer.entrySet()) {
                if (entry.getValue() > 0L) {
                    network.insertChemical(entry.getKey(), entry.getValue(), false);
                }
            }
        }
        fluidMemoryBuffer.clear();
        chemicalMemoryBuffer.clear();
        setChanged();
    }

    private void clearItemsFromVanillaCrafter() {
        if (level == null || !itemsLoadedInCrafter) {
            return;
        }
        Direction facing = getBlockState().getValue(CrafterBlock.FACING);
        net.minecraft.world.level.block.entity.CrafterBlockEntity vanillaCrafter =
                getConnectedVanillaCrafter(worldPosition.relative(facing), facing);
        if (vanillaCrafter != null) {
            for (int i = 0; i < vanillaCrafter.getContainerSize(); i++) {
                ItemStack st = vanillaCrafter.getItem(i);
                if (!st.isEmpty()) {
                    if (network != null && network.isActive()) {
                        ItemStack remainder = network.insertItem(st, false);
                        vanillaCrafter.setItem(i, remainder);
                    }
                }
            }
            vanillaCrafter.setChanged();
        }
        itemsLoadedInCrafter = false;
    }

    private void advanceQueue() {
        resetProcessingSequence();
        clearItemsFromVanillaCrafter();
        returnMemoryBufferToNetwork();
        this.partialOutputCount = 0;
        this.partialResourceOutput = 0L;
        if (!jobQueue.isEmpty()) {
            QueuedCraft chosen = null;
            Iterator<QueuedCraft> it = jobQueue.iterator();
            while (it.hasNext()) {
                QueuedCraft queuedCraft = it.next();
                if (canExecute(queuedCraft.pattern(), 1)) {
                    chosen = queuedCraft;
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
            fluidMemoryBuffer.clear();
            chemicalMemoryBuffer.clear();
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
            fluidMemoryBuffer.clear();
            chemicalMemoryBuffer.clear();
            lastSentInput = ItemStack.EMPTY;
            jobReserved = false;
        }
        setChanged();
    }

    public void cancelCraft() {
        resetProcessingSequence();
        clearItemsFromVanillaCrafter();
        returnMemoryBufferToNetwork();
        this.partialOutputCount = 0;
        this.partialResourceOutput = 0L;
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
        if (jobQueue.removeIf(queuedCraft -> queuedCraft.jobId() == jobId)) {
            setChanged();
        }
        if (currentJobId == jobId) {
            resetProcessingSequence();
            clearItemsFromVanillaCrafter();
            returnMemoryBufferToNetwork();
            this.jobReserved = false;
            advanceQueue();
            setChanged();
        }
    }

    public void dropContents() {
        if (level == null) {
            return;
        }
        clearItemsFromVanillaCrafter();
        returnMemoryBufferToNetwork();
        for (int i = 0; i < patternInventory.getSlots(); i++) {
            ItemStack stack = patternInventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(
                        level,
                        worldPosition.getX() + 0.5,
                        worldPosition.getY() + 0.5,
                        worldPosition.getZ() + 0.5,
                        stack);
                patternInventory.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
        for (int i = 0; i < returnInventory.getSlots(); i++) {
            ItemStack stack = returnInventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(
                        level,
                        worldPosition.getX() + 0.5,
                        worldPosition.getY() + 0.5,
                        worldPosition.getZ() + 0.5,
                        stack);
                returnInventory.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    private boolean matchesReq(ItemStack bufferStack, ItemStack requiredInput) {
        if (bufferStack == null || bufferStack.isEmpty() || requiredInput == null || requiredInput.isEmpty()) {
            return false;
        }
        return ItemStack.isSameItemSameComponents(bufferStack, requiredInput);
    }

    private int countInBufferedMemory(ItemStack requiredInput) {
        if (requiredInput == null || requiredInput.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (ItemStack st : memoryBuffer) {
            if (matchesReq(st, requiredInput)) {
                total += st.getCount();
            }
        }
        return total;
    }

    private boolean hasBufferedIngredientsForOneCycle() {
        if (currentJob == null || !currentJob.isValid()) {
            return false;
        }
        Map<ItemResource, Integer> neededPerCycle = new HashMap<>();
        for (ItemStack input : currentJob.inputs()) {
            if (input != null && !input.isEmpty()) {
                ItemResource resource = ItemResource.of(input);
                neededPerCycle.put(resource, neededPerCycle.getOrDefault(resource, 0) + input.getCount());
            }
        }
        for (Map.Entry<ItemResource, Integer> entry : neededPerCycle.entrySet()) {
            ItemStack sample = entry.getKey().toStack();
            if (countInBufferedMemory(sample) < entry.getValue()) {
                return false;
            }
        }
        if (currentJob.hasResourceInputs()) {
            Map<FluidResource, Long> neededFluids = new LinkedHashMap<>();
            Map<ChemicalResource, Long> neededChemicals = new LinkedHashMap<>();
            collectResourceInputs(currentJob, 1, neededFluids, neededChemicals);
            for (Map.Entry<FluidResource, Long> entry : neededFluids.entrySet()) {
                if (fluidMemoryBuffer.getOrDefault(entry.getKey(), 0L) < entry.getValue()) {
                    return false;
                }
            }
            for (Map.Entry<ChemicalResource, Long> entry : neededChemicals.entrySet()) {
                if (chemicalMemoryBuffer.getOrDefault(entry.getKey(), 0L) < entry.getValue()) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean isAllMemoryBuffersEmpty() {
        return memoryBuffer.isEmpty() && fluidMemoryBuffer.isEmpty() && chemicalMemoryBuffer.isEmpty();
    }

    private static void collectResourceInputs(
            PatternData pattern,
            int cycles,
            Map<FluidResource, Long> fluidsOut,
            Map<ChemicalResource, Long> chemicalsOut) {
        if (pattern == null || cycles <= 0) {
            return;
        }
        for (PatternResourceEntry entry : pattern.resourceInputs()) {
            if (entry == null) {
                continue;
            }
            long amount = entry.amount() * (long) cycles;
            if (entry.kind() == PatternResourceEntry.Kind.FLUID) {
                FluidResource fluid = entry.toFluidResource();
                if (fluid != null && !fluid.isEmpty()) {
                    fluidsOut.merge(fluid, amount, Long::sum);
                }
            } else {
                ChemicalResource gas = entry.toChemicalResource();
                if (gas != null && !gas.isEmpty()) {
                    chemicalsOut.merge(gas, amount, Long::sum);
                }
            }
        }
    }

    private long extractFluidFromNetwork(FluidResource fluid, long amount, boolean simulate) {
        if (network == null || !network.isActive() || fluid == null || fluid.isEmpty() || amount <= 0L) {
            return 0L;
        }
        long total = 0L;
        long remaining = amount;
        try (Transaction tx = Transaction.openRoot()) {
            while (remaining > 0L) {
                int req = (int) Math.min(remaining, Integer.MAX_VALUE);
                int moved = network.extractFluid(fluid, req, tx);
                if (moved <= 0) {
                    break;
                }
                total += moved;
                remaining -= moved;
            }
            if (!simulate && total > 0L) {
                tx.commit();
            }
        } catch (RuntimeException ignored) {
            return 0L;
        }
        return total;
    }

    private long insertFluidIntoNetwork(FluidResource fluid, long amount) {
        if (network == null || !network.isActive() || fluid == null || fluid.isEmpty() || amount <= 0L) {
            return 0L;
        }
        long total = 0L;
        long remaining = amount;
        try (Transaction tx = Transaction.openRoot()) {
            while (remaining > 0L) {
                int req = (int) Math.min(remaining, Integer.MAX_VALUE);
                int moved = network.insertFluid(fluid, req, tx);
                if (moved <= 0) {
                    break;
                }
                total += moved;
                remaining -= moved;
            }
            if (total > 0L) {
                tx.commit();
            }
        } catch (RuntimeException ignored) {
            return 0L;
        }
        return total;
    }

    private @Nullable ResourceHandler<FluidResource> resolveMachineFluidHandler(
            Level targetLevel, BlockPos targetPos, @Nullable Direction preferredSide, boolean forExtract) {
        if (targetLevel == null || !targetLevel.isLoaded(targetPos)) {
            return null;
        }
        BlockEntity targetBe = targetLevel.getBlockEntity(targetPos);
        if (targetBe instanceof INetworkNode node && node.getNetwork() == this.network) {
            return null;
        }
        Direction fallback = forExtract ? Direction.DOWN : Direction.UP;
        Direction[] sides = new Direction[] {preferredSide, fallback, null};
        for (Direction side : sides) {
            ResourceHandler<FluidResource> handler =
                    targetLevel.getCapability(Capabilities.Fluid.BLOCK, targetPos, side);
            if (handler != null) {
                return handler;
            }
        }
        return null;
    }

    private @Nullable IChemicalStorageHandler resolveMachineChemicalHandler(
            Level targetLevel, BlockPos targetPos, @Nullable Direction preferredSide) {
        if (targetLevel == null || !targetLevel.isLoaded(targetPos)) {
            return null;
        }
        BlockEntity targetBe = targetLevel.getBlockEntity(targetPos);
        if (targetBe instanceof INetworkNode node && node.getNetwork() == this.network) {
            return null;
        }
        if (targetBe instanceof GasDrawerBlockEntity drawer) {
            return drawer.getChemicalHandler();
        }
        if (targetBe instanceof GasVaultBlockEntity vault) {
            return vault.getChemicalHandler();
        }
        if (targetBe instanceof InterfaceBlockEntity iface) {
            return iface.getChemicalHandler();
        }
        if (targetBe instanceof CrafterBlockEntity otherCrafter) {
            return otherCrafter.getChemicalReturnHandler();
        }
        Direction[] sides = new Direction[] {preferredSide, Direction.UP, Direction.DOWN, null};
        for (Direction side : sides) {
            IChemicalStorageHandler handler = MekanismChemicalBridge.getBlockHandler(targetLevel, targetPos, side);
            if (handler != null) {
                return handler;
            }
        }
        return null;
    }

    private long tryInsertFluidIntoMachine(
            Level targetLevel,
            BlockPos targetPos,
            @Nullable Direction preferredSide,
            FluidResource fluid,
            long amount,
            boolean simulate) {
        if (fluid == null || fluid.isEmpty() || amount <= 0L) {
            return 0L;
        }
        ResourceHandler<FluidResource> handler =
                resolveMachineFluidHandler(targetLevel, targetPos, preferredSide, false);
        if (handler == null) {
            return 0L;
        }
        long total = 0L;
        long remaining = amount;
        try (Transaction tx = Transaction.openRoot()) {
            for (int slot = 0, size = handler.size(); slot < size && remaining > 0L; slot++) {
                int req = (int) Math.min(remaining, Integer.MAX_VALUE);
                int moved = handler.insert(slot, fluid, req, tx);
                if (moved > 0) {
                    total += moved;
                    remaining -= moved;
                }
            }
            if (!simulate && total > 0L) {
                tx.commit();
            }
        } catch (RuntimeException ignored) {
            return 0L;
        }
        return total;
    }

    private long tryInsertChemicalIntoMachine(
            Level targetLevel,
            BlockPos targetPos,
            @Nullable Direction preferredSide,
            ChemicalResource gas,
            long amount,
            boolean simulate) {
        if (gas == null || gas.isEmpty() || amount <= 0L) {
            return 0L;
        }
        IChemicalStorageHandler handler = resolveMachineChemicalHandler(targetLevel, targetPos, preferredSide);
        if (handler == null) {
            return 0L;
        }
        try {
            return MekanismChemicalBridge.insertAcrossSlots(handler, gas, amount, simulate);
        } catch (RuntimeException ignored) {
            return 0L;
        }
    }

    private void deductBufferedFluid(FluidResource fluid, long amount) {
        long cur = fluidMemoryBuffer.getOrDefault(fluid, 0L);
        long rem = cur - amount;
        if (rem <= 0L) {
            fluidMemoryBuffer.remove(fluid);
        } else {
            fluidMemoryBuffer.put(fluid, rem);
        }
    }

    private void deductBufferedChemical(ChemicalResource gas, long amount) {
        long cur = chemicalMemoryBuffer.getOrDefault(gas, 0L);
        long rem = cur - amount;
        if (rem <= 0L) {
            chemicalMemoryBuffer.remove(gas);
        } else {
            chemicalMemoryBuffer.put(gas, rem);
        }
    }

    private boolean hasInBufferedMemory(ItemStack requiredInput, int count) {
        return countInBufferedMemory(requiredInput) >= count;
    }

    private ItemStack takeFromBufferedMemory(ItemStack requiredInput, int count) {
        int needed = count;
        ItemStack result = ItemStack.EMPTY;
        Iterator<ItemStack> it = memoryBuffer.iterator();
        while (it.hasNext() && needed > 0) {
            ItemStack st = it.next();
            if (matchesReq(st, requiredInput)) {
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
        if (jobQueue.isEmpty()) {
            return false;
        }
        Iterator<QueuedCraft> it = jobQueue.iterator();
        QueuedCraft readyCraft = null;
        while (it.hasNext()) {
            QueuedCraft queuedCraft = it.next();
            if (canExecute(queuedCraft.pattern(), 1)) {
                readyCraft = queuedCraft;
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

    private net.minecraft.world.level.block.entity.CrafterBlockEntity getConnectedVanillaCrafter(
            BlockPos targetPos, Direction facing) {
        if (level == null) {
            return null;
        }
        BlockEntity machineEntity = level.isLoaded(targetPos) ? level.getBlockEntity(targetPos) : null;
        if (machineEntity instanceof net.minecraft.world.level.block.entity.CrafterBlockEntity vc) {
            return vc;
        }
        for (Direction direction : Direction.values()) {
            if (direction != facing) {
                BlockPos neighbor = worldPosition.relative(direction);
                if (!level.isLoaded(neighbor)) {
                    continue;
                }
                BlockEntity adjBe = level.getBlockEntity(neighbor);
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
                    ItemStack remainder = network.insertItem(inSlot, false);
                    crafter.setItem(i, remainder);
                    if (!remainder.isEmpty()) {
                        return false;
                    }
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
        if (stack.isEmpty() || currentJob == null || !currentJob.isValid()) {
            return false;
        }

        if (ItemStack.isSameItemSameComponents(stack, currentJob.output())
                || (currentJob.output().isComponentsPatchEmpty() && stack.is(currentJob.output().getItem()))) {
            return true;
        }
        for (ItemStack output : currentJob.outputs()) {
            if (ItemStack.isSameItemSameComponents(stack, output)
                    || (output.isComponentsPatchEmpty() && stack.is(output.getItem()))) {
                return true;
            }
        }

        for (ItemStack ingredient : currentJob.inputs()) {
            if (ingredient != null && !ingredient.isEmpty()) {
                var template = ingredient.getItem().getCraftingRemainder();
                if (template != null) {
                    ItemStack remainder = template.create();
                    if (!remainder.isEmpty()
                            && (ItemStack.isSameItemSameComponents(stack, remainder)
                                    || (remainder.isComponentsPatchEmpty() && stack.is(remainder.getItem())))) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private void vacuumVanillaCrafterOutputs(net.minecraft.world.level.block.entity.CrafterBlockEntity vanillaCrafter) {
        if (level == null || currentJob == null || !currentJob.isValid()) {
            return;
        }
        BlockPos crafterPos = vanillaCrafter.getBlockPos();
        Direction front = vanillaCrafter.getBlockState().getValue(BlockStateProperties.ORIENTATION).front();
        BlockPos frontPos = crafterPos.relative(front);

        // Targeted search strictly in front of this specific vanilla crafter (+0.15 margin) to prevent stealing
        // neighbor outputs
        AABB searchBox =
                new AABB(
                                Math.min(crafterPos.getX(), frontPos.getX()),
                                Math.min(crafterPos.getY(), frontPos.getY()),
                                Math.min(crafterPos.getZ(), frontPos.getZ()),
                                Math.max(crafterPos.getX() + 1, frontPos.getX() + 1),
                                Math.max(crafterPos.getY() + 1, frontPos.getY() + 1),
                                Math.max(crafterPos.getZ() + 1, frontPos.getZ() + 1))
                        .inflate(0.15);

        List<ItemEntity> nearbyItems = level.getEntitiesOfClass(ItemEntity.class, searchBox);
        for (ItemEntity itemEntity : nearbyItems) {
            if (currentJob == null || !currentJob.isValid()) {
                break;
            }
            if (!itemEntity.isAlive()) {
                continue;
            }
            ItemStack stack = itemEntity.getItem();
            if (stack.isEmpty()) {
                continue;
            }

            if (isCraftOutputOrByproduct(stack)) {
                ItemStack toInsert = stack.copy();
                ItemStack remainder = receiveCraftedOutput(toInsert);
                if (remainder.isEmpty()) {
                    itemEntity.discard();
                } else {
                    itemEntity.setItem(remainder);
                }
                level.playSound(
                        null,
                        crafterPos,
                        SoundEvents.ITEM_PICKUP,
                        SoundSource.BLOCKS,
                        0.25F,
                        (level.getRandom().nextFloat() - level.getRandom().nextFloat()) * 0.2F + 1.0F);
            }
        }
    }

    private void checkFrontContainerOutputs(net.minecraft.world.level.block.entity.CrafterBlockEntity vanillaCrafter) {
        if (level == null || currentJob == null || !currentJob.isValid()) {
            return;
        }
        BlockPos crafterPos = vanillaCrafter.getBlockPos();
        Direction front = vanillaCrafter.getBlockState().getValue(BlockStateProperties.ORIENTATION).front();
        BlockPos frontPos = crafterPos.relative(front);

        if (frontPos.equals(worldPosition) || !level.isLoaded(frontPos)) {
            return;
        }

        BlockEntity machineEntity = level.getBlockEntity(frontPos);
        if (machineEntity == null) {
            return;
        }

        // 1. NeoForge Capabilities.Item.BLOCK
        ResourceHandler<ItemResource> handler =
                level.getCapability(Capabilities.Item.BLOCK, frontPos, front.getOpposite());
        if (handler != null) {
            for (int slot = 0; slot < handler.size(); slot++) {
                if (currentJob == null || !currentJob.isValid()) {
                    break;
                }
                ItemResource resource = handler.getResource(slot);
                if (resource == null || resource.isEmpty()) {
                    continue;
                }
                ItemStack sample = ItemUtil.getStack(handler, slot);
                if (sample.isEmpty() || !isCraftOutputOrByproduct(sample)) {
                    continue;
                }

                int toExtract = sample.getCount();
                int extractedAmount = 0;
                try (Transaction transaction = Transaction.openRoot()) {
                    extractedAmount = handler.extract(slot, resource, toExtract, transaction);
                    if (extractedAmount > 0) {
                        transaction.commit();
                    }
                }
                if (extractedAmount > 0) {
                    ItemStack extracted = resource.toStack(extractedAmount);
                    ItemStack remainder = receiveCraftedOutput(extracted);
                    if (!remainder.isEmpty()) {
                        try (Transaction transaction = Transaction.openRoot()) {
                            handler.insert(slot, ItemResource.of(remainder), remainder.getCount(), transaction);
                            transaction.commit();
                        }
                    }
                }
            }
            return;
        }

        // 2. Generic Container fallback (Chest, Barrel, Hopper, etc.)
        if (machineEntity instanceof Container container
                && !(machineEntity instanceof net.minecraft.world.level.block.entity.CrafterBlockEntity)) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                if (currentJob == null || !currentJob.isValid()) {
                    break;
                }
                ItemStack inSlot = container.getItem(slot);
                if (!inSlot.isEmpty() && isCraftOutputOrByproduct(inSlot)) {
                    ItemStack extracted = container.removeItem(slot, inSlot.getCount());
                    if (!extracted.isEmpty()) {
                        container.setChanged();
                        ItemStack remainder = receiveCraftedOutput(extracted);
                        if (!remainder.isEmpty()) {
                            container.setItem(slot, remainder);
                            container.setChanged();
                        }
                    }
                }
            }
        }
    }

    private boolean pushRecipeToVanillaCrafter(
            net.minecraft.world.level.block.entity.CrafterBlockEntity crafter, List<ItemStack> inputs) {
        int limit = Math.min(CRAFTING_GRID_SLOTS, inputs.size());
        Map<Item, Integer> totalNeeded = new HashMap<>();
        for (int slot = 0; slot < limit; slot++) {
            ItemStack requiredInput = inputs.get(slot);
            if (requiredInput != null && !requiredInput.isEmpty()) {
                totalNeeded.put(
                        requiredInput.getItem(),
                        totalNeeded.getOrDefault(requiredInput.getItem(), 0) + requiredInput.getCount());
            }
        }

        for (Map.Entry<Item, Integer> entry : totalNeeded.entrySet()) {
            ItemStack sample = new ItemStack(entry.getKey());
            if (countInBufferedMemory(sample) < entry.getValue()) {
                return false;
            }
        }

        for (int slot = 0; slot < limit; slot++) {
            ItemStack requiredInput = inputs.get(slot);
            if (requiredInput != null && !requiredInput.isEmpty()) {
                ItemStack taken = takeFromBufferedMemory(requiredInput, requiredInput.getCount());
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
        this.redstonePulseTicks = REDSTONE_PULSE_TICKS;
        if (level != null) {
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
            level.updateNeighborsAt(targetPos, getBlockState().getBlock());
            for (Direction direction : Direction.values()) {
                level.updateNeighborsAt(worldPosition.relative(direction), getBlockState().getBlock());
            }
        }
    }

    private int tryInsertIntoMachine(BlockPos targetPos, Direction facing, ItemStack input, boolean simulate) {
        if (level == null || input.isEmpty() || !level.isLoaded(targetPos)) {
            return 0;
        }
        BlockEntity machineEntity = level.getBlockEntity(targetPos);

        // 1. Vanilla Furnace direct check (Slot 0 is input)
        if (machineEntity instanceof AbstractFurnaceBlockEntity furnace) {
            ItemStack furnaceInput = furnace.getItem(FURNACE_INPUT_SLOT);
            if (furnaceInput.isEmpty()) {
                int toInsert = Math.min(input.getCount(), input.getMaxStackSize());
                if (!simulate) {
                    furnace.setItem(FURNACE_INPUT_SLOT, input.copyWithCount(toInsert));
                    furnace.setChanged();
                }
                return toInsert;
            } else if (ItemStack.isSameItemSameComponents(furnaceInput, input)) {
                int space = furnaceInput.getMaxStackSize() - furnaceInput.getCount();
                int toInsert = Math.min(input.getCount(), space);
                if (toInsert > 0) {
                    if (!simulate) {
                        furnaceInput.grow(toInsert);
                        furnace.setChanged();
                    }
                    return toInsert;
                }
            }
            return 0;
        }

        // 2. NeoForge Capabilities.Item.BLOCK
        Direction[] facesToTry = new Direction[] {facing.getOpposite(), Direction.UP, null};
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
        if (machineEntity instanceof Container container
                && !(machineEntity instanceof net.minecraft.world.level.block.entity.CrafterBlockEntity)) {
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
        if (level == null || currentJob == null || !currentJob.isValid() || isAllMemoryBuffersEmpty()) {
            return false;
        }

        // Calculate how many craft batches we can push based on getTransferRate()
        int totalInputsPerCraft = 0;
        for (ItemStack ingredient : currentJob.inputs()) {
            if (ingredient != null && !ingredient.isEmpty()) {
                totalInputsPerCraft += ingredient.getCount();
            }
        }
        int maxBatches =
                totalInputsPerCraft > 0
                        ? Math.max(1, getTransferRate() / totalInputsPerCraft)
                        : Math.max(1, Math.min(MAX_RESERVED_CYCLES, getTransferRate()));

        Map<FluidResource, Long> fluidsPerCycle = new LinkedHashMap<>();
        Map<ChemicalResource, Long> chemicalsPerCycle = new LinkedHashMap<>();
        if (currentJob.hasResourceInputs()) {
            collectResourceInputs(currentJob, 1, fluidsPerCycle, chemicalsPerCycle);
        }

        int batchesPushed = 0;
        while (batchesPushed < maxBatches) {
            // 1. Check if buffers have at least 1 craft's inputs (items + fluids + gases)
            if (!hasBufferedIngredientsForOneCycle()) {
                break;
            }

            // 2. Simulate insertion of all inputs for this craft set
            boolean canAcceptAll = true;
            for (ItemStack ingredient : currentJob.inputs()) {
                if (ingredient != null && !ingredient.isEmpty()) {
                    if (tryInsertIntoMachine(targetPos, facing, ingredient, true) < ingredient.getCount()) {
                        canAcceptAll = false;
                        break;
                    }
                }
            }
            if (canAcceptAll) {
                for (Map.Entry<FluidResource, Long> entry : fluidsPerCycle.entrySet()) {
                    if (tryInsertFluidIntoMachine(
                                    level, targetPos, facing.getOpposite(), entry.getKey(), entry.getValue(), true)
                            < entry.getValue()) {
                        canAcceptAll = false;
                        break;
                    }
                }
            }
            if (canAcceptAll) {
                for (Map.Entry<ChemicalResource, Long> entry : chemicalsPerCycle.entrySet()) {
                    if (tryInsertChemicalIntoMachine(
                                    level, targetPos, facing.getOpposite(), entry.getKey(), entry.getValue(), true)
                            < entry.getValue()) {
                        canAcceptAll = false;
                        break;
                    }
                }
            }
            if (!canAcceptAll) {
                break;
            }

            // 3. Actually insert all inputs for this craft set
            for (ItemStack ingredient : currentJob.inputs()) {
                if (ingredient != null && !ingredient.isEmpty()) {
                    tryInsertIntoMachine(targetPos, facing, ingredient, false);
                    takeFromBufferedMemory(ingredient, ingredient.getCount());
                    if (lastSentInput.isEmpty()) {
                        lastSentInput =
                                ingredient.copyWithCount(Math.min(ingredient.getCount(), ingredient.getMaxStackSize()));
                    }
                }
            }
            for (Map.Entry<FluidResource, Long> entry : fluidsPerCycle.entrySet()) {
                long delivered =
                        tryInsertFluidIntoMachine(
                                level, targetPos, facing.getOpposite(), entry.getKey(), entry.getValue(), false);
                if (delivered > 0L) {
                    deductBufferedFluid(entry.getKey(), delivered);
                }
            }
            for (Map.Entry<ChemicalResource, Long> entry : chemicalsPerCycle.entrySet()) {
                long delivered =
                        tryInsertChemicalIntoMachine(
                                level, targetPos, facing.getOpposite(), entry.getKey(), entry.getValue(), false);
                if (delivered > 0L) {
                    deductBufferedChemical(entry.getKey(), delivered);
                }
            }
            batchesPushed++;
        }

        return batchesPushed > 0;
    }

    private boolean deliverResourcesAcrossEndpoints(PatternData pattern, List<ProcessingEndpoint> endpoints) {
        if (pattern == null || !pattern.hasResourceInputs()) {
            return true;
        }
        Map<FluidResource, Long> fluidsPerCycle = new LinkedHashMap<>();
        Map<ChemicalResource, Long> chemicalsPerCycle = new LinkedHashMap<>();
        collectResourceInputs(pattern, 1, fluidsPerCycle, chemicalsPerCycle);
        for (Map.Entry<FluidResource, Long> entry : fluidsPerCycle.entrySet()) {
            if (fluidMemoryBuffer.getOrDefault(entry.getKey(), 0L) < entry.getValue()) {
                return false;
            }
        }
        for (Map.Entry<ChemicalResource, Long> entry : chemicalsPerCycle.entrySet()) {
            if (chemicalMemoryBuffer.getOrDefault(entry.getKey(), 0L) < entry.getValue()) {
                return false;
            }
        }

        Map<FluidResource, ProcessingEndpoint> matchedFluidEndpoints = new LinkedHashMap<>();
        for (Map.Entry<FluidResource, Long> entry : fluidsPerCycle.entrySet()) {
            ProcessingEndpoint chosen = null;
            for (ProcessingEndpoint endpoint : endpoints) {
                if (!endpoint.level().isLoaded(endpoint.targetPos())) {
                    continue;
                }
                if (tryInsertFluidIntoMachine(
                                endpoint.level(),
                                endpoint.targetPos(),
                                endpoint.targetFace(),
                                entry.getKey(),
                                entry.getValue(),
                                true)
                        >= entry.getValue()) {
                    chosen = endpoint;
                    break;
                }
            }
            if (chosen == null) {
                return false;
            }
            matchedFluidEndpoints.put(entry.getKey(), chosen);
        }

        Map<ChemicalResource, ProcessingEndpoint> matchedChemEndpoints = new LinkedHashMap<>();
        for (Map.Entry<ChemicalResource, Long> entry : chemicalsPerCycle.entrySet()) {
            ProcessingEndpoint chosen = null;
            for (ProcessingEndpoint endpoint : endpoints) {
                if (!endpoint.level().isLoaded(endpoint.targetPos())) {
                    continue;
                }
                if (tryInsertChemicalIntoMachine(
                                endpoint.level(),
                                endpoint.targetPos(),
                                endpoint.targetFace(),
                                entry.getKey(),
                                entry.getValue(),
                                true)
                        >= entry.getValue()) {
                    chosen = endpoint;
                    break;
                }
            }
            if (chosen == null) {
                return false;
            }
            matchedChemEndpoints.put(entry.getKey(), chosen);
        }

        for (Map.Entry<FluidResource, Long> entry : fluidsPerCycle.entrySet()) {
            ProcessingEndpoint endpoint = matchedFluidEndpoints.get(entry.getKey());
            long delivered =
                    tryInsertFluidIntoMachine(
                            endpoint.level(),
                            endpoint.targetPos(),
                            endpoint.targetFace(),
                            entry.getKey(),
                            entry.getValue(),
                            false);
            if (delivered > 0L) {
                deductBufferedFluid(entry.getKey(), delivered);
            }
        }
        for (Map.Entry<ChemicalResource, Long> entry : chemicalsPerCycle.entrySet()) {
            ProcessingEndpoint endpoint = matchedChemEndpoints.get(entry.getKey());
            long delivered =
                    tryInsertChemicalIntoMachine(
                            endpoint.level(),
                            endpoint.targetPos(),
                            endpoint.targetFace(),
                            entry.getKey(),
                            entry.getValue(),
                            false);
            if (delivered > 0L) {
                deductBufferedChemical(entry.getKey(), delivered);
            }
        }
        return true;
    }

    private void resetProcessingSequence() {
        processingSequence.reset();
        earlyProcessingOutput = 0;
        earlyProcessingResourceOutput = 0L;
    }

    private void tickOrderedProcessing() {
        if (currentJob == null || !(level instanceof ServerLevel)) {
            return;
        }
        int jobId = currentJobId;
        PatternData pattern = currentJob;
        List<ProcessingEndpoint> endpoints = getProcessingEndpoints();
        if (processingSequence.awaitingOutput()) {
            collectOrderedOutputs(endpoints, pattern);
            waitingForOutput = processingSequence.awaitingOutput();
            return;
        }
        if (processingSequence.hasFailed()) {
            waitingForMachine = true;
            return;
        }
        if (!processingSequence.isActive() && !hasBufferedIngredientsForOneCycle() && !tryReserveUpfront()) {
            waitingForResources = true;
            return;
        }
        boolean moved;
        executingProcessingInteraction = true;
        try {
            moved =
                    processingSequence.advance(
                            pattern,
                            endpoints,
                            getTransferRate(),
                            new ProcessingSequence.Buffer() {
                                @Override
                                public ItemStack take(ItemStack sample, int amount) {
                                    return takeFromBufferedMemory(sample, amount);
                                }

                                @Override
                                public void restore(ItemStack stack) {
                                    if (!stack.isEmpty()) {
                                        int remaining = stack.getCount();
                                        int limit = Math.max(1, Math.min(64, stack.getMaxStackSize()));
                                        while (remaining > 0) {
                                            int amount = Math.min(remaining, limit);
                                            memoryBuffer.add(stack.copyWithCount(amount));
                                            remaining -= amount;
                                        }
                                    }
                                }

                                @Override
                                public boolean deliverResources(
                                        PatternData activePattern, List<ProcessingEndpoint> targets) {
                                    return deliverResourcesAcrossEndpoints(activePattern, targets);
                                }
                            });
        } finally {
            executingProcessingInteraction = false;
        }
        if (currentJob == pattern && processingSequence.awaitingOutput()) {
            // useOn recipes may leave their product in the fake player's hand (for example an empty bucket).
            for (ItemStack returned : List.copyOf(memoryBuffer)) {
                if (currentJob != pattern || !processingSequence.awaitingOutput()) {
                    break;
                }
                if (expectedProcessingOutput(pattern, returned)) {
                    ItemStack output = takeFromBufferedMemory(returned, returned.getCount());
                    if (!output.isEmpty()) {
                        receiveCraftedOutput(output);
                    }
                }
            }
        }
        // A machine may return output inside its click callback. Advance only after all returned tools are restored.
        if (currentJob == pattern && earlyProcessingOutput > 0 && processingSequence.awaitingOutput()) {
            int received = earlyProcessingOutput;
            earlyProcessingOutput = 0;
            recordCraftedCycles(processingSequence.receive(received));
        }
        if (currentJob == pattern && earlyProcessingResourceOutput > 0L && processingSequence.awaitingOutput()) {
            long received = earlyProcessingResourceOutput;
            earlyProcessingResourceOutput = 0L;
            recordCraftedResourceCycles(processingSequence.receive((int) Math.min(Integer.MAX_VALUE, received)));
        }
        if (currentJob != pattern || !processingSequence.isActive() || processingSequence.awaitingOutput()) {
            earlyProcessingOutput = 0;
            earlyProcessingResourceOutput = 0L;
        }
        if (currentJobId == jobId && currentJob == pattern) {
            waitingForResources = false;
            waitingForMachine = !moved && !processingSequence.awaitingOutput();
            waitingForOutput = processingSequence.awaitingOutput();
            setChanged();
        }
    }

    private boolean expectedProcessingOutput(PatternData pattern, ItemStack stack) {
        return pattern.outputs().stream().anyMatch(output -> ItemStack.isSameItemSameComponents(output, stack));
    }

    private void collectOrderedOutputs(List<ProcessingEndpoint> endpoints, PatternData pattern) {
        int quota = Math.max(1, getTransferRate());
        Set<ResourceHandler<ItemResource>> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (ProcessingEndpoint endpoint : endpoints) {
            if (currentJob != pattern || quota <= 0 || !processingSequence.awaitingOutput()) {
                break;
            }
            if (!endpoint.level().isLoaded(endpoint.targetPos())) {
                continue;
            }
            try {
                var handler = ProcessingInteractions.inventory(endpoint);
                if (handler != null && seen.add(handler)) {
                    for (int slot = 0;
                            slot < handler.size()
                                    && quota > 0
                                    && currentJob == pattern
                                    && processingSequence.awaitingOutput();
                            slot++) {
                        ItemResource resource = handler.getResource(slot);
                        if (resource.isEmpty() || !expectedProcessingOutput(pattern, resource.toStack())) {
                            continue;
                        }
                        int extracted = 0;
                        boolean committing = false;
                        boolean callbackFailed = false;
                        int limit =
                                ItemStack.isSameItemSameComponents(resource.toStack(), pattern.output())
                                        ? Math.min(quota, processingSequence.remainingPrimaryOutput())
                                        : quota;
                        try (Transaction transaction = Transaction.openRoot()) {
                            extracted = handler.extract(slot, resource, limit, transaction);
                            if (extracted < 0 || extracted > limit) {
                                throw new IllegalStateException("Invalid processing output extraction");
                            }
                            if (extracted > 0) {
                                committing = true;
                                transaction.commit();
                            }
                        } catch (RuntimeException failedDestination) {
                            if (!committing) {
                                throw failedDestination;
                            }
                            callbackFailed = true;
                        }
                        if (extracted > 0) {
                            quota -= extracted;
                            receiveCraftedOutput(resource.toStack(extracted));
                        }
                        if (callbackFailed && currentJob == pattern) {
                            processingSequence.halt();
                            waitingForMachine = true;
                            setChanged();
                            break;
                        }
                    }
                }
                if (currentJob == pattern && processingSequence.awaitingOutput() && quota > 0) {
                    AABB area = new AABB(endpoint.targetPos()).inflate(1.25);
                    for (ItemEntity item :
                            endpoint.level()
                                    .getEntitiesOfClass(
                                            ItemEntity.class,
                                            area,
                                            entity ->
                                                    entity.isAlive()
                                                            && expectedProcessingOutput(pattern, entity.getItem()))) {
                        if (quota <= 0 || currentJob != pattern || !processingSequence.awaitingOutput()) {
                            break;
                        }
                        ItemStack stack = item.getItem().copy();
                        int limit =
                                ItemStack.isSameItemSameComponents(stack, pattern.output())
                                        ? Math.min(quota, processingSequence.remainingPrimaryOutput())
                                        : quota;
                        int amount = Math.min(limit, stack.getCount());
                        ItemStack extracted = stack.split(amount);
                        if (stack.isEmpty()) {
                            item.discard();
                        } else {
                            item.setItem(stack);
                        }
                        quota -= amount;
                        receiveCraftedOutput(extracted);
                    }
                }
                if (currentJob == pattern && processingSequence.awaitingOutput() && pattern.hasResourceOutputs()) {
                    tryExtractFluidsFromMachine(endpoint.level(), endpoint.targetPos(), endpoint.targetFace());
                    if (currentJob == pattern && processingSequence.awaitingOutput()) {
                        tryExtractChemicalsFromMachine(endpoint.level(), endpoint.targetPos(), endpoint.targetFace());
                    }
                }
            } catch (RuntimeException unavailableMachine) {
                waitingForMachine = true;
            }
        }
    }

    /**
     * Actively extracts output items, fluids, and gases from the machine at targetPos into this pattern provider.
     * Extraction batch size is governed by getTransferRate().
     */
    private boolean tryExtractFromMachine(BlockPos targetPos, Direction facing) {
        if (level == null || !level.isLoaded(targetPos)) {
            return false;
        }
        boolean extractedItems = tryExtractItemsFromMachine(targetPos, facing);
        boolean extractedFluids = tryExtractFluidsFromMachine(level, targetPos, facing.getOpposite());
        boolean extractedChemicals = tryExtractChemicalsFromMachine(level, targetPos, facing.getOpposite());
        return extractedItems || extractedFluids || extractedChemicals;
    }

    private boolean isExpectedFluidOutput(FluidResource resource) {
        if (resource == null || resource.isEmpty()) {
            return false;
        }
        if (currentJob != null && currentJob.isValid()) {
            for (PatternResourceEntry entry : currentJob.resourceOutputs()) {
                if (entry.kind() == PatternResourceEntry.Kind.FLUID && resource.equals(entry.toFluidResource())) {
                    return true;
                }
            }
            return false;
        }
        for (PatternData pattern : getAvailablePatterns()) {
            for (PatternResourceEntry entry : pattern.resourceOutputs()) {
                if (entry.kind() == PatternResourceEntry.Kind.FLUID && resource.equals(entry.toFluidResource())) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isExpectedChemicalOutput(ChemicalResource resource) {
        if (resource == null || resource.isEmpty()) {
            return false;
        }
        if (currentJob != null && currentJob.isValid()) {
            for (PatternResourceEntry entry : currentJob.resourceOutputs()) {
                if (entry.kind() == PatternResourceEntry.Kind.GAS && resource.equals(entry.toChemicalResource())) {
                    return true;
                }
            }
            return false;
        }
        for (PatternData pattern : getAvailablePatterns()) {
            for (PatternResourceEntry entry : pattern.resourceOutputs()) {
                if (entry.kind() == PatternResourceEntry.Kind.GAS && resource.equals(entry.toChemicalResource())) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean tryExtractFluidsFromMachine(
            Level targetLevel, BlockPos targetPos, @Nullable Direction preferredSide) {
        if (targetLevel == null || network == null || !network.isActive()) {
            return false;
        }
        ResourceHandler<FluidResource> handler =
                resolveMachineFluidHandler(targetLevel, targetPos, preferredSide, true);
        if (handler == null) {
            return false;
        }
        long budget = Math.max(1_000L, (long) getTransferRate() * 1_000L);
        boolean movedAny = false;
        for (int slot = 0, size = handler.size(); slot < size && budget > 0L; slot++) {
            FluidResource resource = handler.getResource(slot);
            if (resource == null || resource.isEmpty() || !isExpectedFluidOutput(resource)) {
                continue;
            }
            long stored = handler.getAmountAsLong(slot);
            if (stored <= 0L) {
                continue;
            }
            int toTake = (int) Math.min(Math.min(budget, stored), Integer.MAX_VALUE);
            int extracted = 0;
            try (Transaction tx = Transaction.openRoot()) {
                extracted = handler.extract(slot, resource, toTake, tx);
                if (extracted > 0) {
                    tx.commit();
                }
            } catch (RuntimeException ignored) {
                extracted = 0;
            }
            if (extracted > 0) {
                long accepted = receiveCraftedFluid(resource, extracted);
                long remainder = extracted - accepted;
                if (remainder > 0L) {
                    try (Transaction refundTx = Transaction.openRoot()) {
                        handler.insert(slot, resource, (int) Math.min(remainder, Integer.MAX_VALUE), refundTx);
                        refundTx.commit();
                    } catch (RuntimeException ignored) {
                        // Ignore failed refund on external tank.
                    }
                }
                if (accepted > 0L) {
                    budget -= accepted;
                    movedAny = true;
                }
            }
        }
        return movedAny;
    }

    private boolean tryExtractChemicalsFromMachine(
            Level targetLevel, BlockPos targetPos, @Nullable Direction preferredSide) {
        if (targetLevel == null || network == null || !network.isActive()) {
            return false;
        }
        IChemicalStorageHandler handler = resolveMachineChemicalHandler(targetLevel, targetPos, preferredSide);
        if (handler == null) {
            return false;
        }
        long budget = Math.max(1_000L, (long) getTransferRate() * 1_000L);
        boolean movedAny = false;
        for (int slot = 0, size = handler.size(); slot < size && budget > 0L; slot++) {
            ChemicalResource resource = handler.getResource(slot);
            if (resource == null || resource.isEmpty() || !isExpectedChemicalOutput(resource)) {
                continue;
            }
            long stored = handler.getAmount(slot);
            if (stored <= 0L) {
                continue;
            }
            long toTake = Math.min(budget, stored);
            long extracted = handler.extract(slot, resource, toTake, false);
            if (extracted > 0L) {
                long accepted = receiveCraftedChemical(resource, extracted);
                long remainder = extracted - accepted;
                if (remainder > 0L) {
                    handler.insert(slot, resource, remainder, false);
                }
                if (accepted > 0L) {
                    budget -= accepted;
                    movedAny = true;
                }
            }
        }
        return movedAny;
    }

    private boolean tryExtractItemsFromMachine(BlockPos targetPos, Direction facing) {
        if (level == null || !level.isLoaded(targetPos)) {
            return false;
        }
        BlockEntity machineEntity = level.getBlockEntity(targetPos);
        if (machineEntity == null) {
            return false;
        }

        int maxExtract = getTransferRate();
        int totalExtracted = 0;

        // 1. Vanilla Furnace direct check (Furnace, Blast Furnace, Smoker)
        if (machineEntity instanceof AbstractFurnaceBlockEntity furnace) {
            ItemStack outputSlot = furnace.getItem(FURNACE_OUTPUT_SLOT);
            if (!outputSlot.isEmpty() && isValidOutputToExtract(outputSlot)) {
                int toTake = Math.min(maxExtract, outputSlot.getCount());
                ItemStack extracted = furnace.removeItem(FURNACE_OUTPUT_SLOT, toTake);
                if (!extracted.isEmpty()) {
                    furnace.setChanged();
                    receiveCraftedOutput(extracted);
                    return true;
                }
            }
            return false;
        }

        // 2. NeoForge Capabilities.Item.BLOCK
        Direction[] facesToTry = new Direction[] {facing.getOpposite(), Direction.DOWN, null};
        Set<ResourceHandler<ItemResource>> triedHandlers = new HashSet<>();

        for (Direction side : facesToTry) {
            ResourceHandler<ItemResource> handler = level.getCapability(Capabilities.Item.BLOCK, targetPos, side);
            if (handler == null || !triedHandlers.add(handler)) {
                continue;
            }

            for (int slot = 0; slot < handler.size() && totalExtracted < maxExtract; slot++) {
                ItemResource resource = handler.getResource(slot);
                if (resource == null || resource.isEmpty()) {
                    continue;
                }

                ItemStack sample = ItemUtil.getStack(handler, slot);
                if (sample.isEmpty() || !isValidOutputToExtract(sample)) {
                    continue;
                }

                int toExtract = Math.min(maxExtract - totalExtracted, sample.getCount());
                int extractedAmount = 0;
                try (Transaction transaction = Transaction.openRoot()) {
                    extractedAmount = handler.extract(slot, resource, toExtract, transaction);
                    if (extractedAmount > 0) {
                        transaction.commit();
                    }
                }
                if (extractedAmount > 0) {
                    ItemStack extracted = resource.toStack(extractedAmount);
                    receiveCraftedOutput(extracted);
                    totalExtracted += extractedAmount;
                }
            }
            if (totalExtracted > 0) {
                return true;
            }
        }

        // 3. Generic Container fallback
        if (machineEntity instanceof Container container
                && !(machineEntity instanceof net.minecraft.world.level.block.entity.CrafterBlockEntity)) {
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
        if (stack.isEmpty()) {
            return false;
        }

        if (currentJob != null && currentJob.isValid()) {
            for (ItemStack output : currentJob.outputs()) {
                if (ItemStack.isSameItemSameComponents(output, stack)) {
                    return true;
                }
            }
            for (ItemStack ingredient : currentJob.inputs()) {
                if (ItemStack.isSameItemSameComponents(ingredient, stack)) {
                    return false;
                }
            }
            return true;
        }

        for (PatternData pattern : getAvailablePatterns()) {
            for (ItemStack output : pattern.outputs()) {
                if (ItemStack.isSameItemSameComponents(output, stack)) {
                    return true;
                }
            }
        }

        return false;
    }

    public void serverTick() {
        if (level == null || level.isClientSide()) {
            return;
        }
        if (network != null) {
            network.applyPendingCancellations(this);
        }

        List<ReturnedCredit> committed = List.copyOf(returnedCredits);
        returnedCredits.clear();
        for (ReturnedCredit receipt : committed) {
            if (receipt.jobId() == currentJobId) {
                creditReturnedOutput(receipt.stack());
            }
        }

        List<ReturnedFluidCredit> committedFluids = List.copyOf(returnedFluidCredits);
        returnedFluidCredits.clear();
        for (ReturnedFluidCredit receipt : committedFluids) {
            if (receipt.jobId() == currentJobId) {
                creditReturnedFluid(receipt.resource(), receipt.amount());
            }
        }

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
                for (Direction direction : Direction.values()) {
                    level.updateNeighborsAt(worldPosition.relative(direction), getBlockState().getBlock());
                }
            }
        }

        if (isEntangledProcessingProvider()) {
            return;
        }

        tickEnergyTransfer();

        boolean busy = isBusy();
        boolean stateCrafting = getBlockState().getValue(CrafterBlock.CRAFTING);

        if (busy) {
            if (!stateCrafting) {
                level.setBlock(
                        worldPosition,
                        getBlockState().setValue(CrafterBlock.CRAFTING, true),
                        net.minecraft.world.level.block.Block.UPDATE_ALL);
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
                net.minecraft.world.level.block.entity.CrafterBlockEntity vanillaCrafter =
                        getConnectedVanillaCrafter(targetPos, facing);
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
                    if (progress >= OUTPUT_RETRY_TIMEOUT_TICKS) {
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
                    // A closed local slot cannot start another cycle; already submitted output is still collected
                    // above.
                    if (!hasAvailablePattern(currentJob)) {
                        return;
                    }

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

                if (usesOrderedProcessing()) {
                    tickOrderedProcessing();
                    return;
                }

                // 1. Actively extract any finished products from the machine
                tryExtractFromMachine(targetPos, facing);

                // 2. If the craft is still active, supply next batch of inputs from memory buffers to machine
                if (isBusy() && currentJob != null && currentJob.isProcessing() && hasAvailablePattern(currentJob)) {
                    if (!hasBufferedIngredientsForOneCycle()) {
                        tryReserveUpfront();
                    }
                    if (!isAllMemoryBuffersEmpty()) {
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
                level.setBlock(
                        worldPosition,
                        getBlockState().setValue(CrafterBlock.CRAFTING, false),
                        net.minecraft.world.level.block.Block.UPDATE_ALL);
            }
            // Idle extraction check: if machine in front still has leftover products matching installed patterns, pull
            // them!
            progress++;
            if (progress >= 20) {
                progress = 0;
                Direction facing = getBlockState().getValue(CrafterBlock.FACING);
                BlockPos targetPos = worldPosition.relative(facing);
                tryExtractFromMachine(targetPos, facing);
            }
        }
    }

    private void recordCraftedCycles(int acceptedOutput) {
        if (currentJob == null || acceptedOutput <= 0) {
            return;
        }
        int outputCount = Math.max(1, currentJob.output().getCount());
        partialOutputCount += acceptedOutput;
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
                if (isAllMemoryBuffersEmpty()) {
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

    private void recordCraftedResourceCycles(long acceptedAmount) {
        if (currentJob == null
                || currentJob.hasItemOutputs()
                || !currentJob.hasResourceOutputs()
                || acceptedAmount <= 0L) {
            return;
        }
        PatternResourceEntry primary = currentJob.primaryResourceOutput();
        if (primary == null) {
            return;
        }
        long perCycle = Math.max(1L, primary.amount());
        partialResourceOutput += acceptedAmount;
        long cyclesFinished = partialResourceOutput / perCycle;
        partialResourceOutput %= perCycle;

        if (cyclesFinished > 0L) {
            remainingCount = (int) Math.max(0L, remainingCount - cyclesFinished);
        }

        if (remainingCount <= 0) {
            waitingForOutput = false;
            waitingForMachine = false;
            partialResourceOutput = 0L;
            returnMemoryBufferToNetwork();
            advanceQueue();
        } else {
            waitingForOutput = isAllMemoryBuffersEmpty();
            waitingForMachine = false;
        }
    }

    private void queueReturnedFluidCredit(FluidResource resource, long amount) {
        if (currentJob == null
                || resource == null
                || resource.isEmpty()
                || amount <= 0L
                || (usesOrderedProcessing() && !processingSequence.isActive())) {
            return;
        }
        returnedFluidCredits.add(new ReturnedFluidCredit(currentJobId, resource, amount));
    }

    private void creditReturnedFluid(FluidResource resource, long amount) {
        if (currentJob == null
                || !currentJob.isValid()
                || currentJob.hasItemOutputs()
                || resource == null
                || resource.isEmpty()
                || amount <= 0L) {
            return;
        }
        PatternResourceEntry primary = currentJob.primaryResourceOutput();
        if (primary == null
                || primary.kind() != PatternResourceEntry.Kind.FLUID
                || !resource.equals(primary.toFluidResource())) {
            return;
        }
        if (usesOrderedProcessing()) {
            if (executingProcessingInteraction
                    || (processingSequence.isActive() && !processingSequence.awaitingOutput())) {
                earlyProcessingResourceOutput = Math.min(primary.amount(), earlyProcessingResourceOutput + amount);
            } else {
                recordCraftedResourceCycles(processingSequence.receive((int) Math.min(Integer.MAX_VALUE, amount)));
            }
        } else {
            recordCraftedResourceCycles(amount);
        }
    }

    private void creditReturnedChemical(ChemicalResource resource, long amount) {
        if (currentJob == null
                || !currentJob.isValid()
                || currentJob.hasItemOutputs()
                || resource == null
                || resource.isEmpty()
                || amount <= 0L) {
            return;
        }
        PatternResourceEntry primary = currentJob.primaryResourceOutput();
        if (primary == null
                || primary.kind() != PatternResourceEntry.Kind.GAS
                || !resource.equals(primary.toChemicalResource())) {
            return;
        }
        if (usesOrderedProcessing()) {
            if (executingProcessingInteraction
                    || (processingSequence.isActive() && !processingSequence.awaitingOutput())) {
                earlyProcessingResourceOutput = Math.min(primary.amount(), earlyProcessingResourceOutput + amount);
            } else {
                recordCraftedResourceCycles(processingSequence.receive((int) Math.min(Integer.MAX_VALUE, amount)));
            }
        } else {
            recordCraftedResourceCycles(amount);
        }
    }

    /** Routes a crafted fluid into network fluid storage and advances fluid-only crafting progress. */
    public long receiveCraftedFluid(FluidResource resource, long amount) {
        if (resource == null || resource.isEmpty() || amount <= 0L) {
            return 0L;
        }
        long accepted = insertFluidIntoNetwork(resource, amount);
        if (accepted > 0L) {
            creditReturnedFluid(resource, accepted);
            setChanged();
        }
        return accepted;
    }

    /** Routes a crafted gas/chemical into network gas storage and advances gas-only crafting progress. */
    public long receiveCraftedChemical(ChemicalResource resource, long amount) {
        if (resource == null || resource.isEmpty() || amount <= 0L || network == null || !network.isActive()) {
            return 0L;
        }
        long accepted = network.insertChemical(resource, amount, false);
        if (accepted > 0L) {
            creditReturnedChemical(resource, accepted);
            setChanged();
        }
        return accepted;
    }

    private void queueReturnedCredit(ItemStack stack) {
        if (currentJob == null || (usesOrderedProcessing() && !processingSequence.isActive())) {
            return;
        }
        int remaining = stack.getCount();
        while (remaining > 0) {
            int amount = Math.min(64, remaining);
            returnedCredits.add(new ReturnedCredit(currentJobId, stack.copyWithCount(amount)));
            remaining -= amount;
        }
    }

    private void creditReturnedOutput(ItemStack stack) {
        if (currentJob != null
                && currentJob.isValid()
                && (ItemStack.isSameItemSameComponents(stack, currentJob.output())
                        || (!usesOrderedProcessing()
                                && currentJob.output().isComponentsPatchEmpty()
                                && stack.is(currentJob.output().getItem())))) {
            if (usesOrderedProcessing()) {
                if (executingProcessingInteraction
                        || (processingSequence.isActive() && !processingSequence.awaitingOutput())) {
                    earlyProcessingOutput =
                            Math.min(currentJob.output().getCount(), earlyProcessingOutput + stack.getCount());
                } else {
                    recordCraftedCycles(processingSequence.receive(stack.getCount()));
                }
            } else {
                recordCraftedCycles(stack.getCount());
            }
        }
    }

    /**
     * Called when crafted output returns into this Pattern Provider. Routes items into network storage, and decrements
     * remainingCount for active jobs.
     */
    public ItemStack receiveCraftedOutput(ItemStack stack) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }

        creditReturnedOutput(stack);

        // Always store received items into network storage
        ItemStack remainder = stack.copy();
        if (network != null && network.isActive()) {
            remainder = network.insertItem(remainder, false);
        }

        if (!remainder.isEmpty()) {
            for (int i = 0; i < returnInventory.getSlots() && !remainder.isEmpty(); i++) {
                remainder = returnInventory.insertItem(i, remainder, false);
            }
        }

        if (!remainder.isEmpty() && level != null) {
            Containers.dropItemStack(
                    level,
                    worldPosition.getX() + 0.5,
                    worldPosition.getY() + 1.0,
                    worldPosition.getZ() + 0.5,
                    remainder);
            remainder = ItemStack.EMPTY;
        }

        setChanged();
        return remainder;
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
            if (!returnInventory.getStackInSlot(i).isEmpty()) {
                return false;
            }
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
        if (slot < 0 || slot >= returnInventory.getSlots()) {
            return;
        }
        ItemStack previous = getItem(slot).copy();
        setItem(slot, stack, true);
        int oldCount = ItemStack.isSameItemSameComponents(previous, stack) ? previous.getCount() : 0;
        if (stack.getCount() > oldCount) {
            queueReturnedCredit(stack.copyWithCount(stack.getCount() - oldCount));
        }
        setChanged();
    }

    @Override
    public void setItem(int slot, ItemStack stack, boolean insideTransaction) {
        if (!insideTransaction) {
            setItem(slot, stack);
        } else if (slot >= 0 && slot < returnInventory.getSlots()) {
            returnInventory.setStackInSlot(slot, stack);
        }
    }

    @Override
    public void onTransfer(int slot, int amountChange, TransactionContext transaction) {
        returnTransfers.record(slot, amountChange, transaction);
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
        processingSequence.save(output);
        output.putString("EnergySupplyMode", energyMode.key());
        output.putInt("ProcessingPulseTicks", redstonePulseTicks);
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
        output.putInt("ReturnedCreditCount", returnedCredits.size());
        for (int i = 0; i < returnedCredits.size(); i++) {
            output.putInt("ReturnedCreditJob_" + i, returnedCredits.get(i).jobId());
            output.store("ReturnedCredit_" + i, ItemStack.CODEC, returnedCredits.get(i).stack());
        }
        output.putInt("ReturnedFluidCreditCount", returnedFluidCredits.size());
        for (int i = 0; i < returnedFluidCredits.size(); i++) {
            ReturnedFluidCredit credit = returnedFluidCredits.get(i);
            Identifier fluidId = BuiltInRegistries.FLUID.getKey(credit.resource().getFluid());
            if (fluidId != null) {
                output.putInt("ReturnedFluidCreditJob_" + i, credit.jobId());
                output.putString("ReturnedFluidCreditId_" + i, fluidId.toString());
                output.putLong("ReturnedFluidCreditAmt_" + i, credit.amount());
            }
        }
        output.putInt("RemainingCount", remainingCount);
        output.putInt("TotalCount", totalCount);
        output.putInt("PartialOutputCount", partialOutputCount);
        output.putLong("PartialResourceOutput", partialResourceOutput);
        output.putInt("EarlyProcessingOutput", earlyProcessingOutput);
        output.putLong("EarlyProcessingResourceOutput", earlyProcessingResourceOutput);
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

        output.putInt("FluidMemoryCount", fluidMemoryBuffer.size());
        int fluidIdx = 0;
        for (Map.Entry<FluidResource, Long> entry : fluidMemoryBuffer.entrySet()) {
            Identifier fluidId = BuiltInRegistries.FLUID.getKey(entry.getKey().getFluid());
            if (fluidId != null && entry.getValue() > 0L) {
                output.putString("FluidMemoryId_" + fluidIdx, fluidId.toString());
                output.putLong("FluidMemoryAmt_" + fluidIdx, entry.getValue());
                fluidIdx++;
            }
        }

        output.putInt("ChemicalMemoryCount", chemicalMemoryBuffer.size());
        int chemIdx = 0;
        for (Map.Entry<ChemicalResource, Long> entry : chemicalMemoryBuffer.entrySet()) {
            if (!entry.getKey().isEmpty() && entry.getValue() > 0L) {
                output.putString("ChemicalMemoryId_" + chemIdx, entry.getKey().id().toString());
                output.putLong("ChemicalMemoryAmt_" + chemIdx, entry.getValue());
                chemIdx++;
            }
        }

        output.putInt("JobQueueSize", jobQueue.size());
        int queueIndex = 0;
        for (QueuedCraft queuedCraft : jobQueue) {
            output.putInt("QueueJobId_" + queueIndex, queuedCraft.jobId());
            output.putInt("QueueCount_" + queueIndex, queuedCraft.count());
            output.putInt("QueueTotalCount_" + queueIndex, queuedCraft.totalCount());
            output.store("QueuePattern_" + queueIndex, PatternData.CODEC, queuedCraft.pattern());
            queueIndex++;
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.energyMode = CrafterEnergyMode.byKey(input.getStringOr("EnergySupplyMode", CrafterEnergyMode.OFF.key()));
        this.redstonePulseTicks = Math.clamp(input.getIntOr("ProcessingPulseTicks", 0), 0, REDSTONE_PULSE_TICKS);
        this.emittingRedstone = redstonePulseTicks > 0;
        for (int i = 0; i < patternInventory.getSlots(); i++) {
            patternInventory.setStackInSlot(i, input.read("Pattern_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY));
        }
        for (int i = 0; i < returnInventory.getSlots(); i++) {
            returnInventory.setStackInSlot(i, input.read("Return_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY));
        }
        this.lastSentInput = input.read("LastSentInput", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        returnedCredits.clear();
        int receipts = Math.clamp(input.getIntOr("ReturnedCreditCount", 0), 0, 4096);
        for (int i = 0; i < receipts; i++) {
            ItemStack stack = input.read("ReturnedCredit_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            if (!stack.isEmpty()) {
                returnedCredits.add(new ReturnedCredit(input.getIntOr("ReturnedCreditJob_" + i, -1), stack));
            }
        }
        returnedFluidCredits.clear();
        int fluidReceipts = Math.clamp(input.getIntOr("ReturnedFluidCreditCount", 0), 0, 4096);
        for (int i = 0; i < fluidReceipts; i++) {
            Identifier fluidId = Identifier.tryParse(input.getStringOr("ReturnedFluidCreditId_" + i, ""));
            long amount = input.getLongOr("ReturnedFluidCreditAmt_" + i, 0L);
            if (fluidId != null && amount > 0L && BuiltInRegistries.FLUID.containsKey(fluidId)) {
                Fluid fluid = BuiltInRegistries.FLUID.getValue(fluidId);
                if (fluid != null && fluid != Fluids.EMPTY) {
                    returnedFluidCredits.add(
                            new ReturnedFluidCredit(
                                    input.getIntOr("ReturnedFluidCreditJob_" + i, -1),
                                    FluidResource.of(fluid),
                                    amount));
                }
            }
        }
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
        this.partialOutputCount =
                currentJob == null
                        ? 0
                        : Math.clamp(
                                input.getIntOr("PartialOutputCount", 0),
                                0,
                                Math.max(0, currentJob.output().getCount() - 1));
        PatternResourceEntry primaryRes = currentJob == null ? null : currentJob.primaryResourceOutput();
        this.partialResourceOutput =
                primaryRes == null
                        ? 0L
                        : Math.clamp(
                                input.getLongOr("PartialResourceOutput", 0L),
                                0L,
                                Math.max(0L, primaryRes.amount() - 1L));
        processingSequence.load(input);
        this.earlyProcessingOutput =
                currentJob == null
                        ? 0
                        : Math.clamp(input.getIntOr("EarlyProcessingOutput", 0), 0, currentJob.output().getCount());
        this.earlyProcessingResourceOutput =
                primaryRes == null
                        ? 0L
                        : Math.clamp(input.getLongOr("EarlyProcessingResourceOutput", 0L), 0L, primaryRes.amount());
        if (currentJob == null || !currentJob.isProcessing()) {
            resetProcessingSequence();
        }

        this.memoryBuffer.clear();
        int bufferSize = input.getIntOr("MemoryBufferSize", 0);
        for (int i = 0; i < bufferSize; i++) {
            input.read("Memory_" + i, ItemStack.CODEC).ifPresent(memoryBuffer::add);
        }

        this.fluidMemoryBuffer.clear();
        int fluidMemCount = Math.clamp(input.getIntOr("FluidMemoryCount", 0), 0, 256);
        for (int i = 0; i < fluidMemCount; i++) {
            Identifier fluidId = Identifier.tryParse(input.getStringOr("FluidMemoryId_" + i, ""));
            long amt = input.getLongOr("FluidMemoryAmt_" + i, 0L);
            if (fluidId != null && amt > 0L && BuiltInRegistries.FLUID.containsKey(fluidId)) {
                Fluid fluid = BuiltInRegistries.FLUID.getValue(fluidId);
                if (fluid != null && fluid != Fluids.EMPTY) {
                    fluidMemoryBuffer.merge(FluidResource.of(fluid), amt, Long::sum);
                }
            }
        }

        this.chemicalMemoryBuffer.clear();
        int chemMemCount = Math.clamp(input.getIntOr("ChemicalMemoryCount", 0), 0, 256);
        for (int i = 0; i < chemMemCount; i++) {
            ChemicalResource chem = ChemicalResource.of(input.getStringOr("ChemicalMemoryId_" + i, ""));
            long amt = input.getLongOr("ChemicalMemoryAmt_" + i, 0L);
            if (!chem.isEmpty() && amt > 0L) {
                chemicalMemoryBuffer.merge(chem, amt, Long::sum);
            }
        }

        this.jobQueue.clear();
        int queueSize = input.getIntOr("JobQueueSize", 0);
        for (int i = 0; i < queueSize; i++) {
            int queuedJobId = input.getIntOr("QueueJobId_" + i, 0);
            int queuedCount = input.getIntOr("QueueCount_" + i, 0);
            int queuedTotalCount = input.getIntOr("QueueTotalCount_" + i, queuedCount);
            Optional<PatternData> savedPattern = input.read("QueuePattern_" + i, PatternData.CODEC);
            if (savedPattern.isPresent() && queuedCount > 0) {
                jobQueue.add(new QueuedCraft(queuedJobId, savedPattern.get(), queuedCount, queuedTotalCount));
            }
        }
    }
}
