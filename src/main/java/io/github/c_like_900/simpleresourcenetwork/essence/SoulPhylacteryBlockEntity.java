package io.github.c_like_900.simpleresourcenetwork.essence;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.compat.IndustrialForegoingSoulsBridge;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkPoolNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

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
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jetbrains.annotations.Nullable;

/**
 * Soul Phylactery (Филактерия): pure spectral soul storage vessel with controller-scaled capacity and soft Industrial
 * Foregoing: Souls interoperability (no built-in mob soul harvesting).
 */
public final class SoulPhylacteryBlockEntity extends BlockEntity implements INetworkPoolNode, MenuProvider {
    public static final long BASE_CAPACITY = 1_000L;
    public static final int BASE_RADIUS = 3;
    private static final int TRANSFER_INTERVAL_TICKS = 10;
    private static final int TRANSFER_BATCH = 64;
    private static final int RATE_WINDOW_TICKS = 20;

    private long storedSouls;
    private @Nullable ResourceNetwork network;

    private long previousTickSouls;
    private long rateAccumulator;
    private int rateSampleTicks;
    private long netRatePerTick;
    private int tickCount;
    private int revision;

    public SoulPhylacteryBlockEntity(BlockPos pos, BlockState state) {
        super(EssenceFeature.SOUL_BLOCK_ENTITY.get(), pos, state);
    }

    public long getStoredSouls() {
        return storedSouls;
    }

    public EssenceTransferMode getMode() {
        return EssenceTransferMode.BUFFER;
    }

    public boolean isHarvestEnabled() {
        return false;
    }

    public long getCapacity() {
        ControllerBlockEntity controller = activeController();
        return controller == null
                ? BASE_CAPACITY
                : Math.clamp(controller.getSoulStorageCapacity(), BASE_CAPACITY, SoulPhylacteryData.MAX_SOULS);
    }

    public int getCollectRadius() {
        return BASE_RADIUS;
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

    public SoulPhylacteryData getPhylacteryData() {
        return new SoulPhylacteryData(storedSouls, EssenceTransferMode.BUFFER.ordinal(), false);
    }

    private void applyData(SoulPhylacteryData data) {
        storedSouls = data.souls();
        previousTickSouls = storedSouls;
    }

    public long insertSouls(long amount) {
        if (!onServerThread() || amount <= 0L) {
            return 0L;
        }
        long space = Math.max(0L, getCapacity() - storedSouls);
        long accepted = Math.min(space, amount);
        if (accepted > 0L) {
            storedSouls += accepted;
            changedAndSync();
        }
        return accepted;
    }

    public long extractSouls(long amount) {
        if (!onServerThread() || amount <= 0L || storedSouls <= 0L) {
            return 0L;
        }
        long extracted = Math.min(storedSouls, amount);
        if (extracted > 0L) {
            storedSouls -= extracted;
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
                && getBlockState().is(EssenceFeature.SOUL_BLOCK.get())
                && player.distanceToSqr(
                                worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5)
                        <= 64;
    }

    public void serverTick() {
        if (!onServerThread()) {
            return;
        }
        tickCount++;
        if (tickCount % TRANSFER_INTERVAL_TICKS == 0) {
            pullFromExternalBridge();
        }

        rateAccumulator += storedSouls - previousTickSouls;
        previousTickSouls = storedSouls;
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

    private void pullFromExternalBridge() {
        if (!IndustrialForegoingSoulsBridge.isModLoaded()) {
            return;
        }
        long space = Math.max(0L, getCapacity() - storedSouls);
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
            if (level.getBlockEntity(targetPos) instanceof SoulPhylacteryBlockEntity) {
                continue;
            }
            int pulled = IndustrialForegoingSoulsBridge.pullFromBlock(level, targetPos, side.getOpposite(), budget);
            if (pulled > 0) {
                insertSouls(pulled);
                budget -= pulled;
            }
        }
    }

    private void updateFillLevel() {
        int bucket = SourceVesselBlockEntity.computeFillLevel(storedSouls, getCapacity());
        BlockState state = getBlockState();
        if (state.hasProperty(SoulPhylacteryBlock.FILL_LEVEL)
                && state.getValue(SoulPhylacteryBlock.FILL_LEVEL) != bucket) {
            level.setBlock(worldPosition, state.setValue(SoulPhylacteryBlock.FILL_LEVEL, bucket), Block.UPDATE_ALL);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        previousTickSouls = storedSouls;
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
        return NetworkPoolType.SOULS;
    }

    @Override
    public long getPoolStored() {
        return storedSouls;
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
    public long insertPool(long amount) {
        return insertSouls(amount);
    }

    @Override
    public long extractPool(long amount) {
        return extractSouls(amount);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.soul_phylactery");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new SoulPhylacteryMenu(id, playerInventory, this);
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
        output.store("SoulPhylactery", SoulPhylacteryData.CODEC, getPhylacteryData());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        applyData(input.read("SoulPhylactery", SoulPhylacteryData.CODEC).orElse(SoulPhylacteryData.EMPTY));
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        SoulPhylacteryData data = getPhylacteryData();
        if (!data.isDefault()) {
            components.set(EssenceFeature.SOUL_DATA.get(), data);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        SoulPhylacteryData data = components.get(EssenceFeature.SOUL_DATA.get());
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
