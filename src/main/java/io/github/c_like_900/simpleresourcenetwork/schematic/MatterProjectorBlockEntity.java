package io.github.c_like_900.simpleresourcenetwork.schematic;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.network.FieldWirelessLink;
import io.github.c_like_900.simpleresourcenetwork.network.IFieldWirelessMachine;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.items.ItemStackHandler;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Matter Projector (Проектор материи) BlockEntity: builds single or 3D-tiled Blueprint schematics directly from
 * connected Resource Network storage using FE power, with optional block dismantling back into the network, 1-click
 * missing-material autocraft ordering, and live world hologram &amp; materialization beam projection.
 */
public final class MatterProjectorBlockEntity extends BlockEntity
        implements INetworkNode, IFieldWirelessMachine, MenuProvider {
    public static final int STATUS_IDLE = 0;
    public static final int STATUS_BUILDING = 1;
    public static final int STATUS_PAUSED = 2;
    public static final int STATUS_WAITING_RESOURCES = 3;
    public static final int STATUS_WAITING_ENERGY = 4;
    public static final int STATUS_TILING_LOCKED = 5;
    public static final int STATUS_OUT_OF_RANGE = 6;
    public static final int STATUS_COMPLETED = 7;

    private static final int CONTROLLER_ENERGY_RESERVE = 100;
    private static final int BEAM_DISPLAY_TICKS = 14;
    private static final int MAX_SKIP_SCAN_PER_PULSE = 256;

    public enum ReplaceMode {
        AIR_ONLY(0, "air", "Только воздух"),
        SOFT_BLOCKS(1, "soft", "Мягкие/трава"),
        DISMANTLE(2, "dismantle", "Разбирать в сеть");

        private final int id;
        private final String key;
        private final String label;

        ReplaceMode(int id, String key, String label) {
            this.id = id;
            this.key = key;
            this.label = label;
        }

        public int id() {
            return id;
        }

        public String key() {
            return key;
        }

        public String label() {
            return label;
        }

        public static ReplaceMode byId(int id) {
            for (ReplaceMode m : values()) {
                if (m.id == id) {
                    return m;
                }
            }
            return AIR_ONLY;
        }

        public static ReplaceMode byKey(String key) {
            for (ReplaceMode m : values()) {
                if (m.key.equalsIgnoreCase(key)) {
                    return m;
                }
            }
            return AIR_ONLY;
        }
    }

    private ResourceNetwork network;
    private @Nullable NetworkLinkData remoteRelay;

    private final ItemStackHandler blueprintInventory =
            new ItemStackHandler(1) {
                @Override
                public boolean isItemValid(int slot, ItemStack stack) {
                    return slot == 0
                            && (stack.is(SchematicFeature.BLUEPRINT.get())
                                    || stack.is(SchematicFeature.BLANK_BLUEPRINT.get()));
                }

                @Override
                public int getSlotLimit(int slot) {
                    return 1;
                }

                @Override
                protected void onContentsChanged(int slot) {
                    if (!loading) {
                        onBlueprintChanged();
                    }
                }
            };

    private boolean loading = false;
    private int status = STATUS_IDLE;
    private String statusDetail = "";
    private ReplaceMode replaceMode = ReplaceMode.AIR_ONLY;
    private SchematicContent.BuildOrder buildOrder = SchematicContent.BuildOrder.LAYER_BY_LAYER;
    private boolean skipMissing = false;
    private boolean showHologram = true;

    private int cursorIndex = 0;
    private int placedCount = 0;
    private int totalCount = 0;
    private int tickCounter = 0;

    // Runtime cached plan (rebuilt lazily on server from SchematicStorage)
    private @Nullable List<SchematicContent.PlacedBlock> cachedPlan;
    private String cachedPlanKey = "";

    // Client-synced holographic beam & preview state
    private @Nullable BlockPos activeBeamTarget;
    private int beamTicksRemaining = 0;
    private BlueprintData clientBlueprint = BlueprintData.EMPTY;

    public MatterProjectorBlockEntity(BlockPos pos, BlockState state) {
        super(SchematicFeature.PROJECTOR_ENTITY.get(), pos, state);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.simple_resource_network.matter_projector");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new MatterProjectorMenu(containerId, playerInventory, this);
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
    public @Nullable NetworkLinkData getRemoteRelay() {
        return remoteRelay;
    }

    @Override
    public void setRemoteRelay(@Nullable NetworkLinkData relay) {
        this.remoteRelay = relay;
        if (relay == null) {
            FieldWirelessLink.unregisterMachine(level, worldPosition);
        }
        syncBlockStateAndClient();
    }

    public FieldWirelessLink.Resolution resolveConnection() {
        return FieldWirelessLink.resolve(level, worldPosition, network, remoteRelay);
    }

    public @Nullable ResourceNetwork effectiveNetwork() {
        return resolveConnection().network();
    }

    public boolean isEffectivelyConnected() {
        return resolveConnection().ok();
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

    public ItemStackHandler getBlueprintInventory() {
        return blueprintInventory;
    }

    public BlueprintData getBlueprintData() {
        if (level != null && level.isClientSide()) {
            return clientBlueprint;
        }
        ItemStack stack = blueprintInventory.getStackInSlot(0);
        if (stack.is(SchematicFeature.BLUEPRINT.get())) {
            return BlueprintItem.getData(stack);
        }
        return BlueprintData.EMPTY;
    }

    public int getStatus() {
        return status;
    }

    public String getStatusDetail() {
        return statusDetail;
    }

    public ReplaceMode getReplaceMode() {
        return replaceMode;
    }

    public SchematicContent.BuildOrder getBuildOrder() {
        return buildOrder;
    }

    public boolean isSkipMissing() {
        return skipMissing;
    }

    public boolean isShowHologram() {
        return showHologram;
    }

    public int getPlacedCount() {
        return placedCount;
    }

    public int getTotalCount() {
        return totalCount;
    }

    public @Nullable BlockPos getActiveBeamTarget() {
        return activeBeamTarget;
    }

    public int getSpeedLevel() {
        ControllerBlockEntity ctrl = activeController();
        return ctrl == null ? 0 : ctrl.getProjectorSpeedLevel();
    }

    public int getRangeLevel() {
        ControllerBlockEntity ctrl = activeController();
        return ctrl == null ? 0 : ctrl.getProjectorRangeLevel();
    }

    public int getTilingLevel() {
        ControllerBlockEntity ctrl = activeController();
        return ctrl == null ? 0 : ctrl.getProjectorTilingLevel();
    }

    public int getSmartBuildLevel() {
        ControllerBlockEntity ctrl = activeController();
        return ctrl == null ? 0 : ctrl.getProjectorSmartBuildLevel();
    }

    public boolean isSmartBuildUnlocked() {
        return SchematicLimits.isSmartBuildUnlocked(getSmartBuildLevel());
    }

    private @Nullable ControllerBlockEntity activeController() {
        return resolveConnection().controller();
    }

    private void onBlueprintChanged() {
        cachedPlan = null;
        cachedPlanKey = "";
        cursorIndex = 0;
        placedCount = 0;
        totalCount = 0;
        activeBeamTarget = null;
        beamTicksRemaining = 0;
        if (status == STATUS_BUILDING
                || status == STATUS_PAUSED
                || status == STATUS_WAITING_RESOURCES
                || status == STATUS_WAITING_ENERGY
                || status == STATUS_TILING_LOCKED
                || status == STATUS_OUT_OF_RANGE
                || status == STATUS_COMPLETED) {
            status = STATUS_IDLE;
            statusDetail = "";
        }
        syncBlockStateAndClient();
    }

    // =========================================================================
    // Player Control Actions
    // =========================================================================

    public boolean startBuilding() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        FieldWirelessLink.Resolution conn = resolveConnection();
        if (!conn.ok()) {
            status = STATUS_WAITING_ENERGY;
            statusDetail = conn.error().isEmpty() ? "Нет активной сети" : conn.error();
            syncBlockStateAndClient();
            return false;
        }
        BlueprintData data = getBlueprintData();
        if (!data.hasSchematic() || !data.placed()) {
            status = STATUS_IDLE;
            statusDetail = !data.hasSchematic() ? "Вставьте записанный чертёж" : "Разместите голограмму в мире (ПКМ)";
            syncBlockStateAndClient();
            return false;
        }
        if (!validateTilingAndRange(data)) {
            syncBlockStateAndClient();
            return false;
        }
        if (replaceMode == ReplaceMode.DISMANTLE && !isSmartBuildUnlocked()) {
            replaceMode = ReplaceMode.SOFT_BLOCKS;
        }
        List<SchematicContent.PlacedBlock> plan = ensurePlan(serverLevel, data);
        if (plan == null || plan.isEmpty()) {
            status = STATUS_IDLE;
            statusDetail = "Файл чертежа не найден на сервере";
            syncBlockStateAndClient();
            return false;
        }
        if (status == STATUS_COMPLETED || status == STATUS_IDLE) {
            cursorIndex = 0;
        }
        ProgressSummary summary = recountProgress(serverLevel, plan);
        if (summary.done() >= totalCount) {
            status = STATUS_COMPLETED;
            statusDetail = "Постройка уже завершена";
            syncBlockStateAndClient();
            return true;
        }
        if (summary.buildableRemaining() == 0 && summary.obstructedRemaining() > 0) {
            status = STATUS_PAUSED;
            statusDetail = "Мешают " + summary.obstructedRemaining() + " бл. (смени «Замена»)";
            activeBeamTarget = null;
            beamTicksRemaining = 0;
            syncBlockStateAndClient();
            return false;
        }
        status = STATUS_BUILDING;
        statusDetail = "";
        syncBlockStateAndClient();
        return true;
    }

    public void pauseBuilding() {
        if (status == STATUS_BUILDING || status == STATUS_WAITING_RESOURCES || status == STATUS_WAITING_ENERGY) {
            status = STATUS_PAUSED;
            statusDetail = "На паузе";
            activeBeamTarget = null;
            beamTicksRemaining = 0;
            syncBlockStateAndClient();
        }
    }

    public void stopBuilding() {
        status = STATUS_IDLE;
        statusDetail = "";
        cursorIndex = 0;
        activeBeamTarget = null;
        beamTicksRemaining = 0;
        syncBlockStateAndClient();
    }

    public void cycleReplaceMode() {
        int nextId = (replaceMode.id() + 1) % ReplaceMode.values().length;
        ReplaceMode next = ReplaceMode.byId(nextId);
        if (next == ReplaceMode.DISMANTLE && !isSmartBuildUnlocked()) {
            next = ReplaceMode.AIR_ONLY;
        }
        replaceMode = next;
        setChanged();
    }

    public void setReplaceMode(ReplaceMode mode) {
        if (mode == null) {
            return;
        }
        if (mode == ReplaceMode.DISMANTLE && !isSmartBuildUnlocked()) {
            this.replaceMode = ReplaceMode.SOFT_BLOCKS;
        } else {
            this.replaceMode = mode;
        }
        setChanged();
    }

    public void cycleBuildOrder() {
        buildOrder = buildOrder.next();
        cachedPlan = null;
        cachedPlanKey = "";
        cursorIndex = 0;
        setChanged();
    }

    public void toggleSkipMissing() {
        skipMissing = !skipMissing;
        setChanged();
    }

    public void setSkipMissing(boolean skipMissing) {
        this.skipMissing = skipMissing;
        setChanged();
    }

    public void toggleShowHologram() {
        showHologram = !showHologram;
        syncBlockStateAndClient();
    }

    public boolean orderMissingMaterial(Item targetItem) {
        ResourceNetwork effNet = effectiveNetwork();
        if (!(level instanceof ServerLevel serverLevel)
                || targetItem == null
                || effNet == null
                || !effNet.isActive()
                || !isSmartBuildUnlocked()) {
            return false;
        }
        for (MatterProjectorPayloads.MaterialRow row : computeMaterialRows(serverLevel)) {
            if (row.item().getItem() == targetItem) {
                int deficit = row.needed() - row.inNetwork();
                if (deficit <= 0) {
                    return false;
                }
                PatternData pattern = effNet.findPatternForOutput(row.item());
                if (pattern == null) {
                    return false;
                }
                int order = Math.min(ResourceNetwork.MAX_CRAFT_REQUEST_COUNT, deficit);
                return effNet.requestCraft(pattern, order);
            }
        }
        return false;
    }

    public int orderAllMissingMaterials() {
        ResourceNetwork effNet = effectiveNetwork();
        if (!(level instanceof ServerLevel serverLevel)
                || effNet == null
                || !effNet.isActive()
                || !isSmartBuildUnlocked()) {
            return 0;
        }
        int ordered = 0;
        for (MatterProjectorPayloads.MaterialRow row : computeMaterialRows(serverLevel)) {
            int deficit = row.needed() - row.inNetwork();
            if (deficit <= 0 || !row.craftable()) {
                continue;
            }
            PatternData pattern = effNet.findPatternForOutput(row.item());
            if (pattern != null) {
                int order = Math.min(ResourceNetwork.MAX_CRAFT_REQUEST_COUNT, deficit);
                if (effNet.requestCraft(pattern, order)) {
                    ordered++;
                }
            }
        }
        return ordered;
    }

    // =========================================================================
    // Tick & Materialization Engine
    // =========================================================================

    public void serverTick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        if (beamTicksRemaining > 0) {
            beamTicksRemaining--;
            if (beamTicksRemaining == 0 && activeBeamTarget != null) {
                activeBeamTarget = null;
                syncBlockStateAndClient();
            }
        }

        boolean activeMode =
                status == STATUS_BUILDING || status == STATUS_WAITING_RESOURCES || status == STATUS_WAITING_ENERGY;
        if (!activeMode) {
            updateActiveBlockProperty(false);
            return;
        }

        FieldWirelessLink.Resolution conn = resolveConnection();
        if (!conn.ok()) {
            status = STATUS_WAITING_ENERGY;
            statusDetail = conn.error().isEmpty() ? "Сеть неактивна" : conn.error();
            updateActiveBlockProperty(false);
            return;
        }
        ResourceNetwork effNet = conn.network();

        BlueprintData data = getBlueprintData();
        if (!data.hasSchematic() || !data.placed()) {
            stopBuilding();
            return;
        }
        if (!validateTilingAndRange(data)) {
            syncBlockStateAndClient();
            return;
        }
        if (replaceMode == ReplaceMode.DISMANTLE && !isSmartBuildUnlocked()) {
            replaceMode = ReplaceMode.SOFT_BLOCKS;
        }

        int speedLevel = getSpeedLevel();
        int interval = SchematicLimits.placementIntervalTicks(speedLevel);
        tickCounter++;
        if (tickCounter < interval) {
            return;
        }
        tickCounter = 0;

        List<SchematicContent.PlacedBlock> plan = ensurePlan(serverLevel, data);
        if (plan == null || plan.isEmpty()) {
            stopBuilding();
            return;
        }

        int batch = SchematicLimits.placementBatchSize(speedLevel);
        int energyCost = SchematicLimits.energyPerBlock(speedLevel) * conn.energyTaxMultiplier();
        int placedThisPulse = 0;
        int scanned = 0;
        boolean sawMissingResource = false;
        String missingItemName = "";

        while (placedThisPulse < batch && scanned < MAX_SKIP_SCAN_PER_PULSE && cursorIndex < plan.size()) {
            SchematicContent.PlacedBlock entry = plan.get(cursorIndex);
            scanned++;
            BlockPos targetPos = entry.worldPos();
            if (!serverLevel.isLoaded(targetPos)) {
                cursorIndex++;
                continue;
            }
            BlockState existing = serverLevel.getBlockState(targetPos);
            if (SchematicMaterialMapper.statesEquivalentAt(serverLevel, targetPos, existing, entry.state())) {
                cursorIndex++;
                continue;
            }
            if (!canReplaceAt(serverLevel, targetPos, existing)) {
                cursorIndex++;
                continue;
            }

            // 1. Check required item availability in network first (simulate)
            ItemStack req = entry.requiredItem();
            ItemStack simItem = effNet.extractItem(req, req.getCount(), true);
            if (simItem.getCount() < req.getCount()) {
                sawMissingResource = true;
                missingItemName = req.getHoverName().getString();
                if (skipMissing) {
                    cursorIndex++;
                    continue;
                }
                status = STATUS_WAITING_RESOURCES;
                statusDetail = "Не хватает: " + missingItemName;
                updateActiveBlockProperty(false);
                setChanged();
                return;
            }

            // 2. Pull required FE energy from network
            if (!consumeNetworkEnergy(effNet, energyCost)) {
                status = STATUS_WAITING_ENERGY;
                statusDetail = "Недостаточно FE (" + energyCost + " FE/блок)";
                updateActiveBlockProperty(false);
                setChanged();
                return;
            }

            // 3. Extract real item(s) from network
            ItemStack taken = effNet.extractItem(req, req.getCount(), false);
            if (taken.getCount() < req.getCount()) {
                if (!taken.isEmpty()) {
                    effNet.insertItem(taken, false);
                }
                refundNetworkEnergy(effNet, energyCost);
                status = STATUS_WAITING_RESOURCES;
                statusDetail = "Не хватает: " + req.getHoverName().getString();
                updateActiveBlockProperty(false);
                setChanged();
                return;
            }

            // 4. Dismantle obstructing block into network when DISMANTLE mode is active
            if (!existing.isAir()
                    && !existing.canBeReplaced()
                    && !(existing.getBlock() instanceof LiquidBlock)
                    && replaceMode == ReplaceMode.DISMANTLE) {
                dismantleIntoNetwork(serverLevel, targetPos, existing, effNet);
            }

            // 5. Place target block (and multi-part upper/head half if door/tall plant/bed)
            placeBlockFromBlueprint(serverLevel, targetPos, entry);

            cursorIndex++;
            placedThisPulse++;
            activeBeamTarget = targetPos;
            beamTicksRemaining = BEAM_DISPLAY_TICKS;
        }

        if (placedThisPulse > 0) {
            status = STATUS_BUILDING;
            statusDetail = "";
            recountProgress(serverLevel, plan);
            updateActiveBlockProperty(true);
            syncBlockStateAndClient();
        }

        if (cursorIndex >= plan.size()) {
            ProgressSummary summary = recountProgress(serverLevel, plan);
            if (summary.done() >= totalCount) {
                status = STATUS_COMPLETED;
                statusDetail = "Постройка завершена";
                activeBeamTarget = null;
                beamTicksRemaining = 0;
                serverLevel.playSound(null, worldPosition, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.5f, 1.25f);
                syncBlockStateAndClient();
            } else if (summary.buildableRemaining() == 0 && summary.obstructedRemaining() > 0) {
                // Every remaining position is blocked by an existing block in the current ReplaceMode: stop cleanly!
                cursorIndex = 0;
                status = STATUS_PAUSED;
                statusDetail = "Мешают " + summary.obstructedRemaining() + " бл. (смени «Замена»)";
                activeBeamTarget = null;
                beamTicksRemaining = 0;
                updateActiveBlockProperty(false);
                syncBlockStateAndClient();
            } else if (skipMissing) {
                // Loop back to retry skipped missing blocks when they arrive
                cursorIndex = 0;
                if (sawMissingResource) {
                    status = STATUS_WAITING_RESOURCES;
                    statusDetail = "Ожидание: " + missingItemName;
                    updateActiveBlockProperty(false);
                }
                setChanged();
            } else {
                cursorIndex = 0;
                setChanged();
            }
        }
    }

    private boolean validateTilingAndRange(BlueprintData data) {
        BlueprintTransform.TiledBounds bounds = data.tiledBounds();
        int tilingLevel = getTilingLevel();
        if (!SchematicLimits.fitsTilingLimit(tilingLevel, bounds)) {
            status = STATUS_TILING_LOCKED;
            if (tilingLevel <= 0) {
                statusDetail = "Шаблонирование закрыто (откройте в Контроллере)";
            } else {
                statusDetail =
                        String.format(
                                Locale.ROOT,
                                "Размер %d×%d×%d (%,d бл.) > лимита ур. %d",
                                bounds.totalX(),
                                bounds.totalY(),
                                bounds.totalZ(),
                                bounds.totalVolume(),
                                tilingLevel);
            }
            updateActiveBlockProperty(false);
            return false;
        }
        int maxRange = SchematicLimits.projectionRange(getRangeLevel());
        double farthestDist = farthestCornerDistance(bounds);
        if (farthestDist > maxRange) {
            status = STATUS_OUT_OF_RANGE;
            statusDetail = String.format(Locale.ROOT, "Вне радиуса проекции (%.0f / %d бл.)", farthestDist, maxRange);
            updateActiveBlockProperty(false);
            return false;
        }
        return true;
    }

    private double farthestCornerDistance(BlueprintTransform.TiledBounds bounds) {
        double dx =
                Math.max(
                        Math.abs(bounds.minX() - worldPosition.getX()), Math.abs(bounds.maxX() - worldPosition.getX()));
        double dy =
                Math.max(
                        Math.abs(bounds.minY() - worldPosition.getY()), Math.abs(bounds.maxY() - worldPosition.getY()));
        double dz =
                Math.max(
                        Math.abs(bounds.minZ() - worldPosition.getZ()), Math.abs(bounds.maxZ() - worldPosition.getZ()));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private boolean canReplaceAt(ServerLevel serverLevel, BlockPos pos, BlockState existing) {
        if (pos.equals(worldPosition)) {
            return false;
        }
        ControllerBlockEntity ctrl = activeController();
        if (ctrl != null && pos.equals(ctrl.getBlockPos())) {
            return false;
        }
        if (existing.isAir()) {
            return true;
        }
        if (replaceMode == ReplaceMode.AIR_ONLY) {
            return false;
        }
        if (existing.canBeReplaced() || existing.getBlock() instanceof LiquidBlock) {
            return true;
        }
        if (replaceMode == ReplaceMode.DISMANTLE && isSmartBuildUnlocked()) {
            return existing.getDestroySpeed(serverLevel, pos) >= 0.0f && !SchematicMaterialMapper.isIgnorable(existing);
        }
        return false;
    }

    private void dismantleIntoNetwork(
            ServerLevel serverLevel, BlockPos pos, BlockState existing, @Nullable ResourceNetwork effNet) {
        BlockEntity existingBe = serverLevel.getBlockEntity(pos);
        ItemStack tool = dismantleToolFor(existing);
        List<ItemStack> drops = Block.getDrops(existing, serverLevel, pos, existingBe, null, tool);
        serverLevel.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        for (ItemStack drop : drops) {
            if (drop == null || drop.isEmpty()) {
                continue;
            }
            ItemStack remainder = effNet != null && effNet.isActive() ? effNet.insertItem(drop.copy(), false) : drop;
            if (!remainder.isEmpty()) {
                Containers.dropItemStack(serverLevel, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, remainder);
            }
        }
    }

    private static ItemStack dismantleToolFor(BlockState state) {
        if (state.is(BlockTags.MINEABLE_WITH_AXE)) {
            return new ItemStack(Items.NETHERITE_AXE);
        }
        if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
            return new ItemStack(Items.NETHERITE_SHOVEL);
        }
        if (state.is(BlockTags.MINEABLE_WITH_HOE)) {
            return new ItemStack(Items.NETHERITE_HOE);
        }
        return new ItemStack(Items.NETHERITE_PICKAXE);
    }

    private void placeBlockFromBlueprint(
            ServerLevel serverLevel, BlockPos targetPos, SchematicContent.PlacedBlock entry) {
        BlockState state = entry.state();
        serverLevel.setBlock(targetPos, state, Block.UPDATE_ALL);
        if (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof DoublePlantBlock) {
            BlockPos above = targetPos.above();
            if (serverLevel.isLoaded(above)
                    && (serverLevel.getBlockState(above).isAir() || serverLevel.getBlockState(above).canBeReplaced())
                    && state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
                serverLevel.setBlock(
                        above,
                        state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER),
                        Block.UPDATE_ALL);
            }
        } else if (state.getBlock() instanceof BedBlock && state.hasProperty(BedBlock.FACING)) {
            Direction dir = state.getValue(BedBlock.FACING);
            BlockPos headPos = targetPos.relative(dir);
            if (serverLevel.isLoaded(headPos)
                    && (serverLevel.getBlockState(headPos).isAir()
                            || serverLevel.getBlockState(headPos).canBeReplaced())) {
                serverLevel.setBlock(
                        headPos, state.setValue(BlockStateProperties.BED_PART, BedPart.HEAD), Block.UPDATE_ALL);
            }
        }
        if (entry.safeNbt() != null && !entry.safeNbt().isEmpty()) {
            BlockEntity placedBe = serverLevel.getBlockEntity(targetPos);
            if (placedBe != null) {
                try {
                    placedBe.loadWithComponents(
                            TagValueInput.create(
                                    ProblemReporter.DISCARDING, serverLevel.registryAccess(), entry.safeNbt()));
                    placedBe.setChanged();
                } catch (RuntimeException ignored) {
                    // Ignore incompatible cosmetic NBT keys gracefully.
                }
            }
        }
        serverLevel.sendParticles(
                new DustParticleOptions(0x4EE8F5, 0.9f),
                targetPos.getX() + 0.5,
                targetPos.getY() + 0.5,
                targetPos.getZ() + 0.5,
                4,
                0.28,
                0.28,
                0.28,
                0.01);
        serverLevel.playSound(
                null,
                targetPos,
                state.getSoundType(serverLevel, targetPos, null).getPlaceSound(),
                SoundSource.BLOCKS,
                0.35f,
                1.15f);
    }

    private boolean consumeNetworkEnergy(@Nullable ResourceNetwork effNet, int required) {
        if (required <= 0) {
            return true;
        }
        if (effNet == null || !effNet.isActive()) {
            return false;
        }
        int pulledPool = (int) Math.min(required, Math.max(0L, effNet.extractPool(NetworkPoolType.ENERGY, required)));
        int remaining = required - pulledPool;
        int pulledController = 0;
        if (remaining > 0) {
            ControllerBlockEntity ctrl = effNet.getController();
            if (ctrl != null) {
                int avail = Math.max(0, ctrl.getEnergyStorage().getEnergyStored() - CONTROLLER_ENERGY_RESERVE);
                if (avail >= remaining) {
                    pulledController = ctrl.getEnergyStorage().extractEnergy(remaining, false);
                }
            }
        }
        if (pulledPool + pulledController >= required) {
            return true;
        }
        if (pulledPool > 0) {
            effNet.insertPool(NetworkPoolType.ENERGY, pulledPool);
        }
        if (pulledController > 0 && effNet.getController() != null) {
            effNet.getController().getEnergyStorage().receiveEnergy(pulledController, false);
        }
        return false;
    }

    private void refundNetworkEnergy(@Nullable ResourceNetwork effNet, int amount) {
        if (amount <= 0 || effNet == null || !effNet.isActive()) {
            return;
        }
        long accepted = effNet.insertPool(NetworkPoolType.ENERGY, amount);
        int leftover = (int) Math.max(0L, amount - accepted);
        if (leftover > 0 && effNet.getController() != null) {
            effNet.getController().getEnergyStorage().receiveEnergy(leftover, false);
        }
    }

    private @Nullable List<SchematicContent.PlacedBlock> ensurePlan(ServerLevel serverLevel, BlueprintData data) {
        String key = data.contentHash() + "|" + data.anchorPos().asLong() + "|" + data.transform() + "|" + buildOrder;
        if (cachedPlan != null && key.equals(cachedPlanKey)) {
            return cachedPlan;
        }
        SchematicContent content =
                SchematicStorage.loadServerSchematic(
                        serverLevel.getServer(), data.contentHash(), serverLevel.registryAccess());
        if (content == null) {
            cachedPlan = null;
            cachedPlanKey = "";
            totalCount = 0;
            return null;
        }
        cachedPlan = content.buildPlan(data.anchorPos(), data.transform(), buildOrder);
        cachedPlanKey = key;
        totalCount = cachedPlan.size();
        return cachedPlan;
    }

    private record ProgressSummary(int done, int buildableRemaining, int obstructedRemaining) {}

    private ProgressSummary recountProgress(ServerLevel serverLevel, List<SchematicContent.PlacedBlock> plan) {
        int done = 0;
        int buildable = 0;
        int obstructed = 0;
        for (SchematicContent.PlacedBlock entry : plan) {
            BlockPos pos = entry.worldPos();
            if (!serverLevel.isLoaded(pos)) {
                continue;
            }
            BlockState existing = serverLevel.getBlockState(pos);
            if (SchematicMaterialMapper.statesEquivalentAt(serverLevel, pos, existing, entry.state())) {
                done++;
            } else if (canReplaceAt(serverLevel, pos, existing)) {
                buildable++;
            } else {
                obstructed++;
            }
        }
        placedCount = done;
        totalCount = plan.size();
        return new ProgressSummary(done, buildable, obstructed);
    }

    /** Builds the live missing/available material checklist synced to the Projector GUI. */
    public List<MatterProjectorPayloads.MaterialRow> computeMaterialRows(ServerLevel serverLevel) {
        BlueprintData data = getBlueprintData();
        if (!data.hasSchematic() || !data.placed()) {
            return List.of();
        }
        List<SchematicContent.PlacedBlock> plan = ensurePlan(serverLevel, data);
        if (plan == null || plan.isEmpty()) {
            return List.of();
        }
        Map<Item, Integer> neededMap = new LinkedHashMap<>();
        int done = 0;
        for (SchematicContent.PlacedBlock entry : plan) {
            BlockPos pos = entry.worldPos();
            if (serverLevel.isLoaded(pos)
                    && SchematicMaterialMapper.statesEquivalentAt(
                            serverLevel, pos, serverLevel.getBlockState(pos), entry.state())) {
                done++;
                continue;
            }
            neededMap.merge(entry.requiredItem().getItem(), entry.requiredItem().getCount(), Integer::sum);
        }
        placedCount = done;
        totalCount = plan.size();

        List<MatterProjectorPayloads.MaterialRow> rows = new ArrayList<>(neededMap.size());
        ResourceNetwork effNet = effectiveNetwork();
        boolean netOnline = effNet != null && effNet.isActive();
        for (Map.Entry<Item, Integer> e : neededMap.entrySet()) {
            ItemStack sample = new ItemStack(e.getKey(), 1);
            int inNet = netOnline ? effNet.getStoredCount(sample) : 0;
            boolean craftable = netOnline && effNet.findPatternForOutput(sample) != null;
            rows.add(new MatterProjectorPayloads.MaterialRow(sample, e.getValue(), inNet, craftable));
        }
        // Sort missing items first so the player sees blockers immediately
        rows.sort(
                Comparator.comparing((MatterProjectorPayloads.MaterialRow r) -> r.inNetwork() >= r.needed())
                        .thenComparing(Comparator.comparingInt(MatterProjectorPayloads.MaterialRow::needed).reversed())
                        .thenComparing(r -> r.item().getHoverName().getString(), String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(rows);
    }

    private void updateActiveBlockProperty(boolean active) {
        if (level == null || level.isClientSide()) {
            return;
        }
        BlockState state = getBlockState();
        if (state.hasProperty(MatterProjectorBlock.ACTIVE) && state.getValue(MatterProjectorBlock.ACTIVE) != active) {
            level.setBlock(worldPosition, state.setValue(MatterProjectorBlock.ACTIVE, active), Block.UPDATE_ALL);
        }
    }

    private void syncBlockStateAndClient() {
        updateActiveBlockProperty(status == STATUS_BUILDING);
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    // =========================================================================
    // Serialization & Client Sync
    // =========================================================================

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ItemStack stack = blueprintInventory.getStackInSlot(0);
        if (!stack.isEmpty()) {
            output.store("Blueprint", ItemStack.CODEC, stack);
        }
        output.putInt("Status", status);
        output.putString("StatusDetail", statusDetail);
        output.putString("ReplaceMode", replaceMode.key());
        output.putString("BuildOrder", buildOrder.key());
        output.putBoolean("SkipMissing", skipMissing);
        output.putBoolean("ShowHologram", showHologram);
        output.putInt("CursorIndex", cursorIndex);
        output.putInt("PlacedCount", placedCount);
        output.putInt("TotalCount", totalCount);
        if (remoteRelay != null) {
            output.store("RemoteRelay", NetworkLinkData.CODEC, remoteRelay);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        loading = true;
        try {
            boolean clientSync = input.getBooleanOr("ClientSync", false);
            if (!clientSync) {
                ItemStack stack = input.read("Blueprint", ItemStack.CODEC).orElse(ItemStack.EMPTY);
                blueprintInventory.setStackInSlot(0, stack);
                statusDetail = input.getStringOr("StatusDetail", "");
                replaceMode = ReplaceMode.byKey(input.getStringOr("ReplaceMode", ReplaceMode.AIR_ONLY.key()));
                buildOrder =
                        SchematicContent.BuildOrder.byKey(
                                input.getStringOr("BuildOrder", SchematicContent.BuildOrder.LAYER_BY_LAYER.key()));
                skipMissing = input.getBooleanOr("SkipMissing", false);
                cursorIndex = Math.max(0, input.getIntOr("CursorIndex", 0));
                placedCount = Math.max(0, input.getIntOr("PlacedCount", 0));
                totalCount = Math.max(0, input.getIntOr("TotalCount", 0));
                remoteRelay = input.read("RemoteRelay", NetworkLinkData.CODEC).orElse(null);
                cachedPlan = null;
                cachedPlanKey = "";
            }
            status = Math.clamp(input.getIntOr("Status", STATUS_IDLE), STATUS_IDLE, STATUS_COMPLETED);
            showHologram = input.getBooleanOr("ShowHologram", true);

            // Client sync fields
            ItemStack currentStack = blueprintInventory.getStackInSlot(0);
            clientBlueprint =
                    input.read("ClientBlueprint", BlueprintData.CODEC)
                            .orElseGet(
                                    () ->
                                            !clientSync && currentStack.is(SchematicFeature.BLUEPRINT.get())
                                                    ? BlueprintItem.getData(currentStack)
                                                    : BlueprintData.EMPTY);
            activeBeamTarget = input.read("BeamTarget", BlockPos.CODEC).orElse(null);
        } finally {
            loading = false;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putBoolean("ClientSync", true);
        tag.putBoolean("ShowHologram", showHologram);
        tag.putInt("Status", status);
        BlueprintData bp = getBlueprintData();
        if (bp.hasSchematic()) {
            var ops = net.minecraft.resources.RegistryOps.create(net.minecraft.nbt.NbtOps.INSTANCE, registries);
            BlueprintData.CODEC.encodeStart(ops, bp).result().ifPresent(encoded -> tag.put("ClientBlueprint", encoded));
        }
        if (activeBeamTarget != null && beamTicksRemaining > 0) {
            BlockPos.CODEC
                    .encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, activeBeamTarget)
                    .result()
                    .ifPresent(encoded -> tag.put("BeamTarget", encoded));
        }
        return tag;
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
