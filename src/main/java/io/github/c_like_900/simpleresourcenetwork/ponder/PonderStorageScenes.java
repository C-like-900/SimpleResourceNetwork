package io.github.c_like_900.simpleresourcenetwork.ponder;

import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.ACCENT_BLUE;
import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.ACCENT_CYAN;
import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.ACCENT_GOLD;
import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.ACCENT_GREEN;
import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.ACCENT_ORANGE;
import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.ACCENT_PURPLE;
import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.pt;

import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterCondenserBlock;
import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterFeature;
import io.github.c_like_900.simpleresourcenetwork.block.ControllerBlock;
import io.github.c_like_900.simpleresourcenetwork.block.ImportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.block.StorageDrawerBlock;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.DeconstructorFeature;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.QuantumDeconstructorBlock;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellFeature;
import io.github.c_like_900.simpleresourcenetwork.essence.EssenceFeature;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskFeature;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidDrawerBlock;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFeature;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidVaultBlock;
import io.github.c_like_900.simpleresourcenetwork.gas.GasDrawerBlock;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFeature;
import io.github.c_like_900.simpleresourcenetwork.gas.GasVaultBlock;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorFeature;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageBlock;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Ponder storyboards for antimatter/synthesis machines and all native item, fluid, gas, energy, XP, and essence
 * storages.
 */
final class PonderStorageScenes {
    private PonderStorageScenes() {}

    static void register() {
        PonderScene condenserScene =
                new PonderScene(
                        "antimatter_condenser",
                        "Конденсатор антиматерии",
                        "Переработка избыточных предметов в антиматерию",
                        new ItemStack(AntimatterFeature.ITEM.get()),
                        5,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(2.5, 1.6, 2.5);
                            b.chapter("Загрузка лишних ресурсов");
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
                                    3,
                                    1,
                                    2,
                                    AntimatterFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(AntimatterCondenserBlock.FACING, Direction.SOUTH));
                            b.idle(14);
                            b.highlight(3, 1, 2, ACCENT_PURPLE, 68);
                            b.moveItem(new ItemStack(Items.COBBLESTONE), 3.5, 3.25, 2.5, 3.5, 2.14, 2.5, 26);
                            b.moveItemDelayed(22, new ItemStack(Items.DIRT), 3.5, 3.25, 2.5, 3.5, 2.14, 2.5, 26);
                            b.particles(3.5, 2.0, 2.5, ACCENT_PURPLE, 10, 74, 0.45f);
                            b.text(
                                    70,
                                    3.5,
                                    2.0,
                                    2.5,
                                    ACCENT_PURPLE,
                                    "Утилизация в антиматерию",
                                    "Подавайте любые лишние предметы в Конденсатор — за энергию сети он сжимает их в"
                                            + " Антиматерию.");
                            b.idle(76);

                            b.chapter("Получение антиматерии");
                            b.floatingItem(
                                    new ItemStack(AntimatterFeature.ANTIMATTER.get()), 3.5, 2.58, 2.5, 62, 0.55f);
                            b.beam(3.5, 1.88, 2.5, 1.5, 1.88, 2.5, ACCENT_PURPLE, 62, true);
                            b.text(
                                    64,
                                    3.5,
                                    2.5,
                                    2.5,
                                    ACCENT_GOLD,
                                    "Топливо для синтеза",
                                    "Антиматерия нужна для Синтезатора материи и старших уровней прокачки. Скорость и"
                                            + " выход улучшаются в контроллере.");
                            b.idle(68);
                        });

        PonderScene synthesizerScene =
                new PonderScene(
                        "matter_synthesizer",
                        "Синтезатор материи",
                        "Изучение ресурса и синтез копий из энергии FE в свой слот",
                        new ItemStack(GeneratorFeature.ITEM.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.6, 2.5);
                            b.chapter("Образец и обучение");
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
                                    3,
                                    1,
                                    2,
                                    GeneratorFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(MatterSynthesizerBlock.FACING, Direction.SOUTH));
                            b.idle(14);
                            b.highlight(3, 1, 2, ACCENT_PURPLE, 68);
                            b.floatingItem(new ItemStack(Items.DIAMOND), 3.5, 2.52, 2.5, 150, 0.52f);
                            b.beam(1.5, 1.88, 2.5, 3.5, 1.88, 2.5, ACCENT_GOLD, 180, true);
                            b.text(
                                    72,
                                    3.5,
                                    2.2,
                                    2.5,
                                    ACCENT_PURPLE,
                                    "1. Изучение образца",
                                    "Укажите предмет в призрачный слот и внесите вклад вручную или кнопкой «Внести из"
                                            + " сети», чтобы навсегда открыть синтез.");
                            b.idle(76);

                            b.chapter("Свой буфер до 64 шт.");
                            b.swapBlock(
                                    3,
                                    1,
                                    2,
                                    GeneratorFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(MatterSynthesizerBlock.FACING, Direction.SOUTH)
                                            .setValue(MatterSynthesizerBlock.LIT, true));
                            b.highlight(3, 1, 2, ACCENT_GOLD, 68);
                            b.particles(3.5, 2.1, 2.5, ACCENT_PURPLE, 10, 74, 0.5f);
                            b.text(
                                    70,
                                    3.5,
                                    2.2,
                                    2.5,
                                    ACCENT_GOLD,
                                    "2. Выходной слот до 64",
                                    "Синтезатор тратит FE и заполняет только свой слот выхода до 1 стака, после чего"
                                            + " останавливается — в сеть сам ничего не выгружает.");
                            b.idle(76);

                            b.chapter("Автовыгрузка по желанию");
                            b.placeBlock(
                                    1,
                                    1,
                                    1,
                                    BulkStorageFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(BulkStorageBlock.FACING, Direction.SOUTH));
                            b.placeLine(2, 1, 1, 5, 1, 1, ModBlocks.CABLE.get().defaultBlockState(), Direction.UP, 2);
                            b.placeBlock(5, 1, 2, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(
                                    4,
                                    1,
                                    2,
                                    ModBlocks.IMPORT_BUS
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ImportBusBlock.FACING, Direction.WEST));
                            b.idle(12);
                            b.highlight(4, 1, 2, ACCENT_CYAN, 70);
                            b.beam(4.5, 1.88, 2.5, 1.5, 1.88, 1.5, ACCENT_CYAN, 70, true);
                            b.moveItemPath(
                                    new ItemStack(Items.DIAMOND),
                                    52,
                                    pt(3.5, 2.12, 2.5),
                                    pt(3.5, 2.48, 2.5),
                                    pt(5.5, 2.48, 2.5),
                                    pt(5.5, 2.48, 1.5),
                                    pt(1.5, 2.48, 1.5),
                                    pt(1.5, 2.12, 1.5));
                            b.text(
                                    72,
                                    4.5,
                                    2.0,
                                    2.5,
                                    ACCENT_CYAN,
                                    "3. Забор в сеть",
                                    "Забирайте предметы вручную или поставьте Шину импорта сбоку/снизу (или воронку),"
                                            + " чтобы автоматически отправлять их в хранилище.");
                            b.rotateCamera(24.0f, 0.0f, 68);
                            b.idle(76);
                        });

        PonderScene drawerAndBulkScene =
                new PonderScene(
                        "storage_drawer_and_bulk",
                        "Ресурсный ящик и Объёмное хранилище",
                        "Глубокое хранение предметов напрямую по кабелю или через шину",
                        new ItemStack(ModBlocks.STORAGE_DRAWER.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.5, 2.5);
                            b.chapter("Два типа хранилищ");
                            b.placeBlock(
                                    3,
                                    1,
                                    1,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeLine(1, 1, 2, 5, 1, 2, ModBlocks.CABLE.get().defaultBlockState(), Direction.UP, 3);
                            b.placeBlock(
                                    2,
                                    1,
                                    3,
                                    ModBlocks.STORAGE_DRAWER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(StorageDrawerBlock.FACING, Direction.SOUTH));
                            b.placeBlock(
                                    4,
                                    1,
                                    3,
                                    BulkStorageFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(BulkStorageBlock.FACING, Direction.SOUTH));
                            b.idle(16);
                            b.highlight(2, 1, 3, ACCENT_ORANGE, 66);
                            b.text(
                                    68,
                                    2.5,
                                    1.9,
                                    3.5,
                                    ACCENT_ORANGE,
                                    "Ресурсный ящик",
                                    "Хранит миллионы копий одного предмета с плоским 2D-экраном. Вместимость и"
                                            + " энергосбережение растут в контроллере.");
                            b.idle(74);

                            b.chapter("Объёмное хранилище и совместимость");
                            b.highlight(4, 1, 3, ACCENT_GOLD, 68);
                            b.placeBlock(6, 1, 2, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(6, 1, 3, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(
                                    5,
                                    1,
                                    3,
                                    ModBlocks.STORAGE_BUS
                                            .get()
                                            .defaultBlockState()
                                            .setValue(StorageBusBlock.FACING, Direction.WEST));
                            b.text(
                                    70,
                                    4.5,
                                    1.9,
                                    3.5,
                                    ACCENT_GOLD,
                                    "До 54 ячеек + гибкое подключение",
                                    "Объёмное хранилище держит десятки разных предметов. Оба блока работают и напрямую"
                                            + " по кабелю, и через Шину хранения.");
                            b.idle(76);
                        });

        PonderScene fluidStorageScene =
                new PonderScene(
                        "fluid_storage",
                        "Жидкости: Резервуар и Гидрохранилище",
                        "Хранение одной или множества жидкостей прямо в сети",
                        new ItemStack(FluidFeature.DRAWER_ITEM.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.5, 2.5);
                            b.chapter("Резервуар и Гидрохранилище");
                            b.placeBlock(
                                    3,
                                    1,
                                    1,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeLine(2, 1, 2, 4, 1, 2, ModBlocks.CABLE.get().defaultBlockState(), Direction.UP, 3);
                            b.placeBlock(
                                    2,
                                    1,
                                    3,
                                    FluidFeature.DRAWER_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(FluidDrawerBlock.FACING, Direction.SOUTH));
                            b.placeBlock(
                                    4,
                                    1,
                                    3,
                                    FluidFeature.VAULT_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(FluidVaultBlock.FACING, Direction.SOUTH));
                            b.idle(16);
                            b.highlight(2, 1, 3, ACCENT_BLUE, 66);
                            b.highlight(4, 1, 3, ACCENT_CYAN, 66);
                            b.moveItem(new ItemStack(Items.WATER_BUCKET), 2.5, 3.15, 3.5, 2.5, 2.14, 3.5, 34);
                            b.moveItemDelayed(26, new ItemStack(Items.LAVA_BUCKET), 4.5, 3.15, 3.5, 4.5, 2.14, 3.5, 34);
                            b.text(
                                    72,
                                    3.5,
                                    2.0,
                                    3.5,
                                    ACCENT_BLUE,
                                    "Жидкости в единой сети",
                                    "Резервуар хранит один вид жидкости, Гидрохранилище — десятки. В Терминале их можно"
                                            + " наливать и сливать вёдрами!");
                            b.idle(78);
                        });

        PonderScene gasStorageScene =
                new PonderScene(
                        "gas_storage",
                        "Газы Mekanism: Газобаллон и Газохранилище",
                        "Сетевое хранение газов и химикатов Mekanism",
                        new ItemStack(GasFeature.DRAWER_ITEM.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.5, 2.5);
                            b.chapter("Газобаллон и Газохранилище");
                            b.placeBlock(
                                    3,
                                    1,
                                    1,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeLine(2, 1, 2, 4, 1, 2, ModBlocks.CABLE.get().defaultBlockState(), Direction.UP, 3);
                            b.placeBlock(
                                    2,
                                    1,
                                    3,
                                    GasFeature.DRAWER_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(GasDrawerBlock.FACING, Direction.SOUTH));
                            b.placeBlock(
                                    4,
                                    1,
                                    3,
                                    GasFeature.VAULT_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(GasVaultBlock.FACING, Direction.SOUTH));
                            b.idle(16);
                            b.highlight(2, 1, 3, ACCENT_GREEN, 72);
                            b.highlight(4, 1, 3, ACCENT_CYAN, 72);
                            b.particles(2.5, 2.0, 3.5, ACCENT_CYAN, 8, 72, 0.4f);
                            b.particles(4.5, 2.0, 3.5, ACCENT_GREEN, 8, 72, 0.4f);
                            b.text(
                                    76,
                                    3.5,
                                    2.0,
                                    3.5,
                                    ACCENT_CYAN,
                                    "Интеграция с Mekanism",
                                    "Газобаллон хранит один газ с дисплеем, Газохранилище — много ячеек. Запасы видны в"
                                            + " Терминале и на Мониторе.");
                            b.idle(82);
                        });

        PonderScene energyAndXpScene =
                new PonderScene(
                        "energy_and_xp",
                        "Энергоячейка и Обелиск опыта",
                        "Накопление FE со всех сторон и магнит сфер опыта 3×3 → 7×7",
                        new ItemStack(XpObeliskFeature.ITEM.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.5, 2.5);
                            b.chapter("Энергоячейка");
                            b.placeBlock(
                                    3,
                                    1,
                                    1,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeLine(2, 1, 2, 4, 1, 2, ModBlocks.CABLE.get().defaultBlockState(), Direction.UP, 3);
                            b.placeBlock(2, 1, 3, EnergyCellFeature.BLOCK.get().defaultBlockState());
                            b.placeBlock(4, 1, 3, XpObeliskFeature.BLOCK.get().defaultBlockState());
                            b.idle(16);

                            b.highlight(2, 1, 3, ACCENT_GOLD, 66);
                            b.beam(2.5, 1.88, 3.5, 3.5, 1.88, 1.5, ACCENT_GOLD, 68, true);
                            b.text(
                                    68,
                                    2.5,
                                    2.0,
                                    3.5,
                                    ACCENT_GOLD,
                                    "Сетевая батарея FE",
                                    "Энергоячейка принимает энергию со всех сторон и отображается как единый ресурс"
                                            + " «Энергия» в Терминале.");
                            b.idle(74);

                            b.chapter("Обелиск опыта и магнит сфер");
                            b.highlightBox(2.5, 1.0, 1.5, 6.5, 2.3, 5.0, ACCENT_GREEN, 76);
                            b.particles(4.5, 2.0, 3.5, ACCENT_GREEN, 12, 76, 0.9f);
                            b.moveItem(new ItemStack(Items.EXPERIENCE_BOTTLE), 4.5, 3.15, 3.5, 4.5, 2.14, 3.5, 34);
                            b.text(
                                    76,
                                    4.5,
                                    2.1,
                                    3.5,
                                    ACCENT_GREEN,
                                    "Притяжение опыта и пузырьки",
                                    "Обелиск притягивает сферы опыта вокруг себя (радиус 3×3 → 5×5 → 7×7) и наполняет"
                                            + " бутылочки прямо из Терминала.");
                            b.idle(82);
                        });

        PonderScene essenceScene =
                new PonderScene(
                        "essence_storage",
                        "Сосуд истока и Филактерия душ",
                        "Сетевое хранение Истока (Ars Nouveau) и Душ (Industrial Foregoing)",
                        new ItemStack(EssenceFeature.SOURCE_ITEM.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.5, 2.5);
                            b.chapter("Исток и Души в сети");
                            b.placeBlock(
                                    3,
                                    1,
                                    1,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeLine(2, 1, 2, 4, 1, 2, ModBlocks.CABLE.get().defaultBlockState(), Direction.UP, 3);
                            b.placeBlock(2, 1, 3, EssenceFeature.SOURCE_BLOCK.get().defaultBlockState());
                            b.placeBlock(4, 1, 3, EssenceFeature.SOUL_BLOCK.get().defaultBlockState());
                            b.idle(16);
                            b.highlight(2, 1, 3, ACCENT_PURPLE, 76);
                            b.highlight(4, 1, 3, ACCENT_CYAN, 76);
                            b.particles(2.5, 2.0, 3.5, ACCENT_PURPLE, 9, 76, 0.45f);
                            b.particles(4.5, 2.0, 3.5, ACCENT_CYAN, 9, 76, 0.45f);
                            b.text(
                                    78,
                                    3.5,
                                    2.0,
                                    3.5,
                                    ACCENT_PURPLE,
                                    "Отдельные ветки эссенций",
                                    "Сосуд истока и Филактерия душ работают с модами Ars Nouveau и Industrial"
                                            + " Foregoing, отображаются во вкладке «Эссенции» и на Мониторе.");
                            b.idle(84);
                        });

        PonderScene deconstructorScene =
                new PonderScene(
                        "quantum_deconstructor",
                        "Квантовый деконструктор",
                        "Разбор вещей на 25%–50% ресурсов и извлечение XP с чар в Обелиск",
                        new ItemStack(DeconstructorFeature.ITEM.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.5, 2.5);
                            b.chapter("1. Молекулярный разбор в сеть");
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
                                    3,
                                    1,
                                    3,
                                    DeconstructorFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(QuantumDeconstructorBlock.FACING, Direction.SOUTH)
                                            .setValue(QuantumDeconstructorBlock.ACTIVE, false));
                            b.placeBlock(
                                    5,
                                    1,
                                    3,
                                    BulkStorageFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(BulkStorageBlock.FACING, Direction.SOUTH));
                            b.placeBlock(2, 1, 3, XpObeliskFeature.BLOCK.get().defaultBlockState());
                            b.idle(12);
                            b.highlight(3, 1, 3, ACCENT_ORANGE, 66);
                            b.text(
                                    68,
                                    3.5,
                                    2.0,
                                    3.5,
                                    ACCENT_ORANGE,
                                    "Квантовый деконструктор",
                                    "Подавайте броню, инструменты и предметы вручную или трубами. Возвращает 25%–50%"
                                            + " ингредиентов (с учётом прочности) прямо в сеть.");
                            b.idle(72);

                            b.chapter("2. Разбор брони и извлечение XP");
                            b.moveItem(new ItemStack(Items.IRON_CHESTPLATE), 3.5, 3.0, 3.5, 3.5, 2.0, 3.5, 24);
                            b.idle(20);
                            b.swapBlock(
                                    3,
                                    1,
                                    3,
                                    DeconstructorFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(QuantumDeconstructorBlock.FACING, Direction.SOUTH)
                                            .setValue(QuantumDeconstructorBlock.ACTIVE, true));
                            b.particles(3.5, 2.0, 3.5, ACCENT_ORANGE, 10, 44, 0.45f);
                            b.beam(3.5, 1.5, 3.5, 5.5, 1.5, 3.5, ACCENT_CYAN, 48, true);
                            b.moveItem(new ItemStack(Items.IRON_INGOT, 4), 3.5, 2.0, 3.5, 5.5, 2.0, 3.5, 36);
                            b.beam(3.5, 1.5, 3.5, 2.5, 1.8, 3.5, ACCENT_GREEN, 48, true);
                            b.particles(2.5, 2.1, 3.5, ACCENT_GREEN, 8, 40, 0.4f);
                            b.text(
                                    72,
                                    2.5,
                                    2.3,
                                    3.5,
                                    ACCENT_GREEN,
                                    "Опыт с чар → Обелиск",
                                    "С улучшением «Извлечение XP с чар» опыт с зачарованной брони, оружия и книг"
                                            + " автоматически уходит в Обелиск опыта сети!");
                            b.rotateCamera(24.0f, 0.0f, 64);
                            b.idle(76);
                        });

        PonderRegistry.register(condenserScene, AntimatterFeature.ITEM.get(), AntimatterFeature.ANTIMATTER.get());
        PonderRegistry.register(synthesizerScene, GeneratorFeature.ITEM.get());
        PonderRegistry.register(deconstructorScene, DeconstructorFeature.ITEM.get());

        PonderRegistry.register(drawerAndBulkScene, ModBlocks.STORAGE_DRAWER.get(), BulkStorageFeature.ITEM.get());
        PonderRegistry.register(fluidStorageScene, FluidFeature.DRAWER_ITEM.get(), FluidFeature.VAULT_ITEM.get());
        PonderRegistry.register(gasStorageScene, GasFeature.DRAWER_ITEM.get(), GasFeature.VAULT_ITEM.get());
        PonderRegistry.register(energyAndXpScene, EnergyCellFeature.ITEM.get(), XpObeliskFeature.ITEM.get());
        PonderRegistry.register(essenceScene, EssenceFeature.SOURCE_ITEM.get(), EssenceFeature.SOUL_ITEM.get());

        PonderRegistry.registerGroup(
                "Синтез и антиматерия",
                ACCENT_PURPLE,
                AntimatterFeature.ITEM.get(),
                GeneratorFeature.ITEM.get(),
                DeconstructorFeature.ITEM.get());
        PonderRegistry.registerGroup(
                "Хранилища предметов, жидкостей, газов и эссенций",
                ACCENT_GREEN,
                ModBlocks.STORAGE_DRAWER.get(),
                BulkStorageFeature.ITEM.get(),
                FluidFeature.DRAWER_ITEM.get(),
                FluidFeature.VAULT_ITEM.get(),
                GasFeature.DRAWER_ITEM.get(),
                GasFeature.VAULT_ITEM.get(),
                EnergyCellFeature.ITEM.get(),
                XpObeliskFeature.ITEM.get(),
                EssenceFeature.SOURCE_ITEM.get(),
                EssenceFeature.SOUL_ITEM.get());
    }
}
