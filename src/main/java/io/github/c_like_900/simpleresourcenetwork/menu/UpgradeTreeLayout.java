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
 * Classic Minecraft-achievement-style orthogonal grid tree centered around the Controller Core (0, 0). Every device hub
 * and upgrade sits on a uniform integer grid connected by horizontal/vertical conduits with smooth rounded corners and
 * zero floating clutter labels.
 */
public final class UpgradeTreeLayout {
    public static final int CELL_X = 56;
    public static final int CELL_Y = 56;
    public static final int CORE_X = 0;
    public static final int CORE_Y = 0;
    public static final int CORE_SIZE = 32;
    public static final int HUB_SIZE = 28;
    public static final int NODE_SIZE = 24;
    public static final int ICON_SIZE = 16;

    public static final float MIN_ZOOM = 0.45f;
    public static final float DEFAULT_ZOOM = 1.00f;
    public static final float MAX_ZOOM = 1.50f;
    public static final float ZOOM_STEP = 0.10f;

    public static final double INITIAL_PAN_X = -28.0;
    public static final double INITIAL_PAN_Y = 0.0;

    public static final int WORLD_MIN_X = -384;
    public static final int WORLD_MAX_X = 386;
    public static final int WORLD_MIN_Y = -264;
    public static final int WORLD_MAX_Y = 224;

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
    private static final int COLOR_PIPES = 0xFF4CD3A9;
    private static final int COLOR_PROJECTOR = 0xFF48E5FF;
    private static final int COLOR_DECONSTRUCTOR = 0xFFFF9E4A;

    /** World-space waypoint on an orthogonal conduit polyline. */
    public record Point(int x, int y) {}

    /** Intermediate device-block hub on the grid map. */
    public record HubNode(
            UpgradeDeviceHub hub,
            @Nullable UpgradeDeviceHub parentHub,
            @Nullable DevelopmentAttribute parentAttribute,
            int x,
            int y,
            int accentColor,
            List<Point> path) {}

    /** Upgrade attribute node branching orthogonally from a device hub or parent upgrade. */
    public record Node(
            DevelopmentAttribute attribute,
            UpgradeDeviceHub ownerHub,
            @Nullable UpgradeDeviceHub parentHub,
            @Nullable DevelopmentAttribute parentAttribute,
            int x,
            int y,
            int accentColor,
            Identifier icon,
            List<Point> path) {}

    private static final List<HubNode> HUB_NODES =
            List.of(
                    // Center Controller Core (0, 0)
                    new HubNode(UpgradeDeviceHub.CONTROLLER, null, null, CORE_X, CORE_Y, COLOR_ENERGY, List.of()),

                    // NORTH — Energy Cell
                    hub(
                            UpgradeDeviceHub.ENERGY_CELL,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            1,
                            -1,
                            COLOR_ENERGY,
                            pts(0, 0, 0, -0.5, 1, -0.5, 1, -1)),

                    // NORTH-WEST — Buses trunk splitting into StorageBus, ImportBus, ExportBus
                    hub(
                            UpgradeDeviceHub.BUSES,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            -1,
                            -1,
                            COLOR_BUSES,
                            pts(0, 0, 0, -0.5, -1, -0.5, -1, -1)),
                    hub(
                            UpgradeDeviceHub.STORAGE_BUS,
                            UpgradeDeviceHub.BUSES,
                            null,
                            -2,
                            -1,
                            COLOR_STORAGE_BUS,
                            pts(-1, -1, -2, -1)),
                    hub(
                            UpgradeDeviceHub.IMPORT_BUS,
                            UpgradeDeviceHub.BUSES,
                            null,
                            -1,
                            -2,
                            COLOR_IMPORT,
                            pts(-1, -1, -1, -2)),
                    hub(
                            UpgradeDeviceHub.EXPORT_BUS,
                            UpgradeDeviceHub.BUSES,
                            null,
                            -2,
                            -2,
                            COLOR_EXPORT,
                            pts(-1, -1, -1, -1.5, -2, -1.5, -2, -2)),

                    // EAST — Storage, Fluids, Gases
                    hub(
                            UpgradeDeviceHub.STORAGE_DRAWER,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            2,
                            -1,
                            COLOR_STORAGE,
                            pts(0, 0, 1.5, 0, 1.5, -1, 2, -1)),
                    hub(
                            UpgradeDeviceHub.BULK_STORAGE,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            4,
                            -1,
                            COLOR_STORAGE,
                            pts(0, 0, 1.5, 0, 1.5, -0.5, 4, -0.5, 4, -1)),
                    hub(
                            UpgradeDeviceHub.FLUID_DRAWER,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            2,
                            0,
                            COLOR_FLUIDS,
                            pts(0, 0, 2, 0)),
                    hub(
                            UpgradeDeviceHub.FLUID_VAULT,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            4,
                            0,
                            COLOR_FLUIDS,
                            pts(0, 0, 1.5, 0, 1.5, 0.5, 4, 0.5, 4, 0)),
                    hub(
                            UpgradeDeviceHub.GAS_DRAWER,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            2,
                            1,
                            COLOR_GASES,
                            pts(0, 0, 1.5, 0, 1.5, 1, 2, 1)),
                    hub(
                            UpgradeDeviceHub.GAS_VAULT,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            2,
                            2,
                            COLOR_GASES,
                            pts(0, 0, 1.5, 0, 1.5, 2, 2, 2)),

                    // SOUTH — Independent Soul, Source, XP branches + Autocraft (Crafter)
                    hub(
                            UpgradeDeviceHub.SOUL_PHYLACTERY,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            -1,
                            2,
                            COLOR_SOUL,
                            pts(0, 0, 0, 1.5, -1, 1.5, -1, 2)),
                    hub(
                            UpgradeDeviceHub.SOURCE_VESSEL,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            0,
                            2,
                            COLOR_SOURCE,
                            pts(0, 0, 0, 2)),
                    hub(
                            UpgradeDeviceHub.XP_OBELISK,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            1,
                            2,
                            COLOR_XP,
                            pts(0, 0, 0, 1.5, 1, 1.5, 1, 2)),
                    hub(
                            UpgradeDeviceHub.CRAFTER,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            -2,
                            1,
                            COLOR_CRAFTING,
                            pts(0, 0, 0, 0.5, -2, 0.5, -2, 1)),

                    // WEST — Wireless Relay (-> Dimensional), Gateway, Interface, Synthesizer, Condenser
                    hub(
                            UpgradeDeviceHub.WIRELESS_RELAY,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            -3,
                            -1,
                            COLOR_WIRELESS,
                            pts(0, 0, 0, -0.5, -3, -0.5, -3, -1)),
                    hub(
                            UpgradeDeviceHub.DIMENSIONAL_RELAY,
                            null,
                            DevelopmentAttribute.RELAY_CONNECTIONS,
                            -5,
                            -1,
                            COLOR_WIRELESS,
                            pts(-4, -1, -5, -1)),
                    hub(
                            UpgradeDeviceHub.GATEWAY,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            -3,
                            0,
                            COLOR_INTERFACES,
                            pts(0, 0, -3, 0)),
                    hub(
                            UpgradeDeviceHub.INTERFACE,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            -5,
                            0,
                            COLOR_INTERFACES,
                            pts(0, 0, 0, 0.5, -5, 0.5, -5, 0)),
                    hub(
                            UpgradeDeviceHub.SYNTHESIZER,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            -4,
                            1,
                            COLOR_SYNTHESIS,
                            pts(0, 0, 0, 0.5, -3.5, 0.5, -3.5, 1, -4, 1)),
                    hub(
                            UpgradeDeviceHub.CONDENSER,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            -4,
                            3,
                            COLOR_CONDENSATION,
                            pts(0, 0, 0, 0.5, -3.5, 0.5, -3.5, 2.5, -4, 2.5, -4, 3)),

                    // SOUTH-EAST — Autonomous Logistic Pipes (synced via cable contact)
                    hub(
                            UpgradeDeviceHub.PIPES,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            5,
                            2,
                            COLOR_PIPES,
                            pts(0, 0, 1.5, 0, 1.5, 1.5, 5, 1.5, 5, 2)),

                    // NORTH-EAST — Matter Projector (Holographic Blueprint & 3D-Tiling Builder)
                    hub(
                            UpgradeDeviceHub.MATTER_PROJECTOR,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            6,
                            -1,
                            COLOR_PROJECTOR,
                            pts(0, 0, 1.5, 0, 1.5, -0.5, 4, -0.5, 6, -0.5, 6, -1)),

                    // NORTH — Quantum Deconstructor (25%–50% Recycling & Enchantment XP)
                    hub(
                            UpgradeDeviceHub.DECONSTRUCTOR,
                            UpgradeDeviceHub.CONTROLLER,
                            null,
                            1,
                            -3,
                            COLOR_DECONSTRUCTOR,
                            pts(0, 0, 0, -0.5, 0.5, -0.5, 0.5, -3, 1, -3)));

    private static final List<Node> NODES =
            List.of(
                    // NORTH — Controller Energy & Energy Cell
                    nodeFromHub(
                            DevelopmentAttribute.ENERGY_CAPACITY,
                            UpgradeDeviceHub.CONTROLLER,
                            0,
                            -1,
                            COLOR_ENERGY,
                            pts(0, 0, 0, -1)),
                    nodeFromAttr(
                            DevelopmentAttribute.ENERGY_EFFICIENCY,
                            UpgradeDeviceHub.CONTROLLER,
                            DevelopmentAttribute.ENERGY_CAPACITY,
                            0,
                            -2,
                            COLOR_ENERGY,
                            pts(0, -1, 0, -2)),
                    nodeFromHub(
                            DevelopmentAttribute.ENERGY_CELL_CAPACITY,
                            UpgradeDeviceHub.ENERGY_CELL,
                            1,
                            -2,
                            COLOR_ENERGY,
                            pts(1, -1, 1, -2)),
                    nodeFromHub(
                            DevelopmentAttribute.ENERGY_CELL_TRANSFER,
                            UpgradeDeviceHub.ENERGY_CELL,
                            2,
                            -2,
                            COLOR_ENERGY,
                            pts(1, -1, 1, -1.5, 2, -1.5, 2, -2)),

                    // NORTH-WEST — Import & Export Buses
                    nodeFromHub(
                            DevelopmentAttribute.IMPORT_SPEED,
                            UpgradeDeviceHub.IMPORT_BUS,
                            -1,
                            -3,
                            COLOR_IMPORT,
                            pts(-1, -2, -1, -3)),
                    nodeFromHub(
                            DevelopmentAttribute.IMPORT_BATCH,
                            UpgradeDeviceHub.IMPORT_BUS,
                            0,
                            -3,
                            COLOR_IMPORT,
                            pts(-1, -2, -1, -2.5, 0, -2.5, 0, -3)),
                    nodeFromHub(
                            DevelopmentAttribute.EXPORT_SPEED,
                            UpgradeDeviceHub.EXPORT_BUS,
                            -2,
                            -3,
                            COLOR_EXPORT,
                            pts(-2, -2, -2, -3)),
                    nodeFromHub(
                            DevelopmentAttribute.EXPORT_BATCH,
                            UpgradeDeviceHub.EXPORT_BUS,
                            -3,
                            -3,
                            COLOR_EXPORT,
                            pts(-2, -2, -2, -2.5, -3, -2.5, -3, -3)),

                    // EAST — Storage Drawers & Bulk Storage
                    nodeFromHub(
                            DevelopmentAttribute.DRAWER_CAPACITY,
                            UpgradeDeviceHub.STORAGE_DRAWER,
                            3,
                            -1,
                            COLOR_STORAGE,
                            pts(2, -1, 3, -1)),
                    nodeFromHub(
                            DevelopmentAttribute.DRAWER_EFFICIENCY,
                            UpgradeDeviceHub.STORAGE_DRAWER,
                            3,
                            -2,
                            COLOR_STORAGE,
                            pts(2, -1, 2.5, -1, 2.5, -2, 3, -2)),
                    nodeFromHub(
                            DevelopmentAttribute.STORAGE_SLOTS,
                            UpgradeDeviceHub.BULK_STORAGE,
                            4,
                            -2,
                            COLOR_STORAGE,
                            pts(4, -1, 4, -2)),
                    nodeFromAttr(
                            DevelopmentAttribute.STORAGE_CELL_CAPACITY,
                            UpgradeDeviceHub.BULK_STORAGE,
                            DevelopmentAttribute.STORAGE_SLOTS,
                            5,
                            -2,
                            COLOR_STORAGE,
                            pts(4, -2, 5, -2)),

                    // EAST — Fluids
                    nodeFromHub(
                            DevelopmentAttribute.FLUID_DRAWER_CAPACITY,
                            UpgradeDeviceHub.FLUID_DRAWER,
                            3,
                            0,
                            COLOR_FLUIDS,
                            pts(2, 0, 3, 0)),
                    nodeFromHub(
                            DevelopmentAttribute.FLUID_VAULT_SLOTS,
                            UpgradeDeviceHub.FLUID_VAULT,
                            5,
                            0,
                            COLOR_FLUIDS,
                            pts(4, 0, 5, 0)),
                    nodeFromAttr(
                            DevelopmentAttribute.FLUID_VAULT_CELL_CAPACITY,
                            UpgradeDeviceHub.FLUID_VAULT,
                            DevelopmentAttribute.FLUID_VAULT_SLOTS,
                            5,
                            1,
                            COLOR_FLUIDS,
                            pts(5, 0, 5, 1)),

                    // EAST — Gases
                    nodeFromHub(
                            DevelopmentAttribute.GAS_DRAWER_CAPACITY,
                            UpgradeDeviceHub.GAS_DRAWER,
                            3,
                            1,
                            COLOR_GASES,
                            pts(2, 1, 3, 1)),
                    nodeFromHub(
                            DevelopmentAttribute.GAS_VAULT_SLOTS,
                            UpgradeDeviceHub.GAS_VAULT,
                            3,
                            2,
                            COLOR_GASES,
                            pts(2, 2, 3, 2)),
                    nodeFromAttr(
                            DevelopmentAttribute.GAS_VAULT_CELL_CAPACITY,
                            UpgradeDeviceHub.GAS_VAULT,
                            DevelopmentAttribute.GAS_VAULT_SLOTS,
                            4,
                            2,
                            COLOR_GASES,
                            pts(3, 2, 4, 2)),

                    // SOUTH — Independent Soul, Source, XP upgrades
                    nodeFromHub(
                            DevelopmentAttribute.SOUL_STORAGE_CAPACITY,
                            UpgradeDeviceHub.SOUL_PHYLACTERY,
                            -1,
                            3,
                            COLOR_SOUL,
                            pts(-1, 2, -1, 3)),
                    nodeFromHub(
                            DevelopmentAttribute.SOURCE_STORAGE_CAPACITY,
                            UpgradeDeviceHub.SOURCE_VESSEL,
                            0,
                            3,
                            COLOR_SOURCE,
                            pts(0, 2, 0, 3)),
                    nodeFromHub(
                            DevelopmentAttribute.XP_STORAGE_CAPACITY,
                            UpgradeDeviceHub.XP_OBELISK,
                            1,
                            3,
                            COLOR_XP,
                            pts(1, 2, 1, 3)),
                    nodeFromHub(
                            DevelopmentAttribute.ESSENCE_COLLECT_RADIUS,
                            UpgradeDeviceHub.XP_OBELISK,
                            2,
                            3,
                            COLOR_XP,
                            pts(1, 2, 1, 2.5, 2, 2.5, 2, 3)),

                    // SOUTH-WEST — Autocraft (Pattern Provider)
                    nodeFromHub(
                            DevelopmentAttribute.CRAFTING_SPEED,
                            UpgradeDeviceHub.CRAFTER,
                            -2,
                            2,
                            COLOR_CRAFTING,
                            pts(-2, 1, -2, 2)),
                    nodeFromAttr(
                            DevelopmentAttribute.PATTERN_CAPACITY,
                            UpgradeDeviceHub.CRAFTER,
                            DevelopmentAttribute.CRAFTING_SPEED,
                            -2,
                            3,
                            COLOR_CRAFTING,
                            pts(-2, 2, -2, 3)),
                    nodeFromHub(
                            DevelopmentAttribute.CRAFTING_BATCH,
                            UpgradeDeviceHub.CRAFTER,
                            -3,
                            1,
                            COLOR_CRAFTING,
                            pts(-2, 1, -3, 1)),
                    nodeFromAttr(
                            DevelopmentAttribute.CRAFTER_ENERGY_TRANSFER,
                            UpgradeDeviceHub.CRAFTER,
                            DevelopmentAttribute.CRAFTING_BATCH,
                            -3,
                            2,
                            COLOR_CRAFTING,
                            pts(-3, 1, -3, 2)),
                    nodeFromHub(
                            DevelopmentAttribute.STOCK_KEEPER,
                            UpgradeDeviceHub.CRAFTER,
                            -1,
                            1,
                            COLOR_CRAFTING,
                            pts(-2, 1, -1, 1)),

                    // WEST — Wireless Relay & Dimensional Transceiver
                    nodeFromHub(
                            DevelopmentAttribute.LINK_RANGE,
                            UpgradeDeviceHub.WIRELESS_RELAY,
                            -3,
                            -2,
                            COLOR_WIRELESS,
                            pts(-3, -1, -3, -2)),
                    nodeFromAttr(
                            DevelopmentAttribute.TERMINAL_RANGE,
                            UpgradeDeviceHub.WIRELESS_RELAY,
                            DevelopmentAttribute.LINK_RANGE,
                            -4,
                            -2,
                            COLOR_WIRELESS,
                            pts(-3, -2, -4, -2)),
                    nodeFromHub(
                            DevelopmentAttribute.RELAY_CONNECTIONS,
                            UpgradeDeviceHub.WIRELESS_RELAY,
                            -4,
                            -1,
                            COLOR_WIRELESS,
                            pts(-3, -1, -4, -1)),
                    nodeFromHub(
                            DevelopmentAttribute.WIRELESS_EFFICIENCY,
                            UpgradeDeviceHub.DIMENSIONAL_RELAY,
                            -6,
                            -1,
                            COLOR_WIRELESS,
                            pts(-5, -1, -6, -1)),

                    // WEST — Gateway & Interface
                    nodeFromHub(
                            DevelopmentAttribute.GATEWAY_EFFICIENCY,
                            UpgradeDeviceHub.GATEWAY,
                            -4,
                            0,
                            COLOR_INTERFACES,
                            pts(-3, 0, -4, 0)),
                    nodeFromHub(
                            DevelopmentAttribute.INTERFACE_SPEED,
                            UpgradeDeviceHub.INTERFACE,
                            -6,
                            0,
                            COLOR_INTERFACES,
                            pts(-5, 0, -6, 0)),
                    nodeFromAttr(
                            DevelopmentAttribute.INTERFACE_BATCH,
                            UpgradeDeviceHub.INTERFACE,
                            DevelopmentAttribute.INTERFACE_SPEED,
                            -6,
                            1,
                            COLOR_INTERFACES,
                            pts(-6, 0, -6, 1)),

                    // SOUTH-WEST — Matter Synthesizer & Antimatter Condenser
                    nodeFromHub(
                            DevelopmentAttribute.SYNTHESIS_SPEED,
                            UpgradeDeviceHub.SYNTHESIZER,
                            -5,
                            1,
                            COLOR_SYNTHESIS,
                            pts(-4, 1, -5, 1)),
                    nodeFromHub(
                            DevelopmentAttribute.SYNTHESIS_BATCH,
                            UpgradeDeviceHub.SYNTHESIZER,
                            -4,
                            2,
                            COLOR_SYNTHESIS,
                            pts(-4, 1, -4, 2)),
                    nodeFromHub(
                            DevelopmentAttribute.SYNTHESIS_EFFICIENCY,
                            UpgradeDeviceHub.SYNTHESIZER,
                            -5,
                            2,
                            COLOR_SYNTHESIS,
                            pts(-4, 1, -4, 1.5, -5, 1.5, -5, 2)),
                    nodeFromHub(
                            DevelopmentAttribute.CONDENSER_SPEED,
                            UpgradeDeviceHub.CONDENSER,
                            -5,
                            3,
                            COLOR_CONDENSATION,
                            pts(-4, 3, -5, 3)),
                    nodeFromHub(
                            DevelopmentAttribute.CONDENSER_YIELD,
                            UpgradeDeviceHub.CONDENSER,
                            -3,
                            3,
                            COLOR_CONDENSATION,
                            pts(-4, 3, -3, 3)),

                    // SOUTH-EAST — Logistic Pipe Performance & Smart Logistics
                    nodeFromHub(
                            DevelopmentAttribute.PIPE_SPEED,
                            UpgradeDeviceHub.PIPES,
                            6,
                            2,
                            COLOR_PIPES,
                            pts(5, 2, 6, 2)),
                    nodeFromAttr(
                            DevelopmentAttribute.PIPE_THROUGHPUT,
                            UpgradeDeviceHub.PIPES,
                            DevelopmentAttribute.PIPE_SPEED,
                            6,
                            3,
                            COLOR_PIPES,
                            pts(6, 2, 6, 3)),
                    nodeFromHub(
                            DevelopmentAttribute.PIPE_PULL_MODE,
                            UpgradeDeviceHub.PIPES,
                            5,
                            3,
                            COLOR_PIPES,
                            pts(5, 2, 5, 3)),
                    nodeFromAttr(
                            DevelopmentAttribute.PIPE_SMART_LOGISTICS,
                            UpgradeDeviceHub.PIPES,
                            DevelopmentAttribute.PIPE_PULL_MODE,
                            4,
                            3,
                            COLOR_PIPES,
                            pts(5, 3, 4, 3)),

                    // NORTH-EAST — Matter Projector Speed, Range, 3D-Tiling Scale & Smart Build
                    nodeFromHub(
                            DevelopmentAttribute.PROJECTOR_SPEED,
                            UpgradeDeviceHub.MATTER_PROJECTOR,
                            6,
                            -2,
                            COLOR_PROJECTOR,
                            pts(6, -1, 6, -2)),
                    nodeFromAttr(
                            DevelopmentAttribute.PROJECTOR_RANGE,
                            UpgradeDeviceHub.MATTER_PROJECTOR,
                            DevelopmentAttribute.PROJECTOR_SPEED,
                            6,
                            -3,
                            COLOR_PROJECTOR,
                            pts(6, -2, 6, -3)),
                    nodeFromAttr(
                            DevelopmentAttribute.PROJECTOR_TILING,
                            UpgradeDeviceHub.MATTER_PROJECTOR,
                            DevelopmentAttribute.PROJECTOR_RANGE,
                            5,
                            -3,
                            COLOR_PROJECTOR,
                            pts(6, -3, 5, -3)),
                    nodeFromAttr(
                            DevelopmentAttribute.PROJECTOR_SMART_BUILD,
                            UpgradeDeviceHub.MATTER_PROJECTOR,
                            DevelopmentAttribute.PROJECTOR_TILING,
                            4,
                            -3,
                            COLOR_PROJECTOR,
                            pts(5, -3, 4, -3)),

                    // NORTH — Quantum Deconstructor (Efficiency 25%→50%, Speed, Enchantment XP)
                    nodeFromHub(
                            DevelopmentAttribute.DECONSTRUCTOR_EFFICIENCY,
                            UpgradeDeviceHub.DECONSTRUCTOR,
                            2,
                            -3,
                            COLOR_DECONSTRUCTOR,
                            pts(1, -3, 2, -3)),
                    nodeFromAttr(
                            DevelopmentAttribute.DECONSTRUCTOR_SPEED,
                            UpgradeDeviceHub.DECONSTRUCTOR,
                            DevelopmentAttribute.DECONSTRUCTOR_EFFICIENCY,
                            3,
                            -3,
                            COLOR_DECONSTRUCTOR,
                            pts(2, -3, 3, -3)),
                    nodeFromHub(
                            DevelopmentAttribute.DECONSTRUCTOR_XP,
                            UpgradeDeviceHub.DECONSTRUCTOR,
                            1,
                            -4,
                            COLOR_DECONSTRUCTOR,
                            pts(1, -3, 1, -4)));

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

    private UpgradeTreeLayout() {}

    private static int gx(double col) {
        return (int) Math.round(col * CELL_X);
    }

    private static int gy(double row) {
        return (int) Math.round(row * CELL_Y);
    }

    private static List<Point> pts(double... coords) {
        List<Point> list = new ArrayList<>(coords.length / 2);
        for (int i = 0; i < coords.length; i += 2) {
            list.add(new Point(gx(coords[i]), gy(coords[i + 1])));
        }
        return List.copyOf(list);
    }

    private static HubNode hub(
            UpgradeDeviceHub hub,
            @Nullable UpgradeDeviceHub parentHub,
            @Nullable DevelopmentAttribute parentAttribute,
            int col,
            int row,
            int accentColor,
            List<Point> path) {
        return new HubNode(hub, parentHub, parentAttribute, gx(col), gy(row), accentColor, path);
    }

    private static Node nodeFromHub(
            DevelopmentAttribute attribute, UpgradeDeviceHub hub, int col, int row, int accentColor, List<Point> path) {
        return new Node(attribute, hub, hub, null, gx(col), gy(row), accentColor, iconOf(attribute), path);
    }

    private static Node nodeFromAttr(
            DevelopmentAttribute attribute,
            UpgradeDeviceHub ownerHub,
            DevelopmentAttribute parentAttribute,
            int col,
            int row,
            int accentColor,
            List<Point> path) {
        return new Node(
                attribute, ownerHub, null, parentAttribute, gx(col), gy(row), accentColor, iconOf(attribute), path);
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
