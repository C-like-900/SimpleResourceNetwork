package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.network.payload.GridActionPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.RequestCraftPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Screen for the Storage Grid Terminal with search, item extraction/insertion,
 * sorting, tabs (All / Stored / Craft), craftable '+' badge, and craft order dialog with recipe tree.
 */
public class GridScreen extends AbstractContainerScreen<GridMenu> {
    public enum SortMode {
        COUNT("Кол-во"),
        NAME("Имя"),
        MOD("Мод");

        private final String label;
        SortMode(String label) { this.label = label; }
        public String getLabel() { return label; }
        public SortMode next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    public enum SortDirection {
        DESCENDING("▼"),
        ASCENDING("▲");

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

    public record IngredientRequirement(ItemStack item, int countNeeded, int countInStorage, boolean hasPattern) {}

    private EditBox searchBox;
    private int scrollOffset = 0;
    private static final int ITEMS_PER_ROW = 9;
    private static final int VISIBLE_ROWS = 8;
    private static final int ITEMS_PER_PAGE = ITEMS_PER_ROW * VISIBLE_ROWS;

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

    public GridScreen(GridMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 198, 266);
        this.inventoryLabelX = 18;
        this.inventoryLabelY = 170;
    }

    @Override
    protected void init() {
        super.init();

        // Search bar: x = leftPos + 68, y = topPos + 4, width = 76
        this.searchBox = new EditBox(this.font, this.leftPos + 68, this.topPos + 4, 76, 11, Component.literal("Search"));
        this.searchBox.setMaxLength(30);
        this.searchBox.setBordered(false);
        this.searchBox.setVisible(true);
        this.searchBox.setTextColor(0xFFFFFF);
        this.addRenderableWidget(this.searchBox);

        // Tab filter button at top right (x = leftPos + 148)
        this.tabBtn = this.addRenderableWidget(DarkButton.builder(Component.literal(currentTab.getLabel()), b -> {
            currentTab = currentTab.next();
            b.setMessage(Component.literal(currentTab.getLabel()));
            scrollOffset = 0;
        }).bounds(this.leftPos + 148, this.topPos + 3, 40, 13).build());

        // Sorting controls bar at y = 166
        this.modeBtn = this.addRenderableWidget(DarkButton.builder(Component.literal(sortMode.getLabel()), b -> {
            sortMode = sortMode.next();
            b.setMessage(Component.literal(sortMode.getLabel()));
        }).bounds(this.leftPos + 94, this.topPos + 166, 56, 14).build());

        this.dirBtn = this.addRenderableWidget(DarkButton.builder(Component.literal(sortDirection.getLabel()), b -> {
            sortDirection = sortDirection.toggle();
            b.setMessage(Component.literal(sortDirection.getLabel()));
        }).bounds(this.leftPos + 154, this.topPos + 166, 26, 14).build());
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
        List<ItemStack> stored = this.menu.getStoredItems();
        List<PatternData> patterns = this.menu.getCraftablePatterns();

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
        return list;
    }

    private List<IngredientRequirement> calculateIngredients(PatternData pattern, int count) {
        if (pattern == null || !pattern.isValid()) return Collections.emptyList();

        int perCraft = Math.max(1, pattern.output().getCount());
        int craftsNeeded = (int) Math.ceil((double) count / perCraft);

        Map<String, ItemStack> uniqueItems = new LinkedHashMap<>();
        Map<String, Integer> neededCounts = new LinkedHashMap<>();

        for (ItemStack in : pattern.inputs()) {
            if (in != null && !in.isEmpty()) {
                String key = BuiltInRegistries.ITEM.getKey(in.getItem()).toString();
                uniqueItems.putIfAbsent(key, in.copyWithCount(1));
                neededCounts.put(key, neededCounts.getOrDefault(key, 0) + in.getCount() * craftsNeeded);
            }
        }

        List<PatternData> allPatterns = menu.getCraftablePatterns();
        List<ItemStack> stored = menu.getStoredItems();

        List<IngredientRequirement> requirements = new ArrayList<>();
        for (Map.Entry<String, ItemStack> entry : uniqueItems.entrySet()) {
            String key = entry.getKey();
            ItemStack sample = entry.getValue();
            int needed = neededCounts.get(key);

            int inStorage = 0;
            for (ItemStack s : stored) {
                if (ItemStack.isSameItemSameComponents(s, sample)) {
                    inStorage += s.getCount();
                }
            }

            boolean hasPattern = false;
            for (PatternData p : allPatterns) {
                if (p != null && p.isValid() && ItemStack.isSameItemSameComponents(p.output(), sample)) {
                    hasPattern = true;
                    break;
                }
            }

            requirements.add(new IngredientRequirement(sample, needed, inStorage, hasPattern));
        }

        return requirements;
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
        int x = this.leftPos;
        int y = this.topPos;

        // Main industrial frame (198 x 266)
        extractor.fill(x, y, x + this.imageWidth, y + this.imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, this.imageWidth, this.imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, this.imageWidth - 2, this.imageHeight - 2, 0xFF18181A);

        // Search bar background
        extractor.fill(x + 66, y + 3, x + 146, y + 16, 0xFF18181C);
        extractor.outline(x + 66, y + 3, 80, 13, 0xFF5A5A62);

        // Storage grid area background (9 cols x 8 rows = 72 items)
        extractor.fill(x + 7, y + 19, x + 170, y + 164, 0xFF1E1E22);
        extractor.outline(x + 7, y + 19, 163, 145, 0xFF3E3E44);
        for (int r = 0; r < VISIBLE_ROWS; r++) {
            for (int c = 0; c < ITEMS_PER_ROW; c++) {
                int sx = x + 7 + c * 18;
                int sy = y + 19 + r * 18;
                extractor.outline(sx, sy, 18, 18, 0xFF2C2C34);
            }
        }

        // Vertical Scrollbar track (x = 174..188, y = 20..164, height = 144)
        int sbX = x + 174;
        int sbY = y + 20;
        int sbW = 14;
        int sbH = 144;
        extractor.fill(sbX, sbY, sbX + sbW, sbY + sbH, 0xFF141416);
        extractor.outline(sbX, sbY, sbW, sbH, 0xFF35353C);

        List<DisplayEntry> entries = getFilteredEntries();
        int totalRows = (int) Math.ceil((double) entries.size() / ITEMS_PER_ROW);
        int maxScrollOffset = Math.max(0, totalRows - VISIBLE_ROWS);

        int thumbH = Math.max(16, (int) ((float) VISIBLE_ROWS / Math.max(VISIBLE_ROWS, totalRows) * sbH));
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

        // Player inventory background area (startX = 18, startY = 184)
        int pStartX = x + 17;
        int pStartY = y + 183;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                int sx = pStartX + c * 18;
                int sy = pStartY + r * 18;
                extractor.fill(sx, sy, sx + 18, sy + 18, 0xFF1E1E22);
                extractor.outline(sx, sy, 18, 18, 0xFF2C2C34);
            }
        }

        // Hotbar backdrop
        int hotbarY = pStartY + 58;
        for (int c = 0; c < 9; c++) {
            int sx = pStartX + c * 18;
            extractor.fill(sx, hotbarY, sx + 18, hotbarY + 18, 0xFF1E1E22);
            extractor.outline(sx, hotbarY, 18, 18, 0xFF35353C);
        }

        // Render grid items
        int startIndex = scrollOffset * ITEMS_PER_ROW;
        for (int i = 0; i < ITEMS_PER_PAGE; i++) {
            int itemIndex = startIndex + i;
            if (itemIndex >= entries.size()) break;

            DisplayEntry entry = entries.get(itemIndex);
            int col = i % ITEMS_PER_ROW;
            int row = i / ITEMS_PER_ROW;
            int itemX = x + 8 + col * 18;
            int itemY = y + 20 + row * 18;

            extractor.item(entry.stack, itemX, itemY);

            if (entry.storedCount > 0) {
                extractor.itemDecorations(this.font, entry.stack, itemX, itemY, formatCount(entry.storedCount));
            }

            // Bold '+' plus sign badge in top-left corner so it never collides with item counts
            if (entry.isCraftable) {
                extractor.text(this.font, Component.literal("+").withStyle(ChatFormatting.BOLD), itemX + 1, itemY + 0, 0xFFFFAA00, true);
            }
        }

        // Craft Request Modal Dialog
        if (dialogOpen && dialogPattern != null) {
            renderCraftDialog(extractor, mouseX, mouseY);
        }
    }

    private void renderCraftDialog(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        int dw = 176;
        int dh = 160;
        int dx = this.leftPos + (imageWidth - dw) / 2;
        int dy = this.topPos + (imageHeight - dh) / 2;

        // Dark modal overlay backdrop
        extractor.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xAA000000);

        // Dialog frame
        extractor.fill(dx, dy, dx + dw, dy + dh, 0xFF1E1C1A);
        extractor.outline(dx, dy, dw, dh, 0xFFFFB300);
        extractor.outline(dx + 1, dy + 1, dw - 2, dh - 2, 0xFF3D2E14);

        // Header
        extractor.fill(dx + 2, dy + 2, dx + dw - 2, dy + 15, 0xFF3D2410);
        extractor.text(this.font, Component.literal("Заказ автокрафта").withStyle(ChatFormatting.GOLD), dx + 8, dy + 4, 0xFFFFAA00, false);

        // Target item icon & name
        ItemStack output = dialogPattern.output();
        extractor.item(output, dx + 12, dy + 20);
        extractor.text(this.font, output.getHoverName(), dx + 34, dy + 20, 0xFFFFFFFF, false);
        extractor.text(this.font, Component.literal("Заказ: " + orderCount + " шт.").withStyle(ChatFormatting.YELLOW), dx + 34, dy + 30, 0xFFFFCC33, false);

        // Adjustment Buttons Row (-64, -10, -1, +1, +10, +64, Сброс)
        int btnY = dy + 43;
        drawDialogButton(extractor, mouseX, mouseY, dx + 8, btnY, 20, 13, "-64");
        drawDialogButton(extractor, mouseX, mouseY, dx + 30, btnY, 20, 13, "-10");
        drawDialogButton(extractor, mouseX, mouseY, dx + 52, btnY, 18, 13, "-1");
        drawDialogButton(extractor, mouseX, mouseY, dx + 72, btnY, 18, 13, "+1");
        drawDialogButton(extractor, mouseX, mouseY, dx + 92, btnY, 20, 13, "+10");
        drawDialogButton(extractor, mouseX, mouseY, dx + 114, btnY, 20, 13, "+64");
        drawDialogButton(extractor, mouseX, mouseY, dx + 136, btnY, 32, 13, "Сброс");

        // Ingredients / Crafting Tree Box
        extractor.text(this.font, Component.literal("Ингредиенты:").withStyle(ChatFormatting.GRAY), dx + 8, dy + 59, 0xFFAAAAAA, false);
        int listY = dy + 69;
        extractor.fill(dx + 8, listY, dx + dw - 8, listY + 66, 0xFF141312);
        extractor.outline(dx + 8, listY, dw - 16, 66, 0xFF353028);

        List<IngredientRequirement> requirements = calculateIngredients(dialogPattern, orderCount);
        boolean canCraftAll = true;

        for (int i = 0; i < Math.min(4, requirements.size()); i++) {
            IngredientRequirement req = requirements.get(i);
            int rowY = listY + 2 + i * 16;
            extractor.item(req.item, dx + 10, rowY - 1);

            boolean hasEnough = req.countInStorage >= req.countNeeded;
            boolean canSub = req.hasPattern;
            if (!hasEnough && !canSub) {
                canCraftAll = false;
            }

            int color = hasEnough ? 0xFF55FF55 : (canSub ? 0xFF55FFFF : 0xFFFF5555);
            String status = hasEnough ? "✓ Есть" : (canSub ? "⚙ Автокрафт" : "✖ Нехватка");

            String line = req.item.getHoverName().getString();
            if (line.length() > 10) line = line.substring(0, 9) + "…";
            String countInfo = req.countInStorage + "/" + req.countNeeded + " " + status;

            extractor.text(this.font, Component.literal(line), dx + 28, rowY + 3, 0xFFDDDDDD, false);
            extractor.text(this.font, Component.literal(countInfo), dx + 90, rowY + 3, color, false);
        }

        // Action Buttons: Создать / Отмена
        int actionY = dy + 139;
        int createBg = canCraftAll ? 0xFF1B5E20 : 0xFF3A3A3A;
        int createBorder = canCraftAll ? 0xFF4CAF50 : 0xFF555555;
        extractor.fill(dx + 12, actionY, dx + 82, actionY + 16, createBg);
        extractor.outline(dx + 12, actionY, 70, 16, createBorder);
        extractor.text(this.font, Component.literal("Создать"), dx + 26, actionY + 4, canCraftAll ? 0xFFFFFFFF : 0xFF888888, false);

        extractor.fill(dx + 94, actionY, dx + 164, actionY + 16, 0xFF5E1B1B);
        extractor.outline(dx + 94, actionY, 70, 16, 0xFFAF4C4C);
        extractor.text(this.font, Component.literal("Отмена"), dx + 112, actionY + 4, 0xFFFFFFFF, false);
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
        extractor.text(this.font, this.title, 8, 6, 0xFFE0C060, false);
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFFA0A0A0, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);

        if (dialogOpen) return;

        if (this.menu.getCarried().isEmpty()) {
            List<DisplayEntry> entries = getFilteredEntries();
            int startIndex = scrollOffset * ITEMS_PER_ROW;

            for (int i = 0; i < ITEMS_PER_PAGE; i++) {
                int itemIndex = startIndex + i;
                if (itemIndex >= entries.size()) break;

                DisplayEntry entry = entries.get(itemIndex);
                int col = i % ITEMS_PER_ROW;
                int row = i / ITEMS_PER_ROW;
                int itemX = this.leftPos + 8 + col * 18;
                int itemY = this.topPos + 20 + row * 18;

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

        // Scrollbar click
        int sbX = this.leftPos + 174;
        int sbY = this.topPos + 20;
        int sbW = 14;
        int sbH = 144;
        if (button == 0 && mouseX >= sbX && mouseX <= sbX + sbW && mouseY >= sbY && mouseY <= sbY + sbH) {
            this.isScrolling = true;
            updateScrollFromMouse(mouseY);
            return true;
        }

        // Grid slots click
        List<DisplayEntry> entries = getFilteredEntries();
        int startIndex = scrollOffset * ITEMS_PER_ROW;

        for (int i = 0; i < ITEMS_PER_PAGE; i++) {
            int itemIndex = startIndex + i;
            if (itemIndex >= entries.size()) break;

            int col = i % ITEMS_PER_ROW;
            int row = i / ITEMS_PER_ROW;
            int itemX = this.leftPos + 8 + col * 18;
            int itemY = this.topPos + 20 + row * 18;

            if (mouseX >= itemX && mouseX <= itemX + 16 && mouseY >= itemY && mouseY <= itemY + 16) {
                DisplayEntry clicked = entries.get(itemIndex);

                // Open Craft Dialog if:
                // 1. Current tab is CRAFTABLE
                // 2. OR item is craftable and has 0 stored
                // 3. OR Shift is held and item is craftable
                // 4. OR Middle-click (button 2) on craftable item
                // 5. OR Clicked on or near the '+' badge (top-left of slot)
                boolean clickedBadge = (mouseX >= itemX && mouseX <= itemX + 8 && mouseY >= itemY && mouseY <= itemY + 8);
                boolean wantCraft = clicked.isCraftable && (currentTab == TabFilter.CRAFTABLE || clicked.storedCount == 0 || event.hasShiftDown() || button == 2 || clickedBadge);

                if (wantCraft) {
                    this.dialogPattern = clicked.pattern;
                    this.orderCount = 1;
                    this.dialogOpen = true;
                    return true;
                } else if (clicked.storedCount > 0) {
                    int amount = (button == 1) ? 1 : clicked.stack.getMaxStackSize();
                    ClientPacketDistributor.sendToServer(new GridActionPayload(clicked.stack, amount, true));
                    return true;
                }
            }
        }

        // Click in storage area to insert carried item
        if (mouseX >= this.leftPos + 8 && mouseX <= this.leftPos + 170 && mouseY >= this.topPos + 20 && mouseY <= this.topPos + 164) {
            if (!this.menu.getCarried().isEmpty()) {
                ClientPacketDistributor.sendToServer(new GridActionPayload(ItemStack.EMPTY, 0, false));
                return true;
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    private void handleDialogClick(double mouseX, double mouseY) {
        int dw = 176;
        int dh = 160;
        int dx = this.leftPos + (imageWidth - dw) / 2;
        int dy = this.topPos + (imageHeight - dh) / 2;
        int btnY = dy + 43;

        // Button -64
        if (mouseX >= dx + 8 && mouseX <= dx + 28 && mouseY >= btnY && mouseY <= btnY + 13) {
            orderCount = Math.max(1, orderCount - 64);
            return;
        }
        // Button -10
        if (mouseX >= dx + 30 && mouseX <= dx + 50 && mouseY >= btnY && mouseY <= btnY + 13) {
            orderCount = Math.max(1, orderCount - 10);
            return;
        }
        // Button -1
        if (mouseX >= dx + 52 && mouseX <= dx + 70 && mouseY >= btnY && mouseY <= btnY + 13) {
            orderCount = Math.max(1, orderCount - 1);
            return;
        }
        // Button +1
        if (mouseX >= dx + 72 && mouseX <= dx + 90 && mouseY >= btnY && mouseY <= btnY + 13) {
            orderCount = Math.min(1000, orderCount + 1);
            return;
        }
        // Button +10
        if (mouseX >= dx + 92 && mouseX <= dx + 112 && mouseY >= btnY && mouseY <= btnY + 13) {
            orderCount = Math.min(1000, orderCount + 10);
            return;
        }
        // Button +64
        if (mouseX >= dx + 114 && mouseX <= dx + 134 && mouseY >= btnY && mouseY <= btnY + 13) {
            orderCount = Math.min(1000, orderCount + 64);
            return;
        }
        // Button Сброс
        if (mouseX >= dx + 136 && mouseX <= dx + 168 && mouseY >= btnY && mouseY <= btnY + 13) {
            orderCount = 1;
            return;
        }

        // Action: Создать (dx + 12, dy + 139, width 70, height 16)
        if (mouseX >= dx + 12 && mouseX <= dx + 82 && mouseY >= dy + 139 && mouseY <= dy + 155) {
            if (dialogPattern != null && orderCount > 0) {
                ClientPacketDistributor.sendToServer(new RequestCraftPayload(dialogPattern, orderCount));
            }
            dialogOpen = false;
            return;
        }

        // Action: Отмена (dx + 94, dy + 139, width 70, height 16)
        if (mouseX >= dx + 94 && mouseX <= dx + 164 && mouseY >= dy + 139 && mouseY <= dy + 155) {
            dialogOpen = false;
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
        int maxScrollOffset = Math.max(0, totalRows - VISIBLE_ROWS);
        if (maxScrollOffset <= 0) {
            this.scrollOffset = 0;
            return;
        }
        int sbY = this.topPos + 20;
        int sbH = 144;
        int thumbH = Math.max(16, (int) ((float) VISIBLE_ROWS / Math.max(VISIBLE_ROWS, totalRows) * sbH));
        int availableH = sbH - thumbH;
        if (availableH <= 0) return;

        float ratio = (float) (mouseY - sbY - (thumbH / 2.0)) / availableH;
        ratio = Math.max(0.0f, Math.min(1.0f, ratio));
        this.scrollOffset = Math.round(ratio * maxScrollOffset);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        List<DisplayEntry> items = getFilteredEntries();
        int maxRows = Math.max(0, (int) Math.ceil((double) items.size() / ITEMS_PER_ROW) - VISIBLE_ROWS);

        if (scrollY > 0) {
            scrollOffset = Math.max(0, scrollOffset - 1);
        } else if (scrollY < 0) {
            scrollOffset = Math.min(maxRows, scrollOffset + 1);
        }
        return true;
    }
}
