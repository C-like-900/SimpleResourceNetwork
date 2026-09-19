package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.network.payload.GridActionPayload;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Screen for the Storage Grid Terminal with search and item extraction/insertion.
 */
public class GridScreen extends AbstractContainerScreen<GridMenu> {
    private EditBox searchBox;
    private int scrollOffset = 0;
    private static final int ITEMS_PER_ROW = 9;
    private static final int VISIBLE_ROWS = 4;
    private static final int ITEMS_PER_PAGE = ITEMS_PER_ROW * VISIBLE_ROWS;

    public GridScreen(GridMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 204);
        this.inventoryLabelY = 108;
    }

    @Override
    protected void init() {
        super.init();
        this.searchBox = new EditBox(this.font, this.leftPos + 80, this.topPos + 5, 88, 12, Component.literal("Search"));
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

        // Main industrial frame
        extractor.fill(x, y, x + this.imageWidth, y + this.imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, this.imageWidth, this.imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, this.imageWidth - 2, this.imageHeight - 2, 0xFF18181A);

        // Search bar background
        extractor.fill(x + 78, y + 4, x + 170, y + 17, 0xFF18181C);
        extractor.outline(x + 78, y + 4, 92, 13, 0xFF5A5A62);

        // Storage grid area background (9x4 slots)
        extractor.fill(x + 7, y + 19, x + 169, y + 93, 0xFF1E1E22);
        extractor.outline(x + 7, y + 19, 162, 74, 0xFF3E3E44);
        for (int r = 0; r < VISIBLE_ROWS; r++) {
            for (int c = 0; c < ITEMS_PER_ROW; c++) {
                int sx = x + 7 + c * 18;
                int sy = y + 19 + r * 18;
                extractor.outline(sx, sy, 18, 18, 0xFF2C2C34);
            }
        }

        // Player inventory background area (3 rows + 1 hotbar row)
        extractor.fill(x + 7, y + 118, x + 169, y + 198, 0xFF1E1E22);
        extractor.outline(x + 7, y + 118, 162, 80, 0xFF3E3E44);
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                int sx = x + 7 + c * 18;
                int sy = y + 119 + r * 18;
                extractor.outline(sx, sy, 18, 18, 0xFF2C2C34);
            }
        }
        for (int c = 0; c < 9; c++) {
            int sx = x + 7 + c * 18;
            int sy = y + 177;
            extractor.outline(sx, sy, 18, 18, 0xFF2C2C34);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        extractor.text(this.font, this.title, 8, 6, 0xE0E0E0, false);
        extractor.text(this.font, this.playerInventoryTitle, 8, this.inventoryLabelY, 0xA0A0A0, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);

        // Render network items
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

            // Hover tooltip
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
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();

        // Check click in grid items area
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

        // Click in storage area to insert carried item into network
        if (mouseX >= this.leftPos + 8 && mouseX <= this.leftPos + 168 && mouseY >= this.topPos + 20 && mouseY <= this.topPos + 92) {
            net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new GridActionPayload(ItemStack.EMPTY, 0, false));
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
