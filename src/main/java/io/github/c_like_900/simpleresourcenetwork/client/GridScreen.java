package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.client.gui.GridViewport;
import io.github.c_like_900.simpleresourcenetwork.client.gui.TerminalFilterSidebar;
import io.github.c_like_900.simpleresourcenetwork.client.gui.WirelessTerminalTabs;
import io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellFeature;
import io.github.c_like_900.simpleresourcenetwork.essence.EssenceFeature;
import io.github.c_like_900.simpleresourcenetwork.experience.XpMath;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalSearch;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFormat;
import io.github.c_like_900.simpleresourcenetwork.fluid.client.FluidVisuals;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFormat;
import io.github.c_like_900.simpleresourcenetwork.gas.client.GasVisuals;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternResourceEntry;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.SlotPositioner;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.payload.GridActionPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.RequestCraftPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.TerminalChemicalClickPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.TerminalFluidClickPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.TerminalPoolClickPayload;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Unified Storage Grid Terminal displaying items, fluids, and single-resource essences (FE, XP, Source, Souls) inside a
 * single grid with All / Items / Fluids / Essences / Craft tabs, universal deposits from any tab, bucket/bottle/energy
 * interactions, sorting, wildcard search, and craft-order modal dialog.
 */
public class GridScreen extends AbstractContainerScreen<GridMenu> {

    private static final int COLOR_PANEL = 0xFF2A2A2E;
    private static final int COLOR_PANEL_BORDER = 0xFF4A4A52;
    private static final int COLOR_SLOT = 0xFF1E1E22;
    private static final int COLOR_SLOT_BORDER = 0xFF35353C;
    private static final int COLOR_CRAFT_ACCENT = 0xFFFFAA00;
    private static final int COLOR_COUNT_TEXT = 0xFFFFCC33;
    private static final int COLOR_MUTED_TEXT = 0xFF888888;
    private static final int COLOR_SECONDARY_TEXT = 0xFFAAAAAA;

    private static final int SLOT_PITCH = 18;
    private static final int MIN_VISIBLE_ROWS = 4;
    private static final int MAX_VISIBLE_ROWS = 18;
    private static final int INVENTORY_AND_TOOLBAR_HEIGHT = 130;
    private static final int CRAFTING_SECTION_HEIGHT = 76;
    private static final int CRAFTING_GRID_X = 35;
    private static final int CRAFTING_GRID_Y = 17;
    private static final int CRAFTING_RESULT_X = 135;
    private static final int WINDOW_VERTICAL_MARGIN = 24;
    private static final int DIALOG_WIDTH = 236;
    private static final int DIALOG_HEIGHT = 186;
    private static final int DIALOG_VISIBLE_INGREDIENTS = 5;
    private static final int MAX_ORDER_COUNT = 1000;
    private static final int MAX_INGREDIENT_EXPANSIONS = 50;
    private static final int KEY_ESCAPE = 256;

    private static final int CONTENT_X = 0;
    private static final int CONTENT_WIDTH = 186;

    public enum SortMode {
        COUNT("По кол-ву"),
        NAME("По имени"),
        MOD("По моду");

        private final String label;

        SortMode(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }

        public SortMode next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    public enum SortDirection {
        DESCENDING("⏷ Убыв."),
        ASCENDING("⏶ Возр.");

        private final String label;

        SortDirection(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }

        public SortDirection toggle() {
            return this == DESCENDING ? ASCENDING : DESCENDING;
        }
    }

    public enum TabFilter {
        ALL("Все"),
        ITEMS("Предметы"),
        FLUIDS("Жидкости"),
        GASES("Газы"),
        ESSENCES("Эссенции"),
        CRAFTABLE("Крафт");

        private final String label;

        TabFilter(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }

        public TabFilter next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    public enum EntryKind {
        ITEM,
        FLUID,
        CHEMICAL,
        POOL
    }

    public record DisplayEntry(
            EntryKind kind,
            ItemStack stack,
            boolean isCraftable,
            PatternData pattern,
            int storedCount,
            FluidResource fluid,
            ChemicalResource chemical,
            long resourceAmount,
            ResourceNetwork.PoolSummary pool) {
        static DisplayEntry item(ItemStack stack, boolean isCraftable, PatternData pattern, int storedCount) {
            return new DisplayEntry(
                    EntryKind.ITEM,
                    stack,
                    isCraftable,
                    pattern,
                    storedCount,
                    FluidResource.EMPTY,
                    ChemicalResource.EMPTY,
                    storedCount,
                    null);
        }

        static DisplayEntry fluid(FluidResource fluid, long amount) {
            return fluid(fluid, amount, false, null);
        }

        static DisplayEntry fluid(FluidResource fluid, long amount, boolean isCraftable, PatternData pattern) {
            return new DisplayEntry(
                    EntryKind.FLUID,
                    ItemStack.EMPTY,
                    isCraftable,
                    pattern,
                    0,
                    fluid,
                    ChemicalResource.EMPTY,
                    amount,
                    null);
        }

        static DisplayEntry chemical(ChemicalResource chemical, long amount) {
            return chemical(chemical, amount, false, null);
        }

        static DisplayEntry chemical(ChemicalResource chemical, long amount, boolean isCraftable, PatternData pattern) {
            return new DisplayEntry(
                    EntryKind.CHEMICAL,
                    ItemStack.EMPTY,
                    isCraftable,
                    pattern,
                    0,
                    FluidResource.EMPTY,
                    chemical,
                    amount,
                    null);
        }

        static DisplayEntry pool(ResourceNetwork.PoolSummary pool, ItemStack icon) {
            return new DisplayEntry(
                    EntryKind.POOL,
                    icon,
                    false,
                    null,
                    0,
                    FluidResource.EMPTY,
                    ChemicalResource.EMPTY,
                    pool.stored(),
                    pool);
        }

        long sortAmount() {
            return kind == EntryKind.ITEM ? storedCount : resourceAmount;
        }

        String displayName() {
            return switch (kind) {
                case ITEM -> stack.getHoverName().getString();
                case FLUID -> fluid.getHoverName().getString();
                case CHEMICAL -> chemical.getHoverName().getString();
                case POOL -> poolDisplayName(pool.type());
            };
        }

        String modNamespace() {
            return switch (kind) {
                case ITEM -> BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
                case FLUID -> BuiltInRegistries.FLUID.getKey(fluid.getFluid()).getNamespace();
                case CHEMICAL -> chemical.namespace();
                case POOL -> SimpleResourceNetwork.MODID;
            };
        }
    }

    public record IngredientRequirement(
            EntryKind kind,
            ItemStack item,
            FluidResource fluid,
            ChemicalResource chemical,
            long countNeeded,
            long countInStorage,
            long countToCraft,
            boolean isSubCraft) {
        static IngredientRequirement ofItem(
                ItemStack item, long countNeeded, long countInStorage, long countToCraft, boolean isSubCraft) {
            return new IngredientRequirement(
                    EntryKind.ITEM,
                    item,
                    FluidResource.EMPTY,
                    ChemicalResource.EMPTY,
                    countNeeded,
                    countInStorage,
                    countToCraft,
                    isSubCraft);
        }

        static IngredientRequirement ofFluid(
                FluidResource fluid, long countNeeded, long countInStorage, long countToCraft, boolean isSubCraft) {
            return new IngredientRequirement(
                    EntryKind.FLUID,
                    ItemStack.EMPTY,
                    fluid,
                    ChemicalResource.EMPTY,
                    countNeeded,
                    countInStorage,
                    countToCraft,
                    isSubCraft);
        }

        static IngredientRequirement ofChemical(
                ChemicalResource chemical,
                long countNeeded,
                long countInStorage,
                long countToCraft,
                boolean isSubCraft) {
            return new IngredientRequirement(
                    EntryKind.CHEMICAL,
                    ItemStack.EMPTY,
                    FluidResource.EMPTY,
                    chemical,
                    countNeeded,
                    countInStorage,
                    countToCraft,
                    isSubCraft);
        }
    }

    private EditBox searchBox;
    private TerminalFilterSidebar filterSidebar;
    private int scrollOffset = 0;
    private int dialogScrollOffset = 0;
    public static final int ITEMS_PER_ROW = 9;
    private int visibleRows = 7;

    private SortMode sortMode = SortMode.COUNT;
    private SortDirection sortDirection = SortDirection.DESCENDING;
    private TabFilter currentTab = TabFilter.ALL;

    private DarkButton sortModeButton;
    private DarkButton sortDirectionButton;
    private DarkButton tabFilterButton;
    private boolean isScrolling = false;
    private final Map<NetworkPoolType, ItemStack> poolIcons = new EnumMap<>(NetworkPoolType.class);

    // Craft Request Modal Dialog
    private boolean dialogOpen = false;
    private PatternData dialogPattern = null;
    private int orderCount = 1;

    public static int calculateDesiredHeight(int windowHeight) {
        return calculateDesiredHeight(windowHeight, false);
    }

    private static int calculateDesiredHeight(int windowHeight, boolean crafting) {
        int craftingHeight = crafting ? CRAFTING_SECTION_HEIGHT : 0;
        return INVENTORY_AND_TOOLBAR_HEIGHT
                + calculateVisibleRows(windowHeight, crafting) * SLOT_PITCH
                + craftingHeight;
    }

    private static int calculateVisibleRows(int windowHeight, boolean crafting) {
        int availableHeight = windowHeight - WINDOW_VERTICAL_MARGIN;
        int craftingHeight = crafting ? CRAFTING_SECTION_HEIGHT : 0;
        int calculatedRows = (availableHeight - INVENTORY_AND_TOOLBAR_HEIGHT - craftingHeight) / SLOT_PITCH;
        int minimumRows = crafting ? 1 : MIN_VISIBLE_ROWS;
        return Math.clamp(calculatedRows, minimumRows, MAX_VISIBLE_ROWS);
    }

    public GridScreen(GridMenu menu, Inventory playerInventory, Component title) {
        super(
                menu,
                playerInventory,
                title,
                CONTENT_X + CONTENT_WIDTH,
                calculateDesiredHeight(
                        Minecraft.getInstance() != null && Minecraft.getInstance().getWindow() != null
                                ? Minecraft.getInstance().getWindow().getGuiScaledHeight()
                                : 256,
                        menu.canCraft()));
        this.visibleRows = (imageHeight - INVENTORY_AND_TOOLBAR_HEIGHT - craftingHeight()) / SLOT_PITCH;
    }

    @Override
    protected void init() {
        this.visibleRows = calculateVisibleRows(height, menu.canCraft());
        int targetImageHeight = INVENTORY_AND_TOOLBAR_HEIGHT + this.visibleRows * SLOT_PITCH + craftingHeight();
        ScreenHelper.setImageHeight(this, targetImageHeight);

        super.init();
        if (menu.isWireless()) {
            leftPos = WirelessTerminalTabs.centeredLeft(width, imageWidth);
            WirelessTerminalTabs.add(
                    b -> addRenderableWidget(b),
                    menu.containerId,
                    leftPos + imageWidth,
                    topPos,
                    imageHeight,
                    0,
                    menu.getTerminalData());
        }

        filterSidebar =
                new TerminalFilterSidebar(
                        menu.terminalFilterState(),
                        font,
                        leftPos - TerminalFilterSidebar.BOOKMARK_WIDTH + 1,
                        topPos + 6,
                        TerminalFilterSidebar.BOOKMARK_WIDTH,
                        imageHeight - 12,
                        false,
                        () -> scrollOffset = 0,
                        () -> {
                            if (minecraft != null && minecraft.gameMode != null) {
                                minecraft.gameMode.handleInventoryButtonClick(
                                        menu.containerId, GridMenu.OPEN_FILTERS_BUTTON);
                            }
                        });

        int inventoryStartX = CONTENT_X + 7;
        int inventoryStartY = inventoryStartY();
        int hotbarY = inventoryStartY + 58;
        this.inventoryLabelX = inventoryStartX;
        this.inventoryLabelY = inventoryStartY - 11;

        SlotPositioner.positionInventorySlots(this.menu, inventoryStartX, inventoryStartY, hotbarY);
        int craftingGridY = craftingTop() + CRAFTING_GRID_Y;
        SlotPositioner.setSlotPosition(
                menu.slots.get(GridMenu.RESULT_SLOT), CONTENT_X + CRAFTING_RESULT_X, craftingGridY + SLOT_PITCH);
        for (int i = 0; i < 9; i++) {
            SlotPositioner.setSlotPosition(
                    menu.slots.get(GridMenu.CRAFT_START + i),
                    CONTENT_X + CRAFTING_GRID_X + i % 3 * SLOT_PITCH,
                    craftingGridY + i / 3 * SLOT_PITCH);
        }

        // Search bar: x = leftPos + 60, y = topPos + 4, width = 100 (leaving 16px on right for Stock Keeper button)
        this.searchBox =
                new EditBox(this.font, contentLeft() + 60, this.topPos + 4, 100, 11, Component.literal("Search"));
        this.searchBox.setMaxLength(64);
        this.searchBox.setBordered(false);
        this.searchBox.setVisible(true);
        this.searchBox.setTextColor(0xFFFFFF);
        this.searchBox.setTooltip(
                Tooltip.create(
                        Component.literal(
                                "Поиск по названию или ID\n"
                                        + "#тег — поиск по тегам\n"
                                        + "@мод — поиск по моду\n"
                                        + "* — любые символы (напр. #*rod)")));
        this.addRenderableWidget(this.searchBox);

        DarkButton stockButton =
                DarkButton.builder(
                                Component.literal("⚖"),
                                b -> {
                                    if (minecraft != null && minecraft.gameMode != null) {
                                        minecraft.gameMode.handleInventoryButtonClick(
                                                menu.containerId, GridMenu.OPEN_STOCK_KEEPER_BUTTON);
                                    }
                                })
                        .bounds(contentLeft() + 164, this.topPos + 3, 15, 13)
                        .build();
        stockButton.active = menu.canRequestCraft();
        stockButton.setTooltip(
                Tooltip.create(
                        Component.literal(
                                menu.canRequestCraft()
                                        ? "Автозапас (Мин / Макс)\nНастройка автоматического поддержания ресурсов"
                                        : "Автозапас — откройте ветку заказов в развитии терминала")));
        this.addRenderableWidget(stockButton);

        // Top Toolbar right above the unified grid (y = topPos + 18)
        // 1. Tab filter button [ Все ] / [ Предметы ] / [ Жидкости ] / [ Эссенции ] / [ Крафт ]
        this.tabFilterButton =
                this.addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(currentTab.getLabel()),
                                        b -> {
                                            currentTab = currentTab.next();
                                            if (currentTab == TabFilter.CRAFTABLE && !menu.canRequestCraft()) {
                                                currentTab = currentTab.next();
                                            }
                                            b.setMessage(Component.literal(currentTab.getLabel()));
                                            scrollOffset = 0;
                                        })
                                .bounds(contentLeft() + 7, this.topPos + 18, 56, 13)
                                .build());

        // 2. Sorting mode button [ По кол-ву ] / [ По имени ] / [ По моду ]
        this.sortModeButton =
                this.addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(sortMode.getLabel()),
                                        b -> {
                                            sortMode = sortMode.next();
                                            b.setMessage(Component.literal(sortMode.getLabel()));
                                        })
                                .bounds(contentLeft() + 65, this.topPos + 18, 62, 13)
                                .build());

        // 3. Sorting direction button [ ⏷ Убыв. ] / [ ⏶ Возр. ]
        this.sortDirectionButton =
                this.addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(sortDirection.getLabel()),
                                        b -> {
                                            sortDirection = sortDirection.toggle();
                                            b.setMessage(Component.literal(sortDirection.getLabel()));
                                        })
                                .bounds(contentLeft() + 129, this.topPos + 18, 50, 13)
                                .build());
    }

    private int craftingHeight() {
        return menu.canCraft() ? CRAFTING_SECTION_HEIGHT : 0;
    }

    private int craftingTop() {
        return 36 + visibleRows * SLOT_PITCH;
    }

    private int inventoryStartY() {
        return 48 + visibleRows * SLOT_PITCH + craftingHeight();
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return super.hasClickedOutside(mouseX, mouseY, left, top)
                && (filterSidebar == null || !filterSidebar.containsPoint(mouseX, mouseY))
                && (!menu.isWireless()
                        || !WirelessTerminalTabs.containsColumn(mouseX, mouseY, left + imageWidth, top, imageHeight));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.dialogOpen) {
            if (event.key() == KEY_ESCAPE) {
                this.dialogOpen = false;
                return true;
            }
        }
        if (this.searchBox != null && this.searchBox.isFocused()) {
            if (event.key() == KEY_ESCAPE) {
                this.searchBox.setFocused(false);
                return true;
            }
            if (this.searchBox.keyPressed(event)) {
                this.scrollOffset = 0;
                return true;
            }
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (this.searchBox != null && this.searchBox.isFocused()) {
            if (this.searchBox.charTyped(event)) {
                this.scrollOffset = 0;
                return true;
            }
        }
        return super.charTyped(event);
    }

    public List<DisplayEntry> getFilteredEntries() {
        List<DisplayEntry> list = new ArrayList<>();
        boolean customItemFilter = menu.terminalFilterState().selected() != null;
        List<PatternData> patterns = menu.getCraftablePatterns();

        // Index fluid-only and gas-only craftable patterns for ALL / FLUIDS / GASES / CRAFTABLE tabs
        Map<Identifier, PatternData> fluidPatternMap = new LinkedHashMap<>();
        Map<Identifier, PatternData> chemicalPatternMap = new LinkedHashMap<>();
        for (PatternData pattern : patterns) {
            if (pattern == null || !pattern.isValid() || !pattern.hasResourceOutputs()) {
                continue;
            }
            if (!pattern.hasItemOutputs()) {
                PatternResourceEntry primary = pattern.primaryResourceOutput();
                if (primary != null) {
                    if (primary.kind() == PatternResourceEntry.Kind.FLUID) {
                        fluidPatternMap.putIfAbsent(primary.resourceId(), pattern);
                    } else {
                        chemicalPatternMap.putIfAbsent(primary.resourceId(), pattern);
                    }
                }
            }
        }

        // 1. Items (stored + craftable)
        if (currentTab == TabFilter.ALL || currentTab == TabFilter.ITEMS || currentTab == TabFilter.CRAFTABLE) {
            List<ItemStack> stored = menu.getStoredItems();
            Map<String, PatternData> patternMap = new HashMap<>();
            for (PatternData pattern : patterns) {
                if (pattern != null && pattern.isValid() && pattern.hasItemOutputs()) {
                    String key = BuiltInRegistries.ITEM.getKey(pattern.output().getItem()).toString();
                    patternMap.put(key, pattern);
                }
            }
            Set<String> addedItemKeys = new HashSet<>();
            var level = minecraft != null ? minecraft.level : null;
            for (ItemStack storedStack : stored) {
                if (storedStack.isEmpty()) {
                    continue;
                }
                String key = BuiltInRegistries.ITEM.getKey(storedStack.getItem()).toString();
                addedItemKeys.add(key);
                PatternData pattern = patternMap.get(key);
                if (currentTab == TabFilter.CRAFTABLE && pattern == null) {
                    continue;
                }
                if (menu.terminalFilterState().matches(storedStack, level)) {
                    list.add(DisplayEntry.item(storedStack, pattern != null, pattern, storedStack.getCount()));
                }
            }
            for (PatternData pattern : patterns) {
                if (pattern != null && pattern.isValid() && pattern.hasItemOutputs()) {
                    String key = BuiltInRegistries.ITEM.getKey(pattern.output().getItem()).toString();
                    if (!addedItemKeys.contains(key)) {
                        addedItemKeys.add(key);
                        ItemStack output = pattern.output().copyWithCount(1);
                        if (menu.terminalFilterState().matches(output, level)) {
                            list.add(DisplayEntry.item(output, true, pattern, 0));
                        }
                    }
                }
            }
        }

        // 2. Fluids (shown in ALL/CRAFTABLE when no item-specific bookmark is active, and in FLUIDS)
        if ((currentTab == TabFilter.ALL && !customItemFilter)
                || (currentTab == TabFilter.CRAFTABLE && !customItemFilter)
                || currentTab == TabFilter.FLUIDS) {
            Set<Identifier> addedFluids = new HashSet<>();
            for (ResourceNetwork.FluidEntry fluidEntry : menu.getStoredFluids()) {
                if (fluidEntry != null && !fluidEntry.resource().isEmpty() && fluidEntry.amount() > 0L) {
                    Identifier fluidId = BuiltInRegistries.FLUID.getKey(fluidEntry.resource().getFluid());
                    PatternData fluidPattern = fluidId != null ? fluidPatternMap.get(fluidId) : null;
                    if (currentTab == TabFilter.CRAFTABLE && fluidPattern == null) {
                        continue;
                    }
                    if (fluidId != null) {
                        addedFluids.add(fluidId);
                    }
                    list.add(
                            DisplayEntry.fluid(
                                    fluidEntry.resource(), fluidEntry.amount(), fluidPattern != null, fluidPattern));
                }
            }
            for (Map.Entry<Identifier, PatternData> entry : fluidPatternMap.entrySet()) {
                if (addedFluids.contains(entry.getKey())) {
                    continue;
                }
                PatternResourceEntry primary = entry.getValue().primaryResourceOutput();
                FluidResource fluid = primary != null ? primary.toFluidResource() : null;
                if (fluid != null && !fluid.isEmpty()) {
                    list.add(DisplayEntry.fluid(fluid, 0L, true, entry.getValue()));
                }
            }
        }

        // 2b. Gases / Mekanism chemicals (shown in ALL/CRAFTABLE when no item-specific bookmark is active, and in
        // GASES)
        if ((currentTab == TabFilter.ALL && !customItemFilter)
                || (currentTab == TabFilter.CRAFTABLE && !customItemFilter)
                || currentTab == TabFilter.GASES) {
            Set<Identifier> addedChemicals = new HashSet<>();
            for (ResourceNetwork.ChemicalEntry chemicalEntry : menu.getStoredChemicals()) {
                if (chemicalEntry != null && !chemicalEntry.resource().isEmpty() && chemicalEntry.amount() > 0L) {
                    Identifier chemId = chemicalEntry.resource().id();
                    PatternData chemPattern = chemicalPatternMap.get(chemId);
                    if (currentTab == TabFilter.CRAFTABLE && chemPattern == null) {
                        continue;
                    }
                    addedChemicals.add(chemId);
                    list.add(
                            DisplayEntry.chemical(
                                    chemicalEntry.resource(),
                                    chemicalEntry.amount(),
                                    chemPattern != null,
                                    chemPattern));
                }
            }
            for (Map.Entry<Identifier, PatternData> entry : chemicalPatternMap.entrySet()) {
                if (addedChemicals.contains(entry.getKey())) {
                    continue;
                }
                ChemicalResource chem = ChemicalResource.of(entry.getKey());
                if (!chem.isEmpty()) {
                    list.add(DisplayEntry.chemical(chem, 0L, true, entry.getValue()));
                }
            }
        }

        // 3. Essences / single-resource pools (Energy, XP, Source, Souls)
        if ((currentTab == TabFilter.ALL && !customItemFilter) || currentTab == TabFilter.ESSENCES) {
            for (ResourceNetwork.PoolSummary pool : menu.getNetworkPools()) {
                if (pool == null) {
                    continue;
                }
                boolean visible =
                        currentTab == TabFilter.ESSENCES
                                ? (pool.stored() > 0L || pool.capacity() > 0L)
                                : pool.stored() > 0L;
                if (visible) {
                    list.add(DisplayEntry.pool(pool, poolIcon(pool.type())));
                }
            }
        }

        // Search filter across all resource types
        if (searchBox != null && !searchBox.getValue().trim().isEmpty()) {
            String filter = searchBox.getValue().trim();
            list.removeIf(
                    entry ->
                            switch (entry.kind()) {
                                case ITEM -> !TerminalSearch.matches(entry.stack(), filter);
                                case FLUID -> !TerminalSearch.matchesFluid(entry.fluid(), filter);
                                case CHEMICAL -> !TerminalSearch.matchesChemical(entry.chemical(), filter);
                                case POOL -> !matchesPoolSearch(entry.pool().type(), filter);
                            });
        }

        // Unified sorting
        Comparator<DisplayEntry> comparator =
                switch (sortMode) {
                    case COUNT -> Comparator.comparingLong(DisplayEntry::sortAmount);
                    case NAME -> Comparator.comparing(DisplayEntry::displayName, String.CASE_INSENSITIVE_ORDER);
                    case MOD -> Comparator.comparing(DisplayEntry::modNamespace, String.CASE_INSENSITIVE_ORDER);
                };
        if (sortDirection == SortDirection.DESCENDING) {
            comparator = comparator.reversed();
        }
        if (sortMode != SortMode.NAME) {
            comparator = comparator.thenComparing(DisplayEntry::displayName, String.CASE_INSENSITIVE_ORDER);
        }

        list.sort(comparator);
        scrollOffset = GridViewport.clampOffset(scrollOffset, list.size(), ITEMS_PER_ROW, visibleRows);
        return list;
    }

    private ItemStack poolIcon(NetworkPoolType type) {
        return poolIcons.computeIfAbsent(
                type,
                key ->
                        switch (key) {
                            case ENERGY -> new ItemStack(EnergyCellFeature.ITEM.get());
                            case EXPERIENCE -> new ItemStack(Items.EXPERIENCE_BOTTLE);
                            case SOURCE -> new ItemStack(EssenceFeature.SOURCE_ITEM.get());
                            case SOULS -> new ItemStack(EssenceFeature.SOUL_ITEM.get());
                        });
    }

    private List<IngredientRequirement> calculateIngredients(PatternData rootPattern, int orderCount) {
        if (rootPattern == null || !rootPattern.isValid() || orderCount <= 0) {
            return Collections.emptyList();
        }

        List<PatternData> allPatterns = menu.getCraftablePatterns();
        List<ItemStack> stored = menu.getStoredItems();
        List<ResourceNetwork.FluidEntry> storedFluids = menu.getStoredFluids();
        List<ResourceNetwork.ChemicalEntry> storedChemicals = menu.getStoredChemicals();

        Map<String, Integer> virtualStorage = new HashMap<>();
        Map<String, ItemStack> sampleItems = new LinkedHashMap<>();
        for (ItemStack storedStack : stored) {
            if (storedStack != null && !storedStack.isEmpty()) {
                String key = BuiltInRegistries.ITEM.getKey(storedStack.getItem()).toString();
                virtualStorage.put(key, virtualStorage.getOrDefault(key, 0) + storedStack.getCount());
                sampleItems.putIfAbsent(key, storedStack.copyWithCount(1));
            }
        }

        Map<String, Long> virtualResources = new HashMap<>();
        Map<String, Long> realResources = new HashMap<>();
        Map<String, PatternResourceEntry> sampleResources = new LinkedHashMap<>();
        for (ResourceNetwork.FluidEntry fe : storedFluids) {
            if (fe != null && !fe.resource().isEmpty() && fe.amount() > 0L) {
                Identifier id = BuiltInRegistries.FLUID.getKey(fe.resource().getFluid());
                if (id != null) {
                    String key = "fluid:" + id;
                    virtualResources.merge(key, fe.amount(), Long::sum);
                    realResources.merge(key, fe.amount(), Long::sum);
                }
            }
        }
        for (ResourceNetwork.ChemicalEntry ce : storedChemicals) {
            if (ce != null && !ce.resource().isEmpty() && ce.amount() > 0L) {
                String key = "gas:" + ce.resource().id();
                virtualResources.merge(key, ce.amount(), Long::sum);
                realResources.merge(key, ce.amount(), Long::sum);
            }
        }

        Map<String, Integer> rawNeeded = new LinkedHashMap<>();
        Map<String, Integer> toCraftCounts = new LinkedHashMap<>();
        Map<String, Long> rawResNeeded = new LinkedHashMap<>();
        Map<String, Long> toCraftResCounts = new LinkedHashMap<>();

        record CraftGoal(ItemStack stack, int count) {}
        record ResourceGoal(PatternResourceEntry entry, long amount) {}
        Deque<CraftGoal> itemQueue = new ArrayDeque<>();
        Deque<ResourceGoal> resQueue = new ArrayDeque<>();

        int rootCycles =
                rootPattern.hasItemOutputs()
                        ? (int) Math.ceil((double) orderCount / Math.max(1, rootPattern.output().getCount()))
                        : orderCount;
        for (ItemStack input : rootPattern.inputs()) {
            if (input != null && !input.isEmpty()) {
                itemQueue.add(new CraftGoal(input, input.getCount() * rootCycles));
            }
        }
        for (PatternResourceEntry resInput : rootPattern.resourceInputs()) {
            if (resInput != null) {
                resQueue.add(new ResourceGoal(resInput, resInput.amount() * (long) rootCycles));
            }
        }

        Set<String> visitedItems = new HashSet<>();
        Set<String> visitedResources = new HashSet<>();
        int iterations = 0;

        while ((!itemQueue.isEmpty() || !resQueue.isEmpty()) && iterations++ < MAX_INGREDIENT_EXPANSIONS) {
            if (!itemQueue.isEmpty()) {
                CraftGoal goal = itemQueue.poll();
                ItemStack item = goal.stack();
                String key = BuiltInRegistries.ITEM.getKey(item.getItem()).toString();
                sampleItems.putIfAbsent(key, item.copyWithCount(1));

                int needed = goal.count();
                int inVirtual = virtualStorage.getOrDefault(key, 0);

                if (inVirtual >= needed) {
                    virtualStorage.put(key, inVirtual - needed);
                    rawNeeded.put(key, rawNeeded.getOrDefault(key, 0) + needed);
                } else {
                    int available = inVirtual;
                    virtualStorage.put(key, 0);
                    if (available > 0) {
                        rawNeeded.put(key, rawNeeded.getOrDefault(key, 0) + available);
                    }
                    int deficit = needed - available;

                    PatternData subPattern = null;
                    for (PatternData pattern : allPatterns) {
                        if (pattern != null
                                && pattern.isValid()
                                && pattern.hasItemOutputs()
                                && ItemStack.isSameItemSameComponents(pattern.output(), item)) {
                            subPattern = pattern;
                            break;
                        }
                    }

                    if (subPattern != null && !visitedItems.contains(key)) {
                        visitedItems.add(key);
                        int perSubCraft = Math.max(1, subPattern.output().getCount());
                        int subCycles = (int) Math.ceil((double) deficit / perSubCraft);
                        toCraftCounts.put(key, toCraftCounts.getOrDefault(key, 0) + subCycles * perSubCraft);

                        for (ItemStack subInput : subPattern.inputs()) {
                            if (subInput != null && !subInput.isEmpty()) {
                                itemQueue.add(new CraftGoal(subInput, subInput.getCount() * subCycles));
                            }
                        }
                        for (PatternResourceEntry subRes : subPattern.resourceInputs()) {
                            if (subRes != null) {
                                resQueue.add(new ResourceGoal(subRes, subRes.amount() * (long) subCycles));
                            }
                        }
                    } else {
                        rawNeeded.put(key, rawNeeded.getOrDefault(key, 0) + deficit);
                    }
                }
            } else {
                ResourceGoal goal = resQueue.poll();
                PatternResourceEntry entry = goal.entry();
                String key = entry.kind().key() + ":" + entry.resourceId();
                sampleResources.putIfAbsent(key, entry);

                long needed = goal.amount();
                long inVirtual = virtualResources.getOrDefault(key, 0L);
                if (inVirtual >= needed) {
                    virtualResources.put(key, inVirtual - needed);
                    rawResNeeded.merge(key, needed, Long::sum);
                } else {
                    long available = inVirtual;
                    virtualResources.put(key, 0L);
                    if (available > 0L) {
                        rawResNeeded.merge(key, available, Long::sum);
                    }
                    long deficit = needed - available;

                    PatternData subPattern = findClientResourcePattern(allPatterns, entry);
                    if (subPattern != null && !visitedResources.contains(key)) {
                        visitedResources.add(key);
                        long producedPerCycle = 0L;
                        for (PatternResourceEntry ro : subPattern.resourceOutputs()) {
                            if (ro.sameType(entry)) {
                                producedPerCycle += ro.amount();
                            }
                        }
                        long subCycles =
                                producedPerCycle > 0L ? (deficit + producedPerCycle - 1L) / producedPerCycle : 0L;
                        if (subCycles > 0L && subCycles <= Integer.MAX_VALUE) {
                            toCraftResCounts.merge(key, subCycles * producedPerCycle, Long::sum);
                            for (ItemStack subInput : subPattern.inputs()) {
                                if (subInput != null && !subInput.isEmpty()) {
                                    itemQueue.add(
                                            new CraftGoal(
                                                    subInput,
                                                    (int)
                                                            Math.min(
                                                                    Integer.MAX_VALUE,
                                                                    subInput.getCount() * subCycles)));
                                }
                            }
                            for (PatternResourceEntry subRes : subPattern.resourceInputs()) {
                                if (subRes != null) {
                                    resQueue.add(new ResourceGoal(subRes, subRes.amount() * subCycles));
                                }
                            }
                        } else {
                            rawResNeeded.merge(key, deficit, Long::sum);
                        }
                    } else {
                        rawResNeeded.merge(key, deficit, Long::sum);
                    }
                }
            }
        }

        List<IngredientRequirement> result = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : toCraftCounts.entrySet()) {
            String key = entry.getKey();
            ItemStack sample = sampleItems.get(key);
            int toCraft = entry.getValue();
            int inStorage = 0;
            for (ItemStack storedStack : stored) {
                if (ItemStack.isSameItemSameComponents(storedStack, sample)) {
                    inStorage += storedStack.getCount();
                }
            }
            int totalNeeded = rawNeeded.getOrDefault(key, 0) + toCraft;
            result.add(IngredientRequirement.ofItem(sample, totalNeeded, inStorage, toCraft, true));
        }

        for (Map.Entry<String, Long> entry : toCraftResCounts.entrySet()) {
            String key = entry.getKey();
            PatternResourceEntry sample = sampleResources.get(key);
            long toCraft = entry.getValue();
            long inStorage = realResources.getOrDefault(key, 0L);
            long totalNeeded = rawResNeeded.getOrDefault(key, 0L) + toCraft;
            addResourceRequirement(result, sample, totalNeeded, inStorage, toCraft, true);
        }

        for (Map.Entry<String, Integer> entry : rawNeeded.entrySet()) {
            String key = entry.getKey();
            if (toCraftCounts.containsKey(key)) {
                continue;
            }
            ItemStack sample = sampleItems.get(key);
            int needed = entry.getValue();
            int inStorage = 0;
            for (ItemStack storedStack : stored) {
                if (ItemStack.isSameItemSameComponents(storedStack, sample)) {
                    inStorage += storedStack.getCount();
                }
            }
            result.add(IngredientRequirement.ofItem(sample, needed, inStorage, 0, false));
        }

        for (Map.Entry<String, Long> entry : rawResNeeded.entrySet()) {
            String key = entry.getKey();
            if (toCraftResCounts.containsKey(key)) {
                continue;
            }
            PatternResourceEntry sample = sampleResources.get(key);
            long needed = entry.getValue();
            long inStorage = realResources.getOrDefault(key, 0L);
            addResourceRequirement(result, sample, needed, inStorage, 0L, false);
        }

        return result;
    }

    private static PatternData findClientResourcePattern(List<PatternData> allPatterns, PatternResourceEntry target) {
        PatternData fallback = null;
        for (PatternData pattern : allPatterns) {
            if (pattern == null || !pattern.isValid() || !pattern.hasResourceOutputs()) {
                continue;
            }
            if (!pattern.hasItemOutputs() && target.sameType(pattern.primaryResourceOutput())) {
                return pattern;
            }
            if (fallback == null) {
                for (PatternResourceEntry ro : pattern.resourceOutputs()) {
                    if (ro.sameType(target)) {
                        fallback = pattern;
                        break;
                    }
                }
            }
        }
        return fallback;
    }

    private static void addResourceRequirement(
            List<IngredientRequirement> out,
            PatternResourceEntry sample,
            long needed,
            long inStorage,
            long toCraft,
            boolean isSubCraft) {
        if (sample == null) {
            return;
        }
        if (sample.kind() == PatternResourceEntry.Kind.FLUID) {
            FluidResource fluid = sample.toFluidResource();
            if (fluid != null && !fluid.isEmpty()) {
                out.add(IngredientRequirement.ofFluid(fluid, needed, inStorage, toCraft, isSubCraft));
            }
        } else {
            ChemicalResource chem = sample.toChemicalResource();
            if (chem != null && !chem.isEmpty()) {
                out.add(IngredientRequirement.ofChemical(chem, needed, inStorage, toCraft, isSubCraft));
            }
        }
    }

    public static String formatCount(int count) {
        if (count < 1000) {
            return String.valueOf(count);
        } else if (count < 10000) {
            String formattedCount = String.format(Locale.ROOT, "%.1fk", count / 1000.0);
            return formattedCount.endsWith(".0k") ? (count / 1000) + "k" : formattedCount;
        } else if (count < 1000000) {
            return (count / 1000) + "k";
        } else {
            String formattedCount = String.format(Locale.ROOT, "%.1fM", count / 1000000.0);
            return formattedCount.endsWith(".0M") ? (count / 1000000) + "M" : formattedCount;
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        int x = contentLeft();
        int y = this.topPos;

        extractor.fill(x, y, x + CONTENT_WIDTH, y + this.imageHeight, COLOR_PANEL);
        extractor.outline(x, y, CONTENT_WIDTH, this.imageHeight, COLOR_PANEL_BORDER);
        extractor.outline(x + 1, y + 1, CONTENT_WIDTH - 2, this.imageHeight - 2, 0xFF18181A);
        if (filterSidebar != null) {
            filterSidebar.draw(extractor, mouseX, mouseY);
        }
        if (menu.canCraft()) {
            int craftY = topPos + craftingTop();
            extractor.fill(x + 6, craftY, x + CONTENT_WIDTH - 6, craftY + 1, COLOR_PANEL_BORDER);
            extractor.fill(
                    x + 6,
                    craftY + CRAFTING_SECTION_HEIGHT - 2,
                    x + CONTENT_WIDTH - 6,
                    craftY + CRAFTING_SECTION_HEIGHT - 1,
                    COLOR_PANEL_BORDER);
            extractor.text(
                    font,
                    Component.translatable("gui.simple_resource_network.terminal_crafting"),
                    x + 7,
                    craftY + 4,
                    0xFFE0E0E0,
                    false);
            extractor.text(font, Component.literal("→"), x + 107, craftY + 39, COLOR_SECONDARY_TEXT, false);
            for (int i = GridMenu.RESULT_SLOT; i < GridMenu.CRAFT_END; i++) {
                var slot = menu.slots.get(i);
                int sx = leftPos + slot.x - 1, sy = topPos + slot.y - 1;
                extractor.fill(sx, sy, sx + 18, sy + 18, COLOR_SLOT);
                extractor.outline(sx, sy, 18, 18, 0xFF53535C);
            }
        }

        // Search bar background
        extractor.fill(x + 58, y + 3, x + 162, y + 16, 0xFF18181C);
        extractor.outline(x + 58, y + 3, 104, 13, 0xFF5A5A62);

        List<DisplayEntry> entries = drawStorageGridFrame(extractor, mouseX, mouseY, x, y);

        int inventoryStartX = x + 7;
        int inventoryStartY = y + inventoryStartY();
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                int sx = inventoryStartX + column * SLOT_PITCH - 1;
                int sy = inventoryStartY + row * SLOT_PITCH - 1;
                extractor.fill(sx, sy, sx + 18, sy + 18, COLOR_SLOT);
                extractor.outline(sx, sy, 18, 18, COLOR_SLOT_BORDER);
            }
        }

        int hotbarY = inventoryStartY + 58;
        for (int column = 0; column < 9; column++) {
            int sx = inventoryStartX + column * SLOT_PITCH - 1;
            extractor.fill(sx, hotbarY - 1, sx + 18, hotbarY + 17, COLOR_SLOT);
            extractor.outline(sx, hotbarY - 1, 18, 18, COLOR_SLOT_BORDER);
        }

        drawStoredItems(extractor, entries, mouseX, mouseY, x, y);
    }

    private void renderCraftDialog(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        int dialogWidth = DIALOG_WIDTH;
        int dialogHeight = DIALOG_HEIGHT;
        int dialogX = (this.width - dialogWidth) / 2;
        int dialogY = (this.height - dialogHeight) / 2;

        extractor.fill(0, 0, this.width, this.height, 0x85000000);
        extractor.fill(dialogX, dialogY, dialogX + dialogWidth, dialogY + dialogHeight, 0xFF232226);
        extractor.outline(dialogX, dialogY, dialogWidth, dialogHeight, 0xFF4A4A54);
        extractor.outline(dialogX + 1, dialogY + 1, dialogWidth - 2, dialogHeight - 2, 0xFF141416);

        extractor.fill(dialogX + 2, dialogY + 2, dialogX + dialogWidth - 2, dialogY + 16, 0xFF2B2A30);
        extractor.text(
                this.font,
                Component.literal("Заказ автокрафта").withStyle(ChatFormatting.GOLD),
                dialogX + 8,
                dialogY + 5,
                COLOR_CRAFT_ACCENT,
                false);

        String outputName;
        String orderSubtitle;
        if (dialogPattern.hasItemOutputs()) {
            ItemStack output = dialogPattern.output();
            extractor.item(output, dialogX + 10, dialogY + 22);
            outputName = output.getHoverName().getString();
            orderSubtitle = "Заказ: " + orderCount + " шт.";
        } else {
            PatternResourceEntry primary = dialogPattern.primaryResourceOutput();
            if (primary != null && primary.kind() == PatternResourceEntry.Kind.FLUID) {
                FluidResource fluid = primary.toFluidResource();
                renderDialogFluidIcon(extractor, dialogX + 10, dialogY + 22, 16, fluid);
                outputName = primary.displayName();
                orderSubtitle =
                        "Заказ: "
                                + orderCount
                                + " цикл. ("
                                + FluidFormat.formatAmount(primary.amount() * (long) orderCount)
                                + ")";
            } else if (primary != null) {
                ChemicalResource chem = primary.toChemicalResource();
                GasVisuals.renderGasFill(extractor, dialogX + 10, dialogY + 22, 16, 16, chem);
                outputName = primary.displayName();
                orderSubtitle =
                        "Заказ: "
                                + orderCount
                                + " цикл. ("
                                + GasFormat.formatAmount(primary.amount() * (long) orderCount)
                                + ")";
            } else {
                outputName = "Ресурс";
                orderSubtitle = "Заказ: " + orderCount;
            }
        }
        if (this.font.width(outputName) > 185) {
            outputName = this.font.plainSubstrByWidth(outputName, 178) + "…";
        }
        extractor.text(this.font, Component.literal(outputName), dialogX + 32, dialogY + 21, 0xFFFFFFFF, true);
        extractor.text(
                this.font,
                Component.literal(orderSubtitle).withStyle(ChatFormatting.YELLOW),
                dialogX + 32,
                dialogY + 31,
                COLOR_COUNT_TEXT,
                false);

        int buttonY = dialogY + 44;
        drawDialogButton(extractor, mouseX, mouseY, dialogX + 10, buttonY, 26, 13, "-64");
        drawDialogButton(extractor, mouseX, mouseY, dialogX + 38, buttonY, 26, 13, "-10");
        drawDialogButton(extractor, mouseX, mouseY, dialogX + 66, buttonY, 22, 13, "-1");
        drawDialogButton(extractor, mouseX, mouseY, dialogX + 90, buttonY, 22, 13, "+1");
        drawDialogButton(extractor, mouseX, mouseY, dialogX + 114, buttonY, 26, 13, "+10");
        drawDialogButton(extractor, mouseX, mouseY, dialogX + 142, buttonY, 26, 13, "+64");
        drawDialogButton(extractor, mouseX, mouseY, dialogX + 170, buttonY, 56, 13, "Сброс");

        extractor.text(
                this.font,
                Component.literal("Ингредиенты:").withStyle(ChatFormatting.GRAY),
                dialogX + 10,
                dialogY + 61,
                COLOR_SECONDARY_TEXT,
                false);
        int listY = dialogY + 71;
        int listH = 92;
        extractor.fill(dialogX + 9, listY, dialogX + dialogWidth - 9, listY + listH, 0xFF17171A);
        extractor.outline(dialogX + 9, listY, dialogWidth - 18, listH, COLOR_SLOT_BORDER);

        List<IngredientRequirement> requirements = calculateIngredients(dialogPattern, orderCount);
        boolean canCraftAll = hasAvailableIngredients(requirements);

        int maxReqScroll = Math.max(0, requirements.size() - DIALOG_VISIBLE_INGREDIENTS);
        int firstRequirementIndex = Math.min(dialogScrollOffset, maxReqScroll);

        for (int i = 0; i < Math.min(DIALOG_VISIBLE_INGREDIENTS, requirements.size()); i++) {
            IngredientRequirement requirement = requirements.get(firstRequirementIndex + i);
            int rowY = listY + 1 + i * 18;
            String ingredientName;
            switch (requirement.kind()) {
                case FLUID -> {
                    renderDialogFluidIcon(extractor, dialogX + 12, rowY + 1, 14, requirement.fluid());
                    ingredientName = requirement.fluid().getHoverName().getString();
                }
                case CHEMICAL -> {
                    GasVisuals.renderGasFill(extractor, dialogX + 12, rowY + 1, 14, 14, requirement.chemical());
                    ingredientName = requirement.chemical().getHoverName().getString();
                }
                default -> {
                    extractor.item(requirement.item(), dialogX + 11, rowY);
                    ingredientName = requirement.item().getHoverName().getString();
                }
            }
            if (this.font.width(ingredientName) > 105) {
                ingredientName = this.font.plainSubstrByWidth(ingredientName, 98) + "…";
            }
            int nameColor =
                    requirement.kind() == EntryKind.FLUID
                            ? 0xFF9BE6FA
                            : requirement.kind() == EntryKind.CHEMICAL ? 0xFF9BF2C8 : 0xFFDDDDDD;
            extractor.text(this.font, Component.literal(ingredientName), dialogX + 32, rowY + 4, nameColor, false);

            if (requirement.isSubCraft()) {
                String craftAmount = formatRequirementAmount(requirement.kind(), requirement.countToCraft());
                String craftText = "Крафт: " + craftAmount;
                int badgeX = dialogX + dialogWidth - 20;
                int countX = badgeX - 4 - this.font.width(craftText);
                extractor.text(this.font, Component.literal(craftText), countX, rowY + 4, 0xFF00E5FF, false);
                extractor.text(this.font, Component.literal("⚙"), badgeX, rowY + 4, COLOR_CRAFT_ACCENT, false);
            } else {
                boolean hasEnough = requirement.countInStorage() >= requirement.countNeeded();
                String countText =
                        formatRequirementAmount(requirement.kind(), requirement.countInStorage())
                                + "/"
                                + formatRequirementAmount(requirement.kind(), requirement.countNeeded());
                String badge = hasEnough ? "✓" : "✖";
                int badgeColor = hasEnough ? 0xFF55FF55 : 0xFFFF5555;

                int badgeX = dialogX + dialogWidth - 20;
                int countX = badgeX - 4 - this.font.width(countText);

                extractor.text(
                        this.font,
                        Component.literal(countText),
                        countX,
                        rowY + 4,
                        hasEnough ? 0xFF88AA88 : 0xFFFF7777,
                        false);
                extractor.text(this.font, Component.literal(badge), badgeX, rowY + 4, badgeColor, false);
            }
        }

        int actionY = dialogY + 165;
        int createBackground = 0xFF2E2E32;
        if (canCraftAll) {
            createBackground = isHovering(dialogX + 10, actionY, 104, 16, mouseX, mouseY) ? 0xFF2E7D32 : 0xFF1B5E20;
        }
        int createBorder = canCraftAll ? 0xFF4CAF50 : 0xFF454550;
        extractor.fill(dialogX + 10, actionY, dialogX + 114, actionY + 16, createBackground);
        extractor.outline(dialogX + 10, actionY, 104, 16, createBorder);
        int createTextWidth = this.font.width("Создать");
        extractor.text(
                this.font,
                Component.literal("Создать"),
                dialogX + 10 + (104 - createTextWidth) / 2,
                actionY + 4,
                canCraftAll ? 0xFFFFFFFF : COLOR_MUTED_TEXT,
                false);

        boolean cancelHover = isHovering(dialogX + 122, actionY, 104, 16, mouseX, mouseY);
        int cancelBackground = cancelHover ? 0xFF8A1E1E : 0xFF5E1B1B;
        extractor.fill(dialogX + 122, actionY, dialogX + 226, actionY + 16, cancelBackground);
        extractor.outline(dialogX + 122, actionY, 104, 16, 0xFFAF4C4C);
        int cancelTextWidth = this.font.width("Отмена");
        extractor.text(
                this.font,
                Component.literal("Отмена"),
                dialogX + 122 + (104 - cancelTextWidth) / 2,
                actionY + 4,
                0xFFFFFFFF,
                false);
    }

    private static void renderDialogFluidIcon(
            GuiGraphicsExtractor extractor, int x, int y, int size, FluidResource fluid) {
        TextureAtlasSprite sprite = fluid != null ? FluidVisuals.stillSprite(fluid) : null;
        if (sprite != null) {
            extractor.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, size, size, FluidVisuals.tintColor(fluid));
        } else {
            extractor.fill(x, y, x + size, y + size, FluidVisuals.accentColor(fluid));
        }
    }

    private static String formatRequirementAmount(EntryKind kind, long value) {
        return switch (kind) {
            case FLUID -> FluidFormat.compactCellAmount(value);
            case CHEMICAL -> GasFormat.compactCellAmount(value);
            default -> Long.toString(value);
        };
    }

    private void drawDialogButton(
            GuiGraphicsExtractor extractor,
            int mouseX,
            int mouseY,
            int buttonX,
            int buttonY,
            int buttonWidth,
            int buttonHeight,
            String text) {
        boolean hover =
                mouseX >= buttonX
                        && mouseX <= buttonX + buttonWidth
                        && mouseY >= buttonY
                        && mouseY <= buttonY + buttonHeight;
        extractor.fill(
                buttonX, buttonY, buttonX + buttonWidth, buttonY + buttonHeight, hover ? 0xFF3A3428 : 0xFF242018);
        extractor.outline(buttonX, buttonY, buttonWidth, buttonHeight, hover ? 0xFFFFB300 : 0xFF5A4A30);
        int textX = buttonX + (buttonWidth - this.font.width(text)) / 2;
        int textY = buttonY + (buttonHeight - 8) / 2;
        extractor.text(this.font, Component.literal(text), textX, textY, hover ? 0xFFFFFFFF : 0xFFCCCCCC, false);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        extractor.text(
                this.font,
                Component.translatable("gui.simple_resource_network.grid"),
                CONTENT_X + 7,
                6,
                0xFFE0C060,
                false);
        extractor.text(
                this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFFA0A0A0, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);

        if (dialogOpen && dialogPattern != null) {
            renderCraftDialog(extractor, mouseX, mouseY);
            return;
        }

        List<DisplayEntry> entries = getFilteredEntries();
        int startIndex = scrollOffset * ITEMS_PER_ROW;
        int itemsPerPage = ITEMS_PER_ROW * this.visibleRows;
        boolean carriedEmpty = this.menu.getCarried().isEmpty();

        for (int i = 0; i < itemsPerPage; i++) {
            int itemIndex = startIndex + i;
            if (itemIndex >= entries.size()) {
                break;
            }
            DisplayEntry entry = entries.get(itemIndex);
            int col = i % ITEMS_PER_ROW;
            int row = i / ITEMS_PER_ROW;
            int itemX = contentLeft() + 8 + col * SLOT_PITCH;
            int itemY = this.topPos + 35 + row * SLOT_PITCH;

            if (mouseX >= itemX && mouseX < itemX + 16 && mouseY >= itemY && mouseY < itemY + 16) {
                switch (entry.kind()) {
                    case ITEM -> {
                        if (carriedEmpty) {
                            extractor.setTooltipForNextFrame(this.font, entry.stack(), mouseX, mouseY);
                        }
                    }
                    case FLUID -> {
                        List<Component> lines = new ArrayList<>();
                        lines.add(entry.fluid().getHoverName());
                        lines.add(
                                Component.literal(
                                                String.format(
                                                        Locale.ROOT,
                                                        "%,d mB (%s)",
                                                        entry.resourceAmount(),
                                                        FluidFormat.formatAmount(entry.resourceAmount())))
                                        .withStyle(ChatFormatting.AQUA));
                        if (entry.isCraftable()) {
                            lines.add(
                                    Component.literal(
                                                    entry.resourceAmount() == 0L
                                                            ? "ЛКМ / СКМ — заказать автокрафт"
                                                            : "СКМ — заказать автокрафт")
                                            .withStyle(ChatFormatting.GOLD));
                        }
                        lines.add(
                                Component.literal("ЛКМ ведром — залить / набрать · ПКМ — набрать")
                                        .withStyle(ChatFormatting.DARK_GRAY));
                        extractor.setTooltipForNextFrame(this.font, lines, Optional.empty(), mouseX, mouseY);
                    }
                    case CHEMICAL -> {
                        List<Component> lines = new ArrayList<>();
                        lines.add(entry.chemical().getHoverName());
                        lines.add(
                                Component.literal(
                                                String.format(
                                                        Locale.ROOT,
                                                        "%,d mB (%s)",
                                                        entry.resourceAmount(),
                                                        GasFormat.formatAmount(entry.resourceAmount())))
                                        .withStyle(ChatFormatting.GREEN));
                        lines.add(
                                Component.literal(entry.chemical().id().toString())
                                        .withStyle(ChatFormatting.DARK_GRAY));
                        if (entry.isCraftable()) {
                            lines.add(
                                    Component.literal(
                                                    entry.resourceAmount() == 0L
                                                            ? "ЛКМ / СКМ — заказать автокрафт"
                                                            : "СКМ — заказать автокрафт")
                                            .withStyle(ChatFormatting.GOLD));
                        }
                        lines.add(
                                Component.literal("ЛКМ баллоном — залить / набрать · ПКМ — набрать")
                                        .withStyle(ChatFormatting.DARK_GRAY));
                        extractor.setTooltipForNextFrame(this.font, lines, Optional.empty(), mouseX, mouseY);
                    }
                    case POOL ->
                            extractor.setTooltipForNextFrame(
                                    this.font, buildPoolTooltip(entry.pool()), Optional.empty(), mouseX, mouseY);
                }
                break;
            }
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();

        if (dialogOpen) {
            handleDialogClick(mouseX, mouseY);
            return true;
        }
        if (filterSidebar != null && filterSidebar.mouseClicked(event)) {
            return true;
        }

        int gridHeight = this.visibleRows * SLOT_PITCH + 2;

        // Scrollbar click
        int scrollbarX = contentLeft() + 172;
        int scrollbarY = this.topPos + 33;
        int scrollbarWidth = 8;
        int scrollbarHeight = gridHeight;
        if (button == 0
                && mouseX >= scrollbarX
                && mouseX <= scrollbarX + scrollbarWidth
                && mouseY >= scrollbarY
                && mouseY <= scrollbarY + scrollbarHeight) {
            this.isScrolling = true;
            updateScrollFromMouse(mouseY);
            return true;
        }

        ItemStack carried = this.menu.getCarried();
        List<DisplayEntry> entries = getFilteredEntries();
        int startIndex = scrollOffset * ITEMS_PER_ROW;
        int itemsPerPage = ITEMS_PER_ROW * this.visibleRows;

        for (int i = 0; i < itemsPerPage; i++) {
            int itemIndex = startIndex + i;
            if (itemIndex >= entries.size()) {
                break;
            }

            int col = i % ITEMS_PER_ROW;
            int row = i / ITEMS_PER_ROW;
            int itemX = contentLeft() + 8 + col * SLOT_PITCH;
            int itemY = this.topPos + 35 + row * SLOT_PITCH;

            if (mouseX >= itemX && mouseX < itemX + 16 && mouseY >= itemY && mouseY < itemY + 16) {
                DisplayEntry clicked = entries.get(itemIndex);
                switch (clicked.kind()) {
                    case FLUID -> {
                        boolean wantCraft =
                                clicked.isCraftable()
                                        && (button == 2
                                                || (clicked.resourceAmount() == 0L
                                                        && carried.isEmpty()
                                                        && button == 0));
                        if (wantCraft) {
                            this.dialogPattern = clicked.pattern();
                            this.orderCount = 1;
                            this.dialogScrollOffset = 0;
                            this.dialogOpen = true;
                            return true;
                        }
                        if (button == 0 || button == 1) {
                            if (!carried.isEmpty() && hasFluidCapability(carried)) {
                                ClientPacketDistributor.sendToServer(
                                        new TerminalFluidClickPayload(menu.containerId, clicked.fluid(), button));
                                return true;
                            }
                            if (!carried.isEmpty()) {
                                ClientPacketDistributor.sendToServer(
                                        new GridActionPayload(menu.containerId, ItemStack.EMPTY, 0, false));
                                return true;
                            }
                        }
                        return true;
                    }
                    case CHEMICAL -> {
                        boolean wantCraft =
                                clicked.isCraftable()
                                        && (button == 2
                                                || (clicked.resourceAmount() == 0L
                                                        && carried.isEmpty()
                                                        && button == 0));
                        if (wantCraft) {
                            this.dialogPattern = clicked.pattern();
                            this.orderCount = 1;
                            this.dialogScrollOffset = 0;
                            this.dialogOpen = true;
                            return true;
                        }
                        if (button == 0 || button == 1) {
                            if (!carried.isEmpty() && MekanismChemicalBridge.hasItemHandler(carried)) {
                                ClientPacketDistributor.sendToServer(
                                        new TerminalChemicalClickPayload(menu.containerId, clicked.chemical(), button));
                                return true;
                            }
                            if (!carried.isEmpty()) {
                                ClientPacketDistributor.sendToServer(
                                        new GridActionPayload(menu.containerId, ItemStack.EMPTY, 0, false));
                                return true;
                            }
                        }
                        return true;
                    }
                    case POOL -> {
                        if (button == 0 || button == 1) {
                            NetworkPoolType poolType = clicked.pool().type();
                            if (poolType == NetworkPoolType.EXPERIENCE
                                    && (carried.is(Items.GLASS_BOTTLE) || carried.is(Items.EXPERIENCE_BOTTLE))) {
                                ClientPacketDistributor.sendToServer(
                                        new TerminalPoolClickPayload(
                                                menu.containerId, poolType, button, event.hasShiftDown()));
                                return true;
                            }
                            if (poolType == NetworkPoolType.ENERGY
                                    && !carried.isEmpty()
                                    && hasEnergyCapability(carried)) {
                                ClientPacketDistributor.sendToServer(
                                        new TerminalPoolClickPayload(
                                                menu.containerId, poolType, button, event.hasShiftDown()));
                                return true;
                            }
                            if (!carried.isEmpty()) {
                                ClientPacketDistributor.sendToServer(
                                        new GridActionPayload(menu.containerId, ItemStack.EMPTY, 0, false));
                                return true;
                            }
                        }
                        return true;
                    }
                    case ITEM -> {
                        // Universal deposit: clicking over an item with a different carried stack (or a filled bucket)
                        // deposits it into the network regardless of the active filter tab.
                        if ((button == 0 || button == 1)
                                && !carried.isEmpty()
                                && !ItemStack.isSameItemSameComponents(carried, clicked.stack())) {
                            ClientPacketDistributor.sendToServer(
                                    new GridActionPayload(menu.containerId, ItemStack.EMPTY, 0, false));
                            return true;
                        }
                        boolean wantCraft = clicked.isCraftable() && (clicked.storedCount() == 0 || button == 2);

                        if (wantCraft) {
                            this.dialogPattern = clicked.pattern();
                            this.orderCount = 1;
                            this.dialogScrollOffset = 0;
                            this.dialogOpen = true;
                            return true;
                        } else if ((button == 0 || button == 1) && clicked.storedCount() > 0) {
                            int amount = (button == 1) ? 1 : clicked.stack().getMaxStackSize();
                            ClientPacketDistributor.sendToServer(
                                    new GridActionPayload(menu.containerId, clicked.stack(), amount, true));
                            return true;
                        }
                    }
                }
            }
        }

        // Click anywhere in the storage grid area to insert carried item or pour fluid bucket on ANY tab!
        if (mouseX >= contentLeft() + 6
                && mouseX <= contentLeft() + 170
                && mouseY >= this.topPos + 33
                && mouseY <= this.topPos + 33 + gridHeight) {
            if (!carried.isEmpty()) {
                ClientPacketDistributor.sendToServer(
                        new GridActionPayload(menu.containerId, ItemStack.EMPTY, 0, false));
                return true;
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    private void handleDialogClick(double mouseX, double mouseY) {
        int dialogWidth = DIALOG_WIDTH;
        int dialogHeight = DIALOG_HEIGHT;
        int dialogX = (this.width - dialogWidth) / 2;
        int dialogY = (this.height - dialogHeight) / 2;
        int buttonY = dialogY + 44;

        if (mouseX >= dialogX + 10 && mouseX <= dialogX + 36 && mouseY >= buttonY && mouseY <= buttonY + 13) {
            orderCount = Math.max(1, orderCount - 64);
            return;
        }
        if (mouseX >= dialogX + 38 && mouseX <= dialogX + 64 && mouseY >= buttonY && mouseY <= buttonY + 13) {
            orderCount = Math.max(1, orderCount - 10);
            return;
        }
        if (mouseX >= dialogX + 66 && mouseX <= dialogX + 88 && mouseY >= buttonY && mouseY <= buttonY + 13) {
            orderCount = Math.max(1, orderCount - 1);
            return;
        }
        if (mouseX >= dialogX + 90 && mouseX <= dialogX + 112 && mouseY >= buttonY && mouseY <= buttonY + 13) {
            orderCount = Math.min(MAX_ORDER_COUNT, orderCount + 1);
            return;
        }
        if (mouseX >= dialogX + 114 && mouseX <= dialogX + 140 && mouseY >= buttonY && mouseY <= buttonY + 13) {
            orderCount = Math.min(MAX_ORDER_COUNT, orderCount + 10);
            return;
        }
        if (mouseX >= dialogX + 142 && mouseX <= dialogX + 168 && mouseY >= buttonY && mouseY <= buttonY + 13) {
            orderCount = Math.min(MAX_ORDER_COUNT, orderCount + 64);
            return;
        }
        if (mouseX >= dialogX + 170 && mouseX <= dialogX + 226 && mouseY >= buttonY && mouseY <= buttonY + 13) {
            orderCount = 1;
            return;
        }

        int actionY = dialogY + 165;
        if (mouseX >= dialogX + 10 && mouseX <= dialogX + 114 && mouseY >= actionY && mouseY <= actionY + 16) {
            if (dialogPattern != null && orderCount > 0) {
                List<IngredientRequirement> requirements = calculateIngredients(dialogPattern, orderCount);
                boolean canCraftAll = hasAvailableIngredients(requirements);
                if (canCraftAll) {
                    ClientPacketDistributor.sendToServer(
                            new RequestCraftPayload(menu.containerId, dialogPattern, orderCount));
                    Minecraft.getInstance()
                            .getSoundManager()
                            .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    dialogOpen = false;
                }
            }
            return;
        }

        if (mouseX >= dialogX + 122 && mouseX <= dialogX + 226 && mouseY >= actionY && mouseY <= actionY + 16) {
            dialogOpen = false;
            Minecraft.getInstance()
                    .getSoundManager()
                    .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == 0) {
            this.isScrolling = false;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (this.isScrolling) {
            updateScrollFromMouse(event.y());
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    private void updateScrollFromMouse(double mouseY) {
        List<DisplayEntry> items = getFilteredEntries();
        int totalRows = (int) Math.ceil((double) items.size() / ITEMS_PER_ROW);
        int maxScrollOffset = Math.max(0, totalRows - this.visibleRows);
        if (maxScrollOffset <= 0) {
            this.scrollOffset = 0;
            return;
        }
        int scrollbarY = this.topPos + 33;
        int scrollbarHeight = this.visibleRows * SLOT_PITCH + 2;
        int thumbHeight =
                Math.max(
                        16, (int) ((float) this.visibleRows / Math.max(this.visibleRows, totalRows) * scrollbarHeight));
        int availableHeight = scrollbarHeight - thumbHeight;
        if (availableHeight <= 0) {
            return;
        }

        float ratio = (float) (mouseY - scrollbarY - (thumbHeight / 2.0)) / availableHeight;
        ratio = Math.max(0.0f, Math.min(1.0f, ratio));
        this.scrollOffset = Math.round(ratio * maxScrollOffset);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!dialogOpen && filterSidebar != null && filterSidebar.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        if (dialogOpen && dialogPattern != null) {
            List<IngredientRequirement> requirements = calculateIngredients(dialogPattern, orderCount);
            int maxReqScroll = Math.max(0, requirements.size() - DIALOG_VISIBLE_INGREDIENTS);
            if (scrollY > 0) {
                dialogScrollOffset = Math.max(0, dialogScrollOffset - 1);
            } else if (scrollY < 0) {
                dialogScrollOffset = Math.min(maxReqScroll, dialogScrollOffset + 1);
            }
            return true;
        }

        List<DisplayEntry> items = getFilteredEntries();
        int maxRows = Math.max(0, (int) Math.ceil((double) items.size() / ITEMS_PER_ROW) - this.visibleRows);

        if (scrollY > 0) {
            scrollOffset = Math.max(0, scrollOffset - 1);
        } else if (scrollY < 0) {
            scrollOffset = Math.min(maxRows, scrollOffset + 1);
        }
        return true;
    }

    private List<DisplayEntry> drawStorageGridFrame(
            GuiGraphicsExtractor extractor, int mouseX, int mouseY, int x, int y) {
        int gridHeight = this.visibleRows * SLOT_PITCH + 2;
        extractor.fill(x + 6, y + 33, x + 170, y + 33 + gridHeight, COLOR_SLOT);
        extractor.outline(x + 6, y + 33, 164, gridHeight, 0xFF3E3E44);
        for (int row = 0; row < this.visibleRows; row++) {
            for (int column = 0; column < ITEMS_PER_ROW; column++) {
                int sx = x + 7 + column * SLOT_PITCH;
                int sy = y + 34 + row * SLOT_PITCH;
                extractor.outline(sx, sy, 18, 18, 0xFF2C2C34);
            }
        }

        int scrollbarX = x + 172;
        int scrollbarY = y + 33;
        int scrollbarWidth = 8;
        int scrollbarHeight = gridHeight;
        extractor.fill(scrollbarX, scrollbarY, scrollbarX + scrollbarWidth, scrollbarY + scrollbarHeight, 0xFF141416);
        extractor.outline(scrollbarX, scrollbarY, scrollbarWidth, scrollbarHeight, COLOR_SLOT_BORDER);

        List<DisplayEntry> entries = getFilteredEntries();
        int totalRows = (int) Math.ceil((double) entries.size() / ITEMS_PER_ROW);
        int maxScrollOffset = Math.max(0, totalRows - this.visibleRows);

        int thumbHeight =
                Math.max(
                        16, (int) ((float) this.visibleRows / Math.max(this.visibleRows, totalRows) * scrollbarHeight));
        int thumbY =
                scrollbarY
                        + (maxScrollOffset > 0
                                ? (int) ((float) scrollOffset / maxScrollOffset * (scrollbarHeight - thumbHeight))
                                : 0);

        if (maxScrollOffset > 0) {
            boolean thumbHover =
                    mouseX >= scrollbarX
                            && mouseX <= scrollbarX + scrollbarWidth
                            && mouseY >= thumbY
                            && mouseY <= thumbY + thumbHeight;
            int thumbBackground = (isScrolling || thumbHover) ? 0xFF555562 : 0xFF3A3A44;
            int thumbBorder = (isScrolling || thumbHover) ? 0xFF888899 : 0xFF50505A;
            extractor.fill(
                    scrollbarX + 1, thumbY, scrollbarX + scrollbarWidth - 1, thumbY + thumbHeight, thumbBackground);
            extractor.outline(scrollbarX + 1, thumbY, scrollbarWidth - 2, thumbHeight, thumbBorder);
        } else {
            extractor.fill(
                    scrollbarX + 1,
                    scrollbarY + 1,
                    scrollbarX + scrollbarWidth - 1,
                    scrollbarY + thumbHeight,
                    0xFF202024);
            extractor.outline(scrollbarX + 1, scrollbarY + 1, scrollbarWidth - 2, thumbHeight, 0xFF2D2D33);
        }

        return entries;
    }

    private void drawStoredItems(
            GuiGraphicsExtractor extractor, List<DisplayEntry> entries, int mouseX, int mouseY, int x, int y) {
        int startIndex = scrollOffset * ITEMS_PER_ROW;
        int itemsPerPage = ITEMS_PER_ROW * this.visibleRows;
        for (int i = 0; i < itemsPerPage; i++) {
            int itemIndex = startIndex + i;
            if (itemIndex >= entries.size()) {
                break;
            }

            DisplayEntry entry = entries.get(itemIndex);
            int col = i % ITEMS_PER_ROW;
            int row = i / ITEMS_PER_ROW;
            int itemX = x + 8 + col * SLOT_PITCH;
            int itemY = y + 35 + row * SLOT_PITCH;
            boolean hovered = mouseX >= itemX && mouseX < itemX + 16 && mouseY >= itemY && mouseY < itemY + 16;

            switch (entry.kind()) {
                case ITEM -> {
                    extractor.item(entry.stack(), itemX, itemY);
                    extractor.itemDecorations(this.font, entry.stack(), itemX, itemY, "");
                    if (entry.storedCount() > 0) {
                        drawCellCount(extractor, itemX, itemY, formatCount(entry.storedCount()));
                    }
                    if (entry.isCraftable()) {
                        extractor.text(
                                this.font, Component.literal("+"), itemX + 2, itemY + 1, COLOR_CRAFT_ACCENT, true);
                    }
                }
                case FLUID -> {
                    TextureAtlasSprite sprite = FluidVisuals.stillSprite(entry.fluid());
                    if (sprite != null) {
                        extractor.blitSprite(
                                RenderPipelines.GUI_TEXTURED,
                                sprite,
                                itemX,
                                itemY,
                                16,
                                16,
                                FluidVisuals.tintColor(entry.fluid()));
                    } else {
                        extractor.fill(itemX, itemY, itemX + 16, itemY + 16, FluidVisuals.accentColor(entry.fluid()));
                    }
                    extractor.fill(itemX + 1, itemY + 1, itemX + 3, itemY + 15, 0x33D8F4FF);
                    if (hovered) {
                        extractor.fill(itemX, itemY, itemX + 16, itemY + 16, 0x44FFFFFF);
                    }
                    if (entry.resourceAmount() > 0L) {
                        drawScaledCellBadge(
                                extractor, itemX, itemY, FluidFormat.compactCellAmount(entry.resourceAmount()));
                    }
                    if (entry.isCraftable()) {
                        extractor.text(
                                this.font, Component.literal("+"), itemX + 2, itemY + 1, COLOR_CRAFT_ACCENT, true);
                    }
                }
                case CHEMICAL -> {
                    GasVisuals.renderGasFill(extractor, itemX, itemY, 16, 16, entry.chemical());
                    if (hovered) {
                        extractor.fill(itemX, itemY, itemX + 16, itemY + 16, 0x44FFFFFF);
                    }
                    if (entry.resourceAmount() > 0L) {
                        drawScaledCellBadge(
                                extractor, itemX, itemY, GasFormat.compactCellAmount(entry.resourceAmount()));
                    }
                    if (entry.isCraftable()) {
                        extractor.text(
                                this.font, Component.literal("+"), itemX + 2, itemY + 1, COLOR_CRAFT_ACCENT, true);
                    }
                }
                case POOL -> {
                    ResourceNetwork.PoolSummary pool = entry.pool();
                    int accent = poolAccentColor(pool.type());
                    extractor.fill(itemX, itemY, itemX + 16, itemY + 16, (accent & 0x00FFFFFF) | 0x26000000);
                    extractor.item(entry.stack(), itemX, itemY);
                    if (pool.capacity() > 0L) {
                        float ratio = Math.clamp((float) ((double) pool.stored() / (double) pool.capacity()), 0f, 1f);
                        int barW = Math.round(14f * ratio);
                        extractor.fill(itemX + 1, itemY + 14, itemX + 15, itemY + 16, 0xCC12161C);
                        if (barW > 0) {
                            extractor.fill(itemX + 1, itemY + 14, itemX + 1 + barW, itemY + 16, accent);
                        }
                    }
                    if (hovered) {
                        extractor.fill(itemX, itemY, itemX + 16, itemY + 16, 0x38FFFFFF);
                    }
                    drawScaledCellBadge(extractor, itemX, itemY, poolCellBadge(pool));
                }
            }
        }
    }

    private void drawCellCount(GuiGraphicsExtractor extractor, int itemX, int itemY, String countText) {
        if (countText.length() <= 2) {
            int textWidth = this.font.width(countText);
            extractor.text(
                    this.font, Component.literal(countText), itemX + 17 - textWidth, itemY + 9, 0xFFFFFFFF, true);
        } else {
            drawScaledCellBadge(extractor, itemX, itemY, countText);
        }
    }

    private void drawScaledCellBadge(GuiGraphicsExtractor extractor, int itemX, int itemY, String label) {
        var pose = extractor.pose();
        pose.pushMatrix();
        float scale = 0.65f;
        float sw = this.font.width(label) * scale;
        float targetX = itemX + 16 - sw;
        float targetY = itemY + 16 - 9 * scale;
        pose.translate(targetX, targetY);
        pose.scale(scale, scale);
        extractor.text(this.font, Component.literal(label), 0, 0, 0xFFFFFFFF, true);
        pose.popMatrix();
    }

    private static boolean hasFluidCapability(ItemStack stack) {
        return !stack.isEmpty() && ItemAccess.forStack(stack).getCapability(Capabilities.Fluid.ITEM) != null;
    }

    private static boolean hasEnergyCapability(ItemStack stack) {
        return !stack.isEmpty() && ItemAccess.forStack(stack).getCapability(Capabilities.Energy.ITEM) != null;
    }

    private static boolean matchesPoolSearch(NetworkPoolType type, String rawQuery) {
        String query = rawQuery.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) {
            return true;
        }
        String haystack =
                switch (type) {
                    case ENERGY -> "энергия energy fe rf @simple_resource_network";
                    case EXPERIENCE -> "опыт xp exp experience @simple_resource_network";
                    case SOURCE -> "исток source mana ars @simple_resource_network";
                    case SOULS -> "души soul souls @simple_resource_network";
                };
        for (String token : query.split("\\s+")) {
            if (token.isEmpty()) {
                continue;
            }
            String clean = token.startsWith("@") || token.startsWith("#") ? token.substring(1) : token;
            if (!clean.isEmpty() && !haystack.contains(clean.replace("*", ""))) {
                return false;
            }
        }
        return true;
    }

    private static List<Component> buildPoolTooltip(ResourceNetwork.PoolSummary pool) {
        List<Component> lines = new ArrayList<>();
        switch (pool.type()) {
            case ENERGY -> {
                lines.add(Component.literal("Энергия сети").withStyle(ChatFormatting.AQUA));
                lines.add(
                        Component.literal(String.format(Locale.ROOT, "%,d / %,d FE", pool.stored(), pool.capacity()))
                                .withStyle(ChatFormatting.WHITE));
                String rate = (pool.netRatePerTick() >= 0 ? "+" : "") + pool.netRatePerTick() + " FE/т";
                lines.add(
                        Component.literal("Поток: " + rate + " · Хранилищ: " + pool.nodeCount())
                                .withStyle(ChatFormatting.GRAY));
                lines.add(
                        Component.literal("ПКМ энергопредметом — зарядить · ЛКМ — разрядить")
                                .withStyle(ChatFormatting.DARK_GRAY));
            }
            case EXPERIENCE -> {
                int levels = XpMath.levelForXp(pool.stored());
                lines.add(Component.literal("Опыт сети").withStyle(ChatFormatting.GREEN));
                lines.add(
                        Component.literal(
                                        String.format(
                                                Locale.ROOT,
                                                "%d ур. · %,d / %,d XP",
                                                levels,
                                                pool.stored(),
                                                pool.capacity()))
                                .withStyle(ChatFormatting.WHITE));
                lines.add(Component.literal("Обелисков опыта: " + pool.nodeCount()).withStyle(ChatFormatting.GRAY));
                lines.add(
                        Component.literal("Клик бутылочкой — набрать · пузырьком опыта — сдать (Shift — стак)")
                                .withStyle(ChatFormatting.DARK_GRAY));
            }
            case SOURCE -> {
                lines.add(Component.literal("Исток сети (Ars Nouveau)").withStyle(ChatFormatting.LIGHT_PURPLE));
                lines.add(
                        Component.literal(
                                        String.format(
                                                Locale.ROOT,
                                                "%,d / %,d Source (%.1f банок)",
                                                pool.stored(),
                                                pool.capacity(),
                                                pool.stored() / 10_000.0))
                                .withStyle(ChatFormatting.WHITE));
                lines.add(Component.literal("Сосудов истока: " + pool.nodeCount()).withStyle(ChatFormatting.GRAY));
            }
            case SOULS -> {
                lines.add(Component.literal("Души сети (IF: Souls)").withStyle(ChatFormatting.DARK_AQUA));
                lines.add(
                        Component.literal(String.format(Locale.ROOT, "%,d / %,d душ", pool.stored(), pool.capacity()))
                                .withStyle(ChatFormatting.WHITE));
                lines.add(Component.literal("Филактерий: " + pool.nodeCount()).withStyle(ChatFormatting.GRAY));
            }
        }
        return lines;
    }

    private static String poolDisplayName(NetworkPoolType type) {
        return switch (type) {
            case ENERGY -> "Энергия";
            case EXPERIENCE -> "Опыт";
            case SOURCE -> "Исток";
            case SOULS -> "Души";
        };
    }

    private static int poolAccentColor(NetworkPoolType type) {
        return switch (type) {
            case ENERGY -> 0xFF3EC8D8;
            case EXPERIENCE -> 0xFF5BE374;
            case SOURCE -> 0xFFC77CFF;
            case SOULS -> 0xFF49E5D2;
        };
    }

    private static String poolCellBadge(ResourceNetwork.PoolSummary pool) {
        if (pool.type() == NetworkPoolType.EXPERIENCE) {
            return XpMath.levelForXp(pool.stored()) + "ур";
        }
        return compactPoolAmount(pool.stored());
    }

    private static String compactPoolAmount(long value) {
        long clamped = Math.max(0L, value);
        if (clamped >= 1_000_000_000L) {
            return String.format(Locale.ROOT, "%.1fG", clamped / 1_000_000_000.0);
        }
        if (clamped >= 1_000_000L) {
            return String.format(Locale.ROOT, "%.1fM", clamped / 1_000_000.0);
        }
        if (clamped >= 10_000L) {
            return String.format(Locale.ROOT, "%.1fk", clamped / 1_000.0);
        }
        return Long.toString(clamped);
    }

    private static boolean hasAvailableIngredients(List<IngredientRequirement> requirements) {
        for (IngredientRequirement requirement : requirements) {
            if (!requirement.isSubCraft() && requirement.countInStorage() < requirement.countNeeded()) {
                return false;
            }
        }
        return true;
    }

    private int contentLeft() {
        return this.leftPos + CONTENT_X;
    }
}
