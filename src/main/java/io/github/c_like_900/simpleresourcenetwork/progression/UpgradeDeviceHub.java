package io.github.c_like_900.simpleresourcenetwork.progression;

import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterFeature;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.DeconstructorFeature;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellFeature;
import io.github.c_like_900.simpleresourcenetwork.essence.EssenceFeature;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskFeature;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFeature;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFeature;
import io.github.c_like_900.simpleresourcenetwork.gateway.GatewayFeature;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorFeature;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeFeature;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicFeature;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;

import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Intermediate device-type hubs in the Controller radial upgrade tree. Upgrades belonging to a device branch require at
 * least one matching block connected to the active network (except Controller core upgrades and Creative mode).
 */
public enum UpgradeDeviceHub {
    CONTROLLER("controller", "Контроллер сети", "Центральное ядро сети. Управляет энергией и развитием всех систем."),
    ENERGY_CELL("energy_cell", "Энергоячейка", "Хранит запас энергии FE в сети и масштабируется улучшениями."),
    STORAGE_DRAWER("storage_drawer", "Ресурсный ящик", "Вместительный ящик для одного вида предметов с 2D-дисплеем."),
    BULK_STORAGE("bulk_storage", "Объёмное хранилище", "Многоячеечное хранилище предметов в сети."),
    FLUID_DRAWER("fluid_drawer", "Резервуар жидкости", "Хранилище одного типа жидкости с отображением запаса."),
    FLUID_VAULT("fluid_vault", "Гидрохранилище", "Многоячеечное хранилище разных жидкостей."),
    GAS_DRAWER("gas_drawer", "Газобаллон", "Хранилище одного вида газа/химиката (Mekanism)."),
    GAS_VAULT("gas_vault", "Газохранилище", "Многоячеечное хранилище разных газов (Mekanism)."),
    XP_OBELISK("xp_obelisk", "Обелиск опыта", "Хранит очки опыта и притягивает сферы опыта вокруг себя."),
    SOURCE_VESSEL("source_vessel", "Сосуд истока", "Хранит магический исток (Ars Nouveau) в сети."),
    SOUL_PHYLACTERY("soul_phylactery", "Филактерия душ", "Хранит души (Industrial Foregoing) в сети."),
    CRAFTER("crafter", "Поставщик шаблонов", "Выполняет автокрафт и обработку по шаблонам и может питать механизмы."),
    SYNTHESIZER("synthesizer", "Синтезатор материи", "Синтезирует предметы из энергии сети и антиматерии."),
    CONDENSER("condenser", "Конденсатор антиматерии", "Перерабатывает избыточные предметы в антиматерию."),
    WIRELESS_RELAY("wireless_relay", "Беспроводной ретранслятор", "Соединяет удалённые части сети без кабелей."),
    DIMENSIONAL_RELAY(
            "dimensional_relay",
            "Межпространственный ретранслятор",
            "Обеспечивает связь на неограниченной дистанции и между измерениями."),
    INTERFACE("interface", "Сетевой интерфейс", "Поддерживает заданный запас предметов и принимает ввод в сеть."),
    GATEWAY("gateway", "Сетевой шлюз", "Соединяет разные ресурсные сети для обмена предметами."),
    BUSES("buses", "Шины сети", "Общая магистраль шин импорта, экспорта и хранения."),
    IMPORT_BUS("import_bus", "Шина импорта", "Забирает предметы из подключённых контейнеров и машин в сеть."),
    EXPORT_BUS("export_bus", "Шина экспорта", "Подаёт выбранные предметы из сети в контейнеры и машины."),
    STORAGE_BUS("storage_bus", "Шина хранения", "Подключает внешние сундуки, баки, ящики и хранилища к сети."),
    PIPES(
            "pipes",
            "Логистические трубы",
            "Автономные трубы всех 7 типов ресурсов; касание к сетевому кабелю передаёт им усиления контроллера."),
    MATTER_PROJECTOR(
            "matter_projector",
            "Проектор материи",
            "Материализует голографические чертежи и 3D-шаблоны напрямую из хранилища и энергии сети."),
    DECONSTRUCTOR(
            "deconstructor",
            "Квантовый деконструктор",
            "Разбирает предметы на 25%–50% исходных материалов прямо в сеть и извлекает XP с чар в Обелиск опыта.");

    public static final int COUNT = values().length;

    private final String key;
    private final String label;
    private final String description;

    UpgradeDeviceHub(String key, String label, String description) {
        this.key = key;
        this.label = label;
        this.description = description;
    }

    public String key() {
        return key;
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }

    /** Primary device hub owning the given upgrade attribute in the radial tree. */
    public static UpgradeDeviceHub primaryHubFor(DevelopmentAttribute attribute) {
        return switch (attribute) {
            case ENERGY_CAPACITY, ENERGY_EFFICIENCY -> CONTROLLER;
            case ENERGY_CELL_CAPACITY, ENERGY_CELL_TRANSFER -> ENERGY_CELL;
            case DRAWER_CAPACITY, DRAWER_EFFICIENCY -> STORAGE_DRAWER;
            case STORAGE_SLOTS, STORAGE_CELL_CAPACITY -> BULK_STORAGE;
            case FLUID_DRAWER_CAPACITY -> FLUID_DRAWER;
            case FLUID_VAULT_SLOTS, FLUID_VAULT_CELL_CAPACITY -> FLUID_VAULT;
            case GAS_DRAWER_CAPACITY -> GAS_DRAWER;
            case GAS_VAULT_SLOTS, GAS_VAULT_CELL_CAPACITY -> GAS_VAULT;
            case XP_STORAGE_CAPACITY, ESSENCE_COLLECT_RADIUS -> XP_OBELISK;
            case SOURCE_STORAGE_CAPACITY -> SOURCE_VESSEL;
            case SOUL_STORAGE_CAPACITY -> SOUL_PHYLACTERY;
            case CRAFTING_SPEED, CRAFTING_BATCH, PATTERN_CAPACITY, CRAFTER_ENERGY_TRANSFER, STOCK_KEEPER -> CRAFTER;
            case SYNTHESIS_SPEED, SYNTHESIS_BATCH, SYNTHESIS_EFFICIENCY -> SYNTHESIZER;
            case CONDENSER_SPEED, CONDENSER_YIELD -> CONDENSER;
            case LINK_RANGE, RELAY_CONNECTIONS, TERMINAL_RANGE -> WIRELESS_RELAY;
            case WIRELESS_EFFICIENCY -> DIMENSIONAL_RELAY;
            case INTERFACE_SPEED, INTERFACE_BATCH -> INTERFACE;
            case GATEWAY_EFFICIENCY -> GATEWAY;
            case IMPORT_SPEED, IMPORT_BATCH -> IMPORT_BUS;
            case EXPORT_SPEED, EXPORT_BATCH -> EXPORT_BUS;
            case PIPE_SPEED, PIPE_THROUGHPUT, PIPE_PULL_MODE, PIPE_SMART_LOGISTICS -> PIPES;
            case PROJECTOR_SPEED, PROJECTOR_RANGE, PROJECTOR_TILING, PROJECTOR_SMART_BUILD -> MATTER_PROJECTOR;
            case DECONSTRUCTOR_EFFICIENCY, DECONSTRUCTOR_SPEED, DECONSTRUCTOR_XP -> DECONSTRUCTOR;
        };
    }

    /**
     * Checks whether the required block(s) for purchasing this upgrade are connected to the network. Shared upgrades
     * like storage energy reduction or relay links accept either compatible block in that family.
     */
    public static boolean isAttributeUnlocked(DevelopmentAttribute attribute, List<Integer> hubCounts) {
        if (hubCounts == null || hubCounts.size() != COUNT) {
            return false;
        }
        return switch (attribute) {
            case ENERGY_CAPACITY, ENERGY_EFFICIENCY -> true;
            case DRAWER_EFFICIENCY ->
                    hubCounts.get(STORAGE_DRAWER.ordinal()) > 0 || hubCounts.get(BULK_STORAGE.ordinal()) > 0;
            case LINK_RANGE, RELAY_CONNECTIONS, TERMINAL_RANGE ->
                    hubCounts.get(WIRELESS_RELAY.ordinal()) > 0 || hubCounts.get(DIMENSIONAL_RELAY.ordinal()) > 0;
            default -> hubCounts.get(primaryHubFor(attribute).ordinal()) > 0;
        };
    }

    /** Human-readable block requirement shown when an attribute is still locked in Survival. */
    public static String requirementHint(DevelopmentAttribute attribute) {
        return switch (attribute) {
            case DRAWER_EFFICIENCY -> "Ресурсный ящик или Объёмное хранилище";
            case LINK_RANGE, RELAY_CONNECTIONS, TERMINAL_RANGE -> "Беспроводной или Межпространственный ретранслятор";
            default -> primaryHubFor(attribute).label();
        };
    }

    /** Real in-game block icon rendered inside the device hub node on the client. */
    public ItemStack iconStack() {
        return switch (this) {
            case CONTROLLER -> new ItemStack(ModItems.CONTROLLER.get());
            case ENERGY_CELL -> new ItemStack(EnergyCellFeature.ITEM.get());
            case STORAGE_DRAWER -> new ItemStack(ModItems.STORAGE_DRAWER.get());
            case BULK_STORAGE -> new ItemStack(BulkStorageFeature.ITEM.get());
            case FLUID_DRAWER -> new ItemStack(FluidFeature.DRAWER_ITEM.get());
            case FLUID_VAULT -> new ItemStack(FluidFeature.VAULT_ITEM.get());
            case GAS_DRAWER -> new ItemStack(GasFeature.DRAWER_ITEM.get());
            case GAS_VAULT -> new ItemStack(GasFeature.VAULT_ITEM.get());
            case XP_OBELISK -> new ItemStack(XpObeliskFeature.ITEM.get());
            case SOURCE_VESSEL -> new ItemStack(EssenceFeature.SOURCE_ITEM.get());
            case SOUL_PHYLACTERY -> new ItemStack(EssenceFeature.SOUL_ITEM.get());
            case CRAFTER -> new ItemStack(ModItems.CRAFTER.get());
            case SYNTHESIZER -> new ItemStack(GeneratorFeature.ITEM.get());
            case CONDENSER -> new ItemStack(AntimatterFeature.ITEM.get());
            case WIRELESS_RELAY -> new ItemStack(ModItems.WIRELESS_TRANSCEIVER.get());
            case DIMENSIONAL_RELAY -> new ItemStack(ModItems.DIMENSIONAL_TRANSCEIVER.get());
            case INTERFACE -> new ItemStack(ModItems.INTERFACE.get());
            case GATEWAY -> new ItemStack(GatewayFeature.ITEM.get());
            case BUSES -> new ItemStack(ModItems.CABLE.get());
            case IMPORT_BUS -> new ItemStack(ModItems.IMPORT_BUS.get());
            case EXPORT_BUS -> new ItemStack(ModItems.EXPORT_BUS.get());
            case STORAGE_BUS -> new ItemStack(ModItems.STORAGE_BUS.get());
            case PIPES -> new ItemStack(PipeFeature.UNIVERSAL_ITEM.get());
            case MATTER_PROJECTOR -> new ItemStack(SchematicFeature.PROJECTOR_ITEM.get());
            case DECONSTRUCTOR -> new ItemStack(DeconstructorFeature.ITEM.get());
        };
    }
}
