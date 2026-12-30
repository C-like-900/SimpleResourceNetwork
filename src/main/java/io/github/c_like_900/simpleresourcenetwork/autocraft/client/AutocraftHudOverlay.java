package io.github.c_like_900.simpleresourcenetwork.autocraft.client;

import io.github.c_like_900.simpleresourcenetwork.autocraft.AutocraftClientBridge;
import io.github.c_like_900.simpleresourcenetwork.autocraft.SyncPinnedCraftsPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * Compact, unobtrusive HUD overlay showing up to 3 pinned autocraft jobs in the top-left corner while the player
 * explores or builds on their base, with automatic 4-second green completion badges.
 */
public final class AutocraftHudOverlay {
    private static final long COMPLETION_TOAST_MS = 4_000L;

    private record CompletedToast(SyncPinnedCraftsPayload.PinnedCraftEntry entry, long expiresAtMs) {}

    private static List<SyncPinnedCraftsPayload.PinnedCraftEntry> activePinned = List.of();
    private static final List<CompletedToast> completedToasts = new ArrayList<>();
    private static boolean registered;

    private AutocraftHudOverlay() {}

    public static void register() {
        AutocraftClientBridge.install(AutocraftHudOverlay::receive);
        if (!registered) {
            registered = true;
            NeoForge.EVENT_BUS.addListener(AutocraftHudOverlay::onRenderGuiPost);
        }
    }

    public static void clear() {
        activePinned = List.of();
        completedToasts.clear();
    }

    public static boolean isPinned(int jobId) {
        for (var e : activePinned) {
            if (e.jobId() == jobId && !e.completed()) {
                return true;
            }
        }
        return false;
    }

    public static int pinnedCount() {
        return activePinned.size();
    }

    public static void receive(SyncPinnedCraftsPayload payload) {
        if (payload == null) {
            return;
        }
        long now = System.currentTimeMillis();
        List<SyncPinnedCraftsPayload.PinnedCraftEntry> running = new ArrayList<>();
        Set<Integer> runningIds = new HashSet<>();
        for (var entry : payload.entries()) {
            if (entry.completed()) {
                completedToasts.removeIf(t -> t.entry().jobId() == entry.jobId());
                completedToasts.add(new CompletedToast(entry, now + COMPLETION_TOAST_MS));
            } else {
                running.add(entry);
                runningIds.add(entry.jobId());
            }
        }
        completedToasts.removeIf(t -> runningIds.contains(t.entry().jobId()));
        activePinned = List.copyOf(running);
    }

    private static void onRenderGuiPost(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        long now = System.currentTimeMillis();
        Iterator<CompletedToast> it = completedToasts.iterator();
        while (it.hasNext()) {
            if (now >= it.next().expiresAtMs()) {
                it.remove();
            }
        }
        if (activePinned.isEmpty() && completedToasts.isEmpty()) {
            return;
        }

        GuiGraphicsExtractor g = event.getGuiGraphics();
        Font font = mc.font;
        int x = 8;
        int y = 8;
        int cardW = 148;
        int cardH = 26;

        for (var entry : activePinned) {
            drawCard(g, font, x, y, cardW, cardH, entry, false);
            y += cardH + 4;
        }
        for (var toast : completedToasts) {
            drawCard(g, font, x, y, cardW, cardH, toast.entry(), true);
            y += cardH + 4;
        }
    }

    private static void drawCard(
            GuiGraphicsExtractor g,
            Font font,
            int x,
            int y,
            int w,
            int h,
            SyncPinnedCraftsPayload.PinnedCraftEntry entry,
            boolean doneToast) {
        int border =
                doneToast
                        ? 0xFF56E394
                        : entry.worstStatus() == ActiveCraftRecord.STATUS_WAITING_RESOURCES
                                ? 0xFFFF665E
                                : entry.worstStatus() == ActiveCraftRecord.STATUS_WAITING_MACHINE
                                        ? 0xFFF2AA42
                                        : 0xFF4BE5FF;
        g.fill(x, y, x + w, y + h, 0xCC0D131C);
        g.outline(x, y, w, h, border);
        g.fill(x + 1, y + 1, x + 3, y + h - 1, border);

        if (!entry.rootOutput().isEmpty()) {
            g.item(entry.rootOutput(), x + 5, y + 5);
        }

        int done = Math.max(0, entry.total() - entry.remaining());
        int pct =
                doneToast ? 100 : (entry.total() > 0 ? Math.clamp(Math.round(100f * done / entry.total()), 0, 100) : 0);
        String rightTag = doneToast ? "Готово ✓" : (pct + "%");
        int tagW = font.width(rightTag);
        String rawName = entry.rootOutput().isEmpty() ? "Автокрафт" : entry.rootOutput().getHoverName().getString();
        String name = fit(font, rawName, w - 30 - tagW);

        g.text(font, Component.literal(name), x + 24, y + 4, 0xFFFFFFFF, false);
        g.text(font, Component.literal(rightTag), x + w - 4 - tagW, y + 4, doneToast ? 0xFF6CF2A4 : border, false);

        // Progress bar + count
        int barX = x + 24;
        int barY = y + 16;
        int barW = w - 28;
        g.fill(barX, barY, barX + barW, barY + 4, 0xFF1F2B38);
        int fillW = Math.round(barW * (pct / 100f));
        if (fillW > 0) {
            g.fill(barX, barY, barX + fillW, barY + 4, border);
        }
    }

    private static String fit(Font font, String value, int maxW) {
        if (font.width(value) <= maxW) {
            return value;
        }
        return font.plainSubstrByWidth(value, Math.max(0, maxW - font.width("…"))) + "…";
    }
}
