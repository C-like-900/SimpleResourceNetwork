package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.WirelessTerminalTabs;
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
 * Screen for the Autocraft Terminal (Монитор автокрафта). Viewer-only architecture: - No player inventory (maximizes
 * monitoring space). - Window 1 (Left, width 115): Scrollable Orders list (JobGroup). - Window 2 (Right, width 177):
 * Details for selected order, subdivided into 2 scrollable sub-windows: - Sub-window 2.1 (Left, width 86): Active and
 * queued crafts/operations for selected job. - Sub-window 2.2 (Right, width 84): Resources taken/consumed from network
 * storage for selected job. - All 3 windows have independent scrolling with mouse wheel and visual scrollbars.
 */
public class AutocraftTerminalScreen extends AbstractContainerScreen<AutocraftTerminalMenu> {

    private static final int COLOR_PANEL = 0xFF2A2A2E;
    private static final int COLOR_PANEL_BORDER = 0xFF4A4A52;
    private static final int COLOR_SUBPANEL = 0xFF141417;
    private static final int COLOR_SUBPANEL_BORDER = 0xFF35353C;
    private static final int COLOR_HEADING = 0xFFFFAA00;
    private static final int COLOR_PROGRESS_TEXT = 0xFFFFCC33;
    private static final int COLOR_SCROLL_TRACK = 0xFF101012;
    private static final int COLOR_SCROLL_THUMB = 0xFF666675;
    private static final int COLOR_ROW_HOVER = 0xFF222228;
    private static final int COLOR_ROW_EVEN = 0xFF17171C;
    private static final int COLOR_ROW_ODD = 0xFF141418;

    private static final int ORDER_ROW_HEIGHT = 22;
    private static final int DETAIL_ROW_HEIGHT = 19;

    private static final int SCREEN_WIDTH = 310;
    private static final int SCREEN_HEIGHT = 224;

    private static final int VISIBLE_ORDERS = 8;
    private static final int VISIBLE_STEPS = 9;
    private static final int VISIBLE_RESOURCES = 9;

    private int orderScrollOffset = 0;
    private int craftsScrollOffset = 0;
    private int resourcesScrollOffset = 0;
    private int selectedJobId = -1;

    public record ItemKey(ItemStack stack) {
        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (o == null || getClass() != o.getClass()) {
                return false;
            }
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

        public AggregatedStep(
                ItemStack item,
                int remaining,
                int total,
                int status,
                int progress,
                int speedDelay,
                boolean isSubCraft) {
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
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return super.hasClickedOutside(mouseX, mouseY, left, top)
                && (!menu.isWireless()
                        || !WirelessTerminalTabs.containsColumn(mouseX, mouseY, left + imageWidth, top, imageHeight));
    }

    @Override
    protected void init() {
        ScreenHelper.setImageHeight(this, SCREEN_HEIGHT);
        super.init();
        if (menu.isWireless()) {
            leftPos = WirelessTerminalTabs.centeredLeft(width, imageWidth);
            WirelessTerminalTabs.add(
                    b -> addRenderableWidget(b),
                    menu.containerId,
                    leftPos + imageWidth,
                    topPos,
                    imageHeight,
                    2,
                    menu.getTerminalData());
        }
    }

    private List<JobGroup> groupJobs(List<ActiveCraftRecord> records) {
        Map<Integer, JobGroup> map = new LinkedHashMap<>();
        for (ActiveCraftRecord record : records) {
            JobGroup group =
                    map.computeIfAbsent(
                            record.jobId(),
                            id ->
                                    new JobGroup(
                                            id,
                                            record.rootOutput(),
                                            record.rootTotal(),
                                            record.rootRemaining(),
                                            record.crafterPos()));
            group.steps.add(record);
        }
        return new ArrayList<>(map.values());
    }

    private JobGroup getSelectedGroup(List<JobGroup> groups) {
        if (groups.isEmpty()) {
            selectedJobId = -1;
            return null;
        }
        for (JobGroup group : groups) {
            if (group.jobId == selectedJobId) {
                return group;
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
        if (group == null) {
            return Collections.emptyList();
        }
        // Collapse identical outputs without merging different item components; insertion order breaks sort ties.
        Map<ItemKey, AggregatedStep> stepMap = new LinkedHashMap<>();
        for (ActiveCraftRecord record : group.steps) {
            ItemKey key = new ItemKey(record.currentStepOutput());
            int remaining = record.isSubCraft() ? record.stepRemaining() : record.rootRemaining();
            int total = record.isSubCraft() ? record.stepTotal() : record.rootTotal();
            AggregatedStep aggregatedStep = stepMap.get(key);
            if (aggregatedStep == null) {
                stepMap.put(
                        key,
                        new AggregatedStep(
                                record.currentStepOutput().copy(),
                                remaining,
                                total,
                                record.status(),
                                record.progress(),
                                record.speedDelay(),
                                record.isSubCraft()));
            } else {
                aggregatedStep.remaining += remaining;
                aggregatedStep.total += total;
                if (record.status() == ActiveCraftRecord.STATUS_ACTIVE) {
                    aggregatedStep.status = ActiveCraftRecord.STATUS_ACTIVE;
                    aggregatedStep.progress = record.progress();
                    aggregatedStep.speedDelay = record.speedDelay();
                } else if (aggregatedStep.status != ActiveCraftRecord.STATUS_ACTIVE
                        && record.status() == ActiveCraftRecord.STATUS_PROCESSING_MACHINE) {
                    aggregatedStep.status = ActiveCraftRecord.STATUS_PROCESSING_MACHINE;
                } else if (aggregatedStep.status == ActiveCraftRecord.STATUS_QUEUED
                        && record.status() == ActiveCraftRecord.STATUS_WAITING_RESOURCES) {
                    aggregatedStep.status = ActiveCraftRecord.STATUS_WAITING_RESOURCES;
                }
            }
        }

        List<AggregatedStep> sortedSteps = new ArrayList<>(stepMap.values());
        sortedSteps.sort(
                (first, second) -> {
                    boolean firstIsRoot = ItemStack.isSameItemSameComponents(first.item, group.rootOutput);
                    boolean secondIsRoot = ItemStack.isSameItemSameComponents(second.item, group.rootOutput);
                    if (firstIsRoot && !secondIsRoot) {
                        return -1;
                    }
                    if (!firstIsRoot && secondIsRoot) {
                        return 1;
                    }
                    return Integer.compare(stepStatusPriority(first.status), stepStatusPriority(second.status));
                });
        return sortedSteps;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int relX = (int) (mouseX - this.leftPos);
        int relY = (int) (mouseY - this.topPos);

        if (relY >= 19 && relY <= 220) {
            List<JobGroup> groups = groupJobs(this.menu.getActiveJobs());
            JobGroup selected = getSelectedGroup(groups);

            // 1. Left Window: Orders list
            if (relX >= 7 && relX <= 123) {
                int max = Math.max(0, groups.size() - VISIBLE_ORDERS);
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
                int max = Math.max(0, steps.size() - VISIBLE_STEPS);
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
                List<CraftResourceRecord> resource = this.menu.getResourcesForJob(selected.jobId);
                int max = Math.max(0, resource.size() - VISIBLE_RESOURCES);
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
            int cancelAllWidth = 76;
            int cancelAllHeight = 12;
            if (mouseX >= cancelAllX
                    && mouseX <= cancelAllX + cancelAllWidth
                    && mouseY >= cancelAllY
                    && mouseY <= cancelAllY + cancelAllHeight) {
                ClientPacketDistributor.sendToServer(new CancelCraftPayload(menu.containerId, -1, BlockPos.ZERO));
                Minecraft.getInstance()
                        .getSoundManager()
                        .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                return true;
            }

            // 2. Left Window: Order rows selection & Cancel button
            List<JobGroup> groups = groupJobs(this.menu.getActiveJobs());
            int orderListY = y + 33;
            int maxOrderScroll = Math.max(0, groups.size() - VISIBLE_ORDERS);
            int firstOrderIndex = Math.min(orderScrollOffset, maxOrderScroll);

            for (int i = 0; i < VISIBLE_ORDERS; i++) {
                int index = firstOrderIndex + i;
                if (index >= groups.size()) {
                    break;
                }
                JobGroup group = groups.get(index);
                int rowY = orderListY + i * ORDER_ROW_HEIGHT;
                int rowX = x + 9;
                int rowWidth = 105;
                int rowHeight = 21;

                if (mouseX >= rowX && mouseX <= rowX + rowWidth && mouseY >= rowY && mouseY <= rowY + rowHeight) {
                    // Check if Cancel [✕] button clicked
                    int cancelButtonWidth = 13;
                    int cancelButtonHeight = 15;
                    int cancelButtonX = rowX + rowWidth - cancelButtonWidth - 2;
                    int cancelButtonY = rowY + 3;

                    if (mouseX >= cancelButtonX
                            && mouseX <= cancelButtonX + cancelButtonWidth
                            && mouseY >= cancelButtonY
                            && mouseY <= cancelButtonY + cancelButtonHeight) {
                        ClientPacketDistributor.sendToServer(
                                new CancelCraftPayload(menu.containerId, group.jobId, group.primaryCrafterPos));
                        Minecraft.getInstance()
                                .getSoundManager()
                                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        return true;
                    }

                    // Otherwise select this order
                    if (selectedJobId != group.jobId) {
                        selectedJobId = group.jobId;
                        craftsScrollOffset = 0;
                        resourcesScrollOffset = 0;
                        Minecraft.getInstance()
                                .getSoundManager()
                                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2F));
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

        // Main industrial container panel (310 x 224)
        extractor.fill(x, y, x + this.imageWidth, y + this.imageHeight, COLOR_PANEL);
        extractor.outline(x, y, this.imageWidth, this.imageHeight, COLOR_PANEL_BORDER);
        extractor.outline(x + 1, y + 1, this.imageWidth - 2, this.imageHeight - 2, 0xFF18181A);

        // Header bar
        extractor.fill(x + 5, y + 3, x + 305, y + 17, 0xFF202024);
        extractor.outline(x + 5, y + 3, 300, 14, 0xFF3E3E44);

        // Top Cancel All Button
        int cancelAllX = x + 226;
        int cancelAllY = y + 4;
        int cancelAllWidth = 76;
        int cancelAllHeight = 12;
        boolean cancelAllHover =
                mouseX >= cancelAllX
                        && mouseX <= cancelAllX + cancelAllWidth
                        && mouseY >= cancelAllY
                        && mouseY <= cancelAllY + cancelAllHeight;
        extractor.fill(
                cancelAllX,
                cancelAllY,
                cancelAllX + cancelAllWidth,
                cancelAllY + cancelAllHeight,
                cancelAllHover ? 0xFF8A1E1E : 0xFF5A1515);
        extractor.outline(
                cancelAllX, cancelAllY, cancelAllWidth, cancelAllHeight, cancelAllHover ? 0xFFFF4444 : 0xFF9E2A2B);
        int cancelAllTextWidth = this.font.width("Отменить все");
        extractor.text(
                this.font,
                Component.literal("Отменить все"),
                cancelAllX + (cancelAllWidth - cancelAllTextWidth) / 2,
                cancelAllY + 2,
                0xFFFFFFFF,
                false);

        List<JobGroup> groups = groupJobs(this.menu.getActiveJobs());
        JobGroup selected = getSelectedGroup(groups);

        drawOrders(extractor, mouseX, mouseY, x, y, groups);
        drawJobDetails(extractor, mouseX, mouseY, x, y, selected);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        extractor.text(this.font, this.title, 8, 6, COLOR_HEADING, false);
    }

    private void drawOrders(
            GuiGraphicsExtractor extractor, int mouseX, int mouseY, int x, int y, List<JobGroup> groups) {
        // ОКНО 1 (ЛЕВОЕ: ЗАКАЗЫ) - Высота 198px (y+19 to y+217)
        int orderBoxX = x + 7;
        int orderBoxY = y + 19;
        int orderBoxWidth = 115;
        int orderBoxHeight = 198;
        extractor.fill(orderBoxX, orderBoxY, orderBoxX + orderBoxWidth, orderBoxY + orderBoxHeight, COLOR_SUBPANEL);
        extractor.outline(orderBoxX, orderBoxY, orderBoxWidth, orderBoxHeight, COLOR_SUBPANEL_BORDER);

        // Header
        extractor.fill(orderBoxX + 1, orderBoxY + 1, orderBoxX + orderBoxWidth - 1, orderBoxY + 13, 0xFF1C1C21);
        extractor.text(
                this.font,
                Component.literal("Заказы (" + groups.size() + ")").withStyle(ChatFormatting.GOLD),
                orderBoxX + 5,
                orderBoxY + 3,
                COLOR_HEADING,
                false);

        int orderListY = orderBoxY + 14;
        if (groups.isEmpty()) {
            int centerY = orderBoxY + orderBoxHeight / 2;
            int emptyTextWidth = this.font.width("Нет заказов");
            extractor.text(
                    this.font,
                    Component.literal("Нет заказов").withStyle(ChatFormatting.GRAY),
                    orderBoxX + (orderBoxWidth - emptyTextWidth) / 2,
                    centerY - 4,
                    0xFF777777,
                    false);
        } else {
            int maxOrderScroll = Math.max(0, groups.size() - VISIBLE_ORDERS);
            int firstOrderIndex = Math.min(orderScrollOffset, maxOrderScroll);

            for (int i = 0; i < VISIBLE_ORDERS; i++) {
                int index = firstOrderIndex + i;
                if (index >= groups.size()) {
                    break;
                }
                JobGroup group = groups.get(index);
                int rowY = orderListY + i * ORDER_ROW_HEIGHT;
                int rowX = orderBoxX + 2;
                int rowWidth = orderBoxWidth - 4 - (maxOrderScroll > 0 ? 5 : 0);
                int rowHeight = 21;

                boolean selectedRow = (group.jobId == selectedJobId);
                boolean isRowHover =
                        mouseX >= rowX && mouseX <= rowX + rowWidth && mouseY >= rowY && mouseY <= rowY + rowHeight;

                int rowBackground;
                int rowBorder;
                if (selectedRow) {
                    rowBackground = 0xFF2A3644;
                    rowBorder = 0xFF00E5FF;
                } else {
                    rowBackground = isRowHover ? 0xFF222227 : 0xFF1A1A1E;
                    rowBorder = isRowHover ? 0xFF555566 : 0xFF2E2E35;
                }

                extractor.fill(rowX, rowY, rowX + rowWidth, rowY + rowHeight, rowBackground);
                extractor.outline(rowX, rowY, rowWidth, rowHeight, rowBorder);

                // Output Item Icon
                extractor.item(group.rootOutput, rowX + 3, rowY + 2);

                // Text: Name & Progress
                int rootDone = Math.max(0, group.rootTotal - group.rootRemaining);
                String progressText = rootDone + "/" + group.rootTotal;
                String hoverName = group.rootOutput.getHoverName().getString();

                int cancelButtonWidth = 12;
                int cancelButtonHeight = 15;
                int cancelButtonX = rowX + rowWidth - cancelButtonWidth - 2;
                int cancelButtonY = rowY + 3;

                int maxTextWidth = (cancelButtonX - 2) - (rowX + 22);
                String truncatedName = this.font.plainSubstrByWidth(hoverName, Math.max(10, maxTextWidth - 4));
                if (!truncatedName.equals(hoverName)) {
                    truncatedName += "…";
                }

                extractor.text(this.font, Component.literal(truncatedName), rowX + 22, rowY + 2, 0xFFFFFFFF, false);
                extractor.text(
                        this.font,
                        Component.literal(progressText).withStyle(ChatFormatting.YELLOW),
                        rowX + 22,
                        rowY + 11,
                        COLOR_PROGRESS_TEXT,
                        false);

                // Cancel Button [✕]
                boolean cancelButtonHovered =
                        mouseX >= cancelButtonX
                                && mouseX <= cancelButtonX + cancelButtonWidth
                                && mouseY >= cancelButtonY
                                && mouseY <= cancelButtonY + cancelButtonHeight;
                extractor.fill(
                        cancelButtonX,
                        cancelButtonY,
                        cancelButtonX + cancelButtonWidth,
                        cancelButtonY + cancelButtonHeight,
                        cancelButtonHovered ? 0xFF8A1E1E : 0xFF4A1818);
                extractor.outline(
                        cancelButtonX,
                        cancelButtonY,
                        cancelButtonWidth,
                        cancelButtonHeight,
                        cancelButtonHovered ? 0xFFFF4444 : 0xFF7A2020);
                extractor.text(
                        this.font,
                        Component.literal("✕"),
                        cancelButtonX + 3,
                        cancelButtonY + 3,
                        cancelButtonHovered ? 0xFFFFFFFF : 0xFFFFAAAA,
                        false);

                if (isRowHover && mouseX >= rowX + 2 && mouseX <= rowX + 20) {
                    extractor.setTooltipForNextFrame(this.font, group.rootOutput, mouseX, mouseY);
                }
            }

            // Scrollbar for Left Window
            if (maxOrderScroll > 0) {
                int scrollbarX = orderBoxX + orderBoxWidth - 4;
                int scrollbarY = orderListY;
                int scrollbarWidth = 3;
                int scrollbarHeight = orderBoxHeight - 18;
                extractor.fill(
                        scrollbarX,
                        scrollbarY,
                        scrollbarX + scrollbarWidth,
                        scrollbarY + scrollbarHeight,
                        COLOR_SCROLL_TRACK);
                int thumbHeight = Math.max(14, scrollbarHeight * VISIBLE_ORDERS / groups.size());
                int thumbY =
                        scrollbarY + (int) ((float) firstOrderIndex / maxOrderScroll * (scrollbarHeight - thumbHeight));
                extractor.fill(
                        scrollbarX, thumbY, scrollbarX + scrollbarWidth, thumbY + thumbHeight, COLOR_SCROLL_THUMB);
            }
        }
    }

    private void drawJobDetails(
            GuiGraphicsExtractor extractor, int mouseX, int mouseY, int x, int y, JobGroup selected) {
        // ОКНО 2 (ПРАВОЕ: ДЕТАЛИ ЗАКАЗА) - Высота 198px
        int detailBoxX = x + 126;
        int detailBoxY = y + 19;
        int detailBoxWidth = 177;
        int detailBoxHeight = 198;
        extractor.fill(
                detailBoxX, detailBoxY, detailBoxX + detailBoxWidth, detailBoxY + detailBoxHeight, COLOR_SUBPANEL);
        extractor.outline(detailBoxX, detailBoxY, detailBoxWidth, detailBoxHeight, COLOR_SUBPANEL_BORDER);

        // Header for Right Window
        extractor.fill(detailBoxX + 1, detailBoxY + 1, detailBoxX + detailBoxWidth - 1, detailBoxY + 13, 0xFF1C1C21);
        String rightHeaderTitle = "Детали заказа";
        if (selected != null) {
            String fullTitle = "Детали: " + selected.rootOutput.getHoverName().getString();
            rightHeaderTitle = this.font.plainSubstrByWidth(fullTitle, 165);
            if (!rightHeaderTitle.equals(fullTitle)) {
                rightHeaderTitle += "…";
            }
        }
        extractor.text(
                this.font,
                Component.literal(rightHeaderTitle).withStyle(ChatFormatting.GOLD),
                detailBoxX + 5,
                detailBoxY + 3,
                COLOR_HEADING,
                false);

        if (selected == null) {
            int centerY = detailBoxY + detailBoxHeight / 2;
            int emptyTextWidth = this.font.width("Выберите заказ слева");
            extractor.text(
                    this.font,
                    Component.literal("Выберите заказ слева").withStyle(ChatFormatting.GRAY),
                    detailBoxX + (detailBoxWidth - emptyTextWidth) / 2,
                    centerY - 4,
                    0xFF777777,
                    false);
        } else {
            // ПОД-ОКНО 2.1 (СЛЕВА: КРАФТЫ / ШАГИ)
            int craftsX = detailBoxX + 2;
            int craftsY = detailBoxY + 14;
            int craftsWidth = 86;
            int craftsHeight = detailBoxHeight - 16;
            extractor.fill(craftsX, craftsY, craftsX + craftsWidth, craftsY + craftsHeight, 0xFF111114);
            extractor.outline(craftsX, craftsY, craftsWidth, craftsHeight, 0xFF2A2A30);

            // Sub-header
            extractor.fill(craftsX + 1, craftsY + 1, craftsX + craftsWidth - 1, craftsY + 10, 0xFF18181D);
            extractor.text(
                    this.font,
                    Component.literal("Крафты").withStyle(ChatFormatting.AQUA),
                    craftsX + 4,
                    craftsY + 2,
                    0xFF88CCEE,
                    false);

            List<AggregatedStep> steps = aggregateSteps(selected);
            int craftsListY = craftsY + 11;
            int maxCraftsScroll = Math.max(0, steps.size() - VISIBLE_STEPS);
            int firstCraftIndex = Math.min(craftsScrollOffset, maxCraftsScroll);

            for (int i = 0; i < VISIBLE_STEPS; i++) {
                int index = firstCraftIndex + i;
                if (index >= steps.size()) {
                    break;
                }
                AggregatedStep step = steps.get(index);
                int rowY = craftsListY + i * DETAIL_ROW_HEIGHT;
                int rowX = craftsX + 2;
                int rowWidth = craftsWidth - 4 - (maxCraftsScroll > 0 ? 4 : 0);
                int rowHeight = 18;

                boolean hover =
                        mouseX >= rowX && mouseX <= rowX + rowWidth && mouseY >= rowY && mouseY <= rowY + rowHeight;
                int rowBackground = detailRowBackground(hover, i);
                extractor.fill(rowX, rowY, rowX + rowWidth, rowY + rowHeight, rowBackground);

                extractor.item(step.item, rowX + 1, rowY + 1);

                // Step remaining / total
                int stepDone = Math.max(0, step.total - step.remaining);
                String countText = stepDone + "/" + step.total;
                extractor.text(
                        this.font,
                        Component.literal(countText).withStyle(ChatFormatting.YELLOW),
                        rowX + 19,
                        rowY + 1,
                        COLOR_PROGRESS_TEXT,
                        false);

                // Step status text
                Component statusText;
                int statusColor;
                if (step.status == ActiveCraftRecord.STATUS_ACTIVE) {
                    statusText = Component.literal("Крафт");
                    statusColor = 0xFF55FF55;
                } else if (step.status == ActiveCraftRecord.STATUS_PROCESSING_MACHINE) {
                    statusText = Component.literal("Печь");
                    statusColor = 0xFF00E5FF;
                } else if (step.status == ActiveCraftRecord.STATUS_WAITING_RESOURCES) {
                    statusText = Component.literal("Ресурсы");
                    statusColor = 0xFFFF5555;
                } else if (step.status == ActiveCraftRecord.STATUS_WAITING_MACHINE) {
                    statusText = Component.literal("Сборщик");
                    statusColor = 0xFFFF9800;
                } else if (step.status == ActiveCraftRecord.STATUS_WAITING_RETURN) {
                    statusText = Component.literal("Возврат");
                    statusColor = 0xFF00E5FF;
                } else {
                    statusText = Component.literal("Очередь");
                    statusColor = 0xFF888888;
                }
                extractor.text(this.font, statusText, rowX + 19, rowY + 9, statusColor, false);

                if (hover && mouseX >= rowX + 1 && mouseX <= rowX + 17) {
                    extractor.setTooltipForNextFrame(this.font, step.item, mouseX, mouseY);
                }
            }

            // Scrollbar for Sub-window 1
            if (maxCraftsScroll > 0) {
                int scrollbarX = craftsX + craftsWidth - 4;
                int scrollbarY = craftsListY;
                int scrollbarWidth = 3;
                int scrollbarHeight = craftsHeight - 12;
                extractor.fill(
                        scrollbarX,
                        scrollbarY,
                        scrollbarX + scrollbarWidth,
                        scrollbarY + scrollbarHeight,
                        COLOR_SCROLL_TRACK);
                int thumbHeight = Math.max(12, scrollbarHeight * VISIBLE_STEPS / steps.size());
                int thumbY =
                        scrollbarY
                                + (int) ((float) firstCraftIndex / maxCraftsScroll * (scrollbarHeight - thumbHeight));
                extractor.fill(
                        scrollbarX, thumbY, scrollbarX + scrollbarWidth, thumbY + thumbHeight, COLOR_SCROLL_THUMB);
            }

            // Vertical divider
            extractor.fill(detailBoxX + 89, craftsY, detailBoxX + 90, craftsY + craftsHeight, COLOR_SUBPANEL_BORDER);
            // ПОД-ОКНО 2.2 (СПРАВА: ЗАБРАНО ИЗ СИСТЕМЫ)
            int resourcesX = detailBoxX + 91;
            int resourcesY = detailBoxY + 14;
            int resourcesWidth = 84;
            int resourcesHeight = detailBoxHeight - 16;
            extractor.fill(
                    resourcesX, resourcesY, resourcesX + resourcesWidth, resourcesY + resourcesHeight, 0xFF111114);
            extractor.outline(resourcesX, resourcesY, resourcesWidth, resourcesHeight, 0xFF2A2A30);

            // Sub-header
            extractor.fill(
                    resourcesX + 1, resourcesY + 1, resourcesX + resourcesWidth - 1, resourcesY + 10, 0xFF18181D);
            extractor.text(
                    this.font,
                    Component.literal("Из системы").withStyle(ChatFormatting.RED),
                    resourcesX + 4,
                    resourcesY + 2,
                    0xFFFFAA88,
                    false);

            List<CraftResourceRecord> resources = this.menu.getResourcesForJob(selected.jobId);
            int resourcesListY = resourcesY + 11;
            if (resources.isEmpty()) {
                int centerY = resourcesY + resourcesHeight / 2;
                int emptyTextWidth = this.font.width("0 ресурсов");
                extractor.text(
                        this.font,
                        Component.literal("0 ресурсов").withStyle(ChatFormatting.DARK_GRAY),
                        resourcesX + (resourcesWidth - emptyTextWidth) / 2,
                        centerY - 4,
                        0xFF666666,
                        false);
            } else {
                int maxResScroll = Math.max(0, resources.size() - VISIBLE_RESOURCES);
                int firstResourceIndex = Math.min(resourcesScrollOffset, maxResScroll);

                for (int i = 0; i < VISIBLE_RESOURCES; i++) {
                    int index = firstResourceIndex + i;
                    if (index >= resources.size()) {
                        break;
                    }
                    CraftResourceRecord resource = resources.get(index);
                    int rowY = resourcesListY + i * DETAIL_ROW_HEIGHT;
                    int rowX = resourcesX + 2;
                    int rowWidth = resourcesWidth - 4 - (maxResScroll > 0 ? 4 : 0);
                    int rowHeight = 18;

                    boolean hover =
                            mouseX >= rowX && mouseX <= rowX + rowWidth && mouseY >= rowY && mouseY <= rowY + rowHeight;
                    int rowBackground = detailRowBackground(hover, i);
                    extractor.fill(rowX, rowY, rowX + rowWidth, rowY + rowHeight, rowBackground);

                    extractor.item(resource.item(), rowX + 1, rowY + 1);

                    // Count taken
                    String takenText = "×" + resource.count();
                    extractor.text(
                            this.font,
                            Component.literal(takenText).withStyle(ChatFormatting.WHITE),
                            rowX + 19,
                            rowY + 5,
                            0xFFFFFFFF,
                            false);

                    if (hover && mouseX >= rowX + 1 && mouseX <= rowX + 17) {
                        extractor.setTooltipForNextFrame(this.font, resource.item(), mouseX, mouseY);
                    }
                }

                // Scrollbar for Sub-window 2
                if (maxResScroll > 0) {
                    int scrollbarX = resourcesX + resourcesWidth - 4;
                    int scrollbarY = resourcesListY;
                    int scrollbarWidth = 3;
                    int scrollbarHeight = resourcesHeight - 12;
                    extractor.fill(
                            scrollbarX,
                            scrollbarY,
                            scrollbarX + scrollbarWidth,
                            scrollbarY + scrollbarHeight,
                            COLOR_SCROLL_TRACK);
                    int thumbHeight = Math.max(12, scrollbarHeight * VISIBLE_RESOURCES / resources.size());
                    int thumbY =
                            scrollbarY
                                    + (int)
                                            ((float) firstResourceIndex
                                                    / maxResScroll
                                                    * (scrollbarHeight - thumbHeight));
                    extractor.fill(
                            scrollbarX, thumbY, scrollbarX + scrollbarWidth, thumbY + thumbHeight, COLOR_SCROLL_THUMB);
                }
            }
        }
    }

    private static int detailRowBackground(boolean hovered, int rowIndex) {
        if (hovered) {
            return COLOR_ROW_HOVER;
        }
        return rowIndex % 2 == 0 ? COLOR_ROW_EVEN : COLOR_ROW_ODD;
    }

    private static int stepStatusPriority(int status) {
        return switch (status) {
            case ActiveCraftRecord.STATUS_ACTIVE -> 0;
            case ActiveCraftRecord.STATUS_PROCESSING_MACHINE -> 1;
            case ActiveCraftRecord.STATUS_WAITING_RESOURCES -> 2;
            default -> 3;
        };
    }
}
