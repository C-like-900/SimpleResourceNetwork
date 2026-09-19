package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.network.payload.GridActionPayload;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Screen for the Storage Grid Terminal with search, item extraction/insertion,
 * sorting, and a massive 8-row 72-item scrollable inventory display.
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

    private EditBox searchBox;
    private int scrollOffset = 0;
    private static final int ITEMS_PER_ROW = 9;
    private static final int VISIBLE_ROWS = 8;
    private static final int ITEMS_PER_PAGE = ITEMS_PER_ROW * VISIBLE_ROWS; // 72 items!

    private SortMode sortMode = SortMode.COUNT;
    private SortDirection sortDirection = SortDirection.DESCENDING;
    private DarkButton modeBtn;
    private DarkButton dirBtn;
    private boolean isScrolling = false;

    public GridScreen(GridMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 198, 266);
        this.inventoryLabelX = 18;
        this.inventoryLabelY = 170;
    }

    @Override
    protected void init() {
        super.init();

        // Search bar: x = leftPos + 68, y = topPos + 4, width = 118, height = 11
        this.searchBox = new EditBox(this.font, this.leftPos + 68, this.topPos + 4, 118, 11, Component.literal("Search"));
        this.searchBox.setMaxLength(30);
        this.searchBox.setBordered(false);
        this.searchBox.setVisible(true);
        this.searchBox.setTextColor(0xFFFFFF);
        this.addRenderableWidget(this.searchBox);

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
        if (this.searchBox != null && this.searchBox.isFocused()) {
            if (event.key() == 256) { // GLFW_KEY_ESCAPE
                this.searchBox.setFocused(false);
                return true;
            }
            if (this.searchBox.keyPressed(event)) {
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
                return true;
            }
        }
        return super.charTyped(event);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        int x = this.leftPos;
        int y = this.topPos;

        // Main industrial frame (198 x 266)
        extractor.fill(x, y, x + this.imageWidth, y + this.imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, this.imageWidth, this.imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, this.imageWidth - 2, this.imageHeight - 2, 0xFF18181A);

        // Search bar background
        extractor.fill(x + 66, y + 3, x + 188, y + 16, 0xFF18181C);
        extractor.outline(x + 66, y + 3, 122, 13, 0xFF5A5A62);

        // Storage grid area background (9 cols x 8 rows = 72 items!)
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

        List<ItemStack> items = getFilteredItems();
        int totalRows = (int) Math.ceil((double) items.size() / ITEMS_PER_ROW);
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
        int pHotbarY = y + 241;
        for (int c = 0; c < 9; c++) {
            int sx = pStartX + c * 18;
            extractor.fill(sx, pHotbarY, sx + 18, pHotbarY + 18, 0xFF1E1E22);
            extractor.outline(sx, pHotbarY, 18, 18, 0xFF383842);
        }

        // Render network items (up to 72 slots = 8 rows x 9 cols)
        // Rendering them in extractBackground guarantees that carried items (held on cursor) are drawn ON TOP!
        List<ItemStack> allItems = getFilteredItems();
        int startIndex = scrollOffset * ITEMS_PER_ROW;

        for (int i = 0; i < ITEMS_PER_PAGE; i++) {
            int itemIndex = startIndex + i;
            if (itemIndex >= allItems.size()) break;

            ItemStack stack = allItems.get(itemIndex);
            int col = i % ITEMS_PER_ROW;
            int row = i / ITEMS_PER_ROW;
            int itemX = this.leftPos + 8 + col * 18;
            int itemY = this.topPos + 20 + row * 18;

            extractor.item(stack, itemX, itemY);
            extractor.itemDecorations(this.font, stack, itemX, itemY, String.valueOf(stack.getCount()));
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        extractor.text(this.font, this.title, 8, 6, 0xFFE0C060, false);
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFFA0A0A0, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);

        // Hover tooltip for network items (only when cursor is not carrying an item)
        if (this.menu.getCarried().isEmpty()) {
            List<ItemStack> allItems = getFilteredItems();
            int startIndex = scrollOffset * ITEMS_PER_ROW;

            for (int i = 0; i < ITEMS_PER_PAGE; i++) {
                int itemIndex = startIndex + i;
                if (itemIndex >= allItems.size()) break;

                ItemStack stack = allItems.get(itemIndex);
                int col = i % ITEMS_PER_ROW;
                int row = i / ITEMS_PER_ROW;
                int itemX = this.leftPos + 8 + col * 18;
                int itemY = this.topPos + 20 + row * 18;

                if (mouseX >= itemX && mouseX <= itemX + 16 && mouseY >= itemY && mouseY <= itemY + 16) {
                    extractor.setTooltipForNextFrame(this.font, stack, mouseX, mouseY);
                    break;
                }
            }
        }
    }

    private List<ItemStack> getFilteredItems() {
        List<ItemStack> items = new ArrayList<>(this.menu.getStoredItems());
        if (searchBox != null && !searchBox.getValue().trim().isEmpty()) {
            String filter = searchBox.getValue().trim().toLowerCase();
            items = items.stream()
                    .filter(stack -> stack.getHoverName().getString().toLowerCase().contains(filter))
                    .collect(Collectors.toList());
        }

        Comparator<ItemStack> comparator = switch (sortMode) {
            case COUNT -> Comparator.comparingInt(ItemStack::getCount);
            case NAME -> Comparator.comparing(stack -> stack.getHoverName().getString(), String.CASE_INSENSITIVE_ORDER);
            case MOD -> Comparator.comparing(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace(), String.CASE_INSENSITIVE_ORDER);
        };

        if (sortDirection == SortDirection.DESCENDING) {
            comparator = comparator.reversed();
        }

        if (sortMode != SortMode.NAME) {
            comparator = comparator.thenComparing(stack -> stack.getHoverName().getString(), String.CASE_INSENSITIVE_ORDER);
        }

        items.sort(comparator);
        return items;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();

        // Check scrollbar click (height 144px)
        int sbX = this.leftPos + 174;
        int sbY = this.topPos + 20;
        int sbW = 14;
        int sbH = 144;
        if (button == 0 && mouseX >= sbX && mouseX <= sbX + sbW && mouseY >= sbY && mouseY <= sbY + sbH) {
            this.isScrolling = true;
            updateScrollFromMouse(mouseY);
            return true;
        }

        // Check click in grid items area (8 rows)
        List<ItemStack> items = getFilteredItems();
        int startIndex = scrollOffset * ITEMS_PER_ROW;

        for (int i = 0; i < ITEMS_PER_PAGE; i++) {
            int itemIndex = startIndex + i;
            if (itemIndex >= items.size()) break;

            int col = i % ITEMS_PER_ROW;
            int row = i / ITEMS_PER_ROW;
            int itemX = this.leftPos + 8 + col * 18;
            int itemY = this.topPos + 20 + row * 18;

            if (mouseX >= itemX && mouseX <= itemX + 16 && mouseY >= itemY && mouseY <= itemY + 16) {
                ItemStack clicked = items.get(itemIndex);
                int amount = (button == 1) ? 1 : clicked.getMaxStackSize();
                net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new GridActionPayload(clicked, amount, true));
                return true;
            }
        }

        // Click in storage area to insert carried item into network (y = 20..164)
        if (mouseX >= this.leftPos + 8 && mouseX <= this.leftPos + 170 && mouseY >= this.topPos + 20 && mouseY <= this.topPos + 164) {
            net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new GridActionPayload(ItemStack.EMPTY, 0, false));
            return true;
        }

        return super.mouseClicked(event, doubleClick);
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
        List<ItemStack> items = getFilteredItems();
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
        List<ItemStack> items = getFilteredItems();
        int maxRows = Math.max(0, (int) Math.ceil((double) items.size() / ITEMS_PER_ROW) - VISIBLE_ROWS);

        if (scrollY > 0) {
            scrollOffset = Math.max(0, scrollOffset - 1);
        } else if (scrollY < 0) {
            scrollOffset = Math.min(maxRows, scrollOffset + 1);
        }
        return true;
    }
}
