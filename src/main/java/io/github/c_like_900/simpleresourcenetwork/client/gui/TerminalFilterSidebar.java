package io.github.c_like_900.simpleresourcenetwork.client.gui;

import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilterState;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/** Compact left icon bookmarks for terminal categories; hover displays the full name and summary popup. */
public final class TerminalFilterSidebar {
    public static final int BOOKMARK_WIDTH = 24;
    private static final int TAB_HEIGHT = 20;
    private static final int TAB_STEP = 21;
    private static final int SCROLL_BUTTON_HEIGHT = 10;
    private static final int SETTINGS_HEIGHT = 20;

    private static final int COLOR_SELECTED_BG = 0xFF344654;
    private static final int COLOR_HOVERED_BG = 0xFF2D333E;
    private static final int COLOR_TAB_BG = 0xFF202026;
    private static final int COLOR_TAB_BORDER = 0xFF4A4A54;
    private static final int COLOR_HOVER_BORDER = 0xFF7B8C9E;
    private static final int COLOR_SELECTED_BORDER = 0xFF66CCD9;
    private static final int COLOR_ACCENT_BAR = 0xFF70DDE8;
    private static final int COLOR_MUTED_TEXT = 0xFF888899;

    private static final int KEY_ESCAPE = 256;

    private final TerminalFilterState state;
    private final Font font;
    private final int x, y, width, maxHeight;
    private final Runnable changed;
    private final @Nullable Runnable openSettings;
    private final EditBox searchBox;
    private int rowOffset;

    public TerminalFilterSidebar(
            TerminalFilterState state,
            Font font,
            int x,
            int y,
            int width,
            int height,
            boolean withSearch,
            Runnable changed) {
        this(state, font, x, y, width, height, withSearch, changed, null);
    }

    public TerminalFilterSidebar(
            TerminalFilterState state,
            Font font,
            int x,
            int y,
            int width,
            int height,
            boolean withSearch,
            Runnable changed,
            @Nullable Runnable openSettings) {
        this.state = state;
        this.font = font;
        this.x = x;
        this.y = y;
        this.width = width;
        this.maxHeight = height;
        this.changed = changed;
        this.openSettings = openSettings;
        this.searchBox = null;
    }

    public EditBox searchBox() {
        return searchBox;
    }

    private String allLabel() {
        return Component.translatable("gui.simple_resource_network.filters.all").getString();
    }

    public boolean matches(ItemStack stack) {
        return matches(stack, null);
    }

    public boolean matches(ItemStack stack, @Nullable Level level) {
        if (!state.matches(stack, level)) {
            return false;
        }
        String query = searchBox == null ? "" : searchBox.getValue().strip().toLowerCase(Locale.ROOT);
        return query.isEmpty()
                || stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(query)
                || BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().contains(query);
    }

    private int totalTabs() {
        return state.revision() < 0 ? 1 : state.filters().size() + 1;
    }

    private int settingsReserve() {
        return openSettings != null ? SETTINGS_HEIGHT + 2 : 0;
    }

    private int visibleTabCapacity(boolean paged) {
        int available = maxHeight - settingsReserve() - (paged ? SCROLL_BUTTON_HEIGHT * 2 + 2 : 0);
        return Math.max(1, available / TAB_STEP);
    }

    private boolean isPaged() {
        return totalTabs() > visibleTabCapacity(false);
    }

    private int visibleTabCount() {
        boolean paged = isPaged();
        return Math.min(totalTabs(), visibleTabCapacity(paged));
    }

    private int listStartY() {
        return y + (isPaged() ? SCROLL_BUTTON_HEIGHT + 1 : 0);
    }

    private int downScrollY() {
        return listStartY() + visibleTabCount() * TAB_STEP;
    }

    private int settingsY() {
        return isPaged() ? downScrollY() + SCROLL_BUTTON_HEIGHT + 2 : listStartY() + visibleTabCount() * TAB_STEP + 2;
    }

    private int stripBottomY() {
        return openSettings != null
                ? settingsY() + SETTINGS_HEIGHT
                : (isPaged() ? downScrollY() + SCROLL_BUTTON_HEIGHT : listStartY() + visibleTabCount() * TAB_STEP);
    }

    public boolean containsPoint(double pointX, double pointY) {
        return pointX >= x - 2 && pointX < x + width && pointY >= y && pointY < stripBottomY();
    }

    public void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        boolean loaded = state.revision() >= 0;
        var filters = state.filters();
        int total = totalTabs();
        boolean paged = isPaged();
        int visible = visibleTabCount();
        rowOffset = Math.clamp(rowOffset, 0, Math.max(0, total - visible));

        if (!loaded) {
            drawBookmark(
                    graphics,
                    x,
                    y,
                    false,
                    contains(mouseX, mouseY, x, y, width, TAB_HEIGHT),
                    new ItemStack(Items.COMPASS));
            if (contains(mouseX, mouseY, x, y, width, TAB_HEIGHT)) {
                tooltip(graphics, Component.literal("Загрузка фильтров…"), mouseX, mouseY);
            }
            return;
        }

        if (paged) {
            boolean canUp = rowOffset > 0;
            boolean hoverUp = canUp && contains(mouseX, mouseY, x + 2, y, width - 2, SCROLL_BUTTON_HEIGHT);
            graphics.fill(x + 2, y, x + width, y + SCROLL_BUTTON_HEIGHT, hoverUp ? COLOR_HOVERED_BG : COLOR_TAB_BG);
            graphics.outline(
                    x + 2, y, width - 2, SCROLL_BUTTON_HEIGHT, hoverUp ? COLOR_HOVER_BORDER : COLOR_TAB_BORDER);
            graphics.text(
                    font,
                    Component.literal("▲"),
                    x + (width - font.width("▲")) / 2 + 1,
                    y + 1,
                    canUp ? 0xFFDDDDDD : COLOR_MUTED_TEXT,
                    false);
        }

        int startY = listStartY();
        for (int row = 0; row < visible; row++) {
            int index = rowOffset + row;
            TerminalFilter filter = index == 0 ? null : filters.get(index - 1);
            String id = filter == null ? "" : filter.id();
            String name = filter == null ? allLabel() : filter.name();
            int tabY = startY + row * TAB_STEP;
            boolean selected = state.selectedId().equals(id);
            int tabX = selected ? x - 2 : x;
            int tabWidth = selected ? width + 2 : width;
            boolean hovered = contains(mouseX, mouseY, tabX, tabY, tabWidth, TAB_HEIGHT);

            drawBookmark(
                    graphics,
                    tabX,
                    tabY,
                    selected,
                    hovered,
                    filter == null ? new ItemStack(Items.COMPASS) : filter.iconStack());

            if (hovered) {
                int conditionCount = filter == null ? 0 : filter.totalConditionCount();
                Component titleLine =
                        Component.literal(name).withStyle(selected ? ChatFormatting.AQUA : ChatFormatting.WHITE);
                Component detailLine =
                        filter == null
                                ? Component.literal("Показывать все ресурсы сети").withStyle(ChatFormatting.GRAY)
                                : Component.literal(conditionSummary(conditionCount)).withStyle(ChatFormatting.GRAY);
                Component hintLine =
                        Component.translatable("gui.simple_resource_network.filters.display_only")
                                .withStyle(ChatFormatting.DARK_GRAY);
                graphics.setTooltipForNextFrame(
                        font,
                        java.util.List.of(titleLine, detailLine, hintLine),
                        java.util.Optional.empty(),
                        mouseX,
                        mouseY);
            }
        }

        if (paged) {
            int downY = downScrollY();
            boolean canDown = rowOffset + visible < total;
            boolean hoverDown = canDown && contains(mouseX, mouseY, x + 2, downY, width - 2, SCROLL_BUTTON_HEIGHT);
            graphics.fill(
                    x + 2, downY, x + width, downY + SCROLL_BUTTON_HEIGHT, hoverDown ? COLOR_HOVERED_BG : COLOR_TAB_BG);
            graphics.outline(
                    x + 2, downY, width - 2, SCROLL_BUTTON_HEIGHT, hoverDown ? COLOR_HOVER_BORDER : COLOR_TAB_BORDER);
            graphics.text(
                    font,
                    Component.literal("▼"),
                    x + (width - font.width("▼")) / 2 + 1,
                    downY + 1,
                    canDown ? 0xFFDDDDDD : COLOR_MUTED_TEXT,
                    false);
        }

        if (openSettings != null) {
            int gearY = settingsY();
            boolean hoverGear = contains(mouseX, mouseY, x + 2, gearY, width - 2, SETTINGS_HEIGHT);
            graphics.fill(
                    x + 2, gearY, x + width, gearY + SETTINGS_HEIGHT, hoverGear ? COLOR_HOVERED_BG : COLOR_TAB_BG);
            graphics.outline(
                    x + 2, gearY, width - 2, SETTINGS_HEIGHT, hoverGear ? COLOR_HOVER_BORDER : COLOR_TAB_BORDER);
            graphics.text(
                    font,
                    Component.literal("⚙"),
                    x + 2 + (width - 2 - font.width("⚙")) / 2,
                    gearY + 6,
                    hoverGear ? 0xFFFFCC66 : 0xFFCCCCCC,
                    false);
            if (hoverGear) {
                tooltip(graphics, Component.literal("Настроить фильтры сети"), mouseX, mouseY);
            }
        }
    }

    private void drawBookmark(
            GuiGraphicsExtractor graphics, int tabX, int tabY, boolean selected, boolean hovered, ItemStack icon) {
        int tabWidth = selected ? width + 2 : width;
        int bg = selected ? COLOR_SELECTED_BG : (hovered ? COLOR_HOVERED_BG : COLOR_TAB_BG);
        int border = selected ? COLOR_SELECTED_BORDER : (hovered ? COLOR_HOVER_BORDER : COLOR_TAB_BORDER);
        graphics.fill(tabX, tabY, tabX + tabWidth, tabY + TAB_HEIGHT, bg);
        graphics.outline(tabX, tabY, tabWidth, TAB_HEIGHT, border);
        if (selected) {
            graphics.fill(tabX + 1, tabY + 2, tabX + 3, tabY + TAB_HEIGHT - 2, COLOR_ACCENT_BAR);
        }
        graphics.item(icon, tabX + (selected ? 5 : 4), tabY + 2);
    }

    private static String conditionSummary(int count) {
        if (count == 0) {
            return "Без ограничений (все предметы)";
        }
        if (count == 1) {
            return "1 условие";
        }
        if (count >= 2 && count <= 4) {
            return count + " условия";
        }
        return count + " условий";
    }

    public boolean mouseClicked(MouseButtonEvent event) {
        if (event.button() != 0 || !containsPoint(event.x(), event.y())) {
            return false;
        }
        if (state.revision() < 0) {
            return true;
        }
        boolean paged = isPaged();
        int visible = visibleTabCount();
        int total = totalTabs();
        if (paged && contains(event.x(), event.y(), x + 2, y, width - 2, SCROLL_BUTTON_HEIGHT)) {
            rowOffset = Math.max(0, rowOffset - 1);
            return true;
        }
        if (paged && contains(event.x(), event.y(), x + 2, downScrollY(), width - 2, SCROLL_BUTTON_HEIGHT)) {
            rowOffset = Math.min(Math.max(0, total - visible), rowOffset + 1);
            return true;
        }
        if (openSettings != null && contains(event.x(), event.y(), x + 2, settingsY(), width - 2, SETTINGS_HEIGHT)) {
            openSettings.run();
            return true;
        }
        int startY = listStartY();
        int row = (int) (event.y() - startY) / TAB_STEP;
        if (event.y() >= startY && row >= 0 && row < visible && ((int) (event.y() - startY) % TAB_STEP) < TAB_HEIGHT) {
            int index = rowOffset + row;
            if (index < total) {
                state.select(index == 0 ? "" : state.filters().get(index - 1).id());
                changed.run();
            }
            return true;
        }
        return true;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (!containsPoint(mouseX, mouseY)) {
            return false;
        }
        int visible = visibleTabCount();
        rowOffset = Math.clamp(rowOffset + (scrollY < 0 ? 1 : -1), 0, Math.max(0, totalTabs() - visible));
        return true;
    }

    public boolean keyPressed(KeyEvent event) {
        if (searchBox == null || !searchBox.isFocused()) {
            return false;
        }
        if (event.key() == KEY_ESCAPE) {
            searchBox.setFocused(false);
        } else {
            searchBox.keyPressed(event);
        }
        return true;
    }

    public boolean charTyped(CharacterEvent event) {
        return searchBox != null && searchBox.isFocused() && searchBox.charTyped(event);
    }

    private void tooltip(GuiGraphicsExtractor graphics, Component value, int mouseX, int mouseY) {
        graphics.setTooltipForNextFrame(font, font.split(value, 210), mouseX, mouseY);
    }

    private static boolean contains(double pointX, double pointY, int x, int y, int regionWidth, int regionHeight) {
        return pointX >= x && pointX < x + regionWidth && pointY >= y && pointY < y + regionHeight;
    }
}
