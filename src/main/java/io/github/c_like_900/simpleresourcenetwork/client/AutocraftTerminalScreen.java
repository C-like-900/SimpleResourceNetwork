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
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.List;

/**
 * Screen for the Autocraft Terminal (Монитор автокрафта).
 * Displays active and queued crafting jobs across the network with progress and cancellation.
 */
public class AutocraftTerminalScreen extends AbstractContainerScreen<AutocraftTerminalMenu> {
    private static final int VISIBLE_JOBS = 4;
    private static final int CARD_HEIGHT = 26;
    private int scrollOffset = 0;

    public AutocraftTerminalScreen(AutocraftTerminalMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, Component.literal("Монитор автокрафта"), 198, 222);
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 129;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        List<ActiveCraftRecord> jobs = this.menu.getActiveJobs();
        int maxScroll = Math.max(0, jobs.size() - VISIBLE_JOBS);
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
            List<ActiveCraftRecord> jobs = this.menu.getActiveJobs();
            int startIndex = Math.min(scrollOffset, Math.max(0, jobs.size() - VISIBLE_JOBS));

            for (int i = 0; i < VISIBLE_JOBS; i++) {
                int jobIdx = startIndex + i;
                if (jobIdx >= jobs.size()) break;

                ActiveCraftRecord job = jobs.get(jobIdx);
                int cardY = this.topPos + 20 + i * CARD_HEIGHT;
                int cancelX = this.leftPos + 144;
                int cancelY = cardY + 4;
                int cancelW = 42;
                int cancelH = 16;

                // Click on "Отмена" button
                if (mouseX >= cancelX && mouseX <= cancelX + cancelW && mouseY >= cancelY && mouseY <= cancelY + cancelH) {
                    ClientPacketDistributor.sendToServer(new CancelCraftPayload(job.crafterPos()));
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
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

        // Main industrial container panel (198 x 222)
        extractor.fill(x, y, x + this.imageWidth, y + this.imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, this.imageWidth, this.imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, this.imageWidth - 2, this.imageHeight - 2, 0xFF18181A);

        // Header bar
        extractor.fill(x + 5, y + 4, x + this.imageWidth - 5, y + 17, 0xFF202024);
        extractor.outline(x + 5, y + 4, this.imageWidth - 10, 13, 0xFF3E3E44);

        List<ActiveCraftRecord> jobs = this.menu.getActiveJobs();
        String countText = "Задач: " + jobs.size();
        int countWidth = this.font.width(countText);
        extractor.text(this.font, Component.literal(countText).withStyle(ChatFormatting.YELLOW), x + this.imageWidth - 12 - countWidth, y + 6, 0xFFFFCC33, false);

        // Active Jobs Area (x = 6..192, y = 19..125, height = 106)
        int listX = x + 6;
        int listY = y + 19;
        int listW = 186;
        int listH = 106;
        extractor.fill(listX, listY, listX + listW, listY + listH, 0xFF1A1A1E);
        extractor.outline(listX, listY, listW, listH, 0xFF35353C);

        if (jobs.isEmpty()) {
            // Hi-tech empty monitor screen
            String empty1 = "Нет активных процессов автокрафта";
            String empty2 = "Закажите крафт в терминале сети (+)";
            int w1 = this.font.width(empty1);
            int w2 = this.font.width(empty2);
            extractor.text(this.font, Component.literal("⚙").withStyle(ChatFormatting.GOLD), listX + listW / 2 - 4, listY + 26, 0xFFFFAA00, false);
            extractor.text(this.font, Component.literal(empty1).withStyle(ChatFormatting.GRAY), listX + (listW - w1) / 2, listY + 42, 0xFFAAAAAA, false);
            extractor.text(this.font, Component.literal(empty2).withStyle(ChatFormatting.DARK_GRAY), listX + (listW - w2) / 2, listY + 56, 0xFF777777, false);
        } else {
            int maxScroll = Math.max(0, jobs.size() - VISIBLE_JOBS);
            int startIndex = Math.min(scrollOffset, maxScroll);

            for (int i = 0; i < VISIBLE_JOBS; i++) {
                int jobIdx = startIndex + i;
                if (jobIdx >= jobs.size()) break;

                ActiveCraftRecord job = jobs.get(jobIdx);
                int cardX = listX + 2;
                int cardY = listY + 2 + i * CARD_HEIGHT;
                int cardW = listW - (maxScroll > 0 ? 9 : 4);
                int cardH = CARD_HEIGHT - 2;

                boolean cardHover = mouseX >= cardX && mouseX <= cardX + cardW && mouseY >= cardY && mouseY <= cardY + cardH;
                int cardBg = cardHover ? 0xFF282420 : 0xFF22201E;
                int cardBorder = cardHover ? 0xFF6D4C1B : 0xFF3D3425;

                extractor.fill(cardX, cardY, cardX + cardW, cardY + cardH, cardBg);
                extractor.outline(cardX, cardY, cardW, cardH, cardBorder);

                // Crafted item icon
                extractor.item(job.output(), cardX + 3, cardY + 3);

                // Item Name (truncated if long)
                String name = job.output().getHoverName().getString();
                if (name.length() > 13) name = name.substring(0, 12) + "…";
                extractor.text(this.font, Component.literal(name).withStyle(ChatFormatting.WHITE), cardX + 23, cardY + 3, 0xFFFFFFFF, false);

                // Progress Bar
                int barX = cardX + 23;
                int barY = cardY + 14;
                int barW = 60;
                int barH = 5;
                extractor.fill(barX, barY, barX + barW, barY + barH, 0xFF101012);
                extractor.outline(barX, barY, barW, barH, 0xFF404048);

                float progressPct = job.speedDelay() > 0 ? Math.min(1.0f, (float) job.progress() / job.speedDelay()) : 0f;
                int fillW = (int) (progressPct * (barW - 2));
                if (fillW > 0) {
                    extractor.fill(barX + 1, barY + 1, barX + 1 + fillW, barY + barH - 1, 0xFFFF9800);
                }

                // Remaining Count Text
                int totalCraft = Math.max(job.totalCount(), job.remainingCount());
                String remainText = job.remainingCount() + "/" + totalCraft;
                extractor.text(this.font, Component.literal(remainText).withStyle(ChatFormatting.YELLOW), barX + barW + 4, cardY + 13, 0xFFFFCC33, false);

                // Cancel Button
                int cancelX = cardX + cardW - 44;
                int cancelY = cardY + 4;
                int cancelW = 40;
                int cancelH = 15;
                boolean cancelHover = mouseX >= cancelX && mouseX <= cancelX + cancelW && mouseY >= cancelY && mouseY <= cancelY + cancelH;
                int cancelBg = cancelHover ? 0xFF8A1E1E : 0xFF5A1515;
                int cancelBorder = cancelHover ? 0xFFFF4444 : 0xFF9E2A2B;

                extractor.fill(cancelX, cancelY, cancelX + cancelW, cancelY + cancelH, cancelBg);
                extractor.outline(cancelX, cancelY, cancelW, cancelH, cancelBorder);
                int btnTextW = this.font.width("Отмена");
                extractor.text(this.font, Component.literal("Отмена"), cancelX + (cancelW - btnTextW) / 2, cancelY + 4, 0xFFFFFFFF, false);
            }

            // Scrollbar track & thumb if jobs exceed VISIBLE_JOBS
            if (maxScroll > 0) {
                int sbX = listX + listW - 6;
                int sbY = listY + 2;
                int sbW = 4;
                int sbH = listH - 4;
                extractor.fill(sbX, sbY, sbX + sbW, sbY + sbH, 0xFF141416);
                int thumbH = Math.max(12, sbH * VISIBLE_JOBS / jobs.size());
                int thumbY = sbY + (int) ((float) startIndex / maxScroll * (sbH - thumbH));
                extractor.fill(sbX, thumbY, sbX + sbW, thumbY + thumbH, 0xFF555562);
            }
        }

        // Player Inventory Grid backdrop (3 rows x 9 columns at y=139)
        int pStartX = x + 7;
        int pStartY = y + 139;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                int sx = pStartX + c * 18;
                int sy = pStartY + r * 18;
                extractor.fill(sx, sy, sx + 18, sy + 18, 0xFF1E1E22);
                extractor.outline(sx, sy, 18, 18, 0xFF35353C);
            }
        }

        // Player Hotbar Grid backdrop (1 row x 9 columns at y=197)
        int hotbarY = y + 197;
        for (int c = 0; c < 9; c++) {
            int sx = pStartX + c * 18;
            extractor.fill(sx, hotbarY, sx + 18, hotbarY + 18, 0xFF1E1E22);
            extractor.outline(sx, hotbarY, 18, 18, 0xFF35353C);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        extractor.text(this.font, this.title, 8, 6, 0xFFFFAA00, false);
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
