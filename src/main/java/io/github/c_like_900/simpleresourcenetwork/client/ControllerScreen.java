package io.github.c_like_900.simpleresourcenetwork.client;

import static io.github.c_like_900.simpleresourcenetwork.menu.ControllerLayout.*;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.client.gui.WirelessTerminalTabs;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerLayout;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerSection;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ControllerSnapshotPayload;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentView;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Subsystem overview, independent level tracks, and a focused server-authoritative purchase page. */
public class ControllerScreen extends AbstractContainerScreen<ControllerMenu> {
    // The palette preserves the existing appearance; geometry is kept separately in ControllerLayout.
    private static final int SCREEN_SHADE_TOP = 0xC0101010;
    private static final int SCREEN_SHADE_BOTTOM = 0xD0101010;
    private static final int WINDOW_BACKGROUND = 0xFF25272E;
    private static final int WINDOW_BORDER = 0xFF535B67;
    private static final int HEADER_BACKGROUND = 0xFF181C23;
    private static final int ENERGY_BAR_BACKGROUND = 0xFF13161C;
    private static final int ENERGY_BAR_FILL = 0xFFD4AE64;
    private static final int SELECTED_SUBSYSTEM_BACKGROUND = 0xFF344550;
    private static final int SUBSYSTEM_BACKGROUND = 0xFF1B2028;
    private static final int SUBSYSTEM_SELECTION_MARKER = 0xFF82D5DA;
    private static final int SUBSYSTEM_PROGRESS_FILL = 0xFF72BDA0;
    private static final int DETAIL_BACKGROUND = 0xFF191E26;
    private static final int DETAIL_BORDER = 0xFF414C5B;
    private static final int TRACK_HOVER_BACKGROUND = 0xFF2D414C;
    private static final int TRACK_BACKGROUND = 0xFF222B35;
    private static final int TRACK_HOVER_BORDER = 0xFF7BC9D0;
    private static final int TRACK_BORDER = 0xFF3A4C5A;
    private static final int TRACK_NAME_COLOR = 0xFFE2EAF1;
    private static final int TRACK_LEVEL_COLOR = 0xFFCFBA85;
    private static final int TRACK_EFFECT_COLOR = 0xFF9BB5C3;
    private static final int LOCKED_LEVEL_COLOR = 0xFF465461;
    private static final int UNLOCKED_LEVEL_COLOR = 0xFF78D1B0;
    private static final int EFFECT_DIVIDER_COLOR = 0xFF384451;
    private static final int COST_ROW_BACKGROUND = 0xFF252D38;
    private static final int AVAILABLE_COST_MARKER = 0xFF75CAA4;
    private static final int MISSING_COST_MARKER = 0xFFD67A78;
    private static final int HEADING_COLOR = 0xFFE9C880;
    private static final int LOADING_TEXT_COLOR = 0xFFADB8C5;
    private static final int NETWORK_ACTIVE_COLOR = 0xFF8DD9AF;
    private static final int NETWORK_ERROR_COLOR = 0xFFEB9996;
    private static final int ENERGY_TEXT_COLOR = 0xFFDCE4EC;
    private static final int SERVER_MESSAGE_COLOR = 0xFFE6C581;
    private static final int NETWORK_DETAILS_COLOR = 0xFF98A7B7;
    private static final int SELECTED_SUBSYSTEM_TEXT = 0xFFFFFFFF;
    private static final int SUBSYSTEM_TEXT_COLOR = 0xFFBEC8D3;
    private static final int TRACK_HINT_COLOR = 0xFF94A7B7;
    private static final int EFFECT_CAPTION_COLOR = 0xFF91A3B5;
    private static final int CURRENT_EFFECT_COLOR = 0xFFCCD9E5;
    private static final int NEXT_EFFECT_COLOR = 0xFF91DFBF;
    private static final int COST_HEADING_COLOR = 0xFF96A9BA;
    private static final int COST_NAME_COLOR = 0xFFE0E6ED;
    private static final int MISSING_COST_TEXT = 0xFFED9290;
    private static final int PAYMENT_HINT_COLOR = 0xFF8FA0B2;
    private ControllerSection group = ControllerSection.ENERGY;
    private int navigationOffset;
    private boolean draggingNavigation;
    private double navigationGrabOffset;
    private DevelopmentAttribute selected;
    private int costOffset;
    private DevelopmentAttribute costAttribute;
    private int costLevel = -1;
    private List<DevelopmentView.Cost> displayedCosts = List.of();
    private static final int SERVER_MESSAGE_DURATION_TICKS = 100;
    private static final int NETWORK_ACTIVE_STATUS = 1;
    private static final int NETWORK_CONFLICT_STATUS = 2;
    private static final int THOUSAND = 1_000;
    private static final int MILLION = 1_000_000;

    private int messageTicksRemaining;
    private String serverMessage = "";
    private DarkButton purchaseButton;
    private DarkButton returnToTracksButton;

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
        draggingNavigation = false;
        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("Фильтры сети"),
                                branch -> sendMenuAction(ControllerMenu.FILTERS_BUTTON))
                        .bounds(
                                leftPos + FILTER_BUTTON_X,
                                topPos + FILTER_BUTTON_Y,
                                FILTER_BUTTON_WIDTH,
                                FILTER_BUTTON_HEIGHT)
                        .build());
        returnToTracksButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("< Ветки"),
                                        ignored -> {
                                            selected = null;
                                            updateButtons();
                                        })
                                .bounds(
                                        leftPos + CONTENT_X + CONTENT_WIDTH - BACK_BUTTON_WIDTH,
                                        topPos + DETAIL_HEADER_Y,
                                        BACK_BUTTON_WIDTH,
                                        BACK_BUTTON_HEIGHT)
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

    private List<DevelopmentAttribute> getVisibleAttributes() {
        return group.attributes();
    }

    private void updateButtons() {
        synchronizeCostViewport();
        if (purchaseButton == null) {
            return;
        }
        purchaseButton.visible = selected != null;
        returnToTracksButton.visible = selected != null;
        var attributeView = getAttributeView(selected);
        purchaseButton.active =
                attributeView != null && attributeView.affordable() && attributeView.level() < attributeView.maximum();
        purchaseButton.setMessage(Component.literal(purchaseButtonLabel(attributeView)));
    }

    private void synchronizeCostViewport() {
        // Availability changes continuously; keep the position unless the selected price changes.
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
        String heading = "Цена · уровень " + (view.level() + 1);
        if (view.costs().size() > MAX_COST_ROWS) {
            heading +=
                    " · "
                            + (costOffset + 1)
                            + "–"
                            + Math.min(view.costs().size(), costOffset + MAX_COST_ROWS)
                            + "/"
                            + view.costs().size()
                            + " ↕";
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
            return "Улучшить до уровня " + (attributeView.level() + 1);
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
        drawSubsystemNavigation(graphics, snapshot);
        fillPanel(graphics, DETAIL_X, DETAIL_Y, DETAIL_WIDTH, DETAIL_HEIGHT, DETAIL_BACKGROUND);
        drawOutline(graphics, DETAIL_X, DETAIL_Y, DETAIL_WIDTH, DETAIL_HEIGHT, DETAIL_BORDER);
        if (snapshot == null) {
            return;
        }
        if (selected == null) {
            drawAttributeTracks(graphics, mouseX, mouseY);
        } else {
            drawCostRows(graphics);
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

    private void drawSubsystemNavigation(GuiGraphicsExtractor graphics, ControllerSnapshotPayload snapshot) {
        var sections = ControllerSection.values();
        navigationOffset = Math.clamp(navigationOffset, 0, maximumNavigationOffset());
        for (int row = 0; row < NAV_VISIBLE_ROWS && navigationOffset + row < sections.length; row++) {
            var section = sections[navigationOffset + row];
            int y = NAV_Y + row * NAV_STEP;
            fillPanel(
                    graphics,
                    NAV_X,
                    y,
                    NAV_ROW_WIDTH,
                    NAV_HEIGHT,
                    section == group ? SELECTED_SUBSYSTEM_BACKGROUND : SUBSYSTEM_BACKGROUND);
            if (section == group) {
                fillPanel(graphics, NAV_X, y, SELECTION_MARKER_WIDTH, NAV_HEIGHT, SUBSYSTEM_SELECTION_MARKER);
            }
            if (snapshot != null) {
                int level = 0, max = 0;
                for (var attribute : section.attributes()) {
                    var attributeView = getAttributeView(attribute);
                    level += attributeView.level();
                    max += attributeView.maximum();
                }
                if (max > 0 && level > 0) {
                    fillPanel(
                            graphics,
                            NAV_X + NAV_PROGRESS_X_PADDING,
                            y + NAV_HEIGHT - NAV_PROGRESS_BOTTOM_PADDING,
                            (NAV_ROW_WIDTH - 2 * NAV_PROGRESS_X_PADDING) * level / max,
                            1,
                            SUBSYSTEM_PROGRESS_FILL);
                }
            }
        }
        if (maximumNavigationOffset() > 0) {
            fillPanel(graphics, NAV_SCROLL_X, NAV_Y, NAV_SCROLL_WIDTH, NAV_VIEW_HEIGHT, ENERGY_BAR_BACKGROUND);
            fillPanel(
                    graphics,
                    NAV_SCROLL_X,
                    navigationThumbY(),
                    NAV_SCROLL_WIDTH,
                    navigationThumbHeight(),
                    draggingNavigation ? SUBSYSTEM_SELECTION_MARKER : TRACK_BORDER);
        }
    }

    private int maximumNavigationOffset() {
        return Math.max(0, ControllerSection.values().length - NAV_VISIBLE_ROWS);
    }

    private int navigationThumbHeight() {
        return Math.max(NAV_HEIGHT, NAV_VIEW_HEIGHT * NAV_VISIBLE_ROWS / ControllerSection.values().length);
    }

    private int navigationThumbY() {
        int maximum = maximumNavigationOffset();
        return NAV_Y + (maximum == 0 ? 0 : navigationOffset * (NAV_VIEW_HEIGHT - navigationThumbHeight()) / maximum);
    }

    private int navigationIndexAt(int x, int y) {
        if (!isInside(x, y, NAV_X, NAV_Y, NAV_ROW_WIDTH, NAV_VIEW_HEIGHT)) {
            return -1;
        }
        int row = (y - NAV_Y) / NAV_STEP;
        int index = navigationOffset + row;
        return (y - NAV_Y) % NAV_STEP < NAV_HEIGHT && index < ControllerSection.values().length ? index : -1;
    }

    private void dragNavigation(double mouseY) {
        double travel = NAV_VIEW_HEIGHT - navigationThumbHeight();
        if (travel > 0) {
            double position = mouseY - topPos - NAV_Y - navigationGrabOffset;
            navigationOffset =
                    Math.clamp(
                            (int) Math.round(position / travel * maximumNavigationOffset()),
                            0,
                            maximumNavigationOffset());
        }
    }

    private void drawAttributeTracks(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        var visibleAttributes = getVisibleAttributes();
        for (int i = 0; i < visibleAttributes.size(); i++) {
            var attribute = visibleAttributes.get(i);
            var attributeView = getAttributeView(attribute);
            var bounds = track(i, visibleAttributes.size());
            int x = bounds.x(), y = bounds.y(), trackWidth = bounds.width();
            boolean hover = isInside(mouseX - leftPos, mouseY - topPos, x, y, trackWidth, bounds.height());
            fillPanel(graphics, x, y, trackWidth, bounds.height(), hover ? TRACK_HOVER_BACKGROUND : TRACK_BACKGROUND);
            drawOutline(graphics, x, y, trackWidth, bounds.height(), hover ? TRACK_HOVER_BORDER : TRACK_BORDER);
            String label =
                    bounds.compact() && attribute == DevelopmentAttribute.DRAWER_EFFICIENCY
                            ? "Расход хранения"
                            : attribute.label();
            graphics.text(
                    font,
                    Component.literal(
                            truncateText(
                                    label,
                                    trackWidth
                                            - (bounds.compact()
                                                    ? 2 * TRACK_TEXT_X_PADDING
                                                    : TRACK_NAME_RESERVED_WIDTH))),
                    leftPos + x + TRACK_TEXT_X_PADDING,
                    topPos + y + TRACK_NAME_Y_PADDING,
                    TRACK_NAME_COLOR,
                    false);
            String counter = attributeView.level() + "/" + attributeView.maximum();
            graphics.text(
                    font,
                    Component.literal(counter),
                    leftPos + x + trackWidth - TRACK_TEXT_X_PADDING - font.width(counter),
                    topPos + y + (bounds.compact() ? 33 : TRACK_NAME_Y_PADDING),
                    TRACK_LEVEL_COLOR,
                    false);
            String effect = bounds.compact() ? compactStorageEffect(attribute) : attributeView.currentEffect();
            graphics.text(
                    font,
                    Component.literal(truncateText(effect, trackWidth - 2 * TRACK_TEXT_X_PADDING)),
                    leftPos + x + TRACK_TEXT_X_PADDING,
                    topPos + y + (bounds.compact() ? 20 : TRACK_EFFECT_Y_PADDING),
                    TRACK_EFFECT_COLOR,
                    false);
            int span = trackWidth - LEVEL_LINE_MARGIN, steps = Math.max(1, attributeView.maximum());
            int levelY = bounds.compact() ? 48 : LEVEL_NODE_Y_PADDING;
            for (int n = 0; n <= attributeView.maximum(); n++) {
                int nx = x + LEVEL_FIRST_NODE_X_PADDING + n * span / steps;
                if (n < steps) {
                    fillPanel(
                            graphics,
                            nx + LEVEL_CONNECTOR_X_PADDING,
                            y + levelY + 3,
                            span / steps - LEVEL_CONNECTOR_X_PADDING,
                            1,
                            LOCKED_LEVEL_COLOR);
                }
                fillPanel(
                        graphics,
                        nx,
                        y + levelY,
                        LEVEL_NODE_SIZE,
                        LEVEL_NODE_SIZE,
                        n <= attributeView.level() ? UNLOCKED_LEVEL_COLOR : LOCKED_LEVEL_COLOR);
            }
        }
    }

    private String compactStorageEffect(DevelopmentAttribute attribute) {
        // The full authoritative server effect remains available in the tooltip and purchase page.
        String effect = getAttributeView(attribute).currentEffect();
        return effect.replace("предметов на ящик", "на ящик")
                .replace("предметов на ячейку", "на ячейку")
                .replace("Расход хранения", "Расход");
    }

    private void drawCostRows(GuiGraphicsExtractor graphics) {
        synchronizeCostViewport();
        fillPanel(graphics, CONTENT_X, EFFECT_DIVIDER_Y, CONTENT_WIDTH, 1, EFFECT_DIVIDER_COLOR);
        var attributeView = getAttributeView(selected);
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
                "Контроллер · ветки развития",
                OUTER_PADDING,
                TITLE_Y,
                FILTER_BUTTON_X - 2 * OUTER_PADDING,
                HEADING_COLOR);
        var snapshot = menu.getSnapshot();
        if (snapshot == null) {
            drawLabel(
                    graphics, "Получение данных сети…", CONTENT_X, LOADING_LABEL_Y, CONTENT_WIDTH, LOADING_TEXT_COLOR);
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
                CONTENT_X,
                ENERGY_LABEL_Y,
                CONTENT_WIDTH,
                ENERGY_TEXT_COLOR);
        drawLabel(
                graphics,
                messageTicksRemaining > 0 ? serverMessage : snapshot.nodes() + " устр. · " + snapshot.drain() + " FE/т",
                CONTENT_X,
                NETWORK_DETAILS_Y,
                CONTENT_WIDTH,
                messageTicksRemaining > 0 ? SERVER_MESSAGE_COLOR : NETWORK_DETAILS_COLOR);
        var sections = ControllerSection.values();
        for (int row = 0; row < NAV_VISIBLE_ROWS && navigationOffset + row < sections.length; row++) {
            var section = sections[navigationOffset + row];
            drawLabel(
                    graphics,
                    section.label(),
                    NAV_X + TRACK_TEXT_X_PADDING,
                    NAV_Y + row * NAV_STEP + TRACK_NAME_Y_PADDING,
                    NAV_ROW_WIDTH - 2 * TRACK_TEXT_X_PADDING,
                    section == group ? SELECTED_SUBSYSTEM_TEXT : SUBSYSTEM_TEXT_COLOR);
        }
        drawLabel(
                graphics,
                (navigationOffset + 1)
                        + "–"
                        + Math.min(sections.length, navigationOffset + NAV_VISIBLE_ROWS)
                        + " / "
                        + sections.length,
                NAV_X + TRACK_TEXT_X_PADDING,
                NAV_COUNTER_Y,
                NAV_WIDTH - 2 * TRACK_TEXT_X_PADDING,
                NETWORK_DETAILS_COLOR);
        if (selected == null) {
            drawLabel(
                    graphics,
                    group.label() + " · независимые ветки",
                    CONTENT_X,
                    GROUP_HEADING_Y,
                    CONTENT_WIDTH,
                    HEADING_COLOR);
            drawLabel(
                    graphics,
                    "Выберите характеристику. Остальные не изменятся.",
                    CONTENT_X,
                    OVERVIEW_HINT_Y,
                    CONTENT_WIDTH,
                    TRACK_HINT_COLOR);
            return;
        }
        var attributeView = getAttributeView(selected);
        drawLabel(
                graphics,
                selected.label(),
                CONTENT_X,
                ATTRIBUTE_HEADING_Y,
                CONTENT_WIDTH - BACK_BUTTON_WIDTH - BACK_BUTTON_GAP,
                HEADING_COLOR);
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
                    "Все уровни этой ветки приобретены.",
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
                    "Оплата из сети и инвентаря. Ветки независимы.",
                    CONTENT_X,
                    Math.max(PAYMENT_HINT_MIN_Y, costY(attributeView.costs().size()) + COST_TEXT_Y_PADDING),
                    CONTENT_WIDTH,
                    PAYMENT_HINT_COLOR);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        int x = (int) event.x() - leftPos, y = (int) event.y() - topPos;
        if (event.button() == GLFW_MOUSE_BUTTON_LEFT
                && maximumNavigationOffset() > 0
                && isInside(x, y, NAV_SCROLL_X, NAV_Y, NAV_SCROLL_WIDTH, NAV_VIEW_HEIGHT)) {
            draggingNavigation = true;
            navigationGrabOffset =
                    y >= navigationThumbY() && y < navigationThumbY() + navigationThumbHeight()
                            ? y - navigationThumbY()
                            : navigationThumbHeight() / 2.0;
            dragNavigation(event.y());
            return true;
        }
        if (event.button() == GLFW_MOUSE_BUTTON_LEFT && isInside(x, y, NAV_X, NAV_Y, NAV_ROW_WIDTH, NAV_VIEW_HEIGHT)) {
            int index = navigationIndexAt(x, y);
            if (index >= 0) {
                group = ControllerSection.values()[index];
                selected = null;
                updateButtons();
            }
            return true;
        }
        if (event.button() == GLFW_MOUSE_BUTTON_LEFT && selected == null && menu.getSnapshot() != null) {
            var list = getVisibleAttributes();
            for (int i = 0; i < list.size(); i++) {
                var bounds = track(i, list.size());
                if (isInside(x, y, bounds.x(), bounds.y(), bounds.width(), bounds.height())) {
                    selected = list.get(i);
                    updateButtons();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, twice);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        synchronizeCostViewport();
        if (scrollY != 0
                && selected != null
                && isInside(
                        (int) mouseX - leftPos,
                        (int) mouseY - topPos,
                        CONTENT_X,
                        COST_Y,
                        CONTENT_WIDTH,
                        COST_VIEW_HEIGHT)) {
            costOffset =
                    Math.clamp(
                            costOffset + (scrollY < 0 ? 1 : -1), 0, Math.max(0, displayedCosts.size() - MAX_COST_ROWS));
            return true;
        }
        if (scrollY != 0
                && isInside((int) mouseX - leftPos, (int) mouseY - topPos, NAV_X, NAV_Y, NAV_WIDTH, NAV_VIEW_HEIGHT)) {
            navigationOffset = Math.clamp(navigationOffset + (scrollY < 0 ? 1 : -1), 0, maximumNavigationOffset());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (draggingNavigation && event.button() == GLFW_MOUSE_BUTTON_LEFT) {
            dragNavigation(event.y());
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingNavigation && event.button() == GLFW_MOUSE_BUTTON_LEFT) {
            draggingNavigation = false;
            return true;
        }
        return super.mouseReleased(event);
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
        int x = mouseX - leftPos, y = mouseY - topPos;
        List<Component> lines = new ArrayList<>();
        var snapshot = menu.getSnapshot();
        if (snapshot == null) {
            return;
        }
        int navigationIndex = navigationIndexAt(x, y);
        if (navigationIndex >= 0) {
            var section = ControllerSection.values()[navigationIndex];
            lines.add(Component.literal(section.label()));
            for (var attribute : section.attributes()) {
                var attributeView = getAttributeView(attribute);
                lines.add(
                        Component.literal(
                                attribute.label()
                                        + ": "
                                        + attributeView.level()
                                        + "/"
                                        + attributeView.maximum()
                                        + " · "
                                        + attributeView.currentEffect()));
            }
        } else if (selected == null) {
            var list = getVisibleAttributes();
            for (int i = 0; i < list.size(); i++) {
                var bounds = track(i, list.size());
                if (isInside(x, y, bounds.x(), bounds.y(), bounds.width(), bounds.height())) {
                    var attribute = list.get(i);
                    var attributeView = getAttributeView(attribute);
                    lines.add(
                            Component.literal(
                                    attribute.label() + " · " + attributeView.level() + "/" + attributeView.maximum()));
                    lines.add(Component.literal(attribute.description()));
                    lines.add(Component.literal("Сейчас: " + attributeView.currentEffect()));
                    lines.add(Component.literal("Следующий уровень: " + attributeView.nextEffect()));
                    lines.add(Component.literal("Можно развивать любые ветки в любом порядке."));
                }
            }
        } else {
            var attributeView = getAttributeView(selected);
            if (isInside(x, y, CONTENT_X, COST_Y, CONTENT_WIDTH, COST_VIEW_HEIGHT)) {
                int i = costOffset + (y - COST_Y) / COST_STEP;
                if (i < attributeView.costs().size()) {
                    var cost = attributeView.costs().get(i);
                    lines.add(cost.item().getHoverName());
                    lines.add(
                            Component.literal(
                                    String.format(
                                            "Сеть + инвентарь: %,d · нужно: %,d", cost.available(), cost.required())));
                }
            } else if (isInside(x, y, CONTENT_X, COST_HEADING_Y, CONTENT_WIDTH, COST_Y - COST_HEADING_Y)) {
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
                    DETAIL_HEADER_Y,
                    CONTENT_WIDTH - BACK_BUTTON_WIDTH - ATTRIBUTE_HEADING_TOOLTIP_GAP,
                    ATTRIBUTE_HEADING_TOOLTIP_HEIGHT)) {
                lines.add(Component.literal(selected.label()));
                lines.add(Component.literal(selected.description()));
                lines.add(Component.literal("Уровень: " + attributeView.level() + " / " + attributeView.maximum()));
            } else if (isInside(x, y, CONTENT_X, CURRENT_EFFECT_TOOLTIP_Y, CONTENT_WIDTH, EFFECT_TOOLTIP_HEIGHT)) {
                lines.add(Component.literal(attributeView.currentEffect()));
            } else if (isInside(x, y, CONTENT_X, NEXT_EFFECT_TOOLTIP_Y, CONTENT_WIDTH, EFFECT_TOOLTIP_HEIGHT)) {
                lines.add(Component.literal(attributeView.nextEffect()));
            } else if (isInside(x, y, CONTENT_X, BUTTON_Y, CONTENT_WIDTH, BUTTON_HEIGHT)) {
                lines.add(Component.literal(attributeView.availability()));
                lines.add(
                        Component.literal(
                                "Сервер проверит покупку. В выживании вся стоимость списывается одной"
                                        + " операцией. Остальные характеристики не изменятся."));
            }
        }
        if (isInside(x, y, OUTER_PADDING, NETWORK_TOOLTIP_Y, WIDTH - 2 * OUTER_PADDING, NETWORK_TOOLTIP_HEIGHT)) {
            lines.add(
                    Component.literal(
                            String.format(
                                    "Энергия: %,d / %,d FE · расход: %,d FE/т",
                                    snapshot.energy(), snapshot.capacity(), snapshot.drain())));
            if (messageTicksRemaining > 0) {
                lines.add(Component.literal(serverMessage));
            }
        }
        if (lines.isEmpty()) {
            super.extractTooltip(graphics, mouseX, mouseY);
        } else {
            int tooltipWidth = Math.max(TOOLTIP_MIN_WIDTH, Math.min(TOOLTIP_MAX_WIDTH, width - TOOLTIP_SCREEN_PADDING));
            var tooltipLines = lines.stream().flatMap(line -> font.split(line, tooltipWidth).stream()).toList();
            graphics.setTooltipForNextFrame(font, tooltipLines, mouseX, mouseY);
        }
    }

    private void fillPanel(GuiGraphicsExtractor graphics, int x, int y, int panelWidth, int panelHeight, int color) {
        if (panelWidth > 0 && panelHeight > 0) {
            graphics.fill(leftPos + x, topPos + y, leftPos + x + panelWidth, topPos + y + panelHeight, color);
        }
    }

    private void drawOutline(GuiGraphicsExtractor graphics, int x, int y, int panelWidth, int panelHeight, int color) {
        graphics.outline(leftPos + x, topPos + y, panelWidth, panelHeight, color);
    }

    private String truncateText(String value, int maximumWidth) {
        return font.width(value) <= maximumWidth
                ? value
                : font.plainSubstrByWidth(value, Math.max(0, maximumWidth - font.width("…"))) + "…";
    }

    // Container labels use menu-relative coordinates; background items use screen coordinates.
    private void drawLabel(GuiGraphicsExtractor graphics, String value, int x, int y, int maximumWidth, int color) {
        graphics.text(font, Component.literal(truncateText(value, maximumWidth)), x, y, color, false);
    }

    private void drawRightAlignedLabel(
            GuiGraphicsExtractor graphics, String value, int end, int y, int maximumWidth, int color) {
        String fitted = truncateText(value, maximumWidth);
        graphics.text(font, Component.literal(fitted), end - font.width(fitted), y, color, false);
    }

    private static String formatCount(int count) {
        if (count >= MILLION) {
            return String.format(Locale.ROOT, "%.1fМ", count / (double) MILLION).replace(".0", "");
        }
        if (count >= THOUSAND) {
            return String.format(Locale.ROOT, "%.1fк", count / (double) THOUSAND).replace(".0", "");
        }
        return Integer.toString(count);
    }

    private static boolean isInside(int x, int y, int boundsX, int boundsY, int boundsWidth, int boundsHeight) {
        return x >= boundsX && x < boundsX + boundsWidth && y >= boundsY && y < boundsY + boundsHeight;
    }
}
