package io.github.c_like_900.simpleresourcenetwork.filter;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class TerminalFilterState {
    private List<TerminalFilter> filters = List.of();
    private String controllerKey = "";
    private int revision = -1;
    private String selectedId = "";
    private String message = "";
    private long snapshotSerial;

    public List<TerminalFilter> filters() {
        return filters;
    }

    public int revision() {
        return revision;
    }

    public String controllerKey() {
        return controllerKey;
    }

    public String message() {
        return message;
    }

    public long snapshotSerial() {
        return snapshotSerial;
    }

    public String selectedId() {
        return selectedId;
    }

    public void select(String id) {
        selectedId = id == null ? "" : id;
    }

    public TerminalFilter selected() {
        TerminalFilter selected = filters.stream().filter(f -> f.id().equals(selectedId)).findFirst().orElse(null);
        if (selected == null) {
            selectedId = "";
        }
        return selected;
    }

    public boolean matches(ItemStack stack) {
        return matches(stack, null);
    }

    public boolean matches(ItemStack stack, @Nullable Level level) {
        TerminalFilter selected = selected();
        return selected == null || selected.matches(stack, level);
    }

    public void update(String key, int revision, List<TerminalFilter> filters, String message) {
        if (!controllerKey.equals(key)) {
            selectedId = "";
        }
        this.controllerKey = key;
        this.revision = revision;
        this.filters = TerminalFilter.ordered(filters);
        this.message = message;
        snapshotSerial++;
        selected();
    }
}
