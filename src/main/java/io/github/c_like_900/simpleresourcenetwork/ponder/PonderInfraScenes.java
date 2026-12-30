package io.github.c_like_900.simpleresourcenetwork.ponder;

import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.ACCENT_BLUE;
import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.ACCENT_CYAN;
import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.ACCENT_GOLD;
import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.ACCENT_GREEN;
import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.ACCENT_ORANGE;
import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.ACCENT_PURPLE;
import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.ACCENT_RED;
import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.pt;

import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorFeature;
import io.github.c_like_900.simpleresourcenetwork.anchor.NetworkAnchorBlock;
import io.github.c_like_900.simpleresourcenetwork.automation.AutomationFeature;
import io.github.c_like_900.simpleresourcenetwork.automation.BlockBreakerBlock;
import io.github.c_like_900.simpleresourcenetwork.automation.BlockPlacerBlock;
import io.github.c_like_900.simpleresourcenetwork.automation.TickAcceleratorBlock;
import io.github.c_like_900.simpleresourcenetwork.block.ControllerBlock;
import io.github.c_like_900.simpleresourcenetwork.block.ExportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.block.GridBlock;
import io.github.c_like_900.simpleresourcenetwork.block.ImportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.block.StorageDrawerBlock;
import io.github.c_like_900.simpleresourcenetwork.capsule.CapsuleFeature;
import io.github.c_like_900.simpleresourcenetwork.creativeenergy.CreativeEnergyFeature;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellFeature;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidDrawerBlock;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFeature;
import io.github.c_like_900.simpleresourcenetwork.gateway.GatewayFeature;
import io.github.c_like_900.simpleresourcenetwork.gateway.GatewayMode;
import io.github.c_like_900.simpleresourcenetwork.gateway.NetworkGatewayBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlock;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorFeature;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeFeature;
import io.github.c_like_900.simpleresourcenetwork.potion.PotionDiffuserBlock;
import io.github.c_like_900.simpleresourcenetwork.potion.PotionFeature;
import io.github.c_like_900.simpleresourcenetwork.quarry.QuarryFeature;
import io.github.c_like_900.simpleresourcenetwork.quarry.SpatialQuarryBlock;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneBeaconBlock;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneFeature;
import io.github.c_like_900.simpleresourcenetwork.schematic.MatterProjectorBlock;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicFeature;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnControlFeature;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnSuppressorBlock;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnerModulatorBlock;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageBlock;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;
import io.github.c_like_900.simpleresourcenetwork.teleport.QuantumPadBlock;
import io.github.c_like_900.simpleresourcenetwork.teleport.TeleportFeature;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Ponder storyboards for core network infrastructure, buses, routing, relays, terminals, monitors, and anchors. */
final class PonderInfraScenes {
    private PonderInfraScenes() {}

    static void register() {
        PonderScene controllerBasics =
                new PonderScene(
                        "controller_basics",
                        "Основы ресурсной сети",
                        "Питание, кабели и правило одного контроллера",
                        new ItemStack(ModBlocks.CONTROLLER.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.4, 2.5);
                            b.chapter("Ядро и питание");
                            b.idle(10);
                            b.placeBlock(
                                    3,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH));
                            b.text(
                                    62,
                                    3.5,
                                    1.8,
                                    2.5,
                                    ACCENT_GOLD,
                                    "Контроллер сети",
                                    "Центральное ядро, объединяющее все устройства, хранилища и улучшения.");
                            b.idle(28);
                            b.placeBlock(3, 1, 1, EnergyCellFeature.BLOCK.get().defaultBlockState());
                            b.beam(3.5, 1.88, 1.5, 3.5, 1.88, 2.5, ACCENT_GOLD, 65, true);
                            b.idle(16);
                            b.swapBlock(
                                    3,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.particles(3.5, 2.1, 2.5, ACCENT_CYAN, 8, 40, 0.45f);
                            b.idle(28);

                            b.chapter("Подключение кабелей");
                            b.placeLine(2, 1, 2, 1, 1, 2, ModBlocks.CABLE.get().defaultBlockState(), Direction.UP, 5);
                            b.placeLine(4, 1, 2, 5, 1, 2, ModBlocks.CABLE.get().defaultBlockState(), Direction.UP, 5);
                            b.idle(14);
                            b.placeBlock(
                                    1,
                                    1,
                                    3,
                                    ModBlocks.GRID
                                            .get()
                                            .defaultBlockState()
                                            .setValue(GridBlock.FACING, Direction.SOUTH));
                            b.placeBlock(
                                    5,
                                    1,
                                    3,
                                    BulkStorageFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(BulkStorageBlock.FACING, Direction.SOUTH));
                            b.beam(3.5, 1.88, 2.5, 1.5, 1.88, 2.5, ACCENT_CYAN, 60, true);
                            b.beam(3.5, 1.88, 2.5, 5.5, 1.88, 2.5, ACCENT_CYAN, 60, true);
                            b.text(
                                    66,
                                    1.5,
                                    1.8,
                                    3.5,
                                    ACCENT_CYAN,
                                    "Единая сеть",
                                    "Кабели соединяют терминалы, шины, машины и хранилища с одним контроллером.");
                            b.idle(74);

                            b.chapter("Правило одного контроллера");
                            b.placeBlock(
                                    2,
                                    2,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH));
                            b.highlight(2, 2, 2, ACCENT_RED, 58);
                            b.highlight(3, 1, 2, ACCENT_RED, 58);
                            b.text(
                                    60,
                                    2.5,
                                    2.8,
                                    2.5,
                                    ACCENT_RED,
                                    "Конфликт сети!",
                                    "В одной сети может быть только 1 контроллер. Для связи двух сетей используйте"
                                            + " Сетевой шлюз.");
                            b.idle(66);
                            b.removeBlock(2, 2, 2, Direction.UP);
                            b.idle(20);
                        });

        PonderScene controllerUpgrades =
                new PonderScene(
                        "controller_upgrades",
                        "Древо развития и хабы устройств",
                        "Как открываются и улучшаются ветки контроллера",
                        new ItemStack(ModBlocks.CONTROLLER.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.4, 2.5);
                            b.chapter("Ядро контроллера");
                            b.placeBlock(
                                    3,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeLine(1, 1, 2, 2, 1, 2, ModBlocks.CABLE.get().defaultBlockState(), Direction.UP, 3);
                            b.placeLine(4, 1, 2, 5, 1, 2, ModBlocks.CABLE.get().defaultBlockState(), Direction.UP, 3);
                            b.idle(16);
                            b.text(
                                    64,
                                    3.5,
                                    2.0,
                                    2.5,
                                    ACCENT_GOLD,
                                    "Улучшения открываются блоками",
                                    "В режиме Выживания ветка улучшений разблокируется, как только к сети подключён"
                                            + " хотя бы 1 такой блок.");
                            b.idle(70);

                            b.chapter("Подключение устройств");
                            b.placeBlock(
                                    1,
                                    1,
                                    3,
                                    ModBlocks.STORAGE_DRAWER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(StorageDrawerBlock.FACING, Direction.SOUTH));
                            b.placeBlock(3, 1, 3, ModBlocks.CRAFTER.get().defaultBlockState());
                            b.placeBlock(
                                    5,
                                    1,
                                    3,
                                    ModBlocks.IMPORT_BUS
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ImportBusBlock.FACING, Direction.SOUTH));
                            b.highlight(1, 1, 3, ACCENT_ORANGE, 55);
                            b.highlight(3, 1, 3, ACCENT_GOLD, 55);
                            b.highlight(5, 1, 3, ACCENT_GREEN, 55);
                            b.beam(1.5, 1.88, 3.5, 3.5, 1.88, 2.5, ACCENT_ORANGE, 55, true);
                            b.beam(5.5, 1.88, 3.5, 3.5, 1.88, 2.5, ACCENT_GREEN, 55, true);
                            b.text(
                                    68,
                                    3.5,
                                    1.9,
                                    3.5,
                                    ACCENT_GREEN,
                                    "Бонусы на всю сеть",
                                    "Каждый хаб в древе показывает число блоков ×N. Покупка улучшений усиливает сразу"
                                            + " все устройства этого типа.");
                            b.rotateCamera(22.0f, 0.0f, 68);
                            b.idle(76);
                        });

        PonderScene storageBusScene =
                new PonderScene(
                        "storage_bus",
                        "Шина хранения",
                        "Подключение внешних сундуков, бочек и хранилищ других модов",
                        new ItemStack(ModBlocks.STORAGE_BUS.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.4, 2.5);
                            b.chapter("Схема подключения");
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeBlock(2, 1, 2, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(
                                    1,
                                    1,
                                    3,
                                    ModBlocks.GRID
                                            .get()
                                            .defaultBlockState()
                                            .setValue(GridBlock.FACING, Direction.SOUTH));
                            b.idle(14);
                            b.placeBlock(
                                    4,
                                    1,
                                    2,
                                    Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.SOUTH));
                            b.placeBlock(
                                    3,
                                    1,
                                    2,
                                    ModBlocks.STORAGE_BUS
                                            .get()
                                            .defaultBlockState()
                                            .setValue(StorageBusBlock.FACING, Direction.EAST));
                            b.highlight(3, 1, 2, ACCENT_CYAN, 66);
                            b.text(
                                    68,
                                    3.5,
                                    1.9,
                                    2.5,
                                    ACCENT_CYAN,
                                    "Внешнее хранилище в сети",
                                    "Поставьте Шину хранения лицом к сундуку, бочке, ящику или баку — его содержимое"
                                            + " сразу появится в Терминале.");
                            b.idle(74);

                            b.chapter("Приоритет и фильтры");
                            b.beam(4.5, 1.88, 2.5, 1.5, 1.88, 2.5, ACCENT_CYAN, 62, true);
                            b.moveItemPath(
                                    new ItemStack(Items.OAK_LOG),
                                    48,
                                    pt(4.5, 2.12, 2.5),
                                    pt(4.5, 2.48, 2.5),
                                    pt(1.5, 2.48, 2.5),
                                    pt(1.5, 2.48, 3.5),
                                    pt(1.5, 2.12, 3.5));
                            b.moveItemPathDelayed(
                                    22,
                                    new ItemStack(Items.DIAMOND),
                                    48,
                                    pt(1.5, 2.12, 3.5),
                                    pt(1.5, 2.48, 3.5),
                                    pt(1.5, 2.48, 2.5),
                                    pt(4.5, 2.48, 2.5),
                                    pt(4.5, 2.12, 2.5));
                            b.text(
                                    66,
                                    4.5,
                                    1.9,
                                    2.5,
                                    ACCENT_GOLD,
                                    "Фильтры и приоритет",
                                    "В меню шины можно задать белый/чёрный список, приоритет заполнения и режим"
                                            + " (ввод/вывод).");
                            b.idle(74);
                        });

        PonderScene importBusScene =
                new PonderScene(
                        "import_bus",
                        "Шина импорта",
                        "Автоматический забор предметов из машин и контейнеров в сеть",
                        new ItemStack(ModBlocks.IMPORT_BUS.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.8, 2.5);
                            b.chapter("Сбор готовой продукции");
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeLine(2, 1, 2, 4, 1, 2, ModBlocks.CABLE.get().defaultBlockState(), Direction.UP, 3);
                            b.placeBlock(
                                    1,
                                    1,
                                    1,
                                    BulkStorageFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(BulkStorageBlock.FACING, Direction.SOUTH));
                            b.placeBlock(
                                    4,
                                    3,
                                    2,
                                    Blocks.FURNACE
                                            .defaultBlockState()
                                            .setValue(FurnaceBlock.FACING, Direction.SOUTH)
                                            .setValue(FurnaceBlock.LIT, true));
                            b.idle(12);
                            // Import Bus sits UNDER the furnace (vanilla bottom = smelted output!), back connects to
                            // Cable at (4,1,2)
                            b.placeBlock(
                                    4,
                                    2,
                                    2,
                                    ModBlocks.IMPORT_BUS
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ImportBusBlock.FACING, Direction.UP));
                            b.highlight(4, 2, 2, ACCENT_GREEN, 68);
                            b.text(
                                    70,
                                    4.5,
                                    2.5,
                                    2.5,
                                    ACCENT_GREEN,
                                    "Автозабор в сеть",
                                    "Шина импорта ставится снизу печи (или к любой стороне сундука) и вытягивает"
                                            + " готовые слитки по кабелю в хранилище сети.");
                            b.idle(18);
                            b.beam(4.5, 3.0, 2.5, 4.5, 1.88, 2.5, ACCENT_GREEN, 95, true);
                            b.beam(4.5, 1.88, 2.5, 1.5, 1.88, 2.5, ACCENT_GREEN, 95, true);
                            b.moveItemPath(
                                    new ItemStack(Items.IRON_INGOT),
                                    44,
                                    pt(4.5, 2.92, 2.92),
                                    pt(4.5, 2.40, 2.92),
                                    pt(1.5, 2.48, 2.5),
                                    pt(1.5, 2.48, 1.5),
                                    pt(1.5, 2.12, 1.5));
                            b.moveItemPathDelayed(
                                    24,
                                    new ItemStack(Items.GOLD_INGOT),
                                    44,
                                    pt(4.5, 2.92, 2.92),
                                    pt(4.5, 2.40, 2.92),
                                    pt(1.5, 2.48, 2.5),
                                    pt(1.5, 2.48, 1.5),
                                    pt(1.5, 2.12, 1.5));
                            b.moveItemPathDelayed(
                                    48,
                                    new ItemStack(Items.COPPER_INGOT),
                                    44,
                                    pt(4.5, 2.92, 2.92),
                                    pt(4.5, 2.40, 2.92),
                                    pt(1.5, 2.48, 2.5),
                                    pt(1.5, 2.48, 1.5),
                                    pt(1.5, 2.12, 1.5));
                            b.idle(58);

                            b.chapter("Фильтр и скорость");
                            b.text(
                                    60,
                                    1.5,
                                    1.9,
                                    1.5,
                                    ACCENT_GOLD,
                                    "Улучшения в контроллере",
                                    "Улучшайте «Скорость импорта» и «Партию импорта» в контроллере, чтобы вытягивать"
                                            + " целые стаки за раз.");
                            b.idle(66);
                        });

        PonderScene exportBusScene =
                new PonderScene(
                        "export_bus",
                        "Шина экспорта",
                        "Автоматическая подача выбранных предметов из сети в механизмы",
                        new ItemStack(ModBlocks.EXPORT_BUS.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.4, 2.5);
                            b.chapter("Подача ресурсов из сети");
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeBlock(
                                    1,
                                    1,
                                    1,
                                    BulkStorageFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(BulkStorageBlock.FACING, Direction.SOUTH));
                            b.placeBlock(2, 1, 2, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(
                                    4,
                                    1,
                                    2,
                                    Blocks.FURNACE
                                            .defaultBlockState()
                                            .setValue(FurnaceBlock.FACING, Direction.SOUTH)
                                            .setValue(FurnaceBlock.LIT, true));
                            b.idle(12);
                            b.placeBlock(
                                    3,
                                    1,
                                    2,
                                    ModBlocks.EXPORT_BUS
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ExportBusBlock.FACING, Direction.EAST));
                            b.highlight(3, 1, 2, ACCENT_RED, 68);
                            b.text(
                                    70,
                                    3.5,
                                    1.9,
                                    2.5,
                                    ACCENT_RED,
                                    "Подача по фильтру",
                                    "Задайте топливо в слотах Шины экспорта — она подаёт уголь в бок печи (а для сырья"
                                            + " ставьте шину сверху, как в ванильном Minecraft).");
                            b.idle(16);
                            b.beam(1.5, 1.88, 2.5, 4.3, 1.88, 2.5, ACCENT_ORANGE, 95, true);
                            b.moveItemPath(
                                    new ItemStack(Items.COAL),
                                    42,
                                    pt(1.5, 2.12, 1.5),
                                    pt(1.5, 2.48, 1.5),
                                    pt(1.5, 2.48, 2.5),
                                    pt(4.5, 2.48, 2.5),
                                    pt(4.5, 2.12, 2.5));
                            b.moveItemPathDelayed(
                                    26,
                                    new ItemStack(Items.CHARCOAL),
                                    42,
                                    pt(1.5, 2.12, 1.5),
                                    pt(1.5, 2.48, 1.5),
                                    pt(1.5, 2.48, 2.5),
                                    pt(4.5, 2.48, 2.5),
                                    pt(4.5, 2.12, 2.5));
                            b.moveItemPathDelayed(
                                    52,
                                    new ItemStack(Items.COAL),
                                    42,
                                    pt(1.5, 2.12, 1.5),
                                    pt(1.5, 2.48, 1.5),
                                    pt(1.5, 2.48, 2.5),
                                    pt(4.5, 2.48, 2.5),
                                    pt(4.5, 2.12, 2.5));
                            b.idle(60);

                            b.chapter("Прокачка экспорта");
                            b.text(
                                    58,
                                    4.5,
                                    1.9,
                                    2.5,
                                    ACCENT_GOLD,
                                    "Редстоун и партии",
                                    "Поддерживает режим красного камня, а скорость и размер партии растут через"
                                            + " контроллер.");
                            b.idle(64);
                        });

        PonderScene interfaceScene =
                new PonderScene(
                        "interface_block",
                        "Сетевой интерфейс",
                        "Буфер постоянного запаса и быстрая точка ввода в сеть",
                        new ItemStack(ModBlocks.INTERFACE.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.4, 2.5);
                            b.chapter("Поддержание запаса");
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeBlock(
                                    1,
                                    1,
                                    1,
                                    BulkStorageFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(BulkStorageBlock.FACING, Direction.SOUTH));
                            b.placeBlock(2, 1, 2, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(3, 1, 2, ModBlocks.INTERFACE.get().defaultBlockState());
                            b.highlight(3, 1, 2, ACCENT_BLUE, 66);
                            b.text(
                                    68,
                                    3.5,
                                    1.9,
                                    2.5,
                                    ACCENT_BLUE,
                                    "Точный запас в буфере",
                                    "Укажите нужные предметы в настройке интерфейса — он сам поддерживает заданный"
                                            + " запас из сети.");
                            b.beam(1.5, 1.88, 2.5, 3.5, 1.88, 2.5, ACCENT_BLUE, 60, true);
                            b.moveItemPath(
                                    new ItemStack(Items.REDSTONE),
                                    40,
                                    pt(1.5, 2.12, 1.5),
                                    pt(1.5, 2.48, 1.5),
                                    pt(1.5, 2.48, 2.5),
                                    pt(3.5, 2.48, 2.5),
                                    pt(3.5, 2.12, 2.5));
                            b.idle(74);

                            b.chapter("Ввод из труб и воронок");
                            b.placeBlock(
                                    4,
                                    1,
                                    2,
                                    Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.WEST));
                            b.moveItemPath(
                                    new ItemStack(Items.DIAMOND),
                                    30,
                                    pt(4.5, 2.26, 2.5),
                                    pt(4.5, 2.48, 2.5),
                                    pt(3.5, 2.48, 2.5),
                                    pt(3.5, 2.12, 2.5));
                            b.moveItemPathDelayed(
                                    28,
                                    new ItemStack(Items.DIAMOND),
                                    36,
                                    pt(3.5, 2.12, 2.5),
                                    pt(3.5, 2.48, 2.5),
                                    pt(1.5, 2.48, 2.5),
                                    pt(1.5, 2.48, 1.5),
                                    pt(1.5, 2.12, 1.5));
                            b.text(
                                    66,
                                    4.5,
                                    1.9,
                                    2.5,
                                    ACCENT_GREEN,
                                    "Приём любых предметов",
                                    "Любые предметы, поданные в интерфейс воронкой или трубой других модов, мгновенно"
                                            + " уходят в сеть.");
                            b.idle(72);
                        });

        PonderScene gatewayScene =
                new PonderScene(
                        "network_gateway",
                        "Сетевой шлюз",
                        "Безопасный обмен ресурсами между двумя разными сетями",
                        new ItemStack(GatewayFeature.ITEM.get()),
                        7,
                        5,
                        b -> {
                            b.showSplitBasePlate(
                                            Blocks.SMOOTH_QUARTZ.defaultBlockState(),
                                            Blocks.SMOOTH_STONE.defaultBlockState(),
                                            Blocks.POLISHED_DEEPSLATE.defaultBlockState(),
                                            Blocks.DEEPSLATE_TILES.defaultBlockState())
                                    .cameraFocus(3.5, 1.4, 2.5);
                            b.chapter("Две независимые сети");
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeBlock(
                                    1,
                                    1,
                                    1,
                                    BulkStorageFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(BulkStorageBlock.FACING, Direction.SOUTH));
                            b.placeBlock(2, 1, 2, ModBlocks.CABLE.get().defaultBlockState());

                            b.placeBlock(
                                    5,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeBlock(
                                    5,
                                    1,
                                    1,
                                    BulkStorageFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(BulkStorageBlock.FACING, Direction.SOUTH));
                            b.idle(16);

                            b.chapter("Установка шлюза и шины");
                            b.placeBlock(
                                    3,
                                    1,
                                    2,
                                    GatewayFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(NetworkGatewayBlock.MODE, GatewayMode.EXTRACT));
                            b.placeBlock(
                                    4,
                                    1,
                                    2,
                                    ModBlocks.STORAGE_BUS
                                            .get()
                                            .defaultBlockState()
                                            .setValue(StorageBusBlock.FACING, Direction.WEST));
                            b.highlight(3, 1, 2, ACCENT_CYAN, 70);
                            b.text(
                                    72,
                                    3.5,
                                    2.0,
                                    2.5,
                                    ACCENT_CYAN,
                                    "Мост без конфликта",
                                    "Шлюз открывает сеть А как внешний контейнер для шины сети Б — контроллеры не"
                                            + " конфликтуют, есть защита от петель.");
                            b.beam(1.5, 1.88, 2.5, 5.5, 1.88, 2.5, ACCENT_CYAN, 72, true);
                            b.moveItemPath(
                                    new ItemStack(Items.EMERALD),
                                    52,
                                    pt(1.5, 2.12, 1.5),
                                    pt(1.5, 2.48, 1.5),
                                    pt(1.5, 2.48, 2.5),
                                    pt(5.5, 2.48, 2.5),
                                    pt(5.5, 2.48, 1.5),
                                    pt(5.5, 2.12, 1.5));
                            b.idle(78);

                            b.chapter("Переключение режимов ПКМ");
                            b.swapBlock(
                                    3,
                                    1,
                                    2,
                                    GatewayFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(NetworkGatewayBlock.MODE, GatewayMode.INSERT));
                            b.highlight(3, 1, 2, ACCENT_ORANGE, 64);
                            b.moveItemPath(
                                    new ItemStack(Items.DIAMOND),
                                    52,
                                    pt(5.5, 2.12, 1.5),
                                    pt(5.5, 2.48, 1.5),
                                    pt(5.5, 2.48, 2.5),
                                    pt(1.5, 2.48, 2.5),
                                    pt(1.5, 2.48, 1.5),
                                    pt(1.5, 2.12, 1.5));
                            b.text(
                                    66,
                                    3.5,
                                    2.0,
                                    2.5,
                                    ACCENT_ORANGE,
                                    "Режимы: Извлечение / Ввод",
                                    "ПКМ по шлюзу меняет направление обмена: выдача ресурсов наружу или приём в свою"
                                            + " сеть.");
                            b.idle(72);
                        });

        PonderScene wirelessRelayScene =
                new PonderScene(
                        "wireless_relay",
                        "Беспроводной ретранслятор",
                        "Передача сети на расстояние без кабелей",
                        new ItemStack(ModBlocks.WIRELESS_TRANSCEIVER.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.6, 2.5);
                            b.chapter("Установка пары ретрансляторов");
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeBlock(1, 2, 2, ModBlocks.WIRELESS_TRANSCEIVER.get().defaultBlockState());
                            b.placeBlock(5, 2, 2, ModBlocks.WIRELESS_TRANSCEIVER.get().defaultBlockState());
                            b.placeBlock(5, 1, 2, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(
                                    5,
                                    1,
                                    3,
                                    ModBlocks.GRID
                                            .get()
                                            .defaultBlockState()
                                            .setValue(GridBlock.FACING, Direction.SOUTH));
                            b.idle(16);

                            b.chapter("Связывание инструментом");
                            b.floatingItem(new ItemStack(ModItems.NETWORK_LINKER.get()), 3.5, 3.30, 2.5, 72, 0.6f);
                            b.beam(1.5, 2.5, 2.5, 5.5, 2.5, 2.5, ACCENT_BLUE, 120, true, 0.11f);
                            b.particles(1.5, 2.9, 2.5, ACCENT_CYAN, 6, 80, 0.35f);
                            b.particles(5.5, 2.9, 2.5, ACCENT_CYAN, 6, 80, 0.35f);
                            b.text(
                                    74,
                                    3.5,
                                    2.7,
                                    2.5,
                                    ACCENT_BLUE,
                                    "Связыватель сети",
                                    "Кликните Связывателем по первому, затем по второму ретранслятору. При наведении"
                                            + " они подсвечиваются сквозь стены!");
                            b.idle(80);

                            b.chapter("Дальность и каналы");
                            b.text(
                                    64,
                                    5.5,
                                    1.8,
                                    3.5,
                                    ACCENT_CYAN,
                                    "Удалённая подсеть активна",
                                    "Дальность линии и число связей на один ретранслятор увеличиваются в древе развития"
                                            + " контроллера.");
                            b.rotateCamera(24.0f, 0.0f, 64);
                            b.idle(70);
                        });

        PonderScene dimensionalRelayScene =
                new PonderScene(
                        "dimensional_relay",
                        "Межпространственный ретранслятор",
                        "Бесконечная дальность и связь между измерениями",
                        new ItemStack(ModBlocks.DIMENSIONAL_TRANSCEIVER.get()),
                        7,
                        5,
                        b -> {
                            b.showSplitBasePlate(
                                            Blocks.GRASS_BLOCK.defaultBlockState(),
                                            Blocks.SMOOTH_QUARTZ.defaultBlockState(),
                                            Blocks.NETHERRACK.defaultBlockState(),
                                            Blocks.BLACKSTONE.defaultBlockState())
                                    .cameraFocus(3.5, 1.8, 2.5);
                            b.chapter("Обычный мир ↔ Незер / Энд");
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeBlock(1, 2, 2, ModBlocks.DIMENSIONAL_TRANSCEIVER.get().defaultBlockState());
                            b.placeBlock(5, 2, 2, ModBlocks.DIMENSIONAL_TRANSCEIVER.get().defaultBlockState());
                            b.placeBlock(
                                    5,
                                    1,
                                    2,
                                    BulkStorageFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(BulkStorageBlock.FACING, Direction.SOUTH));
                            b.idle(16);

                            b.beam(1.5, 2.5, 2.5, 1.5, 4.1, 2.5, ACCENT_RED, 110, true, 0.10f);
                            b.beam(5.5, 2.5, 2.5, 5.5, 4.1, 2.5, ACCENT_GREEN, 110, true, 0.10f);
                            b.particles(1.5, 3.6, 2.5, ACCENT_PURPLE, 8, 110, 0.4f);
                            b.particles(5.5, 3.6, 2.5, ACCENT_PURPLE, 8, 110, 0.4f);
                            b.text(
                                    74,
                                    3.5,
                                    3.1,
                                    2.5,
                                    ACCENT_PURPLE,
                                    "Без ограничения дистанции",
                                    "Связывает части сети на любом расстоянии и между измерениями (Обычный мир, Незер,"
                                            + " Энд).");
                            b.idle(80);

                            b.chapter("Доступ к беспроводному терминалу");
                            b.text(
                                    60,
                                    1.5,
                                    2.5,
                                    2.5,
                                    ACCENT_GOLD,
                                    "Квантовая связь терминала",
                                    "Наличие межпространственного ретранслятора в сети позволяет открывать Беспроводной"
                                            + " терминал из других измерений.");
                            b.idle(66);
                        });

        PonderScene gridAndWirelessScene =
                new PonderScene(
                        "grid_and_wireless",
                        "Терминал ресурсов и Беспроводной терминал",
                        "Единый доступ ко всем ресурсам сети и фильтрам",
                        new ItemStack(ModBlocks.GRID.get()),
                        5,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(2.5, 1.5, 2.5);
                            b.chapter("Единая сетка ресурсов");
                            b.placeBlock(
                                    2,
                                    1,
                                    1,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeBlock(2, 1, 2, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(
                                    2,
                                    1,
                                    3,
                                    ModBlocks.GRID
                                            .get()
                                            .defaultBlockState()
                                            .setValue(GridBlock.FACING, Direction.SOUTH));
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    BulkStorageFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(BulkStorageBlock.FACING, Direction.SOUTH));
                            b.placeBlock(3, 1, 2, EnergyCellFeature.BLOCK.get().defaultBlockState());
                            b.idle(16);
                            b.highlight(2, 1, 3, ACCENT_CYAN, 66);
                            b.text(
                                    68,
                                    2.5,
                                    1.9,
                                    3.5,
                                    ACCENT_CYAN,
                                    "Всё в одном окне",
                                    "Терминал отображает предметы, жидкости, газы и эссенции (энергия, опыт, исток,"
                                            + " души), поддерживает поиск @мод, #тег и вкладки фильтров.");
                            b.idle(74);

                            b.chapter("Беспроводной терминал");
                            b.floatingItem(new ItemStack(ModItems.WIRELESS_TERMINAL.get()), 2.5, 2.8, 3.0, 74, 0.65f);
                            b.beam(2.5, 1.7, 1.5, 2.5, 2.7, 3.0, ACCENT_GOLD, 72, true);
                            b.text(
                                    70,
                                    2.5,
                                    2.9,
                                    3.0,
                                    ACCENT_GOLD,
                                    "Привязка к контроллеру",
                                    "Shift+ПКМ Беспроводным терминалом по контроллеру привязывает его. Вкладки справа"
                                            + " открываются прокачкой самого терминала.");
                            b.idle(76);
                        });

        PonderScene monitorScene =
                new PonderScene(
                        "monitor_wall",
                        "Многоблочный монитор",
                        "Сборка большого экрана и вывод телеметрии сети",
                        new ItemStack(MonitorFeature.ITEM.get()),
                        5,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(2.5, 1.8, 2.5);
                            b.chapter("Одиночный экран");
                            b.placeBlock(
                                    2,
                                    1,
                                    1,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            BlockState mon =
                                    MonitorFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(MonitorBlock.FACING, Direction.SOUTH);
                            b.placeBlock(2, 1, 2, mon);
                            b.idle(16);
                            b.text(
                                    54,
                                    2.5,
                                    1.6,
                                    2.5,
                                    ACCENT_CYAN,
                                    "Монитор состояния",
                                    "Показывает энергию, запасы предметов/жидкостей/газов/эссенций и активный"
                                            + " автокрафт.");
                            b.idle(58);

                            b.chapter("Объединение в стену 3×2");
                            b.placeBlock(1, 1, 2, mon, Direction.WEST);
                            b.placeBlock(3, 1, 2, mon, Direction.EAST);
                            b.idle(12);
                            b.placeLine(1, 2, 2, 3, 2, 2, mon, Direction.UP, 4);
                            b.idle(16);
                            b.highlightBox(1, 1, 2, 4, 3, 3, ACCENT_GOLD, 70);
                            b.text(
                                    72,
                                    2.5,
                                    2.5,
                                    2.5,
                                    ACCENT_GOLD,
                                    "Автоматическая склейка",
                                    "Соседние мониторы в одной плоскости объединяются в единый экран. ПКМ открывает"
                                            + " редактор строк и масштаба.");
                            b.rotateCamera(20.0f, 0.0f, 70);
                            b.idle(76);
                        });

        PonderScene anchorScene =
                new PonderScene(
                        "network_anchor",
                        "Сетевой якорь",
                        "Прогрузка чанков сети с питанием от контроллера",
                        new ItemStack(AnchorFeature.ITEM.get()),
                        5,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(2.5, 1.5, 2.5);
                            b.chapter("Установка якоря");
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeBlock(2, 1, 2, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(3, 1, 2, AnchorFeature.BLOCK.get().defaultBlockState());
                            b.idle(18);
                            b.swapBlock(
                                    3,
                                    1,
                                    2,
                                    AnchorFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(NetworkAnchorBlock.LIT, true));
                            b.highlightBox(0, 0.9, 0, 5, 3.2, 5, ACCENT_CYAN, 95);
                            b.beam(1.5, 1.88, 2.5, 3.5, 1.88, 2.5, ACCENT_GOLD, 95, true);
                            b.particles(3.5, 2.0, 2.5, ACCENT_CYAN, 10, 95, 0.6f);
                            b.text(
                                    80,
                                    3.5,
                                    2.0,
                                    2.5,
                                    ACCENT_CYAN,
                                    "Активная прогрузка чанков",
                                    "Якорь удерживает загруженными чанки вашей сети, пока хватает энергии. В меню можно"
                                            + " включить визуальную сетку чанков.");
                            b.rotateCamera(28.0f, 0.0f, 80);
                            b.idle(88);
                        });

        PonderScene logisticPipesScene =
                new PonderScene(
                        "logistic_pipes",
                        "Автономные логистические трубы",
                        "Локальный транспорт без контроллера и настройка Гаечным ключом",
                        new ItemStack(PipeFeature.ITEM_PIPE_ITEM.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.8, 2.5);
                            b.chapter("Работа без контроллера");
                            b.placeBlock(1, 1, 2, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                            b.placeBlock(
                                    1,
                                    2,
                                    2,
                                    Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.SOUTH));
                            // Overhead item pipe feeds RAW_IRON into the TOP of both furnaces (vanilla top = ore input)
                            b.placeLine(
                                    2, 2, 2, 5, 2, 2, PipeFeature.ITEM_PIPE.get().defaultBlockState(), Direction.UP, 3);
                            b.placeBlock(4, 2, 3, PipeFeature.ITEM_PIPE.get().defaultBlockState());
                            b.placeBlock(
                                    5,
                                    1,
                                    2,
                                    Blocks.FURNACE
                                            .defaultBlockState()
                                            .setValue(FurnaceBlock.FACING, Direction.SOUTH)
                                            .setValue(FurnaceBlock.LIT, true));
                            b.placeBlock(
                                    4,
                                    1,
                                    3,
                                    Blocks.FURNACE
                                            .defaultBlockState()
                                            .setValue(FurnaceBlock.FACING, Direction.SOUTH)
                                            .setValue(FurnaceBlock.LIT, true));
                            b.idle(16);

                            b.highlight(2, 2, 2, ACCENT_ORANGE, 72);
                            b.floatingItem(new ItemStack(PipeFeature.WRENCH.get()), 2.5, 3.45, 2.5, 72, 0.56f);
                            b.text(
                                    74,
                                    2.5,
                                    3.0,
                                    2.5,
                                    ACCENT_ORANGE,
                                    "Настройка Гаечным ключом",
                                    "ПКМ Гаечным ключом по торцу трубы у блока открывает Извлечение, маршрут"
                                            + " (Ближайший, Дальний, По кругу, Случайный) и фильтр. Ctrl + ПКМ —"
                                            + " разорвать стык труб.");
                            b.idle(78);

                            b.chapter("Распределение по кругу");
                            b.moveItemPath(
                                    new ItemStack(Items.RAW_IRON),
                                    46,
                                    pt(1.5, 3.12, 2.5),
                                    pt(1.5, 3.38, 2.5),
                                    pt(5.5, 3.38, 2.5),
                                    pt(5.5, 2.78, 2.94),
                                    pt(5.5, 2.12, 2.86));
                            b.moveItemPathDelayed(
                                    24,
                                    new ItemStack(Items.RAW_IRON),
                                    48,
                                    pt(1.5, 3.12, 2.5),
                                    pt(1.5, 3.38, 2.5),
                                    pt(4.5, 3.38, 2.5),
                                    pt(4.5, 3.38, 3.5),
                                    pt(4.5, 2.78, 3.94),
                                    pt(4.5, 2.12, 3.86));
                            b.beam(1.5, 2.55, 2.5, 5.5, 2.55, 2.5, ACCENT_ORANGE, 74, true);
                            b.beam(4.5, 2.55, 2.5, 4.5, 2.55, 3.5, ACCENT_ORANGE, 74, true);
                            b.beam(5.5, 2.55, 2.5, 5.5, 1.85, 2.5, ACCENT_ORANGE, 74, true);
                            b.beam(4.5, 2.55, 3.5, 4.5, 1.85, 3.5, ACCENT_ORANGE, 74, true);
                            b.particles(5.5, 2.05, 2.8, ACCENT_ORANGE, 5, 74, 0.28f);
                            b.particles(4.5, 2.05, 3.8, ACCENT_ORANGE, 5, 74, 0.28f);
                            b.text(
                                    72,
                                    4.5,
                                    2.8,
                                    3.0,
                                    ACCENT_CYAN,
                                    "7 типов труб — 0 энергии",
                                    "Сверху печей трубы подают сырьё (верх — руда, бок — топливо, низ — выход)."
                                            + " Профильные трубы не слипаются с другими типами и усиливаются в"
                                            + " Контроллере.");
                            b.rotateCamera(22.0f, 0.0f, 68);
                            b.idle(76);
                        });

        PonderScene universalPipeSplitScene =
                new PonderScene(
                        "universal_pipe_branching",
                        "Универсальная труба и развилки",
                        "Физическое разделение каналов и усиление касанием к сети",
                        new ItemStack(PipeFeature.UNIVERSAL_ITEM.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.5, 2.5);
                            b.chapter("Общая магистраль → развилка");
                            // Three real sources on the left (items, fluid, FE) merging into one Universal trunk
                            b.placeBlock(
                                    0,
                                    1,
                                    2,
                                    Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.SOUTH));
                            b.placeBlock(
                                    1,
                                    1,
                                    3,
                                    FluidFeature.DRAWER_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(FluidDrawerBlock.FACING, Direction.SOUTH));
                            b.placeBlock(1, 1, 1, CreativeEnergyFeature.BLOCK.get().defaultBlockState());
                            b.placeLine(
                                    1,
                                    1,
                                    2,
                                    3,
                                    1,
                                    2,
                                    PipeFeature.UNIVERSAL_PIPE.get().defaultBlockState(),
                                    Direction.UP,
                                    3);
                            // Three specialized branches splitting out cleanly from (3,1,2)
                            b.placeBlock(3, 1, 1, PipeFeature.ITEM_PIPE.get().defaultBlockState());
                            b.placeBlock(
                                    4,
                                    1,
                                    1,
                                    Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
                            b.placeBlock(3, 1, 3, PipeFeature.FLUID_PIPE.get().defaultBlockState());
                            b.placeBlock(
                                    4,
                                    1,
                                    3,
                                    FluidFeature.DRAWER_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(FluidDrawerBlock.FACING, Direction.SOUTH));
                            b.placeBlock(4, 1, 2, PipeFeature.ENERGY_PIPE.get().defaultBlockState());
                            b.placeBlock(5, 1, 2, EnergyCellFeature.BLOCK.get().defaultBlockState());
                            b.idle(16);

                            b.highlight(3, 1, 2, ACCENT_GOLD, 76);
                            b.moveItemPath(
                                    new ItemStack(Items.IRON_INGOT),
                                    48,
                                    pt(0.5, 2.12, 2.5),
                                    pt(0.5, 2.48, 2.5),
                                    pt(3.5, 2.48, 2.5),
                                    pt(3.5, 2.48, 1.5),
                                    pt(4.5, 2.48, 1.5),
                                    pt(4.5, 2.12, 1.5));
                            b.moveItemPathDelayed(
                                    18,
                                    new ItemStack(Items.WATER_BUCKET),
                                    48,
                                    pt(1.5, 2.12, 3.5),
                                    pt(1.5, 2.48, 3.5),
                                    pt(1.5, 2.48, 2.5),
                                    pt(3.5, 2.48, 2.5),
                                    pt(3.5, 2.48, 3.5),
                                    pt(4.5, 2.48, 3.5),
                                    pt(4.5, 2.12, 3.5));
                            b.beam(1.5, 1.65, 1.5, 1.5, 1.65, 2.5, ACCENT_GOLD, 76, true);
                            b.beam(1.5, 1.65, 2.5, 5.5, 1.65, 2.5, ACCENT_GOLD, 76, true);
                            b.beam(1.5, 1.65, 3.5, 1.5, 1.65, 2.5, ACCENT_BLUE, 76, true);
                            b.beam(1.5, 1.65, 2.5, 3.5, 1.65, 2.5, ACCENT_BLUE, 76, true);
                            b.beam(3.5, 1.65, 2.5, 3.5, 1.65, 3.5, ACCENT_BLUE, 76, true);
                            b.beam(3.5, 1.65, 3.5, 4.5, 1.65, 3.5, ACCENT_BLUE, 76, true);
                            b.text(
                                    76,
                                    3.5,
                                    2.2,
                                    2.5,
                                    ACCENT_GOLD,
                                    "1. Развилка по типам труб",
                                    "Универсальная труба стыкуется со всеми 7 типами: предметы уходят в Предметную,"
                                            + " жидкость — в Жидкостную, а FE — по Энерготрубе.");
                            b.idle(80);

                            b.chapter("Усиление касанием к сети");
                            b.placeBlock(2, 1, 1, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(
                                    2,
                                    1,
                                    0,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.idle(12);
                            b.highlight(2, 1, 1, ACCENT_CYAN, 74);
                            b.beam(2.5, 1.88, 0.5, 2.5, 1.65, 2.5, ACCENT_CYAN, 74, true);
                            b.particles(2.5, 2.0, 2.5, ACCENT_GOLD, 8, 72, 0.4f);
                            b.text(
                                    76,
                                    2.5,
                                    2.1,
                                    1.5,
                                    ACCENT_CYAN,
                                    "2. Сигнал прокачки от сети",
                                    "Коснитесь Сетевым кабелем в одной точке — вся ветка труб получит скорость,"
                                            + " стаки, Втягивание и приоритеты из Контроллера (расход FE растёт с"
                                            + " уровнем улучшений).");
                            b.rotateCamera(24.0f, 0.0f, 70);
                            b.idle(80);
                        });

        PonderScene matterProjectorScene =
                new PonderScene(
                        "matter_projector",
                        "Проектор материи и 3D-шаблонирование",
                        "Захват чертежей Пустым чертежом, размножение шаблона по 3 осям и сборка из сети",
                        new ItemStack(SchematicFeature.PROJECTOR_ITEM.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.8, 2.5);
                            b.chapter("1. Сканирование и выбор .nbt");
                            // Original decorative pillar/arch module to scan
                            b.placeBlock(5, 1, 1, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
                            b.placeBlock(5, 2, 1, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
                            b.placeBlock(5, 3, 1, Blocks.SEA_LANTERN.defaultBlockState());
                            b.idle(12);
                            b.highlight(5, 1, 1, ACCENT_CYAN, 74);
                            b.highlight(5, 2, 1, ACCENT_CYAN, 74);
                            b.highlight(5, 3, 1, ACCENT_CYAN, 74);
                            b.text(
                                    74,
                                    5.5,
                                    2.6,
                                    1.5,
                                    ACCENT_CYAN,
                                    "Пустой чертёж",
                                    "ЛКМ и ПКМ выделяют углы постройки, Ctrl+Колесо двигает грани, а ПКМ в воздух"
                                            + " сохраняет .nbt и сразу записывает готовый Чертёж.");
                            b.idle(78);

                            b.chapter("2. Сеть и Проектор материи");
                            b.placeBlock(
                                    1,
                                    1,
                                    3,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    BulkStorageFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(BulkStorageBlock.FACING, Direction.SOUTH));
                            b.placeBlock(2, 1, 3, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(
                                    3,
                                    1,
                                    3,
                                    SchematicFeature.PROJECTOR_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(MatterProjectorBlock.FACING, Direction.SOUTH)
                                            .setValue(MatterProjectorBlock.ACTIVE, true));
                            b.idle(12);
                            b.highlight(3, 1, 3, ACCENT_CYAN, 68);
                            b.text(
                                    68,
                                    3.5,
                                    2.0,
                                    3.5,
                                    ACCENT_CYAN,
                                    "Проектор материи",
                                    "Подключите к сети, вставьте Чертёж (или выберите .nbt прямо в интерфейсе) и"
                                            + " нажмите Пуск — ресурсы и FE берутся прямо из сети.");
                            b.idle(72);

                            b.chapter("3. 3D-шаблонирование и материализация");
                            b.text(
                                    86,
                                    3.5,
                                    2.8,
                                    1.5,
                                    ACCENT_GOLD,
                                    "Повтор по 3 осям",
                                    "С улучшением «Масштаб шаблонирования» в Контроллере можно продлевать чертёж"
                                            + " по ±X, ±Y, ±Z (Ctrl+Колесо в мире) и строить длинные стены за один"
                                            + " запуск!");
                            // Tile copy #2 at x=3, z=1
                            b.beam(3.5, 1.95, 3.5, 3.5, 1.5, 1.5, ACCENT_CYAN, 18, true);
                            b.particles(3.5, 1.5, 1.5, ACCENT_CYAN, 8, 16, 0.35f);
                            b.placeBlock(3, 1, 1, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
                            b.idle(14);
                            b.beam(3.5, 1.95, 3.5, 3.5, 2.5, 1.5, ACCENT_CYAN, 18, true);
                            b.placeBlock(3, 2, 1, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
                            b.idle(14);
                            b.beam(3.5, 1.95, 3.5, 3.5, 3.5, 1.5, ACCENT_CYAN, 18, true);
                            b.placeBlock(3, 3, 1, Blocks.SEA_LANTERN.defaultBlockState());
                            b.idle(16);
                            // Tile copy #3 at x=1, z=1
                            b.beam(3.5, 1.95, 3.5, 1.5, 1.5, 1.5, ACCENT_CYAN, 18, true);
                            b.particles(1.5, 1.5, 1.5, ACCENT_CYAN, 8, 16, 0.35f);
                            b.placeBlock(1, 1, 1, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
                            b.idle(14);
                            b.beam(3.5, 1.95, 3.5, 1.5, 2.5, 1.5, ACCENT_CYAN, 18, true);
                            b.placeBlock(1, 2, 1, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
                            b.idle(14);
                            b.beam(3.5, 1.95, 3.5, 1.5, 3.5, 1.5, ACCENT_CYAN, 18, true);
                            b.placeBlock(1, 3, 1, Blocks.SEA_LANTERN.defaultBlockState());
                            b.rotateCamera(28.0f, 0.0f, 64);
                            b.idle(68);
                        });

        PonderScene touchCommandCenterScene =
                new PonderScene(
                        "touch_command_center",
                        "Командный центр и Логический маяк",
                        "Сенсорные кнопки прямо на стене монитора и управление сигналами",
                        new ItemStack(RedstoneFeature.ITEM.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.5, 2.5);
                            b.chapter("1. Сенсорные кнопки на Мониторе");
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeLine(2, 1, 2, 5, 1, 2, ModBlocks.CABLE.get().defaultBlockState(), Direction.UP, 3);
                            b.placeBlock(
                                    2,
                                    1,
                                    3,
                                    MonitorFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(MonitorBlock.FACING, Direction.SOUTH));
                            b.placeBlock(
                                    3,
                                    1,
                                    3,
                                    MonitorFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(MonitorBlock.FACING, Direction.SOUTH));
                            b.idle(12);
                            b.highlight(2, 1, 3, ACCENT_CYAN, 64);
                            b.highlight(3, 1, 3, ACCENT_CYAN, 64);
                            b.text(
                                    68,
                                    3.0,
                                    2.0,
                                    3.5,
                                    ACCENT_CYAN,
                                    "Пульт на стене",
                                    "Добавьте на Монитор строки из вкладки «Кнопки» (или пресет «Пульт»). ПКМ по"
                                            + " кнопке на экране сразу выполняет действие, а Shift+ПКМ открывает"
                                            + " настройки.");
                            b.idle(72);

                            b.chapter("2. Логический маяк");
                            b.placeBlock(5, 1, 3, Blocks.REDSTONE_LAMP.defaultBlockState());
                            b.placeBlock(
                                    5,
                                    2,
                                    3,
                                    RedstoneFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(RedstoneBeaconBlock.FACING, Direction.DOWN)
                                            .setValue(RedstoneBeaconBlock.POWERED, false));
                            b.placeBlock(5, 2, 2, ModBlocks.CABLE.get().defaultBlockState());
                            b.idle(14);
                            b.highlight(5, 2, 3, ACCENT_RED, 56);
                            b.text(
                                    64,
                                    5.5,
                                    2.6,
                                    3.5,
                                    ACCENT_RED,
                                    "Ручной и авто-режимы",
                                    "Вручную управляется каналом с Монитора (переключатель/импульс), а в авто-режимах"
                                            + " сам следит за ресурсами, энергией % с гистерезисом, крафтом или"
                                            + " игроками рядом.");
                            b.idle(68);

                            b.chapter("3. Мгновенный отклик по сети");
                            b.beam(3.0, 1.5, 3.0, 5.5, 2.3, 3.5, ACCENT_RED, 42, true);
                            b.swapBlock(
                                    5,
                                    2,
                                    3,
                                    RedstoneFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(RedstoneBeaconBlock.FACING, Direction.DOWN)
                                            .setValue(RedstoneBeaconBlock.POWERED, true));
                            b.swapBlock(
                                    5,
                                    1,
                                    3,
                                    Blocks.REDSTONE_LAMP
                                            .defaultBlockState()
                                            .setValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT, true));
                            b.particles(5.5, 2.5, 3.5, ACCENT_RED, 10, 32, 0.45f);
                            b.text(
                                    68,
                                    4.0,
                                    2.2,
                                    3.0,
                                    ACCENT_GOLD,
                                    "Управление базой в 1 клик",
                                    "С экрана Монитора можно также ставить на паузу синтезаторы, конденсаторы и"
                                            + " проекторы, переключать шлюзы и мгновенно заказывать автокрафт!");
                            b.rotateCamera(24.0f, 0.0f, 64);
                            b.idle(70);
                        });

        // Register scenes per primary/related item (first registered scene opens by default!)
        PonderRegistry.register(
                controllerBasics, ModBlocks.CONTROLLER.get(), ModBlocks.CABLE.get(), CreativeEnergyFeature.ITEM.get());
        PonderRegistry.register(controllerUpgrades, ModBlocks.CONTROLLER.get());
        PonderRegistry.register(storageBusScene, ModBlocks.STORAGE_BUS.get());
        PonderRegistry.register(importBusScene, ModBlocks.IMPORT_BUS.get());
        PonderRegistry.register(exportBusScene, ModBlocks.EXPORT_BUS.get());

        PonderRegistry.register(interfaceScene, ModBlocks.INTERFACE.get());
        PonderRegistry.register(gatewayScene, GatewayFeature.ITEM.get());
        PonderRegistry.register(
                wirelessRelayScene, ModBlocks.WIRELESS_TRANSCEIVER.get(), ModItems.NETWORK_LINKER.get());
        PonderRegistry.register(
                dimensionalRelayScene, ModBlocks.DIMENSIONAL_TRANSCEIVER.get(), ModItems.NETWORK_LINKER.get());
        PonderRegistry.register(gridAndWirelessScene, ModBlocks.GRID.get(), ModItems.WIRELESS_TERMINAL.get());
        PonderRegistry.register(monitorScene, MonitorFeature.ITEM.get());
        PonderRegistry.register(touchCommandCenterScene, RedstoneFeature.ITEM.get(), MonitorFeature.ITEM.get());
        PonderRegistry.register(anchorScene, AnchorFeature.ITEM.get());
        PonderRegistry.register(
                logisticPipesScene,
                PipeFeature.ITEM_PIPE_ITEM.get(),
                PipeFeature.FLUID_PIPE_ITEM.get(),
                PipeFeature.ENERGY_PIPE_ITEM.get(),
                PipeFeature.GAS_PIPE_ITEM.get(),
                PipeFeature.XP_PIPE_ITEM.get(),
                PipeFeature.SOURCE_PIPE_ITEM.get(),
                PipeFeature.SOUL_PIPE_ITEM.get(),
                PipeFeature.WRENCH.get());
        PonderRegistry.register(universalPipeSplitScene, PipeFeature.UNIVERSAL_ITEM.get());
        PonderScene spawnControlScene =
                new PonderScene(
                        "spawn_control",
                        "Подавитель спавна и Модулятор спавнера",
                        "Запрет естественного спавна без света и феромонное управление рассадниками",
                        new ItemStack(SpawnControlFeature.MODULATOR_ITEM.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.5, 2.5);
                            b.chapter("1. Подавитель спавна");
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeLine(2, 1, 2, 5, 1, 2, ModBlocks.CABLE.get().defaultBlockState(), Direction.UP, 3);
                            b.placeBlock(
                                    2,
                                    2,
                                    2,
                                    SpawnControlFeature.SUPPRESSOR_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(SpawnSuppressorBlock.ACTIVE, true));
                            b.highlight(2, 2, 2, ACCENT_PURPLE, 60);
                            b.text(
                                    64,
                                    2.5,
                                    3.0,
                                    2.5,
                                    ACCENT_PURPLE,
                                    "Защита без факелов",
                                    "Подавитель спавна блокирует естественное появление мобов в радиусе 16–128 блоков"
                                            + " за FE/т, не ставя источники света.");
                            b.idle(68);

                            b.chapter("2. Феромонный модулятор");
                            b.placeBlock(5, 2, 3, Blocks.SPAWNER.defaultBlockState());
                            b.placeBlock(
                                    5,
                                    2,
                                    2,
                                    SpawnControlFeature.MODULATOR_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(SpawnerModulatorBlock.FACING, Direction.SOUTH)
                                            .setValue(SpawnerModulatorBlock.ACTIVE, true));
                            b.highlight(5, 2, 2, ACCENT_GREEN, 68);
                            b.text(
                                    72,
                                    5.5,
                                    3.0,
                                    2.8,
                                    ACCENT_GREEN,
                                    "Расходники за параметры",
                                    "Закрепите на грани спавнера: Сахар ускоряет цикл, Гнилая плоть увеличивает стаю,"
                                            + " XP/Жемчуг отключает ИИ, Паучий глаз снижает HP до 1❤.");
                            b.idle(76);
                        });

        PonderRegistry.register(
                spawnControlScene, SpawnControlFeature.SUPPRESSOR_ITEM.get(), SpawnControlFeature.MODULATOR_ITEM.get());

        PonderScene quantumCapsuleScene =
                new PonderScene(
                        "quantum_capsule",
                        "Квантовая капсула",
                        "3 тира (3×3×3, 9×9×9, 15×15×15) с переносом сундуков, спавнеров и рамок портала Энда",
                        new ItemStack(CapsuleFeature.CAPSULE_ITEM.get()),
                        7,
                        7,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.5, 3.5);
                            b.chapter("1. Зажать ПКМ → потянуть рамку");
                            b.placeBlock(3, 1, 3, Blocks.SPAWNER.defaultBlockState());
                            b.placeBlock(2, 1, 3, Blocks.CHEST.defaultBlockState());
                            b.placeBlock(4, 1, 3, Blocks.END_PORTAL_FRAME.defaultBlockState());
                            b.highlight(3, 1, 3, ACCENT_CYAN, 66);
                            b.text(
                                    70,
                                    3.5,
                                    2.5,
                                    3.5,
                                    ACCENT_CYAN,
                                    "Drag-выделение + Shift+ПКМ",
                                    "Зажмите ПКМ на первом блоке, отведите взгляд (в воздух или на другой блок) и"
                                            + " отпустите — рамка зафиксируется. Shift+ПКМ заберёт постройку.");
                            b.idle(74);

                            b.chapter("2. 3D-предпросмотр в инвентаре");
                            b.highlight(3, 1, 3, ACCENT_PURPLE, 66);
                            b.text(
                                    70,
                                    3.5,
                                    2.5,
                                    3.5,
                                    ACCENT_PURPLE,
                                    "Удерживайте [W] в инвентаре",
                                    "Наведите на заполненную капсулу в инвентаре или терминале и удерживайте [W] —"
                                            + " откроется GPU 3D-просмотрщик с вращением и срезом Y.");
                            b.idle(74);
                        });

        PonderRegistry.register(
                quantumCapsuleScene,
                CapsuleFeature.CAPSULE_SMALL.get(),
                CapsuleFeature.CAPSULE_ITEM.get(),
                CapsuleFeature.CAPSULE_LARGE.get());

        PonderScene quantumPadScene =
                new PonderScene(
                        "quantum_pad",
                        "Квантовые врата 1:1 и Возвратный телепорт",
                        "Парные плиты телепортации по стоянию 2с и личный предмет возврата за FE",
                        new ItemStack(TeleportFeature.PAD_ITEM.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.5, 2.5);
                            b.chapter("1. Связь 1 к 1 через Связыватель");
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeLine(2, 1, 2, 5, 1, 2, ModBlocks.CABLE.get().defaultBlockState(), Direction.UP, 3);
                            b.placeBlock(
                                    2,
                                    2,
                                    2,
                                    TeleportFeature.PAD_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(QuantumPadBlock.ACTIVE, true));
                            b.placeBlock(
                                    5,
                                    2,
                                    2,
                                    TeleportFeature.PAD_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(QuantumPadBlock.ACTIVE, true));
                            b.beam(2.5, 2.25, 2.5, 5.5, 2.25, 2.5, ACCENT_CYAN, 70, true);
                            b.text(
                                    70,
                                    3.5,
                                    3.0,
                                    2.5,
                                    ACCENT_CYAN,
                                    "Встаньте на 2 секунды",
                                    "Свяжите две плиты Сетевым связывателем. Встаньте на плиту на 2 секунды — вас"
                                            + " перенесёт на парную плиту за FE сети.");
                            b.idle(74);

                            b.chapter("2. Возвратный телепорт (FE)");
                            b.highlight(2, 2, 2, ACCENT_PURPLE, 64);
                            b.text(
                                    68,
                                    2.5,
                                    3.0,
                                    2.5,
                                    ACCENT_PURPLE,
                                    "Одиночная привязка домой",
                                    "Нажмите Shift+ПКМ Возвратным телепортом по плите на базе, чтобы привязать и"
                                            + " зарядить его. Удержание ПКМ 2с вернёт домой откуда угодно.");
                            b.idle(72);
                        });
        PonderRegistry.register(quantumPadScene, TeleportFeature.PAD_ITEM.get(), TeleportFeature.RETURN_ITEM.get());

        PonderScene potionDiffuserScene =
                new PonderScene(
                        "potion_diffuser",
                        "Алхимический диффузор зелий",
                        "Экономно распыляет до 4 зелий из сети (×6 длительность) и возвращает пустые пузырьки",
                        new ItemStack(PotionFeature.ITEM.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.5, 2.5);
                            b.chapter("Аура из зелий сети");
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeLine(2, 1, 2, 4, 1, 2, ModBlocks.CABLE.get().defaultBlockState(), Direction.UP, 3);
                            b.placeBlock(
                                    4,
                                    2,
                                    2,
                                    PotionFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(PotionDiffuserBlock.ACTIVE, true));
                            b.highlight(4, 2, 2, ACCENT_PURPLE, 70);
                            b.text(
                                    74,
                                    4.5,
                                    3.0,
                                    2.5,
                                    ACCENT_PURPLE,
                                    "×6 к длительности зелий",
                                    "Кликните зельями по 4 каналам в меню. Диффузор тянет зелья из сети, возвращает"
                                            + " пустые бутылки и не тратит заряд, когда никого нет рядом.");
                            b.idle(78);
                        });
        PonderRegistry.register(potionDiffuserScene, PotionFeature.ITEM.get());

        PonderScene automationTrioScene =
                new PonderScene(
                        "automation_trio",
                        "Трио автоматизации: Ускоритель, Монтаж, Демонтаж",
                        "Направленные сетевые узлы для автоматических ферм и производственных линий",
                        new ItemStack(AutomationFeature.TICK_ACCELERATOR_ITEM.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.5, 2.5);
                            b.chapter("Цикл автоматической фермы");
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeLine(2, 1, 2, 5, 1, 2, ModBlocks.CABLE.get().defaultBlockState(), Direction.UP, 3);
                            b.placeBlock(3, 1, 3, Blocks.FARMLAND.defaultBlockState());
                            b.placeBlock(3, 2, 3, Blocks.WHEAT.defaultBlockState());
                            b.placeBlock(
                                    3,
                                    2,
                                    2,
                                    AutomationFeature.TICK_ACCELERATOR_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(TickAcceleratorBlock.FACING, Direction.SOUTH)
                                            .setValue(TickAcceleratorBlock.ACTIVE, true));
                            b.placeBlock(
                                    2,
                                    2,
                                    3,
                                    AutomationFeature.BLOCK_PLACER_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(BlockPlacerBlock.FACING, Direction.EAST));
                            b.placeBlock(
                                    4,
                                    2,
                                    3,
                                    AutomationFeature.BLOCK_BREAKER_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(BlockBreakerBlock.FACING, Direction.WEST));
                            b.highlight(3, 2, 2, ACCENT_GOLD, 65);
                            b.text(
                                    70,
                                    3.5,
                                    3.0,
                                    2.5,
                                    ACCENT_GOLD,
                                    "Ускорение · Сбор · Посадка",
                                    "Ускоритель тиков разгоняет культуру или машину до ×8, Демонтажный узел собирает"
                                            + " только зрелый урожай прямо в сеть, а Монтажный узел сажает семена"
                                            + " обратно.");
                            b.idle(76);
                        });
        PonderRegistry.register(
                automationTrioScene,
                AutomationFeature.TICK_ACCELERATOR_ITEM.get(),
                AutomationFeature.BLOCK_PLACER_ITEM.get(),
                AutomationFeature.BLOCK_BREAKER_ITEM.get());

        PonderScene spatialQuarryScene =
                new PonderScene(
                        "spatial_quarry",
                        "Квантовый бур и полевая связь (Ctrl+ПКМ)",
                        "Чистая добыча руд с замещением камнем/сланцевым камнем и 1-клик связь через связыватель",
                        new ItemStack(QuarryFeature.ITEM.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.5, 2.5);
                            b.chapter("Полевая связь за 1 клик");
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeBlock(2, 1, 2, ModBlocks.WIRELESS_TRANSCEIVER.get().defaultBlockState());
                            b.placeBlock(
                                    5,
                                    1,
                                    2,
                                    QuarryFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(SpatialQuarryBlock.ACTIVE, true));
                            b.beam(2.5, 1.5, 2.5, 5.5, 1.5, 2.5, ACCENT_CYAN, 70, true);
                            b.highlight(5, 1, 2, ACCENT_CYAN, 70);
                            b.text(
                                    74,
                                    3.8,
                                    2.8,
                                    2.5,
                                    ACCENT_CYAN,
                                    "Ctrl+ПКМ по ретранслятору → ПКМ по буру",
                                    "Запомните домашний ретранслятор в Сетевом связывателе (Ctrl+ПКМ), затем кликните"
                                            + " по Квантовому буру или Проектору материи: чистая добыча заменяет руду"
                                            + " на камень без дыр в ландшафте!");
                            b.idle(78);
                        });
        PonderRegistry.register(spatialQuarryScene, QuarryFeature.ITEM.get());
        PonderRegistry.register(
                matterProjectorScene,
                SchematicFeature.PROJECTOR_ITEM.get(),
                SchematicFeature.BLANK_BLUEPRINT.get(),
                SchematicFeature.BLUEPRINT.get());

        PonderRegistry.registerGroup(
                "Ядро и инфраструктура сети",
                ACCENT_GOLD,
                ModBlocks.CONTROLLER.get(),
                ModBlocks.CABLE.get(),
                ModBlocks.GRID.get(),
                ModItems.WIRELESS_TERMINAL.get(),
                MonitorFeature.ITEM.get(),
                RedstoneFeature.ITEM.get(),
                SpawnControlFeature.SUPPRESSOR_ITEM.get(),
                SpawnControlFeature.MODULATOR_ITEM.get(),
                AnchorFeature.ITEM.get(),
                SchematicFeature.PROJECTOR_ITEM.get(),
                SchematicFeature.BLANK_BLUEPRINT.get(),
                SchematicFeature.BLUEPRINT.get(),
                CapsuleFeature.CAPSULE_SMALL.get(),
                CapsuleFeature.CAPSULE_ITEM.get(),
                CapsuleFeature.CAPSULE_LARGE.get(),
                TeleportFeature.PAD_ITEM.get(),
                TeleportFeature.RETURN_ITEM.get(),
                PotionFeature.ITEM.get(),
                AutomationFeature.TICK_ACCELERATOR_ITEM.get(),
                AutomationFeature.BLOCK_PLACER_ITEM.get(),
                AutomationFeature.BLOCK_BREAKER_ITEM.get(),
                QuarryFeature.ITEM.get());
        PonderRegistry.registerGroup(
                "Шины, маршрутизация и связь",
                ACCENT_CYAN,
                ModBlocks.STORAGE_BUS.get(),
                ModBlocks.IMPORT_BUS.get(),
                ModBlocks.EXPORT_BUS.get(),
                ModBlocks.INTERFACE.get(),
                GatewayFeature.ITEM.get(),
                ModBlocks.WIRELESS_TRANSCEIVER.get(),
                ModBlocks.DIMENSIONAL_TRANSCEIVER.get(),
                ModItems.NETWORK_LINKER.get());
        PonderRegistry.registerGroup(
                "Автономные логистические трубы",
                ACCENT_ORANGE,
                PipeFeature.WRENCH.get(),
                PipeFeature.ITEM_PIPE_ITEM.get(),
                PipeFeature.FLUID_PIPE_ITEM.get(),
                PipeFeature.ENERGY_PIPE_ITEM.get(),
                PipeFeature.GAS_PIPE_ITEM.get(),
                PipeFeature.XP_PIPE_ITEM.get(),
                PipeFeature.SOURCE_PIPE_ITEM.get(),
                PipeFeature.SOUL_PIPE_ITEM.get(),
                PipeFeature.UNIVERSAL_ITEM.get());
    }
}
