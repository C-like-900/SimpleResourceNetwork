package io.github.c_like_900.simpleresourcenetwork.topology.client;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT;

import com.mojang.blaze3d.platform.InputConstants;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerLayout;
import io.github.c_like_900.simpleresourcenetwork.topology.NetworkTopologySnapshot;
import io.github.c_like_900.simpleresourcenetwork.topology.TopologyFeature;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/**
 * Interactive Blueprint CAD &amp; lightweight 3D Isometric Network Topology screen pushed cleanly as a screen layer
 * over {@code ControllerScreen}. Supports:
 *
 * <ul>
 *   <li><b>2D Чертёж:</b> top-down engineering blueprint with pan/zoom, Y-floor isolation, compass markers, and
 *       vertical-stack cycling so multi-story bases stay crystal clear.
 *   <li><b>3D Вид:</b> smooth left-drag 3D orbit + right-drag pan + scroll zoom with floor drop-pins and depth-sorted
 *       conduit segments at locked 144 FPS.
 *   <li><b>Diagnostics:</b> instant category filters, FE/t heat map, problem filter, live search, and 1-click X-Ray
 *       «Показать в мире» beacon through walls!
 * </ul>
 */
public final class NetworkTopologyScreen extends Screen {
    private static final int BG = 0xFF1D222A;
    private static final int HEADER_BG = 0xFF141921;
    private static final int CANVAS_BG = 0xFF0C1520;
    private static final int CANVAS_BORDER = 0xFF2D4B66;
    private static final int SIDEBAR_BG = 0xFF151A22;
    private static final int BORDER = 0xFF425060;
    private static final int CYAN = 0xFF48E5FF;
    private static final int GOLD = 0xFFF2C84B;
    private static final int TEXT = 0xFFE6EDF5;
    private static final int MUTED = 0xFF8E9EAE;

    private static final int HEADER_H = 22;
    private static final int FILTER_BAR_Y = 24;
    private static final int FILTER_BAR_H = 18;
    private static final int BODY_TOP = 45;
    private static final int ROW_H = 18;
    private static final int INSPECTOR_H = 92;

    // Filter modes
    private static final int FILTER_ALL = 0;
    private static final int FILTER_STORAGE = 1;
    private static final int FILTER_CRAFTING = 2;
    private static final int FILTER_BUS = 3;
    private static final int FILTER_MACHINE = 4;
    private static final int FILTER_HEATMAP = 5;
    private static final int FILTER_PROBLEMS = 6;

    private static final String[] FILTER_LABELS = {"Все", "Хранилища", "Крафт", "Шины", "Машины", "FE/т", "Проблемы"};

    private record HitCircle(NetworkTopologySnapshot.TopologyNode node, int sx, int sy, int radius, int stackCount) {}

    private record ChipRect(int id, int x, int y, int w, int h, String label) {}

    private record Projected3D(
            NetworkTopologySnapshot.TopologyNode node, double sx, double sy, double depth, double floorSy) {}

    private final int controllerContainerId;
    private @Nullable NetworkTopologySnapshot snapshot;
    private String activeDimension = "";
    private boolean mode3D;
    private int filterMode = FILTER_ALL;
    private int selectedFloorY = Integer.MIN_VALUE; // Integer.MIN_VALUE = all floors
    private int selectedNodeId = -1;
    private String searchQuery = "";
    private int listScroll;

    // 2D camera state (in world block coordinates centered on controller)
    private double pan2DX;
    private double pan2DZ;
    private double zoom2D = 18.0; // pixels per block

    // 3D orbit camera state
    private double yaw3D = Math.toRadians(-38.0);
    private double pitch3D = Math.toRadians(30.0);
    private double pan3DX;
    private double pan3DY;
    private double zoom3D = 16.0; // pixels per block

    private boolean draggingCanvas;
    private int dragButton;
    private double dragStartX;
    private double dragStartY;
    private boolean didDrag;

    // Derived layout
    private int panelW;
    private int panelH;
    private int left;
    private int top;
    private int sidebarW;
    private int canvasX;
    private int canvasY;
    private int canvasW;
    private int canvasH;
    private int sidebarX;
    private int listY;
    private int listH;

    // Cached interactive rects rebuilt each frame
    private final List<HitCircle> renderedHits = new ArrayList<>();
    private final List<ChipRect> filterChips = new ArrayList<>();
    private final List<ChipRect> floorChips = new ArrayList<>();
    private final List<ChipRect> dimChips = new ArrayList<>();
    private final Map<String, ItemStack> iconCache = new HashMap<>();

    private EditBox searchBox;
    private DarkButton locateButton;

    public NetworkTopologyScreen(int controllerContainerId) {
        super(Component.literal("Схема сети"));
        this.controllerContainerId = controllerContainerId;
    }

    /** Opens the Network Topology Blueprint cleanly as a layer over ControllerScreen without closing the menu. */
    public static void openFromController(int controllerContainerId) {
        Minecraft mc = Minecraft.getInstance();
        NetworkTopologyScreen screen = new NetworkTopologyScreen(controllerContainerId);
        mc.gui.pushScreenLayer(screen);
        ClientPacketDistributor.sendToServer(new TopologyFeature.RequestTopologyPayload(controllerContainerId));
    }

    /** Receives the server's on-demand topology snapshot if this screen is currently open. */
    public static void receiveSnapshot(NetworkTopologySnapshot incoming) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof NetworkTopologyScreen screen
                && screen.controllerContainerId == incoming.containerId()) {
            screen.applySnapshot(incoming);
        }
    }

    public void applySnapshot(NetworkTopologySnapshot incoming) {
        boolean firstLoad = this.snapshot == null;
        this.snapshot = incoming;
        if (activeDimension.isEmpty() || !incoming.dimensions().contains(activeDimension)) {
            activeDimension = incoming.controllerDimension();
        }
        if (firstLoad) {
            if (!incoming.nodes().isEmpty()) {
                selectedNodeId = incoming.nodes().getFirst().id();
            }
            resetCameraToFit();
        } else if (findNodeById(selectedNodeId) == null && !incoming.nodes().isEmpty()) {
            selectedNodeId = incoming.nodes().getFirst().id();
        }
        updateLocateButton();
    }

    @Override
    protected void init() {
        panelW = ControllerLayout.windowWidth(width, false);
        panelH = ControllerLayout.windowHeight(height);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;

        sidebarW = panelW >= 540 ? 196 : 164;
        canvasX = left + 8;
        canvasY = top + BODY_TOP;
        canvasW = Math.max(160, panelW - sidebarW - 22);
        canvasH = Math.max(120, panelH - BODY_TOP - 8);
        sidebarX = canvasX + canvasW + 6;
        listY = canvasY + 21;
        listH = Math.max(40, canvasH - 21 - INSPECTOR_H - 6);

        // Right header controls (generous widths so labels always fit with margin!)
        int closeX = left + panelW - 8 - 44;
        int resetX = closeX - 4 - 44;
        int refreshX = resetX - 4 - 58;
        addRenderableWidget(
                DarkButton.builder(Component.literal("Обновить"), b -> requestRefresh())
                        .bounds(refreshX, top + 4, 58, 15)
                        .build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("Сброс"), b -> resetCameraToFit())
                        .bounds(resetX, top + 4, 44, 15)
                        .build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("Назад"), b -> onClose()).bounds(closeX, top + 4, 44, 15).build());

        // Sidebar search box
        searchBox =
                addRenderableWidget(
                        new EditBox(font, sidebarX, canvasY, sidebarW, 17, Component.literal("Поиск узла")));
        searchBox.setMaxLength(40);
        searchBox.setHint(Component.literal("Поиск устройства..."));
        searchBox.setValue(searchQuery);
        searchBox.setResponder(
                q -> {
                    searchQuery = q;
                    listScroll = 0;
                });

        // Inspector action button
        int inspectorTop = canvasY + canvasH - INSPECTOR_H;
        locateButton =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("Показать в мире"), b -> highlightSelectedInWorld())
                                .bounds(sidebarX + 6, inspectorTop + INSPECTOR_H - 22, sidebarW - 12, 17)
                                .build());

        updateLocateButton();
        if (snapshot != null && zoom2D == 18.0 && pan2DX == 0.0 && pan2DZ == 0.0) {
            resetCameraToFit();
        }
    }

    private void requestRefresh() {
        ClientPacketDistributor.sendToServer(new TopologyFeature.RequestTopologyPayload(controllerContainerId));
    }

    private void updateLocateButton() {
        if (locateButton != null) {
            locateButton.active = findNodeById(selectedNodeId) != null;
        }
    }

    private void highlightSelectedInWorld() {
        NetworkTopologySnapshot.TopologyNode node = findNodeById(selectedNodeId);
        if (node == null) {
            return;
        }
        int color =
                filterMode == FILTER_HEATMAP
                        ? heatColor(node.energyPerTick(), maxEnergyInDim())
                        : NetworkTopologySnapshot.categoryColor(node.category());
        NetworkWaypointRenderer.highlight(node.pos(), node.dimension(), node.label(), color);
        // Close both the topology layer and the underlying ControllerScreen so the player sees the X-Ray beacon!
        if (minecraft != null) {
            minecraft.gui.popScreenLayer();
            if (minecraft.player != null) {
                minecraft.player.closeContainer();
            } else {
                minecraft.gui.setScreen(null);
            }
        }
    }

    private void resetCameraToFit() {
        List<NetworkTopologySnapshot.TopologyNode> dimNodes = nodesInActiveDim();
        if (dimNodes.isEmpty()) {
            pan2DX = 0;
            pan2DZ = 0;
            zoom2D = 18.0;
            yaw3D = Math.toRadians(-38.0);
            pitch3D = Math.toRadians(30.0);
            pan3DX = 0;
            pan3DY = 0;
            zoom3D = 16.0;
            return;
        }
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (NetworkTopologySnapshot.TopologyNode n : dimNodes) {
            minX = Math.min(minX, n.pos().getX());
            maxX = Math.max(maxX, n.pos().getX());
            minY = Math.min(minY, n.pos().getY());
            maxY = Math.max(maxY, n.pos().getY());
            minZ = Math.min(minZ, n.pos().getZ());
            maxZ = Math.max(maxZ, n.pos().getZ());
        }
        pan2DX = (minX + maxX) * 0.5;
        pan2DZ = (minZ + maxZ) * 0.5;
        double spanX = Math.max(6.0, (maxX - minX) + 4.0);
        double spanZ = Math.max(6.0, (maxZ - minZ) + 4.0);
        double fit2D = Math.min((canvasW - 44.0) / spanX, (canvasH - 44.0) / spanZ);
        zoom2D = Math.clamp(fit2D, 3.5, 28.0);

        double span3D = Math.max(6.0, Math.sqrt(spanX * spanX + spanZ * spanZ + (maxY - minY + 2) * (maxY - minY + 2)));
        double fit3D = Math.min(canvasW - 48.0, canvasH - 48.0) / span3D;
        zoom3D = Math.clamp(fit3D, 3.0, 26.0);
        yaw3D = Math.toRadians(-38.0);
        pitch3D = Math.toRadians(30.0);
        pan3DX = 0;
        pan3DY = 0;
    }

    private void centerOnNode(NetworkTopologySnapshot.TopologyNode node) {
        if (node == null) {
            return;
        }
        if (!node.dimension().equals(activeDimension)) {
            activeDimension = node.dimension();
            selectedFloorY = Integer.MIN_VALUE;
        }
        if (selectedFloorY != Integer.MIN_VALUE && selectedFloorY != node.pos().getY()) {
            selectedFloorY = node.pos().getY();
        }
        pan2DX = node.pos().getX();
        pan2DZ = node.pos().getZ();
        if (zoom2D < 12.0) {
            zoom2D = 16.0;
        }
        // In 3D mode, shift pan3D so the selected node sits at the center of the canvas
        double[] center = computeDimCenter3D();
        double rx = node.pos().getX() - center[0];
        double ry = node.pos().getY() - center[1];
        double rz = node.pos().getZ() - center[2];
        double[] proj = projectRaw3D(rx, ry, rz);
        pan3DX = -proj[0] * zoom3D;
        pan3DY = -proj[1] * zoom3D;
    }

    private List<NetworkTopologySnapshot.TopologyNode> nodesInActiveDim() {
        if (snapshot == null) {
            return List.of();
        }
        List<NetworkTopologySnapshot.TopologyNode> out = new ArrayList<>();
        for (NetworkTopologySnapshot.TopologyNode n : snapshot.nodes()) {
            if (n.dimension().equals(activeDimension)) {
                out.add(n);
            }
        }
        return out;
    }

    private List<NetworkTopologySnapshot.TopologyNode> filteredSidebarNodes() {
        List<NetworkTopologySnapshot.TopologyNode> dimNodes = nodesInActiveDim();
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
        List<NetworkTopologySnapshot.TopologyNode> out = new ArrayList<>();
        for (NetworkTopologySnapshot.TopologyNode n : dimNodes) {
            if (!matchesFilter(n)) {
                continue;
            }
            if (!q.isEmpty()
                    && !n.label().toLowerCase(Locale.ROOT).contains(q)
                    && !n.summary().toLowerCase(Locale.ROOT).contains(q)) {
                continue;
            }
            out.add(n);
        }
        if (filterMode == FILTER_HEATMAP) {
            out.sort(
                    Comparator.comparingInt(NetworkTopologySnapshot.TopologyNode::energyPerTick)
                            .reversed()
                            .thenComparing(NetworkTopologySnapshot.TopologyNode::label, String.CASE_INSENSITIVE_ORDER));
        } else if (filterMode == FILTER_PROBLEMS) {
            out.sort(
                    Comparator.comparingInt((NetworkTopologySnapshot.TopologyNode n) -> -n.status())
                            .thenComparing(NetworkTopologySnapshot.TopologyNode::label, String.CASE_INSENSITIVE_ORDER));
        } else {
            out.sort(
                    Comparator.comparingInt((NetworkTopologySnapshot.TopologyNode n) -> n.category())
                            .thenComparing(NetworkTopologySnapshot.TopologyNode::label, String.CASE_INSENSITIVE_ORDER));
        }
        return out;
    }

    private boolean matchesFilter(NetworkTopologySnapshot.TopologyNode n) {
        return switch (filterMode) {
            case FILTER_STORAGE -> n.category() == NetworkTopologySnapshot.CAT_STORAGE;
            case FILTER_CRAFTING -> n.category() == NetworkTopologySnapshot.CAT_CRAFTING;
            case FILTER_BUS -> n.category() == NetworkTopologySnapshot.CAT_BUS;
            case FILTER_MACHINE -> n.category() == NetworkTopologySnapshot.CAT_MACHINE;
            case FILTER_PROBLEMS ->
                    n.status() == NetworkTopologySnapshot.STATUS_WARNING
                            || n.status() == NetworkTopologySnapshot.STATUS_ERROR;
            default -> true;
        };
    }

    private List<Integer> floorsInActiveDim() {
        TreeSet<Integer> ys = new TreeSet<>();
        for (NetworkTopologySnapshot.TopologyNode n : nodesInActiveDim()) {
            ys.add(n.pos().getY());
        }
        return new ArrayList<>(ys);
    }

    private int maxEnergyInDim() {
        int max = 2;
        for (NetworkTopologySnapshot.TopologyNode n : nodesInActiveDim()) {
            if (n.energyPerTick() > max) {
                max = n.energyPerTick();
            }
        }
        return max;
    }

    private @Nullable NetworkTopologySnapshot.TopologyNode findNodeById(int id) {
        if (snapshot == null || id < 0) {
            return null;
        }
        for (NetworkTopologySnapshot.TopologyNode n : snapshot.nodes()) {
            if (n.id() == id) {
                return n;
            }
        }
        return null;
    }

    private ItemStack iconFor(String blockId) {
        return iconCache.computeIfAbsent(
                blockId,
                key -> {
                    Identifier id = Identifier.tryParse(key);
                    if (id != null) {
                        Block b = BuiltInRegistries.BLOCK.getValue(id);
                        if (b != null && b != Blocks.AIR) {
                            ItemStack stack = new ItemStack(b);
                            if (!stack.isEmpty()) {
                                return stack;
                            }
                        }
                    }
                    return new ItemStack(Items.COMPASS);
                });
    }

    // =========================================================================
    // Input Handling
    // =========================================================================

    private int tab2DX() {
        return left + 82;
    }

    private int tab3DX() {
        return tab2DX() + 72;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();

        if (event.button() == GLFW_MOUSE_BUTTON_LEFT) {
            // 1. View mode tabs (2D Чертёж / 3D Вид)
            if (my >= top + 4 && my < top + 19) {
                if (mx >= tab2DX() && mx < tab2DX() + 68) {
                    mode3D = false;
                    return true;
                }
                if (mx >= tab3DX() && mx < tab3DX() + 56) {
                    mode3D = true;
                    return true;
                }
                for (ChipRect dc : dimChips) {
                    if (mx >= dc.x() && mx < dc.x() + dc.w() && my >= dc.y() && my < dc.y() + dc.h()) {
                        if (snapshot != null && dc.id() >= 0 && dc.id() < snapshot.dimensions().size()) {
                            activeDimension = snapshot.dimensions().get(dc.id());
                            selectedFloorY = Integer.MIN_VALUE;
                            listScroll = 0;
                            resetCameraToFit();
                        }
                        return true;
                    }
                }
            }

            // 2. Filter bar chips
            for (ChipRect chip : filterChips) {
                if (mx >= chip.x() && mx < chip.x() + chip.w() && my >= chip.y() && my < chip.y() + chip.h()) {
                    filterMode = chip.id();
                    listScroll = 0;
                    return true;
                }
            }

            // 3. Floor selector chips inside 2D canvas
            if (!mode3D) {
                for (ChipRect fc : floorChips) {
                    if (mx >= fc.x() && mx < fc.x() + fc.w() && my >= fc.y() && my < fc.y() + fc.h()) {
                        selectedFloorY = fc.id();
                        return true;
                    }
                }
            }

            // 4. Sidebar device list clicks
            if (mx >= sidebarX && mx < sidebarX + sidebarW && my >= listY && my < listY + listH) {
                List<NetworkTopologySnapshot.TopologyNode> list = filteredSidebarNodes();
                int row = (int) ((my - listY) / ROW_H);
                int idx = listScroll + row;
                if (idx >= 0 && idx < list.size()) {
                    NetworkTopologySnapshot.TopologyNode picked = list.get(idx);
                    selectedNodeId = picked.id();
                    centerOnNode(picked);
                    updateLocateButton();
                    return true;
                }
            }
        }

        // 5. Canvas drag/click start (LMB or RMB)
        if ((event.button() == GLFW_MOUSE_BUTTON_LEFT || event.button() == GLFW_MOUSE_BUTTON_RIGHT)
                && mx >= canvasX
                && mx < canvasX + canvasW
                && my >= canvasY
                && my < canvasY + canvasH) {
            draggingCanvas = true;
            dragButton = event.button();
            dragStartX = mx;
            dragStartY = my;
            didDrag = false;
            return true;
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (draggingCanvas && event.button() == dragButton) {
            if (!didDrag && Math.hypot(event.x() - dragStartX, event.y() - dragStartY) > 3.0) {
                didDrag = true;
            }
            if (!mode3D && dragButton == GLFW_MOUSE_BUTTON_LEFT) {
                pan2DX -= deltaX / zoom2D;
                pan2DZ -= deltaY / zoom2D;
            } else if (mode3D) {
                if (dragButton == GLFW_MOUSE_BUTTON_LEFT) {
                    yaw3D += deltaX * 0.012;
                    pitch3D = Math.clamp(pitch3D + deltaY * 0.010, Math.toRadians(-80.0), Math.toRadians(80.0));
                } else if (dragButton == GLFW_MOUSE_BUTTON_RIGHT) {
                    pan3DX += deltaX;
                    pan3DY += deltaY;
                }
            }
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingCanvas && event.button() == dragButton) {
            draggingCanvas = false;
            if (!didDrag && event.button() == GLFW_MOUSE_BUTTON_LEFT) {
                HitCircle hit = findHitAt(event.x(), event.y());
                if (hit != null) {
                    if (!mode3D && hit.stackCount() > 1 && hit.node().id() == selectedNodeId) {
                        // Clicking the same stacked (X, Z) column cycles through floors at that column!
                        cycleStackedAt(hit.node().pos().getX(), hit.node().pos().getZ());
                    } else {
                        selectedNodeId = hit.node().id();
                    }
                    updateLocateButton();
                }
            }
            return true;
        }
        return super.mouseReleased(event);
    }

    private void cycleStackedAt(int x, int z) {
        List<NetworkTopologySnapshot.TopologyNode> col = new ArrayList<>();
        for (NetworkTopologySnapshot.TopologyNode n : nodesInActiveDim()) {
            if (n.pos().getX() == x && n.pos().getZ() == z && matchesFilter(n)) {
                col.add(n);
            }
        }
        col.sort(Comparator.comparingInt(n -> n.pos().getY()));
        if (col.size() <= 1) {
            return;
        }
        for (int i = 0; i < col.size(); i++) {
            if (col.get(i).id() == selectedNodeId) {
                selectedNodeId = col.get((i + 1) % col.size()).id();
                return;
            }
        }
        selectedNodeId = col.getFirst().id();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        // Sidebar list scroll
        if (mouseX >= sidebarX && mouseX < sidebarX + sidebarW && mouseY >= listY && mouseY < listY + listH) {
            int visibleRows = Math.max(1, listH / ROW_H);
            int maxScroll = Math.max(0, filteredSidebarNodes().size() - visibleRows);
            if (maxScroll > 0) {
                listScroll = Math.clamp(listScroll + (scrollY < 0 ? 1 : -1), 0, maxScroll);
                return true;
            }
        }
        // Canvas zoom or Shift+Scroll floor step
        if (mouseX >= canvasX && mouseX < canvasX + canvasW && mouseY >= canvasY && mouseY < canvasY + canvasH) {
            if (!mode3D && isShiftDown()) {
                stepFloor(scrollY > 0 ? 1 : -1);
                return true;
            }
            double factor = scrollY > 0 ? 1.18 : (1.0 / 1.18);
            if (!mode3D) {
                double beforeX = screenToWorld2DX(mouseX);
                double beforeZ = screenToWorld2DZ(mouseY);
                zoom2D = Math.clamp(zoom2D * factor, 2.5, 42.0);
                double afterX = screenToWorld2DX(mouseX);
                double afterZ = screenToWorld2DZ(mouseY);
                pan2DX += (beforeX - afterX);
                pan2DZ += (beforeZ - afterZ);
            } else {
                zoom3D = Math.clamp(zoom3D * factor, 2.5, 40.0);
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void stepFloor(int delta) {
        List<Integer> floors = floorsInActiveDim();
        if (floors.size() <= 1) {
            selectedFloorY = Integer.MIN_VALUE;
            return;
        }
        if (selectedFloorY == Integer.MIN_VALUE) {
            selectedFloorY = delta > 0 ? floors.getFirst() : floors.getLast();
            return;
        }
        int idx = floors.indexOf(selectedFloorY);
        int next = idx + delta;
        if (next < 0 || next >= floors.size()) {
            selectedFloorY = Integer.MIN_VALUE;
        } else {
            selectedFloorY = floors.get(next);
        }
    }

    private boolean isShiftDown() {
        if (minecraft == null) {
            return false;
        }
        var w = minecraft.getWindow();
        return InputConstants.isKeyDown(w, GLFW.GLFW_KEY_LEFT_SHIFT)
                || InputConstants.isKeyDown(w, GLFW.GLFW_KEY_RIGHT_SHIFT);
    }

    private @Nullable HitCircle findHitAt(double mx, double my) {
        HitCircle best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (int i = renderedHits.size() - 1; i >= 0; i--) {
            HitCircle c = renderedHits.get(i);
            double dx = mx - c.sx();
            double dy = my - c.sy();
            double distSq = dx * dx + dy * dy;
            double r = c.radius() + 2.0;
            if (distSq <= r * r && distSq < bestDistSq) {
                bestDistSq = distSq;
                best = c;
            }
        }
        return best;
    }

    // =========================================================================
    // Rendering
    // =========================================================================

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xC80D1015);
        graphics.fill(left, top, left + panelW, top + panelH, BG);
        graphics.outline(left, top, panelW, panelH, 0xFF48C4D8);
        graphics.fill(left + 1, top + 1, left + panelW - 1, top + HEADER_H, HEADER_BG);
        graphics.fill(left + 1, top + HEADER_H, left + panelW - 1, top + BODY_TOP - 2, 0xFF181D26);

        // Mode tabs (2D Чертёж / 3D Вид)
        drawTab(graphics, tab2DX(), top + 4, 68, 15, !mode3D, mouseX, mouseY);
        drawTab(graphics, tab3DX(), top + 4, 56, 15, mode3D, mouseX, mouseY);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        // 1. Header title, view tab labels, and optional dimension switcher pills
        graphics.text(font, Component.literal("Схема сети"), left + 10, top + 8, CYAN, false);
        graphics.centeredText(
                font, Component.literal("2D Чертёж"), tab2DX() + 34, top + 8, !mode3D ? 0xFFFFFFFF : MUTED);
        graphics.centeredText(font, Component.literal("3D Вид"), tab3DX() + 28, top + 8, mode3D ? 0xFFFFFFFF : MUTED);

        dimChips.clear();
        if (snapshot != null && snapshot.dimensions().size() > 1) {
            int dx = tab3DX() + 62;
            int maxDimRight = left + panelW - 8 - 44 - 4 - 44 - 4 - 58 - 6;
            for (int i = 0; i < snapshot.dimensions().size(); i++) {
                String d = snapshot.dimensions().get(i);
                String name = NetworkWaypointRenderer.shortDimName(d);
                int cw = font.width(name) + 10;
                if (dx + cw > maxDimRight) {
                    break;
                }
                boolean act = d.equals(activeDimension);
                drawChip(graphics, dx, top + 4, cw, 15, name, act, act ? GOLD : MUTED, mouseX, mouseY);
                dimChips.add(new ChipRect(i, dx, top + 4, cw, 15, name));
                dx += cw + 3;
            }
        }

        // 2. Filter bar chips + summary metrics
        filterChips.clear();
        int fx = left + 8;
        int fy = top + FILTER_BAR_Y;
        for (int i = 0; i < FILTER_LABELS.length; i++) {
            String lbl = FILTER_LABELS[i];
            int cw = font.width(lbl) + 10;
            if (fx + cw > left + panelW - 8) {
                break;
            }
            boolean act = filterMode == i;
            int accent = i == FILTER_HEATMAP ? 0xFFFF9A4A : i == FILTER_PROBLEMS ? 0xFFFF6E64 : CYAN;
            drawChip(graphics, fx, fy, cw, 16, lbl, act, act ? accent : MUTED, mouseX, mouseY);
            filterChips.add(new ChipRect(i, fx, fy, cw, 16, lbl));
            fx += cw + 3;
        }
        if (snapshot != null) {
            String meta =
                    snapshot.totalFunctionalNodes()
                            + " устр. · "
                            + snapshot.totalCables()
                            + " труб · "
                            + snapshot.totalDrainFePerTick()
                            + " FE/т";
            int metaW = font.width(meta);
            if (fx + metaW + 8 < left + panelW - 8) {
                graphics.text(
                        font,
                        Component.literal(meta),
                        left + panelW - 10 - metaW,
                        fy + 4,
                        snapshot.hasConflict() ? 0xFFFF6E64 : snapshot.networkActive() ? GOLD : MUTED,
                        false);
            }
        }

        // 3. Main Blueprint / 3D Canvas
        renderedHits.clear();
        floorChips.clear();
        renderCanvas(graphics, mouseX, mouseY);

        // 4. Right Sidebar: Device List & Selected Inspector
        renderSidebar(graphics, mouseX, mouseY);

        // 5. Render widgets (DarkButtons + EditBox)
        super.extractRenderState(graphics, mouseX, mouseY, delta);

        // 6. Floating hover tooltip inside canvas
        if (mouseX >= canvasX && mouseX < canvasX + canvasW && mouseY >= canvasY && mouseY < canvasY + canvasH) {
            HitCircle hovered = findHitAt(mouseX, mouseY);
            if (hovered != null) {
                renderNodeTooltip(graphics, hovered, mouseX, mouseY);
            }
        }
    }

    private void renderCanvas(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.fill(canvasX, canvasY, canvasX + canvasW, canvasY + canvasH, CANVAS_BG);
        g.outline(canvasX, canvasY, canvasW, canvasH, CANVAS_BORDER);

        if (snapshot == null) {
            g.centeredText(
                    font,
                    Component.literal("Сканирование топологии сети..."),
                    canvasX + canvasW / 2,
                    canvasY + canvasH / 2 - 4,
                    CYAN);
            return;
        }

        g.enableScissor(canvasX + 1, canvasY + 1, canvasX + canvasW - 1, canvasY + canvasH - 1);
        try {
            if (!mode3D) {
                renderCanvas2D(g, mouseX, mouseY);
            } else {
                renderCanvas3D(g, mouseX, mouseY);
            }
        } finally {
            g.disableScissor();
        }
    }

    private void renderCanvas2D(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        // Blueprint CAD grid
        int stepBlocks = zoom2D < 6.0 ? 8 : (zoom2D < 12.0 ? 4 : 1);
        double minWorldX = screenToWorld2DX(canvasX);
        double maxWorldX = screenToWorld2DX(canvasX + canvasW);
        double minWorldZ = screenToWorld2DZ(canvasY);
        double maxWorldZ = screenToWorld2DZ(canvasY + canvasH);

        int gx0 = (int) Math.floor(minWorldX / stepBlocks) * stepBlocks;
        int gx1 = (int) Math.ceil(maxWorldX / stepBlocks) * stepBlocks;
        int gz0 = (int) Math.floor(minWorldZ / stepBlocks) * stepBlocks;
        int gz1 = (int) Math.ceil(maxWorldZ / stepBlocks) * stepBlocks;

        for (int wx = gx0; wx <= gx1; wx += stepBlocks) {
            int sx = (int) Math.round(worldToScreen2DX(wx));
            boolean major = (wx % (stepBlocks * 4)) == 0;
            g.fill(sx, canvasY + 1, sx + 1, canvasY + canvasH - 1, major ? 0xFF1A2E44 : 0xFF112031);
        }
        for (int wz = gz0; wz <= gz1; wz += stepBlocks) {
            int sy = (int) Math.round(worldToScreen2DZ(wz));
            boolean major = (wz % (stepBlocks * 4)) == 0;
            g.fill(canvasX + 1, sy, canvasX + canvasW - 1, sy + 1, major ? 0xFF1A2E44 : 0xFF112031);
        }

        // Conduit segments
        for (NetworkTopologySnapshot.TopologySegment seg : snapshot.segments()) {
            if (!seg.dimension().equals(activeDimension)) {
                continue;
            }
            boolean onFloor =
                    selectedFloorY == Integer.MIN_VALUE
                            || seg.from().getY() == selectedFloorY
                            || seg.to().getY() == selectedFloorY;
            int x1 = (int) Math.round(worldToScreen2DX(seg.from().getX()));
            int y1 = (int) Math.round(worldToScreen2DZ(seg.from().getZ()));
            int x2 = (int) Math.round(worldToScreen2DX(seg.to().getX()));
            int y2 = (int) Math.round(worldToScreen2DZ(seg.to().getZ()));
            int color = segmentColor(seg.kind(), onFloor);
            boolean dashed =
                    seg.kind() == NetworkTopologySnapshot.EDGE_WIRELESS
                            || seg.kind() == NetworkTopologySnapshot.EDGE_DIMENSIONAL;
            drawLine(g, x1, y1, x2, y2, color, onFloor ? 2 : 1, dashed);
        }

        // Group visible nodes by (X, Z) so vertically stacked blocks never overlap messily
        Map<Long, List<NetworkTopologySnapshot.TopologyNode>> columns = new LinkedHashMap<>();
        for (NetworkTopologySnapshot.TopologyNode n : nodesInActiveDim()) {
            if (!matchesFilter(n)) {
                continue;
            }
            long colKey = (((long) n.pos().getX()) << 32) | (n.pos().getZ() & 0xFFFFFFFFL);
            columns.computeIfAbsent(colKey, ignored -> new ArrayList<>()).add(n);
        }

        int maxEnergy = maxEnergyInDim();
        int half = Math.clamp((int) Math.round(zoom2D * 0.48), 8, 12);

        record NodeLabel(String text, int sx, int sy, boolean selected) {}
        List<NodeLabel> labels = new ArrayList<>();

        for (List<NetworkTopologySnapshot.TopologyNode> col : columns.values()) {
            // Choose best representative node for this (X, Z) column
            NetworkTopologySnapshot.TopologyNode primary = pickColumnPrimary(col);
            boolean onFloor = selectedFloorY == Integer.MIN_VALUE || primary.pos().getY() == selectedFloorY;
            int sx = (int) Math.round(worldToScreen2DX(primary.pos().getX()));
            int sy = (int) Math.round(worldToScreen2DZ(primary.pos().getZ()));
            if (sx < canvasX - 24 || sx > canvasX + canvasW + 24 || sy < canvasY - 24 || sy > canvasY + canvasH + 24) {
                continue;
            }

            boolean isSelected = col.stream().anyMatch(n -> n.id() == selectedNodeId);
            int accent =
                    filterMode == FILTER_HEATMAP
                            ? heatColor(primary.energyPerTick(), maxEnergy)
                            : NetworkTopologySnapshot.categoryColor(primary.category());
            if (!onFloor && !isSelected) {
                accent = dimColor(accent, 0.42f);
            }

            drawDeviceNodeTile(g, primary, sx, sy, half, accent, isSelected, onFloor, col.size());
            renderedHits.add(new HitCircle(primary, sx, sy, half + 1, col.size()));

            if ((isSelected || zoom2D >= 28.0) && onFloor) {
                labels.add(new NodeLabel(fit(primary.label(), 110), sx, sy - half - 11, isSelected));
            }
        }
        for (NodeLabel lbl : labels) {
            int tw = font.width(lbl.text());
            g.fill(lbl.sx() - tw / 2 - 2, lbl.sy() - 1, lbl.sx() + tw / 2 + 2, lbl.sy() + 9, 0xCC0A131E);
            g.centeredText(
                    font, Component.literal(lbl.text()), lbl.sx(), lbl.sy(), lbl.selected() ? 0xFFFFFFFF : 0xFFB8CCE0);
        }

        // Compass markers
        g.centeredText(font, Component.literal("С"), canvasX + canvasW / 2, canvasY + 4, 0x887BA4C4);
        g.centeredText(font, Component.literal("Ю"), canvasX + canvasW / 2, canvasY + canvasH - 12, 0x887BA4C4);
        g.text(font, Component.literal("З"), canvasX + 5, canvasY + canvasH / 2 - 4, 0x887BA4C4, false);
        g.text(font, Component.literal("В"), canvasX + canvasW - 11, canvasY + canvasH / 2 - 4, 0x887BA4C4, false);

        // Floor / Y-layer selector pills at bottom-left when multi-story
        List<Integer> floors = floorsInActiveDim();
        if (floors.size() > 1) {
            int fx = canvasX + 6;
            int fy = canvasY + canvasH - 20;
            String allLabel = "Все этажи";
            int aw = font.width(allLabel) + 8;
            drawChip(
                    g,
                    fx,
                    fy,
                    aw,
                    14,
                    allLabel,
                    selectedFloorY == Integer.MIN_VALUE,
                    selectedFloorY == Integer.MIN_VALUE ? CYAN : MUTED,
                    mouseX,
                    mouseY);
            floorChips.add(new ChipRect(Integer.MIN_VALUE, fx, fy, aw, 14, allLabel));
            fx += aw + 3;

            int shown = 0;
            for (int yVal : floors) {
                if (shown >= 6) {
                    break;
                }
                String lbl = "Y" + yVal;
                int fw = font.width(lbl) + 8;
                if (fx + fw > canvasX + canvasW - 110) {
                    break;
                }
                boolean act = selectedFloorY == yVal;
                drawChip(g, fx, fy, fw, 14, lbl, act, act ? GOLD : MUTED, mouseX, mouseY);
                floorChips.add(new ChipRect(yVal, fx, fy, fw, 14, lbl));
                fx += fw + 3;
                shown++;
            }
        }

        String hint = "ЛКМ: сдвиг · Колесо: зум";
        g.text(
                font,
                Component.literal(hint),
                canvasX + canvasW - 6 - font.width(hint),
                canvasY + canvasH - 12,
                0x997FA0BA,
                false);
    }

    private void renderCanvas3D(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        double[] center = computeDimCenter3D();
        double ctrlY = snapshot.controllerPos().getY() - center[1];

        // 1. Subtle 3D blueprint reference grid on Controller's Y plane
        int gridRadius = 10;
        int gridStep = 2;
        for (int i = -gridRadius; i <= gridRadius; i += gridStep) {
            double[] a1 = project3DToScreen(i, ctrlY, -gridRadius);
            double[] a2 = project3DToScreen(i, ctrlY, gridRadius);
            drawLine(g, (int) a1[0], (int) a1[1], (int) a2[0], (int) a2[1], 0xFF142538, 1, false);

            double[] b1 = project3DToScreen(-gridRadius, ctrlY, i);
            double[] b2 = project3DToScreen(gridRadius, ctrlY, i);
            drawLine(g, (int) b1[0], (int) b1[1], (int) b2[0], (int) b2[1], 0xFF142538, 1, false);
        }

        // 2. Depth-sorted 3D conduit segments
        record Seg3D(int x1, int y1, int x2, int y2, double depth, byte kind) {}
        List<Seg3D> segs = new ArrayList<>();
        for (NetworkTopologySnapshot.TopologySegment seg : snapshot.segments()) {
            if (!seg.dimension().equals(activeDimension)) {
                continue;
            }
            double[] p1 =
                    project3DToScreen(
                            seg.from().getX() - center[0],
                            seg.from().getY() - center[1],
                            seg.from().getZ() - center[2]);
            double[] p2 =
                    project3DToScreen(
                            seg.to().getX() - center[0], seg.to().getY() - center[1], seg.to().getZ() - center[2]);
            segs.add(
                    new Seg3D(
                            (int) Math.round(p1[0]),
                            (int) Math.round(p1[1]),
                            (int) Math.round(p2[0]),
                            (int) Math.round(p2[1]),
                            (p1[2] + p2[2]) * 0.5,
                            seg.kind()));
        }
        segs.sort(Comparator.comparingDouble(Seg3D::depth));
        for (Seg3D s : segs) {
            boolean dashed =
                    s.kind() == NetworkTopologySnapshot.EDGE_WIRELESS
                            || s.kind() == NetworkTopologySnapshot.EDGE_DIMENSIONAL;
            drawLine(g, s.x1(), s.y1(), s.x2(), s.y2(), segmentColor(s.kind(), true), 2, dashed);
        }

        // 3. Depth-sorted 3D device cards with vertical drop-pins to floor plane
        List<Projected3D> projected = new ArrayList<>();
        for (NetworkTopologySnapshot.TopologyNode n : nodesInActiveDim()) {
            if (!matchesFilter(n)) {
                continue;
            }
            double rx = n.pos().getX() - center[0];
            double ry = n.pos().getY() - center[1];
            double rz = n.pos().getZ() - center[2];
            double[] p = project3DToScreen(rx, ry, rz);
            double[] floorP = project3DToScreen(rx, ctrlY, rz);
            projected.add(new Projected3D(n, p[0], p[1], p[2], floorP[1]));
        }
        projected.sort(Comparator.comparingDouble(Projected3D::depth));

        int maxEnergy = maxEnergyInDim();
        int half = Math.clamp((int) Math.round(zoom3D * 0.46), 8, 11);
        record Label3D(String text, int sx, int sy) {}
        List<Label3D> labels3D = new ArrayList<>();

        for (Projected3D p : projected) {
            int sx = (int) Math.round(p.sx());
            int sy = (int) Math.round(p.sy());
            if (sx < canvasX - 24 || sx > canvasX + canvasW + 24 || sy < canvasY - 24 || sy > canvasY + canvasH + 24) {
                continue;
            }
            if (Math.abs(p.floorSy() - sy) > 4.0) {
                drawLine(g, sx, sy, sx, (int) Math.round(p.floorSy()), 0x443B6488, 1, true);
            }
            boolean isSelected = p.node().id() == selectedNodeId;
            int accent =
                    filterMode == FILTER_HEATMAP
                            ? heatColor(p.node().energyPerTick(), maxEnergy)
                            : NetworkTopologySnapshot.categoryColor(p.node().category());
            drawDeviceNodeTile(g, p.node(), sx, sy, half, accent, isSelected, true, 1);
            renderedHits.add(new HitCircle(p.node(), sx, sy, half + 1, 1));
            if (isSelected) {
                labels3D.add(new Label3D(fit(p.node().label(), 110), sx, sy + half + 4));
            }
        }
        for (Label3D lbl : labels3D) {
            int tw = font.width(lbl.text());
            g.fill(lbl.sx() - tw / 2 - 2, lbl.sy() - 1, lbl.sx() + tw / 2 + 2, lbl.sy() + 9, 0xCC0A131E);
            g.centeredText(font, Component.literal(lbl.text()), lbl.sx(), lbl.sy(), 0xFFFFFFFF);
        }

        // 4. Mini RGB 3D Axis Triad at bottom-left
        int ax = canvasX + 22;
        int ay = canvasY + canvasH - 22;
        drawAxisTriadLeg(g, ax, ay, 1, 0, 0, 0xFFFF6666, "X");
        drawAxisTriadLeg(g, ax, ay, 0, 1, 0, 0xFF66E888, "Y");
        drawAxisTriadLeg(g, ax, ay, 0, 0, 1, 0xFF56B8FF, "Z");

        String hint = "ЛКМ: вращать · ПКМ: сдвиг · Колесо: зум";
        g.text(
                font,
                Component.literal(hint),
                canvasX + canvasW - 6 - font.width(hint),
                canvasY + canvasH - 12,
                0x997FA0BA,
                false);
    }

    private void drawAxisTriadLeg(
            GuiGraphicsExtractor g, int ox, int oy, double dx, double dy, double dz, int color, String label) {
        double[] p = projectRaw3D(dx, dy, dz);
        int ex = ox + (int) Math.round(p[0] * 14.0);
        int ey = oy + (int) Math.round(p[1] * 14.0);
        drawLine(g, ox, oy, ex, ey, color, 2, false);
        g.text(font, Component.literal(label), ex - 2, ey - 4, color, false);
    }

    private void drawDeviceNodeTile(
            GuiGraphicsExtractor g,
            NetworkTopologySnapshot.TopologyNode node,
            int sx,
            int sy,
            int half,
            int accent,
            boolean selected,
            boolean onFloor,
            int stackCount) {
        int x0 = sx - half;
        int y0 = sy - half;
        int size = half * 2;

        if (selected) {
            g.fill(x0 - 2, y0 - 2, x0 + size + 2, y0 + size + 2, 0x6648E5FF);
            g.outline(x0 - 2, y0 - 2, size + 4, size + 4, 0xFFFFFFFF);
        }
        int fillBg =
                node.category() == NetworkTopologySnapshot.CAT_CORE ? 0xFF282214 : onFloor ? 0xFF142130 : 0xFF0E1722;
        g.fill(x0, y0, x0 + size, y0 + size, fillBg);
        g.outline(x0, y0, size, size, accent);

        // Draw real Minecraft 16x16 block icon centered inside tile
        g.item(iconFor(node.blockId()), sx - 8, sy - 8);

        // Status LED pip in top-right corner
        int led = NetworkTopologySnapshot.statusColor(node.status());
        g.fill(x0 + size - 4, y0 + 1, x0 + size - 1, y0 + 4, led);

        // Stacked vertical badge if multiple floors share (X, Z) in 2D view
        if (stackCount > 1) {
            String badge = "×" + stackCount;
            int bw = font.width(badge) + 2;
            g.fill(x0 + size - bw, y0 + size - 9, x0 + size + 1, y0 + size + 1, 0xE0101620);
            g.text(font, Component.literal(badge), x0 + size - bw + 1, y0 + size - 8, GOLD, false);
        }
    }

    private void renderSidebar(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        // Device list frame
        g.fill(sidebarX, listY, sidebarX + sidebarW, listY + listH, SIDEBAR_BG);
        g.outline(sidebarX, listY, sidebarW, listH, BORDER);

        List<NetworkTopologySnapshot.TopologyNode> list = filteredSidebarNodes();
        int visibleRows = Math.max(1, listH / ROW_H);
        int maxScroll = Math.max(0, list.size() - visibleRows);
        listScroll = Math.clamp(listScroll, 0, maxScroll);

        if (list.isEmpty()) {
            g.centeredText(
                    font,
                    Component.literal(snapshot == null ? "Загрузка..." : "Нет узлов"),
                    sidebarX + sidebarW / 2,
                    listY + listH / 2 - 4,
                    MUTED);
        } else {
            boolean hasScroll = list.size() > visibleRows;
            int contentW = hasScroll ? sidebarW - 6 : sidebarW - 2;
            int maxEnergy = maxEnergyInDim();
            for (int r = 0; r < visibleRows; r++) {
                int idx = listScroll + r;
                if (idx >= list.size()) {
                    break;
                }
                NetworkTopologySnapshot.TopologyNode n = list.get(idx);
                int ry = listY + r * ROW_H;
                boolean isSel = n.id() == selectedNodeId;
                boolean hover =
                        mouseX >= sidebarX + 1 && mouseX < sidebarX + contentW && mouseY >= ry && mouseY < ry + ROW_H;
                int rowBg = isSel ? 0xFF1F384A : hover ? 0xFF1B2431 : (r % 2 == 0 ? 0xFF131820 : 0xFF171C25);
                g.fill(sidebarX + 1, ry + 1, sidebarX + contentW, ry + ROW_H - 1, rowBg);
                if (isSel) {
                    g.outline(sidebarX + 1, ry + 1, contentW - 1, ROW_H - 2, CYAN);
                }
                g.item(iconFor(n.blockId()), sidebarX + 2, ry + 1);

                String rightTag = n.energyPerTick() + " FE";
                int tagW = font.width(rightTag);
                int tagColor =
                        filterMode == FILTER_HEATMAP
                                ? heatColor(n.energyPerTick(), maxEnergy)
                                : NetworkTopologySnapshot.statusColor(n.status());
                g.text(font, Component.literal(rightTag), sidebarX + contentW - 4 - tagW, ry + 5, tagColor, false);

                int maxNameW = Math.max(24, contentW - tagW - 26);
                g.text(
                        font,
                        Component.literal(fit(n.label(), maxNameW)),
                        sidebarX + 20,
                        ry + 5,
                        isSel ? 0xFFFFFFFF : TEXT,
                        false);
            }
            if (hasScroll) {
                int barX = sidebarX + sidebarW - 4;
                g.fill(barX, listY + 2, barX + 3, listY + listH - 2, 0xFF1F2733);
                int thumbH = Math.max(14, (listH - 4) * visibleRows / list.size());
                int thumbY = listY + 2 + (int) ((listH - 4 - thumbH) * (listScroll / (double) maxScroll));
                g.fill(barX, thumbY, barX + 3, thumbY + thumbH, CYAN);
            }
        }

        // Selected Device Inspector Card at bottom of sidebar
        int insY = canvasY + canvasH - INSPECTOR_H;
        g.fill(sidebarX, insY, sidebarX + sidebarW, insY + INSPECTOR_H, SIDEBAR_BG);
        g.outline(sidebarX, insY, sidebarW, INSPECTOR_H, BORDER);

        NetworkTopologySnapshot.TopologyNode sel = findNodeById(selectedNodeId);
        if (sel == null) {
            g.centeredText(
                    font, Component.literal("Выберите узел на схеме"), sidebarX + sidebarW / 2, insY + 30, MUTED);
            return;
        }

        g.item(iconFor(sel.blockId()), sidebarX + 6, insY + 6);
        g.text(font, Component.literal(fit(sel.label(), sidebarW - 30)), sidebarX + 26, insY + 6, 0xFFFFFFFF, false);
        g.text(
                font,
                Component.literal(
                        NetworkTopologySnapshot.categoryLabel(sel.category())
                                + " · "
                                + NetworkTopologySnapshot.statusLabel(sel.status())),
                sidebarX + 26,
                insY + 16,
                NetworkTopologySnapshot.statusColor(sel.status()),
                false);

        String distPart = "";
        if (minecraft != null
                && minecraft.player != null
                && minecraft.level != null
                && sel.dimension().equals(minecraft.level.dimension().identifier().toString())) {
            int dist = (int) Math.round(minecraft.player.blockPosition().distManhattan(sel.pos()));
            distPart = " (" + dist + " бл.)";
        }
        String coords = sel.pos().getX() + ", " + sel.pos().getY() + ", " + sel.pos().getZ() + distPart;
        g.text(font, Component.literal(fit("Коорд.: " + coords, sidebarW - 12)), sidebarX + 6, insY + 30, MUTED, false);

        int pct =
                snapshot != null && snapshot.totalDrainFePerTick() > 0
                        ? Math.min(100, (int) Math.round(100.0 * sel.energyPerTick() / snapshot.totalDrainFePerTick()))
                        : 0;
        String energyLine = "Питание: " + sel.energyPerTick() + " FE/т (" + pct + "%)";
        g.text(font, Component.literal(fit(energyLine, sidebarW - 12)), sidebarX + 6, insY + 41, GOLD, false);

        g.text(font, Component.literal(fit(sel.summary(), sidebarW - 12)), sidebarX + 6, insY + 53, 0xFFB5D8EE, false);
    }

    private void renderNodeTooltip(GuiGraphicsExtractor g, HitCircle hit, int mouseX, int mouseY) {
        NetworkTopologySnapshot.TopologyNode n = hit.node();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(n.label()).withStyle(ChatFormatting.WHITE));
        lines.add(
                Component.literal(
                                n.pos().getX()
                                        + ", "
                                        + n.pos().getY()
                                        + ", "
                                        + n.pos().getZ()
                                        + " · "
                                        + n.energyPerTick()
                                        + " FE/т")
                        .withStyle(ChatFormatting.GOLD));
        if (!n.summary().isEmpty()) {
            lines.add(Component.literal(n.summary()).withStyle(ChatFormatting.AQUA));
        }
        if (!mode3D && hit.stackCount() > 1) {
            lines.add(
                    Component.literal("На этой вертикали " + hit.stackCount() + " устр. (клик — переключить)")
                            .withStyle(ChatFormatting.GRAY));
        }
        g.setTooltipForNextFrame(
                font, lines.stream().flatMap(l -> font.split(l, 220).stream()).toList(), mouseX, mouseY);
    }

    // =========================================================================
    // Projection & Drawing Helpers
    // =========================================================================

    private NetworkTopologySnapshot.TopologyNode pickColumnPrimary(List<NetworkTopologySnapshot.TopologyNode> col) {
        for (NetworkTopologySnapshot.TopologyNode n : col) {
            if (n.id() == selectedNodeId) {
                return n;
            }
        }
        if (selectedFloorY != Integer.MIN_VALUE) {
            for (NetworkTopologySnapshot.TopologyNode n : col) {
                if (n.pos().getY() == selectedFloorY) {
                    return n;
                }
            }
        }
        for (NetworkTopologySnapshot.TopologyNode n : col) {
            if (n.category() == NetworkTopologySnapshot.CAT_CORE) {
                return n;
            }
        }
        NetworkTopologySnapshot.TopologyNode top = col.getFirst();
        for (NetworkTopologySnapshot.TopologyNode n : col) {
            if (n.pos().getY() > top.pos().getY()) {
                top = n;
            }
        }
        return top;
    }

    private double worldToScreen2DX(double wx) {
        return canvasX + canvasW * 0.5 + (wx - pan2DX) * zoom2D;
    }

    private double worldToScreen2DZ(double wz) {
        return canvasY + canvasH * 0.5 + (wz - pan2DZ) * zoom2D;
    }

    private double screenToWorld2DX(double sx) {
        return pan2DX + (sx - (canvasX + canvasW * 0.5)) / zoom2D;
    }

    private double screenToWorld2DZ(double sy) {
        return pan2DZ + (sy - (canvasY + canvasH * 0.5)) / zoom2D;
    }

    private double[] computeDimCenter3D() {
        List<NetworkTopologySnapshot.TopologyNode> nodes = nodesInActiveDim();
        if (nodes.isEmpty()) {
            return new double[] {0, 0, 0};
        }
        double sx = 0;
        double sy = 0;
        double sz = 0;
        for (NetworkTopologySnapshot.TopologyNode n : nodes) {
            sx += n.pos().getX();
            sy += n.pos().getY();
            sz += n.pos().getZ();
        }
        return new double[] {sx / nodes.size(), sy / nodes.size(), sz / nodes.size()};
    }

    private double[] projectRaw3D(double x, double y, double z) {
        double cy = Math.cos(yaw3D);
        double sy = Math.sin(yaw3D);
        double x1 = x * cy - z * sy;
        double z1 = x * sy + z * cy;

        double cp = Math.cos(pitch3D);
        double sp = Math.sin(pitch3D);
        double y2 = y * cp - z1 * sp;
        double z2 = y * sp + z1 * cp;
        return new double[] {x1, -y2, z2};
    }

    private double[] project3DToScreen(double rx, double ry, double rz) {
        double[] raw = projectRaw3D(rx, ry, rz);
        double sx = canvasX + canvasW * 0.5 + pan3DX + raw[0] * zoom3D;
        double sy = canvasY + canvasH * 0.5 + pan3DY + raw[1] * zoom3D;
        return new double[] {sx, sy, raw[2]};
    }

    private static int segmentColor(byte kind, boolean bright) {
        int base =
                switch (kind) {
                    case NetworkTopologySnapshot.EDGE_CRAFTING_CABLE -> 0xFF56E088;
                    case NetworkTopologySnapshot.EDGE_WIRELESS -> 0xFF4AD8FF;
                    case NetworkTopologySnapshot.EDGE_DIMENSIONAL -> 0xFFC582FF;
                    default -> 0xFF2CA8C9;
                };
        return bright ? base : dimColor(base, 0.35f);
    }

    private static int heatColor(int fe, int maxFe) {
        float ratio = maxFe <= 0 ? 0f : Math.clamp(fe / (float) maxFe, 0f, 1f);
        if (ratio < 0.35f) {
            return 0xFF5CE092; // cool green
        }
        if (ratio < 0.70f) {
            return 0xFFF2C84B; // warm amber
        }
        return 0xFFFF5E54; // hot red
    }

    private static int dimColor(int argb, float factor) {
        int a = (argb >>> 24) & 0xFF;
        int r = (int) (((argb >>> 16) & 0xFF) * factor);
        int g = (int) (((argb >>> 8) & 0xFF) * factor);
        int b = (int) ((argb & 0xFF) * factor);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static void drawLine(
            GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color, int thickness, boolean dashed) {
        int dx = x1 - x0;
        int dy = y1 - y0;
        int steps = Math.max(Math.abs(dx), Math.abs(dy));
        if (steps == 0) {
            g.fill(x0, y0, x0 + thickness, y0 + thickness, color);
            return;
        }
        if (dx == 0 && !dashed) {
            int yMin = Math.min(y0, y1);
            int yMax = Math.max(y0, y1);
            g.fill(x0 - thickness / 2, yMin, x0 - thickness / 2 + thickness, yMax + 1, color);
            return;
        }
        if (dy == 0 && !dashed) {
            int xMin = Math.min(x0, x1);
            int xMax = Math.max(x0, x1);
            g.fill(xMin, y0 - thickness / 2, xMax + 1, y0 - thickness / 2 + thickness, color);
            return;
        }
        int stepStride = Math.max(1, steps / 300);
        int half = thickness / 2;
        for (int i = 0; i <= steps; i += stepStride) {
            if (dashed && ((i / 5) & 1) == 1) {
                continue;
            }
            int px = x0 + (dx * i) / steps;
            int py = y0 + (dy * i) / steps;
            g.fill(px - half, py - half, px - half + thickness, py - half + thickness, color);
        }
    }

    private static void drawTab(
            GuiGraphicsExtractor g, int x, int y, int w, int h, boolean active, int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        int bg = active ? 0xFF1E3240 : (hover ? 0xFF262D38 : 0xFF171B22);
        int border = active ? CYAN : (hover ? 0xFF6B8599 : BORDER);
        g.fill(x, y, x + w, y + h, bg);
        g.outline(x, y, w, h, border);
    }

    private void drawChip(
            GuiGraphicsExtractor g,
            int x,
            int y,
            int w,
            int h,
            String label,
            boolean active,
            int accent,
            int mouseX,
            int mouseY) {
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        int bg = active ? 0xFF1D3140 : (hover ? 0xFF232C38 : 0xFF141A23);
        int border = active ? accent : (hover ? 0xFF607488 : 0xFF33404E);
        g.fill(x, y, x + w, y + h, bg);
        g.outline(x, y, w, h, border);
        g.centeredText(font, Component.literal(label), x + w / 2, y + (h - 8) / 2, active ? 0xFFFFFFFF : accent);
    }

    private String fit(String value, int maxWidth) {
        if (value == null) {
            return "";
        }
        if (font.width(value) <= maxWidth) {
            return value;
        }
        return font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width("…"))) + "…";
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.gui.popScreenLayer();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
