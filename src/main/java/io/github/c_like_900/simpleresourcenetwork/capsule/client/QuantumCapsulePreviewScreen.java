package io.github.c_like_900.simpleresourcenetwork.capsule.client;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT;

import com.mojang.blaze3d.platform.InputConstants;

import io.github.c_like_900.simpleresourcenetwork.capsule.CapsuleFeature;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleData;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleItem;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleMath;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleSerializer;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Fullscreen GPU 3D Inspector for a filled {@link QuantumCapsuleItem}, triggered cleanly by holding {@code [W]} while
 * hovering any filled Quantum Capsule in any inventory, chest, or SRN Terminal.
 *
 * <p>Features smooth LMB orbit, RMB / Shift+LMB pan, scroll zoom, live 90° rotation preview, interactive Y-slice
 * ceiling cutoff, and a clickable right-hand contents inventory with real item icons and {@code [NBT]} badges.
 */
public final class QuantumCapsulePreviewScreen extends Screen {
    private static final int BG_BACKDROP = 0xDC080C12;
    private static final int BG_PANEL = 0xFF141A24;
    private static final int BG_HEADER = 0xFF0F141D;
    private static final int BG_VIEWPORT_TOP = 0xFF09101A;
    private static final int BG_VIEWPORT_BOT = 0xFF101C2C;
    private static final int BG_SIDEBAR = 0xFF111721;
    private static final int BORDER_OUTER = 0xFF477294;
    private static final int BORDER_SUBTLE = 0xFF283748;
    private static final int CYAN = 0xFF4BE5FF;
    private static final int PURPLE = 0xFFC084FC;
    private static final int TEXT = 0xFFEAF1F8;
    private static final int MUTED = 0xFF8B9EAE;

    private static final int HEADER_H = 28;
    private static final int ROW_H = 22;

    private record BlockSummaryRow(String blockId, ItemStack icon, String name, int count, int beCount) {}

    private final @Nullable Screen parentScreen;
    private final ItemStack capsuleStack;
    private final QuantumCapsuleData data;
    private QuantumCapsuleSerializer.DecodedCapsule decoded = QuantumCapsuleSerializer.DecodedCapsule.EMPTY;
    private final List<BlockSummaryRow> summaryRows = new ArrayList<>();

    private int rotationSteps;
    private int maxSliceY;
    private String highlightedBlockId = "";
    private int listScroll;

    private float yaw = -38.0f;
    private float targetYaw = -38.0f;
    private float pitch = 28.0f;
    private float targetPitch = 28.0f;
    private float panX;
    private float targetPanX;
    private float panY;
    private float targetPanY;
    private float scale = 18.0f;
    private float targetScale = 18.0f;
    private long lastFrameNanos;

    private boolean draggingOrbit;
    private boolean draggingPan;
    private double lastDragX;
    private double lastDragY;

    private int left;
    private int top;
    private int panelW;
    private int panelH;
    private int canvasX;
    private int canvasY;
    private int canvasW;
    private int canvasH;
    private int sidebarX;
    private int sidebarW;
    private int listY;
    private int listH;

    private DarkButton rotateBtn;
    private DarkButton sliceBtn;
    private ItemStack capsuleIcon = ItemStack.EMPTY;

    public QuantumCapsulePreviewScreen(ItemStack stack, @Nullable Screen parentScreen) {
        super(Component.translatable("screen.simple_resource_network.quantum_capsule_preview"));
        this.capsuleStack = stack.copy();
        this.parentScreen = parentScreen;
        this.data = QuantumCapsuleItem.getData(stack);
        this.rotationSteps = data.rotationSteps();
        this.maxSliceY = Math.max(0, data.sizeY() - 1);
    }

    public static void open(ItemStack stack, @Nullable Screen parentScreen) {
        Minecraft.getInstance().gui.setScreen(new QuantumCapsulePreviewScreen(stack, parentScreen));
    }

    public QuantumCapsuleSerializer.DecodedCapsule getDecoded() {
        return decoded;
    }

    public int getSummaryRowCount() {
        return summaryRows.size();
    }

    public int getRotationSteps() {
        return rotationSteps;
    }

    public int getMaxSliceY() {
        return maxSliceY;
    }

    public String getHighlightedBlockId() {
        return highlightedBlockId;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        lastFrameNanos = System.nanoTime();
        capsuleIcon = capsuleStack.isEmpty() ? new ItemStack(CapsuleFeature.CAPSULE_ITEM.get()) : capsuleStack.copy();

        if (decoded.isEmpty() && minecraft != null && minecraft.level != null && data.hasContent()) {
            decoded = QuantumCapsuleSerializer.decode(data, minecraft.level.registryAccess());
            maxSliceY = Math.max(0, decoded.sizeY() - 1);
            buildSummaryRows();
        }

        int pad = width >= 520 ? 12 : 6;
        left = pad;
        top = pad;
        panelW = Math.max(380, width - pad * 2);
        panelH = Math.max(220, height - pad * 2);

        sidebarW = panelW >= 580 ? 204 : (panelW >= 480 ? 178 : 154);
        int bodyTop = top + HEADER_H + 6;
        int bodyBottom = top + panelH - 8;

        canvasX = left + 8;
        canvasY = bodyTop;
        canvasW = Math.max(180, panelW - sidebarW - 22);
        canvasH = Math.max(130, bodyBottom - bodyTop);
        sidebarX = canvasX + canvasW + 6;
        listY = bodyTop + 20;
        listH = Math.max(50, bodyBottom - listY);

        int bx = left + panelW - 8;
        bx -= 60;
        addRenderableWidget(new DarkButton(bx, top + 5, 60, 18, Component.literal("Закрыть"), b -> onClose()));
        bx -= 54;
        addRenderableWidget(new DarkButton(bx, top + 5, 50, 18, Component.literal("Сброс"), b -> resetCamera(true)));
        bx -= 92;
        sliceBtn =
                addRenderableWidget(
                        new DarkButton(bx, top + 5, 88, 18, Component.literal(sliceLabel()), b -> cycleSliceY()));
        bx -= 90;
        rotateBtn =
                addRenderableWidget(
                        new DarkButton(bx, top + 5, 86, 18, Component.literal(rotateLabel()), b -> cycleRotation()));

        resetCamera(true);
    }

    private void buildSummaryRows() {
        summaryRows.clear();
        if (decoded.isEmpty()) {
            return;
        }
        record Acc(Block block, int count, int beCount) {}
        Map<String, Acc> map = new LinkedHashMap<>();
        for (QuantumCapsuleSerializer.CapturedBlock b : decoded.blocks()) {
            Block blk = b.state().getBlock();
            String id = BuiltInRegistries.BLOCK.getKey(blk).toString();
            Acc prev = map.get(id);
            int c = (prev == null ? 0 : prev.count()) + 1;
            int be = (prev == null ? 0 : prev.beCount()) + (b.blockEntityTag() != null ? 1 : 0);
            map.put(id, new Acc(blk, c, be));
        }
        for (Map.Entry<String, Acc> e : map.entrySet()) {
            ItemStack icon = new ItemStack(e.getValue().block());
            if (icon.isEmpty()) {
                icon = new ItemStack(Items.ENDER_PEARL);
            }
            summaryRows.add(
                    new BlockSummaryRow(
                            e.getKey(),
                            icon,
                            e.getValue().block().getName().getString(),
                            e.getValue().count(),
                            e.getValue().beCount()));
        }
        summaryRows.sort(
                Comparator.comparingInt(BlockSummaryRow::beCount)
                        .reversed()
                        .thenComparing(Comparator.comparingInt(BlockSummaryRow::count).reversed()));
    }

    private void resetCamera(boolean instant) {
        int span = Math.max(1, Math.max(decoded.sizeX(), Math.max(decoded.sizeY(), decoded.sizeZ())));
        float fit = Math.clamp(Math.min(canvasW, canvasH) / (span * 1.75f + 1.4f), 8.0f, 52.0f);
        targetYaw = -38.0f;
        targetPitch = 28.0f;
        targetPanX = 0.0f;
        targetPanY = 0.0f;
        targetScale = fit;
        if (instant) {
            yaw = targetYaw;
            pitch = targetPitch;
            panX = targetPanX;
            panY = targetPanY;
            scale = targetScale;
        }
    }

    private void cycleRotation() {
        rotationSteps = QuantumCapsuleMath.normalizeRotation(rotationSteps + 1);
        if (rotateBtn != null) {
            rotateBtn.setMessage(Component.literal(rotateLabel()));
        }
    }

    private void cycleSliceY() {
        int maxY = Math.max(0, decoded.sizeY() - 1);
        if (maxY <= 0) {
            maxSliceY = 0;
        } else if (maxSliceY >= maxY) {
            maxSliceY = 0;
        } else {
            maxSliceY++;
        }
        if (sliceBtn != null) {
            sliceBtn.setMessage(Component.literal(sliceLabel()));
        }
    }

    private String rotateLabel() {
        return "Поворот: " + QuantumCapsuleMath.rotationDegrees(rotationSteps) + "°";
    }

    private String sliceLabel() {
        int topY = Math.max(0, decoded.sizeY() - 1);
        return maxSliceY >= topY ? "Срез Y: Все" : "Срез Y: 0.." + maxSliceY;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parentScreen);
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

        // Sidebar row click -> toggle highlight for that block type inside 3D scene
        if (event.button() == GLFW_MOUSE_BUTTON_LEFT
                && mx >= sidebarX + 4
                && mx < sidebarX + sidebarW - 4
                && my >= listY
                && my < listY + listH) {
            int rowIdx = (int) ((my - listY) / ROW_H) + listScroll;
            if (rowIdx >= 0 && rowIdx < summaryRows.size()) {
                String clickedId = summaryRows.get(rowIdx).blockId();
                highlightedBlockId = clickedId.equals(highlightedBlockId) ? "" : clickedId;
                return true;
            }
        }

        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }

        if (mx >= canvasX && mx < canvasX + canvasW && my >= canvasY && my < canvasY + canvasH) {
            boolean shift =
                    minecraft != null
                            && (InputConstants.isKeyDown(minecraft.getWindow(), GLFW.GLFW_KEY_LEFT_SHIFT)
                                    || InputConstants.isKeyDown(minecraft.getWindow(), GLFW.GLFW_KEY_RIGHT_SHIFT));
            if (event.button() == GLFW_MOUSE_BUTTON_RIGHT || (event.button() == GLFW_MOUSE_BUTTON_LEFT && shift)) {
                draggingPan = true;
            } else if (event.button() == GLFW_MOUSE_BUTTON_LEFT) {
                draggingOrbit = true;
            }
            lastDragX = mx;
            lastDragY = my;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        double dx = event.x() - lastDragX;
        double dy = event.y() - lastDragY;
        lastDragX = event.x();
        lastDragY = event.y();
        if (draggingOrbit) {
            targetYaw += (float) (dx * 0.55);
            targetPitch = Math.clamp(targetPitch + (float) (dy * 0.55), -85.0f, 89.0f);
            return true;
        }
        if (draggingPan) {
            float inv = 1.0f / Math.max(4.0f, scale);
            targetPanX += (float) (dx * inv);
            targetPanY += (float) (dy * inv);
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        draggingOrbit = false;
        draggingPan = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (mx >= sidebarX && mx < sidebarX + sidebarW && my >= listY && my < listY + listH) {
            int visible = Math.max(1, listH / ROW_H);
            int maxScroll = Math.max(0, summaryRows.size() - visible);
            listScroll = Math.clamp(listScroll + (scrollY > 0 ? -1 : 1), 0, maxScroll);
            return true;
        }
        if (mx >= canvasX && mx < canvasX + canvasW && my >= canvasY && my < canvasY + canvasH) {
            float factor = scrollY > 0 ? 1.15f : 0.87f;
            targetScale = Math.clamp(targetScale * factor, 6.0f, 64.0f);
            return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, BG_BACKDROP);
        graphics.fill(left, top, left + panelW, top + panelH, BG_PANEL);
        drawBorder(graphics, left, top, panelW, panelH, BORDER_OUTER);

        // Header strip
        graphics.fill(left + 1, top + 1, left + panelW - 1, top + HEADER_H, BG_HEADER);
        graphics.fill(left + 1, top + HEADER_H, left + panelW - 1, top + HEADER_H + 1, BORDER_SUBTLE);

        // 3D Viewport backdrop gradient
        graphics.fillGradient(canvasX, canvasY, canvasX + canvasW, canvasY + canvasH, BG_VIEWPORT_TOP, BG_VIEWPORT_BOT);
        drawBorder(graphics, canvasX, canvasY, canvasW, canvasH, BORDER_SUBTLE);

        // Sidebar panel
        graphics.fill(sidebarX, canvasY, sidebarX + sidebarW, canvasY + canvasH, BG_SIDEBAR);
        drawBorder(graphics, sidebarX, canvasY, sidebarW, canvasH, BORDER_SUBTLE);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        // Spring-damped smooth camera interpolation (snaps cleanly when close so FBO cache stays hot!)
        long now = System.nanoTime();
        float dt = Math.clamp((now - lastFrameNanos) / 1_000_000_000.0f, 0.001f, 0.1f);
        lastFrameNanos = now;
        float alpha = 1.0f - (float) Math.exp(-18.0f * dt);
        yaw = lerpSnap(yaw, targetYaw, alpha, 0.02f);
        pitch = lerpSnap(pitch, targetPitch, alpha, 0.02f);
        panX = lerpSnap(panX, targetPanX, alpha, 0.002f);
        panY = lerpSnap(panY, targetPanY, alpha, 0.002f);
        scale = lerpSnap(scale, targetScale, alpha, 0.02f);

        extractBackground(graphics, mouseX, mouseY, delta);

        // Submit GPU 3D scene via native PictureInPictureRenderer
        if (!decoded.isEmpty()) {
            graphics.submitPictureInPictureRenderState(
                    new Capsule3DRenderState(
                            decoded,
                            data.payloadHash(),
                            rotationSteps,
                            maxSliceY,
                            highlightedBlockId,
                            yaw,
                            pitch,
                            panX,
                            panY,
                            canvasX + 1,
                            canvasY + 1,
                            canvasX + canvasW - 1,
                            canvasY + canvasH - 1,
                            scale,
                            graphics.peekScissorStack()));
        }

        // Draw crisp 2D overlays on top of the 3D FBO texture
        graphics.nextStratum();

        // Header title + dims badge
        graphics.item(capsuleIcon, left + 7, top + 6);
        String headerTitle = "Квантовая капсула · 3D";
        graphics.text(font, headerTitle, left + 27, top + 10, PURPLE, false);
        int metaX = left + 27 + font.width(headerTitle) + 10;
        String meta =
                data.sizeX()
                        + "×"
                        + data.sizeY()
                        + "×"
                        + data.sizeZ()
                        + " · "
                        + data.blockCount()
                        + " бл."
                        + (data.blockEntityCount() > 0 ? " · " + data.blockEntityCount() + " BE" : "");
        int maxMetaW = (rotateBtn != null ? rotateBtn.getX() : left + panelW - 280) - metaX - 8;
        if (maxMetaW > 40) {
            graphics.text(font, fit(meta, maxMetaW), metaX, top + 10, CYAN, false);
        }

        // Viewport bottom-left hint pill
        String hint = "ЛКМ: вращение · ПКМ: сдвиг · Колёсико: зум";
        int hintW = font.width(hint) + 10;
        graphics.fill(canvasX + 6, canvasY + canvasH - 18, canvasX + 6 + hintW, canvasY + canvasH - 4, 0xB80A1019);
        graphics.text(font, hint, canvasX + 11, canvasY + canvasH - 15, MUTED, false);

        // Right sidebar: block breakdown with icons & [BE] badges
        graphics.text(font, "Содержимое (" + summaryRows.size() + " вид.)", sidebarX + 6, canvasY + 6, TEXT, false);
        graphics.fill(sidebarX + 4, listY - 2, sidebarX + sidebarW - 4, listY - 1, BORDER_SUBTLE);

        int visible = Math.max(1, listH / ROW_H);
        for (int i = 0; i < visible && (i + listScroll) < summaryRows.size(); i++) {
            BlockSummaryRow row = summaryRows.get(i + listScroll);
            int ry = listY + i * ROW_H;
            boolean sel = row.blockId().equals(highlightedBlockId);
            boolean hov =
                    mouseX >= sidebarX + 4
                            && mouseX < sidebarX + sidebarW - 4
                            && mouseY >= ry
                            && mouseY < ry + ROW_H - 1;
            int bg = sel ? 0xFF1C354A : (hov ? 0xFF192331 : 0xFF141B26);
            graphics.fill(sidebarX + 4, ry, sidebarX + sidebarW - 4, ry + ROW_H - 2, bg);
            if (sel) {
                drawBorder(graphics, sidebarX + 4, ry, sidebarW - 8, ROW_H - 2, CYAN);
            }
            graphics.item(row.icon(), sidebarX + 6, ry + 2);

            String rightTag = "×" + row.count() + (row.beCount() > 0 ? " [NBT]" : "");
            int rightW = font.width(rightTag);
            int nameMaxW = Math.max(30, sidebarW - 36 - rightW);
            graphics.text(font, fit(row.name(), nameMaxW), sidebarX + 26, ry + 6, TEXT, false);
            graphics.text(
                    font, rightTag, sidebarX + sidebarW - 7 - rightW, ry + 6, row.beCount() > 0 ? PURPLE : CYAN, false);
        }

        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private String fit(String s, int maxW) {
        if (font.width(s) <= maxW) {
            return s;
        }
        String ell = "…";
        int target = Math.max(0, maxW - font.width(ell));
        String cut = font.plainSubstrByWidth(s, target);
        return cut + ell;
    }

    private static float lerpSnap(float cur, float target, float alpha, float eps) {
        if (Math.abs(target - cur) <= eps) {
            return target;
        }
        return cur + (target - cur) * alpha;
    }

    private static void drawBorder(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }
}
