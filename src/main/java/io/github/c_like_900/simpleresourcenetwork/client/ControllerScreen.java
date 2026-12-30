package io.github.c_like_900.simpleresourcenetwork.client;

import static io.github.c_like_900.simpleresourcenetwork.menu.ControllerLayout.*;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.client.gui.WirelessTerminalTabs;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerLayout;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.UpgradeTreeLayout;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ControllerSnapshotPayload;
import io.github.c_like_900.simpleresourcenetwork.ponder.PonderRegistry;
import io.github.c_like_900.simpleresourcenetwork.ponder.PonderScreen;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentView;
import io.github.c_like_900.simpleresourcenetwork.progression.UpgradeDeviceHub;
import io.github.c_like_900.simpleresourcenetwork.telemetry.client.NetworkTelemetryScreen;
import io.github.c_like_900.simpleresourcenetwork.topology.client.NetworkTopologyScreen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Responsive unified radial upgrade tree screen inspired by classic single-map Minecraft achievement trees. Device-type
 * hub nodes radiate out from the central Controller Core showing live connected block counts, and upgrades branch out
 * from their corresponding device hubs along arbitrary-angle straight conduits.
 */
public class ControllerScreen extends AbstractContainerScreen<ControllerMenu> {
    private static final int SCREEN_SHADE_TOP = 0xC0101010;
    private static final int SCREEN_SHADE_BOTTOM = 0xD0101010;
    private static final int WINDOW_BACKGROUND = 0xFF23262E;
    private static final int WINDOW_BORDER = 0xFF535B67;
    private static final int HEADER_BACKGROUND = 0xFF171B22;
    private static final int ENERGY_BAR_BACKGROUND = 0xFF12151B;
    private static final int ENERGY_BAR_FILL = 0xFFD4AE64;
    private static final int TREE_BORDER = 0xFF444F5E;
    private static final int DETAIL_BACKGROUND = 0xFF191E26;
    private static final int DETAIL_BORDER = 0xFF475364;
    private static final int EFFECT_DIVIDER_COLOR = 0xFF384451;
    private static final int COST_ROW_BACKGROUND = 0xFF242C37;
    private static final int HUB_ROW_HOVER_BACKGROUND = 0xFF2E3847;
    private static final int AVAILABLE_COST_MARKER = 0xFF75CAA4;
    private static final int MISSING_COST_MARKER = 0xFFD67A78;
    private static final int HEADING_COLOR = 0xFFE9C880;
    private static final int LOADING_TEXT_COLOR = 0xFFADB8C5;
    private static final int NETWORK_ACTIVE_COLOR = 0xFF8DD9AF;
    private static final int NETWORK_ERROR_COLOR = 0xFFEB9996;
    private static final int ENERGY_TEXT_COLOR = 0xFFDCE4EC;
    private static final int SERVER_MESSAGE_COLOR = 0xFFE6C581;
    private static final int NETWORK_DETAILS_COLOR = 0xFF98A7B7;
    private static final int EFFECT_CAPTION_COLOR = 0xFF91A3B5;
    private static final int CURRENT_EFFECT_COLOR = 0xFFCCD9E5;
    private static final int NEXT_EFFECT_COLOR = 0xFF91DFBF;
    private static final int COST_HEADING_COLOR = 0xFF96A9BA;
    private static final int COST_NAME_COLOR = 0xFFE0E6ED;
    private static final int MISSING_COST_TEXT = 0xFFED9290;
    private static final int LOCKED_BANNER_TEXT = 0xFFF2A479;
    private static final int PAYMENT_HINT_COLOR = 0xFF8FA0B2;

    // Achievement frame, hub medallion & conduit colors
    private static final int CONDUIT_OUTLINE = 0xFF0A0D12;
    private static final int CONDUIT_LOCKED = 0xFF3A4454;
    private static final int CONDUIT_MAXED = 0xFFF0C44A;
    private static final int FRAME_LOCKED_BG = 0xFF202631;
    private static final int FRAME_DEVICE_LOCKED_BG = 0xFF161A22;
    private static final int FRAME_LOCKED_BORDER = 0xFF5A6678;
    private static final int FRAME_DEVICE_LOCKED_BORDER = 0xFF444B58;
    private static final int FRAME_PROGRESS_BG = 0xFF1A2A36;
    private static final int FRAME_MAXED_BG = 0xFF3B2D12;
    private static final int FRAME_MAXED_BORDER = 0xFFF2C84B;
    private static final int FRAME_MAXED_HIGHLIGHT = 0xFFFFF0A0;
    private static final int HUB_CONNECTED_BG = 0xFF1A2531;
    private static final int HUB_DISCONNECTED_BG = 0xFF171B23;
    private static final int HUB_DISCONNECTED_BORDER = 0xFF525B69;
    private static final int HUB_DISCONNECTED_BADGE = 0xFFD98482;
    private static final int CORE_BG = 0xFF1A2430;
    private static final int CORE_OUTER = 0xFFE8B84B;
    private static final int CORE_INNER = 0xFF5CEBFF;
    private static final int AFFORDABLE_PIP = 0xFF46F090;
    private static final int PADLOCK_BODY = 0xFFD98A54;
    private static final int PADLOCK_SHACKLE = 0xFFB8C4D4;

    private static final List<UpgradeDeviceHub> BUS_SUB_HUBS =
            List.of(UpgradeDeviceHub.IMPORT_BUS, UpgradeDeviceHub.EXPORT_BUS, UpgradeDeviceHub.STORAGE_BUS);

    private static final int SERVER_MESSAGE_DURATION_TICKS = 100;
    private static final int NETWORK_ACTIVE_STATUS = 1;
    private static final int NETWORK_CONFLICT_STATUS = 2;
    private static final int THOUSAND = 1_000;
    private static final int MILLION = 1_000_000;
    private static final double DRAG_THRESHOLD_SQ = 12.0;

    private static final int CONDUIT_CORNER_RADIUS = 7;
    private static final int CORNER_ARC_STEPS = 12;

    private final Map<UpgradeDeviceHub, ItemStack> hubIcons = new EnumMap<>(UpgradeDeviceHub.class);

    private int panelWidth = ControllerLayout.WIDTH;
    private int panelHeight = ControllerLayout.HEIGHT;

    private double panX = UpgradeTreeLayout.INITIAL_PAN_X;
    private double panY = UpgradeTreeLayout.INITIAL_PAN_Y;
    private float zoom = UpgradeTreeLayout.DEFAULT_ZOOM;
    private boolean pointerDownInTree;
    private boolean draggedTree;
    private boolean draggingMinimap;
    private double pressMouseX;
    private double pressMouseY;

    private DevelopmentAttribute selected;
    private UpgradeDeviceHub selectedHub;
    private int costOffset;
    private DevelopmentAttribute costAttribute;
    private int costLevel = -1;
    private List<DevelopmentView.Cost> displayedCosts = List.of();

    private int messageTicksRemaining;
    private String serverMessage = "";
    private DarkButton purchaseButton;
    private DarkButton hubPonderButton;
    private DarkButton closeInspectorButton;

    public ControllerScreen(ControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, ControllerLayout.WIDTH, ControllerLayout.HEIGHT);
    }

    @Override
    public int getImageWidth() {
        return panelWidth;
    }

    @Override
    public int getImageHeight() {
        return panelHeight;
    }

    @Override
    protected void init() {
        super.init();
        panelWidth = ControllerLayout.windowWidth(this.width, menu.isWireless());
        panelHeight = ControllerLayout.windowHeight(this.height);
        leftPos = menu.isWireless() ? WirelessTerminalTabs.centeredLeft(width, panelWidth) : (width - panelWidth) / 2;
        topPos = (height - panelHeight) / 2;
        if (menu.isWireless()) {
            WirelessTerminalTabs.add(
                    button -> addRenderableWidget(button),
                    menu.containerId,
                    leftPos + panelWidth,
                    topPos,
                    panelHeight,
                    5,
                    menu.getTerminalData(),
                    ControllerMenu.WIRELESS_MODE_BUTTON_BASE);
        }
        pointerDownInTree = false;
        draggedTree = false;
        draggingMinimap = false;

        addRenderableWidget(
                DarkButton.builder(Component.literal("?"), ignored -> PonderScreen.openCatalog(this))
                        .bounds(
                                leftPos + telemetryButtonX(panelWidth) - 20,
                                topPos + CENTER_BUTTON_Y,
                                16,
                                CENTER_BUTTON_HEIGHT)
                        .build());

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("Графики"),
                                ignored -> NetworkTelemetryScreen.openFromController(menu.containerId))
                        .bounds(
                                leftPos + telemetryButtonX(panelWidth),
                                topPos + TELEMETRY_BUTTON_Y,
                                TELEMETRY_BUTTON_WIDTH,
                                TELEMETRY_BUTTON_HEIGHT)
                        .build());

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("Схема сети"),
                                ignored -> NetworkTopologyScreen.openFromController(menu.containerId))
                        .bounds(
                                leftPos + mapButtonX(panelWidth),
                                topPos + MAP_BUTTON_Y,
                                MAP_BUTTON_WIDTH,
                                MAP_BUTTON_HEIGHT)
                        .build());

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("Центр"),
                                ignored -> {
                                    panX = UpgradeTreeLayout.INITIAL_PAN_X;
                                    panY = UpgradeTreeLayout.INITIAL_PAN_Y;
                                    zoom = UpgradeTreeLayout.DEFAULT_ZOOM;
                                })
                        .bounds(
                                leftPos + centerButtonX(panelWidth),
                                topPos + CENTER_BUTTON_Y,
                                CENTER_BUTTON_WIDTH,
                                CENTER_BUTTON_HEIGHT)
                        .build());

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("Фильтры сети"),
                                ignored -> sendMenuAction(ControllerMenu.FILTERS_BUTTON))
                        .bounds(
                                leftPos + filterButtonX(panelWidth),
                                topPos + FILTER_BUTTON_Y,
                                FILTER_BUTTON_WIDTH,
                                FILTER_BUTTON_HEIGHT)
                        .build());

        closeInspectorButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("×"),
                                        ignored -> {
                                            selected = null;
                                            selectedHub = null;
                                            updateButtons();
                                        })
                                .bounds(
                                        leftPos + closeButtonX(panelWidth),
                                        topPos + CLOSE_BUTTON_Y,
                                        CLOSE_BUTTON_SIZE,
                                        CLOSE_BUTTON_SIZE)
                                .build());

        purchaseButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        ignored -> {
                                            var attributeView = getAttributeView(selected);
                                            if (attributeView != null) {
                                                sendMenuAction(
                                                        selected.ordinal()
                                                                + ControllerMenu.UPGRADE_STRIDE
                                                                        * attributeView.level());
                                            }
                                        })
                                .bounds(
                                        leftPos + contentX(panelWidth),
                                        topPos + buttonY(panelHeight),
                                        contentWidth(),
                                        BUTTON_HEIGHT)
                                .build());

        hubPonderButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("▶ Размышление"),
                                        ignored -> {
                                            if (selectedHub != null) {
                                                PonderScreen.openFor(hubIcon(selectedHub).getItem(), this);
                                            }
                                        })
                                .bounds(
                                        leftPos + contentX(panelWidth),
                                        topPos + buttonY(panelHeight),
                                        contentWidth(),
                                        BUTTON_HEIGHT)
                                .build());
        updateButtons();
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        boolean outsideMain =
                mouseX < left || mouseY < top || mouseX >= left + panelWidth || mouseY >= top + panelHeight;
        return outsideMain
                && (!menu.isWireless()
                        || !WirelessTerminalTabs.containsColumn(mouseX, mouseY, left + panelWidth, top, panelHeight));
    }

    private ItemStack hubIcon(UpgradeDeviceHub hub) {
        return hubIcons.computeIfAbsent(hub, UpgradeDeviceHub::iconStack);
    }

    private boolean isInspectorOpen() {
        return selected != null || selectedHub != null;
    }

    private int currentTreeWidth() {
        return treeWidth(panelWidth, isInspectorOpen());
    }

    private int currentTreeHeight() {
        return treeHeight(panelHeight);
    }

    private int currentVisibleCostRows() {
        return visibleCostRows(panelHeight);
    }

    private void sendMenuAction(int button) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        }
    }

    private DevelopmentView getAttributeView(DevelopmentAttribute attribute) {
        var snapshot = menu.getSnapshot();
        return attribute == null || snapshot == null ? null : snapshot.attributes().get(attribute.ordinal());
    }

    private boolean isDeviceLocked(
            DevelopmentAttribute attribute, ControllerSnapshotPayload snapshot, DevelopmentView view) {
        return attribute != null
                && snapshot != null
                && view != null
                && view.level() < view.maximum()
                && !view.affordable()
                && !snapshot.isAttributeDeviceUnlocked(attribute);
    }

    private void updateButtons() {
        synchronizeCostViewport();
        if (purchaseButton == null) {
            return;
        }
        boolean attributeOpen = selected != null;
        purchaseButton.visible = attributeOpen;
        if (hubPonderButton != null) {
            boolean showHubPonder =
                    selected == null && selectedHub != null && PonderRegistry.hasScenes(hubIcon(selectedHub).getItem());
            hubPonderButton.visible = showHubPonder;
            hubPonderButton.active = showHubPonder;
        }
        closeInspectorButton.visible = isInspectorOpen();
        var snapshot = menu.getSnapshot();
        var attributeView = getAttributeView(selected);
        purchaseButton.active =
                attributeView != null && attributeView.affordable() && attributeView.level() < attributeView.maximum();
        purchaseButton.setMessage(Component.literal(purchaseButtonLabel(selected, snapshot, attributeView)));
    }

    private void synchronizeCostViewport() {
        // Availability changes continuously; keep the scroll offset unless the selected quote changes.
        var view = getAttributeView(selected);
        var costs = view == null ? List.<DevelopmentView.Cost>of() : view.costs();
        int level = view == null ? -1 : view.level();
        boolean changed = selected != costAttribute || level != costLevel || costs.size() != displayedCosts.size();
        if (!changed) {
            for (int i = 0; i < costs.size(); i++) {
                var cost = costs.get(i);
                var previous = displayedCosts.get(i);
                if (cost.required() != previous.required()
                        || !ItemStack.isSameItemSameComponents(cost.item(), previous.item())) {
                    changed = true;
                    break;
                }
            }
        }
        if (changed) {
            costOffset = 0;
        }
        costAttribute = selected;
        costLevel = level;
        displayedCosts = costs;
        int visibleRows = currentVisibleCostRows();
        costOffset = Math.clamp(costOffset, 0, Math.max(0, costs.size() - visibleRows));
    }

    private String costHeading(DevelopmentView view) {
        int visibleRows = currentVisibleCostRows();
        String heading = "Цена · ур. " + (view.level() + 1);
        if (view.costs().size() > visibleRows) {
            heading +=
                    " ("
                            + (costOffset + 1)
                            + "–"
                            + Math.min(view.costs().size(), costOffset + visibleRows)
                            + "/"
                            + view.costs().size()
                            + ")";
        }
        return heading;
    }

    private String purchaseButtonLabel(
            DevelopmentAttribute attribute, ControllerSnapshotPayload snapshot, DevelopmentView attributeView) {
        if (attributeView == null) {
            return "Получение данных…";
        }
        if (attributeView.level() >= attributeView.maximum()) {
            return "Ветка завершена";
        }
        if (isDeviceLocked(attribute, snapshot, attributeView)) {
            return "Нужен блок в сети";
        }
        if (attributeView.affordable()) {
            return "Улучшить до ур. " + (attributeView.level() + 1);
        }
        return "Не хватает ресурсов";
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateButtons();
        var snapshot = menu.getSnapshot();
        if (snapshot != null && !serverMessage.equals(snapshot.message())) {
            serverMessage = snapshot.message();
            messageTicksRemaining = serverMessage.isEmpty() ? 0 : SERVER_MESSAGE_DURATION_TICKS;
        } else if (messageTicksRemaining > 0) {
            messageTicksRemaining--;
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawWindowBackground(graphics);
        var snapshot = menu.getSnapshot();
        drawEnergyBar(graphics, snapshot);
        drawTreeViewport(graphics, snapshot, mouseX, mouseY);
        if (isInspectorOpen()) {
            drawInspectorBackdrop(graphics, snapshot, mouseX, mouseY);
        }
    }

    private void drawWindowBackground(GuiGraphicsExtractor graphics) {
        graphics.fillGradient(0, 0, width, height, SCREEN_SHADE_TOP, SCREEN_SHADE_BOTTOM);
        fillPanel(graphics, 0, 0, panelWidth, panelHeight, WINDOW_BACKGROUND);
        drawOutline(graphics, 0, 0, panelWidth, panelHeight, WINDOW_BORDER);
        fillPanel(
                graphics, HEADER_INSET, HEADER_INSET, panelWidth - 2 * HEADER_INSET, HEADER_HEIGHT, HEADER_BACKGROUND);
    }

    private void drawEnergyBar(GuiGraphicsExtractor graphics, ControllerSnapshotPayload snapshot) {
        int barWidth = panelWidth - 2 * OUTER_PADDING;
        fillPanel(graphics, OUTER_PADDING, ENERGY_BAR_Y, barWidth, ENERGY_BAR_HEIGHT, ENERGY_BAR_BACKGROUND);
        if (snapshot != null && snapshot.capacity() > 0) {
            int filled = (int) Math.clamp((long) snapshot.energy() * barWidth / snapshot.capacity(), 0, barWidth);
            fillPanel(graphics, OUTER_PADDING, ENERGY_BAR_Y, filled, ENERGY_BAR_HEIGHT, ENERGY_BAR_FILL);
        }
    }

    private void drawTreeViewport(
            GuiGraphicsExtractor graphics, ControllerSnapshotPayload snapshot, int mouseX, int mouseY) {
        int viewW = currentTreeWidth();
        int viewH = currentTreeHeight();
        int viewLeft = leftPos + TREE_X;
        int viewTop = topPos + TREE_Y;
        int viewRight = viewLeft + viewW;
        int viewBottom = viewTop + viewH;

        graphics.enableScissor(viewLeft, viewTop, viewRight, viewBottom);
        try {
            drawScrollingTreeBackground(graphics, viewLeft, viewTop, viewW, viewH);
            if (snapshot != null) {
                double hoverWorldX = UpgradeTreeLayout.screenToWorldX(mouseX, panX, zoom, viewLeft, viewW);
                double hoverWorldY = UpgradeTreeLayout.screenToWorldY(mouseY, panY, zoom, viewTop, viewH);
                boolean mouseInTree =
                        mouseX >= viewLeft
                                && mouseX < viewRight
                                && mouseY >= viewTop
                                && mouseY < viewBottom
                                && !isInsideMinimap(mouseX - leftPos, mouseY - topPos)
                                && !isInsideZoomControls(mouseX - leftPos, mouseY - topPos, viewW);
                UpgradeTreeLayout.Node hoveredNode =
                        mouseInTree ? UpgradeTreeLayout.nodeAtWorld(hoverWorldX, hoverWorldY) : null;
                UpgradeTreeLayout.HubNode hoveredHub =
                        mouseInTree && hoveredNode == null
                                ? UpgradeTreeLayout.hubAtWorld(hoverWorldX, hoverWorldY)
                                : null;

                graphics.pose().pushMatrix();
                graphics.pose().translate((float) (viewLeft + viewW / 2.0), (float) (viewTop + viewH / 2.0));
                graphics.pose().scale(zoom, zoom);
                graphics.pose().translate((float) -panX, (float) -panY);

                drawTreeConnections(graphics, snapshot);
                for (UpgradeTreeLayout.HubNode hubNode : UpgradeTreeLayout.hubNodes()) {
                    if (hubNode.hub() == UpgradeDeviceHub.CONTROLLER) {
                        drawCoreNode(graphics, hubNode == hoveredHub);
                    } else {
                        drawHubNode(graphics, hubNode, snapshot, hubNode == hoveredHub);
                    }
                }
                for (UpgradeTreeLayout.Node node : UpgradeTreeLayout.nodes()) {
                    drawUpgradeNode(graphics, node, snapshot, getAttributeView(node.attribute()), node == hoveredNode);
                }
                graphics.pose().popMatrix();

                drawMinimap(graphics, snapshot, viewLeft, viewTop, viewW, viewH);
                drawZoomControls(graphics, viewLeft, viewTop, viewW, mouseX, mouseY);
                if (!isInspectorOpen()) {
                    String hint = "Тяни ЛКМ · Колёсико: масштаб · Клик по блоку или улучшению";
                    int hintW = font.width(hint);
                    if (hintW + 16 < viewW - MINIMAP_WIDTH - 20) {
                        graphics.fill(
                                viewRight - hintW - 8, viewBottom - 13, viewRight - 3, viewBottom - 3, 0xAA10141B);
                        graphics.text(font, hint, viewRight - hintW - 5, viewBottom - 12, 0xFF8C9CAE, false);
                    }
                }
            }
            // Subtle inner viewport shadow frame for classic achievement-window depth
            graphics.fill(viewLeft, viewTop, viewRight, viewTop + 2, 0x66000000);
            graphics.fill(viewLeft, viewBottom - 2, viewRight, viewBottom, 0x55000000);
            graphics.fill(viewLeft, viewTop, viewLeft + 2, viewBottom, 0x55000000);
            graphics.fill(viewRight - 2, viewTop, viewRight, viewBottom, 0x55000000);
        } finally {
            graphics.disableScissor();
        }
        drawOutline(graphics, TREE_X, TREE_Y, viewW, viewH, TREE_BORDER);
    }

    private void drawScrollingTreeBackground(
            GuiGraphicsExtractor graphics, int viewLeft, int viewTop, int viewW, int viewH) {
        int tile = Math.max(16, Math.round(32 * zoom));
        int offsetX = Math.floorMod((int) Math.round(-panX * zoom), tile);
        int offsetY = Math.floorMod((int) Math.round(-panY * zoom), tile);
        int startX = viewLeft + offsetX - tile;
        int startY = viewTop + offsetY - tile;
        for (int ty = startY; ty < viewTop + viewH + tile; ty += tile) {
            for (int tx = startX; tx < viewLeft + viewW + tile; tx += tile) {
                graphics.blit(
                        RenderPipelines.GUI_TEXTURED,
                        UpgradeTreeLayout.TREE_BACKGROUND,
                        tx,
                        ty,
                        0.0f,
                        0.0f,
                        tile,
                        tile,
                        tile,
                        tile);
            }
        }
    }

    private void drawTreeConnections(GuiGraphicsExtractor graphics, ControllerSnapshotPayload snapshot) {
        // Pass 1: dark outer casings + arrow outlines for every rounded orthogonal conduit
        for (UpgradeTreeLayout.HubNode hub : UpgradeTreeLayout.hubNodes()) {
            if (hub.path().size() < 2) {
                continue;
            }
            drawRoundedOrthogonalPath(graphics, hub.path(), 5, CONDUIT_OUTLINE);
            drawEntryArrow(graphics, hub.path(), UpgradeTreeLayout.HUB_SIZE / 2, true, CONDUIT_OUTLINE);
        }
        for (UpgradeTreeLayout.Node node : UpgradeTreeLayout.nodes()) {
            if (node.path().size() < 2) {
                continue;
            }
            drawRoundedOrthogonalPath(graphics, node.path(), 5, CONDUIT_OUTLINE);
            drawEntryArrow(graphics, node.path(), UpgradeTreeLayout.NODE_SIZE / 2, true, CONDUIT_OUTLINE);
        }

        // Pass 2: colored inner conduits ordered locked (0) -> active (1) -> maxed (2)
        for (int tier = 0; tier < 3; tier++) {
            for (UpgradeTreeLayout.HubNode hub : UpgradeTreeLayout.hubNodes()) {
                if (hub.path().size() < 2) {
                    continue;
                }
                int hubTier = hubConduitTier(hub.hub(), snapshot);
                if (hubTier != tier) {
                    continue;
                }
                int innerColor = tier == 2 ? CONDUIT_MAXED : tier == 1 ? hub.accentColor() : CONDUIT_LOCKED;
                drawRoundedOrthogonalPath(graphics, hub.path(), 3, innerColor);
                drawEntryArrow(graphics, hub.path(), UpgradeTreeLayout.HUB_SIZE / 2, false, innerColor);
                if (tier > 0) {
                    drawRoundedOrthogonalPath(graphics, hub.path(), 1, 0x55FFFFFF);
                }
            }
            for (UpgradeTreeLayout.Node node : UpgradeTreeLayout.nodes()) {
                if (node.path().size() < 2) {
                    continue;
                }
                var view = snapshot.attributes().get(node.attribute().ordinal());
                int nodeTier = view.level() >= view.maximum() ? 2 : view.level() > 0 ? 1 : 0;
                if (nodeTier != tier) {
                    continue;
                }
                int innerColor = tier == 2 ? CONDUIT_MAXED : tier == 1 ? node.accentColor() : CONDUIT_LOCKED;
                drawRoundedOrthogonalPath(graphics, node.path(), 3, innerColor);
                drawEntryArrow(graphics, node.path(), UpgradeTreeLayout.NODE_SIZE / 2, false, innerColor);
                if (tier > 0) {
                    drawRoundedOrthogonalPath(graphics, node.path(), 1, 0x55FFFFFF);
                }
            }
        }
    }

    private int hubConduitTier(UpgradeDeviceHub hub, ControllerSnapshotPayload snapshot) {
        int count = snapshot.hubCount(hub);
        if (count <= 0) {
            return 0;
        }
        if (areHubUpgradesMaxed(hub, snapshot)) {
            return 2;
        }
        return 1;
    }

    private boolean areHubUpgradesMaxed(UpgradeDeviceHub hub, ControllerSnapshotPayload snapshot) {
        List<DevelopmentAttribute> attrs = UpgradeTreeLayout.attributesOfHub(hub);
        if (hub == UpgradeDeviceHub.BUSES) {
            return areHubUpgradesMaxed(UpgradeDeviceHub.IMPORT_BUS, snapshot)
                    && areHubUpgradesMaxed(UpgradeDeviceHub.EXPORT_BUS, snapshot);
        }
        if (attrs.isEmpty()) {
            return false;
        }
        for (DevelopmentAttribute attr : attrs) {
            var view = snapshot.attributes().get(attr.ordinal());
            if (view.level() < view.maximum()) {
                return false;
            }
        }
        return true;
    }

    /**
     * Draws an orthogonal polyline with smooth rounded quarter-circle elbows matching classic Minecraft achievements.
     */
    private void drawRoundedOrthogonalPath(
            GuiGraphicsExtractor graphics, List<UpgradeTreeLayout.Point> path, int thickness, int color) {
        int half = thickness / 2;
        int n = path.size();
        int[] cornerRadii = new int[n];
        for (int i = 1; i < n - 1; i++) {
            var prev = path.get(i - 1);
            var curr = path.get(i);
            var next = path.get(i + 1);
            int len1 = Math.abs(curr.x() - prev.x()) + Math.abs(curr.y() - prev.y());
            int len2 = Math.abs(next.x() - curr.x()) + Math.abs(next.y() - curr.y());
            cornerRadii[i] = Math.min(CONDUIT_CORNER_RADIUS, Math.min(len1 / 2, len2 / 2));
        }

        // Straight horizontal/vertical segments trimmed back by each corner's radius
        for (int i = 0; i < n - 1; i++) {
            var a = path.get(i);
            var b = path.get(i + 1);
            int dx = Integer.compare(b.x(), a.x());
            int dy = Integer.compare(b.y(), a.y());
            int x1 = a.x() + dx * cornerRadii[i];
            int y1 = a.y() + dy * cornerRadii[i];
            int x2 = b.x() - dx * cornerRadii[i + 1];
            int y2 = b.y() - dy * cornerRadii[i + 1];
            int minX = Math.min(x1, x2) - half;
            int minY = Math.min(y1, y2) - half;
            int maxX = Math.max(x1, x2) - half + thickness;
            int maxY = Math.max(y1, y2) - half + thickness;
            graphics.fill(minX, minY, maxX, maxY, color);
        }

        // Smooth pixel-art quarter-circle arcs at every 90-degree bend
        for (int i = 1; i < n - 1; i++) {
            int r = cornerRadii[i];
            if (r <= 0) {
                continue;
            }
            var prev = path.get(i - 1);
            var curr = path.get(i);
            var next = path.get(i + 1);
            int dx1 = Integer.compare(curr.x(), prev.x());
            int dy1 = Integer.compare(curr.y(), prev.y());
            int dx2 = Integer.compare(next.x(), curr.x());
            int dy2 = Integer.compare(next.y(), curr.y());
            if (dx1 == dx2 && dy1 == dy2) {
                continue;
            }
            double inX = curr.x() - dx1 * r;
            double inY = curr.y() - dy1 * r;
            double outX = curr.x() + dx2 * r;
            double outY = curr.y() + dy2 * r;
            double cx = inX + dx2 * r;
            double cy = inY + dy2 * r;
            double ux = inX - cx;
            double uy = inY - cy;
            double vx = outX - cx;
            double vy = outY - cy;
            for (int step = 0; step <= CORNER_ARC_STEPS; step++) {
                double theta = (Math.PI * 0.5) * step / CORNER_ARC_STEPS;
                double cos = Math.cos(theta);
                double sin = Math.sin(theta);
                int px = (int) Math.round(cx + ux * cos + vx * sin);
                int py = (int) Math.round(cy + uy * cos + vy * sin);
                graphics.fill(px - half, py - half, px - half + thickness, py - half + thickness, color);
            }
        }
    }

    /** Subtle classic-Minecraft directional arrowhead just outside the child node's frame. */
    private void drawEntryArrow(
            GuiGraphicsExtractor graphics,
            List<UpgradeTreeLayout.Point> path,
            int targetHalfSize,
            boolean outline,
            int color) {
        var prev = path.get(path.size() - 2);
        var end = path.get(path.size() - 1);
        int dx = Integer.compare(end.x(), prev.x());
        int dy = Integer.compare(end.y(), prev.y());
        if (dx == 0 && dy == 0) {
            return;
        }
        int tipX = end.x() - dx * (targetHalfSize + 2);
        int tipY = end.y() - dy * (targetHalfSize + 2);
        int perpX = -dy;
        int perpY = dx;
        int extra = outline ? 1 : 0;
        for (int depth = 0; depth < 3; depth++) {
            int cx = tipX - dx * depth;
            int cy = tipY - dy * depth;
            int spread = depth + extra;
            int x1 = cx - Math.abs(perpX) * spread - (outline ? 1 : 0);
            int y1 = cy - Math.abs(perpY) * spread - (outline ? 1 : 0);
            int x2 = cx + Math.abs(perpX) * spread + 1 + (outline ? 1 : 0);
            int y2 = cy + Math.abs(perpY) * spread + 1 + (outline ? 1 : 0);
            graphics.fill(x1, y1, x2, y2, color);
        }
    }

    private void drawCoreNode(GuiGraphicsExtractor graphics, boolean hovered) {
        int half = UpgradeTreeLayout.CORE_SIZE / 2;
        int x = UpgradeTreeLayout.CORE_X - half;
        int y = UpgradeTreeLayout.CORE_Y - half;
        int size = UpgradeTreeLayout.CORE_SIZE;
        boolean isSelected = selectedHub == UpgradeDeviceHub.CONTROLLER;

        if (isSelected) {
            graphics.fill(x - 4, y - 4, x + size + 4, y + size + 4, 0xFF88F2FF);
        }
        graphics.fill(x - 2, y - 2, x + size + 2, y + size + 2, CONDUIT_OUTLINE);
        graphics.fill(x, y, x + size, y + size, CORE_BG);
        graphics.outline(x - 1, y - 1, size + 2, size + 2, hovered ? 0xFFFFFFFF : CORE_OUTER);
        graphics.outline(x + 1, y + 1, size - 2, size - 2, CORE_INNER);
        drawCornerStuds(graphics, x - 2, y - 2, size + 4, 0xFFFFE57F);
        graphics.blit(
                RenderPipelines.GUI_TEXTURED,
                UpgradeTreeLayout.CORE_ICON,
                UpgradeTreeLayout.CORE_X - 8,
                UpgradeTreeLayout.CORE_Y - 8,
                0.0f,
                0.0f,
                16,
                16,
                16,
                16);
    }

    private void drawHubNode(
            GuiGraphicsExtractor graphics,
            UpgradeTreeLayout.HubNode hubNode,
            ControllerSnapshotPayload snapshot,
            boolean hovered) {
        int half = UpgradeTreeLayout.HUB_SIZE / 2;
        int x = hubNode.x() - half;
        int y = hubNode.y() - half;
        int size = UpgradeTreeLayout.HUB_SIZE;
        int count = snapshot.hubCount(hubNode.hub());
        boolean connected = count > 0;
        boolean allMaxed = connected && areHubUpgradesMaxed(hubNode.hub(), snapshot);
        boolean isSelected = selectedHub == hubNode.hub();

        // Octagonal chamfered medallion distinguishing Device Hubs from square Upgrade Nodes
        if (isSelected) {
            drawChamferedBox(graphics, x - 3, y - 3, size + 6, 3, 0xFF88F2FF);
        }
        drawChamferedBox(graphics, x - 1, y - 1, size + 2, 3, CONDUIT_OUTLINE);
        int borderColor =
                hovered
                        ? 0xFFFFFFFF
                        : allMaxed ? FRAME_MAXED_BORDER : connected ? hubNode.accentColor() : HUB_DISCONNECTED_BORDER;
        drawChamferedBox(graphics, x, y, size, 3, borderColor);
        int innerBg = allMaxed ? FRAME_MAXED_BG : connected ? HUB_CONNECTED_BG : HUB_DISCONNECTED_BG;
        drawChamferedBox(graphics, x + 1, y + 1, size - 2, 2, innerBg);
        // Subtle inner rim highlight
        graphics.fill(x + 3, y + 2, x + size - 3, y + 3, connected ? 0x44FFFFFF : 0x1AFFFFFF);

        // Render real Minecraft block item icon centered inside the hub medallion
        graphics.item(hubIcon(hubNode.hub()), hubNode.x() - 8, hubNode.y() - 8);

        // Live connected block count pill ("×N") below the device hub
        String badge = "×" + count;
        int bw = font.width(badge);
        int bx = hubNode.x() - bw / 2;
        int by = y + size + 2;
        graphics.fill(bx - 3, by - 1, bx + bw + 3, by + 9, 0xDD0D1118);
        graphics.fill(
                bx - 3, by + 8, bx + bw + 3, by + 9, connected ? withAlpha(hubNode.accentColor(), 0xCC) : 0x99784848);
        int textColor = allMaxed ? FRAME_MAXED_HIGHLIGHT : connected ? 0xFFEAF6FF : HUB_DISCONNECTED_BADGE;
        graphics.text(font, badge, bx, by, textColor, false);
    }

    private void drawChamferedBox(GuiGraphicsExtractor graphics, int x, int y, int size, int cut, int color) {
        graphics.fill(x + cut, y, x + size - cut, y + size, color);
        graphics.fill(x, y + cut, x + size, y + size - cut, color);
        for (int i = 1; i < cut; i++) {
            int inset = cut - i;
            graphics.fill(x + inset, y + i, x + size - inset, y + size - i, color);
        }
    }

    private void drawUpgradeNode(
            GuiGraphicsExtractor graphics,
            UpgradeTreeLayout.Node node,
            ControllerSnapshotPayload snapshot,
            DevelopmentView view,
            boolean hovered) {
        int half = UpgradeTreeLayout.NODE_SIZE / 2;
        int x = node.x() - half;
        int y = node.y() - half;
        int size = UpgradeTreeLayout.NODE_SIZE;
        boolean isSelected = node.attribute() == selected;
        boolean maxed = view.level() >= view.maximum();
        boolean started = view.level() > 0;
        boolean deviceLocked = isDeviceLocked(node.attribute(), snapshot, view);

        if (isSelected) {
            graphics.fill(x - 3, y - 3, x + size + 3, y + size + 3, 0xFF88F2FF);
        }

        graphics.fill(x - 1, y - 1, x + size + 1, y + size + 1, CONDUIT_OUTLINE);
        if (maxed) {
            graphics.fill(x, y, x + size, y + size, FRAME_MAXED_BG);
            graphics.outline(x, y, size, size, hovered ? 0xFFFFFFFF : FRAME_MAXED_BORDER);
            graphics.fill(x + 1, y + 1, x + size - 1, y + 2, FRAME_MAXED_HIGHLIGHT);
            graphics.fill(x + 1, y + 1, x + 2, y + size - 1, FRAME_MAXED_HIGHLIGHT);
            drawCornerStuds(graphics, x - 1, y - 1, size + 2, FRAME_MAXED_HIGHLIGHT);
        } else if (started) {
            graphics.fill(x, y, x + size, y + size, FRAME_PROGRESS_BG);
            graphics.outline(x, y, size, size, hovered ? 0xFFFFFFFF : node.accentColor());
            graphics.fill(x + 1, y + 1, x + size - 1, y + 2, 0x44FFFFFF);
        } else if (deviceLocked) {
            graphics.fill(x, y, x + size, y + size, FRAME_DEVICE_LOCKED_BG);
            graphics.outline(x, y, size, size, hovered ? 0xFFB8C4D4 : FRAME_DEVICE_LOCKED_BORDER);
        } else {
            graphics.fill(x, y, x + size, y + size, FRAME_LOCKED_BG);
            graphics.outline(x, y, size, size, hovered ? 0xFFCFDCEB : FRAME_LOCKED_BORDER);
            graphics.fill(x + 1, y + 1, x + size - 1, y + 2, 0x22FFFFFF);
            graphics.fill(x + 1, y + size - 2, x + size - 1, y + size - 1, 0x44000000);
        }

        int iconTint =
                deviceLocked && !started
                        ? (hovered || isSelected ? 0xFFAAB4C2 : 0xFF778292)
                        : started || hovered || isSelected ? 0xFFFFFFFF : 0xFFD2DBE6;
        graphics.blit(
                RenderPipelines.GUI_TEXTURED,
                node.icon(),
                node.x() - 8,
                node.y() - 8,
                0.0f,
                0.0f,
                16,
                16,
                16,
                16,
                iconTint);

        if (view.maximum() > 0) {
            int barW = size - 6;
            int filled = barW * view.level() / view.maximum();
            graphics.fill(x + 3, y + size - 3, x + 3 + barW, y + size - 2, 0xFF10141A);
            if (filled > 0) {
                graphics.fill(
                        x + 3,
                        y + size - 3,
                        x + 3 + filled,
                        y + size - 2,
                        maxed ? FRAME_MAXED_BORDER : node.accentColor());
            }
        }

        if (!maxed && view.affordable()) {
            int px = x + size - 4;
            int py = y - 1;
            graphics.fill(px - 1, py - 1, px + 5, py + 5, CONDUIT_OUTLINE);
            graphics.fill(px, py, px + 4, py + 4, AFFORDABLE_PIP);
            graphics.fill(px + 1, py + 1, px + 3, py + 3, 0xFFFFFFFF);
        } else if (deviceLocked) {
            drawMiniPadlock(graphics, x + size - 6, y + size - 7);
        }

        String badge = view.level() + "/" + view.maximum();
        int bw = font.width(badge);
        int bx = node.x() - bw / 2;
        int by = y + size + 2;
        graphics.fill(bx - 2, by - 1, bx + bw + 2, by + 8, 0xCC10141B);
        int badgeColor = maxed ? FRAME_MAXED_HIGHLIGHT : started ? 0xFFE6F2FA : deviceLocked ? 0xFF6B7482 : 0xFF8C99A8;
        graphics.text(font, badge, bx, by, badgeColor, false);
    }

    private void drawMiniPadlock(GuiGraphicsExtractor graphics, int px, int py) {
        graphics.fill(px - 1, py, px + 7, py + 8, CONDUIT_OUTLINE);
        // Shackle
        graphics.fill(px + 1, py, px + 5, py + 1, PADLOCK_SHACKLE);
        graphics.fill(px + 1, py + 1, px + 2, py + 3, PADLOCK_SHACKLE);
        graphics.fill(px + 4, py + 1, px + 5, py + 3, PADLOCK_SHACKLE);
        // Lock body
        graphics.fill(px, py + 3, px + 6, py + 7, PADLOCK_BODY);
        graphics.fill(px + 2, py + 4, px + 4, py + 6, CONDUIT_OUTLINE);
    }

    private void drawCornerStuds(GuiGraphicsExtractor graphics, int x, int y, int size, int color) {
        graphics.fill(x, y, x + 2, y + 2, color);
        graphics.fill(x + size - 2, y, x + size, y + 2, color);
        graphics.fill(x, y + size - 2, x + 2, y + size, color);
        graphics.fill(x + size - 2, y + size - 2, x + size, y + size, color);
    }

    private void drawMinimap(
            GuiGraphicsExtractor graphics,
            ControllerSnapshotPayload snapshot,
            int viewLeft,
            int viewTop,
            int viewW,
            int viewH) {
        int mx = viewLeft + MINIMAP_MARGIN;
        int my = viewTop + viewH - MINIMAP_HEIGHT - MINIMAP_MARGIN;
        graphics.fill(mx, my, mx + MINIMAP_WIDTH, my + MINIMAP_HEIGHT, 0xCC0D1118);
        graphics.outline(mx, my, MINIMAP_WIDTH, MINIMAP_HEIGHT, 0xFF475569);

        double spanX = UpgradeTreeLayout.WORLD_MAX_X - UpgradeTreeLayout.WORLD_MIN_X;
        double spanY = UpgradeTreeLayout.WORLD_MAX_Y - UpgradeTreeLayout.WORLD_MIN_Y;
        int innerW = MINIMAP_WIDTH - 4;
        int innerH = MINIMAP_HEIGHT - 4;

        // Device hubs on minimap
        for (UpgradeTreeLayout.HubNode hub : UpgradeTreeLayout.hubNodes()) {
            int hx = mx + 2 + (int) Math.round((hub.x() - UpgradeTreeLayout.WORLD_MIN_X) / spanX * innerW);
            int hy = my + 2 + (int) Math.round((hub.y() - UpgradeTreeLayout.WORLD_MIN_Y) / spanY * innerH);
            if (hub.hub() == UpgradeDeviceHub.CONTROLLER) {
                graphics.fill(hx - 1, hy - 1, hx + 2, hy + 2, CORE_INNER);
            } else {
                int dotColor =
                        hub.hub() == selectedHub
                                ? 0xFFFFFFFF
                                : snapshot.hubCount(hub.hub()) > 0 ? hub.accentColor() : 0xFF4C5563;
                graphics.fill(hx - 1, hy - 1, hx + 2, hy + 2, dotColor);
            }
        }

        // Upgrade nodes on minimap
        for (UpgradeTreeLayout.Node node : UpgradeTreeLayout.nodes()) {
            int dx = mx + 2 + (int) Math.round((node.x() - UpgradeTreeLayout.WORLD_MIN_X) / spanX * innerW);
            int dy = my + 2 + (int) Math.round((node.y() - UpgradeTreeLayout.WORLD_MIN_Y) / spanY * innerH);
            var view = snapshot.attributes().get(node.attribute().ordinal());
            int dotColor =
                    node.attribute() == selected
                            ? 0xFFFFFFFF
                            : view.level() >= view.maximum()
                                    ? FRAME_MAXED_BORDER
                                    : view.level() > 0 ? node.accentColor() : 0xFF566475;
            graphics.fill(dx, dy, dx + 2, dy + 2, dotColor);
        }

        // Visible viewport rectangle on minimap
        double visLeft = UpgradeTreeLayout.screenToWorldX(viewLeft, panX, zoom, viewLeft, viewW);
        double visRight = UpgradeTreeLayout.screenToWorldX(viewLeft + viewW, panX, zoom, viewLeft, viewW);
        double visTop = UpgradeTreeLayout.screenToWorldY(viewTop, panY, zoom, viewTop, viewH);
        double visBottom = UpgradeTreeLayout.screenToWorldY(viewTop + viewH, panY, zoom, viewTop, viewH);
        int rx1 =
                mx
                        + 2
                        + (int)
                                Math.clamp(
                                        Math.round((visLeft - UpgradeTreeLayout.WORLD_MIN_X) / spanX * innerW),
                                        0,
                                        innerW);
        int rx2 =
                mx
                        + 2
                        + (int)
                                Math.clamp(
                                        Math.round((visRight - UpgradeTreeLayout.WORLD_MIN_X) / spanX * innerW),
                                        0,
                                        innerW);
        int ry1 =
                my
                        + 2
                        + (int)
                                Math.clamp(
                                        Math.round((visTop - UpgradeTreeLayout.WORLD_MIN_Y) / spanY * innerH),
                                        0,
                                        innerH);
        int ry2 =
                my
                        + 2
                        + (int)
                                Math.clamp(
                                        Math.round((visBottom - UpgradeTreeLayout.WORLD_MIN_Y) / spanY * innerH),
                                        0,
                                        innerH);
        graphics.outline(rx1, ry1, Math.max(4, rx2 - rx1), Math.max(4, ry2 - ry1), 0xBBFFFFFF);
    }

    private void drawZoomControls(
            GuiGraphicsExtractor graphics, int viewLeft, int viewTop, int viewW, int mouseX, int mouseY) {
        int bx = viewLeft + viewW - 56;
        int by = viewTop + 4;
        String pct = Math.round(zoom * 100) + "%";
        boolean minusHover = mouseX >= bx && mouseX < bx + 13 && mouseY >= by && mouseY < by + 12;
        boolean plusHover = mouseX >= bx + 40 && mouseX < bx + 53 && mouseY >= by && mouseY < by + 12;

        graphics.fill(bx, by, bx + 53, by + 12, 0xCC11161F);
        graphics.outline(bx, by, 53, 12, 0xFF475569);
        graphics.fill(bx + 1, by + 1, bx + 13, by + 11, minusHover ? 0xFF334255 : 0xFF1E2633);
        graphics.fill(bx + 40, by + 1, bx + 52, by + 11, plusHover ? 0xFF334255 : 0xFF1E2633);
        graphics.centeredText(font, Component.literal("−"), bx + 7, by + 2, minusHover ? 0xFFFFFFFF : 0xFFCBD5E1);
        graphics.centeredText(font, Component.literal(pct), bx + 27, by + 2, 0xFF9FB2C6);
        graphics.centeredText(font, Component.literal("+"), bx + 46, by + 2, plusHover ? 0xFFFFFFFF : 0xFFCBD5E1);
    }

    private void drawInspectorBackdrop(
            GuiGraphicsExtractor graphics, ControllerSnapshotPayload snapshot, int mouseX, int mouseY) {
        int dx = detailX(panelWidth);
        int dh = currentTreeHeight();
        int cx = contentX(panelWidth);
        int cw = contentWidth();
        int iconX = inspectorIconX(panelWidth);

        fillPanel(graphics, dx, DETAIL_Y, DETAIL_WIDTH, dh, DETAIL_BACKGROUND);
        drawOutline(graphics, dx, DETAIL_Y, DETAIL_WIDTH, dh, DETAIL_BORDER);

        if (selected != null) {
            UpgradeTreeLayout.Node node = UpgradeTreeLayout.nodeOf(selected);
            if (node != null) {
                fillPanel(graphics, dx + 1, DETAIL_Y + 1, DETAIL_WIDTH - 2, 2, node.accentColor());
                fillPanel(graphics, iconX - 1, INSPECTOR_ICON_Y - 1, 18, 18, 0xFF11151C);
                drawOutline(graphics, iconX - 1, INSPECTOR_ICON_Y - 1, 18, 18, node.accentColor());
                graphics.blit(
                        RenderPipelines.GUI_TEXTURED,
                        node.icon(),
                        leftPos + iconX,
                        topPos + INSPECTOR_ICON_Y,
                        0.0f,
                        0.0f,
                        16,
                        16,
                        16,
                        16);
            }
            if (snapshot != null) {
                drawCostRows(graphics, cx, cw);
            }
            return;
        }

        if (selectedHub != null) {
            UpgradeTreeLayout.HubNode hubNode = UpgradeTreeLayout.hubOf(selectedHub);
            if (hubNode != null) {
                fillPanel(graphics, dx + 1, DETAIL_Y + 1, DETAIL_WIDTH - 2, 2, hubNode.accentColor());
                fillPanel(graphics, iconX - 1, INSPECTOR_ICON_Y - 1, 18, 18, 0xFF11151C);
                drawOutline(graphics, iconX - 1, INSPECTOR_ICON_Y - 1, 18, 18, hubNode.accentColor());
                if (selectedHub == UpgradeDeviceHub.CONTROLLER) {
                    graphics.blit(
                            RenderPipelines.GUI_TEXTURED,
                            UpgradeTreeLayout.CORE_ICON,
                            leftPos + iconX,
                            topPos + INSPECTOR_ICON_Y,
                            0.0f,
                            0.0f,
                            16,
                            16,
                            16,
                            16);
                } else {
                    graphics.item(hubIcon(selectedHub), leftPos + iconX, topPos + INSPECTOR_ICON_Y);
                }
            }
            if (snapshot != null) {
                drawHubInspectorRows(graphics, snapshot, cx, cw, mouseX - leftPos, mouseY - topPos);
            }
        }
    }

    private void drawCostRows(GuiGraphicsExtractor graphics, int cx, int cw) {
        synchronizeCostViewport();
        fillPanel(graphics, cx, EFFECT_DIVIDER_Y, cw, 1, EFFECT_DIVIDER_COLOR);
        var attributeView = getAttributeView(selected);
        if (attributeView == null || attributeView.level() >= attributeView.maximum()) {
            return;
        }
        int visibleRows = currentVisibleCostRows();
        for (int i = 0; i < visibleRows && costOffset + i < attributeView.costs().size(); i++) {
            var cost = attributeView.costs().get(costOffset + i);
            int y = costY(i);
            fillPanel(graphics, cx, y, cw, COST_HEIGHT, COST_ROW_BACKGROUND);
            fillPanel(
                    graphics,
                    cx,
                    y,
                    SELECTION_MARKER_WIDTH,
                    COST_HEIGHT,
                    cost.available() >= cost.required() ? AVAILABLE_COST_MARKER : MISSING_COST_MARKER);
            graphics.item(cost.item(), leftPos + cx + COST_ICON_X_PADDING, topPos + y + COST_ICON_Y_PADDING);
        }
    }

    private void drawHubInspectorRows(
            GuiGraphicsExtractor graphics,
            ControllerSnapshotPayload snapshot,
            int cx,
            int cw,
            int localMouseX,
            int localMouseY) {
        fillPanel(graphics, cx, EFFECT_DIVIDER_Y, cw, 1, EFFECT_DIVIDER_COLOR);
        int maxBottom = buttonY(panelHeight) - 6;
        if (selectedHub == UpgradeDeviceHub.BUSES) {
            for (int i = 0; i < BUS_SUB_HUBS.size(); i++) {
                int ry = hubUpgradeRowY(i);
                if (ry + HUB_UPGRADE_ROW_HEIGHT > maxBottom) {
                    break;
                }
                UpgradeDeviceHub sub = BUS_SUB_HUBS.get(i);
                var subNode = UpgradeTreeLayout.hubOf(sub);
                boolean hover = isInside(localMouseX, localMouseY, cx, ry, cw, HUB_UPGRADE_ROW_HEIGHT);
                fillPanel(
                        graphics,
                        cx,
                        ry,
                        cw,
                        HUB_UPGRADE_ROW_HEIGHT,
                        hover ? HUB_ROW_HOVER_BACKGROUND : COST_ROW_BACKGROUND);
                fillPanel(
                        graphics,
                        cx,
                        ry,
                        SELECTION_MARKER_WIDTH,
                        HUB_UPGRADE_ROW_HEIGHT,
                        snapshot.hubCount(sub) > 0 ? subNode.accentColor() : MISSING_COST_MARKER);
                graphics.item(hubIcon(sub), leftPos + cx + 4, topPos + ry + 2);
            }
            return;
        }

        List<DevelopmentAttribute> attrs = UpgradeTreeLayout.attributesOfHub(selectedHub);
        for (int i = 0; i < attrs.size(); i++) {
            int ry = hubUpgradeRowY(i);
            if (ry + HUB_UPGRADE_ROW_HEIGHT > maxBottom) {
                break;
            }
            DevelopmentAttribute attr = attrs.get(i);
            var attrNode = UpgradeTreeLayout.nodeOf(attr);
            var view = snapshot.attributes().get(attr.ordinal());
            boolean hover = isInside(localMouseX, localMouseY, cx, ry, cw, HUB_UPGRADE_ROW_HEIGHT);
            fillPanel(
                    graphics,
                    cx,
                    ry,
                    cw,
                    HUB_UPGRADE_ROW_HEIGHT,
                    hover ? HUB_ROW_HOVER_BACKGROUND : COST_ROW_BACKGROUND);
            int stripeColor =
                    view.level() >= view.maximum()
                            ? FRAME_MAXED_BORDER
                            : view.affordable()
                                    ? AFFORDABLE_PIP
                                    : isDeviceLocked(attr, snapshot, view)
                                            ? MISSING_COST_MARKER
                                            : attrNode.accentColor();
            fillPanel(graphics, cx, ry, SELECTION_MARKER_WIDTH, HUB_UPGRADE_ROW_HEIGHT, stripeColor);
            graphics.blit(
                    RenderPipelines.GUI_TEXTURED,
                    attrNode.icon(),
                    leftPos + cx + 4,
                    topPos + ry + 2,
                    0.0f,
                    0.0f,
                    16,
                    16,
                    16,
                    16);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawLabel(
                graphics,
                panelWidth >= 480 ? "Контроллер · Древо развития" : "Контроллер",
                OUTER_PADDING,
                TITLE_Y,
                Math.max(48, telemetryButtonX(panelWidth) - 24 - OUTER_PADDING),
                HEADING_COLOR);
        var snapshot = menu.getSnapshot();
        if (snapshot == null) {
            drawLabel(
                    graphics,
                    "Получение данных сети…",
                    TREE_X + 12,
                    LOADING_LABEL_Y,
                    treeWidth(panelWidth, false) - 24,
                    LOADING_TEXT_COLOR);
            return;
        }
        drawLabel(
                graphics,
                snapshot.status() == NETWORK_CONFLICT_STATUS
                        ? "Конфликт сети"
                        : snapshot.status() == NETWORK_ACTIVE_STATUS ? "Сеть активна" : "Нет энергии",
                OUTER_PADDING,
                STATUS_LABEL_Y,
                STATUS_LABEL_WIDTH,
                snapshot.status() == NETWORK_ACTIVE_STATUS ? NETWORK_ACTIVE_COLOR : NETWORK_ERROR_COLOR);
        drawLabel(
                graphics,
                String.format("%,d / %,d FE", snapshot.energy(), snapshot.capacity()),
                ENERGY_LABEL_X,
                ENERGY_LABEL_Y,
                panelWidth - ENERGY_LABEL_X - OUTER_PADDING - 96,
                ENERGY_TEXT_COLOR);
        drawLabel(
                graphics,
                messageTicksRemaining > 0 ? serverMessage : snapshot.nodes() + " устр. · " + snapshot.drain() + " FE/т",
                ENERGY_LABEL_X,
                NETWORK_DETAILS_Y,
                panelWidth - ENERGY_LABEL_X - OUTER_PADDING,
                messageTicksRemaining > 0 ? SERVER_MESSAGE_COLOR : NETWORK_DETAILS_COLOR);

        int acquired = 0;
        int totalMax = 0;
        for (var view : snapshot.attributes()) {
            acquired += view.level();
            totalMax += view.maximum();
        }
        drawRightAlignedLabel(
                graphics,
                "Ур: " + acquired + "/" + totalMax,
                panelWidth - OUTER_PADDING,
                ENERGY_LABEL_Y,
                96,
                HEADING_COLOR);

        if (selected != null) {
            extractAttributeInspectorLabels(graphics, snapshot);
        } else if (selectedHub != null) {
            extractHubInspectorLabels(graphics, snapshot);
        }
    }

    private void extractAttributeInspectorLabels(GuiGraphicsExtractor graphics, ControllerSnapshotPayload snapshot) {
        var attributeView = getAttributeView(selected);
        if (attributeView == null) {
            return;
        }
        int cx = contentX(panelWidth);
        int cw = contentWidth();
        int headingX = attributeHeadingX(panelWidth);
        int headingW = closeButtonX(panelWidth) - headingX - 3;
        boolean deviceLocked = isDeviceLocked(selected, snapshot, attributeView);

        drawLabel(graphics, selected.label(), headingX, ATTRIBUTE_HEADING_Y, headingW, HEADING_COLOR);
        String subTitle =
                deviceLocked
                        ? "Ур. " + attributeView.level() + "/" + attributeView.maximum() + " · нужен блок"
                        : "Уровень " + attributeView.level() + " / " + attributeView.maximum();
        int subColor =
                attributeView.level() >= attributeView.maximum()
                        ? FRAME_MAXED_HIGHLIGHT
                        : deviceLocked ? LOCKED_BANNER_TEXT : NETWORK_DETAILS_COLOR;
        drawLabel(graphics, subTitle, headingX, ATTRIBUTE_LEVEL_Y, headingW, subColor);

        drawLabel(graphics, "Сейчас", cx, CURRENT_EFFECT_Y, EFFECT_CAPTION_WIDTH, EFFECT_CAPTION_COLOR);
        drawLabel(
                graphics,
                attributeView.currentEffect(),
                cx + EFFECT_VALUE_OFFSET,
                CURRENT_EFFECT_Y,
                cw - EFFECT_VALUE_OFFSET,
                CURRENT_EFFECT_COLOR);
        drawLabel(graphics, "После", cx, NEXT_EFFECT_Y, EFFECT_CAPTION_WIDTH, EFFECT_CAPTION_COLOR);
        drawLabel(
                graphics,
                attributeView.nextEffect(),
                cx + EFFECT_VALUE_OFFSET,
                NEXT_EFFECT_Y,
                cw - EFFECT_VALUE_OFFSET,
                NEXT_EFFECT_COLOR);

        if (attributeView.level() >= attributeView.maximum()) {
            drawLabel(graphics, "Все уровни ветки изучены.", cx, COMPLETED_LABEL_Y, cw, NEXT_EFFECT_COLOR);
            drawWrappedNote(graphics, selected.description(), cx, COMPLETED_LABEL_Y + 16, cw, buttonY(panelHeight) - 8);
            return;
        }
        drawLabel(
                graphics,
                costHeading(attributeView),
                cx,
                COST_HEADING_Y,
                cw - COST_COUNTER_HEADING_RESERVED_WIDTH,
                COST_HEADING_COLOR);
        drawRightAlignedLabel(
                graphics, "Есть / нужно", cx + cw, COST_HEADING_Y, COST_COUNTER_HEADING_WIDTH, COST_HEADING_COLOR);

        int visibleRows = currentVisibleCostRows();
        int shown = Math.min(visibleRows, Math.max(0, attributeView.costs().size() - costOffset));
        for (int i = 0; i < shown; i++) {
            var cost = attributeView.costs().get(costOffset + i);
            int y = costY(i) + COST_TEXT_Y_PADDING;
            drawLabel(
                    graphics,
                    cost.item().getHoverName().getString(),
                    cx + COST_NAME_INSET,
                    y,
                    cw - COST_NAME_RESERVED_WIDTH,
                    COST_NAME_COLOR);
            drawRightAlignedLabel(
                    graphics,
                    formatCount(cost.available()) + " / " + formatCount(cost.required()),
                    cx + cw - COST_COUNTER_RIGHT_PADDING,
                    y,
                    COST_COUNTER_WIDTH,
                    cost.available() >= cost.required() ? NEXT_EFFECT_COLOR : MISSING_COST_TEXT);
        }

        int btnY = buttonY(panelHeight);
        int belowCostsY = costY(shown) + 4;
        if (deviceLocked) {
            int lockY = Math.max(belowCostsY, btnY - 10);
            if (btnY - belowCostsY >= 24) {
                drawWrappedNote(graphics, selected.description(), cx, belowCostsY, cw, btnY - 22);
                drawLabel(
                        graphics,
                        "Подключите: " + UpgradeDeviceHub.requirementHint(selected),
                        cx,
                        btnY - 12,
                        cw,
                        LOCKED_BANNER_TEXT);
            } else {
                drawLabel(
                        graphics,
                        "Нужен: " + UpgradeDeviceHub.requirementHint(selected),
                        cx,
                        Math.min(lockY, btnY - 9),
                        cw,
                        LOCKED_BANNER_TEXT);
            }
        } else if (btnY - belowCostsY >= 12) {
            int nextY = drawWrappedNote(graphics, selected.description(), cx, belowCostsY, cw, btnY - 14);
            if (btnY - nextY >= 10) {
                drawLabel(
                        graphics,
                        "Оплата из сети и инвентаря.",
                        cx,
                        Math.max(nextY + 2, btnY - 11),
                        cw,
                        PAYMENT_HINT_COLOR);
            }
        }
    }

    private void extractHubInspectorLabels(GuiGraphicsExtractor graphics, ControllerSnapshotPayload snapshot) {
        int cx = contentX(panelWidth);
        int cw = contentWidth();
        int headingX = attributeHeadingX(panelWidth);
        int headingW = closeButtonX(panelWidth) - headingX - 3;

        drawLabel(graphics, selectedHub.label(), headingX, ATTRIBUTE_HEADING_Y, headingW, HEADING_COLOR);
        int count = snapshot.hubCount(selectedHub);
        String statusText =
                selectedHub == UpgradeDeviceHub.CONTROLLER
                        ? "Ядро сети · " + snapshot.nodes() + " устр."
                        : count > 0 ? "В сети: " + count + " шт." : "Не подключено к сети (×0)";
        int statusColor =
                selectedHub == UpgradeDeviceHub.CONTROLLER
                        ? CORE_INNER
                        : count > 0 ? NETWORK_ACTIVE_COLOR : NETWORK_ERROR_COLOR;
        drawLabel(graphics, statusText, headingX, ATTRIBUTE_LEVEL_Y, headingW, statusColor);

        drawWrappedNote(graphics, selectedHub.description(), cx, CURRENT_EFFECT_Y - 1, cw, EFFECT_DIVIDER_Y - 2);

        String listHeading =
                selectedHub == UpgradeDeviceHub.BUSES
                        ? "Подключённые шины"
                        : selectedHub == UpgradeDeviceHub.STORAGE_BUS ? "Совместимость" : "Улучшения устройства";
        drawLabel(graphics, listHeading, cx, COST_HEADING_Y - 2, cw, COST_HEADING_COLOR);

        int maxBottom = buttonY(panelHeight) - 6;
        if (selectedHub == UpgradeDeviceHub.BUSES) {
            for (int i = 0; i < BUS_SUB_HUBS.size(); i++) {
                int ry = hubUpgradeRowY(i);
                if (ry + HUB_UPGRADE_ROW_HEIGHT > maxBottom) {
                    break;
                }
                UpgradeDeviceHub sub = BUS_SUB_HUBS.get(i);
                int subCount = snapshot.hubCount(sub);
                drawLabel(graphics, sub.label(), cx + 23, ry + 6, cw - 52, COST_NAME_COLOR);
                drawRightAlignedLabel(
                        graphics,
                        "×" + subCount,
                        cx + cw - 4,
                        ry + 6,
                        28,
                        subCount > 0 ? NETWORK_ACTIVE_COLOR : MISSING_COST_TEXT);
            }
            return;
        }

        List<DevelopmentAttribute> attrs = UpgradeTreeLayout.attributesOfHub(selectedHub);
        if (attrs.isEmpty()) {
            drawWrappedNote(
                    graphics,
                    "Шина хранения подключает внешние сундуки, ящики, баки и хранилища других модов к сети.",
                    cx,
                    HUB_UPGRADE_LIST_Y,
                    cw,
                    maxBottom);
            return;
        }
        for (int i = 0; i < attrs.size(); i++) {
            int ry = hubUpgradeRowY(i);
            if (ry + HUB_UPGRADE_ROW_HEIGHT > maxBottom) {
                break;
            }
            DevelopmentAttribute attr = attrs.get(i);
            var view = snapshot.attributes().get(attr.ordinal());
            drawLabel(graphics, attr.label(), cx + 23, ry + 6, cw - 56, COST_NAME_COLOR);
            int levelColor =
                    view.level() >= view.maximum()
                            ? FRAME_MAXED_HIGHLIGHT
                            : view.affordable()
                                    ? NEXT_EFFECT_COLOR
                                    : isDeviceLocked(attr, snapshot, view) ? MISSING_COST_TEXT : NETWORK_DETAILS_COLOR;
            drawRightAlignedLabel(graphics, view.level() + "/" + view.maximum(), cx + cw - 4, ry + 6, 30, levelColor);
        }
    }

    private int drawWrappedNote(
            GuiGraphicsExtractor graphics, String text, int x, int startY, int maxWidth, int maxBottomY) {
        int y = startY;
        for (FormattedCharSequence line : font.split(Component.literal(text), maxWidth)) {
            if (y + 9 > maxBottomY) {
                break;
            }
            graphics.text(font, line, x, y, PAYMENT_HINT_COLOR, false);
            y += 10;
        }
        return y;
    }

    private boolean isInsideMinimap(int localX, int localY) {
        int mx = TREE_X + MINIMAP_MARGIN;
        int my = TREE_Y + currentTreeHeight() - MINIMAP_HEIGHT - MINIMAP_MARGIN;
        return isInside(localX, localY, mx, my, MINIMAP_WIDTH, MINIMAP_HEIGHT);
    }

    private boolean isInsideZoomControls(int localX, int localY, int viewW) {
        int bx = TREE_X + viewW - 56;
        int by = TREE_Y + 4;
        return isInside(localX, localY, bx, by, 53, 12);
    }

    private void jumpPanToMinimap(double mouseX, double mouseY) {
        int mx = leftPos + TREE_X + MINIMAP_MARGIN + 2;
        int my = topPos + TREE_Y + currentTreeHeight() - MINIMAP_HEIGHT - MINIMAP_MARGIN + 2;
        double rx = Math.clamp((mouseX - mx) / (MINIMAP_WIDTH - 4.0), 0.0, 1.0);
        double ry = Math.clamp((mouseY - my) / (MINIMAP_HEIGHT - 4.0), 0.0, 1.0);
        panX =
                UpgradeTreeLayout.clampPanX(
                        UpgradeTreeLayout.WORLD_MIN_X
                                + rx * (UpgradeTreeLayout.WORLD_MAX_X - UpgradeTreeLayout.WORLD_MIN_X));
        panY =
                UpgradeTreeLayout.clampPanY(
                        UpgradeTreeLayout.WORLD_MIN_Y
                                + ry * (UpgradeTreeLayout.WORLD_MAX_Y - UpgradeTreeLayout.WORLD_MIN_Y));
    }

    private void ensureWorldPointVisible(int worldX, int worldY) {
        int nextViewW = currentTreeWidth();
        int viewH = currentTreeHeight();
        double sx = UpgradeTreeLayout.worldToScreenX(worldX, panX, zoom, 0, nextViewW);
        double sy = UpgradeTreeLayout.worldToScreenY(worldY, panY, zoom, 0, viewH);
        int margin = 28;
        if (sx < margin || sx > nextViewW - margin || sy < margin || sy > viewH - margin) {
            panX = UpgradeTreeLayout.clampPanX(worldX);
            panY = UpgradeTreeLayout.clampPanY(worldY);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (event.button() == GLFW_MOUSE_BUTTON_LEFT && menu.getSnapshot() != null) {
            int localX = (int) event.x() - leftPos;
            int localY = (int) event.y() - topPos;
            int viewW = currentTreeWidth();
            int viewH = currentTreeHeight();

            // Clickable rows inside the Device Hub inspector
            if (selected == null && selectedHub != null && handleHubInspectorClick(localX, localY)) {
                return true;
            }

            if (isInside(localX, localY, TREE_X, TREE_Y, viewW, viewH)) {
                int bx = TREE_X + viewW - 56;
                int by = TREE_Y + 4;
                if (isInside(localX, localY, bx, by, 13, 12)) {
                    zoom = UpgradeTreeLayout.clampZoom(zoom - UpgradeTreeLayout.ZOOM_STEP);
                    return true;
                }
                if (isInside(localX, localY, bx + 40, by, 13, 12)) {
                    zoom = UpgradeTreeLayout.clampZoom(zoom + UpgradeTreeLayout.ZOOM_STEP);
                    return true;
                }
                if (isInside(localX, localY, bx + 13, by, 27, 12)) {
                    zoom = UpgradeTreeLayout.DEFAULT_ZOOM;
                    return true;
                }
                if (isInsideMinimap(localX, localY)) {
                    draggingMinimap = true;
                    jumpPanToMinimap(event.x(), event.y());
                    return true;
                }
                pointerDownInTree = true;
                draggedTree = false;
                pressMouseX = event.x();
                pressMouseY = event.y();
                return true;
            }
        }
        return super.mouseClicked(event, twice);
    }

    private boolean handleHubInspectorClick(int localX, int localY) {
        int cx = contentX(panelWidth);
        int cw = contentWidth();
        int maxBottom = buttonY(panelHeight) - 6;
        if (selectedHub == UpgradeDeviceHub.BUSES) {
            for (int i = 0; i < BUS_SUB_HUBS.size(); i++) {
                int ry = hubUpgradeRowY(i);
                if (ry + HUB_UPGRADE_ROW_HEIGHT > maxBottom) {
                    break;
                }
                if (isInside(localX, localY, cx, ry, cw, HUB_UPGRADE_ROW_HEIGHT)) {
                    selectedHub = BUS_SUB_HUBS.get(i);
                    var subNode = UpgradeTreeLayout.hubOf(selectedHub);
                    ensureWorldPointVisible(subNode.x(), subNode.y());
                    updateButtons();
                    return true;
                }
            }
            return false;
        }
        List<DevelopmentAttribute> attrs = UpgradeTreeLayout.attributesOfHub(selectedHub);
        for (int i = 0; i < attrs.size(); i++) {
            int ry = hubUpgradeRowY(i);
            if (ry + HUB_UPGRADE_ROW_HEIGHT > maxBottom) {
                break;
            }
            if (isInside(localX, localY, cx, ry, cw, HUB_UPGRADE_ROW_HEIGHT)) {
                DevelopmentAttribute attr = attrs.get(i);
                selected = attr;
                selectedHub = null;
                var attrNode = UpgradeTreeLayout.nodeOf(attr);
                ensureWorldPointVisible(attrNode.x(), attrNode.y());
                updateButtons();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (event.button() == GLFW_MOUSE_BUTTON_LEFT) {
            if (draggingMinimap) {
                jumpPanToMinimap(event.x(), event.y());
                return true;
            }
            if (pointerDownInTree) {
                double dx = event.x() - pressMouseX;
                double dy = event.y() - pressMouseY;
                if (!draggedTree && dx * dx + dy * dy >= DRAG_THRESHOLD_SQ) {
                    draggedTree = true;
                }
                if (draggedTree) {
                    panX = UpgradeTreeLayout.clampPanX(panX - deltaX / zoom);
                    panY = UpgradeTreeLayout.clampPanY(panY - deltaY / zoom);
                }
                return true;
            }
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == GLFW_MOUSE_BUTTON_LEFT) {
            if (draggingMinimap) {
                draggingMinimap = false;
                return true;
            }
            if (pointerDownInTree) {
                boolean wasDrag = draggedTree;
                pointerDownInTree = false;
                draggedTree = false;
                if (!wasDrag && menu.getSnapshot() != null) {
                    int viewW = currentTreeWidth();
                    int viewH = currentTreeHeight();
                    double wx = UpgradeTreeLayout.screenToWorldX(event.x(), panX, zoom, leftPos + TREE_X, viewW);
                    double wy = UpgradeTreeLayout.screenToWorldY(event.y(), panY, zoom, topPos + TREE_Y, viewH);
                    UpgradeTreeLayout.Node hitNode = UpgradeTreeLayout.nodeAtWorld(wx, wy);
                    if (hitNode != null) {
                        selected = hitNode.attribute();
                        selectedHub = null;
                        ensureWorldPointVisible(hitNode.x(), hitNode.y());
                        updateButtons();
                    } else {
                        UpgradeTreeLayout.HubNode hitHub = UpgradeTreeLayout.hubAtWorld(wx, wy);
                        if (hitHub != null) {
                            selected = null;
                            selectedHub = hitHub.hub();
                            ensureWorldPointVisible(hitHub.x(), hitHub.y());
                            updateButtons();
                        } else if (isInspectorOpen()) {
                            selected = null;
                            selectedHub = null;
                            updateButtons();
                        }
                    }
                }
                return true;
            }
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        synchronizeCostViewport();
        int localX = (int) mouseX - leftPos;
        int localY = (int) mouseY - topPos;
        int cx = contentX(panelWidth);
        int cw = contentWidth();
        int costViewH = costViewHeight(panelHeight);
        if (scrollY != 0 && selected != null && isInside(localX, localY, cx, COST_Y, cw, costViewH)) {
            int visibleRows = currentVisibleCostRows();
            costOffset =
                    Math.clamp(
                            costOffset + (scrollY < 0 ? 1 : -1), 0, Math.max(0, displayedCosts.size() - visibleRows));
            return true;
        }
        int viewW = currentTreeWidth();
        int viewH = currentTreeHeight();
        if (scrollY != 0 && isInside(localX, localY, TREE_X, TREE_Y, viewW, viewH)) {
            float previousZoom = zoom;
            float nextZoom =
                    UpgradeTreeLayout.clampZoom(
                            zoom + (scrollY > 0 ? UpgradeTreeLayout.ZOOM_STEP : -UpgradeTreeLayout.ZOOM_STEP));
            if (nextZoom != previousZoom) {
                double beforeX = UpgradeTreeLayout.screenToWorldX(mouseX, panX, previousZoom, leftPos + TREE_X, viewW);
                double beforeY = UpgradeTreeLayout.screenToWorldY(mouseY, panY, previousZoom, topPos + TREE_Y, viewH);
                zoom = nextZoom;
                double afterX = UpgradeTreeLayout.screenToWorldX(mouseX, panX, zoom, leftPos + TREE_X, viewW);
                double afterY = UpgradeTreeLayout.screenToWorldY(mouseY, panY, zoom, topPos + TREE_Y, viewH);
                panX = UpgradeTreeLayout.clampPanX(panX + (beforeX - afterX));
                panY = UpgradeTreeLayout.clampPanY(panY + (beforeY - afterY));
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW_KEY_ESCAPE && isInspectorOpen()) {
            selected = null;
            selectedHub = null;
            updateButtons();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int x = mouseX - leftPos;
        int y = mouseY - topPos;
        var snapshot = menu.getSnapshot();
        if (snapshot == null) {
            return;
        }
        List<Component> lines = new ArrayList<>();
        int viewW = currentTreeWidth();
        int viewH = currentTreeHeight();
        int dx = detailX(panelWidth);
        int cx = contentX(panelWidth);
        int cw = contentWidth();
        int costViewH = costViewHeight(panelHeight);

        if (isInside(x, y, TREE_X, TREE_Y, viewW, viewH)
                && !isInsideMinimap(x, y)
                && !isInsideZoomControls(x, y, viewW)) {
            double wx = UpgradeTreeLayout.screenToWorldX(mouseX, panX, zoom, leftPos + TREE_X, viewW);
            double wy = UpgradeTreeLayout.screenToWorldY(mouseY, panY, zoom, topPos + TREE_Y, viewH);
            UpgradeTreeLayout.Node hovered = UpgradeTreeLayout.nodeAtWorld(wx, wy);
            if (hovered != null) {
                var view = getAttributeView(hovered.attribute());
                boolean maxed = view.level() >= view.maximum();
                boolean deviceLocked = isDeviceLocked(hovered.attribute(), snapshot, view);
                lines.add(
                        Component.literal(hovered.attribute().label() + " · " + view.level() + "/" + view.maximum())
                                .withStyle(maxed ? ChatFormatting.GOLD : ChatFormatting.AQUA));
                if (hovered.ownerHub() != UpgradeDeviceHub.CONTROLLER) {
                    int count = snapshot.hubCount(hovered.ownerHub());
                    lines.add(
                            Component.literal("Устройство: " + hovered.ownerHub().label() + " (×" + count + ")")
                                    .withStyle(deviceLocked ? ChatFormatting.RED : ChatFormatting.DARK_AQUA));
                }
                lines.add(Component.literal(hovered.attribute().description()).withStyle(ChatFormatting.GRAY));
                lines.add(Component.literal("Сейчас: " + view.currentEffect()).withStyle(ChatFormatting.WHITE));
                if (!maxed) {
                    lines.add(Component.literal("Далее: " + view.nextEffect()).withStyle(ChatFormatting.GREEN));
                    if (deviceLocked) {
                        lines.add(
                                Component.literal(
                                                "✖ Подключите к сети: "
                                                        + UpgradeDeviceHub.requirementHint(hovered.attribute()))
                                        .withStyle(ChatFormatting.RED));
                    } else {
                        lines.add(
                                Component.literal(
                                                view.affordable()
                                                        ? "✔ Хватает ресурсов — нажмите для улучшения"
                                                        : "Нажмите, чтобы посмотреть стоимость")
                                        .withStyle(
                                                view.affordable() ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY));
                    }
                } else {
                    lines.add(Component.literal("★ Максимальный уровень достигнут").withStyle(ChatFormatting.GOLD));
                }
            } else {
                UpgradeTreeLayout.HubNode hoveredHub = UpgradeTreeLayout.hubAtWorld(wx, wy);
                if (hoveredHub != null) {
                    addHubTooltipLines(lines, hoveredHub.hub(), snapshot);
                }
            }
        } else if (selected != null && isInside(x, y, dx, DETAIL_Y, DETAIL_WIDTH, viewH)) {
            var attributeView = getAttributeView(selected);
            if (attributeView != null) {
                if (attributeView.level() < attributeView.maximum() && isInside(x, y, cx, COST_Y, cw, costViewH)) {
                    int i = costOffset + (y - COST_Y) / COST_STEP;
                    if (i < attributeView.costs().size()) {
                        var cost = attributeView.costs().get(i);
                        lines.add(cost.item().getHoverName());
                        lines.add(
                                Component.literal(
                                        String.format(
                                                "Сеть + инвентарь: %,d · нужно: %,d",
                                                cost.available(), cost.required())));
                    }
                } else if (attributeView.level() < attributeView.maximum()
                        && isInside(x, y, cx, COST_HEADING_Y, cw, COST_Y - COST_HEADING_Y)) {
                    lines.add(Component.literal("Стоимость уровня " + (attributeView.level() + 1) + ": есть / нужно"));
                    lines.add(Component.literal("Колёсико над списком прокручивает ресурсы."));
                    for (var cost : attributeView.costs()) {
                        lines.add(
                                cost.item()
                                        .getHoverName()
                                        .copy()
                                        .append(": " + cost.available() + " / " + cost.required()));
                    }
                } else if (isInside(
                        x, y, cx, DETAIL_Y + 2, closeButtonX(panelWidth) - cx - 2, ATTRIBUTE_HEADING_TOOLTIP_HEIGHT)) {
                    lines.add(Component.literal(selected.label()));
                    lines.add(Component.literal(selected.description()));
                    lines.add(Component.literal("Уровень: " + attributeView.level() + " / " + attributeView.maximum()));
                } else if (isInside(x, y, cx, CURRENT_EFFECT_TOOLTIP_Y, cw, EFFECT_TOOLTIP_HEIGHT)) {
                    lines.add(Component.literal(attributeView.currentEffect()));
                } else if (isInside(x, y, cx, NEXT_EFFECT_TOOLTIP_Y, cw, EFFECT_TOOLTIP_HEIGHT)) {
                    lines.add(Component.literal(attributeView.nextEffect()));
                } else if (purchaseButton != null && purchaseButton.isHovered()) {
                    lines.add(Component.literal(attributeView.availability()));
                }
            }
        } else if (isInside(
                x, y, OUTER_PADDING, NETWORK_TOOLTIP_Y, panelWidth - 2 * OUTER_PADDING, NETWORK_TOOLTIP_HEIGHT)) {
            lines.add(Component.literal(String.format("Буфер: %,d / %,d FE", snapshot.energy(), snapshot.capacity())));
            lines.add(Component.literal("Устройств: " + snapshot.nodes() + " · Расход: " + snapshot.drain() + " FE/т"));
            if (!serverMessage.isEmpty()) {
                lines.add(Component.literal(serverMessage));
            }
        }

        if (!lines.isEmpty()) {
            int maxWidth = Math.max(TOOLTIP_MIN_WIDTH, Math.min(TOOLTIP_MAX_WIDTH, width - TOOLTIP_SCREEN_PADDING));
            graphics.setTooltipForNextFrame(
                    font, lines.stream().flatMap(line -> font.split(line, maxWidth).stream()).toList(), mouseX, mouseY);
        }
    }

    private void addHubTooltipLines(List<Component> lines, UpgradeDeviceHub hub, ControllerSnapshotPayload snapshot) {
        if (hub == UpgradeDeviceHub.CONTROLLER) {
            int acquired = 0;
            int totalMax = 0;
            for (var view : snapshot.attributes()) {
                acquired += view.level();
                totalMax += view.maximum();
            }
            lines.add(Component.literal("Ядро контроллера сети").withStyle(ChatFormatting.GOLD));
            lines.add(
                    Component.literal("Изучено уровней: " + acquired + " / " + totalMax)
                            .withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal(hub.description()).withStyle(ChatFormatting.GRAY));
            lines.add(Component.literal("Нажмите, чтобы открыть улучшения ядра.").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        int count = snapshot.hubCount(hub);
        lines.add(Component.literal(hub.label()).withStyle(count > 0 ? ChatFormatting.AQUA : ChatFormatting.RED));
        lines.add(
                Component.literal(count > 0 ? "Подключено к сети: " + count + " шт." : "Не подключено к сети (×0)")
                        .withStyle(count > 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
        lines.add(Component.literal(hub.description()).withStyle(ChatFormatting.GRAY));
        if (count == 0 && !UpgradeTreeLayout.attributesOfHub(hub).isEmpty()) {
            lines.add(
                    Component.literal("Подключите хотя бы 1 блок к сети, чтобы открыть улучшения этой ветки.")
                            .withStyle(ChatFormatting.YELLOW));
        }
        lines.add(Component.literal("Нажмите для подробностей.").withStyle(ChatFormatting.DARK_GRAY));
    }

    private static int withAlpha(int rgbColor, int alpha) {
        return (alpha << 24) | (rgbColor & 0x00FFFFFF);
    }

    private void fillPanel(GuiGraphicsExtractor graphics, int x, int y, int panelWidth, int panelHeight, int color) {
        graphics.fill(leftPos + x, topPos + y, leftPos + x + panelWidth, topPos + y + panelHeight, color);
    }

    private void drawOutline(GuiGraphicsExtractor graphics, int x, int y, int panelWidth, int panelHeight, int color) {
        graphics.outline(leftPos + x, topPos + y, panelWidth, panelHeight, color);
    }

    private void drawLabel(GuiGraphicsExtractor graphics, String value, int x, int y, int maximumWidth, int color) {
        graphics.text(font, Component.literal(truncateText(value, maximumWidth)), x, y, color, false);
    }

    private void drawRightAlignedLabel(
            GuiGraphicsExtractor graphics, String value, int end, int y, int maximumWidth, int color) {
        String text = truncateText(value, maximumWidth);
        graphics.text(font, Component.literal(text), end - font.width(text), y, color, false);
    }

    private String truncateText(String value, int maximumWidth) {
        return font.width(value) <= maximumWidth
                ? value
                : font.plainSubstrByWidth(value, Math.max(0, maximumWidth - font.width("…"))) + "…";
    }

    private static boolean isInside(int x, int y, int rx, int ry, int rectWidth, int rectHeight) {
        return x >= rx && y >= ry && x < rx + rectWidth && y < ry + rectHeight;
    }

    private static String formatCount(int count) {
        if (count >= MILLION) {
            return String.format(Locale.ROOT, "%.1fM", count / (double) MILLION);
        }
        if (count >= THOUSAND) {
            return String.format(Locale.ROOT, "%.1fk", count / (double) THOUSAND);
        }
        return Integer.toString(count);
    }
}
