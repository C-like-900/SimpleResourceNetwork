package io.github.c_like_900.simpleresourcenetwork.telemetry.client;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFormat;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFormat;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorSamples;
import io.github.c_like_900.simpleresourcenetwork.telemetry.NetworkTelemetrySnapshot;
import io.github.c_like_900.simpleresourcenetwork.telemetry.NetworkTelemetryTracker;
import io.github.c_like_900.simpleresourcenetwork.telemetry.TelemetryFeature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Live Factorio/Grafana-style Network Telemetry Dashboard pushed cleanly over {@code ControllerScreen}. Displays
 * real-time changing resources across all 7 resource domains, live FE/t charts across 1m / 10m / 1h windows,
 * interactive crosshair hover tooltips, and depletion ETA estimates.
 */
public final class NetworkTelemetryScreen extends Screen {
    private static final int BG_BACKDROP = 0xD80A0D13;
    private static final int BG_PANEL = 0xFF151A22;
    private static final int BG_HEADER = 0xFF10151D;
    private static final int BG_SIDEBAR = 0xFF121720;
    private static final int BG_CHART = 0xFF0C121B;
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
    private static final int ROW_H = 22;
    private static final int AUTO_REFRESH_TICKS = 20;

    private static final String[] WINDOW_LABELS = {"1 мин", "10 мин", "1 час"};
    private static final String[] TREND_LABELS = {"Все", "Растут", "Падают"};

    private final int controllerContainerId;
    private @Nullable NetworkTelemetrySnapshot snapshot;
    private int windowId = NetworkTelemetryTracker.WINDOW_1M;
    private String selectedKey = NetworkTelemetryTracker.KEY_ENERGY_TOTAL;
    private int trendFilter; // 0 = All, 1 = Rising, 2 = Falling
    private String searchQuery = "";
    private int listScroll;
    private int tickCounter;

    private int left;
    private int top;
    private int panelW;
    private int panelH;
    private int sideW;
    private int sideX;
    private int listY;
    private int listH;
    private int chartX;
    private int chartY;
    private int chartW;
    private int chartH;
    private int plotX;
    private int plotY;
    private int plotW;
    private int plotH;

    private EditBox searchBox;
    private ItemStack headerIcon = ItemStack.EMPTY;
    private final Map<String, ItemStack> iconCache = new HashMap<>();

    public NetworkTelemetryScreen(int controllerContainerId) {
        super(Component.literal("Телеметрия сети"));
        this.controllerContainerId = controllerContainerId;
    }

    public static void openFromController(int controllerContainerId) {
        Minecraft mc = Minecraft.getInstance();
        NetworkTelemetryScreen screen = new NetworkTelemetryScreen(controllerContainerId);
        mc.gui.pushScreenLayer(screen);
        screen.requestUpdate();
    }

    public static void receiveSnapshot(NetworkTelemetrySnapshot incoming) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof NetworkTelemetryScreen screen
                && screen.controllerContainerId == incoming.containerId()) {
            screen.snapshot = incoming;
            if (screen.selectedKey.isEmpty() && !incoming.selectedKey().isEmpty()) {
                screen.selectedKey = incoming.selectedKey();
            }
        }
    }

    private void requestUpdate() {
        ClientPacketDistributor.sendToServer(
                new TelemetryFeature.RequestTelemetryPayload(controllerContainerId, windowId, selectedKey));
    }

    @Override
    protected void init() {
        headerIcon = new ItemStack(ModItems.CONTROLLER.get());
        int pad = width >= 520 ? 10 : 4;
        left = pad;
        top = pad;
        panelW = Math.max(380, width - pad * 2);
        panelH = Math.max(220, height - pad * 2);

        sideW = panelW >= 580 ? 208 : (panelW >= 480 ? 178 : 156);
        int bodyTop = top + HEADER_H + 6;
        int bodyBottom = top + panelH - 8;

        sideX = left + 8;
        listY = bodyTop + 42;
        listH = Math.max(60, bodyBottom - listY);

        chartX = sideX + sideW + 8;
        chartY = bodyTop;
        chartW = Math.max(170, left + panelW - 8 - chartX);
        chartH = Math.max(120, bodyBottom - bodyTop);

        plotX = chartX + 46;
        plotY = chartY + 58;
        plotW = Math.max(80, chartW - 58);
        plotH = Math.max(60, chartH - 82);

        int btnY = top + 5;
        int closeX = left + panelW - 8 - 48;
        int refreshX = closeX - 4 - 64;
        addRenderableWidget(
                DarkButton.builder(Component.literal("Обновить"), b -> requestUpdate())
                        .bounds(refreshX, btnY, 64, 18)
                        .build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("Назад"), b -> onClose()).bounds(closeX, btnY, 48, 18).build());

        searchBox =
                addRenderableWidget(new EditBox(font, sideX, bodyTop, sideW, 18, Component.literal("Поиск ресурса")));
        searchBox.setMaxLength(40);
        searchBox.setHint(Component.literal("Поиск ресурса..."));
        searchBox.setValue(searchQuery);
        searchBox.setResponder(
                q -> {
                    searchQuery = q;
                    listScroll = 0;
                });
    }

    @Override
    public void tick() {
        super.tick();
        if (++tickCounter % AUTO_REFRESH_TICKS == 0) {
            requestUpdate();
        }
    }

    private int windowTabStartX() {
        int refreshX = left + panelW - 8 - 48 - 4 - 64;
        int totalTabsW = 3 * 52 + 2 * 3;
        return Math.min(left + panelW / 2 - totalTabsW / 2, refreshX - totalTabsW - 8);
    }

    private List<NetworkTelemetrySnapshot.SeriesSummary> filteredSeries() {
        if (snapshot == null) {
            return List.of();
        }
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
        List<NetworkTelemetrySnapshot.SeriesSummary> out = new ArrayList<>();
        for (NetworkTelemetrySnapshot.SeriesSummary s : snapshot.series()) {
            if (trendFilter == 1 && s.ratePerMin() <= 0.05) {
                continue;
            }
            if (trendFilter == 2 && s.ratePerMin() >= -0.05) {
                continue;
            }
            if (!q.isEmpty()
                    && !s.label().toLowerCase(Locale.ROOT).contains(q)
                    && !s.key().toLowerCase(Locale.ROOT).contains(q)) {
                continue;
            }
            out.add(s);
        }
        return out;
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
        if (event.button() == GLFW_MOUSE_BUTTON_LEFT) {
            double mx = event.x();
            double my = event.y();

            // 1. Time window tabs (1 мин | 10 мин | 1 час)
            int wx = windowTabStartX();
            if (my >= top + 5 && my < top + 23) {
                for (int i = 0; i < 3; i++) {
                    int tx = wx + i * 55;
                    if (mx >= tx && mx < tx + 52) {
                        if (windowId != i) {
                            windowId = i;
                            requestUpdate();
                        }
                        return true;
                    }
                }
            }

            // 2. Trend filter tabs (Все | Растут | Падают)
            int trendY = top + HEADER_H + 6 + 22;
            int chipW = (sideW - 6) / 3;
            if (my >= trendY && my < trendY + 16 && mx >= sideX && mx < sideX + sideW) {
                for (int i = 0; i < 3; i++) {
                    int cx = sideX + i * (chipW + 3);
                    if (mx >= cx && mx < cx + chipW) {
                        trendFilter = i;
                        listScroll = 0;
                        return true;
                    }
                }
            }

            // 3. Left resource list selection
            if (mx >= sideX && mx < sideX + sideW && my >= listY && my < listY + listH) {
                List<NetworkTelemetrySnapshot.SeriesSummary> list = filteredSeries();
                int row = (int) ((my - listY) / ROW_H);
                int idx = listScroll + row;
                if (idx >= 0 && idx < list.size()) {
                    selectedKey = list.get(idx).key();
                    requestUpdate();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= sideX && mouseX < sideX + sideW && mouseY >= listY && mouseY < listY + listH) {
            int visibleRows = Math.max(1, listH / ROW_H);
            int maxScroll = Math.max(0, filteredSeries().size() - visibleRows);
            if (maxScroll > 0) {
                listScroll = Math.clamp(listScroll + (scrollY < 0 ? 1 : -1), 0, maxScroll);
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, BG_BACKDROP);
        g.fill(left, top, left + panelW, top + panelH, BG_PANEL);
        g.outline(left, top, panelW, panelH, BORDER_OUTER);
        g.fill(left + 1, top + 1, left + panelW - 1, top + HEADER_H, BG_HEADER);
        g.fill(left + 1, top + HEADER_H, left + panelW - 1, top + HEADER_H + 1, 0x664BE5FF);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        extractBackground(g, mouseX, mouseY, delta);
        renderHeader(g, mouseX, mouseY);
        renderSidebar(g, mouseX, mouseY);
        renderChartPanel(g, mouseX, mouseY);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    private void renderHeader(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.item(headerIcon, left + 8, top + 6);
        g.text(font, Component.literal("Телеметрия сети"), left + 28, top + 6, CYAN, false);
        if (snapshot != null) {
            int dot = snapshot.networkActive() ? GREEN : RED;
            g.fill(left + 28, top + 18, left + 32, top + 22, dot);
            String stats =
                    snapshot.currentDrainFePerTick() + " FE/т · отслеживается: " + (5 + snapshot.trackedDynamicCount());
            int maxW = Math.max(40, windowTabStartX() - (left + 38) - 6);
            g.text(font, Component.literal(fit(stats, maxW)), left + 36, top + 16, MUTED, false);
        }

        int wx = windowTabStartX();
        for (int i = 0; i < 3; i++) {
            int tx = wx + i * 55;
            boolean act = windowId == i;
            boolean hover = mouseX >= tx && mouseX < tx + 52 && mouseY >= top + 5 && mouseY < top + 23;
            g.fill(tx, top + 5, tx + 52, top + 23, act ? 0xFF1C384A : (hover ? 0xFF212B38 : 0xFF151C26));
            g.outline(tx, top + 5, 52, 18, act ? CYAN : (hover ? 0xFF567089 : BORDER_SUBTLE));
            if (act) {
                g.fill(tx + 1, top + 21, tx + 51, top + 22, CYAN);
            }
            g.centeredText(font, Component.literal(WINDOW_LABELS[i]), tx + 26, top + 10, act ? 0xFFFFFFFF : MUTED);
        }
    }

    private void renderSidebar(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        // Trend filter chips
        int trendY = top + HEADER_H + 6 + 22;
        int chipW = (sideW - 6) / 3;
        for (int i = 0; i < 3; i++) {
            int cx = sideX + i * (chipW + 3);
            boolean act = trendFilter == i;
            boolean hover = mouseX >= cx && mouseX < cx + chipW && mouseY >= trendY && mouseY < trendY + 16;
            int accent = i == 1 ? GREEN : (i == 2 ? RED : CYAN);
            g.fill(cx, trendY, cx + chipW, trendY + 16, act ? 0xFF1B3344 : (hover ? 0xFF202A36 : 0xFF141B24));
            g.outline(cx, trendY, chipW, 16, act ? accent : BORDER_SUBTLE);
            g.centeredText(
                    font, Component.literal(TREND_LABELS[i]), cx + chipW / 2, trendY + 4, act ? 0xFFFFFFFF : accent);
        }

        // Scrollable list
        g.fill(sideX, listY, sideX + sideW, listY + listH, BG_SIDEBAR);
        g.outline(sideX, listY, sideW, listH, BORDER_SUBTLE);

        List<NetworkTelemetrySnapshot.SeriesSummary> list = filteredSeries();
        int visibleRows = Math.max(1, listH / ROW_H);
        int maxScroll = Math.max(0, list.size() - visibleRows);
        listScroll = Math.clamp(listScroll, 0, maxScroll);

        if (list.isEmpty()) {
            g.centeredText(
                    font,
                    Component.literal(snapshot == null ? "Сбор данных..." : "Нет совпадений"),
                    sideX + sideW / 2,
                    listY + listH / 2 - 4,
                    MUTED);
            return;
        }

        boolean hasScroll = list.size() > visibleRows;
        int contentW = hasScroll ? sideW - 6 : sideW - 2;
        for (int r = 0; r < visibleRows; r++) {
            int idx = listScroll + r;
            if (idx >= list.size()) {
                break;
            }
            NetworkTelemetrySnapshot.SeriesSummary s = list.get(idx);
            int ry = listY + r * ROW_H;
            boolean isSel = s.key().equals(selectedKey);
            boolean hover = mouseX >= sideX + 1 && mouseX < sideX + contentW && mouseY >= ry && mouseY < ry + ROW_H;
            int bg = isSel ? 0xFF1D3648 : (hover ? 0xFF1B2432 : (r % 2 == 0 ? 0xFF121720 : 0xFF151C26));
            g.fill(sideX + 1, ry + 1, sideX + contentW, ry + ROW_H - 1, bg);
            if (isSel) {
                g.outline(sideX + 1, ry + 1, contentW - 1, ROW_H - 2, CYAN);
            }

            int trendBar = s.ratePerMin() > 0.05 ? GREEN : (s.ratePerMin() < -0.05 ? RED : 0xFF42566B);
            g.fill(sideX + 2, ry + 3, sideX + 4, ry + ROW_H - 3, trendBar);
            g.item(iconFor(s.iconId()), sideX + 5, ry + 3);

            String rateStr = formatRate(s.ratePerMin(), s.kind());
            int rateW = font.width(rateStr);
            int rateColor = s.ratePerMin() > 0.05 ? GREEN : (s.ratePerMin() < -0.05 ? RED : MUTED);
            g.text(font, Component.literal(rateStr), sideX + contentW - 4 - rateW, ry + 7, rateColor, false);

            int nameMaxW = Math.max(24, contentW - rateW - 30);
            g.text(
                    font,
                    Component.literal(fit(s.label(), nameMaxW)),
                    sideX + 24,
                    ry + 7,
                    isSel ? 0xFFFFFFFF : TEXT,
                    false);
        }

        if (hasScroll) {
            int barX = sideX + sideW - 4;
            g.fill(barX, listY + 2, barX + 3, listY + listH - 2, 0xFF1E2633);
            int thumbH = Math.max(14, (listH - 4) * visibleRows / list.size());
            int thumbY = listY + 2 + (int) ((listH - 4 - thumbH) * (listScroll / (double) maxScroll));
            g.fill(barX, thumbY, barX + 3, thumbY + thumbH, CYAN);
        }
    }

    private void renderChartPanel(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.fill(chartX, chartY, chartX + chartW, chartY + chartH, BG_CARD);
        g.outline(chartX, chartY, chartW, chartH, BORDER_SUBTLE);

        if (snapshot == null) {
            g.centeredText(
                    font,
                    Component.literal("Загрузка телеметрии сети..."),
                    chartX + chartW / 2,
                    chartY + chartH / 2 - 4,
                    CYAN);
            return;
        }

        // Hero header inside chart card
        g.item(iconFor(snapshot.selectedIconId()), chartX + 8, chartY + 8);
        g.text(
                font,
                Component.literal(fit(snapshot.selectedLabel(), chartW - 140)),
                chartX + 28,
                chartY + 8,
                0xFFFFFFFF,
                false);
        String curStr =
                "Сейчас: " + formatValue(snapshot.selectedCurrent(), snapshot.selectedKind(), snapshot.selectedKey());
        g.text(font, Component.literal(curStr), chartX + 28, chartY + 20, GOLD, false);

        String rateBadge = formatRate(snapshot.selectedRatePerMin(), snapshot.selectedKind());
        int rateCol =
                snapshot.selectedRatePerMin() > 0.05 ? GREEN : (snapshot.selectedRatePerMin() < -0.05 ? RED : CYAN);
        g.text(
                font,
                Component.literal(rateBadge),
                chartX + chartW - 10 - font.width(rateBadge),
                chartY + 10,
                rateCol,
                false);

        String subStat =
                "Δ за окно: "
                        + (snapshot.selectedDeltaWindow() >= 0 ? "+" : "")
                        + formatValue(snapshot.selectedDeltaWindow(), snapshot.selectedKind(), snapshot.selectedKey());
        if (snapshot.selectedEtaSeconds() >= 0L) {
            subStat += "  ·  Хватит на: ~" + formatDuration(snapshot.selectedEtaSeconds());
        }
        g.text(font, Component.literal(fit(subStat, chartW - 18)), chartX + 8, chartY + 38, MUTED, false);

        // Plot canvas background & grid
        g.fill(plotX, plotY, plotX + plotW, plotY + plotH, BG_CHART);
        g.outline(plotX, plotY, plotW, plotH, BORDER_SUBTLE);

        long[] pts = snapshot.selectedPoints();
        if (pts.length == 0) {
            g.centeredText(
                    font,
                    Component.literal("Накопление точек... (1 с / точка)"),
                    plotX + plotW / 2,
                    plotY + plotH / 2 - 4,
                    MUTED);
            return;
        }

        long yMin = snapshot.selectedMin();
        long yMax = snapshot.selectedMax();
        if (yMax <= yMin) {
            yMin = Math.max(0L, yMin - 1L);
            yMax = yMin + 2L;
        }
        long ySpan = Math.max(1L, yMax - yMin);

        // 4 horizontal gridlines + crisp Y-axis labels
        for (int i = 0; i <= 4; i++) {
            int gy = plotY + (int) Math.round(plotH * (i / 4.0));
            if (i > 0 && i < 4) {
                g.fill(plotX + 1, gy, plotX + plotW - 1, gy + 1, 0x33405B76);
            }
            long valAt = yMax - Math.round(ySpan * (i / 4.0));
            String lbl = compact(valAt);
            g.text(font, Component.literal(lbl), plotX - 4 - font.width(lbl), gy - 4, MUTED, false);
        }

        // Smooth area fill + crisp trend line (fast integer columns, zero per-pixel bloat!)
        int lineColor =
                snapshot.selectedRatePerMin() > 0.05 ? GREEN : (snapshot.selectedRatePerMin() < -0.05 ? RED : CYAN);
        int fillTop = (lineColor & 0x00FFFFFF) | 0x55000000;
        int fillBot = (lineColor & 0x00FFFFFF) | 0x0A000000;

        int usableW = plotW - 4;
        int usableH = plotH - 6;
        int stepPx = 2;
        int prevPy = -1;
        for (int px = 0; px <= usableW; px += stepPx) {
            double frac = usableW <= 0 ? 0.0 : px / (double) usableW;
            double samplePos = frac * Math.max(0, pts.length - 1);
            int idx0 = Math.clamp((int) Math.floor(samplePos), 0, pts.length - 1);
            int idx1 = Math.min(pts.length - 1, idx0 + 1);
            double t = samplePos - idx0;
            double v = pts[idx0] + (pts[idx1] - pts[idx0]) * t;
            double norm = Math.clamp((v - yMin) / (double) ySpan, 0.0, 1.0);
            int py = plotY + 3 + (int) Math.round((1.0 - norm) * usableH);
            int gx = plotX + 2 + px;

            g.fillGradient(gx, py, Math.min(plotX + plotW - 1, gx + stepPx), plotY + plotH - 1, fillTop, fillBot);
            int lineY0 = prevPy < 0 ? py : Math.min(prevPy, py);
            int lineY1 = prevPy < 0 ? py + 2 : Math.max(prevPy, py) + 2;
            g.fill(
                    gx,
                    lineY0,
                    Math.min(plotX + plotW - 1, gx + stepPx),
                    Math.min(plotY + plotH - 1, lineY1),
                    lineColor);
            prevPy = py;
        }

        // X-axis time bounds
        String leftTime =
                windowId == NetworkTelemetryTracker.WINDOW_1H
                        ? "-60 мин"
                        : (windowId == NetworkTelemetryTracker.WINDOW_10M ? "-10 мин" : "-60 сек");
        g.text(font, Component.literal(leftTime), plotX, plotY + plotH + 5, MUTED, false);
        String rightTime = "сейчас";
        g.text(
                font,
                Component.literal(rightTime),
                plotX + plotW - font.width(rightTime),
                plotY + plotH + 5,
                MUTED,
                false);

        // Interactive hover crosshair & exact value readout
        if (mouseX >= plotX + 2 && mouseX <= plotX + plotW - 2 && mouseY >= plotY && mouseY <= plotY + plotH) {
            double frac = (mouseX - (plotX + 2)) / (double) Math.max(1, usableW);
            int idx = Math.clamp((int) Math.round(frac * Math.max(0, pts.length - 1)), 0, pts.length - 1);
            long val = pts[idx];
            double norm = Math.clamp((val - yMin) / (double) ySpan, 0.0, 1.0);
            int py = plotY + 3 + (int) Math.round((1.0 - norm) * usableH);

            g.fill(mouseX, plotY + 1, mouseX + 1, plotY + plotH - 1, 0x88FFFFFF);
            g.fill(mouseX - 2, py - 2, mouseX + 3, py + 3, 0xFFFFFFFF);

            int secPerPt =
                    windowId == NetworkTelemetryTracker.WINDOW_1H
                            ? 60
                            : (windowId == NetworkTelemetryTracker.WINDOW_10M ? 10 : 1);
            int agoSec = (pts.length - 1 - idx) * secPerPt;
            String agoText = agoSec == 0 ? "Сейчас" : ("-" + formatDuration(agoSec));
            String tip = agoText + ": " + formatValue(val, snapshot.selectedKind(), snapshot.selectedKey());
            int tw = font.width(tip) + 8;
            int tx = Math.clamp(mouseX + 6, plotX + 2, plotX + plotW - tw - 2);
            int ty = Math.max(plotY + 4, py - 18);
            g.fill(tx, ty, tx + tw, ty + 14, 0xEE0D1520);
            g.outline(tx, ty, tw, 14, lineColor);
            g.text(font, Component.literal(tip), tx + 4, ty + 3, 0xFFFFFFFF, false);
        }
    }

    private ItemStack iconFor(String iconId) {
        return iconCache.computeIfAbsent(iconId == null ? "" : iconId, MonitorSamples::iconStack);
    }

    private static String formatValue(long value, byte kind, String key) {
        long abs = Math.abs(value);
        String sign = value < 0 ? "-" : "";
        if (kind == NetworkTelemetryTracker.KIND_FLUID) {
            return sign + FluidFormat.formatAmount(abs);
        }
        if (kind == NetworkTelemetryTracker.KIND_GAS) {
            return sign + GasFormat.formatAmount(abs);
        }
        if (NetworkTelemetryTracker.KEY_ENERGY_TOTAL.equals(key)) {
            return sign + compact(abs) + " FE";
        }
        if (NetworkTelemetryTracker.KEY_ENERGY_DRAIN.equals(key)) {
            return sign + compact(abs) + " FE/т";
        }
        if (NetworkTelemetryTracker.KEY_XP.equals(key)) {
            return sign + compact(abs) + " XP";
        }
        return sign + compact(abs);
    }

    private static String formatRate(double ratePerMin, byte kind) {
        if (Math.abs(ratePerMin) < 0.05) {
            return "0/м";
        }
        String sign = ratePerMin > 0 ? "+" : "-";
        double abs = Math.abs(ratePerMin);
        if (kind == NetworkTelemetryTracker.KIND_FLUID || kind == NetworkTelemetryTracker.KIND_GAS) {
            return sign
                    + (abs >= 1000.0 ? String.format(Locale.ROOT, "%.1fB/м", abs / 1000.0) : Math.round(abs) + "mB/м");
        }
        return sign + compact(Math.round(abs)) + "/м";
    }

    private static String formatDuration(long seconds) {
        if (seconds < 60) {
            return seconds + " с";
        }
        if (seconds < 3600) {
            return (seconds / 60) + " м " + (seconds % 60) + " с";
        }
        return (seconds / 3600) + " ч " + ((seconds % 3600) / 60) + " м";
    }

    private static String compact(long v) {
        if (v >= 1_000_000_000L) {
            return String.format(Locale.ROOT, "%.1fG", v / 1_000_000_000.0);
        }
        if (v >= 1_000_000L) {
            return String.format(Locale.ROOT, "%.1fM", v / 1_000_000.0);
        }
        if (v >= 10_000L) {
            return String.format(Locale.ROOT, "%.1fk", v / 1_000.0);
        }
        return Long.toString(v);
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
