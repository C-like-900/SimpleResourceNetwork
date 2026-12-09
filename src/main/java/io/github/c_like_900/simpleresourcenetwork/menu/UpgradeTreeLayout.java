package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Unified radial upgrade tree layout centered at the Controller Core (0, 0). Every upgrade branch radiates outward into
 * its own non-overlapping sector, inspired by classic single-map Minecraft achievement trees.
 */
public final class UpgradeTreeLayout {
    public static final int CORE_X = 0;
    public static final int CORE_Y = 0;
    public static final int CORE_SIZE = 32;
    public static final int NODE_SIZE = 26;
    public static final int ICON_SIZE = 16;

    public static final float MIN_ZOOM = 0.40f;
    public static final float DEFAULT_ZOOM = 1.0f;
    public static final float MAX_ZOOM = 1.35f;
    public static final float ZOOM_STEP = 0.10f;

    public static final int WORLD_MIN_X = -305;
    public static final int WORLD_MAX_X = 305;
    public static final int WORLD_MIN_Y = -238;
    public static final int WORLD_MAX_Y = 248;

    public static final Identifier TREE_BACKGROUND =
            Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "textures/gui/upgrade/tree_background.png");
    public static final Identifier CORE_ICON =
            Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "textures/gui/upgrade/controller_core.png");

    // Sector accent colors (saturated industrial palette readable on dark deepslate)
    private static final int COLOR_ENERGY = 0xFFE8B84B;
    private static final int COLOR_STORAGE = 0xFFD98C4A;
    private static final int COLOR_FLUIDS = 0xFF47B2F0;
    private static final int COLOR_GASES = 0xFF45DFB5;
    private static final int COLOR_ESSENCES = 0xFFB578F2;
    private static final int COLOR_CRAFTING = 0xFFF29A38;
    private static final int COLOR_SYNTHESIS = 0xFFE362E8;
    private static final int COLOR_CONDENSATION = 0xFF9F66F5;
    private static final int COLOR_WIRELESS = 0xFF3AD8E6;
    private static final int COLOR_INTERFACES = 0xFF6C9BF2;
    private static final int COLOR_IMPORT = 0xFF4AD67D;
    private static final int COLOR_EXPORT = 0xFFEB6E5C;

    public record Node(
            DevelopmentAttribute attribute,
            ControllerSection section,
            @Nullable DevelopmentAttribute parent,
            int x,
            int y,
            int accentColor,
            Identifier icon) {}

    public record SectorLabel(ControllerSection section, String title, int x, int y, int accentColor) {}

    private static final List<Node> NODES =
            List.of(
                    // NORTH — Энергия (4)
                    node(DevelopmentAttribute.ENERGY_CAPACITY, ControllerSection.ENERGY, null, 0, -68, COLOR_ENERGY),
                    node(
                            DevelopmentAttribute.ENERGY_EFFICIENCY,
                            ControllerSection.ENERGY,
                            DevelopmentAttribute.ENERGY_CAPACITY,
                            -44,
                            -126,
                            COLOR_ENERGY),
                    node(
                            DevelopmentAttribute.ENERGY_CELL_CAPACITY,
                            ControllerSection.ENERGY,
                            DevelopmentAttribute.ENERGY_CAPACITY,
                            28,
                            -126,
                            COLOR_ENERGY),
                    node(
                            DevelopmentAttribute.ENERGY_CELL_TRANSFER,
                            ControllerSection.ENERGY,
                            DevelopmentAttribute.ENERGY_CELL_CAPACITY,
                            28,
                            -184,
                            COLOR_ENERGY),

                    // NORTH-EAST — Ящики и Объёмное хранилище (4)
                    node(DevelopmentAttribute.DRAWER_CAPACITY, ControllerSection.DRAWERS, null, 84, -64, COLOR_STORAGE),
                    node(
                            DevelopmentAttribute.DRAWER_EFFICIENCY,
                            ControllerSection.DRAWERS,
                            DevelopmentAttribute.DRAWER_CAPACITY,
                            88,
                            -124,
                            COLOR_STORAGE),
                    node(
                            DevelopmentAttribute.STORAGE_SLOTS,
                            ControllerSection.STORAGE,
                            DevelopmentAttribute.DRAWER_CAPACITY,
                            148,
                            -68,
                            COLOR_STORAGE),
                    node(
                            DevelopmentAttribute.STORAGE_CELL_CAPACITY,
                            ControllerSection.STORAGE,
                            DevelopmentAttribute.STORAGE_SLOTS,
                            152,
                            -128,
                            COLOR_STORAGE),

                    // EAST-UPPER — Жидкости (3)
                    node(
                            DevelopmentAttribute.FLUID_DRAWER_CAPACITY,
                            ControllerSection.FLUIDS,
                            null,
                            124,
                            -4,
                            COLOR_FLUIDS),
                    node(
                            DevelopmentAttribute.FLUID_VAULT_SLOTS,
                            ControllerSection.FLUIDS,
                            DevelopmentAttribute.FLUID_DRAWER_CAPACITY,
                            186,
                            -12,
                            COLOR_FLUIDS),
                    node(
                            DevelopmentAttribute.FLUID_VAULT_CELL_CAPACITY,
                            ControllerSection.FLUIDS,
                            DevelopmentAttribute.FLUID_VAULT_SLOTS,
                            248,
                            -12,
                            COLOR_FLUIDS),

                    // EAST-LOWER — Газы (3)
                    node(DevelopmentAttribute.GAS_DRAWER_CAPACITY, ControllerSection.GASES, null, 124, 52, COLOR_GASES),
                    node(
                            DevelopmentAttribute.GAS_VAULT_SLOTS,
                            ControllerSection.GASES,
                            DevelopmentAttribute.GAS_DRAWER_CAPACITY,
                            186,
                            52,
                            COLOR_GASES),
                    node(
                            DevelopmentAttribute.GAS_VAULT_CELL_CAPACITY,
                            ControllerSection.GASES,
                            DevelopmentAttribute.GAS_VAULT_SLOTS,
                            248,
                            52,
                            COLOR_GASES),

                    // SOUTH-EAST — Эссенции (4)
                    node(
                            DevelopmentAttribute.XP_STORAGE_CAPACITY,
                            ControllerSection.ESSENCES,
                            null,
                            80,
                            102,
                            COLOR_ESSENCES),
                    node(
                            DevelopmentAttribute.ESSENCE_COLLECT_RADIUS,
                            ControllerSection.ESSENCES,
                            DevelopmentAttribute.XP_STORAGE_CAPACITY,
                            146,
                            114,
                            COLOR_ESSENCES),
                    node(
                            DevelopmentAttribute.SOURCE_STORAGE_CAPACITY,
                            ControllerSection.ESSENCES,
                            DevelopmentAttribute.XP_STORAGE_CAPACITY,
                            80,
                            166,
                            COLOR_ESSENCES),
                    node(
                            DevelopmentAttribute.SOUL_STORAGE_CAPACITY,
                            ControllerSection.ESSENCES,
                            DevelopmentAttribute.XP_STORAGE_CAPACITY,
                            146,
                            174,
                            COLOR_ESSENCES),

                    // SOUTH — Автокрафт (4)
                    node(DevelopmentAttribute.CRAFTING_SPEED, ControllerSection.CRAFTING, null, 0, 68, COLOR_CRAFTING),
                    node(
                            DevelopmentAttribute.CRAFTING_BATCH,
                            ControllerSection.CRAFTING,
                            DevelopmentAttribute.CRAFTING_SPEED,
                            -32,
                            128,
                            COLOR_CRAFTING),
                    node(
                            DevelopmentAttribute.PATTERN_CAPACITY,
                            ControllerSection.CRAFTING,
                            DevelopmentAttribute.CRAFTING_SPEED,
                            26,
                            128,
                            COLOR_CRAFTING),
                    node(
                            DevelopmentAttribute.CRAFTER_ENERGY_TRANSFER,
                            ControllerSection.CRAFTING,
                            DevelopmentAttribute.CRAFTING_SPEED,
                            0,
                            188,
                            COLOR_CRAFTING),

                    // SOUTH-SOUTH-WEST — Синтезатор (3)
                    node(
                            DevelopmentAttribute.SYNTHESIS_SPEED,
                            ControllerSection.SYNTHESIS,
                            null,
                            -94,
                            96,
                            COLOR_SYNTHESIS),
                    node(
                            DevelopmentAttribute.SYNTHESIS_BATCH,
                            ControllerSection.SYNTHESIS,
                            DevelopmentAttribute.SYNTHESIS_SPEED,
                            -94,
                            162,
                            COLOR_SYNTHESIS),
                    node(
                            DevelopmentAttribute.SYNTHESIS_EFFICIENCY,
                            ControllerSection.SYNTHESIS,
                            DevelopmentAttribute.SYNTHESIS_SPEED,
                            -158,
                            162,
                            COLOR_SYNTHESIS),

                    // SOUTH-WEST — Конденсатор (2)
                    node(
                            DevelopmentAttribute.CONDENSER_SPEED,
                            ControllerSection.CONDENSATION,
                            null,
                            -162,
                            82,
                            COLOR_CONDENSATION),
                    node(
                            DevelopmentAttribute.CONDENSER_YIELD,
                            ControllerSection.CONDENSATION,
                            DevelopmentAttribute.CONDENSER_SPEED,
                            -226,
                            98,
                            COLOR_CONDENSATION),

                    // WEST-LOWER — Связь (4)
                    node(DevelopmentAttribute.LINK_RANGE, ControllerSection.WIRELESS, null, -124, 22, COLOR_WIRELESS),
                    node(
                            DevelopmentAttribute.TERMINAL_RANGE,
                            ControllerSection.WIRELESS,
                            DevelopmentAttribute.LINK_RANGE,
                            -188,
                            22,
                            COLOR_WIRELESS),
                    node(
                            DevelopmentAttribute.RELAY_CONNECTIONS,
                            ControllerSection.WIRELESS,
                            DevelopmentAttribute.TERMINAL_RANGE,
                            -252,
                            -4,
                            COLOR_WIRELESS),
                    node(
                            DevelopmentAttribute.WIRELESS_EFFICIENCY,
                            ControllerSection.WIRELESS,
                            DevelopmentAttribute.TERMINAL_RANGE,
                            -252,
                            46,
                            COLOR_WIRELESS),

                    // WEST-UPPER — Интерфейсы и Шлюз (3)
                    node(
                            DevelopmentAttribute.INTERFACE_SPEED,
                            ControllerSection.INTERFACES,
                            null,
                            -124,
                            -36,
                            COLOR_INTERFACES),
                    node(
                            DevelopmentAttribute.INTERFACE_BATCH,
                            ControllerSection.INTERFACES,
                            DevelopmentAttribute.INTERFACE_SPEED,
                            -188,
                            -36,
                            COLOR_INTERFACES),
                    node(
                            DevelopmentAttribute.GATEWAY_EFFICIENCY,
                            ControllerSection.INTERFACES,
                            DevelopmentAttribute.INTERFACE_BATCH,
                            -252,
                            -64,
                            COLOR_INTERFACES),

                    // NORTH-WEST — Импорт (2) и Экспорт (2)
                    node(DevelopmentAttribute.IMPORT_SPEED, ControllerSection.IMPORT, null, -104, -100, COLOR_IMPORT),
                    node(
                            DevelopmentAttribute.IMPORT_BATCH,
                            ControllerSection.IMPORT,
                            DevelopmentAttribute.IMPORT_SPEED,
                            -104,
                            -162,
                            COLOR_IMPORT),
                    node(DevelopmentAttribute.EXPORT_SPEED, ControllerSection.EXPORT, null, -168, -100, COLOR_EXPORT),
                    node(
                            DevelopmentAttribute.EXPORT_BATCH,
                            ControllerSection.EXPORT,
                            DevelopmentAttribute.EXPORT_SPEED,
                            -168,
                            -162,
                            COLOR_EXPORT));

    private static final Map<DevelopmentAttribute, Node> BY_ATTRIBUTE = new EnumMap<>(DevelopmentAttribute.class);

    static {
        for (Node n : NODES) {
            BY_ATTRIBUTE.put(n.attribute(), n);
        }
    }

    private static final List<SectorLabel> SECTOR_LABELS =
            List.of(
                    new SectorLabel(ControllerSection.ENERGY, "ЭНЕРГИЯ", 0, -214, COLOR_ENERGY),
                    new SectorLabel(ControllerSection.STORAGE, "ХРАНЕНИЕ", 122, -160, COLOR_STORAGE),
                    new SectorLabel(ControllerSection.FLUIDS, "ЖИДКОСТИ", 218, -38, COLOR_FLUIDS),
                    new SectorLabel(ControllerSection.GASES, "ГАЗЫ", 218, 86, COLOR_GASES),
                    new SectorLabel(ControllerSection.ESSENCES, "ЭССЕНЦИИ", 118, 210, COLOR_ESSENCES),
                    new SectorLabel(ControllerSection.CRAFTING, "АВТОКРАФТ", 0, 224, COLOR_CRAFTING),
                    new SectorLabel(ControllerSection.SYNTHESIS, "СИНТЕЗАТОР", -126, 202, COLOR_SYNTHESIS),
                    new SectorLabel(ControllerSection.CONDENSATION, "КОНДЕНСАТОР", -226, 134, COLOR_CONDENSATION),
                    new SectorLabel(ControllerSection.WIRELESS, "СВЯЗЬ", -252, 76, COLOR_WIRELESS),
                    new SectorLabel(ControllerSection.INTERFACES, "ИНТЕРФЕЙСЫ", -246, -98, COLOR_INTERFACES),
                    new SectorLabel(ControllerSection.IMPORT, "ИМПОРТ", -104, -196, COLOR_IMPORT),
                    new SectorLabel(ControllerSection.EXPORT, "ЭКСПОРТ", -168, -196, COLOR_EXPORT));

    private UpgradeTreeLayout() {}

    private static Node node(
            DevelopmentAttribute attribute,
            ControllerSection section,
            @Nullable DevelopmentAttribute parent,
            int x,
            int y,
            int accentColor) {
        Identifier icon =
                Identifier.fromNamespaceAndPath(
                        SimpleResourceNetwork.MODID, "textures/gui/upgrade/" + attribute.key() + ".png");
        return new Node(attribute, section, parent, x, y, accentColor, icon);
    }

    public static List<Node> nodes() {
        return NODES;
    }

    public static List<SectorLabel> sectorLabels() {
        return SECTOR_LABELS;
    }

    public static Node nodeOf(DevelopmentAttribute attribute) {
        return BY_ATTRIBUTE.get(attribute);
    }

    public static double clampPanX(double panX) {
        return Math.clamp(panX, WORLD_MIN_X, WORLD_MAX_X);
    }

    public static double clampPanY(double panY) {
        return Math.clamp(panY, WORLD_MIN_Y, WORLD_MAX_Y);
    }

    public static float clampZoom(float zoom) {
        return Math.clamp(zoom, MIN_ZOOM, MAX_ZOOM);
    }

    public static double worldToScreenX(double worldX, double panX, float zoom, int viewX, int viewWidth) {
        return viewX + viewWidth / 2.0 + (worldX - panX) * zoom;
    }

    public static double worldToScreenY(double worldY, double panY, float zoom, int viewY, int viewHeight) {
        return viewY + viewHeight / 2.0 + (worldY - panY) * zoom;
    }

    public static double screenToWorldX(double screenX, double panX, float zoom, int viewX, int viewWidth) {
        return panX + (screenX - (viewX + viewWidth / 2.0)) / zoom;
    }

    public static double screenToWorldY(double screenY, double panY, float zoom, int viewY, int viewHeight) {
        return panY + (screenY - (viewY + viewHeight / 2.0)) / zoom;
    }

    public static @Nullable Node nodeAtWorld(double worldX, double worldY) {
        double half = NODE_SIZE / 2.0 + 2.0;
        for (Node n : NODES) {
            if (Math.abs(worldX - n.x()) <= half && Math.abs(worldY - n.y()) <= half) {
                return n;
            }
        }
        return null;
    }

    public static boolean isCoreAtWorld(double worldX, double worldY) {
        double half = CORE_SIZE / 2.0 + 2.0;
        return Math.abs(worldX - CORE_X) <= half && Math.abs(worldY - CORE_Y) <= half;
    }
}
