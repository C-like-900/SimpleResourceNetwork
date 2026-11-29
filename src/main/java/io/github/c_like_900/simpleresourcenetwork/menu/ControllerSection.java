package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;

import java.util.List;

/** Sidebar categories are presentation only; legacy branch identifiers and saved levels stay stable. */
public enum ControllerSection {
    ENERGY("Энергия", DevelopmentAttribute.ENERGY_CAPACITY, DevelopmentAttribute.ENERGY_EFFICIENCY),
    DRAWERS("Ящики", DevelopmentAttribute.DRAWER_CAPACITY, DevelopmentAttribute.DRAWER_EFFICIENCY),
    STORAGE("Хранилище", DevelopmentAttribute.STORAGE_SLOTS, DevelopmentAttribute.STORAGE_CELL_CAPACITY),
    IMPORT("Импорт", DevelopmentAttribute.IMPORT_SPEED, DevelopmentAttribute.IMPORT_BATCH),
    EXPORT("Экспорт", DevelopmentAttribute.EXPORT_SPEED, DevelopmentAttribute.EXPORT_BATCH),
    CRAFTING(
            "Автокрафт",
            DevelopmentAttribute.CRAFTING_SPEED,
            DevelopmentAttribute.CRAFTING_BATCH,
            DevelopmentAttribute.PATTERN_CAPACITY),
    INTERFACES(
            "Интерфейсы",
            DevelopmentAttribute.INTERFACE_SPEED,
            DevelopmentAttribute.INTERFACE_BATCH,
            DevelopmentAttribute.GATEWAY_EFFICIENCY),
    WIRELESS(
            "Связь",
            DevelopmentAttribute.LINK_RANGE,
            DevelopmentAttribute.TERMINAL_RANGE,
            DevelopmentAttribute.WIRELESS_EFFICIENCY,
            DevelopmentAttribute.RELAY_CONNECTIONS),
    SYNTHESIS(
            "Синтезатор",
            DevelopmentAttribute.SYNTHESIS_SPEED,
            DevelopmentAttribute.SYNTHESIS_BATCH,
            DevelopmentAttribute.SYNTHESIS_EFFICIENCY),
    CONDENSATION("Конденсатор", DevelopmentAttribute.CONDENSER_SPEED, DevelopmentAttribute.CONDENSER_YIELD);

    private final String label;
    private final List<DevelopmentAttribute> attributes;

    ControllerSection(String label, DevelopmentAttribute... attributes) {
        this.label = label;
        this.attributes = List.of(attributes);
    }

    public String label() {
        return label;
    }

    public List<DevelopmentAttribute> attributes() {
        return attributes;
    }
}
