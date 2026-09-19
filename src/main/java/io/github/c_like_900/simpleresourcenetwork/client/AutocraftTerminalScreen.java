package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.menu.AutocraftTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.network.payload.GridActionPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.RequestCraftPayload;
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
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Screen for the Autocrafting Terminal (Терминал автокрафта).
 * Shows both stored resources and craftable items, with craft ordering modal dialog.
 */
public class AutocraftTerminalScreen extends AbstractContainerScreen<AutocraftTerminalMenu> {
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

    public record DisplayEntry(ItemStack stack, boolean isCraftable, PatternData pattern) {}

    private EditBox searchBox;
    private int scrollOffset = 0;
    private static final int ITEMS_PER_ROW = 9;
    private static final int VISIBLE_ROWS = 8;
    private static final int ITEMS_PER_PAGE = ITEMS_PER_ROW * VISIBLE_ROWS;

    private TabFilter currentTab = TabFilter.ALL;
    private DarkButton tabBtn;
    private boolean isScrolling = false;

    // Craft Request Modal Dialog
    private boolean dialogOpen = false;
    private PatternData dialogPattern = null;
    private int orderCount = 1;

    public AutocraftTerminalScreen(AutocraftTerminalMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 198, 266);
        this.inventoryLabelX = 18;
        this.inventoryLabelY = 170;
    }

    @Override
    protected void init() {
        super.init();

        this.searchBox = new EditBox(this.font, this.leftPos + 68, this.topPos + 4, 76, 11, Component.literal("Search"));
        this.searchBox.setMaxLength(30);
        this.searchBox.setBordered(false);
        this.searchBox.setVisible(true);
        this.searchBox.setTextColor(0xFFFFFF);
        this.addRenderableWidget(this.searchBox);

        // Tab filter button at top right
        this.tabBtn = this.addRenderableWidget(DarkButton.builder(Component.literal(currentTab.getLabel()), b -> {
            currentTab = currentTab.next();
            b.setMessage(Component.literal(currentTab.getLabel()));
            scrollOffset = 0;
        }).bounds(this.leftPos + 148, this.topPos + 3, 40, 13).build());
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.dialogOpen) {
            if (event.key() == 256) { // ESC: close dialog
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

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (dialogOpen) return true;

        List<DisplayEntry> items = getFilteredEntries();
        int totalRows = (int) Math.ceil((double) items.size() / ITEMS_PER_ROW);
        int maxOffset = Math.max(0, totalRows - VISIBLE_ROWS);

        if (scrollY > 0 && scrollOffset > 0) {
            scrollOffset--;
            return true;
        } else if (scrollY < 0 && scrollOffset < maxOffset) {
            scrollOffset++;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();

        if (dialogOpen) {
            handleDialogClick(mouseX, mouseY);
            return true;
        }

        // Scrollbar interaction
        int sbX = this.leftPos + 172;
        int sbY = this.topPos + 19;
        int sbW = 12;
        int sbH = VISIBLE_ROWS * 18 + 2;
        if (mouseX >= sbX && mouseX <= sbX + sbW && mouseY >= sbY && mouseY <= sbY + sbH) {
            isScrolling = true;
            updateScrollFromMouse(mouseY);
            return true;
        }

        // Grid slots click handling
        int gridX = this.leftPos + 8;
        int gridY = this.topPos + 20;

        if (mouseX >= gridX && mouseX < gridX + 9 * 18 && mouseY >= gridY && mouseY < gridY + VISIBLE_ROWS * 18) {
            int col = (int) (mouseX - gridX) / 18;
            int row = (int) (mouseY - gridY) / 18;
            int slotIndex = col + row * ITEMS_PER_ROW;
            int itemIndex = scrollOffset * ITEMS_PER_ROW + slotIndex;

            List<DisplayEntry> entries = getFilteredEntries();
            if (itemIndex >= 0 && itemIndex < entries.size()) {
                DisplayEntry entry = entries.get(itemIndex);

                if (entry.isCraftable) {
                    // Open Craft Ordering Modal Dialog
                    this.dialogPattern = entry.pattern;
                    this.orderCount = 1;
                    this.dialogOpen = true;
                    return true;
                } else {
                    // Normal storage extract
                    int amount = (event.button() == 1) ? 1 : 64;
                    ClientPacketDistributor.sendToServer(new GridActionPayload(entry.stack, amount, true));
                    return true;
                }
            } else {
                // Click on empty network space: insert carried item
                if (!this.menu.getCarried().isEmpty()) {
                    ClientPacketDistributor.sendToServer(new GridActionPayload(ItemStack.EMPTY, 0, false));
                    return true;
                }
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    private void handleDialogClick(double mouseX, double mouseY) {
        int dw = 150;
        int dh = 110;
        int dx = this.leftPos + (imageWidth - dw) / 2;
        int dy = this.topPos + (imageHeight - dh) / 2;

        // Button +1 (dx+10, dy+35, 24, 14)
        if (mouseX >= dx + 10 && mouseX <= dx + 34 && mouseY >= dy + 35 && mouseY <= dy + 49) {
            orderCount = Math.min(1000, orderCount + 1);
            return;
        }
        // Button +10 (dx+38, dy+35, 26, 14)
        if (mouseX >= dx + 38 && mouseX <= dx + 64 && mouseY >= dy + 35 && mouseY <= dy + 49) {
            orderCount = Math.min(1000, orderCount + 10);
            return;
        }
        // Button +64 (dx+68, dy+35, 26, 14)
        if (mouseX >= dx + 68 && mouseX <= dx + 94 && mouseY >= dy + 35 && mouseY <= dy + 49) {
            orderCount = Math.min(1000, orderCount + 64);
            return;
        }
        // Button Reset (dx+98, dy+35, 42, 14)
        if (mouseX >= dx + 98 && mouseX <= dx + 140 && mouseY >= dy + 35 && mouseY <= dy + 49) {
            orderCount = 1;
            return;
        }
        // Button Start / Create (dx+10, dy+85, 60, 16)
        if (mouseX >= dx + 10 && mouseX <= dx + 70 && mouseY >= dy + 85 && mouseY <= dy + 101) {
            if (dialogPattern != null && orderCount > 0) {
                ClientPacketDistributor.sendToServer(new RequestCraftPayload(dialogPattern, orderCount));
            }
            dialogOpen = false;
            return;
        }
        // Button Cancel (dx+80, dy+85, 60, 16)
        if (mouseX >= dx + 80 && mouseX <= dx + 140 && mouseY >= dy + 85 && mouseY <= dy + 101) {
            dialogOpen = false;
            return;
        }
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        isScrolling = false;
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
        int sbY = this.topPos + 19;
        int sbH = VISIBLE_ROWS * 18 + 2;
        List<DisplayEntry> items = getFilteredEntries();
        int totalRows = (int) Math.ceil((double) items.size() / ITEMS_PER_ROW);
        int maxOffset = Math.max(0, totalRows - VISIBLE_ROWS);

        if (maxOffset <= 0) {
            scrollOffset = 0;
            return;
        }

        double relativeY = Math.clamp((mouseY - sbY) / sbH, 0.0, 1.0);
        scrollOffset = (int) Math.round(relativeY * maxOffset);
        scrollOffset = Math.clamp(scrollOffset, 0, maxOffset);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        int x = this.leftPos;
        int y = this.topPos;

        // Dark industrial background
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF242220);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF886622);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF161412);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 16, 0xFF382A14);

        // Search bar border
        extractor.fill(x + 66, y + 2, x + 146, y + 16, 0xFF1A1816);
        extractor.outline(x + 66, y + 2, 80, 14, 0xFF664411);

        // 72 items grid background (8 rows x 9 cols)
        for (int r = 0; r < VISIBLE_ROWS; r++) {
            for (int c = 0; c < ITEMS_PER_ROW; c++) {
                int sx = x + 7 + c * 18;
                int sy = y + 19 + r * 18;
                extractor.fill(sx, sy, sx + 18, sy + 18, 0xFF181614);
                extractor.outline(sx, sy, 18, 18, 0xFF383020);
            }
        }

        // Scrollbar
        int sbX = x + 172;
        int sbY = y + 19;
        int sbW = 12;
        int sbH = VISIBLE_ROWS * 18 + 2;
        extractor.fill(sbX, sbY, sbX + sbW, sbY + sbH, 0xFF1A1816);
        extractor.outline(sbX, sbY, sbW, sbH, 0xFF443311);

        List<DisplayEntry> entries = getFilteredEntries();
        int totalRows = (int) Math.ceil((double) entries.size() / ITEMS_PER_ROW);
        int maxScrollOffset = Math.max(0, totalRows - VISIBLE_ROWS);
        int thumbH = Math.max(16, (int) ((float) VISIBLE_ROWS / Math.max(VISIBLE_ROWS, totalRows) * sbH));
        int thumbY = sbY + (maxScrollOffset > 0 ? (int) ((float) scrollOffset / maxScrollOffset * (sbH - thumbH)) : 0);

        if (maxScrollOffset > 0) {
            extractor.fill(sbX + 1, thumbY, sbX + sbW - 1, thumbY + thumbH, 0xFF775522);
            extractor.outline(sbX + 1, thumbY, sbW - 2, thumbH, 0xFFAA8833);
        }

        // Player inventory background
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

        // Render Entries
        int startIndex = scrollOffset * ITEMS_PER_ROW;
        for (int i = 0; i < ITEMS_PER_PAGE; i++) {
            int itemIndex = startIndex + i;
            if (itemIndex >= entries.size()) break;

            DisplayEntry entry = entries.get(itemIndex);
            int col = i % ITEMS_PER_ROW;
            int row = i / ITEMS_PER_ROW;
            int itemX = this.leftPos + 8 + col * 18;
            int itemY = this.topPos + 20 + row * 18;

            if (entry.isCraftable) {
                // Gold glowing outline for craftable items
                extractor.outline(itemX - 1, itemY - 1, 18, 18, 0xFFFFCC00);
            }

            extractor.item(entry.stack, itemX, itemY);
            if (entry.isCraftable) {
                extractor.text(this.font, Component.literal("★"), itemX + 10, itemY + 9, 0xFFFFDD33, false);
            } else {
                extractor.itemDecorations(this.font, entry.stack, itemX, itemY, String.valueOf(entry.stack.getCount()));
            }
        }

        // Render Modal Dialog if open
        if (dialogOpen && dialogPattern != null) {
            renderCraftDialog(extractor, x, y);
        }
    }

    private void renderCraftDialog(GuiGraphicsExtractor extractor, int x, int y) {
        int dw = 150;
        int dh = 110;
        int dx = x + (imageWidth - dw) / 2;
        int dy = y + (imageHeight - dh) / 2;

        // Dialog background & border
        extractor.fill(dx, dy, dx + dw, dy + dh, 0xFF1A1816);
        extractor.outline(dx, dy, dw, dh, 0xFFFFB300);
        extractor.outline(dx + 1, dy + 1, dw - 2, dh - 2, 0xFF332200);

        // Header
        extractor.fill(dx + 2, dy + 2, dx + dw - 2, dy + 16, 0xFF382A14);
        extractor.text(this.font, Component.literal("Заказ автокрафта"), dx + 6, dy + 5, 0xFFFFCC33, false);

        // Target item display
        extractor.item(dialogPattern.output(), dx + 10, dy + 18);
        extractor.text(this.font, Component.literal("Кол-во: " + orderCount), dx + 32, dy + 22, 0xFFFFFFFF, false);

        // Buttons: [+1], [+10], [+64], [Сброс]
        extractor.fill(dx + 10, dy + 35, dx + 34, dy + 49, 0xFF282828);
        extractor.outline(dx + 10, dy + 35, 24, 14, 0xFF555555);
        extractor.text(this.font, Component.literal("+1"), dx + 14, dy + 38, 0xFFFFFFFF, false);

        extractor.fill(dx + 38, dy + 35, dx + 64, dy + 49, 0xFF282828);
        extractor.outline(dx + 38, dy + 35, 26, 14, 0xFF555555);
        extractor.text(this.font, Component.literal("+10"), dx + 41, dy + 38, 0xFFFFFFFF, false);

        extractor.fill(dx + 68, dy + 35, dx + 94, dy + 49, 0xFF282828);
        extractor.outline(dx + 68, dy + 35, 26, 14, 0xFF555555);
        extractor.text(this.font, Component.literal("+64"), dx + 71, dy + 38, 0xFFFFFFFF, false);

        extractor.fill(dx + 98, dy + 35, dx + 140, dy + 49, 0xFF282828);
        extractor.outline(dx + 98, dy + 35, 42, 14, 0xFF555555);
        extractor.text(this.font, Component.literal("Сброс"), dx + 102, dy + 38, 0xFFAAAAAA, false);

        // Status text: check missing resources
        boolean allAvailable = true;
        Map<String, Integer> required = new LinkedHashMap<>();
        for (ItemStack in : dialogPattern.inputs()) {
            if (in != null && !in.isEmpty()) {
                String name = in.getHoverName().getString();
                required.put(name, required.getOrDefault(name, 0) + in.getCount() * orderCount);
            }
        }

        for (Map.Entry<String, Integer> entry : required.entrySet()) {
            int available = 0;
            for (ItemStack st : menu.getStoredItems()) {
                if (st.getHoverName().getString().equals(entry.getKey())) {
                    available += st.getCount();
                }
            }
            if (available < entry.getValue()) {
                allAvailable = false;
                break;
            }
        }

        if (allAvailable) {
            extractor.text(this.font, Component.literal("✓ Все ресурсы есть"), dx + 10, dy + 62, 0xFF55FF55, false);
        } else {
            extractor.text(this.font, Component.literal("✗ Не хватает ресурсов"), dx + 10, dy + 62, 0xFFFF5555, false);
        }

        // Action Buttons: [Создать] and [Отмена]
        extractor.fill(dx + 10, dy + 85, dx + 70, dy + 101, allAvailable ? 0xFF1B4D2B : 0xFF333333);
        extractor.outline(dx + 10, dy + 85, 60, 16, allAvailable ? 0xFF22AA55 : 0xFF555555);
        extractor.text(this.font, Component.literal("Создать"), dx + 18, dy + 89, allAvailable ? 0xFF55FF55 : 0xFF888888, false);

        extractor.fill(dx + 80, dy + 85, dx + 140, dy + 101, 0xFF4D1B1B);
        extractor.outline(dx + 80, dy + 85, 60, 16, 0xFFAA2222);
        extractor.text(this.font, Component.literal("Отмена"), dx + 90, dy + 89, 0xFFFF7777, false);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        extractor.text(this.font, Component.literal("Терминал"), 8, 5, 0xFFFFCC33, false);
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFFA0A0A0, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);

        if (!dialogOpen && this.menu.getCarried().isEmpty()) {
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
                    if (entry.isCraftable) {
                        List<Component> tooltip = new ArrayList<>();
                        tooltip.add(entry.stack.getHoverName().copy().withStyle(net.minecraft.ChatFormatting.GOLD));
                        tooltip.add(Component.literal("§6★ Доступен для автокрафта"));
                        tooltip.add(Component.literal("§eНажмите для заказа партии"));
                        extractor.setTooltipForNextFrame(this.font, tooltip, Optional.empty(), mouseX, mouseY);
                    } else {
                        extractor.setTooltipForNextFrame(this.font, entry.stack, mouseX, mouseY);
                    }
                    break;
                }
            }
        }
    }

    private List<DisplayEntry> getFilteredEntries() {
        List<DisplayEntry> list = new ArrayList<>();

        if (currentTab == TabFilter.ALL || currentTab == TabFilter.STORED) {
            for (ItemStack st : this.menu.getStoredItems()) {
                list.add(new DisplayEntry(st, false, null));
            }
        }

        if (currentTab == TabFilter.ALL || currentTab == TabFilter.CRAFTABLE) {
            for (PatternData p : this.menu.getCraftablePatterns()) {
                list.add(new DisplayEntry(p.output(), true, p));
            }
        }

        if (searchBox != null && !searchBox.getValue().trim().isEmpty()) {
            String filter = searchBox.getValue().trim().toLowerCase();
            list = list.stream()
                    .filter(e -> e.stack.getHoverName().getString().toLowerCase().contains(filter))
                    .collect(Collectors.toList());
        }

        return list;
    }
}
