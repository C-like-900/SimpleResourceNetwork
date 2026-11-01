package io.github.c_like_900.simpleresourcenetwork.client.gui;

import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilterState;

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

import java.util.Locale;

/** Compact left category selector; selection and search belong only to its menu. */
public final class TerminalFilterSidebar {
    private static final int COLOR_SELECTED_ROW = 0xFF344654;
    private static final int COLOR_HOVERED_ROW = 0xFF2A2A32;
    private static final int COLOR_ROW = 0xFF18181D;
    private static final int COLOR_PANEL = 0xFF202026;
    private static final int COLOR_PANEL_BORDER = 0xFF454550;
    private static final int COLOR_HEADING = 0xFFFFBB55;
    private static final int COLOR_MUTED_TEXT = 0xFF888899;

    private static final int LOADING_PANEL_HEIGHT = 42;
    private static final int KEY_ESCAPE = 256;

    private final TerminalFilterState state;
    private final Font font;
    private final int x, y, width, maxHeight;
    private final Runnable changed;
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
        this.state = state;
        this.font = font;
        this.x = x;
        this.y = y;
        this.width = width;
        this.maxHeight = height;
        this.changed = changed;
        this.searchBox =
                withSearch
                        ? new EditBox(
                                font,
                                x + 5,
                                y + TerminalFilterPanelLayout.measure(state.filters().size(), height, true).searchY(),
                                width - 10,
                                14,
                                Component.translatable("gui.simple_resource_network.filters.search"))
                        : null;
        if (searchBox != null) {
            searchBox.setMaxLength(64);
            searchBox.setHint(Component.translatable("gui.simple_resource_network.filters.search"));
            searchBox.setResponder(value -> changed.run());
            searchBox.visible = state.revision() >= 0;
        }
    }

    private TerminalFilterPanelLayout layout() {
        return TerminalFilterPanelLayout.measure(state.filters().size(), maxHeight, searchBox != null);
    }

    public EditBox searchBox() {
        return searchBox;
    }

    private String allLabel() {
        return Component.translatable("gui.simple_resource_network.filters.all").getString();
    }

    public boolean matches(ItemStack stack) {
        if (!state.matches(stack)) {
            return false;
        }
        String query = searchBox == null ? "" : searchBox.getValue().strip().toLowerCase(Locale.ROOT);
        return query.isEmpty()
                || stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(query)
                || BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().contains(query);
    }

    public void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        boolean loaded = state.revision() >= 0;
        TerminalFilterPanelLayout layout = layout();
        int panelHeight = loaded ? layout.height() : LOADING_PANEL_HEIGHT;
        if (searchBox != null) {
            searchBox.visible = loaded;
            searchBox.setY(y + layout.searchY());
        }
        graphics.fill(x, y, x + width, y + panelHeight, COLOR_PANEL);
        graphics.outline(x, y, width, panelHeight, COLOR_PANEL_BORDER);
        text(graphics, "Фильтры", x + 5, y + 5, width - 10, COLOR_HEADING);
        if (!loaded) {
            text(graphics, "Загрузка…", x + 5, y + 23, width - 10, COLOR_MUTED_TEXT);
            return;
        }
        var filters = state.filters();
        int total = filters.size() + 1, rows = layout.rows();
        rowOffset = Math.clamp(rowOffset, 0, Math.max(0, total - rows));
        for (int row = 0; row < rows; row++) {
            int index = rowOffset + row;
            TerminalFilter filter = index == 0 ? null : filters.get(index - 1);
            String id = filter == null ? "" : filter.id();
            String name = filter == null ? allLabel() : filter.name();
            int rowY = y + TerminalFilterPanelLayout.LIST_Y + row * TerminalFilterPanelLayout.ROW_HEIGHT;
            boolean selected = state.selectedId().equals(id);
            boolean hovered = contains(mouseX, mouseY, x + 3, rowY, width - 6, 18);
            graphics.fill(x + 3, rowY, x + width - 3, rowY + 17, rowBackground(selected, hovered));
            if (selected) {
                graphics.outline(x + 3, rowY, width - 6, 17, 0xFF66CCD9);
            }
            graphics.item(filter == null ? new ItemStack(Items.COMPASS) : filter.iconStack(), x + 4, rowY);
            text(
                    graphics,
                    filter == null ? "Все" : name,
                    x + 22,
                    rowY + 4,
                    width - 27,
                    selected ? 0xFFFFFFFF : 0xFFBBBBCC);
            if (hovered) {
                tooltip(
                        graphics,
                        Component.literal(name + "\n")
                                .append(Component.translatable("gui.simple_resource_network.filters.display_only")),
                        mouseX,
                        mouseY);
            }
        }
        if (layout.paged()) {
            int pageY = y + layout.activeY() - 14;
            text(graphics, "<", x + 7, pageY, 12, 0xFFDDDDDD);
            text(
                    graphics,
                    (rowOffset + 1) + "–" + (rowOffset + rows) + " / " + total,
                    x + 22,
                    pageY,
                    width - 43,
                    COLOR_MUTED_TEXT);
            text(graphics, ">", x + width - 13, pageY, 10, 0xFFDDDDDD);
        }
        TerminalFilter active = state.selected();
        String name = active == null ? allLabel() : active.name();
        text(graphics, name, x + 5, y + layout.activeY(), width - 10, 0xFF66DDEE);
        if (contains(mouseX, mouseY, x + 3, y + layout.activeY() - 1, width - 6, 12)) {
            tooltip(graphics, Component.literal("Активный фильтр: " + name), mouseX, mouseY);
        }
    }

    public boolean mouseClicked(MouseButtonEvent event) {
        TerminalFilterPanelLayout layout = layout();
        if (event.button() != 0
                || !contains(
                        event.x(),
                        event.y(),
                        x,
                        y,
                        width,
                        state.revision() < 0 ? LOADING_PANEL_HEIGHT : layout.height())) {
            return false;
        }
        if (state.revision() < 0) {
            return true;
        }
        int row = (int) (event.y() - y - TerminalFilterPanelLayout.LIST_Y) / TerminalFilterPanelLayout.ROW_HEIGHT;
        if (event.y() >= y + TerminalFilterPanelLayout.LIST_Y && row >= 0 && row < layout.rows()) {
            int index = rowOffset + row;
            if (index <= state.filters().size()) {
                state.select(index == 0 ? "" : state.filters().get(index - 1).id());
                changed.run();
            }
            return true;
        }
        int pageY = y + layout.activeY() - 14;
        if (layout.paged() && event.y() >= pageY - 2 && event.y() < pageY + 11) {
            if (event.x() < x + width / 2.0) {
                rowOffset = Math.max(0, rowOffset - layout.rows());
            } else {
                rowOffset =
                        Math.min(Math.max(0, state.filters().size() + 1 - layout.rows()), rowOffset + layout.rows());
            }
            return true;
        }
        return false;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        var layout = layout();
        if (!contains(mouseX, mouseY, x, y, width, layout.height())) {
            return false;
        }
        rowOffset =
                Math.clamp(
                        rowOffset + (scrollY < 0 ? 1 : -1), 0, Math.max(0, state.filters().size() + 1 - layout.rows()));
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

    private void text(GuiGraphicsExtractor graphics, String value, int textX, int textY, int limit, int color) {
        if (font.width(value) > limit) {
            value = font.plainSubstrByWidth(value, Math.max(0, limit - font.width("…"))) + "…";
        }
        graphics.text(font, Component.literal(value), textX, textY, color, false);
    }

    private void tooltip(GuiGraphicsExtractor graphics, Component value, int mouseX, int mouseY) {
        graphics.setTooltipForNextFrame(font, font.split(value, 210), mouseX, mouseY);
    }

    private static boolean contains(double pointX, double pointY, int x, int y, int regionWidth, int regionHeight) {
        return pointX >= x && pointX < x + regionWidth && pointY >= y && pointY < y + regionHeight;
    }

    private static int rowBackground(boolean selected, boolean hovered) {
        if (selected) {
            return COLOR_SELECTED_ROW;
        }
        return hovered ? COLOR_HOVERED_ROW : COLOR_ROW;
    }
}
