package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.UpgradeDeviceHub;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Unified radial upgrade tree centered at the Controller Core (0, 0). Every device branch radiates outward from the
 * core through an intermediate device-block hub node (showing live connected count) to its upgrade nodes using straight
 * arbitrary-angle radial spokes.
 */
public final class UpgradeTreeLayout {
    public static final int CORE_X = 0;
    public static final int CORE_Y = 0;
    public static final int CORE_SIZE = 32;
    public static final int HUB_SIZE = 28;
    public static final int NODE_SIZE = 24;
    public static final int ICON_SIZE = 16;

    public static final float MIN_ZOOM = 0.35f;
    public static final float DEFAULT_ZOOM = 0.90f;
    public static final float MAX_ZOOM = 1.40f;
    public static final float ZOOM_STEP = 0.10f;

    public static final int WORLD_MIN_X = -390;
    public static final int WORLD_MAX_X = 345;
    public static final int WORLD_MIN_Y = -298;
    public static final int WORLD_MAX_Y = 326;

    public static final Identifier TREE_BACKGROUND =
            Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "textures/gui/upgrade/tree_background.png");
    public static final Identifier CORE_ICON =
            Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "textures/gui/upgrade/controller_core.png");

    private static final int COLOR_ENERGY = 0xFFE8B84B;
    private static final int COLOR_STORAGE = 0xFFD98C4A;
    private static final int COLOR_FLUIDS = 0xFF47B2F0;
    private static final int COLOR_GASES = 0xFF45DFB5;
    private static final int COLOR_XP = 0xFF7BE85D;
    private static final int COLOR_SOURCE = 0xFFD46BFF;
    private static final int COLOR_SOUL = 0xFF42E3F0;
    private static final int COLOR_CRAFTING = 0xFFF29A38;
    private static final int COLOR_SYNTHESIS = 0xFFE362E8;
    private static final int COLOR_CONDENSATION = 0xFF9F66F5;
    private static final int COLOR_WIRELESS = 0xFF3AD8E6;
    private static final int COLOR_INTERFACES = 0xFF6C9BF2;
    private static final int COLOR_BUSES = 0xFF9CB4CC;
    private static final int COLOR_IMPORT = 0xFF4AD67D;
    private static final int COLOR_EXPORT = 0xFFEB6E5C;
    private static final int COLOR_STORAGE_BUS = 0xFF66D1C6;

    /** Intermediate device-block hub on the radial map. */
    public record HubNode(
            UpgradeDeviceHub hub,
            @Nullable UpgradeDeviceHub parentHub,
            @Nullable DevelopmentAttribute parentAttribute,
            int x,
            int y,
            int accentColor) {}

    /** Upgrade attribute node radiating from a device hub or another upgrade in the same device branch. */
    public record Node(
            DevelopmentAttribute attribute,
            UpgradeDeviceHub ownerHub,
            @Nullable UpgradeDeviceHub parentHub,
            @Nullable DevelopmentAttribute parentAttribute,
            int x,
            int y,
            int accentColor,
            Identifier icon) {}

    public record SectorLabel(String title, int x, int y, int accentColor) {}

    private static final List<HubNode> HUB_NODES =
            List.of(
                    // Center core (0, 0)
                    new HubNode(UpgradeDeviceHub.CONTROLLER, null, null, CORE_X, CORE_Y, COLOR_ENERGY),

                    // NORTH — Energy Cell
                    hub(UpgradeDeviceHub.ENERGY_CELL, UpgradeDeviceHub.CONTROLLER, null, -72, 102, COLOR_ENERGY),

                    // NORTH-EAST — Drawers & Bulk Storage (separate hubs)
                    hub(UpgradeDeviceHub.STORAGE_DRAWER, UpgradeDeviceHub.CONTROLLER, null, -48, 128, COLOR_STORAGE),
                    hub(UpgradeDeviceHub.BULK_STORAGE, UpgradeDeviceHub.CONTROLLER, null, -25, 134, COLOR_STORAGE),

                    // EAST-UPPER — Fluid Drawer & Fluid Vault (separate hubs)
                    hub(UpgradeDeviceHub.FLUID_DRAWER, UpgradeDeviceHub.CONTROLLER, null, -9, 154, COLOR_FLUIDS),
                    hub(UpgradeDeviceHub.FLUID_VAULT, UpgradeDeviceHub.CONTROLLER, null, 9, 154, COLOR_FLUIDS),

                    // EAST-LOWER — Gas Drawer & Gas Vault (separate hubs)
                    hub(UpgradeDeviceHub.GAS_DRAWER, UpgradeDeviceHub.CONTROLLER, null, 26, 160, COLOR_GASES),
                    hub(UpgradeDeviceHub.GAS_VAULT, UpgradeDeviceHub.CONTROLLER, null, 43, 162, COLOR_GASES),

                    // SOUTH-EAST — Three completely independent branches: XP, Source, Souls
                    hub(UpgradeDeviceHub.XP_OBELISK, UpgradeDeviceHub.CONTROLLER, null, 59, 168, COLOR_XP),
                    hub(UpgradeDeviceHub.SOURCE_VESSEL, UpgradeDeviceHub.CONTROLLER, null, 75, 162, COLOR_SOURCE),
                    hub(UpgradeDeviceHub.SOUL_PHYLACTERY, UpgradeDeviceHub.CONTROLLER, null, 91, 164, COLOR_SOUL),

                    // SOUTH-SOUTH-WEST — Pattern Provider (Autocraft)
                    hub(UpgradeDeviceHub.CRAFTER, UpgradeDeviceHub.CONTROLLER, null, 111, 132, COLOR_CRAFTING),

                    // SOUTH-WEST — Matter Synthesizer & Antimatter Condenser
                    hub(UpgradeDeviceHub.SYNTHESIZER, UpgradeDeviceHub.CONTROLLER, null, 135, 146, COLOR_SYNTHESIS),
                    hub(UpgradeDeviceHub.CONDENSER, UpgradeDeviceHub.CONTROLLER, null, 156, 152, COLOR_CONDENSATION),

                    // WEST — Wireless Relay branch ending in Dimensional Transceiver
                    hub(UpgradeDeviceHub.WIRELESS_RELAY, UpgradeDeviceHub.CONTROLLER, null, 179, 146, COLOR_WIRELESS),
                    hub(
                            UpgradeDeviceHub.DIMENSIONAL_RELAY,
                            null,
                            DevelopmentAttribute.RELAY_CONNECTIONS,
                            -173,
                            282,
                            COLOR_WIRELESS),

                    // WEST-NORTH-WEST — Interface & Network Gateway
                    hub(UpgradeDeviceHub.INTERFACE, UpgradeDeviceHub.CONTROLLER, null, -159, 156, COLOR_INTERFACES),
                    hub(UpgradeDeviceHub.GATEWAY, UpgradeDeviceHub.CONTROLLER, null, -143, 166, COLOR_INTERFACES),

                    // NORTH-WEST — Buses trunk splitting into StorageBus, ExportBus, ImportBus
                    hub(UpgradeDeviceHub.BUSES, UpgradeDeviceHub.CONTROLLER, null, -122, 114, COLOR_BUSES),
                    hub(UpgradeDeviceHub.STORAGE_BUS, UpgradeDeviceHub.BUSES, null, -136, 206, COLOR_STORAGE_BUS),
                    hub(UpgradeDeviceHub.EXPORT_BUS, UpgradeDeviceHub.BUSES, null, -124, 190, COLOR_EXPORT),
                    hub(UpgradeDeviceHub.IMPORT_BUS, UpgradeDeviceHub.BUSES, null, -109, 190, COLOR_IMPORT));

    private static final List<Node> NODES =
            List.of(
                    // NORTH — Controller core energy upgrades (always unlocked)
                    nodeFromHub(
                            DevelopmentAttribute.ENERGY_CAPACITY, UpgradeDeviceHub.CONTROLLER, -97, 90, COLOR_ENERGY),
                    nodeFromAttr(
                            DevelopmentAttribute.ENERGY_EFFICIENCY,
                            UpgradeDeviceHub.CONTROLLER,
                            DevelopmentAttribute.ENERGY_CAPACITY,
                            -96,
                            154,
                            COLOR_ENERGY),
                    // Energy Cell upgrades
                    nodeFromHub(
                            DevelopmentAttribute.ENERGY_CELL_CAPACITY,
                            UpgradeDeviceHub.ENERGY_CELL,
                            -79,
                            170,
                            COLOR_ENERGY),
                    nodeFromHub(
                            DevelopmentAttribute.ENERGY_CELL_TRANSFER,
                            UpgradeDeviceHub.ENERGY_CELL,
                            -63,
                            172,
                            COLOR_ENERGY),

                    // NORTH-EAST — Storage Drawer & Bulk Storage upgrades
                    nodeFromHub(
                            DevelopmentAttribute.DRAWER_CAPACITY,
                            UpgradeDeviceHub.STORAGE_DRAWER,
                            -51,
                            202,
                            COLOR_STORAGE),
                    nodeFromHub(
                            DevelopmentAttribute.DRAWER_EFFICIENCY,
                            UpgradeDeviceHub.STORAGE_DRAWER,
                            -38,
                            202,
                            COLOR_STORAGE),
                    nodeFromHub(
                            DevelopmentAttribute.STORAGE_SLOTS, UpgradeDeviceHub.BULK_STORAGE, -25, 204, COLOR_STORAGE),
                    nodeFromAttr(
                            DevelopmentAttribute.STORAGE_CELL_CAPACITY,
                            UpgradeDeviceHub.BULK_STORAGE,
                            DevelopmentAttribute.STORAGE_SLOTS,
                            -25,
                            266,
                            COLOR_STORAGE),

                    // EAST-UPPER — Fluids
                    nodeFromHub(
                            DevelopmentAttribute.FLUID_DRAWER_CAPACITY,
                            UpgradeDeviceHub.FLUID_DRAWER,
                            -10,
                            224,
                            COLOR_FLUIDS),
                    nodeFromHub(
                            DevelopmentAttribute.FLUID_VAULT_SLOTS, UpgradeDeviceHub.FLUID_VAULT, 8, 224, COLOR_FLUIDS),
                    nodeFromAttr(
                            DevelopmentAttribute.FLUID_VAULT_CELL_CAPACITY,
                            UpgradeDeviceHub.FLUID_VAULT,
                            DevelopmentAttribute.FLUID_VAULT_SLOTS,
                            8,
                            286,
                            COLOR_FLUIDS),

                    // EAST-LOWER — Gases
                    nodeFromHub(
                            DevelopmentAttribute.GAS_DRAWER_CAPACITY,
                            UpgradeDeviceHub.GAS_DRAWER,
                            24,
                            230,
                            COLOR_GASES),
                    nodeFromHub(DevelopmentAttribute.GAS_VAULT_SLOTS, UpgradeDeviceHub.GAS_VAULT, 41, 232, COLOR_GASES),
                    nodeFromAttr(
                            DevelopmentAttribute.GAS_VAULT_CELL_CAPACITY,
                            UpgradeDeviceHub.GAS_VAULT,
                            DevelopmentAttribute.GAS_VAULT_SLOTS,
                            40,
                            294,
                            COLOR_GASES),

                    // SOUTH-EAST — XP, Source, Souls (each independent!)
                    nodeFromHub(
                            DevelopmentAttribute.XP_STORAGE_CAPACITY, UpgradeDeviceHub.XP_OBELISK, 53, 244, COLOR_XP),
                    nodeFromHub(
                            DevelopmentAttribute.ESSENCE_COLLECT_RADIUS,
                            UpgradeDeviceHub.XP_OBELISK,
                            65,
                            244,
                            COLOR_XP),
                    nodeFromHub(
                            DevelopmentAttribute.SOURCE_STORAGE_CAPACITY,
                            UpgradeDeviceHub.SOURCE_VESSEL,
                            76,
                            236,
                            COLOR_SOURCE),
                    nodeFromHub(
                            DevelopmentAttribute.SOUL_STORAGE_CAPACITY,
                            UpgradeDeviceHub.SOUL_PHYLACTERY,
                            90,
                            236,
                            COLOR_SOUL),

                    // SOUTH-SOUTH-WEST — Autocraft (Pattern Provider)
                    nodeFromHub(
                            DevelopmentAttribute.CRAFTING_SPEED, UpgradeDeviceHub.CRAFTER, 102, 208, COLOR_CRAFTING),
                    nodeFromHub(
                            DevelopmentAttribute.CRAFTING_BATCH, UpgradeDeviceHub.CRAFTER, 116, 206, COLOR_CRAFTING),
                    nodeFromAttr(
                            DevelopmentAttribute.PATTERN_CAPACITY,
                            UpgradeDeviceHub.CRAFTER,
                            DevelopmentAttribute.CRAFTING_SPEED,
                            102,
                            268,
                            COLOR_CRAFTING),
                    nodeFromAttr(
                            DevelopmentAttribute.CRAFTER_ENERGY_TRANSFER,
                            UpgradeDeviceHub.CRAFTER,
                            DevelopmentAttribute.CRAFTING_BATCH,
                            116,
                            266,
                            COLOR_CRAFTING),

                    // SOUTH-WEST — Matter Synthesizer & Antimatter Condenser
                    nodeFromHub(
                            DevelopmentAttribute.SYNTHESIS_SPEED,
                            UpgradeDeviceHub.SYNTHESIZER,
                            128,
                            222,
                            COLOR_SYNTHESIS),
                    nodeFromHub(
                            DevelopmentAttribute.SYNTHESIS_BATCH,
                            UpgradeDeviceHub.SYNTHESIZER,
                            140,
                            218,
                            COLOR_SYNTHESIS),
                    nodeFromHub(
                            DevelopmentAttribute.SYNTHESIS_EFFICIENCY,
                            UpgradeDeviceHub.SYNTHESIZER,
                            135,
                            276,
                            COLOR_SYNTHESIS),
                    nodeFromHub(
                            DevelopmentAttribute.CONDENSER_SPEED,
                            UpgradeDeviceHub.CONDENSER,
                            152,
                            228,
                            COLOR_CONDENSATION),
                    nodeFromHub(
                            DevelopmentAttribute.CONDENSER_YIELD,
                            UpgradeDeviceHub.CONDENSER,
                            164,
                            232,
                            COLOR_CONDENSATION),

                    // WEST — Relays (regular branch -> Dimensional Transceiver at the end)
                    nodeFromHub(
                            DevelopmentAttribute.LINK_RANGE, UpgradeDeviceHub.WIRELESS_RELAY, 176, 218, COLOR_WIRELESS),
                    nodeFromHub(
                            DevelopmentAttribute.RELAY_CONNECTIONS,
                            UpgradeDeviceHub.WIRELESS_RELAY,
                            -172,
                            218,
                            COLOR_WIRELESS),
                    nodeFromAttr(
                            DevelopmentAttribute.TERMINAL_RANGE,
                            UpgradeDeviceHub.WIRELESS_RELAY,
                            DevelopmentAttribute.LINK_RANGE,
                            175,
                            282,
                            COLOR_WIRELESS),
                    nodeFromHub(
                            DevelopmentAttribute.WIRELESS_EFFICIENCY,
                            UpgradeDeviceHub.DIMENSIONAL_RELAY,
                            -173,
                            344,
                            COLOR_WIRELESS),

                    // WEST-NORTH-WEST — Interface & Gateway
                    nodeFromHub(
                            DevelopmentAttribute.INTERFACE_SPEED,
                            UpgradeDeviceHub.INTERFACE,
                            -161,
                            234,
                            COLOR_INTERFACES),
                    nodeFromAttr(
                            DevelopmentAttribute.INTERFACE_BATCH,
                            UpgradeDeviceHub.INTERFACE,
                            DevelopmentAttribute.INTERFACE_SPEED,
                            -157,
                            298,
                            COLOR_INTERFACES),
                    nodeFromHub(
                            DevelopmentAttribute.GATEWAY_EFFICIENCY,
                            UpgradeDeviceHub.GATEWAY,
                            -145,
                            240,
                            COLOR_INTERFACES),

                    // NORTH-WEST — Buses (Import & Export upgrades)
                    nodeFromHub(
                            DevelopmentAttribute.EXPORT_SPEED, UpgradeDeviceHub.EXPORT_BUS, -132, 256, COLOR_EXPORT),
                    nodeFromHub(
                            DevelopmentAttribute.EXPORT_BATCH, UpgradeDeviceHub.EXPORT_BUS, -121, 258, COLOR_EXPORT),
                    nodeFromHub(
                            DevelopmentAttribute.IMPORT_SPEED, UpgradeDeviceHub.IMPORT_BUS, -111, 254, COLOR_IMPORT),
                    nodeFromHub(
                            DevelopmentAttribute.IMPORT_BATCH, UpgradeDeviceHub.IMPORT_BUS, -101, 246, COLOR_IMPORT));

    private static final Map<UpgradeDeviceHub, HubNode> HUBS_BY_TYPE = new EnumMap<>(UpgradeDeviceHub.class);
    private static final Map<DevelopmentAttribute, Node> NODES_BY_ATTRIBUTE = new EnumMap<>(DevelopmentAttribute.class);
    private static final Map<UpgradeDeviceHub, List<DevelopmentAttribute>> CHILDREN_BY_HUB =
            new EnumMap<>(UpgradeDeviceHub.class);

    static {
        for (UpgradeDeviceHub hub : UpgradeDeviceHub.values()) {
            CHILDREN_BY_HUB.put(hub, new ArrayList<>());
        }
        for (HubNode hubNode : HUB_NODES) {
            HUBS_BY_TYPE.put(hubNode.hub(), hubNode);
        }
        for (Node n : NODES) {
            NODES_BY_ATTRIBUTE.put(n.attribute(), n);
            CHILDREN_BY_HUB.get(n.ownerHub()).add(n.attribute());
        }
        for (UpgradeDeviceHub hub : UpgradeDeviceHub.values()) {
            CHILDREN_BY_HUB.put(hub, List.copyOf(CHILDREN_BY_HUB.get(hub)));
        }
    }

    private static final List<SectorLabel> SECTOR_LABELS =
            List.of(
                    new SectorLabel("ЭНЕРГИЯ", 18, -206, COLOR_ENERGY),
                    new SectorLabel("ХРАНЕНИЕ", 208, -162, COLOR_STORAGE),
                    new SectorLabel("ЖИДКОСТИ", 274, -14, COLOR_FLUIDS),
                    new SectorLabel("ГАЗЫ", 272, 134, COLOR_GASES),
                    new SectorLabel("ОПЫТ", 150, 240, COLOR_XP),
                    new SectorLabel("ИСТОК", 58, 274, COLOR_SOURCE),
                    new SectorLabel("ДУШИ", 0, 278, COLOR_SOUL),
                    new SectorLabel("АВТОКРАФТ", -108, 304, COLOR_CRAFTING),
                    new SectorLabel("СИНТЕЗ", -216, 228, COLOR_SYNTHESIS),
                    new SectorLabel("КОНДЕНСАТОР", -262, 132, COLOR_CONDENSATION),
                    new SectorLabel("СВЯЗЬ", -338, -76, COLOR_WIRELESS),
                    new SectorLabel("ИНТЕРФЕЙСЫ", -280, -152, COLOR_INTERFACES),
                    new SectorLabel("ШИНЫ", -136, -270, COLOR_BUSES));

    private UpgradeTreeLayout() {}

    private static int polarX(double angleDeg, double radius) {
        return (int) Math.round(Math.cos(Math.toRadians(angleDeg)) * radius);
    }

    private static int polarY(double angleDeg, double radius) {
        return (int) Math.round(Math.sin(Math.toRadians(angleDeg)) * radius);
    }

    private static HubNode hub(
            UpgradeDeviceHub hub,
            @Nullable UpgradeDeviceHub parentHub,
            @Nullable DevelopmentAttribute parentAttribute,
            double angleDeg,
            double radius,
            int accentColor) {
        return new HubNode(
                hub, parentHub, parentAttribute, polarX(angleDeg, radius), polarY(angleDeg, radius), accentColor);
    }

    private static Node nodeFromHub(
            DevelopmentAttribute attribute, UpgradeDeviceHub hub, double angleDeg, double radius, int accentColor) {
        return new Node(
                attribute,
                hub,
                hub,
                null,
                polarX(angleDeg, radius),
                polarY(angleDeg, radius),
                accentColor,
                iconOf(attribute));
    }

    private static Node nodeFromAttr(
            DevelopmentAttribute attribute,
            UpgradeDeviceHub ownerHub,
            DevelopmentAttribute parentAttribute,
            double angleDeg,
            double radius,
            int accentColor) {
        return new Node(
                attribute,
                ownerHub,
                null,
                parentAttribute,
                polarX(angleDeg, radius),
                polarY(angleDeg, radius),
                accentColor,
                iconOf(attribute));
    }

    private static Identifier iconOf(DevelopmentAttribute attribute) {
        return Identifier.fromNamespaceAndPath(
                SimpleResourceNetwork.MODID, "textures/gui/upgrade/" + attribute.key() + ".png");
    }

    public static List<HubNode> hubNodes() {
        return HUB_NODES;
    }

    public static List<Node> nodes() {
        return NODES;
    }

    public static List<SectorLabel> sectorLabels() {
        return SECTOR_LABELS;
    }

    public static HubNode hubOf(UpgradeDeviceHub hub) {
        return HUBS_BY_TYPE.get(hub);
    }

    public static Node nodeOf(DevelopmentAttribute attribute) {
        return NODES_BY_ATTRIBUTE.get(attribute);
    }

    public static List<DevelopmentAttribute> attributesOfHub(UpgradeDeviceHub hub) {
        return CHILDREN_BY_HUB.getOrDefault(hub, List.of());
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

    public static @Nullable HubNode hubAtWorld(double worldX, double worldY) {
        for (HubNode h : HUB_NODES) {
            double half = (h.hub() == UpgradeDeviceHub.CONTROLLER ? CORE_SIZE : HUB_SIZE) / 2.0 + 2.0;
            if (Math.abs(worldX - h.x()) <= half && Math.abs(worldY - h.y()) <= half) {
                return h;
            }
        }
        return null;
    }

    public static boolean isCoreAtWorld(double worldX, double worldY) {
        double half = CORE_SIZE / 2.0 + 2.0;
        return Math.abs(worldX - CORE_X) <= half && Math.abs(worldY - CORE_Y) <= half;
    }
}
