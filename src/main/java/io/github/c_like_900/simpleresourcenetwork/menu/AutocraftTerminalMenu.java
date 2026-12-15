package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.AutocraftTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.GridBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.filter.FilterFeature;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord;
import io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord;
import io.github.c_like_900.simpleresourcenetwork.network.payload.SyncActiveJobsPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.SyncStockKeepPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.UpdateStockKeepRulePayload;
import io.github.c_like_900.simpleresourcenetwork.stock.StockKeepEntryView;
import io.github.c_like_900.simpleresourcenetwork.stock.StockKeepRule;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Menu for the Autocraft Terminal (Монитор автокрафта) and its integrated Auto Stock-Keeping (Автозапас) page. Can be
 * opened from a stationary Autocraft Terminal block, directly from a stationary Storage Grid block (with back
 * navigation), or from a Wireless Terminal.
 */
public class AutocraftTerminalMenu extends AbstractContainerMenu {
    public static final int RETURN_TO_GRID_BUTTON = 201;
    private static final int JOB_SYNC_THRESHOLD_TICKS = 4;

    private final @Nullable AutocraftTerminalBlockEntity blockEntity;
    private final @Nullable GridBlockEntity sourceGrid;
    private final Player player;
    private List<ActiveCraftRecord> clientActiveJobs = new ArrayList<>();
    private List<CraftResourceRecord> clientResources = new ArrayList<>();
    private boolean clientStockUnlocked = false;
    private boolean clientHasCrafter = false;
    private List<StockKeepEntryView> clientStockEntries = List.of();
    private int syncTicks = 0;
    private final boolean isWireless;
    private final boolean initialStockPage;
    private final boolean hasReturnGrid;
    private WirelessTerminalSession wirelessSession;
    private TerminalData clientTerminalData = TerminalData.LEGACY;

    private record ClientOpenParams(
            @Nullable AutocraftTerminalBlockEntity terminal,
            boolean wireless,
            TerminalData terminalData,
            boolean initialStockPage,
            boolean hasReturnGrid) {}

    private static ClientOpenParams readClientOpenParams(Inventory inventory, RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        var entity = inventory.player.level().getBlockEntity(pos);
        AutocraftTerminalBlockEntity terminal = entity instanceof AutocraftTerminalBlockEntity found ? found : null;
        boolean wireless = buf.readableBytes() > 0 && buf.readBoolean();
        TerminalData data = TerminalData.LEGACY;
        if (wireless) {
            data = TerminalData.STREAM_CODEC.decode(buf);
        }
        boolean startStock = buf.readableBytes() > 0 && buf.readBoolean();
        boolean returnGrid = !wireless && buf.readableBytes() > 0 && buf.readBoolean();
        return new ClientOpenParams(terminal, wireless, data, startStock, returnGrid);
    }

    // Client constructor
    public AutocraftTerminalMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, readClientOpenParams(playerInventory, extraData));
    }

    private AutocraftTerminalMenu(int containerId, Inventory playerInventory, ClientOpenParams params) {
        this(
                containerId,
                playerInventory,
                params.terminal(),
                null,
                params.wireless(),
                null,
                params.initialStockPage(),
                params.hasReturnGrid());
        this.clientTerminalData = params.terminalData();
    }

    // Server constructor (Stationary Autocraft Terminal block)
    public AutocraftTerminalMenu(int containerId, Inventory playerInventory, AutocraftTerminalBlockEntity blockEntity) {
        this(containerId, playerInventory, blockEntity, null, false, null, false, false);
    }

    // Server constructor (Stationary Grid block opening Stock Keeper page)
    public AutocraftTerminalMenu(int containerId, Inventory playerInventory, GridBlockEntity sourceGrid) {
        this(containerId, playerInventory, null, sourceGrid, false, null, true, sourceGrid != null);
    }

    // Server constructor (Wireless legacy)
    public AutocraftTerminalMenu(
            int containerId, Inventory playerInventory, AutocraftTerminalBlockEntity blockEntity, boolean isWireless) {
        this(containerId, playerInventory, blockEntity, null, isWireless, null, false, false);
    }

    // Server constructor (Wireless controller pos)
    public AutocraftTerminalMenu(int containerId, Inventory inventory, BlockPos controllerPos, ServerLevel level) {
        this(containerId, inventory, (AutocraftTerminalBlockEntity) null, true);
        this.wirelessSession = WirelessTerminalSession.capture(player, level, controllerPos);
        if (player instanceof ServerPlayer serverPlayer) {
            syncToPlayer(serverPlayer);
        }
    }

    // Server constructor (Wireless with captured session)
    public AutocraftTerminalMenu(
            int containerId, Inventory inventory, BlockPos pos, ServerLevel level, WirelessTerminalSession session) {
        this(containerId, inventory, pos, level, session, false);
    }

    public AutocraftTerminalMenu(
            int containerId,
            Inventory inventory,
            BlockPos pos,
            ServerLevel level,
            WirelessTerminalSession session,
            boolean initialStockPage) {
        this(containerId, inventory, null, null, true, session, initialStockPage, false);
    }

    private AutocraftTerminalMenu(
            int containerId,
            Inventory playerInventory,
            @Nullable AutocraftTerminalBlockEntity blockEntity,
            @Nullable GridBlockEntity sourceGrid,
            boolean isWireless,
            @Nullable WirelessTerminalSession session,
            boolean initialStockPage,
            boolean hasReturnGrid) {
        super(ModMenuTypes.AUTOCRAFT_TERMINAL_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.sourceGrid = sourceGrid;
        this.player = playerInventory.player;
        this.isWireless = isWireless;
        this.initialStockPage = initialStockPage;
        this.hasReturnGrid = hasReturnGrid;
        this.wirelessSession =
                session != null
                        ? session
                        : isWireless && blockEntity != null && !player.level().isClientSide()
                                ? WirelessTerminalSession.capture(
                                        player, blockEntity.getLevel(), blockEntity.getBlockPos())
                                : null;

        if (!player.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
            syncToPlayer(serverPlayer);
        }
    }

    /** Opens the Stock Keeper page directly from a stationary Grid terminal block with a Back button. */
    public static void openFromGrid(ServerPlayer player, GridBlockEntity grid) {
        if (player == null || grid == null || grid.isRemoved() || grid.getLevel() == null) {
            return;
        }
        player.openMenu(
                new MenuProvider() {
                    @Override
                    public Component getDisplayName() {
                        return Component.literal("Автозапас сети");
                    }

                    @Override
                    public AbstractContainerMenu createMenu(int containerId, Inventory inv, Player ignored) {
                        return new AutocraftTerminalMenu(containerId, inv, grid);
                    }
                },
                buf -> {
                    buf.writeBlockPos(grid.getBlockPos());
                    buf.writeBoolean(false); // isWireless
                    buf.writeBoolean(true); // initialStockPage
                    buf.writeBoolean(true); // hasReturnGrid
                });
    }

    public @Nullable ResourceNetwork getNetwork() {
        if (isWireless) {
            return wirelessSession != null && wirelessSession.valid(player) && wirelessSession.canMode(2)
                    ? wirelessSession.network()
                    : null;
        }
        if (sourceGrid != null) {
            return sourceGrid.getNetwork();
        }
        return blockEntity == null ? null : blockEntity.getNetwork();
    }

    public @Nullable AutocraftTerminalBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public boolean isInitialStockPage() {
        return initialStockPage;
    }

    public boolean hasReturnGrid() {
        return hasReturnGrid;
    }

    public void setClientData(List<ActiveCraftRecord> jobs, List<CraftResourceRecord> resources) {
        this.clientActiveJobs = jobs;
        this.clientResources = resources;
    }

    public void setClientActiveJobs(List<ActiveCraftRecord> jobs) {
        this.clientActiveJobs = jobs;
    }

    public void applyStockKeepSnapshot(SyncStockKeepPayload payload) {
        this.clientStockUnlocked = payload.unlocked();
        this.clientHasCrafter = payload.hasCrafter();
        this.clientStockEntries = payload.entries();
    }

    public boolean isStockKeeperUnlocked() {
        if (this.player.level().isClientSide()) {
            return clientStockUnlocked;
        }
        ResourceNetwork net = getNetwork();
        ControllerBlockEntity controller = net == null ? null : net.getController();
        return controller != null && controller.isStockKeeperUnlocked();
    }

    public boolean hasConnectedCrafter() {
        if (this.player.level().isClientSide()) {
            return clientHasCrafter;
        }
        ResourceNetwork net = getNetwork();
        return net != null && net.hasConnectedCrafter();
    }

    public List<StockKeepEntryView> getStockEntries() {
        if (this.player.level().isClientSide()) {
            return clientStockEntries;
        }
        ResourceNetwork net = getNetwork();
        ControllerBlockEntity controller = net == null ? null : net.getController();
        return controller != null ? controller.buildStockKeepViews() : List.of();
    }

    public List<ActiveCraftRecord> getActiveJobs() {
        if (this.player.level().isClientSide()) {
            return clientActiveJobs;
        }
        if (getNetwork() != null) {
            return getNetwork().getActiveCraftJobs();
        }
        return Collections.emptyList();
    }

    public List<CraftResourceRecord> getResourcesForJob(int jobId) {
        if (this.player.level().isClientSide()) {
            List<CraftResourceRecord> list = new ArrayList<>();
            for (var resourceRecord : clientResources) {
                if (resourceRecord.jobId() == jobId) {
                    list.add(resourceRecord);
                }
            }
            return list;
        }
        if (getNetwork() != null) {
            var job = getNetwork().getActiveJobsMap().get(jobId);
            if (job != null) {
                return job.getTakenResourceRecords();
            }
        }
        return Collections.emptyList();
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (!this.player.level().isClientSide() && this.player instanceof ServerPlayer serverPlayer) {
            syncTicks++;
            if (syncTicks >= JOB_SYNC_THRESHOLD_TICKS || syncTicks == 1) {
                syncTicks = 1;
                syncToPlayer(serverPlayer);
            }
        }
    }

    public void syncToPlayer(ServerPlayer serverPlayer) {
        ResourceNetwork net = getNetwork();
        if (net != null) {
            List<ActiveCraftRecord> jobs = net.getActiveCraftJobs();
            List<CraftResourceRecord> resources = net.getAllTakenResources();
            PacketDistributor.sendToPlayer(serverPlayer, new SyncActiveJobsPayload(containerId, jobs, resources));

            ControllerBlockEntity controller = net.getController();
            boolean unlocked = controller != null && controller.isStockKeeperUnlocked();
            boolean hasCrafter = net.hasConnectedCrafter();
            List<StockKeepEntryView> stockViews = controller != null ? controller.buildStockKeepViews() : List.of();
            PacketDistributor.sendToPlayer(
                    serverPlayer, new SyncStockKeepPayload(containerId, unlocked, hasCrafter, stockViews));
        } else {
            PacketDistributor.sendToPlayer(
                    serverPlayer, new SyncStockKeepPayload(containerId, false, false, List.of()));
        }
    }

    public void handleCancelCraft(int jobId, BlockPos crafterPos, ServerPlayer serverPlayer) {
        if (serverPlayer != player || serverPlayer.containerMenu != this || !stillValid(serverPlayer)) {
            return;
        }
        if (getNetwork() != null) {
            if (jobId == -1) {
                getNetwork().cancelAllJobs();
            } else if (jobId > 0) {
                getNetwork().cancelJob(jobId);
            } else {
                getNetwork().cancelCraft(crafterPos);
            }
            syncToPlayer(serverPlayer);
        }
    }

    public void handleRequestCraft(PatternData pattern, int count, ServerPlayer serverPlayer) {
        if (serverPlayer != player || serverPlayer.containerMenu != this || !stillValid(serverPlayer)) {
            return;
        }
        if (getNetwork() != null) {
            boolean started = getNetwork().requestCraft(pattern, count);
            if (started) {
                syncToPlayer(serverPlayer);
            }
        }
    }

    public void handleUpdateStockRule(UpdateStockKeepRulePayload payload, ServerPlayer serverPlayer) {
        if (serverPlayer != player
                || serverPlayer.containerMenu != this
                || !stillValid(serverPlayer)
                || payload == null
                || payload.item().isEmpty()) {
            return;
        }
        ResourceNetwork net = getNetwork();
        ControllerBlockEntity controller = net == null ? null : net.getController();
        if (controller == null || !controller.isStockKeeperUnlocked()) {
            syncToPlayer(serverPlayer);
            return;
        }
        if (payload.remove()) {
            controller.removeStockKeepRule(payload.item());
        } else {
            int min = Math.clamp(payload.minAmount(), 0, StockKeepRule.MAX_AMOUNT);
            int max = Math.clamp(payload.maxAmount(), Math.max(1, min), StockKeepRule.MAX_AMOUNT);
            controller.setStockKeepRule(new StockKeepRule(payload.item(), min, max, payload.enabled()));
            if (payload.enabled()) {
                controller.runStockKeeperCheckNow();
            }
        }
        syncToPlayer(serverPlayer);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player != this.player || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (player.level().isClientSide()) {
            return true;
        }
        if (isWireless) {
            return wirelessSession != null && wirelessSession.valid(player) && wirelessSession.canMode(2);
        }
        if (sourceGrid != null) {
            return !sourceGrid.isRemoved()
                    && sourceGrid.getLevel() == player.level()
                    && player.level().getBlockEntity(sourceGrid.getBlockPos()) == sourceGrid
                    && stillValid(
                            ContainerLevelAccess.create(sourceGrid.getLevel(), sourceGrid.getBlockPos()),
                            player,
                            ModBlocks.GRID.get());
        }
        return blockEntity != null
                && !blockEntity.isRemoved()
                && blockEntity.getLevel() == player.level()
                && player.level().getBlockEntity(blockEntity.getBlockPos()) == blockEntity
                && stillValid(
                        ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos()),
                        player,
                        ModBlocks.AUTOCRAFT_TERMINAL.get());
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (player.containerMenu != this || !stillValid(player)) {
            return false;
        }
        if (id == RETURN_TO_GRID_BUTTON && sourceGrid != null && player instanceof ServerPlayer serverPlayer) {
            ControllerBlockEntity controller =
                    sourceGrid.getNetwork() == null ? null : sourceGrid.getNetwork().getController();
            var opened =
                    serverPlayer.openMenu(
                            sourceGrid,
                            buf -> {
                                buf.writeBlockPos(sourceGrid.getBlockPos());
                                buf.writeBoolean(false);
                                FilterFeature.writeOpeningData(buf, controller);
                            });
            FilterFeature.syncOpenedMenu(serverPlayer, opened, controller);
            return true;
        }
        return wirelessSession != null && wirelessSession.switchMode(player, id);
    }

    public boolean isWireless() {
        return isWireless;
    }

    public TerminalData getTerminalData() {
        return player.level().isClientSide()
                ? clientTerminalData
                : wirelessSession == null
                        ? isWireless ? TerminalData.FRESH : TerminalData.LEGACY
                        : wirelessSession.getTerminalData();
    }
}
