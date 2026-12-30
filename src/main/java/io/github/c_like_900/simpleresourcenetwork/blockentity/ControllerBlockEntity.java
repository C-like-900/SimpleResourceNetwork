package io.github.c_like_900.simpleresourcenetwork.blockentity;

import com.mojang.serialization.Codec;

import io.github.c_like_900.simpleresourcenetwork.block.ControllerBlock;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternResourceEntry;
import io.github.c_like_900.simpleresourcenetwork.item.UpgradeItem;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.UpgradeResourcePayment;
import io.github.c_like_900.simpleresourcenetwork.progression.*;
import io.github.c_like_900.simpleresourcenetwork.stock.StockKeepEntryView;
import io.github.c_like_900.simpleresourcenetwork.stock.StockKeepRule;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Master Controller tile entity managing network state, FE power, and global upgrades. */
public class ControllerBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private static final int BASE_ENERGY_CAPACITY = 50_000;
    private static final int INITIAL_ENERGY_TRANSFER_LIMIT = 10_000;
    private static final int MIN_ENERGY_TRANSFER_LIMIT = 1_000_000;
    private static final int NETWORK_REBUILD_INTERVAL_TICKS = 40;
    private static final int STOCK_KEEPER_INTERVAL_TICKS = 40;
    private static final long STOCK_KEEPER_RETRY_COOLDOWN_TICKS = 100L;
    private static final int ENERGY_SAVE_INTERVAL_TICKS = 100;
    private static final int LEGACY_UPGRADE_SLOTS = 6;
    private static final double PERCENT_SCALE = 100.0;
    private static final double CONTROLLER_ONLY_ENERGY_DRAIN = 2.0;

    public static class ControllerEnergyStorage extends SimpleEnergyHandler {
        private final ControllerBlockEntity controller;

        public ControllerEnergyStorage(ControllerBlockEntity controller, int capacity, int maxReceive, int maxExtract) {
            super(capacity, maxReceive, maxExtract, 0);
            this.controller = controller;
        }

        public void updateCapacity() {
            int updatedCapacity = BASE_ENERGY_CAPACITY + controller.getMaxEnergyBonus();
            this.capacity = updatedCapacity;
            this.maxInsert = Math.max(MIN_ENERGY_TRANSFER_LIMIT, updatedCapacity);
            this.maxExtract = Math.max(MIN_ENERGY_TRANSFER_LIMIT, updatedCapacity);
            if (getAmountAsInt() > updatedCapacity) {
                set(updatedCapacity);
            }
        }

        @Override
        public long getCapacityAsLong() {
            updateCapacity();
            return this.capacity;
        }

        @Override
        public int getCapacityAsInt() {
            updateCapacity();
            return this.capacity;
        }

        public int getMaxEnergyStored() {
            return getCapacityAsInt();
        }

        public int getEnergyStored() {
            updateCapacity();
            return Math.min(getAmountAsInt(), this.capacity);
        }

        public int receiveEnergy(int maxReceive, boolean simulate) {
            updateCapacity();
            if (simulate) {
                int space = Math.max(0, this.capacity - getAmountAsInt());
                return Math.min(space, maxReceive);
            }
            try (Transaction transaction = Transaction.openRoot()) {
                int inserted = insert(maxReceive, transaction);
                if (inserted > 0) {
                    transaction.commit();
                }
                return inserted;
            }
        }

        public int extractEnergy(int maxExtract, boolean simulate) {
            updateCapacity();
            if (simulate) {
                return Math.min(getAmountAsInt(), Math.min(this.maxExtract, maxExtract));
            }
            try (Transaction transaction = Transaction.openRoot()) {
                int extracted = extract(maxExtract, transaction);
                if (extracted > 0) {
                    transaction.commit();
                }
                return extracted;
            }
        }

        @Override
        public int insert(int amount, net.neoforged.neoforge.transfer.transaction.TransactionContext transaction) {
            updateCapacity();
            return super.insert(amount, transaction);
        }

        @Override
        public int extract(int amount, net.neoforged.neoforge.transfer.transaction.TransactionContext transaction) {
            updateCapacity();
            return super.extract(amount, transaction);
        }

        public void setEnergyDirectly(int amount) {
            updateCapacity();
            set(Math.max(0, Math.min(amount, this.capacity)));
        }

        @Override
        protected void onEnergyChanged(int oldEnergy) {
            controller.setChanged();
        }
    }

    private final ControllerEnergyStorage energy =
            new ControllerEnergyStorage(
                    this, BASE_ENERGY_CAPACITY, INITIAL_ENERGY_TRANSFER_LIMIT, INITIAL_ENERGY_TRANSFER_LIMIT);
    private ControllerData development = ControllerData.EMPTY;
    private int filterRevision;

    private ResourceNetwork network;
    private final List<ResourceNetwork.CraftJob> restoredJobs = new ArrayList<>();
    private int restoredNextJobId = 1;
    private final List<StockKeepRule> stockKeepRules = new ArrayList<>();
    private final Map<ResourceNetwork.ItemKey, Long> stockRetryCooldown = new HashMap<>();
    private int tickCount = 0;
    private boolean hasConflict = false;
    private int lastDrain = 0;

    public ControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONTROLLER.get(), pos, state);
    }

    public ControllerEnergyStorage getEnergyStorage() {
        return energy;
    }

    public int getDevelopmentLevel(DevelopmentAttribute branch) {
        return development.levels().get(branch.ordinal());
    }

    public List<Integer> getDevelopmentLevels() {
        return development.levels();
    }

    public List<TerminalFilter> getTerminalFilters() {
        return development.filters();
    }

    public int getFilterRevision() {
        return filterRevision;
    }

    public int getLastDrain() {
        return lastDrain;
    }

    public boolean isStockKeeperUnlocked() {
        return DevelopmentConfig.effect(
                        DevelopmentAttribute.STOCK_KEEPER, getDevelopmentLevel(DevelopmentAttribute.STOCK_KEEPER))
                > 0;
    }

    public List<StockKeepRule> getStockKeepRules() {
        return List.copyOf(stockKeepRules);
    }

    public boolean setStockKeepRule(StockKeepRule rule) {
        if (level == null || level.isClientSide() || rule == null || rule.item().isEmpty()) {
            return false;
        }
        for (int i = 0; i < stockKeepRules.size(); i++) {
            if (stockKeepRules.get(i).matches(rule.item())) {
                stockKeepRules.set(i, rule);
                stockRetryCooldown.remove(new ResourceNetwork.ItemKey(rule.item()));
                setChanged();
                return true;
            }
        }
        if (stockKeepRules.size() >= StockKeepRule.MAX_RULES) {
            return false;
        }
        stockKeepRules.add(rule);
        stockRetryCooldown.remove(new ResourceNetwork.ItemKey(rule.item()));
        setChanged();
        return true;
    }

    public boolean removeStockKeepRule(ItemStack item) {
        if (level == null || level.isClientSide() || item == null || item.isEmpty()) {
            return false;
        }
        boolean removed = stockKeepRules.removeIf(rule -> rule.matches(item));
        if (removed) {
            stockRetryCooldown.remove(new ResourceNetwork.ItemKey(item));
            setChanged();
        }
        return removed;
    }

    public List<StockKeepEntryView> buildStockKeepViews() {
        ResourceNetwork net = getNetwork();
        if (net == null || !net.isActive()) {
            return List.of();
        }
        Map<ResourceNetwork.ItemKey, StockKeepRule> ruleMap = new LinkedHashMap<>();
        for (StockKeepRule rule : stockKeepRules) {
            ruleMap.put(new ResourceNetwork.ItemKey(rule.item()), rule);
        }
        Map<ResourceNetwork.ItemKey, ItemStack> items = new LinkedHashMap<>();
        Map<ResourceNetwork.ItemKey, Boolean> hasPatternMap = new LinkedHashMap<>();
        for (PatternData pattern : net.getAllAvailablePatterns()) {
            if (pattern == null || !pattern.isValid() || pattern.output().isEmpty()) {
                continue;
            }
            ItemStack sample = pattern.output().copyWithCount(1);
            ResourceNetwork.ItemKey key = new ResourceNetwork.ItemKey(sample);
            items.putIfAbsent(key, sample);
            hasPatternMap.put(key, true);
        }
        for (StockKeepRule rule : stockKeepRules) {
            ResourceNetwork.ItemKey key = new ResourceNetwork.ItemKey(rule.item());
            items.putIfAbsent(key, rule.item().copyWithCount(1));
            hasPatternMap.putIfAbsent(key, false);
        }
        List<StockKeepEntryView> views = new ArrayList<>(items.size());
        for (Map.Entry<ResourceNetwork.ItemKey, ItemStack> entry : items.entrySet()) {
            ResourceNetwork.ItemKey key = entry.getKey();
            ItemStack sample = entry.getValue();
            StockKeepRule rule = ruleMap.get(key);
            int stored = net.getStoredCount(sample);
            int inFlight = net.getInFlightCraftCount(sample);
            boolean hasPattern = Boolean.TRUE.equals(hasPatternMap.get(key));
            views.add(
                    new StockKeepEntryView(
                            sample,
                            stored,
                            inFlight,
                            rule != null ? rule.minAmount() : 0,
                            rule != null ? rule.maxAmount() : 0,
                            rule != null && rule.enabled(),
                            hasPattern));
        }
        views.sort(
                Comparator.comparing(StockKeepEntryView::enabled)
                        .reversed()
                        .thenComparing(StockKeepEntryView::isConfigured, Comparator.reverseOrder())
                        .thenComparing(v -> v.item().getHoverName().getString(), String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(views);
    }

    /** Executes one Stock Keeper pass immediately (invoked periodically from {@link #serverTick()} and tests). */
    public void runStockKeeperCheckNow() {
        if (level == null
                || level.isClientSide()
                || hasConflict
                || network == null
                || !network.isActive()
                || !isStockKeeperUnlocked()
                || stockKeepRules.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        for (StockKeepRule rule : List.copyOf(stockKeepRules)) {
            if (!rule.enabled() || rule.maxAmount() <= 0) {
                continue;
            }
            ResourceNetwork.ItemKey key = new ResourceNetwork.ItemKey(rule.item());
            Long retryAfter = stockRetryCooldown.get(key);
            if (retryAfter != null && now < retryAfter) {
                continue;
            }
            PatternData pattern = network.findPatternForOutput(rule.item());
            if (pattern == null || !pattern.isValid()) {
                continue;
            }
            int stored = network.getStoredCount(rule.item());
            int inFlight = network.getInFlightCraftCount(rule.item());
            long projected = (long) stored + inFlight;
            if (projected < rule.minAmount()) {
                long deficit = rule.maxAmount() - projected;
                if (deficit <= 0L) {
                    continue;
                }
                int toOrder = (int) Math.min(ResourceNetwork.MAX_CRAFT_REQUEST_COUNT, deficit);
                boolean started = network.requestCraft(pattern, toOrder);
                if (!started) {
                    stockRetryCooldown.put(key, now + STOCK_KEEPER_RETRY_COOLDOWN_TICKS);
                } else {
                    stockRetryCooldown.remove(key);
                }
            }
        }
    }

    public void setTerminalFilters(List<TerminalFilter> filters) {
        if (level == null || level.isClientSide()) {
            return;
        }
        development = new ControllerData(development.levels(), filters, 0);
        filterRevision++;
        setChanged();
    }

    public ControllerData getDevelopmentData() {
        return new ControllerData(development.levels(), development.filters(), energy.getEnergyStored());
    }

    /** Preserve a previously paid relay stage when its first loaded connection migrates to controller progression. */
    public void migrateLegacyRelayDevelopment(int legacyLevel) {
        if (level == null
                || level.isClientSide()
                || level.getServer() == null
                || !level.getServer().isSameThread()
                || isRemoved()
                || Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            return;
        }
        int migrated = Math.clamp(legacyLevel, 0, 3);
        if (getDevelopmentLevel(DevelopmentAttribute.RELAY_CONNECTIONS) >= migrated) {
            return;
        }
        List<Integer> levels = new ArrayList<>(development.levels());
        levels.set(DevelopmentAttribute.RELAY_CONNECTIONS.ordinal(), migrated);
        development = new ControllerData(levels, development.filters(), development.energy());
        setChanged();
    }

    public List<Integer> getUpgradeDeviceHubCounts() {
        ResourceNetwork net = getNetwork();
        if (hasConflict || net == null) {
            List<Integer> onlyCore = new ArrayList<>(java.util.Collections.nCopies(UpgradeDeviceHub.COUNT, 0));
            onlyCore.set(UpgradeDeviceHub.CONTROLLER.ordinal(), 1);
            return List.copyOf(onlyCore);
        }
        return net.getUpgradeDeviceHubCounts();
    }

    public boolean isAttributeDeviceUnlocked(DevelopmentAttribute attribute) {
        return UpgradeDeviceHub.isAttributeUnlocked(attribute, getUpgradeDeviceHubCounts());
    }

    public String purchaseDevelopment(DevelopmentAttribute branch, int expectedLevel) {
        return purchaseDevelopment(branch, expectedLevel, null);
    }

    public String purchaseDevelopment(
            DevelopmentAttribute branch, int expectedLevel, @Nullable ServerPlayer requester) {
        if (level == null
                || level.isClientSide()
                || level.getServer() == null
                || !level.getServer().isSameThread()
                || branch == null
                || Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            return "Действие доступно только на сервере";
        }
        if (!purchaseAuthorized(requester)) {
            return "Откройте этот контроллер рядом с блоком";
        }
        // No packet flag grants free levels: only the current authoritative player mode can bypass payment.
        boolean creative = requester != null && requester.isCreative();
        int current = getDevelopmentLevel(branch);
        if (current != expectedLevel) {
            return "Уровень уже изменился: обновите данные";
        }
        if (current >= DevelopmentConfig.maxLevel(branch)) {
            return "Достигнут максимальный уровень";
        }
        if (!creative && !isAttributeDeviceUnlocked(branch)) {
            return "Сначала подключите к сети: " + UpgradeDeviceHub.requirementHint(branch);
        }
        ResourceNetwork net = getNetwork();
        ResourceNetwork paymentNetwork = hasConflict || net == null || !net.isActive() ? null : net;
        if (requester == null && paymentNetwork == null) {
            return "Для оплаты нужна работающая сеть";
        }
        ControllerData previous = development;
        final ControllerData upgraded;
        final List<ItemStack> costs;
        try {
            List<Integer> levels = new ArrayList<>(development.levels());
            levels.set(branch.ordinal(), current + 1);
            upgraded = new ControllerData(levels, development.filters(), 0);
            costs = creative ? List.of() : DevelopmentConfig.cost(branch, current + 1);
        } catch (IllegalArgumentException | ArithmeticException invalidCost) {
            return "Ошибка стоимости в серверной конфигурации";
        }
        try (Transaction transaction = Transaction.openRoot()) {
            try {
                if (!creative && !UpgradeResourcePayment.consume(costs, paymentNetwork, requester, transaction)) {
                    return "В инвентаре и доступной сети недостаточно ресурсов: ничего не списано";
                }
                if (!purchaseAuthorized(requester)
                        || development != previous
                        || requester != null && requester.isCreative() != creative
                        || getPaymentNetwork() != paymentNetwork) {
                    return "Контроллер или доступ изменились: ничего не списано";
                }
                var journal = new DevelopmentSnapshotJournal();
                journal.updateSnapshots(transaction);
                development = upgraded;
                if (!purchaseAuthorized(requester)
                        || development != upgraded
                        || requester != null && requester.isCreative() != creative
                        || getPaymentNetwork() != paymentNetwork) {
                    return "Контроллер или доступ изменились: ничего не списано";
                }
            } catch (RuntimeException unavailable) {
                return "Ресурсы инвентаря или сети сейчас недоступны: ничего не списано";
            }
            // Commit callbacks cannot be reclassified as a normal unpaid failure after the debit committed.
            transaction.commit();
        }
        energy.updateCapacity();
        setChanged();
        if (requester != null) {
            requester.getInventory().setChanged();
            requester.containerMenu.broadcastChanges();
        }
        return branch.label() + ": уровень " + (current + 1) + " приобретён навсегда";
    }

    private boolean purchaseAuthorized(@Nullable ServerPlayer requester) {
        return !isRemoved()
                && (requester == null
                        || requester.containerMenu instanceof ControllerMenu menu
                                && menu.getBlockEntity() == this
                                && menu.stillValid(requester));
    }

    @Nullable
    private ResourceNetwork getPaymentNetwork() {
        ResourceNetwork net = getNetwork();
        return hasConflict || net == null || !net.isActive() ? null : net;
    }

    private final class DevelopmentSnapshotJournal extends SnapshotJournal<ControllerData> {
        @Override
        protected ControllerData createSnapshot() {
            return development;
        }

        @Override
        protected void revertToSnapshot(ControllerData previous) {
            development = previous;
        }
    }

    private int effect(DevelopmentAttribute branch, String table) {
        return DevelopmentConfig.effect(table, getDevelopmentLevel(branch));
    }

    public int getImportInterval() {
        return effect(DevelopmentAttribute.IMPORT_SPEED, "transferInterval");
    }

    public int getImportStackSize() {
        return effect(DevelopmentAttribute.IMPORT_BATCH, "transferBatch");
    }

    public int getExportInterval() {
        return effect(DevelopmentAttribute.EXPORT_SPEED, "transferInterval");
    }

    public int getExportStackSize() {
        return effect(DevelopmentAttribute.EXPORT_BATCH, "transferBatch");
    }

    public int getCraftingInterval() {
        return effect(DevelopmentAttribute.CRAFTING_SPEED, "craftingInterval");
    }

    public int getCraftingStackSize() {
        return effect(DevelopmentAttribute.CRAFTING_BATCH, "craftingBatch");
    }

    public int getInterfaceInterval() {
        return effect(DevelopmentAttribute.INTERFACE_SPEED, "interfaceInterval");
    }

    public int getWirelessRange() {
        return effect(DevelopmentAttribute.LINK_RANGE, "wirelessRange");
    }

    public int getWirelessTerminalRange() {
        return effect(DevelopmentAttribute.TERMINAL_RANGE, "terminalRange");
    }

    public boolean hasConflict() {
        return hasConflict;
    }

    public void setConflict(boolean conflict) {
        this.hasConflict = conflict;
    }

    public int getMaxEnergyBonus() {
        return effect(DevelopmentAttribute.ENERGY_CAPACITY, "energyCapacity") - BASE_ENERGY_CAPACITY;
    }

    public int getStorageDrawerCapacity() {
        return effect(DevelopmentAttribute.DRAWER_CAPACITY, "drawerCapacity");
    }

    public int getBulkStorageSlots() {
        return Math.clamp(effect(DevelopmentAttribute.STORAGE_SLOTS, "storageSlots"), 1, 54);
    }

    public int getBulkStorageCellCapacity() {
        return Math.clamp(effect(DevelopmentAttribute.STORAGE_CELL_CAPACITY, "storageCellCapacity"), 1, 4096);
    }

    public int getFluidDrawerCapacityMb() {
        return (int)
                Math.min(
                        Integer.MAX_VALUE,
                        (long) Math.max(1, effect(DevelopmentAttribute.FLUID_DRAWER_CAPACITY, "fluidDrawerBuckets"))
                                * 1000L);
    }

    public int getFluidVaultSlots() {
        return Math.clamp(effect(DevelopmentAttribute.FLUID_VAULT_SLOTS, "fluidVaultSlots"), 1, 54);
    }

    public int getFluidVaultCellCapacityMb() {
        return (int)
                Math.min(
                        Integer.MAX_VALUE,
                        (long)
                                        Math.max(
                                                1,
                                                effect(
                                                        DevelopmentAttribute.FLUID_VAULT_CELL_CAPACITY,
                                                        "fluidVaultCellBuckets"))
                                * 1000L);
    }

    public long getEnergyCellCapacity() {
        return Math.max(10_000L, effect(DevelopmentAttribute.ENERGY_CELL_CAPACITY, "energyCellCapacity"));
    }

    public int getEnergyCellTransfer() {
        return Math.max(100, effect(DevelopmentAttribute.ENERGY_CELL_TRANSFER, "energyCellTransfer"));
    }

    public long getXpStorageCapacity() {
        return Math.max(1_000L, effect(DevelopmentAttribute.XP_STORAGE_CAPACITY, "xpStorageCapacity"));
    }

    public long getSourceStorageCapacity() {
        return Math.max(10_000L, effect(DevelopmentAttribute.SOURCE_STORAGE_CAPACITY, "sourceStorageCapacity"));
    }

    public long getSoulStorageCapacity() {
        return Math.max(100L, effect(DevelopmentAttribute.SOUL_STORAGE_CAPACITY, "soulStorageCapacity"));
    }

    public int getEssenceCollectRadius() {
        return Math.clamp(effect(DevelopmentAttribute.ESSENCE_COLLECT_RADIUS, "essenceCollectRadius"), 3, 15);
    }

    public long getGasDrawerCapacityMb() {
        return (long) Math.max(1, effect(DevelopmentAttribute.GAS_DRAWER_CAPACITY, "gasDrawerBuckets")) * 1000L;
    }

    public int getGasVaultSlots() {
        return Math.clamp(effect(DevelopmentAttribute.GAS_VAULT_SLOTS, "gasVaultSlots"), 1, 54);
    }

    public long getGasVaultCellCapacityMb() {
        return (long) Math.max(1, effect(DevelopmentAttribute.GAS_VAULT_CELL_CAPACITY, "gasVaultCellBuckets")) * 1000L;
    }

    public double getEnergyDiscount() {
        return effect(DevelopmentAttribute.ENERGY_EFFICIENCY, "energyDiscount") / PERCENT_SCALE;
    }

    public double getDrawerEnergyDiscount() {
        return effect(DevelopmentAttribute.DRAWER_EFFICIENCY, "drawerDiscount") / PERCENT_SCALE;
    }

    public int getCraftingPatternSlots() {
        return effect(DevelopmentAttribute.PATTERN_CAPACITY, "patternCapacity");
    }

    public int getCrafterEnergyTransferLevel() {
        return getDevelopmentLevel(DevelopmentAttribute.CRAFTER_ENERGY_TRANSFER);
    }

    public int getCrafterEnergyTransferRate() {
        return Math.max(0, effect(DevelopmentAttribute.CRAFTER_ENERGY_TRANSFER, "crafterEnergyTransfer"));
    }

    public boolean isCrafterEnergyTransferUnlocked() {
        return getCrafterEnergyTransferLevel() > 0 && getCrafterEnergyTransferRate() > 0;
    }

    public int getProjectorSpeedLevel() {
        return getDevelopmentLevel(DevelopmentAttribute.PROJECTOR_SPEED);
    }

    public int getProjectorRangeLevel() {
        return getDevelopmentLevel(DevelopmentAttribute.PROJECTOR_RANGE);
    }

    public int getProjectorTilingLevel() {
        return getDevelopmentLevel(DevelopmentAttribute.PROJECTOR_TILING);
    }

    public int getProjectorSmartBuildLevel() {
        return getDevelopmentLevel(DevelopmentAttribute.PROJECTOR_SMART_BUILD);
    }

    public int getInterfaceBatchSize() {
        return effect(DevelopmentAttribute.INTERFACE_BATCH, "interfaceBatch");
    }

    public double getTransceiverDiscount() {
        return effect(DevelopmentAttribute.WIRELESS_EFFICIENCY, "wirelessDiscount") / PERCENT_SCALE;
    }

    public double getGatewayDiscount() {
        return effect(DevelopmentAttribute.GATEWAY_EFFICIENCY, "gatewayDiscount") / PERCENT_SCALE;
    }

    public int getEffectiveGatewayDrain() {
        if (network == null) {
            return 0;
        }
        int rawDrain = network.getGatewayDrain();
        double discount = getGatewayDiscount();
        if (discount > 0.0) {
            return (int) Math.round(rawDrain * (1.0 - discount));
        }
        return rawDrain;
    }

    public int getEffectiveWirelessDrain() {
        if (network == null) {
            return 0;
        }
        int rawDrain = network.getWirelessDrain();
        double discount = getTransceiverDiscount();
        if (discount > 0.0) {
            return (int) Math.round(rawDrain * (1.0 - discount));
        }
        return rawDrain;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.controller");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ControllerMenu(containerId, playerInventory, this);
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
        if (network == null && level != null && !level.isClientSide()) {
            network = new ResourceNetwork(level, worldPosition);
            network.setNextJobId(restoredNextJobId);
            for (ResourceNetwork.CraftJob job : restoredJobs) {
                network.getActiveJobsMap().put(job.jobId, job);
            }
            restoredJobs.clear();
        }
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (network != null) {
            network.clear();
            network.setActive(false);
        }
    }

    public void serverTick() {
        if (level == null || level.isClientSide()) {
            return;
        }

        tickCount++;

        if (network == null || tickCount % NETWORK_REBUILD_INTERVAL_TICKS == 0) {
            if (network == null) {
                getNetwork();
            }
            NetworkGraph.rebuildNetwork(level, worldPosition, network);
        }

        if (hasConflict) {
            if (network != null) {
                network.setActive(false);
            }
            lastDrain = 0;
            if (getBlockState().getValue(ControllerBlock.LIT)) {
                level.setBlock(
                        worldPosition,
                        getBlockState().setValue(ControllerBlock.LIT, false),
                        net.minecraft.world.level.block.Block.UPDATE_ALL);
            }
            return;
        }

        double nodeDrain = network != null ? network.getFunctionalEnergyDrain() : CONTROLLER_ONLY_ENERGY_DRAIN;
        int wirelessDrain = getEffectiveWirelessDrain();
        int gatewayDrain = getEffectiveGatewayDrain();
        int anchorDrain = network != null ? network.getAnchorDrain() : 0;
        int pipeDrain = network != null ? network.getPipeDrain() : 0;
        double baseDrain = nodeDrain + wirelessDrain + gatewayDrain + anchorDrain + pipeDrain;
        int finalDrain = DevelopmentEnergy.finalDrain(baseDrain, getEnergyDiscount());
        lastDrain = finalDrain;

        boolean hasPower = energy.getEnergyStored() >= finalDrain;
        if (hasPower) {
            energy.extractEnergy(finalDrain, false);
            if (tickCount % ENERGY_SAVE_INTERVAL_TICKS == 0) {
                setChanged();
            }
        }

        boolean isActive = hasPower;
        if (network != null) {
            network.setActive(isActive);
            if (tickCount % 20 == 0) {
                network.getTelemetry().sampleNetwork(network, this);
            }
            if (isActive && tickCount % STOCK_KEEPER_INTERVAL_TICKS == 0) {
                runStockKeeperCheckNow();
            }
        }

        boolean currentLit = getBlockState().getValue(ControllerBlock.LIT);
        if (currentLit != isActive) {
            level.setBlock(
                    worldPosition,
                    getBlockState().setValue(ControllerBlock.LIT, isActive),
                    net.minecraft.world.level.block.Block.UPDATE_ALL);
            setChanged();
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("Energy", energy.getEnergyStored());
        output.putInt("energy", energy.getEnergyStored());
        output.store("ControllerDevelopment", ControllerData.CODEC, getDevelopmentData());
        output.putInt("FilterRevision", filterRevision);
        if (!stockKeepRules.isEmpty()) {
            output.store("StockKeepRules", StockKeepRule.LIST_CODEC, List.copyOf(stockKeepRules));
        }
        {
            output.putInt("NextJobId", network != null ? network.getNextJobId() : restoredNextJobId);
            var jobs = network != null ? network.getActiveJobsMap().values() : restoredJobs;
            output.putInt("ActiveJobsCount", jobs.size());
            int jobIndex = 0;
            for (ResourceNetwork.CraftJob job : jobs) {
                output.putInt("JobId_" + jobIndex, job.jobId);
                output.putInt("JobTotal_" + jobIndex, job.rootTotal);
                output.putInt("JobRem_" + jobIndex, job.rootRemaining);
                output.putBoolean("JobCancelled_" + jobIndex, job.cancelled);
                output.store("JobOutput_" + jobIndex, PatternData.GHOST_STACK_CODEC, job.rootOutput);
                if (job.rootResourceOutput != null) {
                    output.store("JobRootResource_" + jobIndex, PatternResourceEntry.CODEC, job.rootResourceOutput);
                }
                output.putBoolean("JobParticipantsKnown_" + jobIndex, job.participantsKnown);
                output.putInt("JobParticipants_" + jobIndex, job.participants.size());
                int participantIndex = 0;
                for (var participant : job.participants.entrySet()) {
                    String key = "JobParticipant_" + jobIndex + "_" + participantIndex++;
                    output.putString(key + "Dim", participant.getKey().dimension().identifier().toString());
                    output.store(key + "Pos", BlockPos.CODEC, participant.getKey().pos());
                    output.putInt(key + "RootWork", participant.getValue());
                }
                output.putInt("JobTakenCount_" + jobIndex, job.takenResources.size());
                int resourceIndex = 0;
                for (var resource : job.takenResources.entrySet()) {
                    ItemStack sample = resource.getKey().stack();
                    String key = "JobTaken_" + jobIndex + "_" + resourceIndex++;
                    output.store(key + "Item", ItemStack.CODEC, sample.copyWithCount(1));
                    output.putInt(key + "Count", resource.getValue());
                }
                jobIndex++;
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        ControllerData saved = input.read("ControllerDevelopment", ControllerData.CODEC).orElse(null);
        if (saved != null) {
            development = new ControllerData(saved.levels(), saved.filters(), 0);
        } else if (input.read("ControllerDevelopment", Codec.PASSTHROUGH).isPresent()) {
            // Corrupt or unknown keyed data must not receive the old free capability baseline.
            development = ControllerData.EMPTY;
        } else {
            // Slot zero used to develop both energy and drawers; preserve both achievements.
            List<Integer> legacy = new ArrayList<>();
            for (int i = 0; i < LEGACY_UPGRADE_SLOTS; i++) {
                ItemStack stack = input.read("Upgrade_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
                legacy.add(stack.getItem() instanceof UpgradeItem upgrade ? upgrade.getTier().getLevel() : 0);
            }
            development = new ControllerData(ControllerData.migrateLegacyLevels(legacy), List.of(), 0);
        }
        filterRevision = input.getIntOr("FilterRevision", 0);
        stockKeepRules.clear();
        stockRetryCooldown.clear();
        input.read("StockKeepRules", StockKeepRule.LIST_CODEC).ifPresent(stockKeepRules::addAll);
        energy.updateCapacity();
        int savedEnergy = input.getIntOr("Energy", input.getIntOr("energy", saved != null ? saved.energy() : 0));
        energy.setEnergyDirectly(savedEnergy);

        // Vanilla loads custom data before assigning the level. Retain it until getNetwork can create its owner.
        restoredNextJobId = Math.max(1, input.getIntOr("NextJobId", 1));
        restoredJobs.clear();
        int jobsCount = Math.clamp(input.getIntOr("ActiveJobsCount", 0), 0, 4096);
        for (int i = 0; i < jobsCount; i++) {
            int jobId = input.getIntOr("JobId_" + i, 0);
            int totalCount = input.getIntOr("JobTotal_" + i, 0);
            int remainingCount = input.getIntOr("JobRem_" + i, totalCount);
            java.util.Optional<ItemStack> savedOutput = input.read("JobOutput_" + i, PatternData.GHOST_STACK_CODEC);
            PatternResourceEntry savedRootResource =
                    input.read("JobRootResource_" + i, PatternResourceEntry.CODEC).orElse(null);
            if (jobId > 0 && totalCount > 0 && savedOutput.isPresent() && !savedOutput.get().isEmpty()) {
                ResourceNetwork.CraftJob job =
                        new ResourceNetwork.CraftJob(jobId, savedOutput.get(), totalCount, savedRootResource);
                job.rootRemaining = Math.clamp(remainingCount, 0, totalCount);
                job.cancelled = input.getBooleanOr("JobCancelled_" + i, false);
                job.participantsKnown = input.getBooleanOr("JobParticipantsKnown_" + i, false);
                int participants = Math.clamp(input.getIntOr("JobParticipants_" + i, 0), 0, 4096);
                for (int j = 0; j < participants; j++) {
                    String key = "JobParticipant_" + i + "_" + j;
                    Identifier dimension = Identifier.tryParse(input.getStringOr(key + "Dim", ""));
                    var position = input.read(key + "Pos", BlockPos.CODEC);
                    if (dimension != null && position.isPresent()) {
                        job.participants.put(
                                new NetworkGraph.NodeLocation(
                                        ResourceKey.create(Registries.DIMENSION, dimension), position.get()),
                                Math.max(0, input.getIntOr(key + "RootWork", 0)));
                    }
                }
                int resources = Math.clamp(input.getIntOr("JobTakenCount_" + i, 0), 0, 4096);
                for (int j = 0; j < resources; j++) {
                    String key = "JobTaken_" + i + "_" + j;
                    var sample = input.read(key + "Item", ItemStack.CODEC);
                    int amount = input.getIntOr(key + "Count", 0);
                    if (sample.isPresent() && !sample.get().isEmpty() && amount > 0) {
                        job.addTakenResource(sample.get(), amount);
                    }
                }
                restoredJobs.add(job);
            }
        }
        if (network != null) {
            network.getActiveJobsMap().clear();
            network.setNextJobId(restoredNextJobId);
            for (ResourceNetwork.CraftJob job : restoredJobs) {
                network.getActiveJobsMap().put(job.jobId, job);
            }
            restoredJobs.clear();
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        components.set(ModDataComponents.CONTROLLER_DATA.get(), getDevelopmentData());
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        ControllerData saved = components.get(ModDataComponents.CONTROLLER_DATA.get());
        if (saved != null) {
            development = new ControllerData(saved.levels(), saved.filters(), 0);
            energy.setEnergyDirectly(saved.energy());
        }
    }
}
