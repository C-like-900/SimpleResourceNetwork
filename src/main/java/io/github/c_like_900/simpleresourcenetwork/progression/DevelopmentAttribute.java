package io.github.c_like_900.simpleresourcenetwork.progression;

/** Stable attribute identifiers; branches are presentation groups, never shared levels. */
public enum DevelopmentAttribute {
    ENERGY_CAPACITY(
            "energy_capacity",
            "Ёмкость буфера",
            "Максимальный запас энергии контроллера",
            DevelopmentBranch.ENERGY,
            "energyCapacity"),
    ENERGY_EFFICIENCY(
            "energy_efficiency",
            "Энергоэффективность",
            "Снижает общее энергопотребление (FE/т) всей сети",
            DevelopmentBranch.ENERGY,
            "energyDiscount"),
    DRAWER_CAPACITY(
            "drawer_capacity",
            "Ёмкость ящиков",
            "Вместимость каждого ресурсного ящика",
            DevelopmentBranch.DRAWERS,
            "drawerCapacity"),
    DRAWER_EFFICIENCY(
            "drawer_efficiency",
            "Энергосбережение хранилищ",
            "Снижает потребление энергии (FE/т) ресурсными ящиками и объёмными хранилищами в сети",
            DevelopmentBranch.DRAWERS,
            "drawerDiscount"),
    IMPORT_SPEED(
            "import_speed",
            "Скорость импорта",
            "Интервал между операциями импорта",
            DevelopmentBranch.IMPORT,
            "transferInterval"),
    IMPORT_BATCH(
            "import_batch",
            "Партия импорта",
            "Предметов за одну операцию импорта",
            DevelopmentBranch.IMPORT,
            "transferBatch"),
    EXPORT_SPEED(
            "export_speed",
            "Скорость экспорта",
            "Интервал между операциями экспорта",
            DevelopmentBranch.EXPORT,
            "transferInterval"),
    EXPORT_BATCH(
            "export_batch",
            "Партия экспорта",
            "Предметов за одну операцию экспорта",
            DevelopmentBranch.EXPORT,
            "transferBatch"),
    CRAFTING_SPEED(
            "crafting_speed",
            "Скорость крафта",
            "Интервал работы автокрафтера",
            DevelopmentBranch.CRAFTING,
            "craftingInterval"),
    CRAFTING_BATCH(
            "crafting_batch",
            "Партия крафта",
            "Размер партии автокрафтера",
            DevelopmentBranch.CRAFTING,
            "craftingBatch"),
    PATTERN_CAPACITY(
            "pattern_capacity",
            "Локальные шаблоны",
            "Число локальных слотов поставщика. Внешние ссылки из хранилища не занимают эти слоты.",
            DevelopmentBranch.CRAFTING,
            "patternCapacity"),
    INTERFACE_SPEED(
            "interface_speed",
            "Скорость интерфейса",
            "Интервал обновления интерфейса",
            DevelopmentBranch.INTERFACES,
            "interfaceInterval"),
    INTERFACE_BATCH(
            "interface_batch",
            "Партия интерфейса",
            "Предметов на слот за обновление интерфейса",
            DevelopmentBranch.INTERFACES,
            "interfaceBatch"),
    LINK_RANGE(
            "link_range",
            "Дальность связи",
            "Дальность беспроводной линии",
            DevelopmentBranch.WIRELESS,
            "wirelessRange"),
    TERMINAL_RANGE(
            "terminal_range",
            "Дальность терминала",
            "Радиус действия беспроводного контроллера",
            DevelopmentBranch.WIRELESS,
            "terminalRange"),
    WIRELESS_EFFICIENCY(
            "wireless_efficiency",
            "Энергосбережение связи",
            "Снижает потребление энергии (FE/т) беспроводных и межпространственных линий связи",
            DevelopmentBranch.WIRELESS,
            "wirelessDiscount"),
    STORAGE_SLOTS(
            "storage_slots",
            "Ячейки хранилища",
            "Число доступных ячеек объёмного хранилища",
            DevelopmentBranch.DRAWERS,
            "storageSlots"),
    STORAGE_CELL_CAPACITY(
            "storage_cell_capacity",
            "Ёмкость ячейки",
            "Предметов в каждой ячейке объёмного хранилища",
            DevelopmentBranch.DRAWERS,
            "storageCellCapacity"),
    RELAY_CONNECTIONS(
            "relay_connections",
            "Связи ретранслятора",
            "Число соединений каждого ретранслятора сети",
            DevelopmentBranch.WIRELESS,
            "relayConnections"),
    SYNTHESIS_SPEED(
            "synthesis_speed",
            "Скорость синтеза",
            "Длительность цикла относительно настройки сервера",
            DevelopmentBranch.SYNTHESIS,
            "synthesisIntervalPercent"),
    SYNTHESIS_BATCH(
            "synthesis_batch",
            "Партия синтеза",
            "Предметов за цикл при наличии энергии и места",
            DevelopmentBranch.SYNTHESIS,
            "synthesisBatch"),
    SYNTHESIS_EFFICIENCY(
            "synthesis_efficiency",
            "Энергосбережение синтеза",
            "Снижает затраты энергии (FE) на синтез каждого предмета",
            DevelopmentBranch.SYNTHESIS,
            "synthesisDiscount"),
    CONDENSER_SPEED(
            "condenser_speed",
            "Скорость переработки",
            "Множитель количества сырья за такт",
            DevelopmentBranch.CONDENSATION,
            "condenserSpeed"),
    CONDENSER_YIELD(
            "condenser_yield",
            "Вклад сырья",
            "Единиц вклада за один переработанный предмет",
            DevelopmentBranch.CONDENSATION,
            "condenserYield"),
    GATEWAY_EFFICIENCY(
            "gateway_efficiency",
            "Энергосбережение шлюза",
            "Снижает потребление энергии (FE/т) сетевыми шлюзами",
            DevelopmentBranch.INTERFACES,
            "gatewayDiscount"),
    ENERGY_CELL_CAPACITY(
            "energy_cell_capacity",
            "Ёмкость энергоячеек",
            "Вместимость каждой энергоячейки сети",
            DevelopmentBranch.ENERGY,
            "energyCellCapacity"),
    ENERGY_CELL_TRANSFER(
            "energy_cell_transfer",
            "Мощность энергоячеек",
            "Максимальный ввод энергии за такт",
            DevelopmentBranch.ENERGY,
            "energyCellTransfer"),
    FLUID_DRAWER_CAPACITY(
            "fluid_drawer_capacity",
            "Ёмкость резервуаров",
            "Вместимость каждого резервуара жидкости",
            DevelopmentBranch.FLUIDS,
            "fluidDrawerBuckets"),
    FLUID_VAULT_SLOTS(
            "fluid_vault_slots",
            "Ячейки гидрохранилища",
            "Число доступных ячеек гидрохранилища",
            DevelopmentBranch.FLUIDS,
            "fluidVaultSlots"),
    FLUID_VAULT_CELL_CAPACITY(
            "fluid_vault_cell_capacity",
            "Ёмкость ячейки жидкости",
            "Вместимость каждой ячейки гидрохранилища",
            DevelopmentBranch.FLUIDS,
            "fluidVaultCellBuckets"),
    XP_STORAGE_CAPACITY(
            "xp_storage_capacity",
            "Ёмкость обелисков опыта",
            "Максимальный запас очков опыта в обелиске",
            DevelopmentBranch.ESSENCES,
            "xpStorageCapacity"),
    SOURCE_STORAGE_CAPACITY(
            "source_storage_capacity",
            "Ёмкость сосудов истока",
            "Максимальный запас истока в каждом сосуде",
            DevelopmentBranch.ESSENCES,
            "sourceStorageCapacity"),
    SOUL_STORAGE_CAPACITY(
            "soul_storage_capacity",
            "Ёмкость филактерий",
            "Максимальный запас душ в каждой филактерии",
            DevelopmentBranch.ESSENCES,
            "soulStorageCapacity"),
    ESSENCE_COLLECT_RADIUS(
            "essence_collect_radius",
            "Магнит опыта",
            "Зона притягивания сфер опыта обелиском (3×3 → 5×5 → 7×7)",
            DevelopmentBranch.ESSENCES,
            "essenceCollectRadius"),
    GAS_DRAWER_CAPACITY(
            "gas_drawer_capacity",
            "Ёмкость газобаллонов",
            "Вместимость каждого газобаллона сети",
            DevelopmentBranch.GASES,
            "gasDrawerBuckets"),
    GAS_VAULT_SLOTS(
            "gas_vault_slots",
            "Ячейки газохранилища",
            "Число доступных ячеек газохранилища",
            DevelopmentBranch.GASES,
            "gasVaultSlots"),
    GAS_VAULT_CELL_CAPACITY(
            "gas_vault_cell_capacity",
            "Ёмкость ячейки газа",
            "Вместимость каждой ячейки газохранилища",
            DevelopmentBranch.GASES,
            "gasVaultCellBuckets"),
    CRAFTER_ENERGY_TRANSFER(
            "crafter_energy_transfer",
            "Питание механизмов",
            "Передача энергии поставщиками шаблонов подключённым механизмам",
            DevelopmentBranch.CRAFTING,
            "crafterEnergyTransfer"),
    PIPE_SPEED(
            "pipe_speed",
            "Скорость труб",
            "Сокращает интервал передачи у логистических труб (до 1 тика)",
            DevelopmentBranch.PIPES,
            "pipeInterval"),
    PIPE_THROUGHPUT(
            "pipe_throughput",
            "Объём труб",
            "Увеличивает размер партии логистических труб (до стака, 16 B, 524k FE)",
            DevelopmentBranch.PIPES,
            "pipeThroughput"),
    PIPE_PULL_MODE(
            "pipe_pull_mode",
            "Режим втягивания",
            "Открывает на торцах труб режим Втягивания — забор ресурсов со всех контейнеров ветки",
            DevelopmentBranch.PIPES,
            "pipePullMode"),
    PIPE_SMART_LOGISTICS(
            "pipe_smart_logistics",
            "Умная логистика",
            "Открывает приоритеты (-10..+10) и привязку сетевых фильтров на торцах труб",
            DevelopmentBranch.PIPES,
            "pipeSmartLogistics"),
    STOCK_KEEPER(
            "stock_keeper",
            "Автозапас",
            "Открывает в терминале страницу автозапаса (Мин / Макс) для автоматического поддержания ресурсов в сети",
            DevelopmentBranch.CRAFTING,
            "stockKeeper"),
    PROJECTOR_SPEED(
            "projector_speed",
            "Скорость проекции",
            "Ускоряет материализацию блоков Проектором материи",
            DevelopmentBranch.PROJECTOR,
            "projectorSpeed"),
    PROJECTOR_RANGE(
            "projector_range",
            "Дальность проекции",
            "Увеличивает максимальный радиус постройки от Проектора материи",
            DevelopmentBranch.PROJECTOR,
            "projectorRange"),
    PROJECTOR_TILING(
            "projector_tiling",
            "Масштаб шаблонирования",
            "Открывает 3D-шаблонирование чертежей и увеличивает допустимый итоговый размер и объём схемы",
            DevelopmentBranch.PROJECTOR,
            "projectorTiling"),
    PROJECTOR_SMART_BUILD(
            "projector_smart_build",
            "Демонтаж и автодозаказ",
            "Открывает разбор мешающих блоков прямо в сеть и заказ недостающих материалов в автокрафте",
            DevelopmentBranch.PROJECTOR,
            "projectorSmartBuild"),
    DECONSTRUCTOR_EFFICIENCY(
            "deconstructor_efficiency",
            "КПД деконструкции",
            "Повышает возврат материалов при разборе предметов (от 25% до 50%, с учётом прочности)",
            DevelopmentBranch.DECONSTRUCTOR,
            "deconstructorEfficiency"),
    DECONSTRUCTOR_SPEED(
            "deconstructor_speed",
            "Скорость деконструкции",
            "Ускоряет цикл молекулярного разбора предметов в Квантовом деконструкторе",
            DevelopmentBranch.DECONSTRUCTOR,
            "deconstructorTicks"),
    DECONSTRUCTOR_XP(
            "deconstructor_xp",
            "Извлечение XP с чар",
            "Извлекает опыт из зачарованных предметов и книг напрямую в Обелиск опыта сети",
            DevelopmentBranch.DECONSTRUCTOR,
            "deconstructorXp");

    public static final int COUNT = values().length;
    private final String key, label, description, effectTable;
    private final DevelopmentBranch branch;

    DevelopmentAttribute(String key, String label, String description, DevelopmentBranch branch, String effectTable) {
        this.key = key;
        this.label = label;
        this.description = description;
        this.branch = branch;
        this.effectTable = effectTable;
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

    public DevelopmentBranch branch() {
        return branch;
    }

    public String effectTable() {
        return effectTable;
    }

    public int defaultMaximum() {
        return switch (this) {
            case PIPE_PULL_MODE, PIPE_SMART_LOGISTICS, STOCK_KEEPER, PROJECTOR_SMART_BUILD, DECONSTRUCTOR_XP -> 1;
            case PATTERN_CAPACITY, ESSENCE_COLLECT_RADIUS -> 2;
            case RELAY_CONNECTIONS, PROJECTOR_TILING -> 3;
            case STORAGE_SLOTS, FLUID_VAULT_SLOTS, GAS_VAULT_SLOTS -> 3;
            case INTERFACE_SPEED, INTERFACE_BATCH, PROJECTOR_RANGE, DECONSTRUCTOR_EFFICIENCY, DECONSTRUCTOR_SPEED -> 4;
            default -> 5;
        };
    }
}
