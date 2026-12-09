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
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentView;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Unified radial upgrade tree screen inspired by classic single-map Minecraft achievement trees. All upgrade branches
 * radiate outward from the central Controller Core; left-drag pans, mouse wheel zooms, minimap jumps, and clicking any
 * node opens the live server-authoritative Upgrade Inspector panel beside the tree.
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
    private static final int PAYMENT_HINT_COLOR = 0xFF8FA0B2;

    // Achievement frame & conduit colors
    private static final int CONDUIT_OUTLINE = 0xFF0A0D12;
    private static final int CONDUIT_LOCKED = 0xFF3A4454;
    private static final int CONDUIT_MAXED = 0xFFF0C44A;
    private static final int FRAME_LOCKED_BG = 0xFF202631;
    private static final int FRAME_LOCKED_BORDER = 0xFF5A6678;
    private static final int FRAME_PROGRESS_BG = 0xFF1A2A36;
    private static final int FRAME_MAXED_BG = 0xFF3B2D12;
    private static final int FRAME_MAXED_BORDER = 0xFFF2C84B;
    private static final int FRAME_MAXED_HIGHLIGHT = 0xFFFFF0A0;
    private static final int CORE_BG = 0xFF1A2430;
    private static final int CORE_OUTER = 0xFFE8B84B;
    private static final int CORE_INNER = 0xFF5CEBFF;
    private static final int AFFORDABLE_PIP = 0xFF46F090;

    private static final int SERVER_MESSAGE_DURATION_TICKS = 100;
    private static final int NETWORK_ACTIVE_STATUS = 1;
    private static final int NETWORK_CONFLICT_STATUS = 2;
    private static final int THOUSAND = 1_000;
    private static final int MILLION = 1_000_000;
    private static final double DRAG_THRESHOLD_SQ = 12.0;

    private double panX = UpgradeTreeLayout.CORE_X;
    private double panY = UpgradeTreeLayout.CORE_Y;
    private float zoom = UpgradeTreeLayout.DEFAULT_ZOOM;
    private boolean pointerDownInTree;
    private boolean draggedTree;
    private boolean draggingMinimap;
    private double pressMouseX;
    private double pressMouseY;

    private DevelopmentAttribute selected;
    private int costOffset;
    private DevelopmentAttribute costAttribute;
    private int costLevel = -1;
    private List<DevelopmentView.Cost> displayedCosts = List.of();

    private int messageTicksRemaining;
    private String serverMessage = "";
    private DarkButton purchaseButton;
    private DarkButton closeInspectorButton;

    public ControllerScreen(ControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, ControllerLayout.WIDTH, ControllerLayout.HEIGHT);
    }

    @Override
    protected void init() {
        super.init();
        if (menu.isWireless()) {
            leftPos = WirelessTerminalTabs.centeredLeft(width, imageWidth);
            WirelessTerminalTabs.add(
                    button -> addRenderableWidget(button),
                    menu.containerId,
                    leftPos + imageWidth,
                    topPos,
                    imageHeight,
                    5,
                    menu.getTerminalData(),
                    ControllerMenu.WIRELESS_MODE_BUTTON_BASE);
        }
        pointerDownInTree = false;
        draggedTree = false;
        draggingMinimap = false;

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("Центр"),
                                ignored -> {
                                    panX = UpgradeTreeLayout.CORE_X;
                                    panY = UpgradeTreeLayout.CORE_Y;
                                    zoom = UpgradeTreeLayout.DEFAULT_ZOOM;
                                })
                        .bounds(
                                leftPos + CENTER_BUTTON_X,
                                topPos + CENTER_BUTTON_Y,
                                CENTER_BUTTON_WIDTH,
                                CENTER_BUTTON_HEIGHT)
                        .build());

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("Фильтры сети"),
                                ignored -> sendMenuAction(ControllerMenu.FILTERS_BUTTON))
                        .bounds(
                                leftPos + FILTER_BUTTON_X,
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
                                            updateButtons();
                                        })
                                .bounds(
                                        leftPos + CLOSE_BUTTON_X,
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
                                .bounds(leftPos + CONTENT_X, topPos + BUTTON_Y, CONTENT_WIDTH, BUTTON_HEIGHT)
                                .build());
        updateButtons();
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return super.hasClickedOutside(mouseX, mouseY, left, top)
                && (!menu.isWireless()
                        || !WirelessTerminalTabs.containsColumn(mouseX, mouseY, left + imageWidth, top, imageHeight));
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

    private void updateButtons() {
        synchronizeCostViewport();
        if (purchaseButton == null) {
            return;
        }
        boolean inspectorOpen = selected != null;
        purchaseButton.visible = inspectorOpen;
        closeInspectorButton.visible = inspectorOpen;
        var attributeView = getAttributeView(selected);
        purchaseButton.active =
                attributeView != null && attributeView.affordable() && attributeView.level() < attributeView.maximum();
        purchaseButton.setMessage(Component.literal(purchaseButtonLabel(attributeView)));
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
        costOffset = Math.clamp(costOffset, 0, Math.max(0, costs.size() - MAX_COST_ROWS));
    }

    private String costHeading(DevelopmentView view) {
        String heading = "Цена · ур. " + (view.level() + 1);
        if (view.costs().size() > MAX_COST_ROWS) {
            heading +=
                    " ("
                            + (costOffset + 1)
                            + "–"
                            + Math.min(view.costs().size(), costOffset + MAX_COST_ROWS)
                            + "/"
                            + view.costs().size()
                            + ")";
        }
        return heading;
    }

    private String purchaseButtonLabel(DevelopmentView attributeView) {
        if (attributeView == null) {
            return "Получение данных…";
        }
        if (attributeView.level() >= attributeView.maximum()) {
            return "Ветка завершена";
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
        if (selected != null) {
            drawInspectorBackdrop(graphics, snapshot);
        }
    }

    private void drawWindowBackground(GuiGraphicsExtractor graphics) {
        graphics.fillGradient(0, 0, width, height, SCREEN_SHADE_TOP, SCREEN_SHADE_BOTTOM);
        fillPanel(graphics, 0, 0, WIDTH, HEIGHT, WINDOW_BACKGROUND);
        drawOutline(graphics, 0, 0, WIDTH, HEIGHT, WINDOW_BORDER);
        fillPanel(graphics, HEADER_INSET, HEADER_INSET, WIDTH - 2 * HEADER_INSET, HEADER_HEIGHT, HEADER_BACKGROUND);
    }

    private void drawEnergyBar(GuiGraphicsExtractor graphics, ControllerSnapshotPayload snapshot) {
        fillPanel(
                graphics,
                OUTER_PADDING,
                ENERGY_BAR_Y,
                WIDTH - 2 * OUTER_PADDING,
                ENERGY_BAR_HEIGHT,
                ENERGY_BAR_BACKGROUND);
        if (snapshot != null && snapshot.capacity() > 0) {
            fillPanel(
                    graphics,
                    OUTER_PADDING,
                    ENERGY_BAR_Y,
                    (int)
                            Math.clamp(
                                    (long) snapshot.energy() * (WIDTH - 2 * OUTER_PADDING) / snapshot.capacity(),
                                    0,
                                    WIDTH - 2 * OUTER_PADDING),
                    ENERGY_BAR_HEIGHT,
                    ENERGY_BAR_FILL);
        }
    }

    private int currentTreeWidth() {
        return treeWidth(selected != null);
    }

    private void drawTreeViewport(
            GuiGraphicsExtractor graphics, ControllerSnapshotPayload snapshot, int mouseX, int mouseY) {
        int viewW = currentTreeWidth();
        int viewLeft = leftPos + TREE_X;
        int viewTop = topPos + TREE_Y;
        int viewRight = viewLeft + viewW;
        int viewBottom = viewTop + TREE_HEIGHT;

        graphics.enableScissor(viewLeft, viewTop, viewRight, viewBottom);
        try {
            drawScrollingTreeBackground(graphics, viewLeft, viewTop, viewW, TREE_HEIGHT);
            if (snapshot != null) {
                double hoverWorldX = UpgradeTreeLayout.screenToWorldX(mouseX, panX, zoom, viewLeft, viewW);
                double hoverWorldY = UpgradeTreeLayout.screenToWorldY(mouseY, panY, zoom, viewTop, TREE_HEIGHT);
                boolean mouseInTree =
                        mouseX >= viewLeft
                                && mouseX < viewRight
                                && mouseY >= viewTop
                                && mouseY < viewBottom
                                && !isInsideMinimap(mouseX - leftPos, mouseY - topPos)
                                && !isInsideZoomControls(mouseX - leftPos, mouseY - topPos, viewW);
                UpgradeTreeLayout.Node hoveredNode =
                        mouseInTree ? UpgradeTreeLayout.nodeAtWorld(hoverWorldX, hoverWorldY) : null;
                boolean hoveredCore =
                        mouseInTree && hoveredNode == null && UpgradeTreeLayout.isCoreAtWorld(hoverWorldX, hoverWorldY);

                graphics.pose().pushMatrix();
                graphics.pose().translate((float) (viewLeft + viewW / 2.0), (float) (viewTop + TREE_HEIGHT / 2.0));
                graphics.pose().scale(zoom, zoom);
                graphics.pose().translate((float) -panX, (float) -panY);

                drawSectorLabels(graphics);
                drawTreeConnections(graphics, snapshot);
                drawCoreNode(graphics, hoveredCore);
                for (UpgradeTreeLayout.Node node : UpgradeTreeLayout.nodes()) {
                    drawUpgradeNode(graphics, node, getAttributeView(node.attribute()), node == hoveredNode);
                }
                graphics.pose().popMatrix();

                drawMinimap(graphics, snapshot, viewLeft, viewTop, viewW);
                drawZoomControls(graphics, viewLeft, viewTop, viewW, mouseX, mouseY);
                if (selected == null) {
                    String hint = "Тяни ЛКМ · Колёсико: масштаб";
                    int hintW = font.width(hint);
                    graphics.fill(viewRight - hintW - 8, viewBottom - 13, viewRight - 3, viewBottom - 3, 0xAA10141B);
                    graphics.text(font, hint, viewRight - hintW - 5, viewBottom - 12, 0xFF8C9CAE, false);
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
        drawOutline(graphics, TREE_X, TREE_Y, viewW, TREE_HEIGHT, TREE_BORDER);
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

    private void drawSectorLabels(GuiGraphicsExtractor graphics) {
        for (UpgradeTreeLayout.SectorLabel label : UpgradeTreeLayout.sectorLabels()) {
            int tw = font.width(label.title());
            int lx = label.x() - tw / 2;
            int ly = label.y() - 4;
            graphics.fill(lx - 4, ly - 2, lx + tw + 4, ly + 10, 0xAA10141C);
            graphics.outline(lx - 4, ly - 2, tw + 8, 12, withAlpha(label.accentColor(), 0x88));
            graphics.text(font, label.title(), lx, ly, label.accentColor(), false);
        }
    }

    private void drawTreeConnections(GuiGraphicsExtractor graphics, ControllerSnapshotPayload snapshot) {
        // First pass: dark outer casings (classic Minecraft achievement pipe outline)
        for (UpgradeTreeLayout.Node node : UpgradeTreeLayout.nodes()) {
            boolean fromCore = node.parent() == null;
            int px = fromCore ? UpgradeTreeLayout.CORE_X : UpgradeTreeLayout.nodeOf(node.parent()).x();
            int py = fromCore ? UpgradeTreeLayout.CORE_Y : UpgradeTreeLayout.nodeOf(node.parent()).y();
            drawConduit(graphics, px, py, node.x(), node.y(), fromCore, 5, CONDUIT_OUTLINE);
        }
        // Second pass: colored inner conduits ordered locked -> in-progress -> maxed so unlocked lines stay prominent.
        for (int tier = 0; tier < 3; tier++) {
            for (UpgradeTreeLayout.Node node : UpgradeTreeLayout.nodes()) {
                var view = snapshot.attributes().get(node.attribute().ordinal());
                int nodeTier = view.level() >= view.maximum() ? 2 : view.level() > 0 ? 1 : 0;
                if (nodeTier != tier) {
                    continue;
                }
                boolean fromCore = node.parent() == null;
                int px = fromCore ? UpgradeTreeLayout.CORE_X : UpgradeTreeLayout.nodeOf(node.parent()).x();
                int py = fromCore ? UpgradeTreeLayout.CORE_Y : UpgradeTreeLayout.nodeOf(node.parent()).y();
                int innerColor = tier == 2 ? CONDUIT_MAXED : tier == 1 ? node.accentColor() : CONDUIT_LOCKED;
                drawConduit(graphics, px, py, node.x(), node.y(), fromCore, 3, innerColor);
                if (tier > 0) {
                    drawConduit(graphics, px, py, node.x(), node.y(), fromCore, 1, 0x55FFFFFF);
                }
            }
        }
    }

    private void drawConduit(
            GuiGraphicsExtractor graphics,
            int x1,
            int y1,
            int x2,
            int y2,
            boolean radialSpoke,
            int thickness,
            int color) {
        int half = thickness / 2;
        if (x1 == x2 || y1 == y2) {
            drawOrthogonalSegment(graphics, x1, y1, x2, y2, half, thickness, color);
            return;
        }
        // Octilinear 45-degree radial spokes from the central Controller Core prevent corridor crossings.
        if (radialSpoke && Math.abs(x2 - x1) >= 40 && Math.abs(y2 - y1) >= 40) {
            int diag = Math.min(Math.abs(x2 - x1), Math.abs(y2 - y1));
            int sx = Integer.compare(x2, x1);
            int sy = Integer.compare(y2, y1);
            int kneeX = x1 + sx * diag;
            int kneeY = y1 + sy * diag;
            drawDiagonal45Segment(graphics, x1, y1, kneeX, kneeY, half, thickness, color);
            drawOrthogonalSegment(graphics, kneeX, kneeY, x2, y2, half, thickness, color);
            return;
        }
        if (Math.abs(x2 - x1) >= Math.abs(y2 - y1)) {
            int midX = (x1 + x2) / 2;
            drawOrthogonalSegment(graphics, x1, y1, midX, y1, half, thickness, color);
            drawOrthogonalSegment(graphics, midX, y1, midX, y2, half, thickness, color);
            drawOrthogonalSegment(graphics, midX, y2, x2, y2, half, thickness, color);
        } else {
            int midY = (y1 + y2) / 2;
            drawOrthogonalSegment(graphics, x1, y1, x1, midY, half, thickness, color);
            drawOrthogonalSegment(graphics, x1, midY, x2, midY, half, thickness, color);
            drawOrthogonalSegment(graphics, x2, midY, x2, y2, half, thickness, color);
        }
    }

    private void drawDiagonal45Segment(
            GuiGraphicsExtractor graphics, int x1, int y1, int x2, int y2, int half, int thickness, int color) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        int sx = Integer.compare(x2, x1);
        int sy = Integer.compare(y2, y1);
        for (int i = 0; i <= steps; i++) {
            int cx = x1 + sx * i;
            int cy = y1 + sy * i;
            graphics.fill(cx - half, cy - half, cx - half + thickness, cy - half + thickness, color);
        }
    }

    private void drawOrthogonalSegment(
            GuiGraphicsExtractor graphics, int x1, int y1, int x2, int y2, int half, int thickness, int color) {
        int minX = Math.min(x1, x2) - half;
        int minY = Math.min(y1, y2) - half;
        int maxX = Math.max(x1, x2) - half + thickness;
        int maxY = Math.max(y1, y2) - half + thickness;
        graphics.fill(minX, minY, maxX, maxY, color);
    }

    private void drawCoreNode(GuiGraphicsExtractor graphics, boolean hovered) {
        int half = UpgradeTreeLayout.CORE_SIZE / 2;
        int x = UpgradeTreeLayout.CORE_X - half;
        int y = UpgradeTreeLayout.CORE_Y - half;
        int size = UpgradeTreeLayout.CORE_SIZE;

        // Ornate central Master Controller hub frame
        graphics.fill(x - 2, y - 2, x + size + 2, y + size + 2, CONDUIT_OUTLINE);
        graphics.fill(x, y, x + size, y + size, CORE_BG);
        graphics.outline(x - 1, y - 1, size + 2, size + 2, hovered ? 0xFFFFFFFF : CORE_OUTER);
        graphics.outline(x + 1, y + 1, size - 2, size - 2, CORE_INNER);
        // Corner gold diamond studs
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

    private void drawUpgradeNode(
            GuiGraphicsExtractor graphics, UpgradeTreeLayout.Node node, DevelopmentView view, boolean hovered) {
        int half = UpgradeTreeLayout.NODE_SIZE / 2;
        int x = node.x() - half;
        int y = node.y() - half;
        int size = UpgradeTreeLayout.NODE_SIZE;
        boolean isSelected = node.attribute() == selected;
        boolean maxed = view.level() >= view.maximum();
        boolean started = view.level() > 0;

        // Selection ring behind frame
        if (isSelected) {
            graphics.fill(x - 3, y - 3, x + size + 3, y + size + 3, 0xFF88F2FF);
        }

        // Classic Minecraft achievement frame casing
        graphics.fill(x - 1, y - 1, x + size + 1, y + size + 1, CONDUIT_OUTLINE);
        if (maxed) {
            // Fancy notched gold "Challenge" achievement frame
            graphics.fill(x, y, x + size, y + size, FRAME_MAXED_BG);
            graphics.outline(x, y, size, size, hovered ? 0xFFFFFFFF : FRAME_MAXED_BORDER);
            graphics.fill(x + 1, y + 1, x + size - 1, y + 2, FRAME_MAXED_HIGHLIGHT);
            graphics.fill(x + 1, y + 1, x + 2, y + size - 1, FRAME_MAXED_HIGHLIGHT);
            drawCornerStuds(graphics, x - 1, y - 1, size + 2, FRAME_MAXED_HIGHLIGHT);
        } else if (started) {
            // Goal/Progress frame tinted with branch accent
            graphics.fill(x, y, x + size, y + size, FRAME_PROGRESS_BG);
            graphics.outline(x, y, size, size, hovered ? 0xFFFFFFFF : node.accentColor());
            graphics.fill(x + 1, y + 1, x + size - 1, y + 2, 0x44FFFFFF);
        } else {
            // Standard stone-iron unstarted achievement frame
            graphics.fill(x, y, x + size, y + size, FRAME_LOCKED_BG);
            graphics.outline(x, y, size, size, hovered ? 0xFFCFDCEB : FRAME_LOCKED_BORDER);
            graphics.fill(x + 1, y + 1, x + size - 1, y + 2, 0x22FFFFFF);
            graphics.fill(x + 1, y + size - 2, x + size - 1, y + size - 1, 0x44000000);
        }

        // Bespoke 16x16 Minecraft-style pixel-art icon
        int iconTint = started || hovered || isSelected ? 0xFFFFFFFF : 0xFFD2DBE6;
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

        // Miniature progress strip along inner bottom edge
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

        // Affordable pulsing green badge in top-right corner
        if (!maxed && view.affordable()) {
            int px = x + size - 4;
            int py = y - 1;
            graphics.fill(px - 1, py - 1, px + 5, py + 5, CONDUIT_OUTLINE);
            graphics.fill(px, py, px + 4, py + 4, AFFORDABLE_PIP);
            graphics.fill(px + 1, py + 1, px + 3, py + 3, 0xFFFFFFFF);
        }

        // Compact level badge centered under the frame
        String badge = view.level() + "/" + view.maximum();
        int bw = font.width(badge);
        int bx = node.x() - bw / 2;
        int by = y + size + 2;
        graphics.fill(bx - 2, by - 1, bx + bw + 2, by + 8, 0xCC10141B);
        int badgeColor = maxed ? FRAME_MAXED_HIGHLIGHT : started ? 0xFFE6F2FA : 0xFF8C99A8;
        graphics.text(font, badge, bx, by, badgeColor, false);
    }

    private void drawCornerStuds(GuiGraphicsExtractor graphics, int x, int y, int size, int color) {
        graphics.fill(x, y, x + 2, y + 2, color);
        graphics.fill(x + size - 2, y, x + size, y + 2, color);
        graphics.fill(x, y + size - 2, x + 2, y + size, color);
        graphics.fill(x + size - 2, y + size - 2, x + size, y + size, color);
    }

    private void drawMinimap(
            GuiGraphicsExtractor graphics, ControllerSnapshotPayload snapshot, int viewLeft, int viewTop, int viewW) {
        int mx = viewLeft + MINIMAP_MARGIN;
        int my = viewTop + TREE_HEIGHT - MINIMAP_HEIGHT - MINIMAP_MARGIN;
        graphics.fill(mx, my, mx + MINIMAP_WIDTH, my + MINIMAP_HEIGHT, 0xCC0D1118);
        graphics.outline(mx, my, MINIMAP_WIDTH, MINIMAP_HEIGHT, 0xFF475569);

        double spanX = UpgradeTreeLayout.WORLD_MAX_X - UpgradeTreeLayout.WORLD_MIN_X;
        double spanY = UpgradeTreeLayout.WORLD_MAX_Y - UpgradeTreeLayout.WORLD_MIN_Y;
        int innerW = MINIMAP_WIDTH - 4;
        int innerH = MINIMAP_HEIGHT - 4;

        // Center core dot
        int coreDotX =
                mx + 2 + (int) Math.round((UpgradeTreeLayout.CORE_X - UpgradeTreeLayout.WORLD_MIN_X) / spanX * innerW);
        int coreDotY =
                my + 2 + (int) Math.round((UpgradeTreeLayout.CORE_Y - UpgradeTreeLayout.WORLD_MIN_Y) / spanY * innerH);
        graphics.fill(coreDotX - 1, coreDotY - 1, coreDotX + 2, coreDotY + 2, CORE_INNER);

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
        double visTop = UpgradeTreeLayout.screenToWorldY(viewTop, panY, zoom, viewTop, TREE_HEIGHT);
        double visBottom = UpgradeTreeLayout.screenToWorldY(viewTop + TREE_HEIGHT, panY, zoom, viewTop, TREE_HEIGHT);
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

    private void drawInspectorBackdrop(GuiGraphicsExtractor graphics, ControllerSnapshotPayload snapshot) {
        fillPanel(graphics, DETAIL_X, DETAIL_Y, DETAIL_WIDTH, DETAIL_HEIGHT, DETAIL_BACKGROUND);
        drawOutline(graphics, DETAIL_X, DETAIL_Y, DETAIL_WIDTH, DETAIL_HEIGHT, DETAIL_BORDER);
        UpgradeTreeLayout.Node node = UpgradeTreeLayout.nodeOf(selected);
        if (node != null) {
            fillPanel(graphics, DETAIL_X + 1, DETAIL_Y + 1, DETAIL_WIDTH - 2, 2, node.accentColor());
            // Framed icon socket
            fillPanel(graphics, INSPECTOR_ICON_X - 1, INSPECTOR_ICON_Y - 1, 18, 18, 0xFF11151C);
            drawOutline(graphics, INSPECTOR_ICON_X - 1, INSPECTOR_ICON_Y - 1, 18, 18, node.accentColor());
            graphics.blit(
                    RenderPipelines.GUI_TEXTURED,
                    node.icon(),
                    leftPos + INSPECTOR_ICON_X,
                    topPos + INSPECTOR_ICON_Y,
                    0.0f,
                    0.0f,
                    16,
                    16,
                    16,
                    16);
        }
        if (snapshot == null) {
            return;
        }
        drawCostRows(graphics);
    }

    private void drawCostRows(GuiGraphicsExtractor graphics) {
        synchronizeCostViewport();
        fillPanel(graphics, CONTENT_X, EFFECT_DIVIDER_Y, CONTENT_WIDTH, 1, EFFECT_DIVIDER_COLOR);
        var attributeView = getAttributeView(selected);
        if (attributeView == null || attributeView.level() >= attributeView.maximum()) {
            return;
        }
        for (int i = 0; i < MAX_COST_ROWS && costOffset + i < attributeView.costs().size(); i++) {
            var cost = attributeView.costs().get(costOffset + i);
            int y = costY(i);
            fillPanel(graphics, CONTENT_X, y, CONTENT_WIDTH, COST_HEIGHT, COST_ROW_BACKGROUND);
            fillPanel(
                    graphics,
                    CONTENT_X,
                    y,
                    SELECTION_MARKER_WIDTH,
                    COST_HEIGHT,
                    cost.available() >= cost.required() ? AVAILABLE_COST_MARKER : MISSING_COST_MARKER);
            graphics.item(cost.item(), leftPos + CONTENT_X + COST_ICON_X_PADDING, topPos + y + COST_ICON_Y_PADDING);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawLabel(
                graphics,
                "Контроллер · Древо развития",
                OUTER_PADDING,
                TITLE_Y,
                CENTER_BUTTON_X - 2 * OUTER_PADDING,
                HEADING_COLOR);
        var snapshot = menu.getSnapshot();
        if (snapshot == null) {
            drawLabel(
                    graphics,
                    "Получение данных сети…",
                    TREE_X + 12,
                    LOADING_LABEL_Y,
                    TREE_FULL_WIDTH - 24,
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
                ENERGY_LABEL_WIDTH,
                ENERGY_TEXT_COLOR);
        drawLabel(
                graphics,
                messageTicksRemaining > 0 ? serverMessage : snapshot.nodes() + " устр. · " + snapshot.drain() + " FE/т",
                ENERGY_LABEL_X,
                NETWORK_DETAILS_Y,
                WIDTH - ENERGY_LABEL_X - OUTER_PADDING,
                messageTicksRemaining > 0 ? SERVER_MESSAGE_COLOR : NETWORK_DETAILS_COLOR);

        int acquired = 0;
        int totalMax = 0;
        for (var view : snapshot.attributes()) {
            acquired += view.level();
            totalMax += view.maximum();
        }
        drawRightAlignedLabel(
                graphics, "Ур: " + acquired + "/" + totalMax, WIDTH - OUTER_PADDING, ENERGY_LABEL_Y, 96, HEADING_COLOR);

        if (selected == null) {
            return;
        }
        var attributeView = getAttributeView(selected);
        if (attributeView == null) {
            return;
        }
        drawLabel(
                graphics,
                selected.label(),
                ATTRIBUTE_HEADING_X,
                ATTRIBUTE_HEADING_Y,
                CLOSE_BUTTON_X - ATTRIBUTE_HEADING_X - 3,
                HEADING_COLOR);
        drawLabel(
                graphics,
                "Уровень " + attributeView.level() + " / " + attributeView.maximum(),
                ATTRIBUTE_HEADING_X,
                ATTRIBUTE_LEVEL_Y,
                CLOSE_BUTTON_X - ATTRIBUTE_HEADING_X - 3,
                attributeView.level() >= attributeView.maximum() ? FRAME_MAXED_HIGHLIGHT : NETWORK_DETAILS_COLOR);

        drawLabel(graphics, "Сейчас", CONTENT_X, CURRENT_EFFECT_Y, EFFECT_CAPTION_WIDTH, EFFECT_CAPTION_COLOR);
        drawLabel(
                graphics,
                attributeView.currentEffect(),
                CONTENT_X + EFFECT_VALUE_OFFSET,
                CURRENT_EFFECT_Y,
                CONTENT_WIDTH - EFFECT_VALUE_OFFSET,
                CURRENT_EFFECT_COLOR);
        drawLabel(graphics, "После", CONTENT_X, NEXT_EFFECT_Y, EFFECT_CAPTION_WIDTH, EFFECT_CAPTION_COLOR);
        drawLabel(
                graphics,
                attributeView.nextEffect(),
                CONTENT_X + EFFECT_VALUE_OFFSET,
                NEXT_EFFECT_Y,
                CONTENT_WIDTH - EFFECT_VALUE_OFFSET,
                NEXT_EFFECT_COLOR);

        if (attributeView.level() >= attributeView.maximum()) {
            drawLabel(
                    graphics,
                    "Все уровни ветки изучены.",
                    CONTENT_X,
                    COMPLETED_LABEL_Y,
                    CONTENT_WIDTH,
                    NEXT_EFFECT_COLOR);
            return;
        }
        drawLabel(
                graphics,
                costHeading(attributeView),
                CONTENT_X,
                COST_HEADING_Y,
                CONTENT_WIDTH - COST_COUNTER_HEADING_RESERVED_WIDTH,
                COST_HEADING_COLOR);
        drawRightAlignedLabel(
                graphics,
                "Есть / нужно",
                CONTENT_X + CONTENT_WIDTH,
                COST_HEADING_Y,
                COST_COUNTER_HEADING_WIDTH,
                COST_HEADING_COLOR);
        for (int i = 0; i < MAX_COST_ROWS && costOffset + i < attributeView.costs().size(); i++) {
            var cost = attributeView.costs().get(costOffset + i);
            int y = costY(i) + COST_TEXT_Y_PADDING;
            drawLabel(
                    graphics,
                    cost.item().getHoverName().getString(),
                    CONTENT_X + COST_NAME_INSET,
                    y,
                    CONTENT_WIDTH - COST_NAME_RESERVED_WIDTH,
                    COST_NAME_COLOR);
            drawRightAlignedLabel(
                    graphics,
                    formatCount(cost.available()) + " / " + formatCount(cost.required()),
                    CONTENT_X + CONTENT_WIDTH - COST_COUNTER_RIGHT_PADDING,
                    y,
                    COST_COUNTER_WIDTH,
                    cost.available() >= cost.required() ? NEXT_EFFECT_COLOR : MISSING_COST_TEXT);
        }
        if (attributeView.costs().size() < MAX_COST_ROWS) {
            drawLabel(
                    graphics,
                    "Оплата из сети и инвентаря.",
                    CONTENT_X,
                    Math.max(PAYMENT_HINT_MIN_Y, costY(attributeView.costs().size()) + COST_TEXT_Y_PADDING),
                    CONTENT_WIDTH,
                    PAYMENT_HINT_COLOR);
        }
    }

    private boolean isInsideMinimap(int localX, int localY) {
        int mx = TREE_X + MINIMAP_MARGIN;
        int my = TREE_Y + TREE_HEIGHT - MINIMAP_HEIGHT - MINIMAP_MARGIN;
        return isInside(localX, localY, mx, my, MINIMAP_WIDTH, MINIMAP_HEIGHT);
    }

    private boolean isInsideZoomControls(int localX, int localY, int viewW) {
        int bx = TREE_X + viewW - 56;
        int by = TREE_Y + 4;
        return isInside(localX, localY, bx, by, 53, 12);
    }

    private void jumpPanToMinimap(double mouseX, double mouseY) {
        int mx = leftPos + TREE_X + MINIMAP_MARGIN + 2;
        int my = topPos + TREE_Y + TREE_HEIGHT - MINIMAP_HEIGHT - MINIMAP_MARGIN + 2;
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

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (event.button() == GLFW_MOUSE_BUTTON_LEFT && menu.getSnapshot() != null) {
            int localX = (int) event.x() - leftPos;
            int localY = (int) event.y() - topPos;
            int viewW = currentTreeWidth();

            if (isInside(localX, localY, TREE_X, TREE_Y, viewW, TREE_HEIGHT)) {
                // Zoom controls [- / +]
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
                // Minimap jump / drag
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
                    double wx = UpgradeTreeLayout.screenToWorldX(event.x(), panX, zoom, leftPos + TREE_X, viewW);
                    double wy = UpgradeTreeLayout.screenToWorldY(event.y(), panY, zoom, topPos + TREE_Y, TREE_HEIGHT);
                    UpgradeTreeLayout.Node hit = UpgradeTreeLayout.nodeAtWorld(wx, wy);
                    if (hit != null) {
                        selected = hit.attribute();
                        // Keep selected node nicely centered in the split left tree view
                        panX = UpgradeTreeLayout.clampPanX(hit.x());
                        panY = UpgradeTreeLayout.clampPanY(hit.y());
                        updateButtons();
                    } else if (UpgradeTreeLayout.isCoreAtWorld(wx, wy)) {
                        panX = UpgradeTreeLayout.CORE_X;
                        panY = UpgradeTreeLayout.CORE_Y;
                        selected = null;
                        updateButtons();
                    } else if (selected != null) {
                        selected = null;
                        updateButtons();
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
        if (scrollY != 0
                && selected != null
                && isInside(localX, localY, CONTENT_X, COST_Y, CONTENT_WIDTH, COST_VIEW_HEIGHT)) {
            costOffset =
                    Math.clamp(
                            costOffset + (scrollY < 0 ? 1 : -1), 0, Math.max(0, displayedCosts.size() - MAX_COST_ROWS));
            return true;
        }
        int viewW = currentTreeWidth();
        if (scrollY != 0 && isInside(localX, localY, TREE_X, TREE_Y, viewW, TREE_HEIGHT)) {
            float previousZoom = zoom;
            float nextZoom =
                    UpgradeTreeLayout.clampZoom(
                            zoom + (scrollY > 0 ? UpgradeTreeLayout.ZOOM_STEP : -UpgradeTreeLayout.ZOOM_STEP));
            if (nextZoom != previousZoom) {
                // Zoom smoothly toward cursor position on the tree map
                double beforeX = UpgradeTreeLayout.screenToWorldX(mouseX, panX, previousZoom, leftPos + TREE_X, viewW);
                double beforeY =
                        UpgradeTreeLayout.screenToWorldY(mouseY, panY, previousZoom, topPos + TREE_Y, TREE_HEIGHT);
                zoom = nextZoom;
                double afterX = UpgradeTreeLayout.screenToWorldX(mouseX, panX, zoom, leftPos + TREE_X, viewW);
                double afterY = UpgradeTreeLayout.screenToWorldY(mouseY, panY, zoom, topPos + TREE_Y, TREE_HEIGHT);
                panX = UpgradeTreeLayout.clampPanX(panX + (beforeX - afterX));
                panY = UpgradeTreeLayout.clampPanY(panY + (beforeY - afterY));
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW_KEY_ESCAPE && selected != null) {
            selected = null;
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

        if (isInside(x, y, TREE_X, TREE_Y, viewW, TREE_HEIGHT)
                && !isInsideMinimap(x, y)
                && !isInsideZoomControls(x, y, viewW)) {
            double wx = UpgradeTreeLayout.screenToWorldX(mouseX, panX, zoom, leftPos + TREE_X, viewW);
            double wy = UpgradeTreeLayout.screenToWorldY(mouseY, panY, zoom, topPos + TREE_Y, TREE_HEIGHT);
            UpgradeTreeLayout.Node hovered = UpgradeTreeLayout.nodeAtWorld(wx, wy);
            if (hovered != null) {
                var view = getAttributeView(hovered.attribute());
                boolean maxed = view.level() >= view.maximum();
                lines.add(
                        Component.literal(hovered.attribute().label() + " · " + view.level() + "/" + view.maximum())
                                .withStyle(maxed ? ChatFormatting.GOLD : ChatFormatting.AQUA));
                lines.add(Component.literal("Ветка: " + hovered.section().label()).withStyle(ChatFormatting.DARK_GRAY));
                lines.add(Component.literal(hovered.attribute().description()).withStyle(ChatFormatting.GRAY));
                lines.add(Component.literal("Сейчас: " + view.currentEffect()).withStyle(ChatFormatting.WHITE));
                if (!maxed) {
                    lines.add(Component.literal("Далее: " + view.nextEffect()).withStyle(ChatFormatting.GREEN));
                    lines.add(
                            Component.literal(
                                            view.affordable()
                                                    ? "✔ Хватает ресурсов — нажмите для улучшения"
                                                    : "Нажмите, чтобы посмотреть стоимость")
                                    .withStyle(view.affordable() ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY));
                } else {
                    lines.add(Component.literal("★ Максимальный уровень достигнут").withStyle(ChatFormatting.GOLD));
                }
            } else if (UpgradeTreeLayout.isCoreAtWorld(wx, wy)) {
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
                lines.add(
                        Component.literal("Все ветки развиваются независимо в любом порядке.")
                                .withStyle(ChatFormatting.GRAY));
                lines.add(
                        Component.literal("Нажмите, чтобы отцентрировать карту.").withStyle(ChatFormatting.DARK_GRAY));
            }
        } else if (selected != null && isInside(x, y, DETAIL_X, DETAIL_Y, DETAIL_WIDTH, DETAIL_HEIGHT)) {
            var attributeView = getAttributeView(selected);
            if (attributeView != null) {
                if (attributeView.level() < attributeView.maximum()
                        && isInside(x, y, CONTENT_X, COST_Y, CONTENT_WIDTH, COST_VIEW_HEIGHT)) {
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
                        && isInside(x, y, CONTENT_X, COST_HEADING_Y, CONTENT_WIDTH, COST_Y - COST_HEADING_Y)) {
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
                        x,
                        y,
                        CONTENT_X,
                        DETAIL_Y + 2,
                        CLOSE_BUTTON_X - CONTENT_X - 2,
                        ATTRIBUTE_HEADING_TOOLTIP_HEIGHT)) {
                    lines.add(Component.literal(selected.label()));
                    lines.add(Component.literal(selected.description()));
                    lines.add(Component.literal("Уровень: " + attributeView.level() + " / " + attributeView.maximum()));
                } else if (isInside(x, y, CONTENT_X, CURRENT_EFFECT_TOOLTIP_Y, CONTENT_WIDTH, EFFECT_TOOLTIP_HEIGHT)) {
                    lines.add(Component.literal(attributeView.currentEffect()));
                } else if (isInside(x, y, CONTENT_X, NEXT_EFFECT_TOOLTIP_Y, CONTENT_WIDTH, EFFECT_TOOLTIP_HEIGHT)) {
                    lines.add(Component.literal(attributeView.nextEffect()));
                } else if (purchaseButton != null && purchaseButton.isHovered()) {
                    lines.add(Component.literal(attributeView.availability()));
                }
            }
        } else if (isInside(
                x, y, OUTER_PADDING, NETWORK_TOOLTIP_Y, WIDTH - 2 * OUTER_PADDING, NETWORK_TOOLTIP_HEIGHT)) {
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
