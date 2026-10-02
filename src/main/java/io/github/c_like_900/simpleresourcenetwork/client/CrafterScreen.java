package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.menu.CrafterMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Screen for the Pattern Provider (Поставщик шаблонов / Автокрафтер).
 * Beautifully symmetrical, industrial design:
 * - Active craft status & progress bar (top)
 * - Tabs for Local (27 slots) vs Referenced Patterns from Crafting Pipes (orange)
 * - 9 Return / input buffer slots (9x1)
 * - Player inventory & hotbar (9x4)
 */
public class CrafterScreen extends AbstractContainerScreen<CrafterMenu> {
    public CrafterScreen(CrafterMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 234);
        this.inventoryLabelX = 7;
        this.inventoryLabelY = 139;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        int x = this.leftPos;
        int y = this.topPos;

        // Main body background - Industrial dark steel
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF18181A);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 14, 0xFF202024);
        extractor.outline(x + 2, y + 2, imageWidth - 4, 12, 0xFF3E3E44);

        // Active Craft Panel (top, width 166, height 22 at x=5, y=16)
        extractor.fill(x + 5, y + 16, x + 171, y + 38, 0xFF1E1E22);
        extractor.outline(x + 5, y + 16, 166, 22, 0xFF3E3E44);

        // Active Craft Slot (box at x=7, y=18)
        int slotBorder = menu.isWaitingForResources() ? 0xFFFF5555
                : (menu.isWaitingForMachine() ? 0xFFFF9800
                : (menu.isWaitingForOutput() ? 0xFF00E5FF
                : (menu.isBusy() ? 0xFF44FF88 : 0xFF35353C)));
        extractor.fill(x + 7, y + 18, x + 25, y + 36, 0xFF141414);
        extractor.outline(x + 7, y + 18, 18, 18, slotBorder);

        // Tabs for Patterns (Local vs Referenced) at y=37..48
        int tabLocalX = x + 7;
        int tabLocalW = 80;
        int tabRefX = x + 89;
        int tabRefW = 80;
        int tabY = y + 37;
        int tabH = 11;

        int activeTab = menu.getCurrentPatternTab();
        int refCount = menu.getReferencedPatterns().size();

        // Local Tab Button
        boolean hoverLocal = mouseX >= tabLocalX && mouseX <= tabLocalX + tabLocalW && mouseY >= tabY && mouseY <= tabY + tabH;
        int localBg = (activeTab == 0) ? 0xFF35353C : (hoverLocal ? 0xFF2A2A30 : 0xFF1E1E22);
        int localBorder = (activeTab == 0) ? 0xFFFFAA00 : 0xFF4A4A52;
        extractor.fill(tabLocalX, tabY, tabLocalX + tabLocalW, tabY + tabH, localBg);
        extractor.outline(tabLocalX, tabY, tabLocalW, tabH, localBorder);
        Component localTitle = Component.literal("Локальные (27)");
        int localTextX = tabLocalX + (tabLocalW - this.font.width(localTitle)) / 2;
        extractor.text(this.font, localTitle, localTextX, tabY + 2, activeTab == 0 ? 0xFFFFAA00 : 0xFF888888, false);

        // Referenced Tab Button (with orange accent)
        boolean hoverRef = mouseX >= tabRefX && mouseX <= tabRefX + tabRefW && mouseY >= tabY && mouseY <= tabY + tabH;
        int refBg = (activeTab == 1) ? 0xFF3D2C1E : (hoverRef ? 0xFF2E241E : 0xFF1E1E22);
        int refBorder = (activeTab == 1) ? 0xFFFF9500 : (refCount > 0 ? 0xFF995511 : 0xFF4A4A52);
        extractor.fill(tabRefX, tabY, tabRefX + tabRefW, tabY + tabH, refBg);
        extractor.outline(tabRefX, tabY, tabRefW, tabH, refBorder);
        Component refTitle = Component.literal("⚡ Внешние (" + refCount + ")");
        int refTextX = tabRefX + (tabRefW - this.font.width(refTitle)) / 2;
        extractor.text(this.font, refTitle, refTextX, tabY + 2, (activeTab == 1 || refCount > 0) ? 0xFFFF9500 : 0xFF888888, false);

        // 27 Pattern Slots backdrop (3 rows x 9 columns at y=50)
        if (activeTab == 0) {
            // Local physical slots
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    int px = x + 7 + col * 18;
                    int py = y + 50 + row * 18;
                    extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
                    extractor.outline(px, py, 18, 18, 0xFF3E3E44);
                }
            }
        } else {
            // Referenced virtual slots (Orange styling)
            List<CrafterBlockEntity.ReferencedPatternRecord> refs = menu.getReferencedPatterns();
            int totalPages = Math.max(1, (int) Math.ceil((double) refs.size() / 27));
            int page = Math.min(menu.getReferencedPage(), totalPages - 1);
            int startIdx = page * 27;

            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    int slotIdx = col + row * 9;
                    int px = x + 7 + col * 18;
                    int py = y + 50 + row * 18;

                    extractor.fill(px, py, px + 18, py + 18, 0xFF221A14);
                    extractor.outline(px, py, 18, 18, 0xFFFF9500);

                    int itemIdx = startIdx + slotIdx;
                    if (itemIdx < refs.size()) {
                        CrafterBlockEntity.ReferencedPatternRecord rec = refs.get(itemIdx);
                        PatternData pData = CraftingPatternItem.getPatternData(rec.patternStack());
                        if (pData.isValid()) {
                            ItemStack out = pData.output();
                            extractor.item(out, px + 1, py + 1);
                            extractor.itemDecorations(this.font, out, px + 1, py + 1);
                        }
                    }
                }
            }
        }

        // 9 Return Buffer Slots backdrop (1 row x 9 columns at y=118)
        for (int col = 0; col < 9; col++) {
            int px = x + 7 + col * 18;
            int py = y + 118;
            extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
            extractor.outline(px, py, 18, 18, 0xFF555560);
        }

        // Player Inventory backdrop (3 rows at y=150)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = x + 7 + col * 18;
                int py = y + 150 + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
                extractor.outline(px, py, 18, 18, 0xFF35353C);
            }
        }

        // Player Hotbar backdrop (y=210)
        for (int col = 0; col < 9; col++) {
            int px = x + 7 + col * 18;
            int py = y + 210;
            extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
            extractor.outline(px, py, 18, 18, 0xFF35353C);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        // Title: "Поставщик шаблонов"
        extractor.text(this.font, this.title, 7, 4, 0xFFFFAA00, false);

        // Active Craft Panel - 2 Clean Lines (x=29)
        ItemStack active = menu.getActiveCraftItem();
        Component titleLine;
        int titleColor;
        if (menu.isBusy()) {
            if (!active.isEmpty()) {
                titleLine = active.getHoverName();
                titleColor = 0xFFFFFFFF;
            } else {
                titleLine = Component.literal("Активный крафт");
                titleColor = 0xFFDDDDDD;
            }
        } else {
            titleLine = Component.literal("Простой");
            titleColor = 0xFF888888;
        }
        extractor.text(this.font, titleLine, 29, 19, titleColor, false);

        // Line 2: Status & Progress Count (y=29)
        Component statusLine;
        int statusColor;
        int done = Math.max(0, menu.getTotalCount() - menu.getRemainingCount());
        if (menu.isWaitingForResources()) {
            statusLine = Component.literal("⚠ Нет ресурсов в сети");
            statusColor = 0xFFFF5555;
        } else if (menu.isWaitingForMachine()) {
            statusLine = Component.literal("⚠ Ожидание сборщика / машины");
            statusColor = 0xFFFF9800;
        } else if (menu.isWaitingForOutput()) {
            statusLine = Component.literal("⏳ Ожидание выхода: " + done + " / " + menu.getTotalCount());
            statusColor = 0xFF00E5FF;
        } else if (menu.isBusy()) {
            statusLine = Component.literal("Крафт: " + done + " / " + menu.getTotalCount());
            statusColor = 0xFF44FF88;
        } else {
            statusLine = Component.literal("Нет активных задач");
            statusColor = 0xFF666666;
        }
        extractor.text(this.font, statusLine, 29, 29, statusColor, false);

        // Section labels
        extractor.text(this.font, Component.literal("Возврат / Ввод:"), 7, 108, 0xFFAAAAAA, false);
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        if (event.button() == 0) {
            int x = this.leftPos;
            int y = this.topPos;

            int tabLocalX = x + 7;
            int tabLocalW = 80;
            int tabRefX = x + 89;
            int tabRefW = 80;
            int tabY = y + 37;
            int tabH = 11;

            // Click Local Tab
            if (mouseX >= tabLocalX && mouseX <= tabLocalX + tabLocalW && mouseY >= tabY && mouseY <= tabY + tabH) {
                if (menu.getCurrentPatternTab() != 0) {
                    menu.setPatternTab(0);
                    playClick();
                }
                return true;
            }

            // Click Referenced Tab
            if (mouseX >= tabRefX && mouseX <= tabRefX + tabRefW && mouseY >= tabY && mouseY <= tabY + tabH) {
                if (menu.getCurrentPatternTab() != 1) {
                    menu.setPatternTab(1);
                    playClick();
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void playClick() {
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.4F, 1.0F);
        }
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        super.extractTooltip(extractor, mouseX, mouseY);

        int x = this.leftPos;
        int y = this.topPos;

        // Hover tooltip over referenced pattern items on Tab 1
        if (menu.getCurrentPatternTab() == 1) {
            List<CrafterBlockEntity.ReferencedPatternRecord> refs = menu.getReferencedPatterns();
            int page = menu.getReferencedPage();
            int startIdx = page * 27;

            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    int px = x + 7 + col * 18;
                    int py = y + 50 + row * 18;

                    if (mouseX >= px && mouseX <= px + 18 && mouseY >= py && mouseY <= py + 18) {
                        int slotIdx = col + row * 9;
                        int itemIdx = startIdx + slotIdx;
                        if (itemIdx < refs.size()) {
                            CrafterBlockEntity.ReferencedPatternRecord rec = refs.get(itemIdx);
                            PatternData pData = CraftingPatternItem.getPatternData(rec.patternStack());
                            if (pData.isValid()) {
                                List<Component> tooltip = new ArrayList<>();
                                tooltip.add(pData.output().getHoverName());
                                tooltip.add(Component.literal("§6⚡ Ссылочный шаблон (Труба крафта)"));
                                BlockPos src = rec.sourcePos();
                                tooltip.add(Component.literal(String.format("§7• Хранилище: §fX: %d, Y: %d, Z: %d", src.getX(), src.getY(), src.getZ())));
                                tooltip.add(Component.literal("§a• Доступен для параллельного автокрафта"));
                                extractor.setTooltipForNextFrame(this.font, tooltip, Optional.empty(), mouseX, mouseY);
                                return;
                            }
                        }
                    }
                }
            }
        }
    }
}
