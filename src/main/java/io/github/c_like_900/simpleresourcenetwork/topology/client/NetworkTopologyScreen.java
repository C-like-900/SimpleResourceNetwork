package io.github.c_like_900.simpleresourcenetwork.topology.client;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT;

import com.mojang.blaze3d.platform.InputConstants;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.topology.NetworkTopologySnapshot;
import io.github.c_like_900.simpleresourcenetwork.topology.TopologyFeature;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Hardware-accelerated interactive 3D &amp; 2D Top-Down Network Topology Map pushed as a clean layer over {@code
 * ControllerScreen}.
 *
 * <ul>
 *   <li><b>3D Вид (default):</b> real 3D Minecraft block models rendered via MC 26.2 {@link Topology3DRenderer} with
 *       FBO caching, viewport culling, 3D industrial cable conduits, wireless beams, and smooth 144 FPS orbit/pan/zoom.
 *   <li><b>2D План:</b> crisp orthographic top-down view of the real blocks from above with zero per-Y-layer clutter,
 *       direct ray-stack cycling, and cardinal compass markers.
 *   <li><b>Diagnostics:</b> 1-click category filters, FE/t heat map, problem filter, live search, and X-Ray «Показать в
 *       мире» world beacon.
 * </ul>
 */
public final class NetworkTopologyScreen extends Screen {
    private static final int BG_BACKDROP = 0xD80A0D13;
    private static final int BG_PANEL = 0xFF151A22;
    private static final int BG_HEADER = 0xFF10151D;
    private static final int BG_VIEWPORT_TOP = 0xFF0A111B;
    private static final int BG_VIEWPORT_BOT = 0xFF101C2B;
    private static final int BG_SIDEBAR = 0xFF121720;
    private static final int BG_CARD = 0xFF171E29;
    private static final int BORDER_OUTER = 0xFF39647E;
    private static final int BORDER_SUBTLE = 0xFF283646;
    private static final int CYAN = 0xFF4BE5FF;
    private static final int GOLD = 0xFFF2C84B;
    private static final int GREEN = 0xFF56E394;
    private static final int RED = 0xFFFF665E;
    private static final int TEXT = 0xFFEAF0F7;
    private static final int MUTED = 0xFF8C9EAE;

    private static final int HEADER_H = 28;
    private static final int DOCK_H = 22;
    private static final int ROW_H = 20;
    private static final int INSPECTOR_H = 100;

    static final int FILTER_ALL = 0;
    static final int FILTER_STORAGE = 1;
    static final int FILTER_CRAFTING = 2;
    static final int FILTER_BUS = 3;
    static final int FILTER_MACHINE = 4;
    static final int FILTER_HEATMAP = 5;
    static final int FILTER_PROBLEMS = 6;

    private static final String[] FILTER_LABELS = {"Все", "Хранилища", "Крафт", "Шины", "Машины", "FE/т", "Проблемы"};

    private static final float DEFAULT_YAW_3D = -38.0f;
    private static final float DEFAULT_PITCH_3D = 30.0f;
    private static final float PITCH_2D = 90.0f;
    private static final float MIN_SCALE = 3.0f;
    private static final float MAX_SCALE = 48.0f;

    private record ChipRect(int id, int x, int y, int w, int h, String label) {}

    private final int controllerContainerId;
    private @Nullable NetworkTopologySnapshot snapshot;
    private Topology3DScene scene = Topology3DScene.EMPTY;

    private String activeDimension = "";
    private boolean mode3D = true; // Real 3D blocks by default!
    private int filterMode = FILTER_ALL;
    private int maxCutY = Integer.MAX_VALUE; // Optional ceiling cutoff only for tall multi-story bases
    private int dimMinY;
    private int dimMaxY;
    private int selectedNodeId = -1;
    private int hoveredNodeId = -1;
    private String searchQuery = "";
    private int listScroll;

    // Smooth spring-damped camera state (current + target so FBO cache engages immediately once settled)
    private float yaw = DEFAULT_YAW_3D;
    private float targetYaw = DEFAULT_YAW_3D;
    private float pitch = DEFAULT_PITCH_3D;
    private float targetPitch = DEFAULT_PITCH_3D;
    private float panX;
    private float targetPanX;
    private float panY;
    private float targetPanY;
    private float scale = 18.0f;
    private float targetScale = 18.0f;

    // Remembered 3D orbit angles when toggling temporarily to 2D Top-Down and back
    private float saved3DYaw = DEFAULT_YAW_3D;
    private float saved3DPitch = DEFAULT_PITCH_3D;

    private long lastFrameNanos;
    private boolean draggingCanvas;
    private int dragButton;
    private double dragStartX;
    private double dragStartY;
    private boolean didDrag;

    // Layout metrics
    private int left;
    private int top;
    private int panelW;
    private int panelH;
    private int sidebarW;
    private int canvasX;
    private int canvasY;
    private int canvasW;
    private int canvasH;
    private int dockY;
    private int sidebarX;
    private int listY;
    private int listH;

    private final List<ChipRect> filterChips = new ArrayList<>();
    private final List<ChipRect> dimChips = new ArrayList<>();
    private final Map<String, ItemStack> iconCache = new HashMap<>();
    private List<Topology3DScene.RenderBlock> lastHoveredRay = List.of();
    private ItemStack controllerIcon = ItemStack.EMPTY;

    private EditBox searchBox;
    private DarkButton locateButton;

    public NetworkTopologyScreen(int controllerContainerId) {
        super(Component.literal("Схема сети"));
        this.controllerContainerId = controllerContainerId;
    }

    /** Opens the GPU 3D Network Topology Map cleanly as a layer over ControllerScreen without closing the menu. */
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
            maxCutY = Integer.MAX_VALUE;
        }
        recomputeDimYBounds();
        rebuildScene();
        if (firstLoad) {
            if (!incoming.nodes().isEmpty()) {
                selectedNodeId = incoming.nodes().getFirst().id();
            }
            resetCameraToFit(true);
        } else if (findNodeById(selectedNodeId) == null && !incoming.nodes().isEmpty()) {
            selectedNodeId = incoming.nodes().getFirst().id();
        }
        updateLocateButton();
    }

    private void recomputeDimYBounds() {
        int lo = Integer.MAX_VALUE;
        int hi = Integer.MIN_VALUE;
        if (snapshot != null) {
            for (NetworkTopologySnapshot.TopologyNode n : snapshot.nodes()) {
                if (n.dimension().equals(activeDimension)) {
                    lo = Math.min(lo, n.pos().getY());
                    hi = Math.max(hi, n.pos().getY());
                }
            }
        }
        if (lo == Integer.MAX_VALUE) {
            dimMinY = 0;
            dimMaxY = 0;
        } else {
            dimMinY = lo;
            dimMaxY = hi;
        }
        if (maxCutY != Integer.MAX_VALUE && (maxCutY < dimMinY || maxCutY >= dimMaxY)) {
            maxCutY = Integer.MAX_VALUE;
        }
    }

    private void rebuildScene() {
        scene =
                Topology3DScene.build(
                        snapshot,
                        activeDimension,
                        filterMode,
                        maxCutY,
                        minecraft != null ? minecraft.level : null,
                        Topology3DScene.nextGlobalVersion());
    }

    @Override
    protected void init() {
        lastFrameNanos = System.nanoTime();
        controllerIcon = new ItemStack(ModItems.CONTROLLER.get());

        int pad = width >= 520 ? 10 : 4;
        left = pad;
        top = pad;
        panelW = Math.max(380, width - pad * 2);
        panelH = Math.max(220, height - pad * 2);

        sidebarW = panelW >= 580 ? 204 : (panelW >= 480 ? 176 : 154);
        int bodyTop = top + HEADER_H + 6;
        int bodyBottom = top + panelH - 8;

        canvasX = left + 8;
        canvasY = bodyTop;
        canvasW = Math.max(180, panelW - sidebarW - 22);
        canvasH = Math.max(120, bodyBottom - bodyTop - DOCK_H - 4);
        dockY = canvasY + canvasH + 4;

        sidebarX = canvasX + canvasW + 6;
        listY = bodyTop + 22;
        listH = Math.max(44, bodyBottom - listY - INSPECTOR_H - 6);

        // Top-right header buttons with generous widths
        int btnY = top + 5;
        int closeX = left + panelW - 8 - 46;
        int resetX = closeX - 4 - 46;
        int refreshX = resetX - 4 - 64;
        addRenderableWidget(
                DarkButton.builder(Component.literal("Обновить"), b -> requestRefresh())
                        .bounds(refreshX, btnY, 64, 18)
                        .build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("Сброс"), b -> resetCameraToFit(false))
                        .bounds(resetX, btnY, 46, 18)
                        .build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("Назад"), b -> onClose()).bounds(closeX, btnY, 46, 18).build());

        // Right sidebar search box
        searchBox =
                addRenderableWidget(
                        new EditBox(font, sidebarX, bodyTop, sidebarW, 18, Component.literal("Поиск устройства")));
        searchBox.setMaxLength(40);
        searchBox.setHint(Component.literal("Поиск устройства..."));
        searchBox.setValue(searchQuery);
        searchBox.setResponder(
                q -> {
                    searchQuery = q;
                    listScroll = 0;
                });

        // Inspector bottom action button
        int inspectorTop = bodyBottom - INSPECTOR_H;
        locateButton =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("Показать в мире"), b -> highlightSelectedInWorld())
                                .bounds(sidebarX + 6, inspectorTop + INSPECTOR_H - 23, sidebarW - 12, 18)
                                .build());

        updateLocateButton();
        if (snapshot != null && scale == 18.0f && panX == 0f && panY == 0f) {
            resetCameraToFit(true);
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
                        ? Topology3DScene.heatColor(node.energyPerTick(), scene.maxEnergyFe())
                        : NetworkTopologySnapshot.categoryColor(node.category());
        NetworkWaypointRenderer.highlight(node.pos(), node.dimension(), node.label(), color);
        if (minecraft != null) {
            minecraft.gui.popScreenLayer();
            if (minecraft.player != null) {
                minecraft.player.closeContainer();
            } else {
                minecraft.gui.setScreen(null);
            }
        }
    }

    private void setMode3D(boolean enable3D) {
        if (this.mode3D == enable3D) {
            return;
        }
        if (this.mode3D) {
            saved3DYaw = targetYaw;
            saved3DPitch = targetPitch;
        }
        this.mode3D = enable3D;
        if (enable3D) {
            targetYaw = saved3DYaw;
            targetPitch = saved3DPitch;
        } else {
            targetYaw = 0.0f;
            targetPitch = PITCH_2D;
        }
        fitScaleToScene(false);
    }

    private void resetCameraToFit(boolean immediate) {
        if (mode3D) {
            targetYaw = DEFAULT_YAW_3D;
            targetPitch = DEFAULT_PITCH_3D;
            saved3DYaw = DEFAULT_YAW_3D;
            saved3DPitch = DEFAULT_PITCH_3D;
        } else {
            targetYaw = 0.0f;
            targetPitch = PITCH_2D;
        }
        targetPanX = 0.0f;
        targetPanY = 0.0f;
        fitScaleToScene(immediate);
        if (immediate) {
            yaw = targetYaw;
            pitch = targetPitch;
            panX = targetPanX;
            panY = targetPanY;
            scale = targetScale;
        }
    }

    private void fitScaleToScene(boolean immediate) {
        float spanX = Math.max(4.0f, (scene.maxX() - scene.minX() + 1) + 2.5f);
        float spanZ = Math.max(4.0f, (scene.maxZ() - scene.minZ() + 1) + 2.5f);
        float spanY = Math.max(2.0f, (scene.maxY() - scene.minY() + 1) + 1.5f);
        float fitted;
        if (mode3D) {
            float diag = (float) Math.sqrt(spanX * spanX + spanZ * spanZ) * 0.92f + 1.8f;
            float vert = diag * 0.52f + spanY * 0.95f + 1.5f;
            fitted = Math.min((canvasW - 36.0f) / diag, (canvasH - 36.0f) / vert);
        } else {
            fitted = Math.min((canvasW - 44.0f) / spanX, (canvasH - 44.0f) / spanZ);
        }
        targetScale = Math.clamp(fitted, MIN_SCALE, 34.0f);
        if (immediate) {
            scale = targetScale;
        }
    }

    private void centerOnNode(NetworkTopologySnapshot.TopologyNode node) {
        if (node == null) {
            return;
        }
        if (!node.dimension().equals(activeDimension)) {
            activeDimension = node.dimension();
            maxCutY = Integer.MAX_VALUE;
            recomputeDimYBounds();
            rebuildScene();
        }
        if (maxCutY != Integer.MAX_VALUE && node.pos().getY() > maxCutY) {
            maxCutY = Integer.MAX_VALUE;
            rebuildScene();
        }
        // Compute projected offset of this block center with zero pan, then pan to put it right at viewport center!
        Matrix4f m = Topology3DRenderer.buildViewMatrix(scene, targetYaw, targetPitch, 0.0f, 0.0f);
        BlockPos p = node.pos();
        Vector4f v = m.transform(new Vector4f(p.getX() + 0.5f, p.getY() + 0.5f, p.getZ() + 0.5f, 1.0f));
        targetPanX = -v.x;
        targetPanY = -v.y;
        if (targetScale < 16.0f) {
            targetScale = 20.0f;
        }
    }

    private List<NetworkTopologySnapshot.TopologyNode> filteredSidebarNodes() {
        if (snapshot == null) {
            return List.of();
        }
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
        List<NetworkTopologySnapshot.TopologyNode> out = new ArrayList<>();
        for (NetworkTopologySnapshot.TopologyNode n : snapshot.nodes()) {
            if (!n.dimension().equals(activeDimension)) {
                continue;
            }
            if (!Topology3DScene.matchesFilter(n, filterMode)) {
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

    private boolean showHeightCutoffControl() {
        return (dimMaxY - dimMinY) >= 4;
    }

    private int tab3DX() {
        int refreshX = left + panelW - 8 - 46 - 4 - 46 - 4 - 64;
        int desired = left + panelW / 2 - 72;
        return Math.min(desired, refreshX - 134);
    }

    private int tab2DX() {
        return tab3DX() + 62;
    }

    private int cutControlX() {
        return canvasX + canvasW - 116;
    }

    private int cutControlY() {
        return canvasY + 6;
    }

    // =========================================================================
    // Input Handling
    // =========================================================================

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
            // 1. Segmented camera toggle: 3D Вид | 2D План
            if (my >= top + 5 && my < top + 23) {
                if (mx >= tab3DX() && mx < tab3DX() + 58) {
                    setMode3D(true);
                    return true;
                }
                if (mx >= tab2DX() && mx < tab2DX() + 64) {
                    setMode3D(false);
                    return true;
                }
                for (ChipRect dc : dimChips) {
                    if (mx >= dc.x() && mx < dc.x() + dc.w() && my >= dc.y() && my < dc.y() + dc.h()) {
                        if (snapshot != null && dc.id() >= 0 && dc.id() < snapshot.dimensions().size()) {
                            activeDimension = snapshot.dimensions().get(dc.id());
                            maxCutY = Integer.MAX_VALUE;
                            listScroll = 0;
                            recomputeDimYBounds();
                            rebuildScene();
                            resetCameraToFit(false);
                        }
                        return true;
                    }
                }
            }

            // 2. Optional tall-base height cutoff controls (top-right inside viewport)
            if (showHeightCutoffControl()) {
                int cx = cutControlX();
                int cy = cutControlY();
                if (my >= cy && my < cy + 16) {
                    if (mx >= cx && mx < cx + 16) {
                        stepCutY(-1);
                        return true;
                    }
                    if (mx >= cx + 18 && mx < cx + 92) {
                        maxCutY = Integer.MAX_VALUE;
                        rebuildScene();
                        return true;
                    }
                    if (mx >= cx + 94 && mx < cx + 110) {
                        stepCutY(1);
                        return true;
                    }
                }
            }

            // 3. Bottom filter dock pills
            for (ChipRect chip : filterChips) {
                if (mx >= chip.x() && mx < chip.x() + chip.w() && my >= chip.y() && my < chip.y() + chip.h()) {
                    if (filterMode != chip.id()) {
                        filterMode = chip.id();
                        listScroll = 0;
                        rebuildScene();
                    }
                    return true;
                }
            }

            // 4. Right sidebar device list click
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

        // 5. Viewport drag/click start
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

    private void stepCutY(int delta) {
        if (maxCutY == Integer.MAX_VALUE) {
            maxCutY = delta < 0 ? dimMaxY - 1 : dimMinY;
        } else {
            int next = maxCutY + delta;
            if (next >= dimMaxY) {
                maxCutY = Integer.MAX_VALUE;
            } else {
                maxCutY = Math.max(dimMinY, next);
            }
        }
        rebuildScene();
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (draggingCanvas && event.button() == dragButton) {
            if (!didDrag && Math.hypot(event.x() - dragStartX, event.y() - dragStartY) > 3.0) {
                didDrag = true;
            }
            boolean shiftPan = isShiftDown();
            if (mode3D && dragButton == GLFW_MOUSE_BUTTON_LEFT && !shiftPan) {
                targetYaw += (float) (deltaX * 0.55);
                targetPitch = Math.clamp(targetPitch + (float) (deltaY * 0.45), 6.0f, 84.0f);
                yaw = targetYaw;
                pitch = targetPitch;
            } else {
                float dPanX = (float) (deltaX / Math.max(1.0f, scale));
                float dPanY = (float) (deltaY / Math.max(1.0f, scale));
                targetPanX += dPanX;
                targetPanY += dPanY;
                panX = targetPanX;
                panY = targetPanY;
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
                List<Topology3DScene.RenderBlock> hits =
                        Topology3DRenderer.pickAllBlocksOnRay(
                                event.x(),
                                event.y(),
                                scene,
                                yaw,
                                pitch,
                                panX,
                                panY,
                                scale,
                                canvasX + 1,
                                canvasY + 1,
                                canvasX + canvasW - 1,
                                canvasY + canvasH - 1);
                if (!hits.isEmpty()) {
                    int chosenId = hits.getFirst().node().id();
                    // In 2D Top-Down view, clicking the same stacked column cycles through devices below!
                    if (!mode3D && hits.size() > 1) {
                        for (int i = 0; i < hits.size(); i++) {
                            if (hits.get(i).node().id() == selectedNodeId) {
                                chosenId = hits.get((i + 1) % hits.size()).node().id();
                                break;
                            }
                        }
                    }
                    selectedNodeId = chosenId;
                    updateLocateButton();
                }
            }
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= sidebarX && mouseX < sidebarX + sidebarW && mouseY >= listY && mouseY < listY + listH) {
            int visibleRows = Math.max(1, listH / ROW_H);
            int maxScroll = Math.max(0, filteredSidebarNodes().size() - visibleRows);
            if (maxScroll > 0) {
                listScroll = Math.clamp(listScroll + (scrollY < 0 ? 1 : -1), 0, maxScroll);
                return true;
            }
        }
        if (mouseX >= canvasX && mouseX < canvasX + canvasW && mouseY >= canvasY && mouseY < canvasY + canvasH) {
            float factor = scrollY > 0 ? 1.16f : (1.0f / 1.16f);
            float nextScale = Math.clamp(targetScale * factor, MIN_SCALE, MAX_SCALE);
            // Zoom cleanly toward the cursor position in both 3D and 2D!
            if (Math.abs(nextScale - targetScale) > 0.01f) {
                float cx = canvasX + canvasW * 0.5f;
                float cy = canvasY + canvasH * 0.5f;
                float relX = (float) (mouseX - cx);
                float relY = (float) (mouseY - cy);
                float scaleChange = (1.0f / nextScale) - (1.0f / targetScale);
                targetPanX += relX * scaleChange;
                targetPanY += relY * scaleChange;
                targetScale = nextScale;
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private boolean isShiftDown() {
        if (minecraft == null) {
            return false;
        }
        var w = minecraft.getWindow();
        return InputConstants.isKeyDown(w, GLFW.GLFW_KEY_LEFT_SHIFT)
                || InputConstants.isKeyDown(w, GLFW.GLFW_KEY_RIGHT_SHIFT);
    }

    // =========================================================================
    // Rendering
    // =========================================================================

    private void stepSmoothCamera() {
        long now = System.nanoTime();
        double dt = lastFrameNanos == 0L ? 0.0 : Math.clamp((now - lastFrameNanos) / 1_000_000_000.0, 0.0, 0.08);
        lastFrameNanos = now;
        float alpha = 1.0f - (float) Math.exp(-16.0 * dt);
        yaw = dampSnap(yaw, targetYaw, alpha, 0.02f);
        pitch = dampSnap(pitch, targetPitch, alpha, 0.02f);
        panX = dampSnap(panX, targetPanX, alpha, 0.002f);
        panY = dampSnap(panY, targetPanY, alpha, 0.002f);
        scale = dampSnap(scale, targetScale, alpha, 0.01f);
    }

    private static float dampSnap(float cur, float target, float alpha, float eps) {
        if (Math.abs(target - cur) <= eps) {
            return target;
        }
        return cur + (target - cur) * alpha;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, BG_BACKDROP);
        graphics.fill(left, top, left + panelW, top + panelH, BG_PANEL);
        graphics.outline(left, top, panelW, panelH, BORDER_OUTER);

        // Header strip
        graphics.fill(left + 1, top + 1, left + panelW - 1, top + HEADER_H, BG_HEADER);
        graphics.fill(left + 1, top + HEADER_H, left + panelW - 1, top + HEADER_H + 1, 0x664BE5FF);

        // Viewport background gradient
        graphics.fillGradient(canvasX, canvasY, canvasX + canvasW, canvasY + canvasH, BG_VIEWPORT_TOP, BG_VIEWPORT_BOT);
        graphics.outline(canvasX, canvasY, canvasW, canvasH, BORDER_SUBTLE);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        stepSmoothCamera();

        // Update hovered 3D block via exact ray-AABB picking only when cursor is inside viewport
        if (snapshot != null
                && !draggingCanvas
                && mouseX > canvasX
                && mouseX < canvasX + canvasW - 1
                && mouseY > canvasY
                && mouseY < canvasY + canvasH - 1) {
            lastHoveredRay =
                    Topology3DRenderer.pickAllBlocksOnRay(
                            mouseX,
                            mouseY,
                            scene,
                            yaw,
                            pitch,
                            panX,
                            panY,
                            scale,
                            canvasX + 1,
                            canvasY + 1,
                            canvasX + canvasW - 1,
                            canvasY + canvasH - 1);
            hoveredNodeId = lastHoveredRay.isEmpty() ? -1 : lastHoveredRay.getFirst().node().id();
        } else {
            lastHoveredRay = List.of();
            hoveredNodeId = -1;
        }

        // 1. Background chrome
        extractBackground(graphics, mouseX, mouseY, delta);

        // 2. Submit GPU-accelerated real 3D block scene via PictureInPictureRenderer (FBO cached!)
        if (snapshot != null && !scene.blocks().isEmpty()) {
            boolean showAccentFrames = filterMode == FILTER_HEATMAP || filterMode == FILTER_PROBLEMS;
            graphics.submitPictureInPictureRenderState(
                    new Topology3DRenderState(
                            scene,
                            yaw,
                            pitch,
                            panX,
                            panY,
                            selectedNodeId,
                            hoveredNodeId,
                            showAccentFrames,
                            !mode3D,
                            canvasX + 1,
                            canvasY + 1,
                            canvasX + canvasW - 1,
                            canvasY + canvasH - 1,
                            scale,
                            graphics.peekScissorStack()));
        }

        // 3. Draw crisp 2D overlays cleanly ON TOP of the 3D PiP texture
        graphics.nextStratum();
        renderHeader(graphics, mouseX, mouseY);
        renderViewportOverlay(graphics, mouseX, mouseY);
        renderFilterDock(graphics, mouseX, mouseY);
        renderSidebar(graphics, mouseX, mouseY);

        // 4. Widgets (DarkButtons + EditBox)
        super.extractRenderState(graphics, mouseX, mouseY, delta);

        // 5. Crisp hover tooltip for hovered real 3D block
        if (!lastHoveredRay.isEmpty()) {
            renderHoveredTooltip(graphics, mouseX, mouseY);
        }
    }

    private void renderHeader(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        // Left: Controller icon + title + compact live telemetry
        g.item(controllerIcon, left + 8, top + 6);
        g.text(font, Component.literal("Схема сети"), left + 28, top + 6, CYAN, false);

        if (snapshot != null) {
            int dotColor = snapshot.hasConflict() ? RED : snapshot.networkActive() ? GREEN : MUTED;
            g.fill(left + 28, top + 18, left + 32, top + 22, dotColor);
            String stats =
                    snapshot.totalFunctionalNodes()
                            + " устр. · "
                            + snapshot.totalCables()
                            + " труб · "
                            + snapshot.totalDrainFePerTick()
                            + " FE/т";
            int maxStatsW = Math.max(40, tab3DX() - (left + 38) - 8);
            g.text(font, Component.literal(fit(stats, maxStatsW)), left + 36, top + 16, MUTED, false);
        }

        // Center: sleek segmented camera mode toggle (3D Вид | 2D План)
        drawSegmentedTab(g, tab3DX(), top + 5, 58, 18, "3D Вид", mode3D, mouseX, mouseY);
        drawSegmentedTab(g, tab2DX(), top + 5, 64, 18, "2D План", !mode3D, mouseX, mouseY);

        // Optional dimension pills ONLY when network spans >1 dimension
        dimChips.clear();
        if (snapshot != null && snapshot.dimensions().size() > 1) {
            int dx = tab2DX() + 70;
            int maxRight = left + panelW - 172;
            for (int i = 0; i < snapshot.dimensions().size(); i++) {
                String d = snapshot.dimensions().get(i);
                String name = NetworkWaypointRenderer.shortDimName(d);
                int cw = font.width(name) + 10;
                if (dx + cw > maxRight) {
                    break;
                }
                boolean act = d.equals(activeDimension);
                drawChip(g, dx, top + 6, cw, 16, name, act, act ? GOLD : MUTED, mouseX, mouseY);
                dimChips.add(new ChipRect(i, dx, top + 6, cw, 16, name));
                dx += cw + 3;
            }
        }
    }

    private void renderViewportOverlay(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (snapshot == null) {
            g.centeredText(
                    font,
                    Component.literal("Сканирование топологии сети..."),
                    canvasX + canvasW / 2,
                    canvasY + canvasH / 2 - 4,
                    CYAN);
            return;
        }
        if (scene.blocks().isEmpty()) {
            String emptyMsg =
                    filterMode == FILTER_PROBLEMS
                            ? "Проблемных устройств не обнаружено"
                            : "Нет устройств, подходящих под фильтр";
            g.centeredText(
                    font,
                    Component.literal(emptyMsg),
                    canvasX + canvasW / 2,
                    canvasY + canvasH / 2 - 4,
                    filterMode == FILTER_PROBLEMS ? GREEN : MUTED);
        }

        // Cardinal compass markers & subtle vertical-stack badges ONLY in 2D Top-Down view
        if (!mode3D) {
            render2DStackBadges(g);
            g.centeredText(font, Component.literal("С"), canvasX + canvasW / 2, canvasY + 5, 0x998AB2D4);
            g.centeredText(font, Component.literal("Ю"), canvasX + canvasW / 2, canvasY + canvasH - 13, 0x998AB2D4);
            g.text(font, Component.literal("З"), canvasX + 6, canvasY + canvasH / 2 - 4, 0x998AB2D4, false);
            g.text(font, Component.literal("В"), canvasX + canvasW - 12, canvasY + canvasH / 2 - 4, 0x998AB2D4, false);
        }

        // Optional unobtrusive height cutoff ONLY for tall multi-story bases (maxY - minY >= 4)
        if (showHeightCutoffControl()) {
            int cx = cutControlX();
            int cy = cutControlY();
            String cutLbl = maxCutY == Integer.MAX_VALUE ? "Срез Y: Все" : "Y ≤ " + maxCutY;
            drawChip(g, cx, cy, 16, 16, "−", false, TEXT, mouseX, mouseY);
            drawChip(
                    g,
                    cx + 18,
                    cy,
                    74,
                    16,
                    cutLbl,
                    maxCutY != Integer.MAX_VALUE,
                    maxCutY != Integer.MAX_VALUE ? GOLD : MUTED,
                    mouseX,
                    mouseY);
            drawChip(g, cx + 94, cy, 16, 16, "+", false, TEXT, mouseX, mouseY);
        }

        // Clean single-line control hint tucked softly at bottom-right (guaranteed clear of 2D "Ю" compass!)
        String hint = mode3D ? "ЛКМ: вращать · ПКМ: сдвиг · Колесо: зум" : "ЛКМ: сдвиг · Клик: слой · Колесо: зум";
        int hw = font.width(hint);
        int maxHintW = mode3D ? canvasW - 16 : canvasW / 2 - 20;
        if (hw > maxHintW && !mode3D) {
            hint = "ЛКМ: сдвиг · Колесо: зум";
            hw = font.width(hint);
        }
        if (hw <= maxHintW) {
            int hx = canvasX + canvasW - 8 - hw;
            int hy = canvasY + canvasH - 13;
            g.fill(hx - 4, hy - 2, hx + hw + 4, hy + 10, 0x880B121C);
            g.text(font, Component.literal(hint), hx, hy, 0xBB8CA6BE, false);
        }
    }

    private void render2DStackBadges(GuiGraphicsExtractor g) {
        if (scene.blocks().size() < 2) {
            return;
        }
        Map<Long, int[]> stacks = new HashMap<>();
        for (Topology3DScene.RenderBlock rb : scene.blocks()) {
            BlockPos p = rb.node().pos();
            long xz = (((long) p.getX()) << 32) ^ (p.getZ() & 0xFFFFFFFFL);
            int[] entry = stacks.get(xz);
            if (entry == null) {
                stacks.put(xz, new int[] {p.getX(), p.getY(), p.getZ(), 1});
            } else {
                entry[1] = Math.max(entry[1], p.getY());
                entry[3]++;
            }
        }
        g.enableScissor(canvasX + 1, canvasY + 1, canvasX + canvasW - 1, canvasY + canvasH - 1);
        for (int[] s : stacks.values()) {
            if (s[3] < 2) {
                continue;
            }
            Vec3 corner =
                    Topology3DRenderer.projectToScreen(
                            new Vec3(s[0] + 1.0, s[1] + 1.0, s[2] + 1.0),
                            scene,
                            yaw,
                            pitch,
                            panX,
                            panY,
                            scale,
                            canvasX + 1,
                            canvasY + 1,
                            canvasX + canvasW - 1,
                            canvasY + canvasH - 1);
            String badge = "×" + s[3];
            int bw = font.width(badge) + 4;
            int bx = (int) Math.round(corner.x) - bw + 3;
            int by = (int) Math.round(corner.y) - 9;
            if (bx + bw < canvasX || bx > canvasX + canvasW || by + 10 < canvasY || by > canvasY + canvasH) {
                continue;
            }
            g.fill(bx, by, bx + bw, by + 10, 0xDD0B1522);
            g.outline(bx, by, bw, 10, CYAN);
            g.text(font, Component.literal(badge), bx + 2, by + 1, CYAN, false);
        }
        g.disableScissor();
    }

    private void renderFilterDock(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.fill(canvasX, dockY, canvasX + canvasW, dockY + DOCK_H, BG_HEADER);
        g.outline(canvasX, dockY, canvasW, DOCK_H, BORDER_SUBTLE);

        filterChips.clear();
        int fx = canvasX + 4;
        int fy = dockY + 3;
        for (int i = 0; i < FILTER_LABELS.length; i++) {
            String lbl = FILTER_LABELS[i];
            int cw = font.width(lbl) + 10;
            if (fx + cw > canvasX + canvasW - 4) {
                break;
            }
            boolean act = filterMode == i;
            int accent = i == FILTER_HEATMAP ? GOLD : i == FILTER_PROBLEMS ? RED : CYAN;
            drawChip(g, fx, fy, cw, 16, lbl, act, act ? accent : MUTED, mouseX, mouseY);
            filterChips.add(new ChipRect(i, fx, fy, cw, 16, lbl));
            fx += cw + 3;
        }
    }

    private void renderSidebar(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        // Scrollable device list panel
        g.fill(sidebarX, listY, sidebarX + sidebarW, listY + listH, BG_SIDEBAR);
        g.outline(sidebarX, listY, sidebarW, listH, BORDER_SUBTLE);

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
            int maxEnergy = scene.maxEnergyFe();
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
                int rowBg = isSel ? 0xFF1D3648 : hover ? 0xFF1B2432 : (r % 2 == 0 ? 0xFF121720 : 0xFF151C26);
                g.fill(sidebarX + 1, ry + 1, sidebarX + contentW, ry + ROW_H - 1, rowBg);
                if (isSel) {
                    g.outline(sidebarX + 1, ry + 1, contentW - 1, ROW_H - 2, CYAN);
                }

                // Status indicator bar on left edge + real 16x16 block icon
                g.fill(
                        sidebarX + 2,
                        ry + 3,
                        sidebarX + 4,
                        ry + ROW_H - 3,
                        NetworkTopologySnapshot.statusColor(n.status()));
                g.item(iconFor(n.blockId()), sidebarX + 5, ry + 2);

                String rightTag = n.energyPerTick() + " FE";
                int tagW = font.width(rightTag);
                int tagColor =
                        filterMode == FILTER_HEATMAP
                                ? Topology3DScene.heatColor(n.energyPerTick(), maxEnergy)
                                : NetworkTopologySnapshot.statusColor(n.status());
                g.text(font, Component.literal(rightTag), sidebarX + contentW - 4 - tagW, ry + 6, tagColor, false);

                int maxNameW = Math.max(24, contentW - tagW - 30);
                g.text(
                        font,
                        Component.literal(fit(n.label(), maxNameW)),
                        sidebarX + 24,
                        ry + 6,
                        isSel ? 0xFFFFFFFF : TEXT,
                        false);
            }
            if (hasScroll) {
                int barX = sidebarX + sidebarW - 4;
                g.fill(barX, listY + 2, barX + 3, listY + listH - 2, 0xFF1E2633);
                int thumbH = Math.max(14, (listH - 4) * visibleRows / list.size());
                int thumbY = listY + 2 + (int) ((listH - 4 - thumbH) * (listScroll / (double) maxScroll));
                g.fill(barX, thumbY, barX + 3, thumbY + thumbH, CYAN);
            }
        }

        // Bottom Selected Device Inspector Card
        int insY = top + panelH - 8 - INSPECTOR_H;
        g.fill(sidebarX, insY, sidebarX + sidebarW, insY + INSPECTOR_H, BG_CARD);
        g.outline(sidebarX, insY, sidebarW, INSPECTOR_H, BORDER_SUBTLE);

        NetworkTopologySnapshot.TopologyNode sel = findNodeById(selectedNodeId);
        if (sel == null) {
            g.centeredText(
                    font, Component.literal("Кликните по блоку в 3D"), sidebarX + sidebarW / 2, insY + 34, MUTED);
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
        g.text(
                font,
                Component.literal(fit("Позиция: " + coords, sidebarW - 12)),
                sidebarX + 6,
                insY + 30,
                MUTED,
                false);

        int pct =
                snapshot != null && snapshot.totalDrainFePerTick() > 0
                        ? Math.min(100, (int) Math.round(100.0 * sel.energyPerTick() / snapshot.totalDrainFePerTick()))
                        : 0;
        String energyLine = "Питание: " + sel.energyPerTick() + " FE/т (" + pct + "%)";
        g.text(font, Component.literal(fit(energyLine, sidebarW - 12)), sidebarX + 6, insY + 41, GOLD, false);

        // Mini energy share bar
        int barX = sidebarX + 6;
        int barY = insY + 52;
        int barW = sidebarW - 12;
        g.fill(barX, barY, barX + barW, barY + 3, 0xFF253242);
        int fillW = Math.max(pct > 0 ? 2 : 0, (int) Math.round(barW * (pct / 100.0)));
        if (fillW > 0) {
            g.fill(
                    barX,
                    barY,
                    barX + fillW,
                    barY + 3,
                    Topology3DScene.heatColor(sel.energyPerTick(), scene.maxEnergyFe()));
        }

        g.text(font, Component.literal(fit(sel.summary(), sidebarW - 12)), sidebarX + 6, insY + 60, 0xFFB8DCF0, false);
    }

    private void renderHoveredTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        NetworkTopologySnapshot.TopologyNode n = lastHoveredRay.getFirst().node();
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
        if (!mode3D && lastHoveredRay.size() > 1) {
            lines.add(
                    Component.literal(
                                    "На вертикали ещё " + (lastHoveredRay.size() - 1) + " устр. (клик — переключить):")
                            .withStyle(ChatFormatting.GRAY));
            for (int i = 1; i < Math.min(4, lastHoveredRay.size()); i++) {
                NetworkTopologySnapshot.TopologyNode under = lastHoveredRay.get(i).node();
                lines.add(
                        Component.literal("  · " + under.label() + " (Y=" + under.pos().getY() + ")")
                                .withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        g.setTooltipForNextFrame(
                font, lines.stream().flatMap(l -> font.split(l, 220).stream()).toList(), mouseX, mouseY);
    }

    private void drawSegmentedTab(
            GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean active, int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        int bg = active ? 0xFF1C384A : (hover ? 0xFF212B38 : 0xFF151C26);
        int border = active ? CYAN : (hover ? 0xFF567089 : BORDER_SUBTLE);
        g.fill(x, y, x + w, y + h, bg);
        g.outline(x, y, w, h, border);
        if (active) {
            g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, CYAN);
        }
        g.centeredText(font, Component.literal(label), x + w / 2, y + (h - 8) / 2, active ? 0xFFFFFFFF : MUTED);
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
        int bg = active ? 0xFF1B3344 : (hover ? 0xFF202A36 : 0xFF141B24);
        int border = active ? accent : (hover ? 0xFF546A80 : BORDER_SUBTLE);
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
