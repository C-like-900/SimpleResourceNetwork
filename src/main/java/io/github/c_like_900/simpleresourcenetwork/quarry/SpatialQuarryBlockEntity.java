package io.github.c_like_900.simpleresourcenetwork.quarry;

import io.github.c_like_900.simpleresourcenetwork.automation.AutomationMath;
import io.github.c_like_900.simpleresourcenetwork.automation.BlockBreakerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.network.FieldWirelessLink;
import io.github.c_like_900.simpleresourcenetwork.network.IFieldWirelessMachine;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Clean Spatial Quarry (Квантовый бур с чистой добычей): connects via SRN cable OR in 1 click via a Network Linker's
 * remembered home transceiver ({@code Ctrl+RMB}). In Clean Replace mode extracts ores/filtered blocks straight into SRN
 * storage and seamlessly replaces them with Stone (y &gt;= 0) or Deepslate (y &lt; 0), preserving terrain and
 * eliminating lighting-update lag.
 */
public final class SpatialQuarryBlockEntity extends BlockEntity
        implements INetworkNode, IFieldWirelessMachine, MenuProvider {
    private static final int MAX_SCAN_STEPS_PER_PULSE = 192;
    private static final TagKey<Block> COMMON_ORES =
            TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "ores"));

    private @Nullable ResourceNetwork network;
    private @Nullable NetworkLinkData remoteRelay;

    private SpatialQuarryMath.QuarryConfig config = SpatialQuarryMath.QuarryConfig.DEFAULT;
    private ItemStack filterTemplate = ItemStack.EMPTY;
    private boolean running;
    private boolean finished;
    private int scanX;
    private int scanY;
    private int scanZ;
    private boolean scanInitialized;
    private long minedCount;
    private int tickCounter;

    private String connectionLabel = "Нет сети";
    private int lastEnergyTax = 1;
    private String statusText = "Нажмите Старт для запуска";

    public SpatialQuarryBlockEntity(BlockPos pos, BlockState state) {
        super(QuarryFeature.BLOCK_ENTITY.get(), pos, state);
    }

    public SpatialQuarryMath.QuarryConfig getConfig() {
        return config;
    }

    public ItemStack getFilterTemplate() {
        return filterTemplate;
    }

    public boolean isRunning() {
        return running;
    }

    public boolean isFinished() {
        return finished;
    }

    public int getCurrentScanY() {
        return scanInitialized ? scanY : worldPosition.getY() - 1;
    }

    public long getMinedCount() {
        return minedCount;
    }

    public String getConnectionLabel() {
        return connectionLabel;
    }

    public int getLastEnergyTax() {
        return lastEnergyTax;
    }

    public String getStatusText() {
        return statusText;
    }

    @Override
    public @Nullable NetworkLinkData getRemoteRelay() {
        return remoteRelay;
    }

    @Override
    public void setRemoteRelay(@Nullable NetworkLinkData relay) {
        this.remoteRelay = relay;
        if (relay == null) {
            FieldWirelessLink.unregisterMachine(level, worldPosition);
        }
        refreshConnectionSummary();
        setChanged();
        syncClient();
    }

    public FieldWirelessLink.Resolution resolveConnection() {
        FieldWirelessLink.Resolution res = FieldWirelessLink.resolve(level, worldPosition, network, remoteRelay);
        this.connectionLabel = res.label();
        this.lastEnergyTax = res.energyTaxMultiplier();
        return res;
    }

    private void refreshConnectionSummary() {
        if (level instanceof ServerLevel) {
            resolveConnection();
        }
    }

    public void applyConfig(SpatialQuarryMath.QuarryConfig next) {
        if (next == null) {
            return;
        }
        boolean radiusChanged = next.radius() != config.radius();
        this.config = next;
        if (radiusChanged) {
            resetScan();
        }
        setChanged();
        syncClient();
    }

    public void setFilterTemplate(ItemStack sample) {
        this.filterTemplate = (sample == null || sample.isEmpty()) ? ItemStack.EMPTY : sample.copyWithCount(1);
        setChanged();
        syncClient();
    }

    public void toggleRunning() {
        if (finished) {
            resetScan();
        }
        this.running = !this.running;
        if (!running) {
            statusText = "На паузе";
            updateActiveState(false);
        } else {
            ensureScanInitialized();
            statusText = "Сканирование Y=" + scanY;
        }
        setChanged();
        syncClient();
    }

    public void setRunning(boolean nextRunning) {
        if (nextRunning && finished) {
            resetScan();
        }
        this.running = nextRunning;
        if (running) {
            ensureScanInitialized();
        } else {
            updateActiveState(false);
        }
        setChanged();
        syncClient();
    }

    public void resetScan() {
        this.scanInitialized = false;
        this.finished = false;
        this.running = false;
        this.tickCounter = 0;
        this.statusText = "Область сброшена — нажмите Старт";
        updateActiveState(false);
        setChanged();
        syncClient();
    }

    private void ensureScanInitialized() {
        if (!scanInitialized) {
            int r = config.radius();
            scanX = worldPosition.getX() - r;
            scanZ = worldPosition.getZ() - r;
            scanY = worldPosition.getY() - 1;
            scanInitialized = true;
            finished = false;
        }
    }

    public void serverTick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!running) {
            if (serverLevel.getGameTime() % 20 == 0) {
                refreshConnectionSummary();
            }
            updateActiveState(false);
            return;
        }
        tickCounter++;
        if (tickCounter < SpatialQuarryMath.ticksPerBlock(config.speedTier())) {
            return;
        }
        tickCounter = 0;
        executeQuarryStep(serverLevel);
    }

    /** Executes one quarry scan/mine cycle. Returns true if a block was actually extracted into network storage. */
    public boolean executeQuarryStep(ServerLevel serverLevel) {
        FieldWirelessLink.Resolution conn = resolveConnection();
        if (!conn.ok()) {
            statusText = conn.error().isEmpty() ? "Нет активной сети" : conn.error();
            updateActiveState(false);
            return false;
        }
        if (!AutomationMath.redstoneAllows(config.redstoneMode(), serverLevel.hasNeighborSignal(worldPosition))) {
            statusText = "Отключён сигналом редстоуна";
            updateActiveState(false);
            return false;
        }
        if (finished) {
            running = false;
            statusText = "Добыча завершена (" + minedCount + " бл.)";
            updateActiveState(false);
            return false;
        }

        ensureScanInitialized();
        ResourceNetwork effNet = conn.network();
        ControllerBlockEntity ctrl = conn.controller();
        int r = config.radius();
        int minX = worldPosition.getX() - r;
        int maxX = worldPosition.getX() + r;
        int minZ = worldPosition.getZ() - r;
        int maxZ = worldPosition.getZ() + r;
        int minY = serverLevel.getMinY() + 1;

        int feCost =
                SpatialQuarryMath.totalEnergyPerBlock(
                        config.speedTier(), config.enchantMode(), conn.energyTaxMultiplier());

        for (int step = 0; step < MAX_SCAN_STEPS_PER_PULSE; step++) {
            if (scanY < minY) {
                finished = true;
                running = false;
                statusText = "Добыча завершена (" + minedCount + " бл.)";
                updateActiveState(false);
                setChanged();
                syncClient();
                return false;
            }

            BlockPos candidate = new BlockPos(scanX, scanY, scanZ);
            if (!serverLevel.isLoaded(candidate)) {
                advanceCursor(minX, maxX, minZ, maxZ);
                continue;
            }

            BlockState targetState = serverLevel.getBlockState(candidate);
            if (!shouldMineBlock(serverLevel, candidate, targetState)) {
                advanceCursor(minX, maxX, minZ, maxZ);
                continue;
            }

            // Found a mineable target! Check FE and storage space BEFORE modifying world.
            if (!consumeNetworkEnergy(effNet, ctrl, feCost)) {
                statusText = "Недостаточно энергии (" + feCost + " FE)";
                updateActiveState(false);
                return false;
            }

            ItemStack virtualTool = BlockBreakerBlockEntity.buildVirtualTool(serverLevel, config.enchantMode());
            BlockEntity targetBe = serverLevel.getBlockEntity(candidate);
            List<ItemStack> drops = Block.getDrops(targetState, serverLevel, candidate, targetBe, null, virtualTool);
            for (ItemStack drop : drops) {
                if (drop.isEmpty()) {
                    continue;
                }
                if (!effNet.insertItem(drop.copy(), true).isEmpty()) {
                    refundNetworkEnergy(effNet, ctrl, feCost);
                    statusText = "Хранилище сети переполнено";
                    updateActiveState(false);
                    return false;
                }
            }

            BlockState replacement =
                    config.mode() == SpatialQuarryMath.MODE_CLEAN_REPLACE
                            ? (candidate.getY() < 0 ? Blocks.DEEPSLATE : Blocks.STONE).defaultBlockState()
                            : Blocks.AIR.defaultBlockState();
            serverLevel.setBlock(candidate, replacement, Block.UPDATE_ALL);

            for (ItemStack drop : drops) {
                if (!drop.isEmpty()) {
                    ItemStack rem = effNet.insertItem(drop.copy(), false);
                    if (!rem.isEmpty()) {
                        Block.popResource(serverLevel, worldPosition.above(), rem);
                    }
                }
            }

            minedCount++;
            advanceCursor(minX, maxX, minZ, maxZ);
            statusText = "Y=" + scanY + " · Добыто: " + minedCount + " (" + feCost + " FE/бл)";
            updateActiveState(true);
            setChanged();
            return true;
        }

        statusText = "Сканирование Y=" + scanY + " · Добыто: " + minedCount;
        updateActiveState(true);
        return false;
    }

    private void advanceCursor(int minX, int maxX, int minZ, int maxZ) {
        scanX++;
        if (scanX > maxX) {
            scanX = minX;
            scanZ++;
            if (scanZ > maxZ) {
                scanZ = minZ;
                scanY--;
            }
        }
    }

    private boolean shouldMineBlock(ServerLevel serverLevel, BlockPos pos, BlockState state) {
        if (pos.equals(worldPosition) || state.isAir() || (!state.getFluidState().isEmpty() && state.canBeReplaced())) {
            return false;
        }
        String blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        if (AutomationMath.isUnbreakableBlockId(blockId) || state.getDestroySpeed(serverLevel, pos) < 0.0f) {
            return false;
        }
        // Protect SRN blocks so a quarry never eats its own cables/controller!
        if (blockId.startsWith("simple_resource_network:")) {
            return false;
        }
        if (!filterTemplate.isEmpty()) {
            Item item = state.getBlock().asItem();
            return item != Items.AIR && item == filterTemplate.getItem();
        }
        if (config.mode() == SpatialQuarryMath.MODE_CLEAN_REPLACE) {
            return state.is(COMMON_ORES) || SpatialQuarryMath.isValuableOreId(blockId);
        }
        return !(config.skipTrash() && SpatialQuarryMath.isTrashBlockId(blockId));
    }

    private static boolean consumeNetworkEnergy(ResourceNetwork effNet, ControllerBlockEntity ctrl, int required) {
        if (required <= 0) {
            return true;
        }
        int pulledPool = (int) Math.min(required, Math.max(0L, effNet.extractPool(NetworkPoolType.ENERGY, required)));
        int remaining = required - pulledPool;
        int pulledCtrl = 0;
        if (remaining > 0 && ctrl.getEnergyStorage().getEnergyStored() >= remaining) {
            pulledCtrl = ctrl.getEnergyStorage().extractEnergy(remaining, false);
        }
        if (pulledPool + pulledCtrl >= required) {
            return true;
        }
        if (pulledPool > 0) {
            effNet.insertPool(NetworkPoolType.ENERGY, pulledPool);
        }
        if (pulledCtrl > 0) {
            ctrl.getEnergyStorage().receiveEnergy(pulledCtrl, false);
        }
        return false;
    }

    private static void refundNetworkEnergy(ResourceNetwork effNet, ControllerBlockEntity ctrl, int amount) {
        long accepted = effNet.insertPool(NetworkPoolType.ENERGY, amount);
        int leftover = (int) Math.max(0L, amount - accepted);
        if (leftover > 0) {
            ctrl.getEnergyStorage().receiveEnergy(leftover, false);
        }
    }

    private void updateActiveState(boolean nextActive) {
        if (level != null && !level.isClientSide()) {
            BlockState st = getBlockState();
            if (st.hasProperty(SpatialQuarryBlock.ACTIVE) && st.getValue(SpatialQuarryBlock.ACTIVE) != nextActive) {
                level.setBlock(worldPosition, st.setValue(SpatialQuarryBlock.ACTIVE, nextActive), Block.UPDATE_ALL);
            }
        }
    }

    private void syncClient() {
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public String describeForTopology() {
        return (config.mode() == SpatialQuarryMath.MODE_CLEAN_REPLACE ? "Чистая" : "Полная")
                + " · R"
                + config.radius()
                + " · "
                + minedCount
                + " бл.";
    }

    public void writeOpeningData(RegistryFriendlyByteBuf buf) {
        refreshConnectionSummary();
        buf.writeBlockPos(worldPosition);
        config.write(buf);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, filterTemplate);
        buf.writeBoolean(running);
        buf.writeBoolean(resolveConnection().ok());
        buf.writeVarInt(getCurrentScanY());
        buf.writeVarLong(minedCount);
        buf.writeVarInt(lastEnergyTax);
        buf.writeUtf(connectionLabel == null ? "" : connectionLabel, QuarryFeature.MAX_STR);
        buf.writeUtf(statusText == null ? "" : statusText, QuarryFeature.MAX_STR);
    }

    public QuarryFeature.QuarryStatePayload createStatePayload(int containerId) {
        FieldWirelessLink.Resolution conn = resolveConnection();
        return new QuarryFeature.QuarryStatePayload(
                containerId,
                worldPosition,
                config,
                filterTemplate.copy(),
                running,
                conn.ok(),
                getCurrentScanY(),
                minedCount,
                conn.energyTaxMultiplier(),
                conn.label(),
                statusText == null ? "" : statusText);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) {
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        FieldWirelessLink.unregisterMachine(level, worldPosition);
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        FieldWirelessLink.unregisterMachine(level, worldPosition);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.simple_resource_network.spatial_quarry");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inv, Player player) {
        return new SpatialQuarryMenu(containerId, inv, this);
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
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("Radius", config.radius());
        output.putInt("Mode", config.mode());
        output.putInt("SpeedTier", config.speedTier());
        output.putInt("EnchantMode", config.enchantMode());
        output.putBoolean("SkipTrash", config.skipTrash());
        output.putBoolean("ShowBounds", config.showBounds());
        output.putInt("RedstoneMode", config.redstoneMode());
        output.putBoolean("Running", running);
        output.putBoolean("Finished", finished);
        output.putBoolean("ScanInit", scanInitialized);
        output.putInt("ScanX", scanX);
        output.putInt("ScanY", scanY);
        output.putInt("ScanZ", scanZ);
        output.putLong("MinedCount", minedCount);
        if (!filterTemplate.isEmpty()) {
            output.store("Filter", ItemStack.OPTIONAL_CODEC, filterTemplate);
        }
        if (remoteRelay != null) {
            output.store("RemoteRelay", NetworkLinkData.CODEC, remoteRelay);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        config =
                new SpatialQuarryMath.QuarryConfig(
                        input.getIntOr("Radius", SpatialQuarryMath.DEFAULT_RADIUS),
                        input.getIntOr("Mode", SpatialQuarryMath.MODE_CLEAN_REPLACE),
                        input.getIntOr("SpeedTier", 1),
                        input.getIntOr("EnchantMode", SpatialQuarryMath.ENCHANT_NORMAL),
                        input.getBooleanOr("SkipTrash", true),
                        input.getBooleanOr("ShowBounds", true),
                        input.getIntOr("RedstoneMode", SpatialQuarryMath.RS_ALWAYS));
        running = input.getBooleanOr("Running", false);
        finished = input.getBooleanOr("Finished", false);
        scanInitialized = input.getBooleanOr("ScanInit", false);
        scanX = input.getIntOr("ScanX", worldPosition.getX());
        scanY = input.getIntOr("ScanY", worldPosition.getY() - 1);
        scanZ = input.getIntOr("ScanZ", worldPosition.getZ());
        minedCount = Math.max(0L, input.getLongOr("MinedCount", 0L));
        filterTemplate = input.read("Filter", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
        remoteRelay = input.read("RemoteRelay", NetworkLinkData.CODEC).orElse(null);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
