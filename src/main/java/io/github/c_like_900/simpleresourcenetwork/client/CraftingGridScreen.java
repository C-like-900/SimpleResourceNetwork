package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.menu.CraftingGridMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Screen for the Crafting Terminal combining network inventory and a 3x3 crafting matrix.
 */
public class CraftingGridScreen extends AbstractContainerScreen<CraftingGridMenu> {
    private EditBox searchBox;
    private int scrollOffset = 0;
    private static final int ITEMS_PER_ROW = 9;
    private static final int VISIBLE_ROWS = 2;
    private static final int ITEMS_PER_PAGE = ITEMS_PER_ROW * VISIBLE_ROWS;

    public CraftingGridScreen(CraftingGridMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 200, 216);
        this.inventoryLabelY = 118;
    }

    @Override
    protected void init() {
        super.init();
        this.searchBox = new EditBox(this.font, this.leftPos + 90, this.topPos + 6, 98, 10, Component.literal("Search"));
        this.searchBox.setMaxLength(30);
        this.searchBox.setBordered(false);
        this.searchBox.setVisible(true);
        this.searchBox.setTextColor(0xFFFFFF);
        this.addRenderableWidget(this.searchBox);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        int x = this.leftPos;
        int y = this.topPos;

        // Dark industrial background panel
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2B2B2B);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF554422);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF181818);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 16, 0xFF3D3525);

        // Search bar box
        extractor.fill(x + 88, y + 4, x + 192, y + 16, 0xFF1E1E1E);
        extractor.outline(x + 88, y + 4, 104, 12, 0xFF555555);

        // Storage grid mini-area (9 cols x 2 rows at y+18)
        extractor.fill(x + 19, y + 18, x + 181, y + 56, 0xFF1E1E1E);
        extractor.outline(x + 19, y + 18, 162, 38, 0xFF444444);

        // 3x3 Crafting matrix backdrop (x+19, y+61)
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                int px = x + 19 + c * 18;
                int py = y + 61 + r * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E1E);
                extractor.outline(px, py, 18, 18, 0xFF775533);
            }
        }

        // Crafting Arrow
        extractor.text(this.font, Component.literal("->"), x + 82, y + 84, 0xFFFFAA00, false);

        // Crafting Result Slot backdrop (x+101, y+79)
        extractor.fill(x + 101, y + 79, x + 119, y + 97, 0xFF1E1E1E);
        extractor.outline(x + 101, y + 79, 18, 18, 0xFFDD9922);

        // Player Inventory backdrop (x+19, y+127)
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                int px = x + 19 + c * 18;
                int py = y + 127 + r * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E1E);
                extractor.outline(px, py, 18, 18, 0xFF444444);
            }
        }

        // Hotbar backdrop (x+19, y+185)
        for (int c = 0; c < 9; c++) {
            int px = x + 19 + c * 18;
            int py = y + 185;
            extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E1E);
            extractor.outline(px, py, 18, 18, 0xFF555555);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);

        // Render network stored items in mini storage area
        List<ItemStack> allItems = getFilteredItems();
        int startIndex = scrollOffset * ITEMS_PER_ROW;

        for (int i = 0; i < ITEMS_PER_PAGE; i++) {
            int itemIndex = startIndex + i;
            if (itemIndex >= allItems.size()) break;

            ItemStack stack = allItems.get(itemIndex);
            int col = i % ITEMS_PER_ROW;
            int row = i / ITEMS_PER_ROW;
            int itemX = this.leftPos + 20 + col * 18;
            int itemY = this.topPos + 19 + row * 18;

            extractor.item(stack, itemX, itemY);
            extractor.itemDecorations(this.font, stack, itemX, itemY, String.valueOf(stack.getCount()));

            if (mouseX >= itemX && mouseX <= itemX + 16 && mouseY >= itemY && mouseY <= itemY + 16) {
                extractor.setTooltipForNextFrame(this.font, stack, mouseX, mouseY);
            }
        }
    }

    private List<ItemStack> getFilteredItems() {
        List<ItemStack> items = this.menu.getStoredItems();
        if (searchBox == null || searchBox.getValue().trim().isEmpty()) {
            return items;
        }
        String filter = searchBox.getValue().trim().toLowerCase();
        return items.stream()
                .filter(stack -> stack.getHoverName().getString().toLowerCase().contains(filter))
                .collect(Collectors.toList());
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        extractor.text(this.font, this.title, 8, 5, 0xFFE0C060, false);
        extractor.text(this.font, this.playerInventoryTitle, 20, this.inventoryLabelY, 0xFF888888, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();

        int x = this.leftPos;
        int y = this.topPos;

        // Click in mini storage area to extract item
        List<ItemStack> items = getFilteredItems();
        int startIndex = scrollOffset * ITEMS_PER_ROW;

        for (int i = 0; i < ITEMS_PER_PAGE; i++) {
            int itemIndex = startIndex + i;
            if (itemIndex >= items.size()) break;

            int col = i % ITEMS_PER_ROW;
            int row = i / ITEMS_PER_ROW;
            int itemX = x + 20 + col * 18;
            int itemY = y + 19 + row * 18;

            if (mouseX >= itemX && mouseX <= itemX + 16 && mouseY >= itemY && mouseY <= itemY + 16) {
                ItemStack clicked = items.get(itemIndex);
                int amount = (button == 1) ? 1 : clicked.getMaxStackSize();
                net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                        new io.github.c_like_900.simpleresourcenetwork.network.payload.GridActionPayload(clicked, amount, true)
                );
                return true;
            }
        }

        // Click in empty mini storage area to insert carried item
        if (mouseX >= x + 19 && mouseX <= x + 181 && mouseY >= y + 18 && mouseY <= y + 56) {
            net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                    new io.github.c_like_900.simpleresourcenetwork.network.payload.GridActionPayload(ItemStack.EMPTY, 0, false)
            );
            return true;
        }

        return super.mouseClicked(event, doubleClick);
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
