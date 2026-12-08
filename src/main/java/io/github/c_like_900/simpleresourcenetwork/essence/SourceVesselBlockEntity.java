package io.github.c_like_900.simpleresourcenetwork.essence;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.compat.ArsNouveauBridge;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkPoolNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;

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
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jetbrains.annotations.Nullable;

/**
 * Source Vessel (Сосуд истока): stores Ars Nouveau Source with controller-scaled capacity, inter-vessel balancing,
 * optional amethyst catalyst infusion, and soft Ars Nouveau bridge exchange.
 */
public final class SourceVesselBlockEntity extends BlockEntity implements INetworkPoolNode, MenuProvider {
    public static final long BASE_CAPACITY = 50_000L;
    public static final int BASE_RADIUS = 4;
    public static final long SOURCE_PER_JAR = 10_000L;
    public static final int CATALYST_SLOT = 0;
    public static final int INVENTORY_SIZE = 1;
    private static final int TRANSFER_INTERVAL_TICKS = 10;
    private static final int TRANSFER_BATCH = 2_000;
    private static final int RATE_WINDOW_TICKS = 20;
    private static final long AMETHYST_SHARD_SOURCE = 100L;
    private static final long AMETHYST_BLOCK_SOURCE = 400L;

    private long storedSource;
    private EssenceTransferMode mode = EssenceTransferMode.BUFFER;
    private @Nullable ResourceNetwork network;

    private long previousTickSource;
    private long rateAccumulator;
    private int rateSampleTicks;
    private long netRatePerTick;
    private int tickCount;
    private int revision;

    private final SimpleContainer inventory =
            new SimpleContainer(INVENTORY_SIZE) {
                @Override
                public void setChanged() {
                    super.setChanged();
                    SourceVesselBlockEntity.this.setChanged();
                    revision++;
                }
            };

    public SourceVesselBlockEntity(BlockPos pos, BlockState state) {
        super(EssenceFeature.SOURCE_BLOCK_ENTITY.get(), pos, state);
    }

    public Container getInventory() {
        return inventory;
    }

    public long getStoredSource() {
        return storedSource;
    }

    public EssenceTransferMode getMode() {
        return mode;
    }

    public long getCapacity() {
        ControllerBlockEntity controller = activeController();
        return controller == null
                ? BASE_CAPACITY
                : Math.clamp(controller.getSourceStorageCapacity(), BASE_CAPACITY, SourceVesselData.MAX_SOURCE);
    }

    public int getCollectRadius() {
        ControllerBlockEntity controller = activeController();
        return controller == null ? BASE_RADIUS : Math.max(BASE_RADIUS, controller.getEssenceCollectRadius());
    }

    public int getCapacityUpgradeLevel() {
        ControllerBlockEntity controller = activeController();
        return controller == null ? 0 : controller.getDevelopmentLevel(DevelopmentAttribute.SOURCE_STORAGE_CAPACITY);
    }

    public boolean hasActiveNetwork() {
        return activeController() != null;
    }

    private @Nullable ControllerBlockEntity activeController() {
        return network != null && network.isActive() ? network.getController() : null;
    }

    public long getNetRatePerTick() {
        return netRatePerTick;
    }

    public int getRevision() {
        return revision;
    }

    public SourceVesselData getVesselData() {
        return new SourceVesselData(storedSource, mode.ordinal());
    }

    private void applyData(SourceVesselData data) {
        storedSource = data.source();
        mode = EssenceTransferMode.byId(data.mode());
        previousTickSource = storedSource;
    }

    public void cycleMode() {
        if (!onServerThread()) {
            return;
        }
        mode = mode.next();
        changedAndSync();
    }

    public long insertSource(long amount) {
        if (!onServerThread() || amount <= 0L) {
            return 0L;
        }
        long space = Math.max(0L, getCapacity() - storedSource);
        long accepted = Math.min(space, amount);
        if (accepted > 0L) {
            storedSource += accepted;
            changedAndSync();
        }
        return accepted;
    }

    public long extractSource(long amount) {
        if (!onServerThread() || amount <= 0L || storedSource <= 0L) {
            return 0L;
        }
        long extracted = Math.min(storedSource, amount);
        if (extracted > 0L) {
            storedSource -= extracted;
            changedAndSync();
        }
        return extracted;
    }

    public boolean canPlayerUse(Player player) {
        return !isRemoved()
                && level != null
                && level == player.level()
                && level.isLoaded(worldPosition)
                && level.getBlockEntity(worldPosition) == this
                && getBlockState().is(EssenceFeature.SOURCE_BLOCK.get())
                && player.distanceToSqr(
                                worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5)
                        <= 64;
    }

    public void serverTick() {
        if (!onServerThread()) {
            return;
        }
        tickCount++;
        consumeCatalyst();
        if (tickCount % TRANSFER_INTERVAL_TICKS == 0) {
            if (mode == EssenceTransferMode.PULL) {
                pullFromNeighbors();
            } else if (mode == EssenceTransferMode.PUSH) {
                pushToNeighbors();
            }
        }

        rateAccumulator += storedSource - previousTickSource;
        previousTickSource = storedSource;
        rateSampleTicks++;
        if (rateSampleTicks >= RATE_WINDOW_TICKS) {
            long sampled = rateAccumulator / rateSampleTicks;
            if (sampled != netRatePerTick) {
                netRatePerTick = sampled;
                revision++;
            }
            rateAccumulator = 0L;
            rateSampleTicks = 0;
        }
        updateFillLevel();
    }

    private void consumeCatalyst() {
        ItemStack stack = inventory.getItem(CATALYST_SLOT);
        if (stack.isEmpty()) {
            return;
        }
        long yield = catalystValue(stack);
        if (yield <= 0L || storedSource + yield > getCapacity()) {
            return;
        }
        stack.shrink(1);
        storedSource += yield;
        changedAndSync();
    }

    public static long catalystValue(ItemStack stack) {
        if (stack.is(Items.AMETHYST_SHARD)) {
            return AMETHYST_SHARD_SOURCE;
        }
        if (stack.is(Items.AMETHYST_BLOCK)) {
            return AMETHYST_BLOCK_SOURCE;
        }
        return 0L;
    }

    private void pullFromNeighbors() {
        long space = Math.max(0L, getCapacity() - storedSource);
        if (space <= 0L) {
            return;
        }
        int budget = (int) Math.min(TRANSFER_BATCH, space);
        for (Direction side : Direction.values()) {
            if (budget <= 0) {
                break;
            }
            BlockPos targetPos = worldPosition.relative(side);
            if (!level.isLoaded(targetPos)) {
                continue;
            }
            BlockEntity neighbor = level.getBlockEntity(targetPos);
            if (neighbor instanceof SourceVesselBlockEntity other && other.mode == EssenceTransferMode.PUSH) {
                long moved = other.extractSource(budget);
                if (moved > 0L) {
                    insertSource(moved);
                    budget -= (int) moved;
                }
            } else {
                int pulled = ArsNouveauBridge.pullFromBlock(level, targetPos, side.getOpposite(), budget);
                if (pulled > 0) {
                    insertSource(pulled);
                    budget -= pulled;
                }
            }
        }
    }

    private void pushToNeighbors() {
        if (storedSource <= 0L) {
            return;
        }
        int budget = (int) Math.min(TRANSFER_BATCH, storedSource);
        for (Direction side : Direction.values()) {
            if (budget <= 0) {
                break;
            }
            BlockPos targetPos = worldPosition.relative(side);
            if (!level.isLoaded(targetPos)) {
                continue;
            }
            BlockEntity neighbor = level.getBlockEntity(targetPos);
            if (neighbor instanceof SourceVesselBlockEntity other && other.mode != EssenceTransferMode.PUSH) {
                long accepted = other.insertSource(budget);
                if (accepted > 0L) {
                    extractSource(accepted);
                    budget -= (int) accepted;
                }
            } else {
                int pushed = ArsNouveauBridge.pushToBlock(level, targetPos, side.getOpposite(), budget);
                if (pushed > 0) {
                    extractSource(pushed);
                    budget -= pushed;
                }
            }
        }
    }

    private void updateFillLevel() {
        int bucket = computeFillLevel(storedSource, getCapacity());
        BlockState state = getBlockState();
        if (state.hasProperty(SourceVesselBlock.FILL_LEVEL) && state.getValue(SourceVesselBlock.FILL_LEVEL) != bucket) {
            level.setBlock(worldPosition, state.setValue(SourceVesselBlock.FILL_LEVEL, bucket), Block.UPDATE_ALL);
        }
    }

    public static int computeFillLevel(long stored, long capacity) {
        if (stored <= 0L || capacity <= 0L) {
            return 0;
        }
        if (stored >= capacity) {
            return 4;
        }
        return Math.clamp((int) Math.ceil(4.0 * stored / capacity), 1, 4);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        previousTickSource = storedSource;
        if (level != null && !level.isClientSide()) {
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
    }

    @Override
    public Level getLevel() {
        return super.getLevel();
    }

    @Override
    public BlockPos getBlockPos() {
        return worldPosition;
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
    public NetworkPoolType getPoolType() {
        return NetworkPoolType.SOURCE;
    }

    @Override
    public long getPoolStored() {
        return storedSource;
    }

    @Override
    public long getPoolCapacity() {
        return getCapacity();
    }

    @Override
    public long getPoolNetRatePerTick() {
        return netRatePerTick;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.source_vessel");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new SourceVesselMenu(id, playerInventory, this);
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
        revision++;
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("SourceVessel", SourceVesselData.CODEC, getVesselData());
        ItemStack catalyst = inventory.getItem(CATALYST_SLOT);
        if (!catalyst.isEmpty()) {
            output.store("Catalyst", ItemStack.CODEC, catalyst);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        applyData(input.read("SourceVessel", SourceVesselData.CODEC).orElse(SourceVesselData.EMPTY));
        inventory.setItem(CATALYST_SLOT, input.read("Catalyst", ItemStack.CODEC).orElse(ItemStack.EMPTY));
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        SourceVesselData data = getVesselData();
        if (!data.isDefault()) {
            components.set(EssenceFeature.SOURCE_DATA.get(), data);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        SourceVesselData data = components.get(EssenceFeature.SOURCE_DATA.get());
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
}
