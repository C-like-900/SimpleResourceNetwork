package io.github.c_like_900.simpleresourcenetwork.ponder;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_R;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;

import com.mojang.blaze3d.platform.InputConstants;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Interactive Create-inspired 3D Ponder tutorial screen ("Размышление"). Renders a hardware-accelerated isometric 3D
 * diorama with smooth block animations, beams, moving 3D items, projected 2D Russian callout cards, interactive
 * timeline scrubbing with chapter dots, orbit/zoom controls, and Identify-Block raycasting.
 */
public final class PonderScreen extends Screen {
    private static final int BG_TOP = 0xE60B0F16;
    private static final int BG_BOTTOM = 0xF2121822;
    private static final int BAR_BG = 0xDD151A23;
    private static final int BAR_BORDER = 0xFF3E4A5C;
    private static final int HEADER_HEIGHT = 36;
    private static final int FOOTER_HEIGHT = 48;
    private static final int TIMELINE_HEIGHT = 8;

    private static final int CALLOUT_MAX_WIDTH = 178;
    private static final int CALLOUT_PADDING = 6;
    private static final int CALLOUT_BG = 0xE4131923;
    private static final int CALLOUT_BORDER = 0xFF47576E;

    private static final float MIN_ZOOM = 0.65f;
    private static final float MAX_ZOOM = 1.80f;

    private final Item subject;
    private final ItemStack subjectStack;
    private final List<PonderScene> scenes;
    private final @Nullable Screen returnScreen;

    private int sceneIndex;
    private double playTime;
    private long lastFrameNanos;
    private boolean paused;
    private boolean slowMo;
    private boolean identifyMode;

    // User camera orbit & zoom offsets (spring-damped toward targets)
    private float userYawOffset;
    private float userPitchOffset;
    private float targetYawOffset;
    private float targetPitchOffset;
    private float zoomFactor = 1.0f;
    private float targetZoomFactor = 1.0f;

    private boolean draggingCamera;
    private boolean draggingTimeline;
    private double lastMouseX;
    private double lastMouseY;

    private DarkButton playPauseButton;
    private DarkButton slowMoButton;
    private DarkButton identifyButton;
    private DarkButton prevSceneButton;
    private DarkButton nextSceneButton;

    private PonderScreen(Item subject, List<PonderScene> scenes, int startIndex, @Nullable Screen returnScreen) {
        super(Component.literal("Размышление"));
        this.subject = subject;
        this.subjectStack = new ItemStack(subject);
        this.scenes = scenes;
        this.sceneIndex = Math.clamp(startIndex, 0, Math.max(0, scenes.size() - 1));
        this.returnScreen = returnScreen;
    }

    public static void openFor(Item item, @Nullable Screen returnScreen) {
        List<PonderScene> list = PonderRegistry.scenesFor(item);
        if (list.isEmpty()) {
            return;
        }
        Minecraft.getInstance().gui.setScreen(new PonderScreen(item, list, 0, returnScreen));
    }

    public static void openCatalog(@Nullable Screen returnScreen) {
        Minecraft.getInstance().gui.setScreen(new PonderIndexScreen(returnScreen));
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    private PonderScene currentScene() {
        return scenes.get(sceneIndex);
    }

    private PonderTimeline currentTimeline() {
        return currentScene().timeline();
    }

    private void switchScene(int nextIndex) {
        int clamped = Math.floorMod(nextIndex, scenes.size());
        sceneIndex = clamped;
        playTime = 0.0;
        lastFrameNanos = System.nanoTime();
        paused = false;
        resetCamera();
        updateControlLabels();
    }

    private void resetCamera() {
        targetYawOffset = 0.0f;
        targetPitchOffset = 0.0f;
        targetZoomFactor = 1.0f;
    }

    @Override
    protected void init() {
        super.init();
        lastFrameNanos = System.nanoTime();
        int btnY = height - 24;
        int btnH = 18;

        // Top-right close & catalog buttons
        addRenderableWidget(
                DarkButton.builder(Component.literal("Каталог"), ignored -> openCatalog(returnScreen))
                        .bounds(width - 122, 9, 58, 18)
                        .build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("Закрыть"), ignored -> onClose())
                        .bounds(width - 60, 9, 52, 18)
                        .build());

        // Bottom playback cluster centered
        int clusterWidth = 286;
        int startX = (width - clusterWidth) / 2;
        int x = startX;

        prevSceneButton =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("◀"), ignored -> switchScene(sceneIndex - 1))
                                .bounds(x, btnY, 22, btnH)
                                .build());
        x += 26;

        playPauseButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("❚❚"),
                                        ignored -> {
                                            if (playTime >= currentTimeline().totalTicks() - 0.5) {
                                                playTime = 0.0;
                                                paused = false;
                                            } else {
                                                paused = !paused;
                                            }
                                            lastFrameNanos = System.nanoTime();
                                            updateControlLabels();
                                        })
                                .bounds(x, btnY, 28, btnH)
                                .build());
        x += 32;

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("Заново"),
                                ignored -> {
                                    playTime = 0.0;
                                    lastFrameNanos = System.nanoTime();
                                    paused = false;
                                    updateControlLabels();
                                })
                        .bounds(x, btnY, 46, btnH)
                        .build());
        x += 50;

        slowMoButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("1×"),
                                        ignored -> {
                                            slowMo = !slowMo;
                                            updateControlLabels();
                                        })
                                .bounds(x, btnY, 32, btnH)
                                .build());
        x += 36;

        identifyButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Осмотр"),
                                        ignored -> {
                                            identifyMode = !identifyMode;
                                            updateControlLabels();
                                        })
                                .bounds(x, btnY, 52, btnH)
                                .build());
        x += 56;

        addRenderableWidget(
                DarkButton.builder(Component.literal("Камера"), ignored -> resetCamera())
                        .bounds(x, btnY, 56, btnH)
                        .build());
        x += 60;

        nextSceneButton =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("▶"), ignored -> switchScene(sceneIndex + 1))
                                .bounds(x, btnY, 22, btnH)
                                .build());

        updateControlLabels();
    }

    private void updateControlLabels() {
        if (playPauseButton == null) {
            return;
        }
        boolean finished = playTime >= currentTimeline().totalTicks() - 0.5;
        playPauseButton.setMessage(Component.literal(paused || finished ? "▶" : "❚❚"));
        slowMoButton.setMessage(Component.literal(slowMo ? "0.5×" : "1×"));
        identifyButton.setMessage(Component.literal(identifyMode ? "Осмотр●" : "Осмотр"));
        boolean multi = scenes.size() > 1;
        prevSceneButton.active = multi;
        nextSceneButton.active = multi;
    }

    @Override
    public void tick() {
        super.tick();
        // Playback advances via high-resolution monotonic frame delta in extractRenderState for full monitor FPS.
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.gui.setScreen(returnScreen);
        }
    }

    private boolean isShiftIdentifyActive() {
        if (identifyMode) {
            return true;
        }
        if (minecraft == null) {
            return false;
        }
        var window = minecraft.getWindow();
        return InputConstants.isKeyDown(window, GLFW_KEY_LEFT_SHIFT)
                || InputConstants.isKeyDown(window, GLFW_KEY_RIGHT_SHIFT);
    }

    private int viewportX0() {
        return 8;
    }

    private int viewportY0() {
        return HEADER_HEIGHT + 2;
    }

    private int viewportX1() {
        return width - 8;
    }

    private int viewportY1() {
        return height - FOOTER_HEIGHT - 2;
    }

    private float computeDioramaScale(PonderTimeline timeline) {
        int vw = Math.max(120, viewportX1() - viewportX0());
        int vh = Math.max(100, viewportY1() - viewportY0());
        float span = Math.max(timeline.sizeX(), timeline.sizeZ()) + 2.4f;
        float base = Math.min(vw / (span * 1.55f), vh / (span * 1.18f));
        return Math.clamp(base, 14.0f, 44.0f) * zoomFactor;
    }

    private int timelineX() {
        return Math.max(24, (width - 360) / 2);
    }

    private int timelineW() {
        return Math.min(360, width - 48);
    }

    private int timelineY() {
        return height - FOOTER_HEIGHT + 8;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, BG_TOP, BG_BOTTOM);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        long nowNanos = System.nanoTime();
        double dtSeconds =
                lastFrameNanos == 0L ? 0.0 : Math.clamp((nowNanos - lastFrameNanos) / 1_000_000_000.0, 0.0, 0.1);
        lastFrameNanos = nowNanos;

        // Frame-rate-independent smooth camera damping (identical feel at 60 / 144 / 240 FPS)
        float camAlpha = 1.0f - (float) Math.exp(-14.0 * dtSeconds);
        userYawOffset += (targetYawOffset - userYawOffset) * camAlpha;
        userPitchOffset += (targetPitchOffset - userPitchOffset) * camAlpha;
        zoomFactor += (targetZoomFactor - zoomFactor) * camAlpha;

        PonderTimeline timeline = currentTimeline();
        if (!paused && !draggingTimeline && playTime < timeline.totalTicks()) {
            double ticksPerSecond = slowMo ? 10.0 : 20.0;
            playTime = Math.min(timeline.totalTicks(), playTime + dtSeconds * ticksPerSecond);
            if (playTime >= timeline.totalTicks()) {
                updateControlLabels();
            }
        }
        double renderTime = playTime;
        PonderTimeline.Frame frame = timeline.evaluate(renderTime);

        float yaw = frame.scriptedYaw() + userYawOffset;
        float pitch = Math.clamp(frame.scriptedPitch() + userPitchOffset, 8.0f, 75.0f);
        int x0 = viewportX0();
        int y0 = viewportY0();
        int x1 = viewportX1();
        int y1 = viewportY1();
        float scale = computeDioramaScale(timeline);
        boolean identifying = isShiftIdentifyActive();

        PonderTimeline.EvaluatedBlock pickedBlock =
                identifying
                        ? PonderDioramaRenderer.pickBlock(
                                mouseX, mouseY, frame, yaw, pitch, scale, x0, y0, x1, y1, false)
                        : null;
        BlockPos hoveredPos = pickedBlock != null ? pickedBlock.pos() : null;

        // 1. Background & chrome bars
        extractBackground(graphics, mouseX, mouseY, partialTick);
        drawHeader(graphics);
        drawFooterBackdrop(graphics, timeline, renderTime, mouseX, mouseY);

        // 2. Submit hardware-accelerated 3D isometric diorama via MC 26.2 PiP renderer
        graphics.submitPictureInPictureRenderState(
                new PonderDioramaRenderState(
                        frame,
                        yaw,
                        pitch,
                        hoveredPos,
                        identifying,
                        x0,
                        y0,
                        x1,
                        y1,
                        scale,
                        graphics.peekScissorStack()));

        // 3. Draw 2D projected Create-style callout cards cleanly ON TOP of the 3D diorama
        graphics.nextStratum();
        if (!identifying) {
            drawCallouts(graphics, frame, yaw, pitch, scale, x0, y0, x1, y1);
        } else {
            drawIdentifyBanner(graphics, x0, y0, x1);
        }

        // 4. Widgets (buttons)
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        // 5. Contextual tooltips (Identify-Block info or Chapter marker hover)
        extractHoverTooltips(graphics, timeline, pickedBlock, mouseX, mouseY);
    }

    private void drawHeader(GuiGraphicsExtractor graphics) {
        graphics.fill(0, 0, width, HEADER_HEIGHT, BAR_BG);
        graphics.fill(0, HEADER_HEIGHT - 1, width, HEADER_HEIGHT, BAR_BORDER);

        // Framed real item icon on left
        int iconX = 12;
        int iconY = 10;
        graphics.fill(iconX - 2, iconY - 2, iconX + 18, iconY + 18, 0xFF0E131B);
        graphics.outline(iconX - 2, iconY - 2, 20, 20, PonderSceneBuilder.ACCENT_CYAN);
        graphics.item(subjectStack, iconX, iconY);

        PonderScene scene = currentScene();
        String subjectTitle = "Размышление · " + subjectStack.getHoverName().getString();
        if (scenes.size() > 1) {
            subjectTitle += "  (" + (sceneIndex + 1) + "/" + scenes.size() + ")";
        }
        int maxTitleW = Math.max(80, width - 175);
        graphics.text(font, truncate(subjectTitle, maxTitleW), 38, 7, 0xFFEAC87E, false);
        String sub = scene.title() + (scene.subtitle().isEmpty() ? "" : " — " + scene.subtitle());
        graphics.text(font, truncate(sub, maxTitleW), 38, 20, 0xFF9FB4C8, false);
    }

    private void drawFooterBackdrop(
            GuiGraphicsExtractor graphics, PonderTimeline timeline, double renderTime, int mouseX, int mouseY) {
        int footerTop = height - FOOTER_HEIGHT;
        graphics.fill(0, footerTop, width, height, BAR_BG);
        graphics.fill(0, footerTop, width, footerTop + 1, BAR_BORDER);

        // Interactive timeline bar
        int tx = timelineX();
        int ty = timelineY();
        int tw = timelineW();
        graphics.fill(tx, ty, tx + tw, ty + TIMELINE_HEIGHT, 0xFF0C1017);
        graphics.outline(tx, ty, tw, TIMELINE_HEIGHT, 0xFF455469);

        double ratio = Math.clamp(renderTime / timeline.totalTicks(), 0.0, 1.0);
        int fillW = (int) Math.round((tw - 2) * ratio);
        if (fillW > 0) {
            graphics.fill(tx + 1, ty + 1, tx + 1 + fillW, ty + TIMELINE_HEIGHT - 1, PonderSceneBuilder.ACCENT_CYAN);
            graphics.fill(tx + 1, ty + 1, tx + 1 + fillW, ty + 3, 0x55FFFFFF);
        }

        // Chapter marker dots along timeline
        for (PonderTimeline.ChapterMarker chapter : timeline.chapters()) {
            int cx = tx + 1 + (int) Math.round((tw - 2) * (chapter.tick() / (double) timeline.totalTicks()));
            boolean reached = renderTime >= chapter.tick() - 1;
            boolean hovered = Math.abs(mouseX - cx) <= 5 && mouseY >= ty - 3 && mouseY <= ty + TIMELINE_HEIGHT + 3;
            int dotColor = hovered ? 0xFFFFFFFF : reached ? PonderSceneBuilder.ACCENT_GOLD : 0xFF6B7B90;
            graphics.fill(cx - 2, ty - 2, cx + 3, ty + TIMELINE_HEIGHT + 2, 0xFF090C11);
            graphics.fill(cx - 1, ty - 1, cx + 2, ty + TIMELINE_HEIGHT + 1, dotColor);
        }

        // Scrub playhead knob
        int knobX = tx + 1 + fillW;
        graphics.fill(knobX - 2, ty - 2, knobX + 2, ty + TIMELINE_HEIGHT + 2, 0xFFFFFFFF);

        // Subtle left/right hints that automatically adapt to available side space beside the centered playback bar
        int sideSpace = (width - 286) / 2 - 16;
        String leftHint = sideSpace >= 175 ? "ЛКМ: вращать · Колёсико: масштаб" : "ЛКМ · Колёсико";
        String rightHint = sideSpace >= 195 ? "Пробел: пауза · Shift: осмотр" : "Пробел · Shift";
        if (sideSpace >= font.width(leftHint) + 6) {
            graphics.text(font, leftHint, 10, height - 18, 0xFF7D90A5, false);
        }
        if (sideSpace >= font.width(rightHint) + 6) {
            graphics.text(font, rightHint, width - font.width(rightHint) - 10, height - 18, 0xFF7D90A5, false);
        }
    }

    private void drawIdentifyBanner(GuiGraphicsExtractor graphics, int x0, int y0, int x1) {
        String msg = "Режим осмотра: наведите на любой блок · кликните по блоку SRN, чтобы открыть его размышление";
        int w = Math.min(x1 - x0 - 16, font.width(msg) + 14);
        int bx = (x0 + x1 - w) / 2;
        int by = y0 + 6;
        graphics.fill(bx, by, bx + w, by + 16, 0xDD111824);
        graphics.outline(bx, by, w, 16, PonderSceneBuilder.ACCENT_CYAN);
        graphics.centeredText(font, Component.literal(truncate(msg, w - 10)), bx + w / 2, by + 4, 0xFFD8F3FF);
    }

    private void drawCallouts(
            GuiGraphicsExtractor graphics,
            PonderTimeline.Frame frame,
            float yaw,
            float pitch,
            float scale,
            int x0,
            int y0,
            int x1,
            int y1) {
        if (frame.texts().isEmpty()) {
            return;
        }
        List<int[]> occupiedRects = new ArrayList<>();
        int midX = (x0 + x1) / 2;

        for (PonderTimeline.EvaluatedText callout : frame.texts()) {
            Vec3 projected =
                    PonderDioramaRenderer.projectToScreen(callout.anchor(), frame, yaw, pitch, scale, x0, y0, x1, y1);
            int ax = (int) Math.round(projected.x);
            int ay = (int) Math.round(projected.y);

            int maxCardW = Math.min(CALLOUT_MAX_WIDTH, Math.max(120, (x1 - x0) / 3));
            int innerW = maxCardW - CALLOUT_PADDING * 2 - 4;
            List<FormattedCharSequence> bodyLines = font.split(Component.literal(callout.body()), innerW);
            int textW = font.width(callout.title());
            for (var line : bodyLines) {
                textW = Math.max(textW, font.width(line));
            }
            int cardW = Math.min(maxCardW, Math.max(88, textW + CALLOUT_PADDING * 2 + 6));
            int cardH = CALLOUT_PADDING * 2 + 12 + bodyLines.size() * 10;

            boolean placeRight = callout.preferRight() ? (ax + cardW + 40 <= x1) : (ax - cardW - 40 < x0);
            if (ax > midX + 30 && ax - cardW - 34 >= x0) {
                placeRight = false;
            }
            int cx =
                    placeRight
                            ? Math.min(x1 - cardW - 8, Math.max(ax + 34, midX + 54))
                            : Math.max(x0 + 8, Math.min(ax - cardW - 34, midX - cardW - 54));
            int cy = Math.clamp(ay - cardH / 2, y0 + 8, y1 - cardH - 8);

            // Prevent card overlap when multiple callouts appear together
            for (int[] rect : occupiedRects) {
                if (cx < rect[2] + 6 && cx + cardW + 6 > rect[0] && cy < rect[3] + 6 && cy + cardH + 6 > rect[1]) {
                    int pushedDown = rect[3] + 8;
                    if (pushedDown + cardH <= y1 - 6) {
                        cy = pushedDown;
                    } else {
                        cy = Math.max(y0 + 6, rect[1] - cardH - 8);
                    }
                }
            }
            occupiedRects.add(new int[] {cx, cy, cx + cardW, cy + cardH});

            float a = callout.alpha();
            int accent = withAlphaFactor(callout.accentColor(), a);
            int bg = withAlphaFactor(CALLOUT_BG, a);
            int border = withAlphaFactor(CALLOUT_BORDER, a);
            int titleCol = withAlphaFactor(0xFFF3F7FC, a);
            int bodyCol = withAlphaFactor(0xFFC2D0DF, a);

            // Draw clean Create-style leader line from 3D anchor dot to card edge
            int edgeX = placeRight ? cx : cx + cardW;
            int edgeY = Math.clamp(ay, cy + 8, cy + cardH - 8);
            int elbowX = placeRight ? Math.max(ax + 12, edgeX - 14) : Math.min(ax - 12, edgeX + 14);
            drawThickLine(graphics, ax, ay, elbowX, edgeY, withAlphaFactor(0xFF0A0E14, a), 3);
            drawThickLine(graphics, elbowX, edgeY, edgeX, edgeY, withAlphaFactor(0xFF0A0E14, a), 3);
            drawThickLine(graphics, ax, ay, elbowX, edgeY, accent, 1);
            drawThickLine(graphics, elbowX, edgeY, edgeX, edgeY, accent, 1);

            // Glowing anchor target square right on the 3D block
            graphics.fill(ax - 3, ay - 3, ax + 4, ay + 4, withAlphaFactor(0xFF0A0E14, a));
            graphics.fill(ax - 2, ay - 2, ax + 3, ay + 3, accent);
            graphics.fill(ax - 1, ay - 1, ax + 2, ay + 2, withAlphaFactor(0xFFFFFFFF, a));

            // Callout card frame + colored left accent bar
            graphics.fill(cx, cy, cx + cardW, cy + cardH, bg);
            graphics.outline(cx, cy, cardW, cardH, border);
            graphics.fill(cx + 1, cy + 1, cx + 4, cy + cardH - 1, accent);

            int tx = cx + CALLOUT_PADDING + 3;
            int ty = cy + CALLOUT_PADDING;
            graphics.text(font, callout.title(), tx, ty, titleCol, false);
            ty += 12;
            for (var line : bodyLines) {
                graphics.text(font, line, tx, ty, bodyCol, false);
                ty += 10;
            }
        }
    }

    private void drawThickLine(
            GuiGraphicsExtractor graphics, int x1, int y1, int x2, int y2, int color, int thickness) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float) Math.hypot(dx, dy);
        if (len < 0.5f) {
            return;
        }
        int half = thickness / 2;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x1, y1);
        graphics.pose().rotate((float) Math.atan2(dy, dx));
        graphics.fill(0, -half, Math.round(len), -half + thickness, color);
        graphics.pose().popMatrix();
    }

    private void extractHoverTooltips(
            GuiGraphicsExtractor graphics,
            PonderTimeline timeline,
            @Nullable PonderTimeline.EvaluatedBlock pickedBlock,
            int mouseX,
            int mouseY) {
        List<Component> lines = new ArrayList<>();
        int tx = timelineX();
        int ty = timelineY();
        int tw = timelineW();

        // Check hovered chapter marker on timeline
        for (PonderTimeline.ChapterMarker chapter : timeline.chapters()) {
            int cx = tx + 1 + (int) Math.round((tw - 2) * (chapter.tick() / (double) timeline.totalTicks()));
            if (Math.abs(mouseX - cx) <= 5 && mouseY >= ty - 4 && mouseY <= ty + TIMELINE_HEIGHT + 4) {
                lines.add(Component.literal(chapter.label()).withStyle(ChatFormatting.GOLD));
                lines.add(Component.literal("Нажмите, чтобы перейти к шагу").withStyle(ChatFormatting.GRAY));
                break;
            }
        }

        // Check hovered 3D block in Identify mode
        if (lines.isEmpty() && pickedBlock != null) {
            Item item = pickedBlock.state().getBlock().asItem();
            ItemStack stack = new ItemStack(item);
            if (!stack.isEmpty()) {
                lines.add(stack.getHoverName().copy().withStyle(ChatFormatting.AQUA));
                if (item != subject && PonderRegistry.hasScenes(item)) {
                    lines.add(
                            Component.literal("Нажмите ЛКМ, чтобы открыть размышление об этом блоке")
                                    .withStyle(ChatFormatting.YELLOW));
                } else if (item == subject) {
                    lines.add(Component.literal("Текущий изучаемый блок").withStyle(ChatFormatting.GRAY));
                }
            }
        }

        if (!lines.isEmpty()) {
            graphics.setTooltipForNextFrame(
                    font, lines.stream().flatMap(line -> font.split(line, 240).stream()).toList(), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (super.mouseClicked(event, twice)) {
            return true;
        }
        if (event.button() == GLFW_MOUSE_BUTTON_LEFT) {
            double mx = event.x();
            double my = event.y();
            int tx = timelineX();
            int ty = timelineY();
            int tw = timelineW();
            if (mx >= tx - 4 && mx <= tx + tw + 4 && my >= ty - 5 && my <= ty + TIMELINE_HEIGHT + 5) {
                draggingTimeline = true;
                scrubTimeline(mx);
                return true;
            }
            if (mx >= viewportX0() && mx <= viewportX1() && my >= viewportY0() && my <= viewportY1()) {
                if (isShiftIdentifyActive()) {
                    PonderTimeline timeline = currentTimeline();
                    PonderTimeline.Frame frame = timeline.evaluate(playTime);
                    float yaw = frame.scriptedYaw() + userYawOffset;
                    float pitch = Math.clamp(frame.scriptedPitch() + userPitchOffset, 8.0f, 75.0f);
                    var picked =
                            PonderDioramaRenderer.pickBlock(
                                    mx,
                                    my,
                                    frame,
                                    yaw,
                                    pitch,
                                    computeDioramaScale(timeline),
                                    viewportX0(),
                                    viewportY0(),
                                    viewportX1(),
                                    viewportY1(),
                                    false);
                    if (picked != null) {
                        Item clickedItem = picked.state().getBlock().asItem();
                        if (clickedItem != subject && PonderRegistry.hasScenes(clickedItem)) {
                            openFor(clickedItem, returnScreen);
                            return true;
                        }
                    }
                }
                draggingCamera = true;
                lastMouseX = mx;
                lastMouseY = my;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (event.button() == GLFW_MOUSE_BUTTON_LEFT) {
            if (draggingTimeline) {
                scrubTimeline(event.x());
                return true;
            }
            if (draggingCamera) {
                double dx = event.x() - lastMouseX;
                double dy = event.y() - lastMouseY;
                lastMouseX = event.x();
                lastMouseY = event.y();
                targetYawOffset += (float) (dx * 0.65);
                targetPitchOffset = Math.clamp(targetPitchOffset + (float) (dy * 0.45), -20.0f, 42.0f);
                return true;
            }
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == GLFW_MOUSE_BUTTON_LEFT) {
            draggingCamera = false;
            draggingTimeline = false;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) {
            targetZoomFactor = Math.clamp(targetZoomFactor + (float) (scrollY * 0.12), MIN_ZOOM, MAX_ZOOM);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void scrubTimeline(double mouseX) {
        int tx = timelineX();
        int tw = timelineW();
        double ratio = Math.clamp((mouseX - tx) / (double) tw, 0.0, 1.0);
        playTime = ratio * currentTimeline().totalTicks();
        lastFrameNanos = System.nanoTime();
        updateControlLabels();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (key == GLFW_KEY_SPACE) {
            if (playTime >= currentTimeline().totalTicks() - 0.5) {
                playTime = 0.0;
                paused = false;
            } else {
                paused = !paused;
            }
            lastFrameNanos = System.nanoTime();
            updateControlLabels();
            return true;
        }
        if (key == GLFW_KEY_R) {
            playTime = 0.0;
            lastFrameNanos = System.nanoTime();
            paused = false;
            updateControlLabels();
            return true;
        }
        if (key == GLFW_KEY_LEFT && scenes.size() > 1) {
            switchScene(sceneIndex - 1);
            return true;
        }
        if (key == GLFW_KEY_RIGHT && scenes.size() > 1) {
            switchScene(sceneIndex + 1);
            return true;
        }
        return super.keyPressed(event);
    }

    private String truncate(String text, int maxW) {
        if (font.width(text) <= maxW) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.max(0, maxW - font.width("…"))) + "…";
    }

    private static int withAlphaFactor(int argb, float factor) {
        int baseA = (argb >>> 24) & 0xFF;
        int a = Math.clamp(Math.round(baseA * factor), 0, 255);
        return (a << 24) | (argb & 0x00FFFFFF);
    }
}
