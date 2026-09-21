package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.menu.AutocraftTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord;
import io.github.c_like_900.simpleresourcenetwork.network.payload.CancelCraftPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.*;

/**
 * Screen for the Autocraft Terminal (Монитор автокрафта).
 * Architecture:
 * - Window 1 (Left, width 115): Scrollable Orders list (JobGroup).
 * - Window 2 (Right, width 177): Details for selected order, subdivided into 2 scrollable sub-windows:
 *   - Sub-window 2.1 (Left, width 85): Active and queued crafts/operations for selected job.
 *   - Sub-window 2.2 (Right, width 84): Resources taken/consumed from network storage for selected job.
 * - All 3 windows have independent scrolling with mouse wheel and visual scrollbars.
 * - Player inventory centered at the bottom.
 */
public class AutocraftTerminalScreen extends AbstractContainerScreen<AutocraftTerminalMenu> {
    private static final int SCREEN_WIDTH = 310;
    private static final int SCREEN_HEIGHT = 236;

    private int orderScrollOffset = 0;
    private int craftsScrollOffset = 0;
    private int resourcesScrollOffset = 0;
    private int selectedJobId = -1;

    public record ItemKey(ItemStack stack) {
        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            ItemKey itemKey = (ItemKey) o;
            return ItemStack.isSameItemSameComponents(stack, itemKey.stack);
        }

        @Override
        public int hashCode() {
            return ItemStack.hashItemAndComponents(stack);
        }
    }

    public static class JobGroup {
        public final int jobId;
        public final ItemStack rootOutput;
        public final int rootTotal;
        public final int rootRemaining;
        public final BlockPos primaryCrafterPos;
        public final List<ActiveCraftRecord> steps = new ArrayList<>();

        public JobGroup(int jobId, ItemStack rootOutput, int rootTotal, int rootRemaining, BlockPos primaryCrafterPos) {
            this.jobId = jobId;
            this.rootOutput = rootOutput;
            this.rootTotal = rootTotal;
            this.rootRemaining = rootRemaining;
            this.primaryCrafterPos = primaryCrafterPos;
        }
    }

    public static class AggregatedStep {
        public final ItemStack item;
        public int remaining;
        public int total;
        public int status;
        public int progress;
        public int speedDelay;
        public boolean isSubCraft;

        public AggregatedStep(ItemStack item, int remaining, int total, int status, int progress, int speedDelay, boolean isSubCraft) {
            this.item = item;
            this.remaining = remaining;
            this.total = total;
            this.status = status;
            this.progress = progress;
            this.speedDelay = speedDelay;
            this.isSubCraft = isSubCraft;
        }
    }

    public AutocraftTerminalScreen(AutocraftTerminalMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, Component.literal("Монитор автокрафта"), SCREEN_WIDTH, SCREEN_HEIGHT);
    }

    @Override
    protected void init() {
        SlotPositioner.setImageHeight(this, SCREEN_HEIGHT);
        super.init();

        int pStartX = (this.imageWidth - 162) / 2; // 74
        int pStartY = 153;
        int hotbarY = 211;
        this.inventoryLabelX = pStartX;
        this.inventoryLabelY = pStartY - 10;

        SlotPositioner.positionInventorySlots(this.menu, pStartX, pStartY, hotbarY);

        if (this.menu.isUniversal()) {
            io.github.c_like_900.simpleresourcenetwork.client.gui.UniversalTerminalTabs.addTabs(
                    this::addRenderableWidget, this.leftPos, this.topPos,
                    io.github.c_like_900.simpleresourcenetwork.client.gui.UniversalTerminalTabs.MODE_AUTOCRAFT
            );
        }
    }

    private List<JobGroup> groupJobs(List<ActiveCraftRecord> records) {
        Map<Integer, JobGroup> map = new LinkedHashMap<>();
        for (ActiveCraftRecord rec : records) {
            JobGroup group = map.computeIfAbsent(rec.jobId(), id ->
                    new JobGroup(id, rec.rootOutput(), rec.rootTotal(), rec.rootRemaining(), rec.crafterPos())
            );
            group.steps.add(rec);
        }
        return new ArrayList<>(map.values());
    }

    private JobGroup getSelectedGroup(List<JobGroup> groups) {
        if (groups.isEmpty()) {
            selectedJobId = -1;
            return null;
        }
        for (JobGroup g : groups) {
            if (g.jobId == selectedJobId) {
                return g;
            }
        }
        // Auto-select first if previously selected job disappeared
        JobGroup first = groups.get(0);
        selectedJobId = first.jobId;
        craftsScrollOffset = 0;
        resourcesScrollOffset = 0;
        return first;
    }

    private List<AggregatedStep> aggregateSteps(JobGroup group) {
        if (group == null) return Collections.emptyList();
        Map<ItemKey, AggregatedStep> stepMap = new LinkedHashMap<>();
        for (ActiveCraftRecord rec : group.steps) {
            ItemKey key = new ItemKey(rec.currentStepOutput());
            int rem = rec.isSubCraft() ? rec.stepRemaining() : rec.rootRemaining();
            int tot = rec.isSubCraft() ? rec.stepTotal() : rec.rootTotal();
            AggregatedStep agg = stepMap.get(key);
            if (agg == null) {
                stepMap.put(key, new AggregatedStep(
                        rec.currentStepOutput().copy(),
                        rem,
                        tot,
                        rec.status(),
                        rec.progress(),
                        rec.speedDelay(),
                        rec.isSubCraft()
                ));
            } else {
                agg.remaining += rem;
                agg.total += tot;
                if (rec.status() == ActiveCraftRecord.STATUS_ACTIVE) {
                    agg.status = ActiveCraftRecord.STATUS_ACTIVE;
                    agg.progress = rec.progress();
                    agg.speedDelay = rec.speedDelay();
                } else if (agg.status != ActiveCraftRecord.STATUS_ACTIVE && rec.status() == ActiveCraftRecord.STATUS_PROCESSING_MACHINE) {
                    agg.status = ActiveCraftRecord.STATUS_PROCESSING_MACHINE;
                } else if (agg.status == ActiveCraftRecord.STATUS_QUEUED && rec.status() == ActiveCraftRecord.STATUS_WAITING_RESOURCES) {
                    agg.status = ActiveCraftRecord.STATUS_WAITING_RESOURCES;
                }
            }
        }

        List<AggregatedStep> sortedSteps = new ArrayList<>(stepMap.values());
        sortedSteps.sort((a, b) -> {
            boolean aRoot = ItemStack.isSameItemSameComponents(a.item, group.rootOutput);
            boolean bRoot = ItemStack.isSameItemSameComponents(b.item, group.rootOutput);
            if (aRoot && !bRoot) return -1;
            if (!aRoot && bRoot) return 1;
            int pA = a.status == ActiveCraftRecord.STATUS_ACTIVE ? 0 :
                     a.status == ActiveCraftRecord.STATUS_PROCESSING_MACHINE ? 1 :
                     a.status == ActiveCraftRecord.STATUS_WAITING_RESOURCES ? 2 : 3;
            int pB = b.status == ActiveCraftRecord.STATUS_ACTIVE ? 0 :
                     b.status == ActiveCraftRecord.STATUS_PROCESSING_MACHINE ? 1 :
                     b.status == ActiveCraftRecord.STATUS_WAITING_RESOURCES ? 2 : 3;
            return Integer.compare(pA, pB);
        });
        return sortedSteps;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int relX = (int) (mouseX - this.leftPos);
        int relY = (int) (mouseY - this.topPos);

        if (relY >= 19 && relY <= 145) {
            List<JobGroup> groups = groupJobs(this.menu.getActiveJobs());
            JobGroup selected = getSelectedGroup(groups);

            // 1. Left Window: Orders list
            if (relX >= 7 && relX <= 123) {
                int max = Math.max(0, groups.size() - 5);
                if (scrollY > 0) {
                    orderScrollOffset = Math.max(0, orderScrollOffset - 1);
                    return true;
                } else if (scrollY < 0) {
                    orderScrollOffset = Math.min(max, orderScrollOffset + 1);
                    return true;
                }
            }

            // 2. Right Sub-window 1: Crafts
            if (relX >= 126 && relX <= 214 && selected != null) {
                List<AggregatedStep> steps = aggregateSteps(selected);
                int max = Math.max(0, steps.size() - 5);
                if (scrollY > 0) {
                    craftsScrollOffset = Math.max(0, craftsScrollOffset - 1);
                    return true;
                } else if (scrollY < 0) {
                    craftsScrollOffset = Math.min(max, craftsScrollOffset + 1);
                    return true;
                }
            }

            // 3. Right Sub-window 2: Resources
            if (relX >= 215 && relX <= 305 && selected != null) {
                List<CraftResourceRecord> res = this.menu.getResourcesForJob(selected.jobId);
                int max = Math.max(0, res.size() - 5);
                if (scrollY > 0) {
                    resourcesScrollOffset = Math.max(0, resourcesScrollOffset - 1);
                    return true;
                } else if (scrollY < 0) {
                    resourcesScrollOffset = Math.min(max, resourcesScrollOffset + 1);
                    return true;
                }
            }
        }

        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();

        if (event.button() == 0) {
            int x = this.leftPos;
            int y = this.topPos;

            // 1. Top Bar: Cancel All Button
            int cancelAllX = x + 226;
            int cancelAllY = y + 4;
            int cancelAllW = 76;
            int cancelAllH = 12;
            if (mouseX >= cancelAllX && mouseX <= cancelAllX + cancelAllW && mouseY >= cancelAllY && mouseY <= cancelAllY + cancelAllH) {
                ClientPacketDistributor.sendToServer(new CancelCraftPayload(-1, BlockPos.ZERO));
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                return true;
            }

            // 2. Left Window: Order rows selection & Cancel button
            List<JobGroup> groups = groupJobs(this.menu.getActiveJobs());
            int orderListY = y + 33;
            int maxOrderScroll = Math.max(0, groups.size() - 5);
            int startOrderIdx = Math.min(orderScrollOffset, maxOrderScroll);

            for (int i = 0; i < 5; i++) {
                int idx = startOrderIdx + i;
                if (idx >= groups.size()) break;
                JobGroup g = groups.get(idx);
                int rowY = orderListY + i * 22;
                int rowX = x + 9;
                int rowW = 105;
                int rowH = 21;

                if (mouseX >= rowX && mouseX <= rowX + rowW && mouseY >= rowY && mouseY <= rowY + rowH) {
                    // Check if Cancel [✕] button clicked
                    int btnW = 13;
                    int btnH = 15;
                    int btnX = rowX + rowW - btnW - 2;
                    int btnY = rowY + 3;

                    if (mouseX >= btnX && mouseX <= btnX + btnW && mouseY >= btnY && mouseY <= btnY + btnH) {
                        ClientPacketDistributor.sendToServer(new CancelCraftPayload(g.jobId, g.primaryCrafterPos));
                        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        return true;
                    }

                    // Otherwise select this order
                    if (selectedJobId != g.jobId) {
                        selectedJobId = g.jobId;
                        craftsScrollOffset = 0;
                        resourcesScrollOffset = 0;
                        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2F));
                    }
                    return true;
                }
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        int x = this.leftPos;
        int y = this.topPos;

        // Main industrial container panel (310 x 236)
        extractor.fill(x, y, x + this.imageWidth, y + this.imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, this.imageWidth, this.imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, this.imageWidth - 2, this.imageHeight - 2, 0xFF18181A);

        // Header bar
        extractor.fill(x + 5, y + 3, x + this.imageWidth - 5, y + 17, 0xFF202024);
        extractor.outline(x + 5, y + 3, this.imageWidth - 10, 14, 0xFF3E3E44);

        // Top Cancel All Button
        int cancelAllX = x + 226;
        int cancelAllY = y + 4;
        int cancelAllW = 76;
        int cancelAllH = 12;
        boolean cancelAllHover = mouseX >= cancelAllX && mouseX <= cancelAllX + cancelAllW && mouseY >= cancelAllY && mouseY <= cancelAllY + cancelAllH;
        extractor.fill(cancelAllX, cancelAllY, cancelAllX + cancelAllW, cancelAllY + cancelAllH, cancelAllHover ? 0xFF8A1E1E : 0xFF5A1515);
        extractor.outline(cancelAllX, cancelAllY, cancelAllW, cancelAllH, cancelAllHover ? 0xFFFF4444 : 0xFF9E2A2B);
        int caw = this.font.width("Отменить все");
        extractor.text(this.font, Component.literal("Отменить все"), cancelAllX + (cancelAllW - caw) / 2, cancelAllY + 2, 0xFFFFFFFF, false);

        List<JobGroup> groups = groupJobs(this.menu.getActiveJobs());
        JobGroup selected = getSelectedGroup(groups);

        // =========================================================================
        // ОКНО 1 (ЛЕВОЕ: ЗАКАЗЫ)
        // =========================================================================
        int orderBoxX = x + 7;
        int orderBoxY = y + 19;
        int orderBoxW = 115;
        int orderBoxH = 126;
        extractor.fill(orderBoxX, orderBoxY, orderBoxX + orderBoxW, orderBoxY + orderBoxH, 0xFF141417);
        extractor.outline(orderBoxX, orderBoxY, orderBoxW, orderBoxH, 0xFF35353C);

        // Header
        extractor.fill(orderBoxX + 1, orderBoxY + 1, orderBoxX + orderBoxW - 1, orderBoxY + 13, 0xFF1C1C21);
        extractor.text(this.font, Component.literal("Заказы (" + groups.size() + ")").withStyle(ChatFormatting.GOLD), orderBoxX + 5, orderBoxY + 3, 0xFFFFAA00, false);

        int orderListY = orderBoxY + 14;
        if (groups.isEmpty()) {
            int cy = orderBoxY + orderBoxH / 2;
            int cw = this.font.width("Нет заказов");
            extractor.text(this.font, Component.literal("Нет заказов").withStyle(ChatFormatting.GRAY), orderBoxX + (orderBoxW - cw) / 2, cy - 4, 0xFF777777, false);
        } else {
            int maxOrderScroll = Math.max(0, groups.size() - 5);
            int startOrderIdx = Math.min(orderScrollOffset, maxOrderScroll);

            for (int i = 0; i < 5; i++) {
                int idx = startOrderIdx + i;
                if (idx >= groups.size()) break;
                JobGroup g = groups.get(idx);
                int rowY = orderListY + i * 22;
                int rowX = orderBoxX + 2;
                int rowW = orderBoxW - 4 - (maxOrderScroll > 0 ? 5 : 0);
                int rowH = 21;

                boolean isSel = (g.jobId == selectedJobId);
                boolean isRowHover = mouseX >= rowX && mouseX <= rowX + rowW && mouseY >= rowY && mouseY <= rowY + rowH;

                int rowBg = isSel ? 0xFF2A3644 : (isRowHover ? 0xFF222227 : 0xFF1A1A1E);
                int rowBorder = isSel ? 0xFF00E5FF : (isRowHover ? 0xFF555566 : 0xFF2E2E35);

                extractor.fill(rowX, rowY, rowX + rowW, rowY + rowH, rowBg);
                extractor.outline(rowX, rowY, rowW, rowH, rowBorder);

                // Output Item Icon
                extractor.item(g.rootOutput, rowX + 3, rowY + 2);

                // Text: Name & Progress
                int rootDone = Math.max(0, g.rootTotal - g.rootRemaining);
                String progStr = rootDone + "/" + g.rootTotal;
                String hoverName = g.rootOutput.getHoverName().getString();

                int btnW = 12;
                int btnH = 15;
                int btnX = rowX + rowW - btnW - 2;
                int btnY = rowY + 3;

                int textMaxW = (btnX - 2) - (rowX + 22);
                String truncatedName = this.font.plainSubstrByWidth(hoverName, Math.max(10, textMaxW - 4));
                if (!truncatedName.equals(hoverName)) truncatedName += "…";

                extractor.text(this.font, Component.literal(truncatedName), rowX + 22, rowY + 2, 0xFFFFFFFF, false);
                extractor.text(this.font, Component.literal(progStr).withStyle(ChatFormatting.YELLOW), rowX + 22, rowY + 11, 0xFFFFCC33, false);

                // Cancel Button [✕]
                boolean btnHover = mouseX >= btnX && mouseX <= btnX + btnW && mouseY >= btnY && mouseY <= btnY + btnH;
                extractor.fill(btnX, btnY, btnX + btnW, btnY + btnH, btnHover ? 0xFF8A1E1E : 0xFF4A1818);
                extractor.outline(btnX, btnY, btnW, btnH, btnHover ? 0xFFFF4444 : 0xFF7A2020);
                extractor.text(this.font, Component.literal("✕"), btnX + 3, btnY + 3, btnHover ? 0xFFFFFFFF : 0xFFFFAAAA, false);

                if (isRowHover && mouseX >= rowX + 2 && mouseX <= rowX + 20) {
                    extractor.setTooltipForNextFrame(this.font, g.rootOutput, mouseX, mouseY);
                }
            }

            // Scrollbar for Left Window
            if (maxOrderScroll > 0) {
                int sbX = orderBoxX + orderBoxW - 4;
                int sbY = orderListY;
                int sbW = 3;
                int sbH = 110;
                extractor.fill(sbX, sbY, sbX + sbW, sbY + sbH, 0xFF101012);
                int thumbH = Math.max(14, sbH * 5 / groups.size());
                int thumbY = sbY + (int) ((float) startOrderIdx / maxOrderScroll * (sbH - thumbH));
                extractor.fill(sbX, thumbY, sbX + sbW, thumbY + thumbH, 0xFF666675);
            }
        }

        // =========================================================================
        // ОКНО 2 (ПРАВОЕ: ДЕТАЛИ ЗАКАЗА)
        // =========================================================================
        int detailBoxX = x + 126;
        int detailBoxY = y + 19;
        int detailBoxW = 177;
        int detailBoxH = 126;
        extractor.fill(detailBoxX, detailBoxY, detailBoxX + detailBoxW, detailBoxY + detailBoxH, 0xFF141417);
        extractor.outline(detailBoxX, detailBoxY, detailBoxW, detailBoxH, 0xFF35353C);

        // Header for Right Window
        extractor.fill(detailBoxX + 1, detailBoxY + 1, detailBoxX + detailBoxW - 1, detailBoxY + 13, 0xFF1C1C21);
        String rightHeaderTitle = "Детали заказа";
        if (selected != null) {
            String fullTitle = "Детали: " + selected.rootOutput.getHoverName().getString();
            rightHeaderTitle = this.font.plainSubstrByWidth(fullTitle, 165);
            if (!rightHeaderTitle.equals(fullTitle)) rightHeaderTitle += "…";
        }
        extractor.text(this.font, Component.literal(rightHeaderTitle).withStyle(ChatFormatting.GOLD), detailBoxX + 5, detailBoxY + 3, 0xFFFFAA00, false);

        if (selected == null) {
            int cy = detailBoxY + detailBoxH / 2;
            int cw = this.font.width("Выберите заказ слева");
            extractor.text(this.font, Component.literal("Выберите заказ слева").withStyle(ChatFormatting.GRAY), detailBoxX + (detailBoxW - cw) / 2, cy - 4, 0xFF777777, false);
        } else {
            // ---------------------------------------------------------------------
            // ПОД-ОКНО 2.1 (СЛЕВА: КРАФТЫ / ШАГИ)
            // ---------------------------------------------------------------------
            int sub1X = detailBoxX + 2;
            int sub1Y = detailBoxY + 14;
            int sub1W = 86;
            int sub1H = detailBoxH - 16;
            extractor.fill(sub1X, sub1Y, sub1X + sub1W, sub1Y + sub1H, 0xFF111114);
            extractor.outline(sub1X, sub1Y, sub1W, sub1H, 0xFF2A2A30);

            // Sub-header
            extractor.fill(sub1X + 1, sub1Y + 1, sub1X + sub1W - 1, sub1Y + 10, 0xFF18181D);
            extractor.text(this.font, Component.literal("Крафты").withStyle(ChatFormatting.AQUA), sub1X + 4, sub1Y + 2, 0xFF88CCEE, false);

            List<AggregatedStep> steps = aggregateSteps(selected);
            int sub1ListY = sub1Y + 11;
            int maxCraftsScroll = Math.max(0, steps.size() - 5);
            int startCraftIdx = Math.min(craftsScrollOffset, maxCraftsScroll);

            for (int i = 0; i < 5; i++) {
                int idx = startCraftIdx + i;
                if (idx >= steps.size()) break;
                AggregatedStep step = steps.get(idx);
                int rY = sub1ListY + i * 19;
                int rX = sub1X + 2;
                int rW = sub1W - 4 - (maxCraftsScroll > 0 ? 4 : 0);
                int rH = 18;

                boolean hover = mouseX >= rX && mouseX <= rX + rW && mouseY >= rY && mouseY <= rY + rH;
                int bg = hover ? 0xFF222228 : (i % 2 == 0 ? 0xFF17171C : 0xFF141418);
                extractor.fill(rX, rY, rX + rW, rY + rH, bg);

                extractor.item(step.item, rX + 1, rY + 1);

                // Step remaining / total
                int stepDone = Math.max(0, step.total - step.remaining);
                String cntStr = stepDone + "/" + step.total;
                extractor.text(this.font, Component.literal(cntStr).withStyle(ChatFormatting.YELLOW), rX + 19, rY + 1, 0xFFFFCC33, false);

                // Step status text
                Component stComp;
                int stColor;
                if (step.status == ActiveCraftRecord.STATUS_ACTIVE) {
                    stComp = Component.literal("Крафт");
                    stColor = 0xFF55FF55;
                } else if (step.status == ActiveCraftRecord.STATUS_PROCESSING_MACHINE) {
                    stComp = Component.literal("Печь");
                    stColor = 0xFF00E5FF;
                } else if (step.status == ActiveCraftRecord.STATUS_WAITING_RESOURCES) {
                    stComp = Component.literal("Ресурсы");
                    stColor = 0xFFFF5555;
                } else if (step.status == ActiveCraftRecord.STATUS_WAITING_MACHINE) {
                    stComp = Component.literal("Сборщик");
                    stColor = 0xFFFF9800;
                } else if (step.status == ActiveCraftRecord.STATUS_WAITING_RETURN) {
                    stComp = Component.literal("Возврат");
                    stColor = 0xFF00E5FF;
                } else {
                    stComp = Component.literal("Очередь");
                    stColor = 0xFF888888;
                }
                extractor.text(this.font, stComp, rX + 19, rY + 9, stColor, false);

                if (hover && mouseX >= rX + 1 && mouseX <= rX + 17) {
                    extractor.setTooltipForNextFrame(this.font, step.item, mouseX, mouseY);
                }
            }

            // Scrollbar for Sub-window 1
            if (maxCraftsScroll > 0) {
                int sbX = sub1X + sub1W - 4;
                int sbY = sub1ListY;
                int sbW = 3;
                int sbH = 95;
                extractor.fill(sbX, sbY, sbX + sbW, sbY + sbH, 0xFF101012);
                int thumbH = Math.max(12, sbH * 5 / steps.size());
                int thumbY = sbY + (int) ((float) startCraftIdx / maxCraftsScroll * (sbH - thumbH));
                extractor.fill(sbX, thumbY, sbX + sbW, thumbY + thumbH, 0xFF666675);
            }

            // Vertical divider
            extractor.fill(detailBoxX + 89, sub1Y, detailBoxX + 90, sub1Y + sub1H, 0xFF35353C);

            // ---------------------------------------------------------------------
            // ПОД-ОКНО 2.2 (СПРАВА: ЗАБРАНО ИЗ СИСТЕМЫ)
            // ---------------------------------------------------------------------
            int sub2X = detailBoxX + 91;
            int sub2Y = detailBoxY + 14;
            int sub2W = 84;
            int sub2H = detailBoxH - 16;
            extractor.fill(sub2X, sub2Y, sub2X + sub2W, sub2Y + sub2H, 0xFF111114);
            extractor.outline(sub2X, sub2Y, sub2W, sub2H, 0xFF2A2A30);

            // Sub-header
            extractor.fill(sub2X + 1, sub2Y + 1, sub2X + sub2W - 1, sub2Y + 10, 0xFF18181D);
            extractor.text(this.font, Component.literal("Из системы").withStyle(ChatFormatting.RED), sub2X + 4, sub2Y + 2, 0xFFFFAA88, false);

            List<CraftResourceRecord> resList = this.menu.getResourcesForJob(selected.jobId);
            int sub2ListY = sub2Y + 11;
            if (resList.isEmpty()) {
                int cy = sub2Y + sub2H / 2;
                int cw = this.font.width("0 ресурсов");
                extractor.text(this.font, Component.literal("0 ресурсов").withStyle(ChatFormatting.DARK_GRAY), sub2X + (sub2W - cw) / 2, cy - 4, 0xFF666666, false);
            } else {
                int maxResScroll = Math.max(0, resList.size() - 5);
                int startResIdx = Math.min(resourcesScrollOffset, maxResScroll);

                for (int i = 0; i < 5; i++) {
                    int idx = startResIdx + i;
                    if (idx >= resList.size()) break;
                    CraftResourceRecord res = resList.get(idx);
                    int rY = sub2ListY + i * 19;
                    int rX = sub2X + 2;
                    int rW = sub2W - 4 - (maxResScroll > 0 ? 4 : 0);
                    int rH = 18;

                    boolean hover = mouseX >= rX && mouseX <= rX + rW && mouseY >= rY && mouseY <= rY + rH;
                    int bg = hover ? 0xFF222228 : (i % 2 == 0 ? 0xFF17171C : 0xFF141418);
                    extractor.fill(rX, rY, rX + rW, rY + rH, bg);

                    extractor.item(res.item(), rX + 1, rY + 1);

                    // Consumed count indicator e.g. "-4"
                    String resStr = "-" + res.count();
                    extractor.text(this.font, Component.literal(resStr).withStyle(ChatFormatting.RED), rX + 20, rY + 5, 0xFFFF7777, false);

                    if (hover && mouseX >= rX + 1 && mouseX <= rX + 17) {
                        extractor.setTooltipForNextFrame(this.font, res.item(), mouseX, mouseY);
                    }
                }

                // Scrollbar for Sub-window 2
                if (maxResScroll > 0) {
                    int sbX = sub2X + sub2W - 4;
                    int sbY = sub2ListY;
                    int sbW = 3;
                    int sbH = 95;
                    extractor.fill(sbX, sbY, sbX + sbW, sbY + sbH, 0xFF101012);
                    int thumbH = Math.max(12, sbH * 5 / resList.size());
                    int thumbY = sbY + (int) ((float) startResIdx / maxResScroll * (sbH - thumbH));
                    extractor.fill(sbX, thumbY, sbX + sbW, thumbY + thumbH, 0xFF666675);
                }
            }
        }

        // =========================================================================
        // ИНВЕНТАРЬ ИГРОКА (ПО ЦЕНТРУ, x = 74)
        // =========================================================================
        int invStartX = x + (this.imageWidth - 162) / 2; // 74
        int pStartY = y + 153;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                int sx = invStartX + c * 18;
                int sy = pStartY + r * 18 - 1;
                extractor.fill(sx, sy, sx + 18, sy + 18, 0xFF1E1E22);
                extractor.outline(sx, sy, 18, 18, 0xFF35353C);
            }
        }

        // Player Hotbar Grid backdrop (1 row x 9 columns)
        int hotbarY = y + 211;
        for (int c = 0; c < 9; c++) {
            int sx = invStartX + c * 18;
            extractor.fill(sx, hotbarY - 1, sx + 18, hotbarY + 17, 0xFF1E1E22);
            extractor.outline(sx, hotbarY - 1, 18, 18, 0xFF35353C);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        extractor.text(this.font, this.title, 8, 6, 0xFFFFAA00, false);
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
