package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.autocraft.SyncPinnedCraftsPayload;
import io.github.c_like_900.simpleresourcenetwork.autocraft.client.AutocraftHudOverlay;
import io.github.c_like_900.simpleresourcenetwork.block.StorageDrawerBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.AutocraftTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterEnergyMode;
import io.github.c_like_900.simpleresourcenetwork.blockentity.GridBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.client.AutocraftTerminalScreen;
import io.github.c_like_900.simpleresourcenetwork.client.ControllerScreen;
import io.github.c_like_900.simpleresourcenetwork.client.CrafterScreen;
import io.github.c_like_900.simpleresourcenetwork.client.FilterManagerScreen;
import io.github.c_like_900.simpleresourcenetwork.client.GridScreen;
import io.github.c_like_900.simpleresourcenetwork.client.PatternStorageScreen;
import io.github.c_like_900.simpleresourcenetwork.client.PatternTerminalScreen;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.filter.FilteredMenu;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.menu.AutocraftTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerLayout;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.CrafterMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.FilterManagerMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternStorageMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.UpgradeTreeLayout;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlock;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorFeature;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorMenu;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorMenuStatePayload;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorScreen;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorSettings;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ControllerSnapshotPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord;
import io.github.c_like_900.simpleresourcenetwork.ponder.PonderIndexScreen;
import io.github.c_like_900.simpleresourcenetwork.ponder.PonderRegistry;
import io.github.c_like_900.simpleresourcenetwork.ponder.PonderScreen;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentConfig;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentView;
import io.github.c_like_900.simpleresourcenetwork.progression.UpgradeDeviceHub;
import io.netty.buffer.Unpooled;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Runs through Minecraft screen APIs. Never reads or controls native application input. */
@Mod(value = "srn_client_smoke", dist = Dist.CLIENT)
public final class ClientSmokeMod {
    private static final int TICKS_BETWEEN_STEPS = 10;
    private static final int ESCAPE_KEY = 256;
    private static final int MONITOR_MENU_ID = 190;
    private static final int ENCODER_MENU_ID = 191;
    private static final int PATTERN_STORAGE_MENU_ID = 192;
    private static final int CRAFTER_MENU_ID = 193;
    private static final int CONTROLLER_MENU_ID = 194;
    private static final int GRID_MENU_ID = 195;
    private static final int FILTER_MENU_ID = 196;
    private static final int AUTOCRAFT_MENU_ID = 197;
    private static final int WIRELESS_GRID_TAB_BUTTON = 100;
    private static final int WIRELESS_ENCODER_TAB_BUTTON = 101;
    private static final int WIRELESS_JOBS_TAB_BUTTON = 102;
    private static final int FIXTURE_LOG_COUNT = 906;
    private static final int FIXTURE_MONITOR_SCALE_PERCENT = 175;
    private static final BlockPos WORLD_DRAWER_POS = new BlockPos(30, 100, 0);
    private static final BlockPos WORLD_CONTROLLER_POS = new BlockPos(31, 100, 0);
    private static final BlockPos WORLD_MONITOR_POS = new BlockPos(32, 100, 0);

    // Each step retains one ten-tick interval, including explicit packet/render waits.
    private enum SmokeStep {
        OPEN_MONITOR,
        OPEN_MONITOR_PREVIEW,
        RETURN_FROM_MONITOR_PREVIEW,
        RESIZE_MONITOR_PREVIEW,
        OPEN_MONITOR_ROW_EDITOR,
        OPEN_MONITOR_SOURCE_SELECTOR,
        OPEN_MONITOR_STYLE_SELECTOR,
        OPEN_MONITOR_ITEM_SELECTOR,
        RETURN_TO_MONITOR_PREVIEW,
        RECEIVE_MONITOR_SETTINGS_REPLY,
        VERIFY_MONITOR_REPLY_AND_OPEN_CRAFTING_ENCODER,
        OPEN_PROCESSING_ENCODER,
        OPEN_SMALL_PATTERN_STORAGE,
        OPEN_FULL_PATTERN_STORAGE,
        OPEN_LOCAL_CRAFTER,
        OPEN_EXTERNAL_CRAFTER,
        SCROLL_EXTERNAL_PATTERNS,
        OPEN_CONTROLLER,
        SELECT_CRAFTING_BRANCH,
        SELECT_CRAFTING_SPEED,
        SELECT_PATTERN_CAPACITY,
        OPEN_GRID,
        VERIFY_GRID_FILTERS,
        OPEN_FILTER_DELETE_PAGE,
        RECEIVE_REMOTE_FILTER_DELETION,
        VERIFY_REMOTE_FILTER_DELETION,
        CREATE_WORLD_FIXTURES,
        WAIT_FOR_WORLD_PACKETS,
        WAIT_FOR_WORLD_RENDER,
        VERIFY_DRAWER_AND_MOVE_CAMERA,
        WAIT_FOR_CAMERA_RENDER,
        VERIFY_MERGED_MONITOR,
        OPEN_WIRELESS_TERMINAL,
        WAIT_FOR_WIRELESS_GRID,
        VERIFY_WIRELESS_GRID,
        WAIT_FOR_WIRELESS_ENCODER,
        VERIFY_WIRELESS_ENCODER,
        WAIT_FOR_WIRELESS_JOBS,
        VERIFY_WIRELESS_JOBS,
        WAIT_FOR_WIRELESS_RETURN,
        REPLACE_HELD_WIRELESS_TERMINAL,
        WAIT_FOR_WIRELESS_CLOSE,
        VERIFY_WIRELESS_CLOSE_AND_OPEN_SYNTHESIZER,
        VERIFY_EMPTY_SYNTHESIZER,
        VERIFY_LARGE_SYNTHESIZER_CONTRIBUTION,
        WAIT_FOR_SYNTHESIZER_CYCLE,
        WAIT_FOR_SYNTHESIZER_CHUNK_TICKING,
        WAIT_FOR_SYNTHESIZER_ENERGY_PACKET,
        VERIFY_UNLOCKED_SYNTHESIZER,
        VERIFY_PAUSED_SYNTHESIZER,
        WAIT_FOR_SYNTHESIZER_WORLD_RENDER,
        CAPTURE_SYNTHESIZER_IN_WORLD,
        VERIFY_SYNTHESIZER_ANIMATION_AND_OPEN_STORAGE_BRANCHES,
        CAPTURE_STORAGE_BRANCHES_AND_OPEN_BULK_STORAGE,
        VERIFY_BULK_STORAGE_BASE,
        VERIFY_BULK_STORAGE_UPGRADED,
        VERIFY_BULK_STORAGE_WITHDRAWAL,
        VERIFY_BULK_STORAGE_REDEPOSIT,
        VERIFY_BULK_STORAGE_BUS_ACCESS,
        VERIFY_BULK_STORAGE_DOWNGRADE,
        VERIFY_BULK_STORAGE_CLOSED_RECOVERY_AND_OPEN_PICK,
        PRESS_WORLD_NETWORK_PICK,
        VERIFY_WORLD_PICK_AND_RESTOCK,
        PRESS_EXISTING_WORLD_PICK,
        VERIFY_EXISTING_WORLD_PICK,
        VERIFY_WORLD_PICK_FALLBACK_AND_OPEN_ANCHOR,
        VERIFY_NETWORK_ANCHOR_AND_TOGGLE_ON,
        VERIFY_NETWORK_ANCHOR_OVERLAY_ON_AND_TOGGLE_OFF,
        VERIFY_NETWORK_ANCHOR_OVERLAY_OFF_AND_CLEANUP,
        SCHEMATIC_CREATE_FIXTURE,
        SCHEMATIC_OPEN_SAVE,
        SCHEMATIC_CLICK_SAVE,
        SCHEMATIC_VERIFY_CAPTURED_AND_OPEN_CONFIG,
        SCHEMATIC_VERIFY_CONFIG_AND_TILING,
        SCHEMATIC_CLOSE_CONFIG_FOR_HOLOGRAM,
        SCHEMATIC_CAPTURE_HOLOGRAM_AND_OPEN_PROJECTOR,
        SCHEMATIC_VERIFY_PROJECTOR_AND_PUSH_PICKER,
        SCHEMATIC_SELECT_AND_LOAD_FILE,
        SCHEMATIC_VERIFY_PROJECTOR_LOADED_AND_MATERIALS,
        SCHEMATIC_START_PROJECTOR,
        SCHEMATIC_VERIFY_BUILT_AND_CLEANUP,
        TOPOLOGY_CREATE_FIXTURE,
        TELEMETRY_OPEN_DASHBOARD,
        TELEMETRY_CAPTURE_AND_OPEN_MAP,
        TOPOLOGY_VERIFY_2D_AND_HEATMAP,
        TOPOLOGY_SWITCH_3D,
        TOPOLOGY_ACTIVATE_WAYPOINT,
        TOPOLOGY_CAPTURE_WAYPOINT_AND_CLEANUP,
        TOUCH_CREATE_FIXTURE_AND_OPEN_BEACON,
        TOUCH_CAPTURE_BEACON_AND_OPEN_MONITOR,
        TOUCH_OPEN_MONITOR_PREVIEW,
        TOUCH_OPEN_ACTIONS_TAB,
        TOUCH_CLOSE_FOR_WORLD_VIEW,
        TOUCH_CAPTURE_WORLD_AND_CLEANUP,
        DECONSTRUCTOR_CREATE_AND_OPEN,
        DECONSTRUCTOR_CAPTURE_GUI_AND_CLOSE,
        DECONSTRUCTOR_CAPTURE_WORLD_AND_CLEANUP,
        SPAWN_CONTROL_CREATE_AND_OPEN_SUPPRESSOR,
        SPAWN_CONTROL_CAPTURE_SUPPRESSOR_AND_OPEN_MODULATOR,
        SPAWN_CONTROL_CAPTURE_MODULATOR_AND_CLEANUP,
        QUANTUM_CAPSULE_OPEN_PREVIEW,
        QUANTUM_CAPSULE_CAPTURE_AND_CLEANUP,
        POTION_DIFFUSER_CREATE_AND_OPEN,
        POTION_DIFFUSER_CAPTURE_AND_CLEANUP,
        AUTOMATION_CREATE_AND_OPEN_ACCEL,
        AUTOMATION_CAPTURE_ACCEL_AND_OPEN_BREAKER,
        AUTOMATION_CAPTURE_BREAKER_AND_CLEANUP,
        QUARRY_CREATE_AND_OPEN,
        QUARRY_CAPTURE_AND_CLEANUP,
        OPEN_PONDER_CATALOG,
        CAPTURE_PONDER_CATALOG_AND_OPEN_CONTROLLER_PONDER,
        CAPTURE_CONTROLLER_PONDER_AND_OPEN_CRAFTER_PONDER,
        CAPTURE_CRAFTER_PONDER_AND_FINISH;

        static SmokeStep at(int index) {
            SmokeStep[] steps = values();
            if (index < 0 || index >= steps.length) {
                throw new AssertionError("Unexpected smoke step");
            }
            return steps[index];
        }
    }

    private int elapsedTicks;
    private int nextStepIndex;
    private int checks;
    private boolean finished;
    private MonitorScreen monitor;
    private MonitorMenu monitorMenu;
    private final SynthesizerClientChecks synthesizerChecks = new SynthesizerClientChecks();
    private final BulkStorageClientChecks bulkStorageChecks = new BulkStorageClientChecks();
    private final NetworkBlockPickClientChecks blockPickChecks = new NetworkBlockPickClientChecks();
    private final NetworkAnchorClientChecks anchorChecks = new NetworkAnchorClientChecks();
    private final SchematicClientChecks schematicChecks = new SchematicClientChecks();
    private final TopologyClientChecks topologyChecks = new TopologyClientChecks();
    private final TouchCommandCenterClientChecks touchChecks = new TouchCommandCenterClientChecks();
    private final DeconstructorClientChecks deconstructorChecks = new DeconstructorClientChecks();
    private final SpawnControlClientChecks spawnControlChecks = new SpawnControlClientChecks();
    private final QuantumCapsuleClientChecks capsuleChecks = new QuantumCapsuleClientChecks();
    private final PotionDiffuserClientChecks potionChecks = new PotionDiffuserClientChecks();
    private final AutomationClientChecks automationChecks = new AutomationClientChecks();
    private final SpatialQuarryClientChecks quarryChecks = new SpatialQuarryClientChecks();
    private final List<String> results = new ArrayList<>();

    public ClientSmokeMod() {
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (finished
                || minecraft.player == null
                || minecraft.level == null
                || ++elapsedTicks % TICKS_BETWEEN_STEPS != 0) {
            return;
        }
        try {
            switch (SmokeStep.at(nextStepIndex++)) {
                case OPEN_MONITOR -> {
                    var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), minecraft.level.registryAccess());
                    try {
                        buffer.writeBlockPos(BlockPos.ZERO);
                        buffer.writeBlockPos(BlockPos.ZERO);
                        buffer.writeVarInt(0);
                        MonitorSettings.preset(0).write(buffer);
                        monitorMenu = new MonitorMenu(MONITOR_MENU_ID, minecraft.player.getInventory(), buffer);
                    } finally {
                        buffer.release();
                    }
                    monitor =
                            new MonitorScreen(
                                    monitorMenu, minecraft.player.getInventory(), Component.literal("Монитор"));
                    minecraft.gui.setScreen(monitor);
                    check(monitorPage().equals("OVERVIEW"), "monitor opens overview");
                }
                case OPEN_MONITOR_PREVIEW -> {
                    captureScreenshot("monitor-overview");
                    pressMonitorButton("Вид и масштаб");
                    check(monitorPage().equals("PREVIEW"), "preview opens");
                }
                case RETURN_FROM_MONITOR_PREVIEW -> {
                    captureScreenshot("monitor-preview-100");
                    pressMonitorEscape();
                    check(monitorPage().equals("OVERVIEW"), "Esc from preview returns overview (reported crash)");
                }
                case RESIZE_MONITOR_PREVIEW -> {
                    pressMonitorButton("Вид и масштаб");
                    var slider =
                            monitor.children().stream()
                                    .filter(AbstractSliderButton.class::isInstance)
                                    .map(AbstractSliderButton.class::cast)
                                    .findFirst()
                                    .orElseThrow();
                    slider.mouseClicked(
                            new MouseButtonEvent(
                                    slider.getX() + slider.getWidth() * .6,
                                    slider.getY() + 8,
                                    new MouseButtonInfo(0, 0)),
                            false);
                    check((int) readField(monitor, "scalePercent") > 100, "slider changes draft scale");
                    monitor.resize(monitor.width, monitor.height);
                    check(monitorPage().equals("PREVIEW"), "preview survives resize");
                }
                case OPEN_MONITOR_ROW_EDITOR -> {
                    captureScreenshot("monitor-preview-scaled");
                    pressMonitorEscape();
                    openFirstMonitorRow();
                    check(monitorPage().equals("EDITOR"), "row editor opens");
                }
                case OPEN_MONITOR_SOURCE_SELECTOR -> {
                    captureScreenshot("monitor-row-editor");
                    pressMonitorButtonStartingWith("Состояние сети");
                    check(monitorPage().equals("SOURCE"), "source selector opens");
                }
                case OPEN_MONITOR_STYLE_SELECTOR -> {
                    captureScreenshot("monitor-sources");
                    pressMonitorEscape();
                    check(monitorPage().equals("EDITOR"), "source back preserves editor");
                    pressMonitorButtonStartingWith("Подпись и значение");
                }
                case OPEN_MONITOR_ITEM_SELECTOR -> {
                    captureScreenshot("monitor-styles");
                    pressMonitorEscape();
                    pressMonitorEscape();
                    check(monitorPage().equals("OVERVIEW"), "editor cancel returns overview");
                    pressMonitorButton("+ Добавить строку");
                    pressMonitorButton("Выбрать…");
                }
                case RETURN_TO_MONITOR_PREVIEW -> {
                    captureScreenshot("monitor-items");
                    pressMonitorEscape();
                    check(monitorPage().equals("EDITOR"), "item selector back preserves draft");
                    pressMonitorEscape();
                    pressMonitorButton("Вид и масштаб");
                }
                case RECEIVE_MONITOR_SETTINGS_REPLY -> {
                    monitorMenu.receive(
                            new MonitorMenuStatePayload(
                                    MONITOR_MENU_ID, 1, MonitorSettings.preset(1), "Настройки обновлены"));
                }
                case VERIFY_MONITOR_REPLY_AND_OPEN_CRAFTING_ENCODER -> {
                    check(monitorPage().equals("OVERVIEW"), "server reply closes preview safely");
                    pressMonitorButton("Вид и масштаб");
                    pressMonitorEscape();
                    check(monitorPage().equals("OVERVIEW"), "preview Esc after reply");
                    openPatternEncoder(false);
                }
                case OPEN_PROCESSING_ENCODER -> {
                    captureScreenshot("encoding-crafting");
                    openPatternEncoder(true);
                }
                case OPEN_SMALL_PATTERN_STORAGE -> {
                    captureScreenshot("encoding-processing");
                    openPatternStorage(8);
                }
                case OPEN_FULL_PATTERN_STORAGE -> {
                    captureScreenshot("vault-eight-patterns");
                    check(
                            ((PatternStorageScreen) minecraft.gui.screen()).getMenu().getPageCount() == 1,
                            "eight templates hide second page");
                    openPatternStorage(54);
                }
                case OPEN_LOCAL_CRAFTER -> {
                    captureScreenshot("vault-full-first-page");
                    check(
                            ((PatternStorageScreen) minecraft.gui.screen()).getMenu().getPageCount() == 2,
                            "full page permits further insertion");
                    openCrafter(false);
                }
                case OPEN_EXTERNAL_CRAFTER -> {
                    captureScreenshot("crafter-local-results");
                    openCrafter(true);
                }
                case SCROLL_EXTERNAL_PATTERNS -> {
                    captureScreenshot("crafter-external-results");
                    var screen = (CrafterScreen) minecraft.gui.screen();
                    screen.mouseScrolled((screen.width - 176) / 2d + 15, (screen.height - 234) / 2d + 60, 0, -1);
                    check(screen.getMenu().getReferencedPage() == 1, "external patterns beyond first 27 are reachable");
                }
                case OPEN_CONTROLLER -> {
                    captureScreenshot("crafter-external-second-page");
                    openController();
                }
                case SELECT_CRAFTING_BRANCH -> {
                    captureScreenshot("controller-tree-center");
                    // Zoom all the way out to view the complete radial tree, then test mouse-drag panning.
                    zoomControllerTree(-6);
                    check(
                            (float) readField(minecraft.gui.screen(), "zoom") < 0.50f,
                            "mouse wheel zooms out to full radial tree overview");
                }
                case SELECT_CRAFTING_SPEED -> {
                    captureScreenshot("controller-tree-zoomed-out");
                    dragControllerTree(200, 140, 160, 110);
                    check(
                            Math.abs((double) readField(minecraft.gui.screen(), "panX")) > 1.0
                                    || Math.abs((double) readField(minecraft.gui.screen(), "panY")) > 1.0,
                            "dragging with left mouse button pans the upgrade tree");
                    pressScreenButton("Центр");
                    check(
                            Math.abs(
                                                    (double) readField(minecraft.gui.screen(), "panX")
                                                            - UpgradeTreeLayout.INITIAL_PAN_X)
                                            < 0.01
                                    && Math.abs(
                                                    (double) readField(minecraft.gui.screen(), "panY")
                                                            - UpgradeTreeLayout.INITIAL_PAN_Y)
                                            < 0.01
                                    && Math.abs(
                                                    (float) readField(minecraft.gui.screen(), "zoom")
                                                            - UpgradeTreeLayout.DEFAULT_ZOOM)
                                            < 0.01f,
                            "center button resets tree pan and zoom to controller core");
                    clickControllerHubNode(UpgradeDeviceHub.CRAFTER);
                    check(
                            readField(minecraft.gui.screen(), "selectedHub") == UpgradeDeviceHub.CRAFTER
                                    && readField(minecraft.gui.screen(), "selected") == null,
                            "clicking device hub opens device hub inspector");
                    clickControllerTreeNode(DevelopmentAttribute.CRAFTING_SPEED);
                    check(
                            readField(minecraft.gui.screen(), "selected") == DevelopmentAttribute.CRAFTING_SPEED
                                    && readField(minecraft.gui.screen(), "selectedHub") == null,
                            "clicking crafting speed node opens side upgrade inspector");
                }
                case SELECT_PATTERN_CAPACITY -> {
                    captureScreenshot("controller-speed-costs");
                    checks += UpgradeCostClientChecks.run((ControllerScreen) minecraft.gui.screen());
                    minecraft.gui.screen().keyPressed(new KeyEvent(ESCAPE_KEY, 0, 0));
                    check(
                            readField(minecraft.gui.screen(), "selected") == null,
                            "Esc closes upgrade inspector without closing controller");
                    clickControllerTreeNode(DevelopmentAttribute.PATTERN_CAPACITY);
                    check(
                            readField(minecraft.gui.screen(), "selected") == DevelopmentAttribute.PATTERN_CAPACITY,
                            "clicking pattern capacity node opens its independent inspector");
                }
                case OPEN_GRID -> {
                    captureScreenshot("controller-pattern-costs");
                    openGrid();
                }
                case VERIFY_GRID_FILTERS -> {
                    captureScreenshot("grid-filters-left");
                    var screen = (GridScreen) minecraft.gui.screen();
                    var menu = screen.getMenu();
                    menu.terminalFilterState().select(sampleFilters().getFirst().id());
                    check(filteredGridEntryCount(screen) == 1, "chosen explicit log tag filters visible items");
                    var search = (net.minecraft.client.gui.components.EditBox) readField(screen, "searchBox");
                    search.setValue("железо");
                    check(filteredGridEntryCount(screen) == 0, "search is inside selected category");
                    search.setValue("");
                    check(
                            filteredGridEntryCount(screen) == 1 && menu.getStoredItems().size() == 3,
                            "display filter preserves raw network resources");
                    setField(screen, "scrollOffset", 999);
                    filteredGridEntryCount(screen);
                    check((int) readField(screen, "scrollOffset") == 0, "shrinking list clamps real grid viewport");
                    openFilters();
                }
                case OPEN_FILTER_DELETE_PAGE -> {
                    captureScreenshot("filter-manager");
                    pressScreenButton("Удалить");
                    check(
                            readField(minecraft.gui.screen(), "page").toString().equals("DELETE"),
                            "category delete page opens");
                }
                case RECEIVE_REMOTE_FILTER_DELETION -> {
                    var screen = (FilterManagerScreen) minecraft.gui.screen();
                    screen.getMenu()
                            .terminalFilterState()
                            .update("smoke/controller", 2, List.of(), "Категория удалена другим игроком");
                }
                case VERIFY_REMOTE_FILTER_DELETION -> {
                    check(
                            readField(minecraft.gui.screen(), "page").toString().equals("MAIN"),
                            "deleted category exits delete page safely");
                    captureScreenshot("filter-deleted-remotely");
                    openAutocraft();
                }
                case CREATE_WORLD_FIXTURES -> {
                    captureScreenshot("autocraft-without-filters");
                    AutocraftHudOverlay.clear();
                    createWorldFixtures();
                }
                case WAIT_FOR_WORLD_PACKETS, WAIT_FOR_WORLD_RENDER -> {
                    /* Allow normal chunk and block-entity packets to reach the renderer. */
                }
                case VERIFY_DRAWER_AND_MOVE_CAMERA -> {
                    check(
                            minecraft.level.getBlockEntity(WORLD_DRAWER_POS) instanceof StorageDrawerBlockEntity drawer
                                    && drawer.getStoredCount() == FIXTURE_LOG_COUNT,
                            "drawer count synced to client");
                    captureScreenshot("drawer-count-in-world");
                    minecraft
                            .getSingleplayerServer()
                            .execute(
                                    () ->
                                            minecraft
                                                    .getSingleplayerServer()
                                                    .getPlayerList()
                                                    .getPlayers()
                                                    .getFirst()
                                                    .connection
                                                    .teleport(33.5, 99.35, -4.5, 0, 0));
                }
                case WAIT_FOR_CAMERA_RENDER -> {
                    /* Camera teleport acknowledgement and chunk render. */
                }
                case VERIFY_MERGED_MONITOR -> {
                    var panel = (MonitorBlockEntity) minecraft.level.getBlockEntity(WORLD_MONITOR_POS);
                    check(
                            panel != null && panel.getPanelWidth() == 3 && panel.getPanelHeight() == 2,
                            "merged monitor geometry synced");
                    check(
                            panel.getSettings().scalePercent() == FIXTURE_MONITOR_SCALE_PERCENT,
                            "monitor scale synced to renderer");
                    captureScreenshot("monitor-merged-in-world");
                }
                case OPEN_WIRELESS_TERMINAL -> openWirelessTerminal();
                case WAIT_FOR_WIRELESS_GRID,
                        WAIT_FOR_WIRELESS_ENCODER,
                        WAIT_FOR_WIRELESS_JOBS,
                        WAIT_FOR_WIRELESS_RETURN,
                        WAIT_FOR_WIRELESS_CLOSE -> {
                    /* Normal network round trip and screen initialization. */
                }
                case VERIFY_WIRELESS_GRID -> {
                    check(
                            minecraft.gui.screen() instanceof GridScreen
                                    && minecraft.player.containerMenu instanceof GridMenu,
                            "real wireless opens crafting terminal");
                    captureScreenshot("wireless-crafting-terminal");
                    selectWirelessTab(WIRELESS_ENCODER_TAB_BUTTON);
                }
                case VERIFY_WIRELESS_ENCODER -> {
                    check(
                            minecraft.gui.screen() instanceof PatternTerminalScreen
                                    && minecraft.player.containerMenu instanceof PatternTerminalMenu,
                            "wireless tab opens encoder without a physical table");
                    captureScreenshot("wireless-pattern-encoder");
                    selectWirelessTab(WIRELESS_JOBS_TAB_BUTTON);
                }
                case VERIFY_WIRELESS_JOBS -> {
                    check(
                            minecraft.gui.screen() instanceof AutocraftTerminalScreen
                                    && minecraft.player.containerMenu instanceof AutocraftTerminalMenu,
                            "wireless tab opens jobs without physical job terminal");
                    captureScreenshot("wireless-jobs");
                    selectWirelessTab(WIRELESS_GRID_TAB_BUTTON);
                }
                case REPLACE_HELD_WIRELESS_TERMINAL -> {
                    check(
                            minecraft.gui.screen() instanceof GridScreen,
                            "wireless resource tab returns to crafting grid");
                    minecraft
                            .getSingleplayerServer()
                            .execute(
                                    () ->
                                            minecraft
                                                    .getSingleplayerServer()
                                                    .getPlayerList()
                                                    .getPlayers()
                                                    .getFirst()
                                                    .setItemInHand(
                                                            net.minecraft.world.InteractionHand.MAIN_HAND,
                                                            new ItemStack(Items.STICK)));
                }
                case VERIFY_WIRELESS_CLOSE_AND_OPEN_SYNTHESIZER -> {
                    check(minecraft.gui.screen() == null, "wireless closes when its exact held terminal is replaced");
                    synthesizerChecks.createEmptyFixture();
                }
                case VERIFY_EMPTY_SYNTHESIZER -> {
                    synthesizerChecks.verifyEmptyMenu();
                    captureScreenshot("synthesizer-empty");
                    synthesizerChecks.openLargeContribution();
                }
                case VERIFY_LARGE_SYNTHESIZER_CONTRIBUTION -> {
                    synthesizerChecks.verifyLargeContribution();
                    captureScreenshot("synthesizer-contribution");
                    synthesizerChecks.openUnlocked();
                }
                case WAIT_FOR_SYNTHESIZER_CYCLE,
                        WAIT_FOR_SYNTHESIZER_CHUNK_TICKING,
                        WAIT_FOR_SYNTHESIZER_ENERGY_PACKET -> {
                    // A newly watched chunk must start ticking, finish a cycle and send the resulting FE update.
                }
                case VERIFY_UNLOCKED_SYNTHESIZER -> {
                    synthesizerChecks.verifyUnlocked();
                    captureScreenshot("synthesizer-unlocked");
                    synthesizerChecks.togglePause();
                }
                case VERIFY_PAUSED_SYNTHESIZER -> {
                    synthesizerChecks.verifyPaused();
                    captureScreenshot("synthesizer-paused");
                    synthesizerChecks.showInWorld();
                }
                case WAIT_FOR_SYNTHESIZER_WORLD_RENDER -> {
                    // Chunk/block updates and spectator camera reach the client through normal packets.
                }
                case CAPTURE_SYNTHESIZER_IN_WORLD -> {
                    synthesizerChecks.rememberAnimation();
                    captureScreenshot("synthesizer-in-world");
                }
                case VERIFY_SYNTHESIZER_ANIMATION_AND_OPEN_STORAGE_BRANCHES -> {
                    synthesizerChecks.verifyAnimation();
                    captureScreenshot("synthesizer-in-world-rotated");
                    checks += synthesizerChecks.getCheckCount();
                    openController();
                    var ctrlScreen = (AbstractContainerScreen<?>) minecraft.gui.screen();
                    int treeH = ControllerLayout.treeHeight(ctrlScreen.getImageHeight());
                    // Jump across the map via minimap into the north-east storage branch and select STORAGE_SLOTS.
                    clickController(
                            ControllerLayout.TREE_X + ControllerLayout.MINIMAP_MARGIN + 44,
                            ControllerLayout.TREE_Y
                                    + treeH
                                    - ControllerLayout.MINIMAP_MARGIN
                                    - ControllerLayout.MINIMAP_HEIGHT
                                    + 12);
                    check(
                            (double) readField(minecraft.gui.screen(), "panX") > 30.0
                                    && (double) readField(minecraft.gui.screen(), "panY") < -20.0,
                            "clicking minimap jumps directly to the north-east storage sector");
                    clickControllerTreeNode(DevelopmentAttribute.STORAGE_SLOTS);
                    check(
                            readField(minecraft.gui.screen(), "selected") == DevelopmentAttribute.STORAGE_SLOTS,
                            "storage slots node opens in inspector after minimap jump");
                }
                case CAPTURE_STORAGE_BRANCHES_AND_OPEN_BULK_STORAGE -> {
                    captureScreenshot("controller-storage-branches");
                    bulkStorageChecks.createBaseFixture();
                }
                case VERIFY_BULK_STORAGE_BASE -> {
                    bulkStorageChecks.verifyBase();
                    captureScreenshot("bulk-storage-base");
                    bulkStorageChecks.upgradeAndFill();
                }
                case VERIFY_BULK_STORAGE_UPGRADED -> {
                    bulkStorageChecks.verifyUpgraded();
                    captureScreenshot("bulk-storage-upgraded");
                    bulkStorageChecks.clickCell(0);
                }
                case VERIFY_BULK_STORAGE_WITHDRAWAL -> {
                    bulkStorageChecks.verifyWithdrawal();
                    bulkStorageChecks.clickCell(0);
                }
                case VERIFY_BULK_STORAGE_REDEPOSIT -> {
                    bulkStorageChecks.verifyRedeposit();
                    bulkStorageChecks.attachStorageBus();
                }
                case VERIFY_BULK_STORAGE_BUS_ACCESS -> {
                    bulkStorageChecks.verifyBusAccess();
                    captureScreenshot("bulk-storage-bus-access");
                    bulkStorageChecks.disconnectController();
                }
                case VERIFY_BULK_STORAGE_DOWNGRADE -> {
                    bulkStorageChecks.verifyDowngrade();
                    captureScreenshot("bulk-storage-downgraded");
                    bulkStorageChecks.clickCell(53);
                }
                case VERIFY_BULK_STORAGE_CLOSED_RECOVERY_AND_OPEN_PICK -> {
                    bulkStorageChecks.verifyClosedRecovery();
                    checks += bulkStorageChecks.getCheckCount();
                    blockPickChecks.createFixture();
                }
                case PRESS_WORLD_NETWORK_PICK -> blockPickChecks.pressPick();
                case VERIFY_WORLD_PICK_AND_RESTOCK -> {
                    blockPickChecks.verifyDeliveryAndRestock();
                    captureScreenshot("network-pick-block-in-world");
                }
                case PRESS_EXISTING_WORLD_PICK -> blockPickChecks.pressExisting();
                case VERIFY_EXISTING_WORLD_PICK -> blockPickChecks.verifyExistingAndRemoveTerminal();
                case VERIFY_WORLD_PICK_FALLBACK_AND_OPEN_ANCHOR -> {
                    blockPickChecks.verifyVanillaFallback();
                    checks += blockPickChecks.getCheckCount();
                    anchorChecks.createFixture();
                }
                case VERIFY_NETWORK_ANCHOR_AND_TOGGLE_ON -> {
                    anchorChecks.verifyOpenAndToggleOn();
                    captureScreenshot("network-anchor");
                }
                case VERIFY_NETWORK_ANCHOR_OVERLAY_ON_AND_TOGGLE_OFF -> {
                    anchorChecks.verifyOverlayOnAndToggleOff();
                    captureScreenshot("network-anchor-overlay-on");
                }
                case VERIFY_NETWORK_ANCHOR_OVERLAY_OFF_AND_CLEANUP -> {
                    anchorChecks.verifyOverlayOffAndCleanup();
                    checks += anchorChecks.getCheckCount();
                }
                case SCHEMATIC_CREATE_FIXTURE -> schematicChecks.createFixtureWithBlankSelection();
                case SCHEMATIC_OPEN_SAVE -> {
                    captureScreenshot("schematic-blank-hud");
                    schematicChecks.openBlankSaveScreen();
                }
                case SCHEMATIC_CLICK_SAVE -> {
                    captureScreenshot("schematic-library-save");
                    schematicChecks.clickSaveBlueprint();
                }
                case SCHEMATIC_VERIFY_CAPTURED_AND_OPEN_CONFIG ->
                        schematicChecks.verifyCapturedBlueprintAndOpenConfig();
                case SCHEMATIC_VERIFY_CONFIG_AND_TILING -> {
                    captureScreenshot("schematic-config-position");
                    schematicChecks.verifyConfigPositionAndSwitchToTiling();
                }
                case SCHEMATIC_CLOSE_CONFIG_FOR_HOLOGRAM -> {
                    captureScreenshot("schematic-config-tiling");
                    schematicChecks.closeConfigForHologramShot();
                }
                case SCHEMATIC_CAPTURE_HOLOGRAM_AND_OPEN_PROJECTOR -> {
                    captureScreenshot("schematic-hologram-in-world");
                    schematicChecks.openProjectorWithBlankSlot();
                }
                case SCHEMATIC_VERIFY_PROJECTOR_AND_PUSH_PICKER -> {
                    captureScreenshot("matter-projector-control");
                    schematicChecks.verifyProjectorAndPushFilePickerLayer();
                }
                case SCHEMATIC_SELECT_AND_LOAD_FILE -> {
                    captureScreenshot("matter-projector-file-picker");
                    schematicChecks.selectFileAndLoadIntoProjector();
                }
                case SCHEMATIC_VERIFY_PROJECTOR_LOADED_AND_MATERIALS ->
                        schematicChecks.verifyProjectorLoadedAndOpenMaterialsTab();
                case SCHEMATIC_START_PROJECTOR -> {
                    captureScreenshot("matter-projector-materials");
                    schematicChecks.verifyStartAndToggleButtonsAndCleanup();
                }
                case SCHEMATIC_VERIFY_BUILT_AND_CLEANUP -> {
                    captureScreenshot("matter-projector-started");
                    schematicChecks.verifyBuildCompletedAndCleanup();
                    checks += schematicChecks.getCheckCount();
                }
                case TOPOLOGY_CREATE_FIXTURE -> topologyChecks.createMultiFloorFixtureAndOpenController();
                case TELEMETRY_OPEN_DASHBOARD -> topologyChecks.openTelemetryFromController();
                case TELEMETRY_CAPTURE_AND_OPEN_MAP -> {
                    captureScreenshot("telemetry-dashboard");
                    topologyChecks.verifyTelemetryAndReturnToController();
                    topologyChecks.openTopologyFromController();
                }
                case TOPOLOGY_VERIFY_2D_AND_HEATMAP -> {
                    captureScreenshot("topology-3d-view");
                    topologyChecks.verify3DDefaultAndSwitchToHeatMap();
                }
                case TOPOLOGY_SWITCH_3D -> {
                    captureScreenshot("topology-3d-heatmap");
                    topologyChecks.switchTo2DTopDownPlan();
                }
                case TOPOLOGY_ACTIVATE_WAYPOINT -> {
                    captureScreenshot("topology-2d-blueprint");
                    topologyChecks.activateWorldWaypoint();
                }
                case TOPOLOGY_CAPTURE_WAYPOINT_AND_CLEANUP -> {
                    captureScreenshot("topology-waypoint-in-world");
                    topologyChecks.cleanup();
                    checks += topologyChecks.getCheckCount();
                }
                case TOUCH_CREATE_FIXTURE_AND_OPEN_BEACON -> touchChecks.createFixtureAndOpenBeacon();
                case TOUCH_CAPTURE_BEACON_AND_OPEN_MONITOR -> {
                    captureScreenshot("redstone-beacon-gui");
                    touchChecks.verifyBeaconAndOpenMonitorPreset();
                }
                case TOUCH_OPEN_MONITOR_PREVIEW -> touchChecks.openMonitorCommandActionsTab();
                case TOUCH_OPEN_ACTIONS_TAB -> {
                    captureScreenshot("monitor-touch-preview");
                    touchChecks.switchToActionsSourceTab();
                }
                case TOUCH_CLOSE_FOR_WORLD_VIEW -> {
                    captureScreenshot("monitor-touch-actions-tab");
                    touchChecks.closeForWorldView();
                }
                case TOUCH_CAPTURE_WORLD_AND_CLEANUP -> {
                    captureScreenshot("monitor-touch-in-world");
                    touchChecks.cleanup();
                    checks += touchChecks.getCheckCount();
                }
                case DECONSTRUCTOR_CREATE_AND_OPEN -> deconstructorChecks.createFixtureAndOpenDeconstructor();
                case DECONSTRUCTOR_CAPTURE_GUI_AND_CLOSE -> {
                    captureScreenshot("quantum-deconstructor-gui");
                    deconstructorChecks.verifyGuiAndTogglePause();
                }
                case DECONSTRUCTOR_CAPTURE_WORLD_AND_CLEANUP -> {
                    captureScreenshot("quantum-deconstructor-world");
                    deconstructorChecks.cleanup();
                    checks += deconstructorChecks.getCheckCount();
                }
                case SPAWN_CONTROL_CREATE_AND_OPEN_SUPPRESSOR -> spawnControlChecks.createFixtureAndOpenSuppressor();
                case SPAWN_CONTROL_CAPTURE_SUPPRESSOR_AND_OPEN_MODULATOR -> {
                    captureScreenshot("spawn-suppressor-gui");
                    spawnControlChecks.verifySuppressorAndOpenModulator();
                }
                case SPAWN_CONTROL_CAPTURE_MODULATOR_AND_CLEANUP -> {
                    captureScreenshot("spawner-modulator-gui");
                    spawnControlChecks.verifyModulatorAndCleanup();
                    checks += spawnControlChecks.getCheckCount();
                }
                case QUANTUM_CAPSULE_OPEN_PREVIEW -> capsuleChecks.openPreviewScreen();
                case QUANTUM_CAPSULE_CAPTURE_AND_CLEANUP -> {
                    captureScreenshot("quantum-capsule-3d-preview");
                    capsuleChecks.verifyPreviewAndCleanup();
                    checks += capsuleChecks.getCheckCount();
                }
                case POTION_DIFFUSER_CREATE_AND_OPEN -> potionChecks.createFixtureAndOpen();
                case POTION_DIFFUSER_CAPTURE_AND_CLEANUP -> {
                    captureScreenshot("potion-diffuser-gui");
                    potionChecks.verifyAndCleanup();
                    checks += potionChecks.getCheckCount();
                }
                case AUTOMATION_CREATE_AND_OPEN_ACCEL -> automationChecks.createFixtureAndOpenAccelerator();
                case AUTOMATION_CAPTURE_ACCEL_AND_OPEN_BREAKER -> {
                    captureScreenshot("tick-accelerator-gui");
                    automationChecks.verifyAcceleratorAndOpenBreaker();
                }
                case AUTOMATION_CAPTURE_BREAKER_AND_CLEANUP -> {
                    captureScreenshot("block-breaker-gui");
                    automationChecks.verifyBreakerAndCleanup();
                    checks += automationChecks.getCheckCount();
                }
                case QUARRY_CREATE_AND_OPEN -> quarryChecks.createFixtureAndOpen();
                case QUARRY_CAPTURE_AND_CLEANUP -> {
                    captureScreenshot("spatial-quarry-gui");
                    quarryChecks.verifyAndCleanup();
                    checks += quarryChecks.getCheckCount();
                }
                case OPEN_PONDER_CATALOG -> {
                    check(
                            PonderRegistry.totalUniqueSceneCount() >= 20,
                            "ponder registry loads all complex block storyboards");
                    for (var group : PonderRegistry.catalogGroups()) {
                        for (var item : group.items()) {
                            for (var scene : PonderRegistry.scenesFor(item)) {
                                var tl = scene.timeline();
                                var frame = tl.evaluate(tl.totalTicks() * 0.5);
                                check(!frame.blocks().isEmpty(), "ponder scene has visible blocks: " + scene.id());
                            }
                        }
                    }
                    PonderScreen.openCatalog(null);
                    check(minecraft.gui.screen() instanceof PonderIndexScreen, "ponder catalog opens cleanly");
                }
                case CAPTURE_PONDER_CATALOG_AND_OPEN_CONTROLLER_PONDER -> {
                    captureScreenshot("ponder-catalog");
                    PonderScreen.openFor(ModBlocks.CONTROLLER.get().asItem(), null);
                    check(minecraft.gui.screen() instanceof PonderScreen, "controller ponder opens cleanly");
                    setField(minecraft.gui.screen(), "playTime", 105.0);
                    setField(minecraft.gui.screen(), "paused", true);
                }
                case CAPTURE_CONTROLLER_PONDER_AND_OPEN_CRAFTER_PONDER -> {
                    captureScreenshot("ponder-controller");
                    PonderScreen.openFor(ModBlocks.CRAFTER.get().asItem(), null);
                    check(minecraft.gui.screen() instanceof PonderScreen, "crafter ponder opens cleanly");
                    setField(minecraft.gui.screen(), "sceneIndex", 1);
                    setField(minecraft.gui.screen(), "playTime", 112.0);
                    setField(minecraft.gui.screen(), "paused", true);
                }
                case CAPTURE_CRAFTER_PONDER_AND_FINISH -> {
                    captureScreenshot("ponder-autocraft");
                    finish(minecraft, null);
                }
                default -> throw new AssertionError("Unexpected smoke step");
            }
        } catch (Throwable failure) {
            finish(minecraft, failure);
        }
    }

    private void openPatternEncoder(boolean processing) {
        var minecraft = Minecraft.getInstance();
        var blockEntity =
                new PatternTerminalBlockEntity(BlockPos.ZERO, ModBlocks.PATTERN_TERMINAL.get().defaultBlockState());
        blockEntity.setLevel(minecraft.level);
        blockEntity.setProcessingMode(processing);
        var menu = new PatternTerminalMenu(ENCODER_MENU_ID, minecraft.player.getInventory(), blockEntity);
        minecraft.gui.setScreen(
                new PatternTerminalScreen(
                        menu, minecraft.player.getInventory(), Component.literal("Стол кодирования")));
    }

    private ItemStack createSamplePattern() {
        ItemStack patternStack = new ItemStack(ModItems.CRAFTING_PATTERN.get());
        patternStack.set(
                ModDataComponents.PATTERN_DATA.get(),
                new PatternData(List.of(new ItemStack(Items.OAK_LOG)), new ItemStack(Items.OAK_PLANKS, 4), false));
        return patternStack;
    }

    private void openPatternStorage(int count) {
        var minecraft = Minecraft.getInstance();
        var blockEntity =
                new PatternStorageBlockEntity(BlockPos.ZERO, ModBlocks.PATTERN_STORAGE.get().defaultBlockState());
        blockEntity.setLevel(minecraft.level);
        for (int i = 0; i < count; i++) {
            blockEntity.getInventory().setStackInSlot(i, createSamplePattern());
        }
        var menu = new PatternStorageMenu(PATTERN_STORAGE_MENU_ID, minecraft.player.getInventory(), blockEntity);
        minecraft.gui.setScreen(
                new PatternStorageScreen(
                        menu, minecraft.player.getInventory(), Component.literal("Хранилище шаблонов")));
    }

    private void openCrafter(boolean external) {
        var minecraft = Minecraft.getInstance();
        var blockEntity = new CrafterBlockEntity(BlockPos.ZERO, ModBlocks.CRAFTER.get().defaultBlockState());
        blockEntity.setLevel(minecraft.level);
        blockEntity.getPatternInventory().setStackInSlot(0, createSamplePattern());
        var referencedPatterns = new ArrayList<CrafterBlockEntity.ReferencedPatternRecord>();
        for (int i = 0; i < 28; i++) {
            ItemStack card = createSamplePattern();
            if (i == 27) {
                card.set(
                        ModDataComponents.PATTERN_DATA.get(),
                        new PatternData(List.of(new ItemStack(Items.IRON_BLOCK)), new ItemStack(Items.IRON_INGOT, 9)));
            }
            referencedPatterns.add(new CrafterBlockEntity.ReferencedPatternRecord(BlockPos.ZERO, card));
        }
        var data = new SimpleContainerData(CrafterMenu.DATA_COUNT);
        data.set(5, external ? 27 : 9);
        if (external) {
            data.set(6, CrafterEnergyMode.WHILE_WORKING.id());
            data.set(7, 2);
        }
        var menu =
                new CrafterMenu(
                        CRAFTER_MENU_ID, minecraft.player.getInventory(), blockEntity, data, referencedPatterns);
        if (external) {
            menu.setPatternTab(1);
        }
        minecraft.gui.setScreen(
                new CrafterScreen(menu, minecraft.player.getInventory(), Component.literal("Поставщик шаблонов")));
        if (!external) {
            check(
                    menu.getActivePatternSlots() == 9 && !menu.slots.get(9).mayPlace(createSamplePattern()),
                    "client receives nine active slots and rejects locked insertion");
            check(
                    !menu.isEnergyTransferUnlocked() && menu.getEnergyMode() == CrafterEnergyMode.OFF,
                    "client receives locked energy supply state when upgrade level is 0");
        } else {
            check(
                    menu.isEnergyTransferUnlocked()
                            && menu.getEnergyTransferUpgradeLevel() == 2
                            && menu.getEnergyMode() == CrafterEnergyMode.WHILE_WORKING,
                    "client receives unlocked energy supply mode and upgrade level");
        }
    }

    private void clickController(int x, int y) {
        var screen = (AbstractContainerScreen<?>) Minecraft.getInstance().gui.screen();
        double sx = screen.getLeftPos() + x;
        double sy = screen.getTopPos() + y;
        var event = new MouseButtonEvent(sx, sy, new MouseButtonInfo(0, 0));
        screen.mouseClicked(event, false);
        screen.mouseReleased(event);
    }

    private void dragControllerTree(int fromX, int fromY, int toX, int toY) {
        var screen = (AbstractContainerScreen<?>) Minecraft.getInstance().gui.screen();
        double left = screen.getLeftPos();
        double top = screen.getTopPos();
        screen.mouseClicked(new MouseButtonEvent(left + fromX, top + fromY, new MouseButtonInfo(0, 0)), false);
        screen.mouseDragged(
                new MouseButtonEvent(left + toX, top + toY, new MouseButtonInfo(0, 0)), toX - fromX, toY - fromY);
        screen.mouseReleased(new MouseButtonEvent(left + toX, top + toY, new MouseButtonInfo(0, 0)));
    }

    private void zoomControllerTree(int steps) {
        var screen = (AbstractContainerScreen<?>) Minecraft.getInstance().gui.screen();
        boolean inspectorOpen = readField(screen, "selected") != null || readField(screen, "selectedHub") != null;
        int viewW = ControllerLayout.treeWidth(screen.getImageWidth(), inspectorOpen);
        int viewH = ControllerLayout.treeHeight(screen.getImageHeight());
        double sx = screen.getLeftPos() + ControllerLayout.TREE_X + viewW / 2.0;
        double sy = screen.getTopPos() + ControllerLayout.TREE_Y + viewH / 2.0;
        int count = Math.abs(steps);
        double dir = steps >= 0 ? 1.0 : -1.0;
        for (int i = 0; i < count; i++) {
            screen.mouseScrolled(sx, sy, 0, dir);
        }
    }

    private void clickControllerWorldPoint(int worldX, int worldY) {
        var screen = (AbstractContainerScreen<?>) Minecraft.getInstance().gui.screen();
        double panX = (double) readField(screen, "panX");
        double panY = (double) readField(screen, "panY");
        float zoom = (float) readField(screen, "zoom");
        boolean inspectorOpen = readField(screen, "selected") != null || readField(screen, "selectedHub") != null;
        int viewW = ControllerLayout.treeWidth(screen.getImageWidth(), inspectorOpen);
        int viewH = ControllerLayout.treeHeight(screen.getImageHeight());
        double left = screen.getLeftPos();
        double top = screen.getTopPos();
        double sx = UpgradeTreeLayout.worldToScreenX(worldX, panX, zoom, (int) left + ControllerLayout.TREE_X, viewW);
        double sy = UpgradeTreeLayout.worldToScreenY(worldY, panY, zoom, (int) top + ControllerLayout.TREE_Y, viewH);
        if (sx < left + ControllerLayout.TREE_X + 10
                || sx > left + ControllerLayout.TREE_X + viewW - 10
                || sy < top + ControllerLayout.TREE_Y + 10
                || sy > top + ControllerLayout.TREE_Y + viewH - 10) {
            setField(screen, "panX", (double) worldX);
            setField(screen, "panY", (double) worldY);
            sx = left + ControllerLayout.TREE_X + viewW / 2.0;
            sy = top + ControllerLayout.TREE_Y + viewH / 2.0;
        }
        var event = new MouseButtonEvent(sx, sy, new MouseButtonInfo(0, 0));
        screen.mouseClicked(event, false);
        screen.mouseReleased(event);
    }

    private void clickControllerTreeNode(DevelopmentAttribute attribute) {
        var node = UpgradeTreeLayout.nodeOf(attribute);
        clickControllerWorldPoint(node.x(), node.y());
    }

    private void clickControllerHubNode(UpgradeDeviceHub hub) {
        var hubNode = UpgradeTreeLayout.hubOf(hub);
        clickControllerWorldPoint(hubNode.x(), hubNode.y());
    }

    private void openController() {
        var minecraft = Minecraft.getInstance();
        var inventory = minecraft.player.getInventory();
        var menu = new ControllerMenu(CONTROLLER_MENU_ID, inventory, (ControllerBlockEntity) null);
        List<Integer> hubCounts = new ArrayList<>(Collections.nCopies(UpgradeDeviceHub.COUNT, 0));
        hubCounts.set(UpgradeDeviceHub.CONTROLLER.ordinal(), 1);
        hubCounts.set(UpgradeDeviceHub.ENERGY_CELL.ordinal(), 2);
        hubCounts.set(UpgradeDeviceHub.STORAGE_DRAWER.ordinal(), 6);
        hubCounts.set(UpgradeDeviceHub.BULK_STORAGE.ordinal(), 2);
        hubCounts.set(UpgradeDeviceHub.FLUID_DRAWER.ordinal(), 3);
        hubCounts.set(UpgradeDeviceHub.XP_OBELISK.ordinal(), 1);
        hubCounts.set(UpgradeDeviceHub.CRAFTER.ordinal(), 4);
        hubCounts.set(UpgradeDeviceHub.WIRELESS_RELAY.ordinal(), 2);
        hubCounts.set(UpgradeDeviceHub.INTERFACE.ordinal(), 2);
        hubCounts.set(UpgradeDeviceHub.IMPORT_BUS.ordinal(), 3);
        hubCounts.set(UpgradeDeviceHub.EXPORT_BUS.ordinal(), 2);
        hubCounts.set(UpgradeDeviceHub.STORAGE_BUS.ordinal(), 1);
        hubCounts.set(UpgradeDeviceHub.BUSES.ordinal(), 6);

        List<DevelopmentView> branches = new ArrayList<>();
        for (var branch : DevelopmentAttribute.values()) {
            int max = DevelopmentConfig.maxLevel(branch);
            int level =
                    switch (branch) {
                        case ENERGY_CAPACITY -> 2;
                        case DRAWER_CAPACITY, IMPORT_SPEED -> max;
                        case FLUID_DRAWER_CAPACITY -> 3;
                        default -> 0;
                    };
            boolean deviceUnlocked = UpgradeDeviceHub.isAttributeUnlocked(branch, hubCounts);
            boolean affordable = deviceUnlocked && branch == DevelopmentAttribute.CRAFTING_SPEED;
            List<DevelopmentView.Cost> costs =
                    level >= max
                            ? List.of()
                            : DevelopmentConfig.cost(branch, level + 1).stream()
                                    .map(
                                            s ->
                                                    new DevelopmentView.Cost(
                                                            s,
                                                            s.getCount(),
                                                            affordable ? s.getCount() : s.is(Items.IRON_BLOCK) ? 3 : 0))
                                    .toList();
            String availability =
                    level >= max
                            ? "Достигнут максимум"
                            : !deviceUnlocked
                                    ? "Сначала подключите к сети: " + UpgradeDeviceHub.requirementHint(branch)
                                    : affordable ? "Ресурсов сети и инвентаря хватает" : "Недостаточно ресурсов";
            branches.add(
                    new DevelopmentView(
                            level,
                            max,
                            DevelopmentConfig.describe(branch, level),
                            level >= max ? "Максимальный уровень" : DevelopmentConfig.describe(branch, level + 1),
                            costs,
                            affordable,
                            availability));
        }
        menu.applySnapshot(
                new ControllerSnapshotPayload(CONTROLLER_MENU_ID, 32489, 50000, 923, 40, 1, branches, hubCounts, ""));
        minecraft.gui.setScreen(new ControllerScreen(menu, inventory, Component.literal("Контроллер")));
    }

    private List<TerminalFilter> sampleFilters() {
        return List.of(
                new TerminalFilter(
                        "18b61543-86bf-4239-b9e5-2e0167fd4ad1",
                        "Стройматериалы",
                        "minecraft:bricks",
                        0,
                        List.of(new TerminalFilter.Rule(TerminalFilter.RuleType.TAG, "minecraft:logs", false))));
    }

    private void openGrid() {
        var minecraft = Minecraft.getInstance();
        var inventory = minecraft.player.getInventory();
        var menu = new GridMenu(GRID_MENU_ID, inventory, (GridBlockEntity) null);
        menu.terminalFilterState().update("smoke/controller", 1, sampleFilters(), "");
        menu.setClientStoredItems(
                List.of(
                        new ItemStack(Items.COBBLESTONE, 22000),
                        new ItemStack(Items.OAK_LOG, FIXTURE_LOG_COUNT),
                        new ItemStack(Items.IRON_INGOT, 64)));
        minecraft.gui.setScreen(new GridScreen(menu, inventory, Component.literal("Терминал")));
        check(menu.terminalFilterState().filters().size() == 1, "initial categories available before first render");
    }

    private void openFilters() {
        var minecraft = Minecraft.getInstance();
        var inventory = minecraft.player.getInventory();
        var menu = new FilterManagerMenu(FILTER_MENU_ID, inventory, (ControllerBlockEntity) null);
        menu.terminalFilterState().update("smoke/controller", 1, sampleFilters(), "");
        minecraft.gui.setScreen(new FilterManagerScreen(menu, inventory, Component.literal("Фильтры сети")));
    }

    private void openAutocraft() {
        var minecraft = Minecraft.getInstance();
        var inventory = minecraft.player.getInventory();
        var menu = new AutocraftTerminalMenu(AUTOCRAFT_MENU_ID, inventory, (AutocraftTerminalBlockEntity) null);
        menu.setClientData(
                List.of(
                        new ActiveCraftRecord(
                                42,
                                new BlockPos(10, 100, 10),
                                new ItemStack(Items.DIAMOND_PICKAXE),
                                1,
                                2,
                                new ItemStack(Items.DIAMOND_PICKAXE),
                                1,
                                2,
                                10,
                                20,
                                false,
                                ActiveCraftRecord.STATUS_ACTIVE),
                        new ActiveCraftRecord(
                                42,
                                new BlockPos(11, 100, 10),
                                new ItemStack(Items.DIAMOND_PICKAXE),
                                1,
                                2,
                                new ItemStack(Items.STICK),
                                2,
                                4,
                                5,
                                20,
                                true,
                                ActiveCraftRecord.STATUS_PROCESSING_MACHINE),
                        new ActiveCraftRecord(
                                42,
                                new BlockPos(12, 100, 10),
                                new ItemStack(Items.DIAMOND_PICKAXE),
                                1,
                                2,
                                new ItemStack(Items.OAK_PLANKS),
                                0,
                                4,
                                20,
                                20,
                                true,
                                ActiveCraftRecord.STATUS_WAITING_RESOURCES)),
                List.of(
                        new CraftResourceRecord(42, new ItemStack(Items.DIAMOND), 6),
                        new CraftResourceRecord(42, new ItemStack(Items.OAK_LOG), 2)));
        var screen = new AutocraftTerminalScreen(menu, inventory, Component.literal("Монитор автокрафта"));
        minecraft.gui.setScreen(screen);
        // Switch into the interactive dependency tree view and test HUD pinning overlay
        screen.mouseClicked(
                new MouseButtonEvent(screen.getLeftPos() + 260, screen.getTopPos() + 24, new MouseButtonInfo(0, 0)),
                false);
        check((boolean) readField(screen, "treeView"), "clicking Дер. switches Autocraft Monitor to Tree view");
        AutocraftHudOverlay.receive(
                new SyncPinnedCraftsPayload(
                        List.of(
                                new SyncPinnedCraftsPayload.PinnedCraftEntry(
                                        42,
                                        new ItemStack(Items.DIAMOND_PICKAXE),
                                        2,
                                        1,
                                        ActiveCraftRecord.STATUS_ACTIVE,
                                        3,
                                        false))));
        check(
                AutocraftHudOverlay.pinnedCount() == 1 && AutocraftHudOverlay.isPinned(42),
                "HUD pin overlay tracks job 42");
        check(
                !FilteredMenu.class.isAssignableFrom(menu.getClass()),
                "autocraft job monitor has no resource filter menu");
    }

    private void createWorldFixtures() {
        var minecraft = Minecraft.getInstance();
        minecraft.gui.setScreen(null);
        var server = minecraft.getSingleplayerServer();
        // World mutations run on the server thread; later steps wait for normal client synchronization.
        server.execute(
                () -> {
                    var level = server.overworld();
                    var drawerPos = WORLD_DRAWER_POS;
                    level.removeBlock(drawerPos, false);
                    level.setBlock(
                            drawerPos,
                            ModBlocks.STORAGE_DRAWER
                                    .get()
                                    .defaultBlockState()
                                    .setValue(StorageDrawerBlock.FACING, Direction.NORTH),
                            Block.UPDATE_ALL);
                    var drawer = (StorageDrawerBlockEntity) level.getBlockEntity(drawerPos);
                    try (var transaction = Transaction.openRoot()) {
                        drawer.getItemHandler()
                                .insert(
                                        0,
                                        ItemResource.of(new ItemStack(Items.OAK_LOG)),
                                        FIXTURE_LOG_COUNT,
                                        transaction);
                        transaction.commit();
                    }
                    var controllerPos = WORLD_CONTROLLER_POS;
                    level.removeBlock(controllerPos, false);
                    level.setBlock(controllerPos, ModBlocks.CONTROLLER.get().defaultBlockState(), Block.UPDATE_ALL);
                    ((ControllerBlockEntity) level.getBlockEntity(controllerPos))
                            .getEnergyStorage()
                            .receiveEnergy(50000, false);
                    for (int x = 32; x < 35; x++) {
                        for (int y = 100; y < 102; y++) {
                            level.setBlock(
                                    new BlockPos(x, y, 0),
                                    MonitorFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(MonitorBlock.FACING, Direction.NORTH),
                                    Block.UPDATE_ALL);
                        }
                    }
                    var panel = (MonitorBlockEntity) level.getBlockEntity(WORLD_MONITOR_POS);
                    panel.serverTick();
                    panel.resolveAnchor()
                            .updateSettings(
                                    new MonitorSettings(
                                            List.of(
                                                    MonitorSettings.widget(
                                                            MonitorSettings.STATUS, MonitorSettings.LABEL),
                                                    MonitorSettings.widget(MonitorSettings.ITEM, MonitorSettings.ICON)
                                                            .withItem("minecraft:oak_log"),
                                                    MonitorSettings.widget(
                                                            MonitorSettings.ENERGY, MonitorSettings.BAR)),
                                            FIXTURE_MONITOR_SCALE_PERCENT),
                                    panel.resolveAnchor().getSettingsRevision());
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.setGameMode(GameType.SPECTATOR);
                    player.connection.teleport(30.5, 98.88, -2.4, 0, 0);
                });
    }

    private void openWirelessTerminal() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(
                () -> {
                    var player = server.getPlayerList().getPlayers().getFirst();
                    var pos = WORLD_CONTROLLER_POS;
                    player.setGameMode(GameType.CREATIVE);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                    var terminal = new ItemStack(ModItems.WIRELESS_TERMINAL.get());
                    terminal.set(
                            ModDataComponents.NETWORK_LINK.get(),
                            new NetworkLinkData(pos, server.overworld().dimension().identifier().toString()));
                    player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, terminal);
                    ((WirelessTerminalItem) terminal.getItem()).openMode(player, terminal, server.overworld(), pos, 0);
                });
    }

    private void selectWirelessTab(int buttonId) {
        var minecraft = Minecraft.getInstance();
        var screen = minecraft.gui.screen();
        var container = (AbstractContainerScreen<?>) screen;
        var tabs =
                screen.children().stream()
                        .filter(DarkButton.class::isInstance)
                        .map(DarkButton.class::cast)
                        .filter(
                                button ->
                                        button.getWidth() == 20
                                                && button.getHeight() == 21
                                                && button.getX() > container.getLeftPos())
                        .toList();
        check(tabs.size() == 6, "wireless menu has six mode buttons");
        int x = tabs.getFirst().getX();
        check(x > container.getLeftPos() + container.getImageWidth(), "mode buttons stay outside the main panel");
        check(
                tabs.stream()
                        .allMatch(
                                button ->
                                        button.getX() == x
                                                && button.getX() + button.getWidth() <= screen.width
                                                && button.getY() >= 0
                                                && button.getY() + button.getHeight() <= screen.height),
                "wireless buttons share a visible right-hand column");
        check(
                tabs.get(4).getY() - tabs.get(3).getY() == 23 && tabs.get(5).getY() - tabs.get(4).getY() == 23,
                "development, quantum and controller buttons form the top group");
        check(tabs.get(5).getY() + 21 < tabs.getFirst().getY(), "settings and resource modes have a visible gap");
        for (int index = 1; index < 3; index++) {
            check(
                    tabs.get(index).getY() - tabs.get(index - 1).getY() == 23,
                    "resource, pattern and job modes form the bottom group");
        }
        for (var button : tabs) {
            check(
                    !containerOutside(container, button.getX() + 10, button.getY() + 10),
                    "releasing a carried stack over any mode button must not drop it outside the menu");
        }
        if (screen instanceof GridScreen grid && grid.getMenu().canCraft()) {
            var slots = grid.getMenu().slots;
            int resourceBottom = 35 + (int) readField(grid, "visibleRows") * 18;
            int inventoryTop = slots.getFirst().y;
            for (int slotIndex = GridMenu.RESULT_SLOT; slotIndex < GridMenu.CRAFT_END; slotIndex++) {
                var slot = slots.get(slotIndex);
                check(
                        slot.y > resourceBottom && slot.y + 16 < inventoryTop,
                        "crafting slots sit between the resource list and player inventory");
                check(
                        slot.x >= 0 && slot.x + 16 < container.getImageWidth(),
                        "crafting slots stay inside the main resource panel");
            }
        }
        var tab = tabs.get(buttonId - WIRELESS_GRID_TAB_BUTTON);
        check(tab.active, "the requested unlocked tab is clickable");
        screen.mouseClicked(new MouseButtonEvent(tab.getX() + 10, tab.getY() + 10, new MouseButtonInfo(0, 0)), false);
    }

    private static boolean containerOutside(AbstractContainerScreen<?> screen, double x, double y) {
        try {
            var method =
                    screen.getClass()
                            .getDeclaredMethod("hasClickedOutside", double.class, double.class, int.class, int.class);
            method.setAccessible(true);
            return (boolean) method.invoke(screen, x, y, screen.getLeftPos(), screen.getTopPos());
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private void openFirstMonitorRow() {
        monitor.mouseClicked(
                new MouseButtonEvent(
                        (monitor.width - 352) / 2d + 20, (monitor.height - 238) / 2d + 82, new MouseButtonInfo(0, 0)),
                false);
    }

    private void pressMonitorEscape() {
        monitor.keyPressed(new KeyEvent(ESCAPE_KEY, 0, 0));
    }

    private String monitorPage() {
        return readField(monitor, "page").toString();
    }

    private static Object readField(Object object, String name) {
        try {
            var reflectedField = object.getClass().getDeclaredField(name);
            reflectedField.setAccessible(true);
            return reflectedField.get(object);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void setField(Object object, String name, Object value) {
        try {
            var reflectedField = object.getClass().getDeclaredField(name);
            reflectedField.setAccessible(true);
            reflectedField.set(object, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static int filteredGridEntryCount(GridScreen screen) {
        try {
            var reflectedMethod = GridScreen.class.getDeclaredMethod("getFilteredEntries");
            reflectedMethod.setAccessible(true);
            return ((List<?>) reflectedMethod.invoke(screen)).size();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private void pressMonitorButton(String label) {
        pressMonitorButtonMatching(label, false);
    }

    private void pressMonitorButtonStartingWith(String label) {
        pressMonitorButtonMatching(label, true);
    }

    private void pressMonitorButtonMatching(String label, boolean prefix) {
        pressButtonOn(monitor, label, prefix);
    }

    private void pressScreenButton(String label) {
        pressButtonOn(Minecraft.getInstance().gui.screen(), label, false);
    }

    private void pressButtonOn(Screen screen, String label, boolean prefix) {
        var button =
                screen.children().stream()
                        .filter(DarkButton.class::isInstance)
                        .map(DarkButton.class::cast)
                        .filter(
                                b ->
                                        prefix
                                                ? b.getMessage().getString().startsWith(label)
                                                : b.getMessage().getString().equals(label))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("Missing button: " + label));
        check(button.active, "button enabled: " + label);
        button.mouseClicked(
                new MouseButtonEvent(button.getX() + 2, button.getY() + 2, new MouseButtonInfo(0, 0)), false);
    }

    private void captureScreenshot(String name) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.gui.screen() != null) {
            for (var child : minecraft.gui.screen().children()) {
                if (child instanceof DarkButton button) {
                    check(
                            minecraft.font.width(button.getMessage()) <= button.getWidth() - 6,
                            "button text fits: " + button.getMessage().getString());
                    check(
                            button.getX() >= 0
                                    && button.getY() >= 0
                                    && button.getRight() <= minecraft.gui.screen().width
                                    && button.getBottom() <= minecraft.gui.screen().height,
                            "button inside screen");
                }
            }
        }
        Screenshot.grab(
                minecraft.gameDirectory, name + ".png", minecraft.gameRenderer.mainRenderTarget(), 1, ignored -> {});
    }

    private void check(boolean ok, String what) {
        checks++;
        if (!ok) {
            throw new AssertionError(what);
        }
        results.add("PASS " + what);
    }

    private void finish(Minecraft minecraft, Throwable failure) {
        finished = true;
        try {
            if (failure != null) {
                var stackTrace = new java.io.StringWriter();
                failure.printStackTrace(new java.io.PrintWriter(stackTrace));
                results.add(stackTrace.toString());
            }
            Files.writeString(
                    minecraft.gameDirectory.toPath().resolve("client-result.txt"),
                    (failure == null ? "PASS: " : "FAIL: ") + checks + " client checks\n" + String.join("\n", results));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        minecraft.stop();
    }
}
