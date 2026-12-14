package io.github.c_like_900.simpleresourcenetwork.ponder;

import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.ACCENT_CYAN;
import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.ACCENT_GOLD;
import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.ACCENT_GREEN;
import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.ACCENT_ORANGE;
import static io.github.c_like_900.simpleresourcenetwork.ponder.PonderSceneBuilder.pt;

import io.github.c_like_900.simpleresourcenetwork.block.AutocraftTerminalBlock;
import io.github.c_like_900.simpleresourcenetwork.block.ControllerBlock;
import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.block.ImportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.block.PatternStorageBlock;
import io.github.c_like_900.simpleresourcenetwork.block.PatternTerminalBlock;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledFeature;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledProviderBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageBlock;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;

/**
 * Ponder storyboards for crafting autocraft, machine processing + FE power supply, pattern storage, and entangled
 * channel.
 */
final class PonderAutocraftScenes {
    private PonderAutocraftScenes() {}

    static void register() {
        PonderScene craftingFlow =
                new PonderScene(
                        "autocraft_crafting",
                        "Верстачный автокрафт",
                        "Кодирование шаблона → Поставщик → Заказ в сети",
                        new ItemStack(ModBlocks.CRAFTER.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.5, 2.5);
                            b.chapter("Кодирование шаблона");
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
                            b.placeBlock(3, 1, 2, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(
                                    1,
                                    1,
                                    3,
                                    ModBlocks.PATTERN_TERMINAL
                                            .get()
                                            .defaultBlockState()
                                            .setValue(PatternTerminalBlock.FACING, Direction.SOUTH));
                            b.placeBlock(
                                    3,
                                    1,
                                    3,
                                    ModBlocks.CRAFTER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(CrafterBlock.FACING, Direction.SOUTH));
                            b.placeBlock(
                                    5,
                                    1,
                                    3,
                                    ModBlocks.AUTOCRAFT_TERMINAL
                                            .get()
                                            .defaultBlockState()
                                            .setValue(AutocraftTerminalBlock.FACING, Direction.SOUTH));
                            b.placeBlock(
                                    5,
                                    1,
                                    1,
                                    BulkStorageFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(BulkStorageBlock.FACING, Direction.SOUTH));
                            b.idle(16);

                            b.highlight(1, 1, 3, ACCENT_CYAN, 58);
                            b.floatingItem(new ItemStack(ModItems.BLANK_PATTERN.get()), 1.5, 2.52, 3.5, 36, 0.55f);
                            b.text(
                                    62,
                                    1.5,
                                    2.0,
                                    3.5,
                                    ACCENT_CYAN,
                                    "1. Запишите рецепт",
                                    "В Кодировщике шаблонов запишите рецепт верстака на Пустой шаблон и перенесите его"
                                            + " в Поставщик шаблонов.");
                            b.idle(40);
                            b.moveItemPath(
                                    new ItemStack(ModItems.CRAFTING_PATTERN.get()),
                                    32,
                                    pt(1.5, 2.12, 3.5),
                                    pt(1.5, 2.52, 3.5),
                                    pt(3.5, 2.52, 3.5),
                                    pt(3.5, 2.12, 3.5));
                            b.idle(34);

                            b.chapter("Заказ и выполнение");
                            b.swapBlock(
                                    3,
                                    1,
                                    3,
                                    ModBlocks.CRAFTER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(CrafterBlock.FACING, Direction.SOUTH)
                                            .setValue(CrafterBlock.CRAFTING, true));
                            b.highlight(3, 1, 3, ACCENT_ORANGE, 68);
                            b.beam(5.5, 1.88, 3.5, 3.5, 1.88, 3.5, ACCENT_ORANGE, 68, true);
                            b.moveItemPath(
                                    new ItemStack(Items.IRON_INGOT),
                                    34,
                                    pt(5.5, 2.12, 1.5),
                                    pt(5.5, 2.48, 1.5),
                                    pt(5.5, 2.48, 2.5),
                                    pt(3.5, 2.48, 2.5),
                                    pt(3.5, 2.48, 3.5),
                                    pt(3.5, 2.12, 3.5));
                            b.moveItemPathDelayed(
                                    34,
                                    new ItemStack(Items.IRON_BLOCK),
                                    36,
                                    pt(3.5, 2.12, 3.5),
                                    pt(3.5, 2.48, 3.5),
                                    pt(3.5, 2.48, 2.5),
                                    pt(5.5, 2.48, 2.5),
                                    pt(5.5, 2.48, 1.5),
                                    pt(5.5, 2.12, 1.5));
                            b.particles(3.5, 2.1, 3.5, ACCENT_GOLD, 8, 60, 0.4f);
                            b.text(
                                    68,
                                    3.5,
                                    2.0,
                                    3.5,
                                    ACCENT_ORANGE,
                                    "2. Автосборка в сети",
                                    "Закажите предмет в Терминале (СКМ) или Терминале автокрафта — Поставщик соберёт"
                                            + " его и вернёт результат в сеть.");
                            b.idle(74);
                        });

        PonderScene processingAndEnergy =
                new PonderScene(
                        "autocraft_processing_energy",
                        "Обработка в механизмах и передача FE",
                        "Подача сырья, питание механизма энергией и возврат результата",
                        new ItemStack(ModBlocks.CRAFTER.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 2.3, 2.5);
                            b.chapter("Поставщик + механизм");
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
                                    3,
                                    BulkStorageFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(BulkStorageBlock.FACING, Direction.SOUTH));
                            b.placeBlock(2, 1, 2, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(3, 1, 2, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(4, 1, 2, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(3, 2, 2, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(3, 3, 2, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(3, 4, 2, ModBlocks.CABLE.get().defaultBlockState());
                            b.placeBlock(
                                    4,
                                    3,
                                    2,
                                    Blocks.FURNACE
                                            .defaultBlockState()
                                            .setValue(FurnaceBlock.FACING, Direction.SOUTH)
                                            .setValue(FurnaceBlock.LIT, true));
                            // Pattern Provider sits ON TOP of the furnace (vanilla top = ore smelting input!)
                            b.placeBlock(
                                    4,
                                    4,
                                    2,
                                    ModBlocks.CRAFTER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(CrafterBlock.FACING, Direction.DOWN)
                                            .setValue(CrafterBlock.CRAFTING, true));
                            b.idle(16);
                            b.moveItemPath(
                                    new ItemStack(Items.RAW_GOLD),
                                    36,
                                    pt(1.5, 2.12, 3.5),
                                    pt(1.5, 2.55, 3.5),
                                    pt(2.6, 2.65, 2.95),
                                    pt(2.6, 4.65, 2.95),
                                    pt(4.5, 5.28, 2.5),
                                    pt(4.5, 5.12, 2.5));
                            b.moveItemPathDelayed(
                                    32, new ItemStack(Items.RAW_GOLD), 20, pt(4.5, 4.12, 3.05), pt(4.5, 3.58, 3.05));
                            b.text(
                                    66,
                                    4.5,
                                    4.6,
                                    2.5,
                                    ACCENT_ORANGE,
                                    "Шаблон обработки",
                                    "Поставьте Поставщик сверху печи (или лицом ко входу машины) — при заказе он сам"
                                            + " загрузит сырьё.");
                            b.idle(72);

                            b.chapter("Питание механизма энергией FE");
                            b.beam(4.5, 4.2, 2.5, 4.5, 3.5, 2.5, ACCENT_GOLD, 72, true, 0.11f);
                            b.highlight(4, 3, 2, ACCENT_GOLD, 68);
                            b.particles(4.5, 3.8, 2.5, ACCENT_GOLD, 8, 66, 0.4f);
                            b.text(
                                    70,
                                    4.5,
                                    3.5,
                                    2.5,
                                    ACCENT_GOLD,
                                    "Передача энергии (3 режима)",
                                    "После улучшения в контроллере Поставщик питает прилегающий механизм: Выкл ·"
                                            + " Постоянно · Только при работе шаблона!");
                            b.idle(76);

                            b.chapter("Возврат готового результата");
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
                            b.moveItemPath(
                                    new ItemStack(Items.GOLD_INGOT),
                                    46,
                                    pt(4.5, 2.92, 3.05),
                                    pt(4.5, 2.40, 3.05),
                                    pt(1.5, 2.48, 3.5),
                                    pt(1.5, 2.12, 3.5));
                            b.text(
                                    66,
                                    4.5,
                                    2.5,
                                    2.5,
                                    ACCENT_GREEN,
                                    "Замыкаем цикл",
                                    "Шина импорта снизу печи (подключённая тыльной стороной к кабелю) возвращает"
                                            + " готовые слитки в сеть!");
                            b.idle(72);
                        });

        PonderScene patternStorageScene =
                new PonderScene(
                        "pattern_storage_and_cable",
                        "Хранилище шаблонов и Крафт-кабель",
                        "Единая база рецептов для нескольких поставщиков",
                        new ItemStack(ModBlocks.PATTERN_STORAGE.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.5, 2.5);
                            b.chapter("Общая библиотека шаблонов");
                            b.placeBlock(
                                    1,
                                    1,
                                    1,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    ModBlocks.PATTERN_STORAGE
                                            .get()
                                            .defaultBlockState()
                                            .setValue(PatternStorageBlock.FACING, Direction.SOUTH));
                            b.placeLine(
                                    2,
                                    1,
                                    2,
                                    5,
                                    1,
                                    2,
                                    ModBlocks.CRAFTING_CABLE.get().defaultBlockState(),
                                    Direction.UP,
                                    4);
                            b.idle(16);
                            b.placeBlock(3, 1, 3, ModBlocks.CRAFTER.get().defaultBlockState());
                            b.placeBlock(5, 1, 3, ModBlocks.CRAFTER.get().defaultBlockState());
                            b.highlight(1, 1, 2, ACCENT_CYAN, 70);
                            b.beam(1.5, 1.88, 2.5, 5.5, 1.88, 2.5, ACCENT_ORANGE, 90, true);
                            b.text(
                                    72,
                                    1.5,
                                    2.0,
                                    2.5,
                                    ACCENT_CYAN,
                                    "Хранилище шаблонов",
                                    "Подключите его Крафт-кабелем к Поставщикам шаблонов: внешние рецепты работают без"
                                            + " траты локальных слотов!");
                            b.idle(78);

                            b.chapter("Масштабирование автокрафта");
                            b.highlight(3, 1, 3, ACCENT_GOLD, 56);
                            b.highlight(5, 1, 3, ACCENT_GOLD, 56);
                            b.text(
                                    60,
                                    4.5,
                                    2.0,
                                    3.5,
                                    ACCENT_GOLD,
                                    "Удобная организация",
                                    "Добавляйте новые Поставщики на ту же линию Крафт-кабеля, чтобы распределять"
                                            + " нагрузку по рецептам.");
                            b.idle(66);
                        });

        PonderScene entangledScene =
                new PonderScene(
                        "entangled_storage",
                        "Запутанное хранилище шаблонов",
                        "Зелёный канал и параллельная обработка на группе машин",
                        new ItemStack(EntangledFeature.STORAGE_ITEM.get()),
                        7,
                        5,
                        b -> {
                            b.showBasePlate().cameraFocus(3.5, 1.6, 2.5);
                            b.chapter("Зелёный запутанный канал");
                            b.placeBlock(
                                    1,
                                    1,
                                    1,
                                    ModBlocks.CONTROLLER
                                            .get()
                                            .defaultBlockState()
                                            .setValue(ControllerBlock.FACING, Direction.SOUTH)
                                            .setValue(ControllerBlock.LIT, true));
                            b.placeBlock(
                                    1,
                                    1,
                                    2,
                                    EntangledFeature.STORAGE_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(CrafterBlock.FACING, Direction.EAST));
                            b.placeBlock(2, 1, 2, EntangledFeature.CABLE_BLOCK.get().defaultBlockState());
                            b.placeLine(
                                    2,
                                    2,
                                    2,
                                    5,
                                    2,
                                    2,
                                    EntangledFeature.CABLE_BLOCK.get().defaultBlockState(),
                                    Direction.UP,
                                    4);
                            b.idle(16);
                            b.placeBlock(
                                    3,
                                    1,
                                    3,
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
                            b.placeBlock(
                                    5,
                                    1,
                                    3,
                                    Blocks.FURNACE
                                            .defaultBlockState()
                                            .setValue(FurnaceBlock.FACING, Direction.SOUTH)
                                            .setValue(FurnaceBlock.LIT, true));
                            // Entangled Providers sit ON TOP of each furnace (vanilla top = ore input!)
                            b.placeBlock(
                                    3,
                                    2,
                                    3,
                                    EntangledFeature.PROVIDER_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(EntangledProviderBlock.FACING, Direction.DOWN));
                            b.placeBlock(
                                    4,
                                    2,
                                    3,
                                    EntangledFeature.PROVIDER_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(EntangledProviderBlock.FACING, Direction.DOWN));
                            b.placeBlock(
                                    5,
                                    2,
                                    3,
                                    EntangledFeature.PROVIDER_BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(EntangledProviderBlock.FACING, Direction.DOWN));
                            b.idle(14);

                            b.highlight(1, 1, 2, ACCENT_GREEN, 76);
                            b.beam(2.5, 2.55, 2.5, 5.5, 2.55, 2.5, ACCENT_GREEN, 100, true, 0.10f);
                            b.moveItemPath(
                                    new ItemStack(Items.RAW_IRON),
                                    40,
                                    pt(1.5, 2.12, 2.5),
                                    pt(1.5, 3.15, 2.5),
                                    pt(3.5, 3.15, 2.5),
                                    pt(3.5, 3.15, 3.5),
                                    pt(3.5, 2.26, 3.5));
                            b.moveItemPathDelayed(
                                    14,
                                    new ItemStack(Items.RAW_IRON),
                                    44,
                                    pt(1.5, 2.12, 2.5),
                                    pt(1.5, 3.15, 2.5),
                                    pt(4.5, 3.15, 2.5),
                                    pt(4.5, 3.15, 3.5),
                                    pt(4.5, 2.26, 3.5));
                            b.moveItemPathDelayed(
                                    28,
                                    new ItemStack(Items.RAW_IRON),
                                    48,
                                    pt(1.5, 2.12, 2.5),
                                    pt(1.5, 3.15, 2.5),
                                    pt(5.5, 3.15, 2.5),
                                    pt(5.5, 3.15, 3.5),
                                    pt(5.5, 2.26, 3.5));
                            b.text(
                                    78,
                                    3.5,
                                    2.7,
                                    2.5,
                                    ACCENT_GREEN,
                                    "Параллельная раздача задач",
                                    "Запутанное хранилище по Зелёному кабелю и Запутанным поставщикам (сверху печей)"
                                            + " само распределяет крупные заказы по свободным машинам!");
                            b.rotateCamera(22.0f, 0.0f, 76);
                            b.idle(84);
                        });

        PonderRegistry.register(
                craftingFlow,
                ModBlocks.CRAFTER.get(),
                ModBlocks.PATTERN_TERMINAL.get(),
                ModBlocks.AUTOCRAFT_TERMINAL.get(),
                ModItems.BLANK_PATTERN.get(),
                ModItems.CRAFTING_PATTERN.get());
        PonderRegistry.register(processingAndEnergy, ModBlocks.CRAFTER.get());
        PonderRegistry.register(patternStorageScene, ModBlocks.PATTERN_STORAGE.get(), ModBlocks.CRAFTING_CABLE.get());
        PonderRegistry.register(
                entangledScene,
                EntangledFeature.STORAGE_ITEM.get(),
                EntangledFeature.CABLE_ITEM.get(),
                EntangledFeature.PROVIDER_ITEM.get());

        PonderRegistry.registerGroup(
                "Автокрафт и шаблоны",
                ACCENT_ORANGE,
                ModBlocks.PATTERN_TERMINAL.get(),
                ModBlocks.CRAFTER.get(),
                ModBlocks.AUTOCRAFT_TERMINAL.get(),
                ModBlocks.PATTERN_STORAGE.get(),
                ModBlocks.CRAFTING_CABLE.get(),
                EntangledFeature.STORAGE_ITEM.get(),
                EntangledFeature.CABLE_ITEM.get());
    }
}
