package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.client.gui.GridViewport;
import io.github.c_like_900.simpleresourcenetwork.client.gui.TerminalFilterSidebar;
import io.github.c_like_900.simpleresourcenetwork.client.gui.WirelessTerminalTabs;
import io.github.c_like_900.simpleresourcenetwork.experience.XpMath;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalSearch;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFormat;
import io.github.c_like_900.simpleresourcenetwork.fluid.client.FluidVisuals;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.SlotPositioner;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.payload.GridActionPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.RequestCraftPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.TerminalFluidClickPayload;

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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Screen for the Storage Grid Terminal with search, item extraction/insertion, top-level sorting toolbar, tabs (All /
 * Stored / Craft), craftable '+' badge, scaled item counts to prevent overlap, and an opaque craft order modal dialog.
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
        STORED("Склад"),
        CRAFTABLE("Крафт"),
        RESOURCES("Ресурсы");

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

    public record DisplayEntry(ItemStack stack, boolean isCraftable, PatternData pattern, int storedCount) {}

    public record IngredientRequirement(
            ItemStack item, int countNeeded, int countInStorage, int countToCraft, boolean isSubCraft) {}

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
        // At large GUI scales the recipe and inventory stay visible; the resource list scrolls instead.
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

        // Search bar: x = leftPos + 60, y = topPos + 4, width = 118
        this.searchBox =
                new EditBox(this.font, contentLeft() + 60, this.topPos + 4, 118, 11, Component.literal("Search"));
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

        // Top Toolbar right above the item grid (y = topPos + 18)
        // 1. Tab filter button [ Все ] / [ Склад ] / [ Крафт ] / [ Ресурсы ]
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
                                .bounds(contentLeft() + 7, this.topPos + 18, 50, 13)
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
                                .bounds(contentLeft() + 59, this.topPos + 18, 69, 13)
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
                                .bounds(contentLeft() + 131, this.topPos + 18, 48, 13)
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
            if (event.key() == KEY_ESCAPE) { // ESC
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
        List<ItemStack> stored = menu.getStoredItems();
        List<PatternData> patterns = menu.getCraftablePatterns();

        Map<String, PatternData> patternMap = new HashMap<>();
        for (PatternData pattern : patterns) {
            if (pattern != null && pattern.isValid()) {
                String key = BuiltInRegistries.ITEM.getKey(pattern.output().getItem()).toString();
                patternMap.put(key, pattern);
            }
        }

        List<DisplayEntry> list = new ArrayList<>();
        Set<String> addedItemKeys = new HashSet<>();

        // Add stored items
        for (ItemStack storedStack : stored) {
            if (storedStack.isEmpty()) {
                continue;
            }
            String key = BuiltInRegistries.ITEM.getKey(storedStack.getItem()).toString();
            addedItemKeys.add(key);
            PatternData pattern = patternMap.get(key);
            list.add(new DisplayEntry(storedStack, pattern != null, pattern, storedStack.getCount()));
        }

        // Add craftable-only items
        for (PatternData pattern : patterns) {
            if (pattern != null && pattern.isValid()) {
                String key = BuiltInRegistries.ITEM.getKey(pattern.output().getItem()).toString();
                if (!addedItemKeys.contains(key)) {
                    addedItemKeys.add(key);
                    list.add(new DisplayEntry(pattern.output().copyWithCount(1), true, pattern, 0));
                }
            }
        }

        // Display categories do not alter the unfiltered storage and recipe lists used by planning.
        var level = minecraft != null ? minecraft.level : null;
        list.removeIf(entry -> !menu.terminalFilterState().matches(entry.stack(), level));

        // Tab filter
        if (currentTab == TabFilter.STORED) {
            list = list.stream().filter(e -> e.storedCount > 0).collect(Collectors.toList());
        } else if (currentTab == TabFilter.CRAFTABLE) {
            list = list.stream().filter(DisplayEntry::isCraftable).collect(Collectors.toList());
        }

        // Search filter
        if (searchBox != null && !searchBox.getValue().trim().isEmpty()) {
            String filter = searchBox.getValue().trim();
            list = list.stream().filter(e -> TerminalSearch.matches(e.stack, filter)).collect(Collectors.toList());
        }

        // Sorting
        Comparator<DisplayEntry> comparator =
                switch (sortMode) {
                    case COUNT -> Comparator.comparingInt(DisplayEntry::storedCount);
                    case NAME ->
                            Comparator.comparing(
                                    e -> e.stack.getHoverName().getString(), String.CASE_INSENSITIVE_ORDER);
                    case MOD ->
                            Comparator.comparing(
                                    e -> BuiltInRegistries.ITEM.getKey(e.stack.getItem()).getNamespace(),
                                    String.CASE_INSENSITIVE_ORDER);
                };

        if (sortDirection == SortDirection.DESCENDING) {
            comparator = comparator.reversed();
        }

        if (sortMode != SortMode.NAME) {
            comparator =
                    comparator.thenComparing(e -> e.stack.getHoverName().getString(), String.CASE_INSENSITIVE_ORDER);
        }

        list.sort(comparator);
        scrollOffset = GridViewport.clampOffset(scrollOffset, list.size(), ITEMS_PER_ROW, visibleRows);
        return list;
    }

    private List<IngredientRequirement> calculateIngredients(PatternData rootPattern, int orderCount) {
        if (rootPattern == null || !rootPattern.isValid() || orderCount <= 0) {
            return Collections.emptyList();
        }

        List<PatternData> allPatterns = menu.getCraftablePatterns();
        List<ItemStack> stored = menu.getStoredItems();

        Map<String, Integer> virtualStorage = new HashMap<>();
        Map<String, ItemStack> sampleItems = new LinkedHashMap<>();

        for (ItemStack storedStack : stored) {
            if (storedStack != null && !storedStack.isEmpty()) {
                String key = BuiltInRegistries.ITEM.getKey(storedStack.getItem()).toString();
                virtualStorage.put(key, virtualStorage.getOrDefault(key, 0) + storedStack.getCount());
                sampleItems.putIfAbsent(key, storedStack.copyWithCount(1));
            }
        }

        Map<String, Integer> rawNeeded = new LinkedHashMap<>();
        Map<String, Integer> toCraftCounts = new LinkedHashMap<>();

        record CraftGoal(ItemStack stack, int count) {}
        Deque<CraftGoal> queue = new ArrayDeque<>();

        int rootPerCraft = Math.max(1, rootPattern.output().getCount());
        int rootCycles = (int) Math.ceil((double) orderCount / rootPerCraft);
        for (ItemStack input : rootPattern.inputs()) {
            if (input != null && !input.isEmpty()) {
                queue.add(new CraftGoal(input, input.getCount() * rootCycles));
            }
        }

        Set<String> visited = new HashSet<>();
        int iterations = 0;

        // Preview traversal is bounded so recursive or cyclic pattern graphs cannot stall the screen.
        // The server still validates the actual order against the complete network.
        while (!queue.isEmpty() && iterations++ < MAX_INGREDIENT_EXPANSIONS) {
            CraftGoal goal = queue.poll();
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
                            && ItemStack.isSameItemSameComponents(pattern.output(), item)) {
                        subPattern = pattern;
                        break;
                    }
                }

                if (subPattern != null && !visited.contains(key)) {
                    visited.add(key);
                    int perSubCraft = Math.max(1, subPattern.output().getCount());
                    int subCycles = (int) Math.ceil((double) deficit / perSubCraft);
                    toCraftCounts.put(key, toCraftCounts.getOrDefault(key, 0) + subCycles * perSubCraft);

                    for (ItemStack subInput : subPattern.inputs()) {
                        if (subInput != null && !subInput.isEmpty()) {
                            queue.add(new CraftGoal(subInput, subInput.getCount() * subCycles));
                        }
                    }
                } else {
                    rawNeeded.put(key, rawNeeded.getOrDefault(key, 0) + deficit);
                }
            }
        }

        List<IngredientRequirement> result = new ArrayList<>();

        // 1. Add intermediary crafted items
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
            result.add(new IngredientRequirement(sample, totalNeeded, inStorage, toCraft, true));
        }

        // 2. Add raw materials needed from storage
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
            result.add(new IngredientRequirement(sample, needed, inStorage, 0, false));
        }

        return result;
    }

    public static String formatCount(int count) {
        if (count < 1000) {
            return String.valueOf(count);
        } else if (count < 10000) {
            String formattedCount = String.format(java.util.Locale.ROOT, "%.1fk", count / 1000.0);
            return formattedCount.endsWith(".0k") ? (count / 1000) + "k" : formattedCount;
        } else if (count < 1000000) {
            return (count / 1000) + "k";
        } else {
            String formattedCount = String.format(java.util.Locale.ROOT, "%.1fM", count / 1000000.0);
            return formattedCount.endsWith(".0M") ? (count / 1000000) + "M" : formattedCount;
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        int x = contentLeft();
        int y = this.topPos;

        // Resources, optional crafting section and inventory share one frame.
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
        extractor.fill(x + 58, y + 3, x + 179, y + 16, 0xFF18181C);
        extractor.outline(x + 58, y + 3, 121, 13, 0xFF5A5A62);

        List<DisplayEntry> entries =
                currentTab == TabFilter.RESOURCES ? List.of() : drawStorageGridFrame(extractor, mouseX, mouseY, x, y);
        if (currentTab == TabFilter.RESOURCES) {
            drawResourcesView(extractor, mouseX, mouseY, x, y);
        }

        // These positions match the real menu slots, including the optional crafting section.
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

        // Hotbar backdrop (y = pStartY + 58)
        int hotbarY = inventoryStartY + 58;
        for (int column = 0; column < 9; column++) {
            int sx = inventoryStartX + column * SLOT_PITCH - 1;
            extractor.fill(sx, hotbarY - 1, sx + 18, hotbarY + 17, COLOR_SLOT);
            extractor.outline(sx, hotbarY - 1, 18, 18, COLOR_SLOT_BORDER);
        }

        if (currentTab != TabFilter.RESOURCES) {
            drawStoredItems(extractor, entries, x, y);
        }
    }

    private void renderCraftDialog(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        int dialogWidth = DIALOG_WIDTH;
        int dialogHeight = DIALOG_HEIGHT;
        int dialogX = (this.width - dialogWidth) / 2;
        int dialogY = (this.height - dialogHeight) / 2;

        // Dark modal overlay backdrop dimming entire screen
        extractor.fill(0, 0, this.width, this.height, 0x85000000);

        // Solid opaque dialog frame
        extractor.fill(dialogX, dialogY, dialogX + dialogWidth, dialogY + dialogHeight, 0xFF232226);
        extractor.outline(dialogX, dialogY, dialogWidth, dialogHeight, 0xFF4A4A54);
        extractor.outline(dialogX + 1, dialogY + 1, dialogWidth - 2, dialogHeight - 2, 0xFF141416);

        // Header
        extractor.fill(dialogX + 2, dialogY + 2, dialogX + dialogWidth - 2, dialogY + 16, 0xFF2B2A30);
        extractor.text(
                this.font,
                Component.literal("Заказ автокрафта").withStyle(ChatFormatting.GOLD),
                dialogX + 8,
                dialogY + 5,
                COLOR_CRAFT_ACCENT,
                false);

        // Target item icon & name
        ItemStack output = dialogPattern.output();
        extractor.item(output, dialogX + 10, dialogY + 22);

        String outputName = output.getHoverName().getString();
        if (this.font.width(outputName) > 185) {
            outputName = this.font.plainSubstrByWidth(outputName, 178) + "…";
        }
        extractor.text(this.font, Component.literal(outputName), dialogX + 32, dialogY + 21, 0xFFFFFFFF, true);
        extractor.text(
                this.font,
                Component.literal("Заказ: " + orderCount + " шт.").withStyle(ChatFormatting.YELLOW),
                dialogX + 32,
                dialogY + 31,
                COLOR_COUNT_TEXT,
                false);

        // Adjustment Buttons Row (-64, -10, -1, +1, +10, +64, Сброс)
        int buttonY = dialogY + 44;
        drawDialogButton(extractor, mouseX, mouseY, dialogX + 10, buttonY, 26, 13, "-64");
        drawDialogButton(extractor, mouseX, mouseY, dialogX + 38, buttonY, 26, 13, "-10");
        drawDialogButton(extractor, mouseX, mouseY, dialogX + 66, buttonY, 22, 13, "-1");
        drawDialogButton(extractor, mouseX, mouseY, dialogX + 90, buttonY, 22, 13, "+1");
        drawDialogButton(extractor, mouseX, mouseY, dialogX + 114, buttonY, 26, 13, "+10");
        drawDialogButton(extractor, mouseX, mouseY, dialogX + 142, buttonY, 26, 13, "+64");
        drawDialogButton(extractor, mouseX, mouseY, dialogX + 170, buttonY, 56, 13, "Сброс");

        // Ingredients Checklist Box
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
            extractor.item(requirement.item(), dialogX + 11, rowY);

            // Truncate name cleanly by pixel width
            String ingredientName = requirement.item().getHoverName().getString();
            if (this.font.width(ingredientName) > 115) {
                ingredientName = this.font.plainSubstrByWidth(ingredientName, 108) + "…";
            }
            extractor.text(this.font, Component.literal(ingredientName), dialogX + 32, rowY + 4, 0xFFDDDDDD, false);

            if (requirement.isSubCraft()) {
                String craftText = "Крафт: " + requirement.countToCraft();
                int badgeX = dialogX + dialogWidth - 20;
                int countX = badgeX - 4 - this.font.width(craftText);
                extractor.text(this.font, Component.literal(craftText), countX, rowY + 4, 0xFF00E5FF, false);
                extractor.text(this.font, Component.literal("⚙"), badgeX, rowY + 4, COLOR_CRAFT_ACCENT, false);
            } else {
                boolean hasEnough = requirement.countInStorage() >= requirement.countNeeded();
                String countText = requirement.countInStorage() + "/" + requirement.countNeeded();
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

        // Action Buttons: Создать / Отмена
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

        // Render modal craft dialog on top of all slots and inventory
        if (dialogOpen && dialogPattern != null) {
            renderCraftDialog(extractor, mouseX, mouseY);
            return;
        }

        if (currentTab == TabFilter.RESOURCES) {
            extractResourcesTooltip(extractor, mouseX, mouseY);
            return;
        }

        if (this.menu.getCarried().isEmpty()) {
            List<DisplayEntry> entries = getFilteredEntries();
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
                int itemX = contentLeft() + 8 + col * SLOT_PITCH;
                int itemY = this.topPos + 35 + row * SLOT_PITCH;

                if (mouseX >= itemX && mouseX <= itemX + 16 && mouseY >= itemY && mouseY <= itemY + 16) {
                    extractor.setTooltipForNextFrame(this.font, entry.stack, mouseX, mouseY);
                    break;
                }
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

        // Scrollbar click (sbX = 172..180)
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

        if (currentTab == TabFilter.RESOURCES) {
            if (handleResourcesClick(mouseX, mouseY, button)) {
                return true;
            }
            return super.mouseClicked(event, doubleClick);
        }

        // Grid slots click (col 0..8, itemX = leftPos + 8 + col * SLOT_PITCH)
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

            if (mouseX >= itemX && mouseX <= itemX + 16 && mouseY >= itemY && mouseY <= itemY + 16) {
                DisplayEntry clicked = entries.get(itemIndex);

                boolean clickedBadge =
                        (mouseX >= itemX && mouseX <= itemX + 8 && mouseY >= itemY && mouseY <= itemY + 8);
                boolean wantCraft =
                        clicked.isCraftable
                                && (currentTab == TabFilter.CRAFTABLE
                                        || clicked.storedCount == 0
                                        || event.hasShiftDown()
                                        || button == 2
                                        || clickedBadge);

                if (wantCraft) {
                    this.dialogPattern = clicked.pattern;
                    this.orderCount = 1;
                    this.dialogScrollOffset = 0;
                    this.dialogOpen = true;
                    return true;
                } else if (clicked.storedCount > 0) {
                    int amount = (button == 1) ? 1 : clicked.stack.getMaxStackSize();
                    ClientPacketDistributor.sendToServer(
                            new GridActionPayload(menu.containerId, clicked.stack, amount, true));
                    return true;
                }
            }
        }

        // Click in storage area to insert carried item (x = 6..170)
        if (mouseX >= contentLeft() + 6
                && mouseX <= contentLeft() + 170
                && mouseY >= this.topPos + 33
                && mouseY <= this.topPos + 33 + gridHeight) {
            if (!this.menu.getCarried().isEmpty()) {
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

        // Button -64
        if (mouseX >= dialogX + 10 && mouseX <= dialogX + 36 && mouseY >= buttonY && mouseY <= buttonY + 13) {
            orderCount = Math.max(1, orderCount - 64);
            return;
        }
        // Button -10
        if (mouseX >= dialogX + 38 && mouseX <= dialogX + 64 && mouseY >= buttonY && mouseY <= buttonY + 13) {
            orderCount = Math.max(1, orderCount - 10);
            return;
        }
        // Button -1
        if (mouseX >= dialogX + 66 && mouseX <= dialogX + 88 && mouseY >= buttonY && mouseY <= buttonY + 13) {
            orderCount = Math.max(1, orderCount - 1);
            return;
        }
        // Button +1
        if (mouseX >= dialogX + 90 && mouseX <= dialogX + 112 && mouseY >= buttonY && mouseY <= buttonY + 13) {
            orderCount = Math.min(MAX_ORDER_COUNT, orderCount + 1);
            return;
        }
        // Button +10
        if (mouseX >= dialogX + 114 && mouseX <= dialogX + 140 && mouseY >= buttonY && mouseY <= buttonY + 13) {
            orderCount = Math.min(MAX_ORDER_COUNT, orderCount + 10);
            return;
        }
        // Button +64
        if (mouseX >= dialogX + 142 && mouseX <= dialogX + 168 && mouseY >= buttonY && mouseY <= buttonY + 13) {
            orderCount = Math.min(MAX_ORDER_COUNT, orderCount + 64);
            return;
        }
        // Button Сброс
        if (mouseX >= dialogX + 170 && mouseX <= dialogX + 226 && mouseY >= buttonY && mouseY <= buttonY + 13) {
            orderCount = 1;
            return;
        }

        // Action: Создать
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

        // Action: Отмена
        if (mouseX >= dialogX + 122 && mouseX <= dialogX + 226 && mouseY >= actionY && mouseY <= actionY + 16) {
            dialogOpen = false;
            Minecraft.getInstance()
                    .getSoundManager()
                    .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            return;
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
        int totalRows;
        int shownRows;
        if (currentTab == TabFilter.RESOURCES) {
            shownRows = Math.max(1, fluidVisibleRows());
            totalRows = (int) Math.ceil((double) getFilteredFluids().size() / ITEMS_PER_ROW);
        } else {
            shownRows = this.visibleRows;
            totalRows = (int) Math.ceil((double) getFilteredEntries().size() / ITEMS_PER_ROW);
        }
        int maxScrollOffset = Math.max(0, totalRows - shownRows);
        if (maxScrollOffset <= 0) {
            this.scrollOffset = 0;
            return;
        }
        int scrollbarY = this.topPos + 33;
        int scrollbarHeight = this.visibleRows * SLOT_PITCH + 2;
        int thumbHeight = Math.max(16, (int) ((float) shownRows / Math.max(shownRows, totalRows) * scrollbarHeight));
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

        int maxRows;
        if (currentTab == TabFilter.RESOURCES) {
            int shownRows = Math.max(1, fluidVisibleRows());
            maxRows = Math.max(0, (int) Math.ceil((double) getFilteredFluids().size() / ITEMS_PER_ROW) - shownRows);
        } else {
            List<DisplayEntry> items = getFilteredEntries();
            maxRows = Math.max(0, (int) Math.ceil((double) items.size() / ITEMS_PER_ROW) - this.visibleRows);
        }

        if (scrollY > 0) {
            scrollOffset = Math.max(0, scrollOffset - 1);
        } else if (scrollY < 0) {
            scrollOffset = Math.min(maxRows, scrollOffset + 1);
        }
        return true;
    }

    private List<DisplayEntry> drawStorageGridFrame(
            GuiGraphicsExtractor extractor, int mouseX, int mouseY, int x, int y) {
        // Storage grid area background (9 cols x visibleRows rows) starting at y + 33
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

        // Vertical Scrollbar track (x = 172..180, y = 33, height = gridH)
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

    private void drawStoredItems(GuiGraphicsExtractor extractor, List<DisplayEntry> entries, int x, int y) {
        // Render grid items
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

            extractor.item(entry.stack, itemX, itemY);
            extractor.itemDecorations(this.font, entry.stack, itemX, itemY, "");

            // Scaled Item Count text to strictly prevent adjacent slot overlap
            if (entry.storedCount > 0) {
                String countText = formatCount(entry.storedCount);
                if (countText.length() <= 2) {
                    int textWidth = this.font.width(countText);
                    extractor.text(
                            this.font,
                            Component.literal(countText),
                            itemX + 17 - textWidth,
                            itemY + 9,
                            0xFFFFFFFF,
                            true);
                } else {
                    var pose = extractor.pose();
                    pose.pushMatrix();
                    float scale = 0.65f;
                    float sw = this.font.width(countText) * scale;
                    float targetX = itemX + 16 - sw;
                    float targetY = itemY + 16 - 9 * scale;
                    pose.translate(targetX, targetY);
                    pose.scale(scale, scale);
                    extractor.text(this.font, Component.literal(countText), 0, 0, 0xFFFFFFFF, true);
                    pose.popMatrix();
                }
            }

            // '+' plus sign badge in top-left corner
            if (entry.isCraftable) {
                extractor.text(this.font, Component.literal("+"), itemX + 2, itemY + 1, COLOR_CRAFT_ACCENT, true);
            }
        }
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

    private boolean showPoolCards() {
        return this.visibleRows >= 3;
    }

    private int poolCardHeight() {
        return this.visibleRows >= 4 ? 19 : 16;
    }

    private int poolAreaHeight() {
        return showPoolCards() ? (poolCardHeight() * 2 + 6) : 0;
    }

    private int fluidGridOffsetY() {
        return 34 + poolAreaHeight();
    }

    private int fluidVisibleRows() {
        int gridHeight = this.visibleRows * SLOT_PITCH + 2;
        int available = gridHeight - poolAreaHeight() - 2;
        return Math.max(0, available / SLOT_PITCH);
    }

    private List<ResourceNetwork.FluidEntry> getFilteredFluids() {
        List<ResourceNetwork.FluidEntry> list = new ArrayList<>(menu.getStoredFluids());
        if (searchBox != null && !searchBox.getValue().trim().isEmpty()) {
            String filter = searchBox.getValue().trim();
            list.removeIf(entry -> !TerminalSearch.matchesFluid(entry.resource(), filter));
        }
        Comparator<ResourceNetwork.FluidEntry> comparator =
                switch (sortMode) {
                    case COUNT -> Comparator.comparingLong(ResourceNetwork.FluidEntry::amount);
                    case NAME ->
                            Comparator.comparing(
                                    e -> e.resource().getHoverName().getString(), String.CASE_INSENSITIVE_ORDER);
                    case MOD ->
                            Comparator.comparing(
                                    e -> BuiltInRegistries.FLUID.getKey(e.resource().getFluid()).getNamespace(),
                                    String.CASE_INSENSITIVE_ORDER);
                };
        if (sortDirection == SortDirection.DESCENDING) {
            comparator = comparator.reversed();
        }
        if (sortMode != SortMode.NAME) {
            comparator =
                    comparator.thenComparing(
                            e -> e.resource().getHoverName().getString(), String.CASE_INSENSITIVE_ORDER);
        }
        list.sort(comparator);
        int rows = Math.max(1, fluidVisibleRows());
        scrollOffset = GridViewport.clampOffset(scrollOffset, list.size(), ITEMS_PER_ROW, rows);
        return list;
    }

    private ResourceNetwork.PoolSummary findPool(NetworkPoolType type) {
        for (ResourceNetwork.PoolSummary summary : menu.getNetworkPools()) {
            if (summary.type() == type) {
                return summary;
            }
        }
        return new ResourceNetwork.PoolSummary(type, 0L, 0L, 0L, 0);
    }

    private void drawResourcesView(GuiGraphicsExtractor extractor, int mouseX, int mouseY, int x, int y) {
        int gridHeight = this.visibleRows * SLOT_PITCH + 2;
        int gridTop = y + 33;
        extractor.fill(x + 6, gridTop, x + 170, gridTop + gridHeight, COLOR_SLOT);
        extractor.outline(x + 6, gridTop, 164, gridHeight, 0xFF3E3E44);

        if (showPoolCards()) {
            NetworkPoolType[] order = {
                NetworkPoolType.ENERGY, NetworkPoolType.EXPERIENCE, NetworkPoolType.SOURCE, NetworkPoolType.SOULS
            };
            int cardH = poolCardHeight();
            int cardW = 79;
            for (int i = 0; i < order.length; i++) {
                int col = i % 2;
                int row = i / 2;
                int cx = x + 8 + col * (cardW + 2);
                int cy = gridTop + 2 + row * (cardH + 2);
                drawPoolCard(extractor, mouseX, mouseY, cx, cy, cardW, cardH, findPool(order[i]));
            }
            int dividerY = gridTop + poolAreaHeight() - 1;
            extractor.fill(x + 8, dividerY, x + 168, dividerY + 1, 0xFF353D47);
        }

        List<ResourceNetwork.FluidEntry> fluids = getFilteredFluids();
        int fRows = fluidVisibleRows();
        int fluidTop = y + fluidGridOffsetY();
        for (int row = 0; row < fRows; row++) {
            for (int col = 0; col < ITEMS_PER_ROW; col++) {
                int sx = x + 7 + col * SLOT_PITCH;
                int sy = fluidTop + row * SLOT_PITCH;
                extractor.outline(sx, sy, 18, 18, 0xFF2C2C34);
            }
        }

        int startIndex = scrollOffset * ITEMS_PER_ROW;
        int maxCells = ITEMS_PER_ROW * fRows;
        for (int i = 0; i < maxCells; i++) {
            int idx = startIndex + i;
            if (idx >= fluids.size()) {
                break;
            }
            ResourceNetwork.FluidEntry entry = fluids.get(idx);
            int col = i % ITEMS_PER_ROW;
            int row = i / ITEMS_PER_ROW;
            int sx = x + 8 + col * SLOT_PITCH;
            int sy = fluidTop + 1 + row * SLOT_PITCH;
            TextureAtlasSprite sprite = FluidVisuals.stillSprite(entry.resource());
            if (sprite != null) {
                extractor.blitSprite(
                        RenderPipelines.GUI_TEXTURED, sprite, sx, sy, 16, 16, FluidVisuals.tintColor(entry.resource()));
            } else {
                extractor.fill(sx, sy, sx + 16, sy + 16, FluidVisuals.accentColor(entry.resource()));
            }
            extractor.fill(sx + 1, sy + 1, sx + 3, sy + 15, 0x33D8F4FF);
            if (mouseX >= sx && mouseX < sx + 16 && mouseY >= sy && mouseY < sy + 16) {
                extractor.fill(sx, sy, sx + 16, sy + 16, 0x44FFFFFF);
            }
            String countText = FluidFormat.compactCellAmount(entry.amount());
            var pose = extractor.pose();
            pose.pushMatrix();
            float scale = 0.65f;
            float sw = this.font.width(countText) * scale;
            pose.translate(sx + 16 - sw, sy + 16 - 9 * scale);
            pose.scale(scale, scale);
            extractor.text(this.font, Component.literal(countText), 0, 0, 0xFFFFFFFF, true);
            pose.popMatrix();
        }

        if (fluids.isEmpty() && fRows >= 1) {
            String hint =
                    searchBox != null && !searchBox.getValue().trim().isEmpty()
                            ? "Жидкости не найдены"
                            : "Нет жидкостей в сети";
            int tw = this.font.width(hint);
            extractor.text(
                    this.font,
                    Component.literal(hint),
                    x + 6 + (164 - tw) / 2,
                    fluidTop + Math.max(4, (fRows * SLOT_PITCH - 8) / 2),
                    COLOR_MUTED_TEXT,
                    false);
        }

        // Scrollbar matching storage grid geometry
        int scrollbarX = x + 172;
        int scrollbarY = gridTop;
        int scrollbarWidth = 8;
        int scrollbarHeight = gridHeight;
        extractor.fill(scrollbarX, scrollbarY, scrollbarX + scrollbarWidth, scrollbarY + scrollbarHeight, 0xFF141416);
        extractor.outline(scrollbarX, scrollbarY, scrollbarWidth, scrollbarHeight, COLOR_SLOT_BORDER);

        int shownRows = Math.max(1, fRows);
        int totalRows = (int) Math.ceil((double) fluids.size() / ITEMS_PER_ROW);
        int maxScrollOffset = Math.max(0, totalRows - shownRows);
        int thumbHeight = Math.max(16, (int) ((float) shownRows / Math.max(shownRows, totalRows) * scrollbarHeight));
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
            int thumbBg = (isScrolling || thumbHover) ? 0xFF555562 : 0xFF3A3A44;
            int thumbBorder = (isScrolling || thumbHover) ? 0xFF888899 : 0xFF50505A;
            extractor.fill(scrollbarX + 1, thumbY, scrollbarX + scrollbarWidth - 1, thumbY + thumbHeight, thumbBg);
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
    }

    private void drawPoolCard(
            GuiGraphicsExtractor extractor,
            int mouseX,
            int mouseY,
            int cx,
            int cy,
            int w,
            int h,
            ResourceNetwork.PoolSummary pool) {
        int accent = poolAccentColor(pool.type());
        boolean hovered = mouseX >= cx && mouseX < cx + w && mouseY >= cy && mouseY < cy + h;
        extractor.fill(cx, cy, cx + w, cy + h, hovered ? 0xFF202833 : 0xFF151920);
        extractor.outline(cx, cy, w, h, hovered ? accent : 0xFF333B46);
        extractor.fill(cx + 1, cy + 1, cx + 3, cy + h - 1, accent);

        String title = poolShortTitle(pool.type());
        String value = poolShortValue(pool);
        var pose = extractor.pose();
        pose.pushMatrix();
        float scale = 0.75f;
        pose.translate(cx + 5, cy + (h >= 19 ? 3 : 2));
        pose.scale(scale, scale);
        extractor.text(this.font, Component.literal(title), 0, 0, accent, false);
        pose.popMatrix();

        pose.pushMatrix();
        float vw = this.font.width(value) * scale;
        pose.translate(cx + w - 3 - vw, cy + (h >= 19 ? 3 : 2));
        pose.scale(scale, scale);
        extractor.text(
                this.font, Component.literal(value), 0, 0, pool.capacity() > 0 ? 0xFFE8EEF5 : COLOR_MUTED_TEXT, false);
        pose.popMatrix();

        int barY = cy + h - 4;
        int barLeft = cx + 5;
        int barW = w - 8;
        extractor.fill(barLeft, barY, barLeft + barW, barY + 2, 0xFF262E38);
        if (pool.capacity() > 0L && pool.stored() > 0L) {
            float ratio = Math.clamp((float) ((double) pool.stored() / (double) pool.capacity()), 0f, 1f);
            int fillW = Math.max(1, Math.round(barW * ratio));
            extractor.fill(barLeft, barY, barLeft + fillW, barY + 2, accent);
        }
    }

    private boolean handleResourcesClick(double mouseX, double mouseY, int button) {
        if (button != 0 && button != 1) {
            return false;
        }
        int x = contentLeft();
        int fluidTop = this.topPos + fluidGridOffsetY();
        int fRows = fluidVisibleRows();
        if (fRows <= 0) {
            return false;
        }
        int fluidBottom = fluidTop + fRows * SLOT_PITCH;
        if (mouseX < x + 6 || mouseX > x + 170 || mouseY < fluidTop || mouseY > fluidBottom) {
            return false;
        }
        List<ResourceNetwork.FluidEntry> fluids = getFilteredFluids();
        int startIndex = scrollOffset * ITEMS_PER_ROW;
        int maxCells = ITEMS_PER_ROW * fRows;
        for (int i = 0; i < maxCells; i++) {
            int idx = startIndex + i;
            if (idx >= fluids.size()) {
                break;
            }
            int col = i % ITEMS_PER_ROW;
            int row = i / ITEMS_PER_ROW;
            int sx = x + 8 + col * SLOT_PITCH;
            int sy = fluidTop + 1 + row * SLOT_PITCH;
            if (mouseX >= sx && mouseX < sx + 16 && mouseY >= sy && mouseY < sy + 16) {
                ClientPacketDistributor.sendToServer(
                        new TerminalFluidClickPayload(menu.containerId, fluids.get(idx).resource(), button));
                return true;
            }
        }
        if (!this.menu.getCarried().isEmpty()) {
            ClientPacketDistributor.sendToServer(
                    new TerminalFluidClickPayload(menu.containerId, FluidResource.EMPTY, button));
            return true;
        }
        return false;
    }

    private void extractResourcesTooltip(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        int x = contentLeft();
        int gridTop = this.topPos + 33;
        if (showPoolCards()) {
            NetworkPoolType[] order = {
                NetworkPoolType.ENERGY, NetworkPoolType.EXPERIENCE, NetworkPoolType.SOURCE, NetworkPoolType.SOULS
            };
            int cardH = poolCardHeight();
            int cardW = 79;
            for (int i = 0; i < order.length; i++) {
                int col = i % 2;
                int row = i / 2;
                int cx = x + 8 + col * (cardW + 2);
                int cy = gridTop + 2 + row * (cardH + 2);
                if (mouseX >= cx && mouseX < cx + cardW && mouseY >= cy && mouseY < cy + cardH) {
                    extractor.setTooltipForNextFrame(
                            this.font, buildPoolTooltip(findPool(order[i])), Optional.empty(), mouseX, mouseY);
                    return;
                }
            }
        }
        int fluidTop = this.topPos + fluidGridOffsetY();
        int fRows = fluidVisibleRows();
        List<ResourceNetwork.FluidEntry> fluids = getFilteredFluids();
        int startIndex = scrollOffset * ITEMS_PER_ROW;
        int maxCells = ITEMS_PER_ROW * fRows;
        for (int i = 0; i < maxCells; i++) {
            int idx = startIndex + i;
            if (idx >= fluids.size()) {
                break;
            }
            int col = i % ITEMS_PER_ROW;
            int row = i / ITEMS_PER_ROW;
            int sx = x + 8 + col * SLOT_PITCH;
            int sy = fluidTop + 1 + row * SLOT_PITCH;
            if (mouseX >= sx && mouseX < sx + 16 && mouseY >= sy && mouseY < sy + 16) {
                ResourceNetwork.FluidEntry entry = fluids.get(idx);
                List<Component> lines = new ArrayList<>();
                lines.add(entry.resource().getHoverName());
                lines.add(
                        Component.literal(
                                        String.format(
                                                Locale.ROOT,
                                                "%,d mB (%s)",
                                                entry.amount(),
                                                FluidFormat.formatAmount(entry.amount())))
                                .withStyle(ChatFormatting.AQUA));
                lines.add(
                        Component.literal("ЛКМ ведром — залить / набрать · ПКМ — набрать")
                                .withStyle(ChatFormatting.DARK_GRAY));
                extractor.setTooltipForNextFrame(this.font, lines, Optional.empty(), mouseX, mouseY);
                return;
            }
        }
    }

    private static List<Component> buildPoolTooltip(ResourceNetwork.PoolSummary pool) {
        List<Component> lines = new ArrayList<>();
        switch (pool.type()) {
            case ENERGY -> {
                lines.add(Component.literal("Общая энергия сети").withStyle(ChatFormatting.AQUA));
                lines.add(
                        Component.literal(String.format(Locale.ROOT, "%,d / %,d FE", pool.stored(), pool.capacity()))
                                .withStyle(ChatFormatting.WHITE));
                String rate = (pool.netRatePerTick() >= 0 ? "+" : "") + pool.netRatePerTick() + " FE/t";
                lines.add(
                        Component.literal("Баланс: " + rate + " · Энергоячеек: " + pool.nodeCount())
                                .withStyle(ChatFormatting.GRAY));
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
            }
            case SOURCE -> {
                lines.add(Component.literal("Исток сети (Ars Nouveau)").withStyle(ChatFormatting.LIGHT_PURPLE));
                lines.add(
                        Component.literal(
                                        String.format(
                                                Locale.ROOT,
                                                "%,d / %,d Source (%.1f кувш.)",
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

    private static int poolAccentColor(NetworkPoolType type) {
        return switch (type) {
            case ENERGY -> 0xFF3EC8D8;
            case EXPERIENCE -> 0xFF5BE374;
            case SOURCE -> 0xFFC77CFF;
            case SOULS -> 0xFF49E5D2;
        };
    }

    private static String poolShortTitle(NetworkPoolType type) {
        return switch (type) {
            case ENERGY -> "FE";
            case EXPERIENCE -> "XP";
            case SOURCE -> "Исток";
            case SOULS -> "Души";
        };
    }

    private static String poolShortValue(ResourceNetwork.PoolSummary pool) {
        if (pool.type() == NetworkPoolType.EXPERIENCE) {
            return XpMath.levelForXp(pool.stored()) + " ур.";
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
}
