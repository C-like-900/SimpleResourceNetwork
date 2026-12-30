package io.github.c_like_900.simpleresourcenetwork.monitor;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFeature;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFeature;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorNavigation.Page;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Overview and focused row editor. Every selector opens an explicit list of choices. */
public class MonitorScreen extends AbstractContainerScreen<MonitorMenu> {
    private static final int COLOR_PANEL = 0xFF24262C;
    private static final int COLOR_PANEL_BORDER = 0xFF555D66;
    private static final int COLOR_TEXT = 0xFFE8EDF2;
    private static final int COLOR_SECONDARY_TEXT = 0xFF9AA8B4;
    private static final int COLOR_SELECTED_CHOICE = 0xFF2D4650;
    private static final int COLOR_HOVERED_CHOICE = 0xFF303941;
    private static final int COLOR_ROW = 0xFF191D23;
    private static final int COLOR_HOVERED_ROW = 0xFF33464F;
    private static final int COLOR_MONITOR_SURFACE = 0xFF101820;
    private static final int COLOR_ACTIVE_HEADER = 0xFF173640;
    private static final int COLOR_INACTIVE_HEADER = 0xFF46282A;

    private static final int OVERVIEW_VISIBLE_ROWS = 4;
    private static final int ITEM_VISIBLE_ROWS = 6;
    private static final int SOURCE_ROWS_PER_COL = 8;
    private static final int SOURCE_COL_WIDTH = 160;
    private static final int SOURCE_COL_GAP = 8;
    private static final int SOURCE_ROW_HEIGHT = 20;
    private static final int SOURCE_DATA_COUNT = MonitorSettings.ACTION_REDSTONE;
    private static final int SOURCE_LIST_TOP = 46;
    private static final int ACTION_ROW_HEIGHT = 26;
    private static final int KEY_ESCAPE = 256;
    private static final int MIN_SCALE_PERCENT = 50;
    private static final int SCALE_RANGE_PERCENT = 250;
    private static final int SCALE_STEP_PERCENT = 5;

    private static final int WIDTH = 352, HEIGHT = 238;
    private static final String[] SOURCES = {
        "Состояние сети",
        "Запас энергии",
        "Количество предмета",
        "Устройства",
        "Задания крафта",
        "Очередь крафта",
        "Прогресс крафта",
        "Ёмкость энергии",
        "Расход энергии",
        "Количество жидкости",
        "Общая энергия",
        "Запас опыта",
        "Запас истока",
        "Запас душ",
        "Количество газа",
        "Кнопка: Логический маяк",
        "Кнопка: Заказать крафт",
        "Кнопка: Синтезаторы",
        "Кнопка: Конденсаторы",
        "Кнопка: Проектор материи",
        "Кнопка: Сетевой шлюз"
    };
    private static final String[] SOURCE_HELP = {
        "Работа сети, питание и ошибки контроллера",
        "Количество FE в энергобуфере контроллера",
        "Количество выбранного предмета во всех хранилищах",
        "Число подключённых устройств",
        "Текущие заказы автокрафта",
        "Число ожидающих заданий",
        "Общий прогресс заказов",
        "Максимальный запас FE контроллера",
        "Расход сети в FE за тик",
        "Объём выбранной жидкости во всех резервуарах и хранилищах",
        "Суммарный запас FE в контроллере и всех энергоячейках",
        "Уровни и очки опыта во всех обелисках сети",
        "Магический исток во всех сосудах сети",
        "Запас душ во всех филактериях сети",
        "Объём выбранного газа Mekanism во всех газобаллонах и хранилищах",
        "ПКМ по кнопке включает/выключает или подаёт импульс на маячки канала",
        "ПКМ по кнопке мгновенно заказывает автокрафт выбранного предмета",
        "ПКМ по кнопке ставит на паузу или запускает все синтезаторы материи",
        "ПКМ по кнопке ставит на паузу или запускает все конденсаторы антиматерии",
        "ПКМ по кнопке запускает или приостанавливает все проекторы материи",
        "ПКМ по кнопке переключает режим сетевых шлюзов (Выдача ↔ Приём)"
    };
    private static final String[] STYLES = {
        "Подпись и значение", "Иконка предмета", "Строка списка", "Полоса прогресса", "Живой график"
    };
    private static final String[] STYLE_HELP = {
        "Например: «Устройства: 40»",
        "Значение с маленькой иконкой слева",
        "Для автокрафта — список заказов",
        "Число и шкала заполнения под ним",
        "График динамики и скорость (+X/м)"
    };
    private static final String[] PRESETS = {"Сводка", "Энергия", "Запасы", "Крафт", "Пульт"};

    private record Choice(String id, String name, ItemStack stack) {}

    private final Inventory inventory;
    private List<MonitorSettings.Widget> rows;
    private MonitorSettings.Widget editedWidget;
    private Page page = Page.OVERVIEW;
    private boolean sourceActionsTab;
    private boolean addingRow;
    private boolean dirty;
    private boolean saving;
    private int selectedRowIndex;
    private int rowOffset;
    private int itemOffset;
    private int expectedRevision;
    private int replySerial;
    private int scalePercent;
    private EditBox labelBox;
    private EditBox targetBox;
    private EditBox searchBox;
    private List<Choice> allItemChoices;
    private List<Choice> allFluidChoices;
    private List<Choice> allGasChoices;
    private List<Choice> matchingItemChoices = List.of();
    private int lastQueryMode = -1;
    private String query;
    private String message = "";

    public MonitorScreen(MonitorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
        this.inventory = inventory;
        rows = new ArrayList<>(menu.getSettings().widgets());
        expectedRevision = menu.getRevision();
        scalePercent = menu.getSettings().scalePercent();
    }

    @Override
    protected void init() {
        page = MonitorNavigation.resolve(page, editedWidget != null);
        if (page == Page.EDITOR && labelBox != null) {
            readEditor();
        }
        super.init();
        labelBox = null;
        targetBox = null;
        searchBox = null;
        switch (page) {
            case OVERVIEW -> overviewWidgets();
            case EDITOR -> editorWidgets();
            case SOURCE -> sourceWidgets();
            case STYLE -> button("Отмена", 8, 214, 100, () -> show(Page.EDITOR));
            case ITEM -> itemWidgets();
            case PREVIEW -> previewWidgets();
        }
    }

    private void sourceWidgets() {
        DarkButton dataTab =
                button(
                        "Данные (" + SOURCE_DATA_COUNT + ")",
                        12,
                        24,
                        160,
                        () -> {
                            sourceActionsTab = false;
                            refreshPage();
                        });
        dataTab.active = sourceActionsTab;
        int actionCount = SOURCES.length - SOURCE_DATA_COUNT;
        DarkButton actionsTab =
                button(
                        "Кнопки (" + actionCount + ")",
                        180,
                        24,
                        160,
                        () -> {
                            sourceActionsTab = true;
                            refreshPage();
                        });
        actionsTab.active = !sourceActionsTab;
        button("Отмена", 8, 214, 100, () -> show(Page.EDITOR));
    }

    private void overviewWidgets() {
        for (int i = 0; i < PRESETS.length; i++) {
            int preset = i;
            DarkButton presetButton =
                    button(
                            PRESETS[i],
                            8 + i * 68,
                            36,
                            64,
                            () -> {
                                rows = new ArrayList<>(MonitorSettings.preset(preset).widgets());
                                rowOffset = 0;
                                dirty = true;
                                message = "Оформление выбрано. Нажмите «Сохранить».";
                                refreshPage();
                            });
            presetButton.active = !saving;
            presetButton.setTooltip(
                    Tooltip.create(
                            Component.literal(
                                    switch (preset) {
                                        case 1 -> "Запас, ёмкость и расход энергии";
                                        case 2 -> "Запасы: выберите предмет в настройке каждой строки";
                                        case 3 -> "Заказы, очередь и прогресс автокрафта";
                                        case 4 -> "Сенсорный пульт: редстоун, синтезаторы, конденсаторы, проектор";
                                        default -> "Состояние, энергия, устройства и заказы";
                                    })));
        }
        button(
                                "+ Добавить строку",
                                8,
                                184,
                                160,
                                () -> {
                                    addingRow = true;
                                    selectedRowIndex = rows.size();
                                    editedWidget = MonitorSettings.widget(MonitorSettings.ITEM, MonitorSettings.ICON);
                                    message = "";
                                    show(Page.EDITOR);
                                })
                        .active =
                rows.size() < MonitorSettings.MAX_WIDGETS && !saving;
        button("Закрыть", 8, 214, 100, this::onClose);
        button("Вид и масштаб", 180, 184, 164, () -> show(Page.PREVIEW)).active = !saving;
        button(
                                saving ? "Сохраняю…" : "Сохранить",
                                244,
                                214,
                                100,
                                () -> {
                                    saving = true;
                                    message = "Ожидание ответа сервера…";
                                    ClientPacketDistributor.sendToServer(
                                            new MonitorSettingsPayload(
                                                    menu.containerId,
                                                    menu.getAnchorPos(),
                                                    expectedRevision,
                                                    new MonitorSettings(rows, scalePercent)));
                                    refreshPage();
                                })
                        .active =
                dirty && !saving;
    }

    private void editorWidgets() {
        boolean isAction = isActionSource();
        button(
                SOURCES[editedWidget.source()] + "  >",
                12,
                40,
                328,
                () -> {
                    if (readEditor()) {
                        sourceActionsTab = MonitorSettings.isActionSource(editedWidget.source());
                        show(Page.SOURCE);
                    }
                });
        DarkButton styleBtn =
                button(
                        isAction ? "Сенсорная кнопка (ПКМ по экрану)" : STYLES[editedWidget.style()] + "  >",
                        12,
                        80,
                        328,
                        () -> {
                            if (!isAction && readEditor()) {
                                show(Page.STYLE);
                            }
                        });
        styleBtn.active = !isAction;
        labelBox =
                box(
                        12,
                        120,
                        328,
                        editedWidget.source() == MonitorSettings.ACTION_REDSTONE ? "Канал маячка" : "Подпись",
                        48);
        labelBox.setValue(editedWidget.label());
        labelBox.setHint(
                Component.literal(
                        editedWidget.source() == MonitorSettings.ACTION_REDSTONE
                                ? "Имя канала (пусто = все маячки сети)"
                                : "Автоматически по источнику"));
        labelBox.setTooltip(
                Tooltip.create(
                        Component.literal(
                                editedWidget.source() == MonitorSettings.ACTION_REDSTONE
                                        ? "Укажите название канала, заданное в Редстоун-маячке. Пусто — управлять всеми"
                                                + " маячками сети."
                                        : "Необязательно. Пустая подпись заменяется названием источника или"
                                                + " предмета.")));
        if (needsItem()) {
            button(
                    "Выбрать…",
                    248,
                    158,
                    92,
                    () -> {
                        if (readEditor()) {
                            itemOffset = 0;
                            query = null;
                            show(Page.ITEM);
                        }
                    });
        }
        if (needsTarget()) {
            boolean craftAction = editedWidget.source() == MonitorSettings.ACTION_CRAFT;
            targetBox =
                    box(228, needsItem() ? 182 : 158, 112, craftAction ? "Количество за клик" : "Полная шкала при", 10);
            targetBox.setValue(Integer.toString(editedWidget.target()));
            String targetTip =
                    craftAction
                            ? "Сколько предметов заказывать за 1 клик по кнопке (1–"
                                    + ResourceNetwork.MAX_CRAFT_REQUEST_COUNT
                                    + ")."
                            : isFluidSource() || isGasSource()
                                    ? "Положительное число в вёдрах (1 B = 1 000 mB). Цель 64 = полная шкала при 64 B."
                                    : "Положительное число. Цель 128 означает полную шкалу при 128 предметах.";
            targetBox.setTooltip(Tooltip.create(Component.literal(targetTip)));
        }
        button(
                "Отмена",
                8,
                214,
                100,
                () -> {
                    editedWidget = null;
                    message = "";
                    show(Page.OVERVIEW);
                });
        if (!addingRow) {
            button(
                                    "Удалить строку",
                                    120,
                                    214,
                                    116,
                                    () -> {
                                        rows.remove(selectedRowIndex);
                                        dirty = true;
                                        editedWidget = null;
                                        rowOffset =
                                                Math.min(rowOffset, Math.max(0, rows.size() - OVERVIEW_VISIBLE_ROWS));
                                        message = "Строка удалена. Нажмите «Сохранить».";
                                        show(Page.OVERVIEW);
                                    })
                            .active =
                    rows.size() > 1;
        }
        button(
                "Готово",
                244,
                214,
                100,
                () -> {
                    if (!readEditor()) {
                        return;
                    }
                    if (addingRow) {
                        rows.add(editedWidget);
                    } else {
                        rows.set(selectedRowIndex, editedWidget);
                    }
                    dirty = true;
                    editedWidget = null;
                    message = "Строка настроена. Нажмите «Сохранить».";
                    show(Page.OVERVIEW);
                });
    }

    private void itemWidgets() {
        boolean fluidMode = isFluidSource();
        boolean gasMode = isGasSource();
        String searchTitle = gasMode ? "Поиск газа" : fluidMode ? "Поиск жидкости" : "Поиск предмета";
        String searchHint =
                gasMode
                        ? "Название или идентификатор газа"
                        : fluidMode ? "Название или идентификатор жидкости" : "Название или идентификатор предмета";
        searchBox = box(12, 30, 328, searchTitle, 64);
        searchBox.setHint(Component.literal(searchHint));
        searchBox.setResponder(s -> itemOffset = 0);
        button("Назад", 8, 214, 100, () -> show(Page.EDITOR));
        ItemStack held = inventory.player.getMainHandItem();
        FluidStack heldFluid = fluidMode && !held.isEmpty() ? FluidUtil.getFirstStackContained(held) : FluidStack.EMPTY;
        ChemicalResource heldGas =
                gasMode && !held.isEmpty()
                        ? MekanismChemicalBridge.getFirstContainedChemical(held)
                        : ChemicalResource.EMPTY;
        button(
                                "Из руки",
                                120,
                                214,
                                116,
                                () -> {
                                    if (gasMode) {
                                        if (!heldGas.isEmpty()) {
                                            editedWidget = editedWidget.withItem(heldGas.id().toString());
                                            show(Page.EDITOR);
                                        }
                                    } else if (fluidMode) {
                                        if (!heldFluid.isEmpty()) {
                                            editedWidget =
                                                    editedWidget.withItem(
                                                            BuiltInRegistries.FLUID
                                                                    .getKey(heldFluid.getFluid())
                                                                    .toString());
                                            show(Page.EDITOR);
                                        }
                                    } else if (!held.isEmpty()) {
                                        editedWidget =
                                                editedWidget.withItem(
                                                        BuiltInRegistries.ITEM.getKey(held.getItem()).toString());
                                        show(Page.EDITOR);
                                    }
                                })
                        .active =
                gasMode ? !heldGas.isEmpty() : fluidMode ? !heldFluid.isEmpty() : !held.isEmpty();
        button("<", 248, 214, 42, () -> itemOffset = Math.max(0, itemOffset - ITEM_VISIBLE_ROWS));
        button(
                ">",
                298,
                214,
                42,
                () ->
                        itemOffset =
                                Math.min(
                                        Math.max(0, matchingChoices().size() - ITEM_VISIBLE_ROWS),
                                        itemOffset + ITEM_VISIBLE_ROWS));
    }

    private void previewWidgets() {
        addRenderableWidget(
                new AbstractSliderButton(
                        leftPos + 8,
                        topPos + 30,
                        336,
                        18,
                        Component.literal("Размер: " + scalePercent + "%"),
                        (scalePercent - MIN_SCALE_PERCENT) / (double) SCALE_RANGE_PERCENT) {
                    @Override
                    protected void updateMessage() {
                        setMessage(Component.literal("Размер: " + scalePercent + "%"));
                    }

                    @Override
                    protected void applyValue() {
                        int next =
                                MIN_SCALE_PERCENT
                                        + (int) Math.round(value * (SCALE_RANGE_PERCENT / SCALE_STEP_PERCENT))
                                                * SCALE_STEP_PERCENT;
                        if (next != scalePercent) {
                            scalePercent = next;
                            dirty = true;
                        }
                    }
                });
        button("Назад", 8, 214, 100, () -> show(Page.OVERVIEW));
        button(
                "100%",
                244,
                214,
                100,
                () -> {
                    scalePercent = 100;
                    dirty = true;
                    refreshPage();
                });
    }

    private DarkButton button(String value, int x, int y, int boxWidth, Runnable action) {
        DarkButton widget =
                addRenderableWidget(
                        DarkButton.builder(Component.literal(fit(value, boxWidth - 8)), ignored -> action.run())
                                .bounds(leftPos + x, topPos + y, boxWidth, 18)
                                .build());
        if (font.width(value) > boxWidth - 8) {
            widget.setTooltip(Tooltip.create(Component.literal(value)));
        }
        return widget;
    }

    private EditBox box(int x, int y, int boxWidth, String name, int limit) {
        EditBox widget =
                addRenderableWidget(new EditBox(font, leftPos + x, topPos + y, boxWidth, 18, Component.literal(name)));
        widget.setMaxLength(limit);
        return widget;
    }

    private boolean isFluidSource() {
        return editedWidget != null && editedWidget.source() == MonitorSettings.FLUID;
    }

    private boolean isGasSource() {
        return editedWidget != null && editedWidget.source() == MonitorSettings.GAS;
    }

    private boolean isActionSource() {
        return editedWidget != null && MonitorSettings.isActionSource(editedWidget.source());
    }

    private boolean needsItem() {
        if (isActionSource()) {
            return editedWidget.source() == MonitorSettings.ACTION_CRAFT;
        }
        return editedWidget.source() == MonitorSettings.ITEM
                || editedWidget.source() == MonitorSettings.FLUID
                || editedWidget.source() == MonitorSettings.GAS
                || editedWidget.style() == MonitorSettings.ICON;
    }

    private boolean needsTarget() {
        if (editedWidget.source() == MonitorSettings.ACTION_CRAFT) {
            return true;
        }
        return editedWidget.style() == MonitorSettings.BAR
                && switch (editedWidget.source()) {
                    case MonitorSettings.ITEM,
                            MonitorSettings.FLUID,
                            MonitorSettings.GAS,
                            MonitorSettings.DEVICES,
                            MonitorSettings.QUEUE,
                            MonitorSettings.CAPACITY,
                            MonitorSettings.DRAIN ->
                            true;
                    default -> false;
                };
    }

    private boolean readEditor() {
        if (editedWidget == null) {
            return true;
        }
        if (labelBox != null) {
            editedWidget = editedWidget.withLabel(labelBox.getValue().replace('\n', ' ').replace('\r', ' '));
        }
        if (targetBox != null) {
            try {
                int parsed = Integer.parseInt(targetBox.getValue().strip());
                if (editedWidget.source() == MonitorSettings.ACTION_CRAFT
                        && (parsed < 1 || parsed > ResourceNetwork.MAX_CRAFT_REQUEST_COUNT)) {
                    message = "Цель заказа должна быть от 1 до " + ResourceNetwork.MAX_CRAFT_REQUEST_COUNT + ".";
                    return false;
                }
                editedWidget = editedWidget.withTarget(parsed);
            } catch (IllegalArgumentException invalidTarget) {
                message = "Цель должна быть числом больше нуля.";
                return false;
            }
        }
        message = "";
        return true;
    }

    private void show(Page next) {
        page = MonitorNavigation.resolve(next, editedWidget != null);
        refreshPage();
    }

    private void refreshPage() {
        clearWidgets();
        init();
    }

    private List<Choice> matchingChoices() {
        int mode = isGasSource() ? 2 : isFluidSource() ? 1 : 0;
        List<Choice> catalog = mode == 2 ? allGases() : mode == 1 ? allFluids() : allItems();
        String value = searchBox == null ? "" : searchBox.getValue().strip().toLowerCase(Locale.ROOT);
        if (mode != lastQueryMode || !value.equals(query)) {
            lastQueryMode = mode;
            query = value;
            matchingItemChoices =
                    catalog.stream()
                            .filter(
                                    choice ->
                                            value.isEmpty()
                                                    || choice.name().toLowerCase(Locale.ROOT).contains(value)
                                                    || choice.id().contains(value))
                            .toList();
        }
        return matchingItemChoices;
    }

    private List<Choice> allItems() {
        if (allItemChoices == null) {
            allItemChoices = new ArrayList<>();
            BuiltInRegistries.ITEM.forEach(
                    item -> {
                        if (item != Items.AIR) {
                            ItemStack stack = new ItemStack(item);
                            allItemChoices.add(
                                    new Choice(
                                            BuiltInRegistries.ITEM.getKey(item).toString(),
                                            stack.getHoverName().getString(),
                                            stack));
                        }
                    });
            allItemChoices.sort(
                    Comparator.comparing(Choice::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Choice::id));
        }
        return allItemChoices;
    }

    private List<Choice> allFluids() {
        if (allFluidChoices == null) {
            allFluidChoices = new ArrayList<>();
            BuiltInRegistries.FLUID.forEach(
                    fluid -> {
                        if (fluid != Fluids.EMPTY && fluid.isSource(fluid.defaultFluidState())) {
                            Item bucket = fluid.getBucket();
                            ItemStack icon =
                                    bucket != Items.AIR
                                            ? new ItemStack(bucket)
                                            : new ItemStack(FluidFeature.DRAWER_ITEM.get());
                            allFluidChoices.add(
                                    new Choice(
                                            BuiltInRegistries.FLUID.getKey(fluid).toString(),
                                            FluidResource.of(fluid).getHoverName().getString(),
                                            icon));
                        }
                    });
            allFluidChoices.sort(
                    Comparator.comparing(Choice::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Choice::id));
        }
        return allFluidChoices;
    }

    private List<Choice> allGases() {
        if (allGasChoices == null) {
            allGasChoices = new ArrayList<>();
            ItemStack drawerIcon = new ItemStack(GasFeature.DRAWER_ITEM.get());
            for (ChemicalResource.CatalogEntry entry : ChemicalResource.catalogEntries()) {
                allGasChoices.add(new Choice(entry.id().toString(), entry.displayName(), drawerIcon));
            }
            allGasChoices.sort(
                    Comparator.comparing(Choice::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Choice::id));
        }
        return allGasChoices;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (replySerial != menu.getReplySerial()) {
            replySerial = menu.getReplySerial();
            expectedRevision = menu.getRevision();
            rows = new ArrayList<>(menu.getSettings().widgets());
            scalePercent = menu.getSettings().scalePercent();
            dirty = false;
            saving = false;
            editedWidget = null;
            rowOffset = Math.min(rowOffset, Math.max(0, rows.size() - OVERVIEW_VISIBLE_ROWS));
            message = menu.getMessage();
            show(Page.OVERVIEW);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        graphics.fill(leftPos, topPos, leftPos + WIDTH, topPos + HEIGHT, COLOR_PANEL);
        graphics.outline(leftPos, topPos, WIDTH, HEIGHT, COLOR_PANEL_BORDER);
        graphics.fill(leftPos + 4, topPos + 4, leftPos + WIDTH - 4, topPos + 20, 0xFF191C22);
        switch (page) {
            case OVERVIEW -> drawOverview(graphics, mouseX, mouseY);
            case SOURCE, STYLE -> drawChoices(graphics, mouseX, mouseY);
            case ITEM -> drawItems(graphics, mouseX, mouseY);
            case PREVIEW -> {
                drawPreview(graphics);
                if (inside(mouseX, mouseY, 8, 53, 336, 11)) {
                    var snapshot = previewSnapshot();
                    List<Component> lines = new ArrayList<>();
                    lines.add(Component.literal(snapshot.status()));
                    for (var row : snapshot.rows()) {
                        lines.add(
                                Component.literal(
                                        (row.label().isEmpty() ? MonitorSamples.displayName(row.item()) : row.label())
                                                + ": "
                                                + row.detail()));
                    }
                    lines.add(Component.literal("Если строки не помещаются, уменьшите размер или расширьте панель."));
                    tooltip(graphics, lines, mouseX, mouseY);
                }
            }
            case EDITOR -> {
                if (needsItem()) {
                    boolean fluidMode = isFluidSource();
                    boolean gasMode = isGasSource();
                    ItemStack stack =
                            gasMode
                                    ? MonitorSamples.chemicalIconStack(editedWidget.item())
                                    : fluidMode
                                            ? MonitorSamples.fluidIconStack(editedWidget.item())
                                            : MonitorSamples.iconStack(editedWidget.item());
                    String chosenName =
                            gasMode
                                    ? MonitorSamples.chemicalName(editedWidget.item())
                                    : fluidMode
                                            ? MonitorSamples.fluidName(editedWidget.item())
                                            : MonitorSamples.itemName(editedWidget.item());
                    graphics.item(stack, leftPos + 14, topPos + 159);
                    text(graphics, chosenName, 36, 163, 204, COLOR_TEXT);
                    if (inside(mouseX, mouseY, 12, 156, 232, 22)) {
                        tooltip(
                                graphics,
                                List.of(Component.literal(chosenName), Component.literal(editedWidget.item())),
                                mouseX,
                                mouseY);
                    }
                }
            }
        }
        drawLabels(graphics, mouseX, mouseY);
    }

    private MonitorSnapshot previewSnapshot() {
        var anchor = menu.getAnchor();
        if (anchor != null && rows.equals(menu.getSettings().widgets())) {
            return anchor.getSnapshot();
        }
        List<MonitorSnapshot.Row> samples = new ArrayList<>();
        for (int idx = 0; idx < rows.size(); idx++) {
            var row = rows.get(idx);
            int btnState = MonitorSnapshot.BUTTON_NONE;
            String value =
                    switch (row.source()) {
                        case MonitorSettings.ENERGY -> "32 000 / 50 000 FE";
                        case MonitorSettings.ITEM -> "1 024";
                        case MonitorSettings.DEVICES -> "39";
                        case MonitorSettings.CRAFTS -> "2";
                        case MonitorSettings.QUEUE -> "1";
                        case MonitorSettings.PROGRESS -> "65%";
                        case MonitorSettings.CAPACITY -> "50 000 FE";
                        case MonitorSettings.DRAIN -> "80 FE/т";
                        case MonitorSettings.FLUID -> "32 B";
                        case MonitorSettings.TOTAL_ENERGY -> "1.25M / 2.00M FE";
                        case MonitorSettings.EXPERIENCE -> "45 ур. (4.1k XP)";
                        case MonitorSettings.SOURCE -> "42.0k / 50.0k";
                        case MonitorSettings.SOULS -> "320 / 1 000";
                        case MonitorSettings.GAS -> "64 B";
                        case MonitorSettings.ACTION_REDSTONE -> {
                            btnState = MonitorSnapshot.BUTTON_ON;
                            yield "ВКЛ";
                        }
                        case MonitorSettings.ACTION_CRAFT -> {
                            btnState = MonitorSnapshot.BUTTON_ACTION;
                            yield "×" + Math.clamp(row.target(), 1, ResourceNetwork.MAX_CRAFT_REQUEST_COUNT);
                        }
                        case MonitorSettings.ACTION_SYNTHESIZER, MonitorSettings.ACTION_CONDENSER -> {
                            btnState = MonitorSnapshot.BUTTON_ON;
                            yield "ВКЛ 2/2";
                        }
                        case MonitorSettings.ACTION_PROJECTOR -> {
                            btnState = MonitorSnapshot.BUTTON_OFF;
                            yield "ПАУЗА";
                        }
                        case MonitorSettings.ACTION_GATEWAY -> {
                            btnState = MonitorSnapshot.BUTTON_ON;
                            yield "ВЫДАЧА";
                        }
                        default -> "Сеть активна";
                    };
            String icon =
                    row.source() == MonitorSettings.FLUID
                            ? MonitorSamples.FLUID_ICON_PREFIX + row.item()
                            : row.source() == MonitorSettings.GAS
                                    ? MonitorSamples.CHEMICAL_ICON_PREFIX + row.item()
                                    : row.item();
            String label = row.label();
            if (label.isEmpty()) {
                label =
                        switch (row.source()) {
                            case MonitorSettings.ITEM, MonitorSettings.ACTION_CRAFT ->
                                    MonitorSamples.itemName(row.item());
                            case MonitorSettings.FLUID -> MonitorSamples.fluidName(row.item());
                            case MonitorSettings.GAS -> MonitorSamples.chemicalName(row.item());
                            case MonitorSettings.ACTION_REDSTONE -> "Редстоун";
                            case MonitorSettings.ACTION_SYNTHESIZER -> "Синтезаторы";
                            case MonitorSettings.ACTION_CONDENSER -> "Конденсаторы";
                            case MonitorSettings.ACTION_PROJECTOR -> "Проектор";
                            case MonitorSettings.ACTION_GATEWAY -> "Шлюз";
                            default -> SOURCES[row.source()];
                        };
            }
            samples.add(new MonitorSnapshot.Row(label, value, icon, .65f, row.style(), value, idx, btnState));
        }
        return new MonitorSnapshot("Сеть активна", true, samples);
    }

    private void drawPreview(GuiGraphicsExtractor graphics) {
        var anchor = menu.getAnchor();
        boolean live = anchor != null && rows.equals(menu.getSettings().widgets());
        int panelBlockWidth = anchor == null ? 1 : anchor.getPanelWidth(),
                panelBlockHeight = anchor == null ? 1 : anchor.getPanelHeight();
        var snapshot = previewSnapshot();
        var layout =
                MonitorTextLayout.measure(
                        panelBlockWidth,
                        panelBlockHeight,
                        snapshot.rows().stream()
                                .mapToInt(row -> MonitorTextLayout.rowHeight(row.style(), row.isButton()))
                                .toArray(),
                        scalePercent);
        label(
                graphics,
                (live ? "Текущие показания" : "Пример данных")
                        + " · панель "
                        + panelBlockWidth
                        + "×"
                        + panelBlockHeight,
                8,
                53,
                336);
        graphics.fill(leftPos + 8, topPos + 65, leftPos + 344, topPos + 201, 0xFF12151A);
        float zoom = Math.min(328f / layout.width(), 128f / layout.height());
        float previewX = leftPos + (WIDTH - layout.width() * zoom) / 2,
                previewY = topPos + 68 + (130 - layout.height() * zoom) / 2;
        graphics.pose().pushMatrix();
        graphics.pose().translate(previewX, previewY).scale(zoom, zoom);
        int previewWidth = (int) layout.width(), previewHeight = (int) layout.height();
        graphics.fill(0, 0, previewWidth, previewHeight, COLOR_MONITOR_SURFACE);
        graphics.fill(1, 1, previewWidth - 1, 14, snapshot.active() ? COLOR_ACTIVE_HEADER : COLOR_INACTIVE_HEADER);
        graphics.text(
                font,
                Component.literal(fit(snapshot.status(), previewWidth - 8)),
                4,
                3,
                snapshot.active() ? 0xFF81EBEC : 0xFFFFB0A0,
                false);
        for (var cell : layout.cells()) {
            var row = snapshot.rows().get(cell.row());
            int x = (int) cell.x(), y = (int) cell.y(), boxWidth = (int) cell.width();
            if (row.isButton()) {
                int boxBottom = y + (int) cell.height() - 3;
                int borderColor =
                        switch (row.buttonState()) {
                            case MonitorSnapshot.BUTTON_PRESSED -> 0xFFA5FBFF;
                            case MonitorSnapshot.BUTTON_ON -> 0xFF42D69B;
                            case MonitorSnapshot.BUTTON_ACTION -> 0xFF48BBE8;
                            default -> 0xFFD96459;
                        };
                int fillColor =
                        switch (row.buttonState()) {
                            case MonitorSnapshot.BUTTON_PRESSED -> 0xFF286C7A;
                            case MonitorSnapshot.BUTTON_ON -> 0xFF153B30;
                            case MonitorSnapshot.BUTTON_ACTION -> 0xFF173647;
                            default -> 0xFF381E21;
                        };
                int badgeColor =
                        switch (row.buttonState()) {
                            case MonitorSnapshot.BUTTON_PRESSED -> 0xFFFFFFFF;
                            case MonitorSnapshot.BUTTON_ON -> 0xFF6EF5BD;
                            case MonitorSnapshot.BUTTON_ACTION -> 0xFF81EBEC;
                            default -> 0xFFFF9B91;
                        };
                graphics.fill(x - 1, y - 1, x + boxWidth + 1, boxBottom, borderColor);
                graphics.fill(x, y, x + boxWidth, boxBottom - 1, fillColor);
                int textX = x + 3;
                ItemStack iconStack = MonitorSamples.iconStack(row.item());
                if (!iconStack.isEmpty()) {
                    graphics.pose().pushMatrix();
                    graphics.pose().translate(x + 2, y + 1).scale(.75f, .75f);
                    graphics.item(iconStack, 0, 0);
                    graphics.pose().popMatrix();
                    textX = x + 17;
                }
                String badge = row.value();
                int badgeW = Math.min(boxWidth / 2, font.width(badge));
                int badgeX = x + boxWidth - badgeW - 3;
                String name = row.label().isEmpty() ? MonitorSamples.displayName(row.item()) : row.label();
                graphics.text(
                        font,
                        Component.literal(fit(name, Math.max(8, badgeX - textX - 4))),
                        textX,
                        y + 4,
                        0xFFE7EDF3,
                        false);
                graphics.text(font, Component.literal(fit(badge, badgeW + 2)), badgeX, y + 4, badgeColor, false);
                continue;
            }
            if (cell.row() % 2 == 0) {
                graphics.fill(x - 2, y - 2, x + boxWidth + 2, y + (int) cell.height() - 2, 0xFF17212A);
            }
            int textX = x;
            if (row.style() == MonitorSettings.ICON) {
                ItemStack iconStack = MonitorSamples.iconStack(row.item());
                if (!iconStack.isEmpty()) {
                    graphics.pose().pushMatrix();
                    graphics.pose().translate(x, y).scale(.875f, .875f);
                    graphics.item(iconStack, 0, 0);
                    graphics.pose().popMatrix();
                    textX += 20;
                }
            }
            String name = row.label().isEmpty() ? MonitorSamples.displayName(row.item()) : row.label();
            graphics.text(
                    font,
                    Component.literal(fit(name + ": " + row.value(), x + boxWidth - textX)),
                    textX,
                    y,
                    0xFFE7EDF3,
                    false);
            if (row.style() == MonitorSettings.BAR) {
                graphics.fill(x, y + 11, x + boxWidth, y + 16, 0xFF34424E);
                int fill = (int) (boxWidth * Math.clamp(row.progress(), 0, 1));
                if (fill > 0) {
                    graphics.fill(x, y + 11, x + fill, y + 16, 0xFF42C9A0);
                }
            } else if (row.style() == MonitorSettings.GRAPH) {
                int gy = y + 11;
                int gh = 17;
                graphics.fill(x, gy, x + boxWidth, gy + gh, 0xFF0D151E);
                var pts =
                        row.sparkline().isEmpty()
                                ? List.of(22, 28, 35, 31, 44, 52, 49, 63, 72, 68, 82, 91)
                                : row.sparkline();
                int n = pts.size();
                int col = pts.getLast() >= pts.getFirst() ? 0xFF4BE394 : 0xFFFF6E66;
                int fillCol = (col & 0x00FFFFFF) | 0x66000000;
                for (int i = 0; i < n; i++) {
                    int bx0 = x + 1 + (int) Math.floor((boxWidth - 2) * (i / (double) n));
                    int bx1 = Math.max(bx0 + 1, x + 1 + (int) Math.floor((boxWidth - 2) * ((i + 1) / (double) n)) - 1);
                    int bh = Math.max(2, (int) Math.round((pts.get(i) / 100.0) * (gh - 3)));
                    graphics.fill(bx0, gy + gh - 1 - bh, bx1, gy + gh - 1, fillCol);
                    graphics.fill(bx0, gy + gh - 1 - bh, bx1, gy + gh - 1 - bh + 2, col);
                }
            }
        }
        if (layout.hidden() > 0) {
            graphics.text(
                    font,
                    Component.literal(fit("Ещё строк: " + layout.hidden(), (int) layout.footerWidth())),
                    (int) layout.footerX(),
                    previewHeight - 12,
                    0xFF91A1AF,
                    false);
        }
        graphics.pose().popMatrix();
        label(graphics, "Нажмите «Назад», затем «Сохранить» для применения", 8, 203, 336);
    }

    private void drawOverview(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        rowOffset = Math.clamp(rowOffset, 0, Math.max(0, rows.size() - OVERVIEW_VISIBLE_ROWS));
        for (int i = 0; i < OVERVIEW_VISIBLE_ROWS && i + rowOffset < rows.size(); i++) {
            int index = i + rowOffset, y = 78 + i * 25;
            var widget = rows.get(index);
            boolean hover = inside(mouseX, mouseY, 8, y, 336, 24);
            graphics.fill(
                    leftPos + 8, topPos + y, leftPos + 344, topPos + y + 24, hover ? COLOR_HOVERED_ROW : COLOR_ROW);
            if (hover) {
                graphics.outline(leftPos + 8, topPos + y, 336, 24, 0xFF5CA9B5);
            }
            text(
                    graphics,
                    (index + 1) + ". " + (widget.label().isEmpty() ? SOURCES[widget.source()] : widget.label()),
                    14,
                    y + 3,
                    310,
                    COLOR_TEXT);
            String targetSuffix =
                    switch (widget.source()) {
                        case MonitorSettings.ITEM -> " · " + MonitorSamples.itemName(widget.item());
                        case MonitorSettings.FLUID -> " · " + MonitorSamples.fluidName(widget.item());
                        case MonitorSettings.GAS -> " · " + MonitorSamples.chemicalName(widget.item());
                        case MonitorSettings.ACTION_CRAFT ->
                                " · " + MonitorSamples.itemName(widget.item()) + " ×" + widget.target();
                        case MonitorSettings.ACTION_REDSTONE ->
                                widget.label().isEmpty() ? " · все каналы" : " · канал «" + widget.label() + "»";
                        default -> "";
                    };
            String styleLabel =
                    MonitorSettings.isActionSource(widget.source()) ? "Сенсорная кнопка" : STYLES[widget.style()];
            text(graphics, styleLabel + targetSuffix, 14, y + 14, 310, COLOR_SECONDARY_TEXT);
            text(graphics, ">", 330, y + 8, 10, 0xFF80CBD2);
            if (hover) {
                List<Component> lines =
                        new ArrayList<>(
                                List.of(
                                        Component.literal("Нажмите для настройки строки"),
                                        Component.literal(SOURCES[widget.source()] + " · " + STYLES[widget.style()]),
                                        Component.literal(
                                                widget.label().isEmpty() ? "Автоматическая подпись" : widget.label())));
                if (widget.source() == MonitorSettings.FLUID) {
                    lines.add(Component.literal(MonitorSamples.fluidName(widget.item()) + " · " + widget.item()));
                } else if (widget.source() == MonitorSettings.GAS) {
                    lines.add(Component.literal(MonitorSamples.chemicalName(widget.item()) + " · " + widget.item()));
                } else if (widget.source() == MonitorSettings.ITEM || widget.style() == MonitorSettings.ICON) {
                    lines.add(Component.literal(MonitorSamples.itemName(widget.item()) + " · " + widget.item()));
                }
                tooltip(graphics, lines, mouseX, mouseY);
            }
        }
    }

    private void drawChoices(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (page == Page.SOURCE) {
            if (!sourceActionsTab) {
                for (int i = 0; i < SOURCE_DATA_COUNT; i++) {
                    int col = i / SOURCE_ROWS_PER_COL;
                    int row = i % SOURCE_ROWS_PER_COL;
                    int x = 12 + col * (SOURCE_COL_WIDTH + SOURCE_COL_GAP);
                    int y = SOURCE_LIST_TOP + row * SOURCE_ROW_HEIGHT;
                    boolean current = editedWidget.source() == i;
                    boolean hover = inside(mouseX, mouseY, x, y, SOURCE_COL_WIDTH, SOURCE_ROW_HEIGHT - 2);
                    graphics.fill(
                            leftPos + x,
                            topPos + y,
                            leftPos + x + SOURCE_COL_WIDTH,
                            topPos + y + SOURCE_ROW_HEIGHT - 2,
                            choiceBackground(current, hover));
                    String name = SOURCES[i];
                    String help = SOURCE_HELP[i];
                    text(
                            graphics,
                            (current ? "> " : "  ") + name,
                            x + 4,
                            y + 5,
                            SOURCE_COL_WIDTH - 8,
                            current ? 0xFF83DEE2 : COLOR_TEXT);
                    if (hover) {
                        tooltip(graphics, List.of(Component.literal(name), Component.literal(help)), mouseX, mouseY);
                    }
                }
            } else {
                for (int i = SOURCE_DATA_COUNT; i < SOURCES.length; i++) {
                    int row = i - SOURCE_DATA_COUNT;
                    int y = SOURCE_LIST_TOP + row * ACTION_ROW_HEIGHT;
                    boolean current = editedWidget.source() == i;
                    boolean hover = inside(mouseX, mouseY, 12, y, 328, ACTION_ROW_HEIGHT - 2);
                    graphics.fill(
                            leftPos + 12,
                            topPos + y,
                            leftPos + 340,
                            topPos + y + ACTION_ROW_HEIGHT - 2,
                            choiceBackground(current, hover));
                    String name = SOURCES[i];
                    String help = SOURCE_HELP[i];
                    text(graphics, (current ? "> " : "  ") + name, 16, y + 3, 316, current ? 0xFF83DEE2 : COLOR_TEXT);
                    text(graphics, help, 24, y + 14, 310, COLOR_SECONDARY_TEXT);
                    if (hover) {
                        tooltip(graphics, List.of(Component.literal(name), Component.literal(help)), mouseX, mouseY);
                    }
                }
            }
            return;
        }
        int count = STYLES.length;
        int rowHeight = 32;
        for (int i = 0; i < count; i++) {
            int y = 40 + i * rowHeight;
            boolean current = editedWidget.style() == i;
            boolean hover = inside(mouseX, mouseY, 12, y, 328, rowHeight - 1);
            graphics.fill(
                    leftPos + 12,
                    topPos + y,
                    leftPos + 340,
                    topPos + y + rowHeight - 1,
                    choiceBackground(current, hover));
            String name = STYLES[i];
            String help = STYLE_HELP[i];
            text(graphics, (current ? "> " : "  ") + name, 18, y + 4, 310, current ? 0xFF83DEE2 : COLOR_TEXT);
            text(graphics, help, 30, y + 18, 304, COLOR_SECONDARY_TEXT);
            if (hover) {
                tooltip(graphics, List.of(Component.literal(name), Component.literal(help)), mouseX, mouseY);
            }
        }
    }

    private void drawItems(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        var items = matchingChoices();
        itemOffset = Math.clamp(itemOffset, 0, Math.max(0, items.size() - ITEM_VISIBLE_ROWS));
        for (int i = 0; i < ITEM_VISIBLE_ROWS && i + itemOffset < items.size(); i++) {
            Choice item = items.get(i + itemOffset);
            int y = 54 + i * 23;
            boolean hover = inside(mouseX, mouseY, 12, y, 328, 22);
            graphics.fill(
                    leftPos + 12, topPos + y, leftPos + 340, topPos + y + 22, hover ? COLOR_HOVERED_ROW : COLOR_ROW);
            graphics.item(item.stack(), leftPos + 16, topPos + y + 3);
            text(graphics, item.name(), 38, y + 7, 296, COLOR_TEXT);
            if (hover) {
                tooltip(
                        graphics,
                        List.of(Component.literal(item.name()), Component.literal(item.id())),
                        mouseX,
                        mouseY);
            }
        }
        text(
                graphics,
                items.isEmpty()
                        ? (isGasSource()
                                ? "Газы не найдены"
                                : isFluidSource() ? "Жидкости не найдены" : "Предметы не найдены")
                        : (itemOffset + 1)
                                + "–"
                                + Math.min(itemOffset + ITEM_VISIBLE_ROWS, items.size())
                                + " из "
                                + items.size(),
                12,
                199,
                328,
                COLOR_SECONDARY_TEXT);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        /* Custom labels use screen coordinates in extractBackground. */
    }

    private void drawLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        String heading =
                switch (page) {
                    case OVERVIEW -> "Информационный монитор";
                    case EDITOR -> addingRow ? "Новая строка" : "Настройка строки " + (selectedRowIndex + 1);
                    case SOURCE -> "Выберите источник данных";
                    case STYLE -> "Выберите вид отображения";
                    case ITEM ->
                            isGasSource()
                                    ? "Выберите газ для строки"
                                    : isFluidSource() ? "Выберите жидкость для строки" : "Выберите предмет для строки";
                    case PREVIEW -> "Вид и масштаб · предпросмотр";
                };
        var anchor = menu.getAnchor();
        if (page == Page.OVERVIEW && anchor != null) {
            heading += " · " + anchor.getPanelWidth() + "×" + anchor.getPanelHeight();
        }
        text(graphics, heading, 8, 8, 336, 0xFF7FD9E0);
        if (page == Page.OVERVIEW) {
            label(graphics, "Готовое оформление · Shift+ПКМ по экрану = настройки", 8, 24, 336);
            label(graphics, "Строки экрана · нажмите для настройки", 8, 65, 276);
            label(graphics, rows.size() + "/8", 304, 65, 40);
            if (dirty) {
                label(graphics, "Есть изменения", 120, 219, 116);
            }
        } else if (page == Page.EDITOR) {
            label(graphics, "Что показывать или делать", 12, 28, 328);
            label(graphics, "Как показывать", 12, 68, 328);
            label(
                    graphics,
                    editedWidget.source() == MonitorSettings.ACTION_REDSTONE
                            ? "Канал редстоун-маячка · пусто = все"
                            : "Подпись · необязательно",
                    12,
                    108,
                    328);
            if (needsItem()) {
                label(
                        graphics,
                        editedWidget.source() == MonitorSettings.ACTION_CRAFT
                                ? "Предмет для заказа автокрафта"
                                : isGasSource()
                                        ? "Газ для подсчёта"
                                        : isFluidSource() ? "Жидкость для подсчёта" : "Предмет для подсчёта / иконки",
                        12,
                        146,
                        328);
            }
            if (needsTarget()) {
                label(
                        graphics,
                        editedWidget.source() == MonitorSettings.ACTION_CRAFT
                                ? "Количество за 1 клик (1–1000)"
                                : "Полная шкала при",
                        12,
                        needsItem() ? 187 : 163,
                        210);
            } else if (!needsItem()) {
                label(
                        graphics,
                        isActionSource()
                                ? "Нажмите ПКМ прямо по этой кнопке на экране в мире"
                                : editedWidget.style() == MonitorSettings.BAR
                                        ? "Шкала рассчитывается по данным сети"
                                        : "Пустая подпись берётся из источника",
                        12,
                        160,
                        328);
            }
        }
        if (!message.isEmpty() && (page == Page.OVERVIEW || page == Page.EDITOR)) {
            text(graphics, message, 8, 202, 336, message.startsWith("Цель") ? 0xFFFF9494 : 0xFFB7BEC7);
            if (inside(mouseX, mouseY, 8, 199, 336, 12)) {
                tooltip(graphics, List.of(Component.literal(message)), mouseX, mouseY);
            }
        }
        if (page == Page.OVERVIEW && inside(mouseX, mouseY, 4, 4, 344, 16) && anchor != null) {
            List<Component> lines = new ArrayList<>();
            lines.add(
                    Component.literal(
                            anchor.isRectangular()
                                    ? anchor.getSnapshot().status()
                                    : "Соберите сплошной прямоугольник до 8×8. Все блоки должны смотреть в одну"
                                            + " сторону."));
            lines.add(Component.literal("Размер: " + scalePercent + "%. Настройка — «Вид и масштаб»."));
            for (var row : anchor.getSnapshot().rows()) {
                lines.add(
                        Component.literal(
                                (row.label().isEmpty() ? MonitorSamples.displayName(row.item()) : row.label())
                                        + ": "
                                        + row.detail()));
            }
            tooltip(graphics, lines, mouseX, mouseY);
        }
    }

    private void label(GuiGraphicsExtractor graphics, String value, int x, int y, int limit) {
        text(graphics, value, x, y, limit, COLOR_SECONDARY_TEXT);
    }

    private void text(GuiGraphicsExtractor graphics, String value, int x, int y, int limit, int color) {
        graphics.text(font, Component.literal(fit(value, limit)), leftPos + x, topPos + y, color, false);
    }

    private String fit(String value, int limit) {
        if (font.width(value) <= limit) {
            return value;
        }
        return font.width("…") > limit
                ? font.plainSubstrByWidth(value, Math.max(0, limit))
                : font.plainSubstrByWidth(value, Math.max(0, limit - font.width("…"))) + "…";
    }

    private void tooltip(GuiGraphicsExtractor graphics, List<Component> lines, int mouseX, int mouseY) {
        graphics.setTooltipForNextFrame(
                font,
                lines.stream()
                        .flatMap(line -> font.split(line, Math.max(80, Math.min(280, width - 24))).stream())
                        .toList(),
                mouseX,
                mouseY);
    }

    private boolean inside(double mouseX, double mouseY, int x, int y, int boxWidth, int rowHeight) {
        return mouseX >= leftPos + x
                && mouseX < leftPos + x + boxWidth
                && mouseY >= topPos + y
                && mouseY < topPos + y + rowHeight;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            if (page == Page.OVERVIEW && !saving && inside(event.x(), event.y(), 8, 78, 336, 100)) {
                int index = rowOffset + (int) (event.y() - topPos - 78) / 25;
                if (index < rows.size()) {
                    selectedRowIndex = index;
                    addingRow = false;
                    editedWidget = rows.get(index);
                    message = "";
                    show(Page.EDITOR);
                }
                return true;
            }
            if (page == Page.SOURCE) {
                int chosenSource = -1;
                if (!sourceActionsTab) {
                    for (int i = 0; i < SOURCE_DATA_COUNT; i++) {
                        int col = i / SOURCE_ROWS_PER_COL;
                        int row = i % SOURCE_ROWS_PER_COL;
                        int x = 12 + col * (SOURCE_COL_WIDTH + SOURCE_COL_GAP);
                        int y = SOURCE_LIST_TOP + row * SOURCE_ROW_HEIGHT;
                        if (inside(event.x(), event.y(), x, y, SOURCE_COL_WIDTH, SOURCE_ROW_HEIGHT - 2)) {
                            chosenSource = i;
                            break;
                        }
                    }
                } else {
                    for (int i = SOURCE_DATA_COUNT; i < SOURCES.length; i++) {
                        int row = i - SOURCE_DATA_COUNT;
                        int y = SOURCE_LIST_TOP + row * ACTION_ROW_HEIGHT;
                        if (inside(event.x(), event.y(), 12, y, 328, ACTION_ROW_HEIGHT - 2)) {
                            chosenSource = i;
                            break;
                        }
                    }
                }
                if (chosenSource >= 0) {
                    int previousSource = editedWidget.source();
                    editedWidget = editedWidget.withSource(chosenSource);
                    if (MonitorSettings.isActionSource(chosenSource)) {
                        editedWidget = editedWidget.withStyle(MonitorSettings.ICON);
                        if (chosenSource != MonitorSettings.ACTION_CRAFT
                                || previousSource == MonitorSettings.FLUID
                                || previousSource == MonitorSettings.GAS) {
                            editedWidget = editedWidget.withItem(MonitorSettings.defaultItemForSource(chosenSource));
                        }
                    } else if (chosenSource == MonitorSettings.FLUID && previousSource != MonitorSettings.FLUID) {
                        Identifier currentId = Identifier.tryParse(editedWidget.item());
                        boolean validFluid =
                                currentId != null
                                        && BuiltInRegistries.FLUID.containsKey(currentId)
                                        && BuiltInRegistries.FLUID.getValue(currentId) != Fluids.EMPTY;
                        if (!validFluid) {
                            editedWidget = editedWidget.withItem(MonitorSettings.defaultItemForSource(chosenSource));
                        }
                    } else if (chosenSource == MonitorSettings.GAS && previousSource != MonitorSettings.GAS) {
                        editedWidget = editedWidget.withItem(MonitorSettings.defaultItemForSource(chosenSource));
                    } else if (chosenSource != MonitorSettings.FLUID
                            && chosenSource != MonitorSettings.GAS
                            && (previousSource == MonitorSettings.FLUID
                                    || previousSource == MonitorSettings.GAS
                                    || MonitorSettings.isActionSource(previousSource)
                                    || chosenSource == MonitorSettings.TOTAL_ENERGY
                                    || chosenSource == MonitorSettings.EXPERIENCE
                                    || chosenSource == MonitorSettings.SOURCE
                                    || chosenSource == MonitorSettings.SOULS)) {
                        editedWidget = editedWidget.withItem(MonitorSettings.defaultItemForSource(chosenSource));
                    }
                    show(Page.EDITOR);
                    return true;
                }
            }
            if (page == Page.STYLE) {
                int rowHeight = 32;
                int count = STYLES.length;
                if (inside(event.x(), event.y(), 12, 40, 328, rowHeight * count)) {
                    int index = (int) (event.y() - topPos - 40) / rowHeight;
                    editedWidget = editedWidget.withStyle(index);
                    show(Page.EDITOR);
                    return true;
                }
            }
            if (page == Page.ITEM && inside(event.x(), event.y(), 12, 54, 328, 138)) {
                int index = itemOffset + (int) (event.y() - topPos - 54) / 23;
                if (index < matchingChoices().size()) {
                    editedWidget = editedWidget.withItem(matchingChoices().get(index).id());
                    show(Page.EDITOR);
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (page == Page.OVERVIEW && inside(mouseX, mouseY, 8, 78, 336, 100)) {
            rowOffset =
                    Math.clamp(rowOffset + (scrollY < 0 ? 1 : -1), 0, Math.max(0, rows.size() - OVERVIEW_VISIBLE_ROWS));
            return true;
        }
        if (page == Page.ITEM) {
            itemOffset =
                    Math.clamp(
                            itemOffset + (scrollY < 0 ? 1 : -1),
                            0,
                            Math.max(0, matchingChoices().size() - ITEM_VISIBLE_ROWS));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == KEY_ESCAPE && page != Page.OVERVIEW) {
            Page previous = page;
            Page next = MonitorNavigation.back(page, editedWidget != null);
            if (previous == Page.EDITOR || next == Page.OVERVIEW) {
                editedWidget = null;
                message = "";
            }
            show(next);
            return true;
        }
        // Navigation takes precedence over focused fields so Escape can always leave the preview/editor.
        for (EditBox box : new EditBox[] {labelBox, targetBox, searchBox}) {
            if (box != null && box.isFocused()) {
                box.keyPressed(event);
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        for (EditBox box : new EditBox[] {labelBox, targetBox, searchBox}) {
            if (box != null && box.isFocused()) {
                return box.charTyped(event);
            }
        }
        return super.charTyped(event);
    }

    private static int choiceBackground(boolean selected, boolean hovered) {
        if (selected) {
            return COLOR_SELECTED_CHOICE;
        }
        return hovered ? COLOR_HOVERED_CHOICE : COLOR_ROW;
    }
}
