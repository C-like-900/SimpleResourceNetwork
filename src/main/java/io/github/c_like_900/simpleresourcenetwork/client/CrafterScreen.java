package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.menu.CrafterMenu;
import io.github.c_like_900.simpleresourcenetwork.client.gui.PatternPresentation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.Slot;

import java.util.List;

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
    protected void renderSlotContents(GuiGraphicsExtractor graphics, ItemStack stack, Slot slot, String itemCount) {
        if (menu.isLocalPatternSlot(slot)) {
            // Only the icon is replaced. Vanilla click/drag/shift-click still operate on the real template.
            super.renderSlotContents(graphics, PatternPresentation.icon(stack), slot, null);
            if (!menu.isLocalPatternSlotOpen(slot)) {
                graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x66000000);
                drawLock(graphics, slot.x + 9, slot.y + 8);
            }
        } else {
            super.renderSlotContents(graphics, stack, slot, itemCount);
        }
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
        Component localTitle = fit(Component.literal("Открыто " + menu.getActivePatternSlots() + "/27"), tabLocalW - 4);
        int localTextX = tabLocalX + (tabLocalW - this.font.width(localTitle)) / 2;
        extractor.text(this.font, localTitle, localTextX, tabY + 2, activeTab == 0 ? 0xFFFFAA00 : 0xFF888888, false);

        // Referenced Tab Button (with orange accent)
        boolean hoverRef = mouseX >= tabRefX && mouseX <= tabRefX + tabRefW && mouseY >= tabY && mouseY <= tabY + tabH;
        int refBg = (activeTab == 1) ? 0xFF3D2C1E : (hoverRef ? 0xFF2E241E : 0xFF1E1E22);
        int refBorder = (activeTab == 1) ? 0xFFFF9500 : (refCount > 0 ? 0xFF995511 : 0xFF4A4A52);
        extractor.fill(tabRefX, tabY, tabRefX + tabRefW, tabY + tabH, refBg);
        extractor.outline(tabRefX, tabY, tabRefW, tabH, refBorder);
        Component refTitle = fit(Component.literal("Внешние: " + refCount),tabRefW-4);
        int refTextX = tabRefX + (tabRefW - this.font.width(refTitle)) / 2;
        extractor.text(this.font, refTitle, refTextX, tabY + 2, (activeTab == 1 || refCount > 0) ? 0xFFFF9500 : 0xFF888888, false);

        // 27 Pattern Slots backdrop (3 rows x 9 columns at y=50)
        if (activeTab == 0) {
            // Local physical slots
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    int px = x + 7 + col * 18;
                    int py = y + 50 + row * 18;
                    boolean open = col + row * 9 < menu.getActivePatternSlots();
                    extractor.fill(px, py, px + 18, py + 18, open ? 0xFF1E1E22 : 0xFF121215);
                    extractor.outline(px, py, 18, 18, open ? 0xFF3E3E44 : 0xFF63513B);
                    if (!open) drawLock(extractor, px + 10, py + 9);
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
                        ItemStack out = PatternPresentation.icon(rec.patternStack());
                        extractor.item(out, px + 1, py + 1);
                        extractor.itemDecorations(this.font, out, px + 1, py + 1);
                    }
                }
            }
        }

        if(activeTab==1 && referencedPages()>1) {
            extractor.text(font,Component.literal("<"),x+113,y+108,menu.getReferencedPage()>0?0xFFFFAA00:0xFF666666,false);
            Component pages=Component.literal((menu.getReferencedPage()+1)+"/"+referencedPages());
            extractor.text(font,fit(pages,32),x+125,y+108,0xFFAAAAAA,false);
            extractor.text(font,Component.literal(">"),x+161,y+108,menu.getReferencedPage()+1<referencedPages()?0xFFFFAA00:0xFF666666,false);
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
        extractor.text(this.font, fit(this.title,162), 7, 4, 0xFFFFAA00, false);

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
        extractor.text(this.font, fit(titleLine,136), 29, 19, titleColor, false);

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
        extractor.text(this.font, fit(statusLine,136), 29, 29, statusColor, false);

        // Section labels
        extractor.text(this.font, Component.literal("Возврат / Ввод:"), 7, 108, 0xFFAAAAAA, false);
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        if(event.button()==0 && menu.getCurrentPatternTab()==1 && referencedPages()>1
                && mouseY>=topPos+105 && mouseY<topPos+118) {
            if(mouseX>=leftPos+110 && mouseX<leftPos+123) { menu.setReferencedPage(menu.getReferencedPage()-1);return true; }
            if(mouseX>=leftPos+157 && mouseX<leftPos+170) { menu.setReferencedPage(menu.getReferencedPage()+1);return true; }
        }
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
        if(mouseY>=topPos+37 && mouseY<topPos+49 && mouseX>=leftPos+7 && mouseX<leftPos+169) {
            patternTooltip(extractor,List.of(Component.literal(mouseX<leftPos+89
                    ?"Локальные шаблоны: открыто " + menu.getActivePatternSlots() + " из 27. Установлено карточек: " + localCount() + "."
                    :"Внешние шаблоны: "+menu.getReferencedPatterns().size()+". Колёсико или стрелки переключают страницы.")),mouseX,mouseY);
            return;
        }
        if(mouseY>=topPos+18 && mouseY<topPos+37 && mouseX>=leftPos+29 && mouseX<leftPos+169) {
            List<Component> lines=new java.util.ArrayList<>();
            if(!menu.getActiveCraftItem().isEmpty()) lines.add(menu.getActiveCraftItem().getHoverName());
            lines.add(Component.literal(menu.isWaitingForResources()?"Нет ресурсов в сети":menu.isWaitingForMachine()?"Ожидание сборщика / машины"
                    :menu.isWaitingForOutput()?"Ожидание выхода":menu.isBusy()?"Крафт выполняется":"Нет активных задач"));
            if(menu.isBusy()) lines.add(Component.literal("Готово: "+Math.max(0,menu.getTotalCount()-menu.getRemainingCount())+" / "+menu.getTotalCount()));
            patternTooltip(extractor,lines,mouseX,mouseY);return;
        }
        if (menu.getCurrentPatternTab() == 0 && menu.isLocalPatternSlot(this.hoveredSlot)) {
            boolean open = menu.isLocalPatternSlotOpen(this.hoveredSlot);
            if (!open || (menu.getCarried().isEmpty() && this.hoveredSlot.hasItem())) {
                List<Component> lines = this.hoveredSlot.hasItem()
                        ? PatternPresentation.tooltip(this.hoveredSlot.getItem()) : new java.util.ArrayList<>();
                if (open) {
                    lines.add(Component.literal("Локальный шаблон · можно переместить").withStyle(net.minecraft.ChatFormatting.DARK_AQUA));
                } else {
                    lines.add(Component.literal("Слот закрыт").withStyle(net.minecraft.ChatFormatting.GOLD));
                    lines.add(Component.literal("Откройте ветку «Локальные шаблоны» в контроллере.").withStyle(net.minecraft.ChatFormatting.GRAY));
                    lines.add(Component.literal("Карточку можно забрать. Рецепт недоступен до открытия слота.").withStyle(net.minecraft.ChatFormatting.GRAY));
                }
                patternTooltip(extractor, lines, mouseX, mouseY);
                return;
            }
        }
        super.extractTooltip(extractor, mouseX, mouseY);
        if (!menu.getCarried().isEmpty() || menu.getCurrentPatternTab() != 1) return;
        List<CrafterBlockEntity.ReferencedPatternRecord> refs = menu.getReferencedPatterns();
        int page = Math.min(menu.getReferencedPage(), Math.max(0, (refs.size() - 1) / CrafterMenu.LOCAL_PATTERN_SLOTS));
        for (int i = 0; i < CrafterMenu.LOCAL_PATTERN_SLOTS; i++) {
            int px = this.leftPos + 8 + (i % 9) * 18;
            int py = this.topPos + 51 + (i / 9) * 18;
            if (mouseX < px || mouseX >= px + 16 || mouseY < py || mouseY >= py + 16) continue;
            int index = page * CrafterMenu.LOCAL_PATTERN_SLOTS + i;
            if (index >= refs.size()) return;
            CrafterBlockEntity.ReferencedPatternRecord record = refs.get(index);
            List<Component> lines = PatternPresentation.tooltip(record.patternStack());
            lines.add(Component.literal("Внешний шаблон · только просмотр").withStyle(net.minecraft.ChatFormatting.GOLD));
            BlockPos source = record.sourcePos();
            lines.add(Component.literal("Хранилище: " + source.getX() + ", " + source.getY() + ", " + source.getZ())
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
            patternTooltip(extractor, lines, mouseX, mouseY);
            return;
        }
    }

    private void patternTooltip(GuiGraphicsExtractor extractor, List<Component> lines, int mouseX, int mouseY) {
        var wrapped = lines.stream().flatMap(line -> font.split(line, Math.max(80, Math.min(280, width - 24))).stream()).toList();
        extractor.setTooltipForNextFrame(font, wrapped, mouseX, mouseY);
    }

    private void drawLock(GuiGraphicsExtractor extractor, int x, int y) {
        extractor.outline(x + 1, y, 4, 5, 0xFFE0B56D);
        extractor.fill(x, y + 3, x + 6, y + 8, 0xFFB58A48);
        extractor.fill(x + 2, y + 5, x + 3, y + 7, 0xFF332514);
    }

    private int localCount() {return (int)menu.slots.stream().limit(CrafterMenu.LOCAL_PATTERN_SLOTS).filter(Slot::hasItem).count();}
    private int referencedPages() {return Math.max(1,(menu.getReferencedPatterns().size()+26)/27);}
    private Component fit(Component text,int width) {
        return font.width(text)<=width?text:Component.literal(font.plainSubstrByWidth(text.getString(),Math.max(0,width-font.width("…")))+"…");
    }
    @Override public boolean mouseScrolled(double x,double y,double sx,double sy) {
        if(menu.getCurrentPatternTab()==1 && x>=leftPos+7 && x<leftPos+169 && y>=topPos+50 && y<topPos+104) {
            menu.setReferencedPage(menu.getReferencedPage()+(sy<0?1:-1));return true;
        }
        return super.mouseScrolled(x,y,sx,sy);
    }
}
