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
 * Modeled after Refined Storage / AE2:
 * - Groups sub-tasks into their parent Craft Job (1 order = 1 job with all subcrafts).
 * - Displays active order count truthfully.
 * - Tabs for switching between multiple orders or viewing "All" (Все).
 * - Clean item breakdown table showing each subcraft with progress and status.
 * - Single Cancel button per job, plus Cancel All.
 */
public class AutocraftTerminalScreen extends AbstractContainerScreen<AutocraftTerminalMenu> {
    private int visibleRows = 6;
    private static final int ROW_HEIGHT = 18;

    private int selectedJobIndex = 0;
    private int scrollOffset = 0;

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

    public static int calculateDesiredHeight(int windowHeight) {
        int availableH = windowHeight - 24;
        int calcRows = (availableH - 150) / 18;
        int rows = Math.max(4, Math.min(16, calcRows));
        return 150 + rows * 18;
    }

    public AutocraftTerminalScreen(AutocraftTerminalMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, Component.literal("Монитор автокрафта"), 254, calculateDesiredHeight(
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

        int pStartX = 46;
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

        // Sort steps: active first, then processing in furnace, then waiting for resources, then queued
        for (JobGroup g : map.values()) {
            g.steps.sort((a, b) -> {
                int pA = a.status() == ActiveCraftRecord.STATUS_ACTIVE ? 0 :
                         a.status() == ActiveCraftRecord.STATUS_PROCESSING_MACHINE ? 1 :
                         a.status() == ActiveCraftRecord.STATUS_WAITING_RESOURCES ? 2 : 3;
                int pB = b.status() == ActiveCraftRecord.STATUS_ACTIVE ? 0 :
                         b.status() == ActiveCraftRecord.STATUS_PROCESSING_MACHINE ? 1 :
                         b.status() == ActiveCraftRecord.STATUS_WAITING_RESOURCES ? 2 : 3;
                return Integer.compare(pA, pB);
            });
        }
        return new ArrayList<>(map.values());
    }

    private List<ActiveCraftRecord> getCurrentSteps(List<JobGroup> groups) {
        if (groups.isEmpty()) return Collections.emptyList();
        if (selectedJobIndex == -1) {
            List<ActiveCraftRecord> all = new ArrayList<>();
            for (JobGroup g : groups) {
                all.addAll(g.steps);
            }
            return all;
        }
        int idx = Math.max(0, Math.min(selectedJobIndex, groups.size() - 1));
        return groups.get(idx).steps;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        List<JobGroup> groups = groupJobs(this.menu.getActiveJobs());
        List<ActiveCraftRecord> steps = getCurrentSteps(groups);
        int maxScroll = Math.max(0, steps.size() - this.visibleRows);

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
                int listX = this.leftPos + 8;
                int listY = this.topPos + 19;
                int listW = 238;

                // 1. Single Job Cancel Button
                if (groups.size() == 1) {
                    int cancelX = listX + listW - 60;
                    int cancelY = listY + 3;
                    int cancelW = 54;
                    int cancelH = 13;
                    if (mouseX >= cancelX && mouseX <= cancelX + cancelW && mouseY >= cancelY && mouseY <= cancelY + cancelH) {
                        JobGroup g = groups.get(0);
                        ClientPacketDistributor.sendToServer(new CancelCraftPayload(g.jobId, g.primaryCrafterPos));
                        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        return true;
                    }
                } else {
                    // Multiple jobs: Tabs and Cancel Buttons
                    // Tab "Все"
                    if (mouseX >= listX + 3 && mouseX <= listX + 31 && mouseY >= listY + 3 && mouseY <= listY + 16) {
                        selectedJobIndex = -1;
                        scrollOffset = 0;
                        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        return true;
                    }

                    // Individual order tabs
                    for (int k = 0; k < groups.size(); k++) {
                        int tabX = listX + 34 + k * 24;
                        if (tabX + 22 < listX + listW - 88) {
                            if (mouseX >= tabX && mouseX <= tabX + 22 && mouseY >= listY + 3 && mouseY <= listY + 16) {
                                selectedJobIndex = k;
                                scrollOffset = 0;
                                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                                return true;
                            }
                        }
                    }

                    // Cancel Selected Button
                    int cancelX = listX + listW - 86;
                    int cancelY = listY + 3;
                    int cancelW = 48;
                    int cancelH = 13;
                    if (mouseX >= cancelX && mouseX <= cancelX + cancelW && mouseY >= cancelY && mouseY <= cancelY + cancelH) {
                        if (selectedJobIndex >= 0 && selectedJobIndex < groups.size()) {
                            JobGroup g = groups.get(selectedJobIndex);
                            ClientPacketDistributor.sendToServer(new CancelCraftPayload(g.jobId, g.primaryCrafterPos));
                        } else {
                            ClientPacketDistributor.sendToServer(new CancelCraftPayload(-1, BlockPos.ZERO));
                        }
                        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        return true;
                    }

                    // Cancel All Button
                    int cancelAllX = listX + listW - 36;
                    int cancelAllY = listY + 3;
                    int cancelAllW = 32;
                    int cancelAllH = 13;
                    if (mouseX >= cancelAllX && mouseX <= cancelAllX + cancelAllW && mouseY >= cancelAllY && mouseY <= cancelAllY + cancelAllH) {
                        ClientPacketDistributor.sendToServer(new CancelCraftPayload(-1, BlockPos.ZERO));
                        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        return true;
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

        // Main industrial container panel (254 x 256)
        extractor.fill(x, y, x + this.imageWidth, y + this.imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, this.imageWidth, this.imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, this.imageWidth - 2, this.imageHeight - 2, 0xFF18181A);

        // Header bar
        extractor.fill(x + 5, y + 4, x + this.imageWidth - 5, y + 17, 0xFF202024);
        extractor.outline(x + 5, y + 4, this.imageWidth - 10, 13, 0xFF3E3E44);

        List<JobGroup> groups = groupJobs(this.menu.getActiveJobs());
        String countText = "Заказов: " + groups.size();
        int countWidth = this.font.width(countText);
        extractor.text(this.font, Component.literal(countText).withStyle(ChatFormatting.YELLOW), x + this.imageWidth - 14 - countWidth, y + 6, 0xFFFFCC33, false);

        // Active Monitor Area (x = 8..246, y = 19..162, height = 143)
        int listX = x + 8;
        int listY = y + 19;
        int listW = 238;
        int listH = 35 + this.visibleRows * 18;
        extractor.fill(listX, listY, listX + listW, listY + listH, 0xFF141416);
        extractor.outline(listX, listY, listW, listH, 0xFF35353C);

        if (groups.isEmpty()) {
            String empty1 = "Нет активных заказов";
            String empty2 = "Закажите крафт в терминале (+)";
            int w1 = this.font.width(empty1);
            int w2 = this.font.width(empty2);
            int centerY = listY + listH / 2;
            extractor.text(this.font, Component.literal("⚙").withStyle(ChatFormatting.GOLD), listX + listW / 2 - 4, centerY - 20, 0xFFFFAA00, false);
            extractor.text(this.font, Component.literal(empty1).withStyle(ChatFormatting.GRAY), listX + Math.max(4, (listW - w1) / 2), centerY - 2, 0xFFAAAAAA, false);
            extractor.text(this.font, Component.literal(empty2).withStyle(ChatFormatting.DARK_GRAY), listX + Math.max(4, (listW - w2) / 2), centerY + 14, 0xFF777777, false);
        } else {
            // Top of monitor area: Order Title / Tabs / Cancel
            if (groups.size() == 1) {
                JobGroup g = groups.get(0);
                extractor.item(g.rootOutput, listX + 4, listY + 1);

                String rootName = g.rootOutput.getHoverName().getString() + " x" + g.rootTotal;
                if (this.font.width(rootName) > 135) {
                    rootName = this.font.plainSubstrByWidth(rootName, 128) + "…";
                }
                extractor.text(this.font, Component.literal(rootName).withStyle(ChatFormatting.WHITE), listX + 24, listY + 5, 0xFFFFFFFF, false);

                // Cancel button (Cancels the whole order)
                int cancelX = listX + listW - 60;
                int cancelY = listY + 3;
                int cancelW = 54;
                int cancelH = 13;
                boolean cancelHover = mouseX >= cancelX && mouseX <= cancelX + cancelW && mouseY >= cancelY && mouseY <= cancelY + cancelH;
                extractor.fill(cancelX, cancelY, cancelX + cancelW, cancelY + cancelH, cancelHover ? 0xFF8A1E1E : 0xFF5A1515);
                extractor.outline(cancelX, cancelY, cancelW, cancelH, cancelHover ? 0xFFFF4444 : 0xFF9E2A2B);
                int btnTextW = this.font.width("Отмена");
                extractor.text(this.font, Component.literal("Отмена"), cancelX + (cancelW - btnTextW) / 2, cancelY + 3, 0xFFFFFFFF, false);
            } else {
                // Multiple orders: Tab selector
                boolean allSel = selectedJobIndex == -1;
                int allW = 28;
                extractor.fill(listX + 3, listY + 3, listX + 3 + allW, listY + 16, allSel ? 0xFF353026 : 0xFF1C1C20);
                extractor.outline(listX + 3, listY + 3, allW, 13, allSel ? 0xFFFFB300 : 0xFF44444A);
                int allTextW = this.font.width("Все");
                extractor.text(this.font, Component.literal("Все"), listX + 3 + (allW - allTextW) / 2, listY + 6, allSel ? 0xFFFFAA00 : 0xFF888888, false);

                for (int k = 0; k < groups.size(); k++) {
                    int tabX = listX + 34 + k * 24;
                    if (tabX + 22 < listX + listW - 88) {
                        boolean sel = selectedJobIndex == k;
                        extractor.fill(tabX, listY + 3, tabX + 22, listY + 16, sel ? 0xFF353026 : 0xFF1C1C20);
                        extractor.outline(tabX, listY + 3, 22, 13, sel ? 0xFFFFB300 : 0xFF44444A);
                        extractor.item(groups.get(k).rootOutput, tabX + 3, listY + 1);
                    }
                }

                // Cancel Selected & Cancel All
                int cancelX = listX + listW - 86;
                int cancelW = 48;
                boolean cancelHover = mouseX >= cancelX && mouseX <= cancelX + cancelW && mouseY >= listY + 3 && mouseY <= listY + 16;
                extractor.fill(cancelX, listY + 3, cancelX + cancelW, listY + 16, cancelHover ? 0xFF8A1E1E : 0xFF5A1515);
                extractor.outline(cancelX, listY + 3, cancelW, 13, cancelHover ? 0xFFFF4444 : 0xFF9E2A2B);
                int cw = this.font.width("Отмена");
                extractor.text(this.font, Component.literal("Отмена"), cancelX + (cancelW - cw) / 2, listY + 6, 0xFFFFFFFF, false);

                int cancelAllX = listX + listW - 36;
                int cancelAllW = 32;
                boolean cancelAllHover = mouseX >= cancelAllX && mouseX <= cancelAllX + cancelAllW && mouseY >= listY + 3 && mouseY <= listY + 16;
                extractor.fill(cancelAllX, listY + 3, cancelAllX + cancelAllW, listY + 16, cancelAllHover ? 0xFF8A1E1E : 0xFF5A1515);
                extractor.outline(cancelAllX, listY + 3, cancelAllW, 13, cancelAllHover ? 0xFFFF4444 : 0xFF9E2A2B);
                int caw = this.font.width("Все");
                extractor.text(this.font, Component.literal("Все"), cancelAllX + (cancelAllW - caw) / 2, listY + 6, 0xFFFFFFFF, false);
            }

            // Divider before Table Header
            extractor.fill(listX + 2, listY + 18, listX + listW - 2, listY + 19, 0xFF2A2A30);

            // Table Column Headers
            extractor.text(this.font, Component.literal("Предмет").withStyle(ChatFormatting.DARK_GRAY), listX + 8, listY + 21, 0xFF888888, false);
            extractor.text(this.font, Component.literal("Кол-во").withStyle(ChatFormatting.DARK_GRAY), listX + 115, listY + 21, 0xFF888888, false);
            extractor.text(this.font, Component.literal("Статус").withStyle(ChatFormatting.DARK_GRAY), listX + 172, listY + 21, 0xFF888888, false);

            // Divider before Table Rows
            extractor.fill(listX + 2, listY + 30, listX + listW - 2, listY + 31, 0xFF25252A);

            // Table Items Breakdown
            List<ActiveCraftRecord> steps = getCurrentSteps(groups);
            int maxScroll = Math.max(0, steps.size() - this.visibleRows);
            int startIndex = Math.min(scrollOffset, maxScroll);
            int tableY = listY + 32;

            for (int i = 0; i < this.visibleRows; i++) {
                int idx = startIndex + i;
                if (idx >= steps.size()) break;

                ActiveCraftRecord step = steps.get(idx);
                int rowY = tableY + i * ROW_HEIGHT;
                int rowW = listW - (maxScroll > 0 ? 8 : 4);

                boolean rowHover = mouseX >= listX + 2 && mouseX <= listX + 2 + rowW && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;
                int bg = rowHover ? 0xFF242226 : ((i % 2 == 0) ? 0xFF19191D : 0xFF151518);
                extractor.fill(listX + 2, rowY, listX + 2 + rowW, rowY + ROW_HEIGHT, bg);

                // Column 1: Icon & Name
                extractor.item(step.currentStepOutput(), listX + 6, rowY + 1);

                String itemName = step.currentStepOutput().getHoverName().getString();
                if (this.font.width(itemName) > 85) {
                    itemName = this.font.plainSubstrByWidth(itemName, 78) + "…";
                }
                extractor.text(this.font, Component.literal(itemName), listX + 26, rowY + 5, 0xFFDDDDDD, false);

                // Column 2: Count
                String countStr;
                if (step.isSubCraft()) {
                    countStr = step.stepRemaining() + "/" + step.stepTotal();
                } else {
                    countStr = step.rootRemaining() + "/" + step.rootTotal();
                }
                extractor.text(this.font, Component.literal(countStr).withStyle(ChatFormatting.YELLOW), listX + 115, rowY + 5, 0xFFFFCC33, false);

                // Column 3: Status / Progress
                int status = step.status();
                if (status == ActiveCraftRecord.STATUS_ACTIVE) {
                    int barX = listX + 168;
                    int barY = rowY + 5;
                    int barW = 58;
                    int barH = 7;
                    extractor.fill(barX, barY, barX + barW, barY + barH, 0xFF0D0D10);
                    extractor.outline(barX, barY, barW, barH, 0xFF3E3E44);

                    float pct = step.speedDelay() > 0 ? Math.min(1.0f, (float) step.progress() / step.speedDelay()) : 0f;
                    int fillW = (int) (pct * (barW - 2));
                    if (fillW > 0) {
                        int col = step.isSubCraft() ? 0xFF00BCD4 : 0xFFFF9800;
                        extractor.fill(barX + 1, barY + 1, barX + 1 + fillW, barY + barH - 1, col);
                    }
                } else if (status == ActiveCraftRecord.STATUS_WAITING_RESOURCES) {
                    extractor.text(this.font, Component.literal("⚠ Нет сырья").withStyle(ChatFormatting.RED), listX + 168, rowY + 5, 0xFFFF5555, false);
                } else if (status == ActiveCraftRecord.STATUS_PROCESSING_MACHINE) {
                    extractor.text(this.font, Component.literal("♨ В печи").withStyle(ChatFormatting.AQUA), listX + 168, rowY + 5, 0xFF00E5FF, false);
                } else {
                    extractor.text(this.font, Component.literal("⏳ Очередь").withStyle(ChatFormatting.GRAY), listX + 168, rowY + 5, 0xFF888888, false);
                }

                // Item Tooltip on Hover
                if (rowHover && mouseX >= listX + 4 && mouseX <= listX + 24) {
                    extractor.setTooltipForNextFrame(this.font, step.currentStepOutput(), mouseX, mouseY);
                }
            }

            // Scrollbar Track & Thumb
            if (maxScroll > 0) {
                int sbX = listX + listW - 5;
                int sbY = tableY;
                int sbW = 3;
                int sbH = this.visibleRows * ROW_HEIGHT;
                extractor.fill(sbX, sbY, sbX + sbW, sbY + sbH, 0xFF101012);
                int thumbH = Math.max(12, sbH * this.visibleRows / steps.size());
                int thumbY = sbY + (int) ((float) startIndex / maxScroll * (sbH - thumbH));
                extractor.fill(sbX, thumbY, sbX + sbW, thumbY + thumbH, 0xFF666675);
            }
        }

        // Player Inventory Grid backdrop (3 rows x 9 columns at y=67 + visibleRows * 18, centered in width 254)
        int pStartX = x + 46;
        int pStartY = y + 67 + this.visibleRows * 18;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                int sx = pStartX + c * 18 - 1;
                int sy = pStartY + r * 18 - 1;
                extractor.fill(sx, sy, sx + 18, sy + 18, 0xFF1E1E22);
                extractor.outline(sx, sy, 18, 18, 0xFF35353C);
            }
        }

        // Player Hotbar Grid backdrop (1 row x 9 columns at y=pStartY + 58)
        int hotbarY = pStartY + 58;
        for (int c = 0; c < 9; c++) {
            int sx = pStartX + c * 18 - 1;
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

