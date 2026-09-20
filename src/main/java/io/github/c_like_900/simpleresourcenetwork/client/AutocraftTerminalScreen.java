package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.menu.AutocraftTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord;
import io.github.c_like_900.simpleresourcenetwork.network.payload.CancelCraftPayload;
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
 * Unified vertical scroll view:
 * - Each order is presented as a distinct Card/Block with its header and dedicated [Отмена] button.
 * - Subcraft items inside each block are aggregated so duplicate items combine into single progress rows.
 * - Top control bar provides total order count and [Отменить все] button.
 * - Dynamic adaptive height scaling to smoothly fit any window resolution.
 */
public class AutocraftTerminalScreen extends AbstractContainerScreen<AutocraftTerminalMenu> {
    private int visibleRows = 6;
    private static final int ROW_HEIGHT = 18;
    private int scrollOffset = 0;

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

    public enum RowType {
        HEADER,
        STEP,
        SPACER
    }

    public static class DisplayRow {
        public final RowType type;
        public final JobGroup group;
        public final AggregatedStep step;

        public DisplayRow(RowType type, JobGroup group, AggregatedStep step) {
            this.type = type;
            this.group = group;
            this.step = step;
        }

        public static DisplayRow header(JobGroup group) {
            return new DisplayRow(RowType.HEADER, group, null);
        }

        public static DisplayRow step(JobGroup group, AggregatedStep step) {
            return new DisplayRow(RowType.STEP, group, step);
        }

        public static DisplayRow spacer() {
            return new DisplayRow(RowType.SPACER, null, null);
        }
    }

    public static int calculateDesiredHeight(int windowHeight) {
        int availableH = windowHeight - 24;
        int calcRows = (availableH - 150) / 18;
        int rows = Math.max(4, Math.min(16, calcRows));
        return 150 + rows * 18;
    }

    public AutocraftTerminalScreen(AutocraftTerminalMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, Component.literal("Монитор автокрафта"), 176, calculateDesiredHeight(
                Minecraft.getInstance() != null && Minecraft.getInstance().getWindow() != null
                        ? Minecraft.getInstance().getWindow().getGuiScaledHeight() : 256
        ));
        this.visibleRows = Math.max(4, Math.min(16, (this.imageHeight - 150) / 18));
    }

    @Override
    protected void init() {
        this.visibleRows = Math.max(4, Math.min(16, (this.height - 24 - 150) / 18));
        int targetImageHeight = 150 + this.visibleRows * 18;
        SlotPositioner.setImageHeight(this, targetImageHeight);

        super.init();

        int pStartX = 8;
        int pStartY = 67 + this.visibleRows * 18;
        int hotbarY = pStartY + 58;
        this.inventoryLabelX = pStartX;
        this.inventoryLabelY = pStartY - 11;

        SlotPositioner.positionInventorySlots(this.menu, pStartX, pStartY, hotbarY);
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

    private List<DisplayRow> buildDisplayRows(List<JobGroup> groups) {
        List<DisplayRow> rows = new ArrayList<>();
        for (int gIdx = 0; gIdx < groups.size(); gIdx++) {
            JobGroup g = groups.get(gIdx);
            rows.add(DisplayRow.header(g));

            // Aggregate steps for this job so duplicates combine
            Map<ItemKey, AggregatedStep> stepMap = new LinkedHashMap<>();
            for (ActiveCraftRecord rec : g.steps) {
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
                boolean aRoot = ItemStack.isSameItemSameComponents(a.item, g.rootOutput);
                boolean bRoot = ItemStack.isSameItemSameComponents(b.item, g.rootOutput);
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

            for (AggregatedStep s : sortedSteps) {
                rows.add(DisplayRow.step(g, s));
            }

            if (gIdx < groups.size() - 1) {
                rows.add(DisplayRow.spacer());
            }
        }
        return rows;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        List<JobGroup> groups = groupJobs(this.menu.getActiveJobs());
        List<DisplayRow> rows = buildDisplayRows(groups);
        int maxScroll = Math.max(0, rows.size() - this.visibleRows);

        if (scrollY > 0) {
            scrollOffset = Math.max(0, scrollOffset - 1);
            return true;
        } else if (scrollY < 0) {
            scrollOffset = Math.min(maxScroll, scrollOffset + 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();

        if (event.button() == 0) {
            List<JobGroup> groups = groupJobs(this.menu.getActiveJobs());
            if (!groups.isEmpty()) {
                int listX = this.leftPos + 7;
                int listY = this.topPos + 19;
                int listW = 162;

                // 1. Top Bar: Cancel All Button
                int cancelAllW = 76;
                int cancelAllH = 13;
                int cancelAllX = listX + listW - cancelAllW - 3;
                int cancelAllY = listY + 2;
                if (mouseX >= cancelAllX && mouseX <= cancelAllX + cancelAllW && mouseY >= cancelAllY && mouseY <= cancelAllY + cancelAllH) {
                    ClientPacketDistributor.sendToServer(new CancelCraftPayload(-1, BlockPos.ZERO));
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    return true;
                }

                // 2. Cancel buttons in order block headers
                List<DisplayRow> rows = buildDisplayRows(groups);
                int maxScroll = Math.max(0, rows.size() - this.visibleRows);
                int startIndex = Math.min(scrollOffset, maxScroll);
                int tableY = listY + 18;

                for (int i = 0; i < this.visibleRows; i++) {
                    int idx = startIndex + i;
                    if (idx >= rows.size()) break;
                    DisplayRow r = rows.get(idx);
                    if (r.type == RowType.HEADER && r.group != null) {
                        int rowY = tableY + i * ROW_HEIGHT;
                        int rowW = listW - (maxScroll > 0 ? 8 : 4);
                        int btnW = 42;
                        int btnH = 14;
                        int btnX = listX + 2 + rowW - btnW - 2;
                        int btnY = rowY + 2;
                        if (mouseX >= btnX && mouseX <= btnX + btnW && mouseY >= btnY && mouseY <= btnY + btnH) {
                            ClientPacketDistributor.sendToServer(new CancelCraftPayload(r.group.jobId, r.group.primaryCrafterPos));
                            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                            return true;
                        }
                    }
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

        // Main industrial container panel (176 x dynamic height)
        extractor.fill(x, y, x + this.imageWidth, y + this.imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, this.imageWidth, this.imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, this.imageWidth - 2, this.imageHeight - 2, 0xFF18181A);

        // Header bar
        extractor.fill(x + 5, y + 4, x + this.imageWidth - 5, y + 17, 0xFF202024);
        extractor.outline(x + 5, y + 4, this.imageWidth - 10, 13, 0xFF3E3E44);

        List<JobGroup> groups = groupJobs(this.menu.getActiveJobs());
        String countText = "Заказов: " + groups.size();
        int countWidth = this.font.width(countText);
        extractor.text(this.font, Component.literal(countText).withStyle(ChatFormatting.YELLOW), x + this.imageWidth - 9 - countWidth, y + 6, 0xFFFFCC33, false);

        // Active Monitor Area (from x+7 to x+169, width 162)
        int listX = x + 7;
        int listY = y + 19;
        int listW = 162;
        int listH = 34 + this.visibleRows * ROW_HEIGHT;
        extractor.fill(listX, listY, listX + listW, listY + listH, 0xFF141416);
        extractor.outline(listX, listY, listW, listH, 0xFF35353C);

        if (groups.isEmpty()) {
            String empty1 = "Нет активных заказов";
            String empty2 = "Закажите в терминале (+)";
            int w1 = this.font.width(empty1);
            int w2 = this.font.width(empty2);
            int centerY = listY + listH / 2;
            extractor.text(this.font, Component.literal("⚙").withStyle(ChatFormatting.GOLD), listX + (listW - this.font.width("⚙")) / 2, centerY - 20, 0xFFFFAA00, false);
            extractor.text(this.font, Component.literal(empty1).withStyle(ChatFormatting.GRAY), listX + Math.max(2, (listW - w1) / 2), centerY - 2, 0xFFAAAAAA, false);
            extractor.text(this.font, Component.literal(empty2).withStyle(ChatFormatting.DARK_GRAY), listX + Math.max(2, (listW - w2) / 2), centerY + 14, 0xFF777777, false);
        } else {
            // Top control bar inside monitor: Order counter & Cancel All button
            extractor.fill(listX + 2, listY + 1, listX + listW - 2, listY + 17, 0xFF1D1D21);
            extractor.text(this.font, Component.literal("Заказы").withStyle(ChatFormatting.GOLD), listX + 5, listY + 5, 0xFFFFAA00, false);

            int cancelAllW = 76;
            int cancelAllH = 13;
            int cancelAllX = listX + listW - cancelAllW - 3;
            int cancelAllY = listY + 2;
            boolean cancelAllHover = mouseX >= cancelAllX && mouseX <= cancelAllX + cancelAllW && mouseY >= cancelAllY && mouseY <= cancelAllY + cancelAllH;
            extractor.fill(cancelAllX, cancelAllY, cancelAllX + cancelAllW, cancelAllY + cancelAllH, cancelAllHover ? 0xFF8A1E1E : 0xFF5A1515);
            extractor.outline(cancelAllX, cancelAllY, cancelAllW, cancelAllH, cancelAllHover ? 0xFFFF4444 : 0xFF9E2A2B);
            int caw = this.font.width("Отменить все");
            extractor.text(this.font, Component.literal("Отменить все"), cancelAllX + (cancelAllW - caw) / 2, cancelAllY + 3, 0xFFFFFFFF, false);

            // Divider before rows
            extractor.fill(listX + 2, listY + 17, listX + listW - 2, listY + 18, 0xFF28282F);

            // Unified Scrollable Rows (Headers + Steps + Spacers)
            List<DisplayRow> rows = buildDisplayRows(groups);
            int maxScroll = Math.max(0, rows.size() - this.visibleRows);
            int startIndex = Math.min(scrollOffset, maxScroll);
            int tableY = listY + 18;

            for (int i = 0; i < this.visibleRows; i++) {
                int idx = startIndex + i;
                if (idx >= rows.size()) break;

                DisplayRow r = rows.get(idx);
                int rowY = tableY + i * ROW_HEIGHT;
                int rowW = listW - (maxScroll > 0 ? 8 : 4);

                if (r.type == RowType.HEADER && r.group != null) {
                    // Order Block Header
                    extractor.fill(listX + 2, rowY, listX + 2 + rowW, rowY + ROW_HEIGHT, 0xFF202026);
                    extractor.outline(listX + 2, rowY, rowW, ROW_HEIGHT, 0xFF3E3E48);

                    extractor.item(r.group.rootOutput, listX + 4, rowY + 1);

                    int btnW = 42;
                    int btnH = 14;
                    int btnX = listX + 2 + rowW - btnW - 2;
                    int btnY = rowY + 2;
                    boolean btnHover = mouseX >= btnX && mouseX <= btnX + btnW && mouseY >= btnY && mouseY <= btnY + btnH;
                    extractor.fill(btnX, btnY, btnX + btnW, btnY + btnH, btnHover ? 0xFF8A1E1E : 0xFF5A1515);
                    extractor.outline(btnX, btnY, btnW, btnH, btnHover ? 0xFFFF4444 : 0xFF9E2A2B);
                    int tw = this.font.width("Отмена");
                    extractor.text(this.font, Component.literal("Отмена"), btnX + (btnW - tw) / 2, btnY + 3, 0xFFFFFFFF, false);

                    int rootCompleted = Math.max(0, r.group.rootTotal - r.group.rootRemaining);
                    String countSuffix = " (" + rootCompleted + "/" + r.group.rootTotal + ")";
                    int maxTitleWidth = (btnX - 4) - (listX + 23);
                    String itemHoverName = r.group.rootOutput.getHoverName().getString();
                    String rootTitle = itemHoverName + countSuffix;
                    if (this.font.width(rootTitle) > maxTitleWidth) {
                        int suffixW = this.font.width(countSuffix);
                        int availForName = maxTitleWidth - suffixW;
                        if (availForName > 12) {
                            rootTitle = this.font.plainSubstrByWidth(itemHoverName, availForName - 6) + "…" + countSuffix;
                        } else {
                            rootTitle = this.font.plainSubstrByWidth(rootTitle, maxTitleWidth - 6) + "…";
                        }
                    }
                    extractor.text(this.font, Component.literal(rootTitle).withStyle(ChatFormatting.WHITE), listX + 23, rowY + 5, 0xFFFFFFFF, false);

                    if (mouseX >= listX + 4 && mouseX <= listX + 22 && mouseY >= rowY + 1 && mouseY <= rowY + 17) {
                        extractor.setTooltipForNextFrame(this.font, r.group.rootOutput, mouseX, mouseY);
                    }
                } else if (r.type == RowType.STEP && r.step != null) {
                    // Subcraft Step Row
                    boolean rowHover = mouseX >= listX + 2 && mouseX <= listX + 2 + rowW && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;
                    int bg = rowHover ? 0xFF242228 : ((i % 2 == 0) ? 0xFF17171B : 0xFF131316);
                    extractor.fill(listX + 2, rowY, listX + 2 + rowW, rowY + ROW_HEIGHT, bg);

                    // Tree branch indicator
                    extractor.fill(listX + 5, rowY + 8, listX + 9, rowY + 9, 0xFF4A4A56);

                    // Item Icon
                    extractor.item(r.step.item, listX + 11, rowY + 1);

                    // Right-aligned Status / Progress
                    int rightEdge = listX + 2 + rowW - 3;
                    int status = r.step.status;
                    int statusLeft;
                    if (status == ActiveCraftRecord.STATUS_ACTIVE) {
                        int barW = 38;
                        int barH = 6;
                        int barX = rightEdge - barW;
                        int barY = rowY + 6;
                        statusLeft = barX;
                        extractor.fill(barX, barY, barX + barW, barY + barH, 0xFF0D0D10);
                        extractor.outline(barX, barY, barW, barH, 0xFF3E3E44);

                        float pct = r.step.speedDelay > 0 ? Math.min(1.0f, (float) r.step.progress / r.step.speedDelay) : 0f;
                        int fillW = (int) (pct * (barW - 2));
                        if (fillW > 0) {
                            int col = r.step.isSubCraft ? 0xFF00BCD4 : 0xFFFF9800;
                            extractor.fill(barX + 1, barY + 1, barX + 1 + fillW, barY + barH - 1, col);
                        }
                    } else {
                        Component statusComp;
                        int textColor;
                        if (status == ActiveCraftRecord.STATUS_WAITING_RESOURCES) {
                            statusComp = Component.literal("⚠ Ресурсы").withStyle(ChatFormatting.RED);
                            textColor = 0xFFFF5555;
                        } else if (status == ActiveCraftRecord.STATUS_WAITING_MACHINE) {
                            statusComp = Component.literal("⚙ Сборщик").withStyle(ChatFormatting.GOLD);
                            textColor = 0xFFFF9800;
                        } else if (status == ActiveCraftRecord.STATUS_WAITING_RETURN) {
                            statusComp = Component.literal("↩ Возврат").withStyle(ChatFormatting.BLUE);
                            textColor = 0xFF00E5FF;
                        } else if (status == ActiveCraftRecord.STATUS_PROCESSING_MACHINE) {
                            statusComp = Component.literal("♨ В печи").withStyle(ChatFormatting.AQUA);
                            textColor = 0xFF00E5FF;
                        } else {
                            statusComp = Component.literal("⏳ Очередь").withStyle(ChatFormatting.GRAY);
                            textColor = 0xFF888888;
                        }
                        int compW = this.font.width(statusComp);
                        statusLeft = rightEdge - compW;
                        extractor.text(this.font, statusComp, statusLeft, rowY + 5, textColor, false);
                    }

                    // Count: completed / total
                    int completed = Math.max(0, r.step.total - r.step.remaining);
                    String countStr = completed + "/" + r.step.total;
                    int countW = this.font.width(countStr);
                    int countX = statusLeft - 4 - countW;
                    extractor.text(this.font, Component.literal(countStr).withStyle(ChatFormatting.YELLOW), countX, rowY + 5, 0xFFFFCC33, false);

                    // Name
                    int maxNameW = (countX - 3) - (listX + 29);
                    String itemName = r.step.item.getHoverName().getString();
                    if (maxNameW > 10) {
                        if (this.font.width(itemName) > maxNameW) {
                            itemName = this.font.plainSubstrByWidth(itemName, maxNameW - 6) + "…";
                        }
                        extractor.text(this.font, Component.literal(itemName), listX + 29, rowY + 5, 0xFFDDDDDD, false);
                    }

                    if (rowHover && mouseX >= listX + 9 && mouseX <= listX + 28) {
                        extractor.setTooltipForNextFrame(this.font, r.step.item, mouseX, mouseY);
                    }
                } else if (r.type == RowType.SPACER) {
                    // Spacer between distinct order blocks
                    extractor.fill(listX + 2, rowY, listX + 2 + rowW, rowY + ROW_HEIGHT, 0xFF141416);
                    extractor.fill(listX + 8, rowY + 8, listX + listW - 8, rowY + 9, 0xFF2A2A34);
                }
            }

            // Scrollbar Track & Thumb
            if (maxScroll > 0) {
                int sbX = listX + listW - 5;
                int sbY = tableY;
                int sbW = 3;
                int sbH = this.visibleRows * ROW_HEIGHT;
                extractor.fill(sbX, sbY, sbX + sbW, sbY + sbH, 0xFF101012);
                int thumbH = Math.max(12, sbH * this.visibleRows / rows.size());
                int thumbY = sbY + (int) ((float) startIndex / maxScroll * (sbH - thumbH));
                extractor.fill(sbX, thumbY, sbX + sbW, thumbY + thumbH, 0xFF666675);
            }
        }

        // Player Inventory Grid backdrop (3 rows x 9 columns from x=7)
        int startX = x + 7;
        int pStartY = y + 67 + this.visibleRows * 18;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                int sx = startX + c * 18;
                int sy = pStartY + r * 18 - 1;
                extractor.fill(sx, sy, sx + 18, sy + 18, 0xFF1E1E22);
                extractor.outline(sx, sy, 18, 18, 0xFF35353C);
            }
        }

        // Player Hotbar Grid backdrop (1 row x 9 columns)
        int hotbarY = pStartY + 58;
        for (int c = 0; c < 9; c++) {
            int sx = startX + c * 18;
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
