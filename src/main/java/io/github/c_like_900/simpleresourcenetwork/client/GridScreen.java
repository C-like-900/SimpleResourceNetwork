package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.client.gui.TerminalFilterSidebar;
import io.github.c_like_900.simpleresourcenetwork.client.gui.GridViewport;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.SlotPositioner;
import io.github.c_like_900.simpleresourcenetwork.network.payload.GridActionPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.RequestCraftPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Screen for the Storage Grid Terminal with search, item extraction/insertion,
 * top-level sorting toolbar, tabs (All / Stored / Craft), craftable '+' badge,
 * scaled item counts to prevent overlap, and an opaque craft order modal dialog.
 */
public class GridScreen extends AbstractContainerScreen<GridMenu> {
    private static final int CONTENT_X = 96;
    private static final int CONTENT_WIDTH = 186;
    private int contentLeft() { return this.leftPos + CONTENT_X; }
    public enum SortMode {
        COUNT("По кол-ву"),
        NAME("По имени"),
        MOD("По моду");

        private final String label;
        SortMode(String label) { this.label = label; }
        public String getLabel() { return label; }
        public SortMode next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    public enum SortDirection {
        DESCENDING("⏷ Убыв."),
        ASCENDING("⏶ Возр.");

        private final String label;
        SortDirection(String label) { this.label = label; }
        public String getLabel() { return label; }
        public SortDirection toggle() {
            return this == DESCENDING ? ASCENDING : DESCENDING;
        }
    }

    public enum TabFilter {
        ALL("Все"),
        STORED("Склад"),
        CRAFTABLE("Крафт");

        private final String label;
        TabFilter(String label) { this.label = label; }
        public String getLabel() { return label; }
        public TabFilter next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    public record DisplayEntry(ItemStack stack, boolean isCraftable, PatternData pattern, int storedCount) {}

    public record IngredientRequirement(ItemStack item, int countNeeded, int countInStorage, int countToCraft, boolean isSubCraft) {}

    private EditBox searchBox;
    private TerminalFilterSidebar filterSidebar;
    private int scrollOffset = 0;
    private int dialogScrollOffset = 0;
    public static final int ITEMS_PER_ROW = 9;
    private int visibleRows = 7;

    private SortMode sortMode = SortMode.COUNT;
    private SortDirection sortDirection = SortDirection.DESCENDING;
    private TabFilter currentTab = TabFilter.ALL;

    private DarkButton modeBtn;
    private DarkButton dirBtn;
    private DarkButton tabBtn;
    private boolean isScrolling = false;

    // Craft Request Modal Dialog
    private boolean dialogOpen = false;
    private PatternData dialogPattern = null;
    private int orderCount = 1;

    public static int calculateDesiredHeight(int windowHeight) {
        int availableH = windowHeight - 24;
        int calcRows = (availableH - 130) / 18;
        int rows = Math.max(4, Math.min(18, calcRows));
        return 130 + rows * 18;
    }

    public GridScreen(GridMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, CONTENT_X + CONTENT_WIDTH + 100, calculateDesiredHeight(
                Minecraft.getInstance() != null && Minecraft.getInstance().getWindow() != null
                        ? Minecraft.getInstance().getWindow().getGuiScaledHeight() : 256
        ));
        this.visibleRows = Math.max(4, Math.min(18, (this.imageHeight - 130) / 18));
    }

    @Override
    protected void init() {
        this.visibleRows = Math.max(4, Math.min(18, (this.height - 24 - 130) / 18));
        int targetImageHeight = 130 + this.visibleRows * 18;
        ScreenHelper.setImageHeight(this, targetImageHeight);

        super.init();
        if(menu.isWireless()) io.github.c_like_900.simpleresourcenetwork.client.gui.WirelessTerminalTabs.add(
                b->addRenderableWidget(b),menu.containerId,leftPos+imageWidth+2,topPos+4,0);

        filterSidebar = new TerminalFilterSidebar(menu.terminalFilterState(), font,
                leftPos + 2, topPos + 4, 90, imageHeight - 8, false, () -> scrollOffset = 0);

        int pStartX = CONTENT_X + 7;
        int pStartY = 48 + this.visibleRows * 18;
        int hotbarY = pStartY + 58;
        this.inventoryLabelX = pStartX;
        this.inventoryLabelY = pStartY - 11;

        SlotPositioner.positionInventorySlots(this.menu, pStartX, pStartY, hotbarY);
        SlotPositioner.setSlotPosition(menu.slots.get(GridMenu.RESULT_SLOT),354,74);
        for(int i=0;i<9;i++) SlotPositioner.setSlotPosition(menu.slots.get(GridMenu.CRAFT_START+i),292+i%3*18,56+i/3*18);

        // Search bar: x = leftPos + 60, y = topPos + 4, width = 118
        this.searchBox = new EditBox(this.font, contentLeft() + 60, this.topPos + 4, 118, 11, Component.literal("Search"));
        this.searchBox.setMaxLength(30);
        this.searchBox.setBordered(false);
        this.searchBox.setVisible(true);
        this.searchBox.setTextColor(0xFFFFFF);
        this.addRenderableWidget(this.searchBox);

        // Top Toolbar right above the item grid (y = topPos + 18)
        // 1. Tab filter button [ Все ] / [ Склад ] / [ Крафт ]
        this.tabBtn = this.addRenderableWidget(DarkButton.builder(Component.literal(currentTab.getLabel()), b -> {
            currentTab = currentTab.next();
            b.setMessage(Component.literal(currentTab.getLabel()));
            scrollOffset = 0;
        }).bounds(contentLeft() + 7, this.topPos + 18, 48, 13).build());

        // 2. Sorting mode button [ По кол-ву ] / [ По имени ] / [ По моду ]
        this.modeBtn = this.addRenderableWidget(DarkButton.builder(Component.literal(sortMode.getLabel()), b -> {
            sortMode = sortMode.next();
            b.setMessage(Component.literal(sortMode.getLabel()));
        }).bounds(contentLeft() + 58, this.topPos + 18, 70, 13).build());

        // 3. Sorting direction button [ ⏷ Убыв. ] / [ ⏶ Возр. ]
        this.dirBtn = this.addRenderableWidget(DarkButton.builder(Component.literal(sortDirection.getLabel()), b -> {
            sortDirection = sortDirection.toggle();
            b.setMessage(Component.literal(sortDirection.getLabel()));
        }).bounds(contentLeft() + 131, this.topPos + 18, 48, 13).build());

    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.dialogOpen) {
            if (event.key() == 256) { // ESC
                this.dialogOpen = false;
                return true;
            }
        }
        if (this.searchBox != null && this.searchBox.isFocused()) {
            if (event.key() == 256) {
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
        for (PatternData p : patterns) {
            if (p != null && p.isValid()) {
                String key = BuiltInRegistries.ITEM.getKey(p.output().getItem()).toString();
                patternMap.put(key, p);
            }
        }

        List<DisplayEntry> list = new ArrayList<>();
        Set<String> addedItemKeys = new HashSet<>();

        // Add stored items
        for (ItemStack st : stored) {
            if (st.isEmpty()) continue;
            String key = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
            addedItemKeys.add(key);
            PatternData p = patternMap.get(key);
            list.add(new DisplayEntry(st, p != null, p, st.getCount()));
        }

        // Add craftable-only items
        for (PatternData p : patterns) {
            if (p != null && p.isValid()) {
                String key = BuiltInRegistries.ITEM.getKey(p.output().getItem()).toString();
                if (!addedItemKeys.contains(key)) {
                    addedItemKeys.add(key);
                    list.add(new DisplayEntry(p.output().copyWithCount(1), true, p, 0));
                }
            }
        }

        // Display categories do not alter the unfiltered storage and recipe lists used by planning.
        list.removeIf(entry -> !menu.terminalFilterState().matches(entry.stack()));

        // Tab filter
        if (currentTab == TabFilter.STORED) {
            list = list.stream().filter(e -> e.storedCount > 0).collect(Collectors.toList());
        } else if (currentTab == TabFilter.CRAFTABLE) {
            list = list.stream().filter(DisplayEntry::isCraftable).collect(Collectors.toList());
        }

        // Search filter
        if (searchBox != null && !searchBox.getValue().trim().isEmpty()) {
            String filter = searchBox.getValue().trim().toLowerCase();
            list = list.stream()
                    .filter(e -> e.stack.getHoverName().getString().toLowerCase().contains(filter))
                    .collect(Collectors.toList());
        }

        // Sorting
        Comparator<DisplayEntry> comparator = switch (sortMode) {
            case COUNT -> Comparator.comparingInt(DisplayEntry::storedCount);
            case NAME -> Comparator.comparing(e -> e.stack.getHoverName().getString(), String.CASE_INSENSITIVE_ORDER);
            case MOD -> Comparator.comparing(e -> BuiltInRegistries.ITEM.getKey(e.stack.getItem()).getNamespace(), String.CASE_INSENSITIVE_ORDER);
        };

        if (sortDirection == SortDirection.DESCENDING) {
            comparator = comparator.reversed();
        }

        if (sortMode != SortMode.NAME) {
            comparator = comparator.thenComparing(e -> e.stack.getHoverName().getString(), String.CASE_INSENSITIVE_ORDER);
        }

        list.sort(comparator);
        scrollOffset = GridViewport.clampOffset(scrollOffset, list.size(), ITEMS_PER_ROW, visibleRows);
        return list;
    }

    private List<IngredientRequirement> calculateIngredients(PatternData rootPattern, int orderCount) {
        if (rootPattern == null || !rootPattern.isValid() || orderCount <= 0) return Collections.emptyList();

        List<PatternData> allPatterns = menu.getCraftablePatterns();
        List<ItemStack> stored = menu.getStoredItems();

        Map<String, Integer> virtualStorage = new HashMap<>();
        Map<String, ItemStack> sampleItems = new LinkedHashMap<>();

        for (ItemStack s : stored) {
            if (s != null && !s.isEmpty()) {
                String key = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
                virtualStorage.put(key, virtualStorage.getOrDefault(key, 0) + s.getCount());
                sampleItems.putIfAbsent(key, s.copyWithCount(1));
            }
        }

        Map<String, Integer> rawNeeded = new LinkedHashMap<>();
        Map<String, Integer> toCraftCounts = new LinkedHashMap<>();

        record CraftGoal(ItemStack stack, int count) {}
        Deque<CraftGoal> queue = new ArrayDeque<>();

        int rootPerCraft = Math.max(1, rootPattern.output().getCount());
        int rootCycles = (int) Math.ceil((double) orderCount / rootPerCraft);
        for (ItemStack in : rootPattern.inputs()) {
            if (in != null && !in.isEmpty()) {
                queue.add(new CraftGoal(in, in.getCount() * rootCycles));
            }
        }

        Set<String> visited = new HashSet<>();
        int iterations = 0;

        while (!queue.isEmpty() && iterations++ < 50) {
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
                for (PatternData p : allPatterns) {
                    if (p != null && p.isValid() && ItemStack.isSameItemSameComponents(p.output(), item)) {
                        subPattern = p;
                        break;
                    }
                }

                if (subPattern != null && !visited.contains(key)) {
                    visited.add(key);
                    int perSubCraft = Math.max(1, subPattern.output().getCount());
                    int subCycles = (int) Math.ceil((double) deficit / perSubCraft);
                    toCraftCounts.put(key, toCraftCounts.getOrDefault(key, 0) + subCycles * perSubCraft);

                    for (ItemStack subIn : subPattern.inputs()) {
                        if (subIn != null && !subIn.isEmpty()) {
                            queue.add(new CraftGoal(subIn, subIn.getCount() * subCycles));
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
            for (ItemStack s : stored) {
                if (ItemStack.isSameItemSameComponents(s, sample)) inStorage += s.getCount();
            }
            int totalNeeded = rawNeeded.getOrDefault(key, 0) + toCraft;
            result.add(new IngredientRequirement(sample, totalNeeded, inStorage, toCraft, true));
        }

        // 2. Add raw materials needed from storage
        for (Map.Entry<String, Integer> entry : rawNeeded.entrySet()) {
            String key = entry.getKey();
            if (toCraftCounts.containsKey(key)) continue;
            ItemStack sample = sampleItems.get(key);
            int needed = entry.getValue();
            int inStorage = 0;
            for (ItemStack s : stored) {
                if (ItemStack.isSameItemSameComponents(s, sample)) inStorage += s.getCount();
            }
            result.add(new IngredientRequirement(sample, needed, inStorage, 0, false));
        }

        return result;
    }

    public static String formatCount(int count) {
        if (count < 1000) {
            return String.valueOf(count);
        } else if (count < 10000) {
            String s = String.format(java.util.Locale.ROOT, "%.1fk", count / 1000.0);
            return s.endsWith(".0k") ? (count / 1000) + "k" : s;
        } else if (count < 1000000) {
            return (count / 1000) + "k";
        } else {
            String s = String.format(java.util.Locale.ROOT, "%.1fM", count / 1000000.0);
            return s.endsWith(".0M") ? (count / 1000000) + "M" : s;
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        int x = contentLeft();
        int y = this.topPos;

        // Main industrial frame (198 x 278)
        extractor.fill(x, y, x + CONTENT_WIDTH, y + this.imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, CONTENT_WIDTH, this.imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, CONTENT_WIDTH - 2, this.imageHeight - 2, 0xFF18181A);
        if (filterSidebar != null) filterSidebar.draw(extractor, mouseX, mouseY);
        int craftX=leftPos+282;
        extractor.fill(craftX,y,craftX+100,y+imageHeight,0xFF2A2A2E);
        extractor.outline(craftX,y,100,imageHeight,0xFF4A4A52);
        extractor.text(font,Component.translatable("gui.simple_resource_network.terminal_crafting"),craftX+8,y+36,0xFFE0E0E0,false);
        for(int i=GridMenu.RESULT_SLOT;i<GridMenu.CRAFT_END;i++) {
            var slot=menu.slots.get(i);
            int sx=leftPos+slot.x-1,sy=topPos+slot.y-1;
            extractor.fill(sx,sy,sx+18,sy+18,0xFF1E1E22);
            extractor.outline(sx,sy,18,18,0xFF53535C);
        }

        // Search bar background
        extractor.fill(x + 58, y + 3, x + 179, y + 16, 0xFF18181C);
        extractor.outline(x + 58, y + 3, 121, 13, 0xFF5A5A62);

        // Storage grid area background (9 cols x visibleRows rows) starting at y + 33
        int gridH = this.visibleRows * 18 + 2;
        extractor.fill(x + 6, y + 33, x + 170, y + 33 + gridH, 0xFF1E1E22);
        extractor.outline(x + 6, y + 33, 164, gridH, 0xFF3E3E44);
        for (int r = 0; r < this.visibleRows; r++) {
            for (int c = 0; c < ITEMS_PER_ROW; c++) {
                int sx = x + 7 + c * 18;
                int sy = y + 34 + r * 18;
                extractor.outline(sx, sy, 18, 18, 0xFF2C2C34);
            }
        }

        // Vertical Scrollbar track (x = 172..180, y = 33, height = gridH)
        int sbX = x + 172;
        int sbY = y + 33;
        int sbW = 8;
        int sbH = gridH;
        extractor.fill(sbX, sbY, sbX + sbW, sbY + sbH, 0xFF141416);
        extractor.outline(sbX, sbY, sbW, sbH, 0xFF35353C);

        List<DisplayEntry> entries = getFilteredEntries();
        int totalRows = (int) Math.ceil((double) entries.size() / ITEMS_PER_ROW);
        int maxScrollOffset = Math.max(0, totalRows - this.visibleRows);

        int thumbH = Math.max(16, (int) ((float) this.visibleRows / Math.max(this.visibleRows, totalRows) * sbH));
        int thumbY = sbY + (maxScrollOffset > 0 ? (int) ((float) scrollOffset / maxScrollOffset * (sbH - thumbH)) : 0);

        if (maxScrollOffset > 0) {
            boolean thumbHover = mouseX >= sbX && mouseX <= sbX + sbW && mouseY >= thumbY && mouseY <= thumbY + thumbH;
            int thumbBg = (isScrolling || thumbHover) ? 0xFF555562 : 0xFF3A3A44;
            int thumbBorder = (isScrolling || thumbHover) ? 0xFF888899 : 0xFF50505A;
            extractor.fill(sbX + 1, thumbY, sbX + sbW - 1, thumbY + thumbH, thumbBg);
            extractor.outline(sbX + 1, thumbY, sbW - 2, thumbH, thumbBorder);
        } else {
            extractor.fill(sbX + 1, sbY + 1, sbX + sbW - 1, sbY + thumbH, 0xFF202024);
            extractor.outline(sbX + 1, sbY + 1, sbW - 2, thumbH, 0xFF2D2D33);
        }

        // Player inventory background area (startX = 7, startY = 48 + visibleRows * 18)
        int pStartX = x + 7;
        int pStartY = y + 48 + this.visibleRows * 18;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                int sx = pStartX + c * 18 - 1;
                int sy = pStartY + r * 18 - 1;
                extractor.fill(sx, sy, sx + 18, sy + 18, 0xFF1E1E22);
                extractor.outline(sx, sy, 18, 18, 0xFF35353C);
            }
        }

        // Hotbar backdrop (y = pStartY + 58)
        int hotbarY = pStartY + 58;
        for (int c = 0; c < 9; c++) {
            int sx = pStartX + c * 18 - 1;
            extractor.fill(sx, hotbarY - 1, sx + 18, hotbarY + 17, 0xFF1E1E22);
            extractor.outline(sx, hotbarY - 1, 18, 18, 0xFF35353C);
        }

        // Render grid items
        int startIndex = scrollOffset * ITEMS_PER_ROW;
        int itemsPerPage = ITEMS_PER_ROW * this.visibleRows;
        for (int i = 0; i < itemsPerPage; i++) {
            int itemIndex = startIndex + i;
            if (itemIndex >= entries.size()) break;

            DisplayEntry entry = entries.get(itemIndex);
            int col = i % ITEMS_PER_ROW;
            int row = i / ITEMS_PER_ROW;
            int itemX = x + 8 + col * 18;
            int itemY = y + 35 + row * 18;

            extractor.item(entry.stack, itemX, itemY);
            extractor.itemDecorations(this.font, entry.stack, itemX, itemY, "");

            // Scaled Item Count text to strictly prevent adjacent slot overlap
            if (entry.storedCount > 0) {
                String countStr = formatCount(entry.storedCount);
                if (countStr.length() <= 2) {
                    int textWidth = this.font.width(countStr);
                    extractor.text(this.font, Component.literal(countStr), itemX + 17 - textWidth, itemY + 9, 0xFFFFFFFF, true);
                } else {
                    var pose = extractor.pose();
                    pose.pushMatrix();
                    float scale = 0.65f;
                    float sw = this.font.width(countStr) * scale;
                    float targetX = itemX + 16 - sw;
                    float targetY = itemY + 16 - 9 * scale;
                    pose.translate(targetX, targetY);
                    pose.scale(scale, scale);
                    extractor.text(this.font, Component.literal(countStr), 0, 0, 0xFFFFFFFF, true);
                    pose.popMatrix();
                }
            }

            // '+' plus sign badge in top-left corner
            if (entry.isCraftable) {
                extractor.text(this.font, Component.literal("+"), itemX + 2, itemY + 1, 0xFFFFAA00, true);
            }
        }
    }

    private void renderCraftDialog(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        int dw = 236;
        int dh = 186;
        int dx = (this.width - dw) / 2;
        int dy = (this.height - dh) / 2;

        // Dark modal overlay backdrop dimming entire screen
        extractor.fill(0, 0, this.width, this.height, 0x85000000);

        // Solid opaque dialog frame
        extractor.fill(dx, dy, dx + dw, dy + dh, 0xFF232226);
        extractor.outline(dx, dy, dw, dh, 0xFF4A4A54);
        extractor.outline(dx + 1, dy + 1, dw - 2, dh - 2, 0xFF141416);

        // Header
        extractor.fill(dx + 2, dy + 2, dx + dw - 2, dy + 16, 0xFF2B2A30);
        extractor.text(this.font, Component.literal("Заказ автокрафта").withStyle(ChatFormatting.GOLD), dx + 8, dy + 5, 0xFFFFAA00, false);

        // Target item icon & name
        ItemStack output = dialogPattern.output();
        extractor.item(output, dx + 10, dy + 22);

        String outName = output.getHoverName().getString();
        if (this.font.width(outName) > 185) {
            outName = this.font.plainSubstrByWidth(outName, 178) + "…";
        }
        extractor.text(this.font, Component.literal(outName), dx + 32, dy + 21, 0xFFFFFFFF, true);
        extractor.text(this.font, Component.literal("Заказ: " + orderCount + " шт.").withStyle(ChatFormatting.YELLOW), dx + 32, dy + 31, 0xFFFFCC33, false);

        // Adjustment Buttons Row (-64, -10, -1, +1, +10, +64, Сброс)
        int btnY = dy + 44;
        drawDialogButton(extractor, mouseX, mouseY, dx + 10, btnY, 26, 13, "-64");
        drawDialogButton(extractor, mouseX, mouseY, dx + 38, btnY, 26, 13, "-10");
        drawDialogButton(extractor, mouseX, mouseY, dx + 66, btnY, 22, 13, "-1");
        drawDialogButton(extractor, mouseX, mouseY, dx + 90, btnY, 22, 13, "+1");
        drawDialogButton(extractor, mouseX, mouseY, dx + 114, btnY, 26, 13, "+10");
        drawDialogButton(extractor, mouseX, mouseY, dx + 142, btnY, 26, 13, "+64");
        drawDialogButton(extractor, mouseX, mouseY, dx + 170, btnY, 56, 13, "Сброс");

        // Ingredients Checklist Box
        extractor.text(this.font, Component.literal("Ингредиенты:").withStyle(ChatFormatting.GRAY), dx + 10, dy + 61, 0xFFAAAAAA, false);
        int listY = dy + 71;
        int listH = 92;
        extractor.fill(dx + 9, listY, dx + dw - 9, listY + listH, 0xFF17171A);
        extractor.outline(dx + 9, listY, dw - 18, listH, 0xFF35353C);

        List<IngredientRequirement> requirements = calculateIngredients(dialogPattern, orderCount);
        boolean canCraftAll = true;
        for (IngredientRequirement req : requirements) {
            if (!req.isSubCraft() && req.countInStorage() < req.countNeeded()) {
                canCraftAll = false;
                break;
            }
        }

        int maxReqScroll = Math.max(0, requirements.size() - 5);
        int startIdx = Math.min(dialogScrollOffset, maxReqScroll);

        for (int i = 0; i < Math.min(5, requirements.size()); i++) {
            IngredientRequirement req = requirements.get(startIdx + i);
            int rowY = listY + 1 + i * 18;
            extractor.item(req.item(), dx + 11, rowY);

            // Truncate name cleanly by pixel width
            String inName = req.item().getHoverName().getString();
            if (this.font.width(inName) > 115) {
                inName = this.font.plainSubstrByWidth(inName, 108) + "…";
            }
            extractor.text(this.font, Component.literal(inName), dx + 32, rowY + 4, 0xFFDDDDDD, false);

            if (req.isSubCraft()) {
                String craftStr = "Крафт: " + req.countToCraft();
                int badgeX = dx + dw - 20;
                int countX = badgeX - 4 - this.font.width(craftStr);
                extractor.text(this.font, Component.literal(craftStr), countX, rowY + 4, 0xFF00E5FF, false);
                extractor.text(this.font, Component.literal("⚙"), badgeX, rowY + 4, 0xFFFFAA00, false);
            } else {
                boolean hasEnough = req.countInStorage() >= req.countNeeded();
                String countStr = req.countInStorage() + "/" + req.countNeeded();
                String badge = hasEnough ? "✓" : "✖";
                int badgeColor = hasEnough ? 0xFF55FF55 : 0xFFFF5555;

                int badgeX = dx + dw - 20;
                int countX = badgeX - 4 - this.font.width(countStr);

                extractor.text(this.font, Component.literal(countStr), countX, rowY + 4, hasEnough ? 0xFF88AA88 : 0xFFFF7777, false);
                extractor.text(this.font, Component.literal(badge), badgeX, rowY + 4, badgeColor, false);
            }
        }

        // Action Buttons: Создать / Отмена
        int actionY = dy + 165;
        int createBg = canCraftAll ? (isHovering(dx + 10, actionY, 104, 16, mouseX, mouseY) ? 0xFF2E7D32 : 0xFF1B5E20) : 0xFF2E2E32;
        int createBorder = canCraftAll ? 0xFF4CAF50 : 0xFF454550;
        extractor.fill(dx + 10, actionY, dx + 114, actionY + 16, createBg);
        extractor.outline(dx + 10, actionY, 104, 16, createBorder);
        int createTextW = this.font.width("Создать");
        extractor.text(this.font, Component.literal("Создать"), dx + 10 + (104 - createTextW) / 2, actionY + 4, canCraftAll ? 0xFFFFFFFF : 0xFF888888, false);

        boolean cancelHover = isHovering(dx + 122, actionY, 104, 16, mouseX, mouseY);
        int cancelBg = cancelHover ? 0xFF8A1E1E : 0xFF5E1B1B;
        extractor.fill(dx + 122, actionY, dx + 226, actionY + 16, cancelBg);
        extractor.outline(dx + 122, actionY, 104, 16, 0xFFAF4C4C);
        int cancelTextW = this.font.width("Отмена");
        extractor.text(this.font, Component.literal("Отмена"), dx + 122 + (104 - cancelTextW) / 2, actionY + 4, 0xFFFFFFFF, false);
    }

    private void drawDialogButton(GuiGraphicsExtractor extractor, int mouseX, int mouseY, int bx, int by, int bw, int bh, String text) {
        boolean hover = mouseX >= bx && mouseX <= bx + bw && mouseY >= by && mouseY <= by + bh;
        extractor.fill(bx, by, bx + bw, by + bh, hover ? 0xFF3A3428 : 0xFF242018);
        extractor.outline(bx, by, bw, bh, hover ? 0xFFFFB300 : 0xFF5A4A30);
        int textX = bx + (bw - this.font.width(text)) / 2;
        int textY = by + (bh - 8) / 2;
        extractor.text(this.font, Component.literal(text), textX, textY, hover ? 0xFFFFFFFF : 0xFFCCCCCC, false);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        extractor.text(this.font, Component.translatable("gui.simple_resource_network.grid"), CONTENT_X + 7, 6, 0xFFE0C060, false);
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFFA0A0A0, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);

        // Render modal craft dialog on top of all slots and inventory
        if (dialogOpen && dialogPattern != null) {
            renderCraftDialog(extractor, mouseX, mouseY);
            return;
        }

        if (this.menu.getCarried().isEmpty()) {
            List<DisplayEntry> entries = getFilteredEntries();
            int startIndex = scrollOffset * ITEMS_PER_ROW;
            int itemsPerPage = ITEMS_PER_ROW * this.visibleRows;

            for (int i = 0; i < itemsPerPage; i++) {
                int itemIndex = startIndex + i;
                if (itemIndex >= entries.size()) break;

                DisplayEntry entry = entries.get(itemIndex);
                int col = i % ITEMS_PER_ROW;
                int row = i / ITEMS_PER_ROW;
                int itemX = contentLeft() + 8 + col * 18;
                int itemY = this.topPos + 35 + row * 18;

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
        if (filterSidebar != null && filterSidebar.mouseClicked(event)) return true;

        int gridH = this.visibleRows * 18 + 2;

        // Scrollbar click (sbX = 172..180)
        int sbX = contentLeft() + 172;
        int sbY = this.topPos + 33;
        int sbW = 8;
        int sbH = gridH;
        if (button == 0 && mouseX >= sbX && mouseX <= sbX + sbW && mouseY >= sbY && mouseY <= sbY + sbH) {
            this.isScrolling = true;
            updateScrollFromMouse(mouseY);
            return true;
        }

        // Grid slots click (col 0..8, itemX = leftPos + 8 + col * 18)
        List<DisplayEntry> entries = getFilteredEntries();
        int startIndex = scrollOffset * ITEMS_PER_ROW;
        int itemsPerPage = ITEMS_PER_ROW * this.visibleRows;

        for (int i = 0; i < itemsPerPage; i++) {
            int itemIndex = startIndex + i;
            if (itemIndex >= entries.size()) break;

            int col = i % ITEMS_PER_ROW;
            int row = i / ITEMS_PER_ROW;
            int itemX = contentLeft() + 8 + col * 18;
            int itemY = this.topPos + 35 + row * 18;

            if (mouseX >= itemX && mouseX <= itemX + 16 && mouseY >= itemY && mouseY <= itemY + 16) {
                DisplayEntry clicked = entries.get(itemIndex);

                boolean clickedBadge = (mouseX >= itemX && mouseX <= itemX + 8 && mouseY >= itemY && mouseY <= itemY + 8);
                boolean wantCraft = clicked.isCraftable && (currentTab == TabFilter.CRAFTABLE || clicked.storedCount == 0 || event.hasShiftDown() || button == 2 || clickedBadge);

                if (wantCraft) {
                    this.dialogPattern = clicked.pattern;
                    this.orderCount = 1;
                    this.dialogScrollOffset = 0;
                    this.dialogOpen = true;
                    return true;
                } else if (clicked.storedCount > 0) {
                    int amount = (button == 1) ? 1 : clicked.stack.getMaxStackSize();
                    ClientPacketDistributor.sendToServer(new GridActionPayload(clicked.stack, amount, true));
                    return true;
                }
            }
        }

        // Click in storage area to insert carried item (x = 6..170)
        if (mouseX >= contentLeft() + 6 && mouseX <= contentLeft() + 170 && mouseY >= this.topPos + 33 && mouseY <= this.topPos + 33 + gridH) {
            if (!this.menu.getCarried().isEmpty()) {
                ClientPacketDistributor.sendToServer(new GridActionPayload(ItemStack.EMPTY, 0, false));
                return true;
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    private void handleDialogClick(double mouseX, double mouseY) {
        int dw = 236;
        int dh = 186;
        int dx = (this.width - dw) / 2;
        int dy = (this.height - dh) / 2;
        int btnY = dy + 44;

        // Button -64
        if (mouseX >= dx + 10 && mouseX <= dx + 36 && mouseY >= btnY && mouseY <= btnY + 13) {
            orderCount = Math.max(1, orderCount - 64);
            return;
        }
        // Button -10
        if (mouseX >= dx + 38 && mouseX <= dx + 64 && mouseY >= btnY && mouseY <= btnY + 13) {
            orderCount = Math.max(1, orderCount - 10);
            return;
        }
        // Button -1
        if (mouseX >= dx + 66 && mouseX <= dx + 88 && mouseY >= btnY && mouseY <= btnY + 13) {
            orderCount = Math.max(1, orderCount - 1);
            return;
        }
        // Button +1
        if (mouseX >= dx + 90 && mouseX <= dx + 112 && mouseY >= btnY && mouseY <= btnY + 13) {
            orderCount = Math.min(1000, orderCount + 1);
            return;
        }
        // Button +10
        if (mouseX >= dx + 114 && mouseX <= dx + 140 && mouseY >= btnY && mouseY <= btnY + 13) {
            orderCount = Math.min(1000, orderCount + 10);
            return;
        }
        // Button +64
        if (mouseX >= dx + 142 && mouseX <= dx + 168 && mouseY >= btnY && mouseY <= btnY + 13) {
            orderCount = Math.min(1000, orderCount + 64);
            return;
        }
        // Button Сброс
        if (mouseX >= dx + 170 && mouseX <= dx + 226 && mouseY >= btnY && mouseY <= btnY + 13) {
            orderCount = 1;
            return;
        }

        // Action: Создать
        int actionY = dy + 165;
        if (mouseX >= dx + 10 && mouseX <= dx + 114 && mouseY >= actionY && mouseY <= actionY + 16) {
            if (dialogPattern != null && orderCount > 0) {
                List<IngredientRequirement> requirements = calculateIngredients(dialogPattern, orderCount);
                boolean canCraftAll = true;
                for (IngredientRequirement req : requirements) {
                    if (!req.isSubCraft() && req.countInStorage() < req.countNeeded()) {
                        canCraftAll = false;
                        break;
                    }
                }
                if (canCraftAll) {
                    ClientPacketDistributor.sendToServer(new RequestCraftPayload(dialogPattern, orderCount));
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    dialogOpen = false;
                }
            }
            return;
        }

        // Action: Отмена
        if (mouseX >= dx + 122 && mouseX <= dx + 226 && mouseY >= actionY && mouseY <= actionY + 16) {
            dialogOpen = false;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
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
        List<DisplayEntry> items = getFilteredEntries();
        int totalRows = (int) Math.ceil((double) items.size() / ITEMS_PER_ROW);
        int maxScrollOffset = Math.max(0, totalRows - this.visibleRows);
        if (maxScrollOffset <= 0) {
            this.scrollOffset = 0;
            return;
        }
        int sbY = this.topPos + 33;
        int sbH = this.visibleRows * 18 + 2;
        int thumbH = Math.max(16, (int) ((float) this.visibleRows / Math.max(this.visibleRows, totalRows) * sbH));
        int availableH = sbH - thumbH;
        if (availableH <= 0) return;

        float ratio = (float) (mouseY - sbY - (thumbH / 2.0)) / availableH;
        ratio = Math.max(0.0f, Math.min(1.0f, ratio));
        this.scrollOffset = Math.round(ratio * maxScrollOffset);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!dialogOpen && filterSidebar != null && filterSidebar.mouseScrolled(mouseX, mouseY, scrollY)) return true;
        if (dialogOpen && dialogPattern != null) {
            List<IngredientRequirement> reqs = calculateIngredients(dialogPattern, orderCount);
            int maxReqScroll = Math.max(0, reqs.size() - 5);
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
}
