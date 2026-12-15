package io.github.c_like_900.simpleresourcenetwork.client.gui;

import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellFeature;
import io.github.c_like_900.simpleresourcenetwork.essence.EssenceFeature;
import io.github.c_like_900.simpleresourcenetwork.fluid.client.FluidVisuals;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.client.GasVisuals;
import io.github.c_like_900.simpleresourcenetwork.menu.UniversalFilterBusMenu;
import io.github.c_like_900.simpleresourcenetwork.network.BusFilterEntry;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.UniversalBusFilter;
import io.github.c_like_900.simpleresourcenetwork.network.payload.BusFilterClickPayload;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Shared client renderer and input helper for the 9 universal resource filter slots (Item / Fluid / Gas / FE / XP /
 * Source / Soul) and the compact 4-essence toggle strip on Import Bus, Export Bus, and Storage Bus screens.
 */
public final class BusFilterUi {
    public static final int SLOT_X_OFFSET = 7;
    public static final int SLOT_SIZE = 18;
    public static final int ESSENCE_BAR_HEIGHT = 13;
    public static final int ESSENCE_GAP = 3;

    private static final NetworkPoolType[] ESSENCES = {
        NetworkPoolType.ENERGY, NetworkPoolType.EXPERIENCE, NetworkPoolType.SOURCE, NetworkPoolType.SOULS
    };
    private static final String[] ESSENCE_LABELS = {"FE", "XP", "Исток", "Души"};
    private static final int[] ESSENCE_COLORS = {0xFFF2C84B, 0xFF7BE85A, 0xFFC86BFF, 0xFF56D8F5};

    private BusFilterUi() {}

    /** Renders the 9 universal resource filter slots and the 4 quick-toggle essence pills underneath them. */
    public static void render(
            GuiGraphicsExtractor graphics,
            Font font,
            UniversalFilterBusMenu menu,
            int leftPos,
            int topPos,
            int filterRowY,
            int borderColor,
            int mouseX,
            int mouseY) {
        int slotsLeft = leftPos + SLOT_X_OFFSET;
        int slotsTop = topPos + filterRowY;

        // 1. 9 universal resource slots
        for (int i = 0; i < UniversalBusFilter.SLOTS; i++) {
            int sx = slotsLeft + i * SLOT_SIZE;
            boolean hover =
                    mouseX >= sx && mouseX < sx + SLOT_SIZE && mouseY >= slotsTop && mouseY < slotsTop + SLOT_SIZE;
            BusFilterEntry entry = menu.getFilterEntry(i);
            int outline =
                    hover
                            ? 0xFFFFFFFF
                            : (!entry.isEmpty() && entry.kind() != BusFilterEntry.Kind.ITEM
                                    ? entry.kind().color()
                                    : borderColor);
            graphics.fill(sx, slotsTop, sx + SLOT_SIZE, slotsTop + SLOT_SIZE, hover ? 0xFF2E343D : 0xFF1A1D22);
            graphics.outline(sx, slotsTop, SLOT_SIZE, SLOT_SIZE, outline);
            if (!entry.isEmpty()) {
                renderEntry(graphics, font, entry, sx + 1, slotsTop + 1);
            }
        }

        // 2. Compact 4-essence toggle strip directly under the filter row (162px total = 4 * 39 + 3 * 2)
        int barTop = slotsTop + SLOT_SIZE + ESSENCE_GAP;
        int pillW = 39;
        for (int i = 0; i < ESSENCES.length; i++) {
            NetworkPoolType pool = ESSENCES[i];
            int px = slotsLeft + i * (pillW + 2);
            boolean active = containsEssence(menu, pool);
            boolean hover =
                    mouseX >= px && mouseX < px + pillW && mouseY >= barTop && mouseY < barTop + ESSENCE_BAR_HEIGHT;
            int bg = active ? 0xFF28323E : (hover ? 0xFF262A32 : 0xFF181B20);
            int ol = active ? ESSENCE_COLORS[i] : (hover ? 0xFF8896AA : 0xFF3A414D);
            graphics.fill(px, barTop, px + pillW, barTop + ESSENCE_BAR_HEIGHT, bg);
            graphics.outline(px, barTop, pillW, ESSENCE_BAR_HEIGHT, ol);
            int textColor = active ? ESSENCE_COLORS[i] : (hover ? 0xFFE6EDF5 : 0xFF9AA5B4);
            graphics.centeredText(font, Component.literal(ESSENCE_LABELS[i]), px + pillW / 2, barTop + 3, textColor);
        }
    }

    public static void renderEntry(GuiGraphicsExtractor graphics, Font font, BusFilterEntry entry, int x, int y) {
        switch (entry.kind()) {
            case EMPTY -> {}
            case ITEM -> graphics.item(entry.item(), x, y);
            case FLUID -> {
                FluidResource fluid = entry.toFluidResource();
                if (fluid != null) {
                    TextureAtlasSprite sprite = FluidVisuals.stillSprite(fluid);
                    int tint = FluidVisuals.tintColor(fluid);
                    if (sprite != null) {
                        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, 16, 16, tint);
                    } else {
                        graphics.fill(x + 1, y + 1, x + 15, y + 15, FluidVisuals.accentColor(fluid));
                    }
                } else {
                    graphics.fill(x + 1, y + 1, x + 15, y + 15, entry.kind().color());
                }
                drawCornerDot(graphics, x, y, entry.kind().color());
            }
            case GAS -> {
                ChemicalResource chem = entry.toChemicalResource();
                if (chem != null) {
                    GasVisuals.renderGasFill(graphics, x + 1, y + 1, 14, 14, chem);
                } else {
                    graphics.fill(x + 1, y + 1, x + 15, y + 15, entry.kind().color());
                }
                drawCornerDot(graphics, x, y, entry.kind().color());
            }
            case ENERGY -> {
                graphics.item(new ItemStack(EnergyCellFeature.ITEM.get()), x, y);
                drawCornerDot(graphics, x, y, entry.kind().color());
            }
            case EXPERIENCE -> {
                graphics.item(new ItemStack(Items.EXPERIENCE_BOTTLE), x, y);
                drawCornerDot(graphics, x, y, entry.kind().color());
            }
            case SOURCE -> {
                graphics.item(new ItemStack(EssenceFeature.SOURCE_ITEM.get()), x, y);
                drawCornerDot(graphics, x, y, entry.kind().color());
            }
            case SOUL -> {
                graphics.item(new ItemStack(EssenceFeature.SOUL_ITEM.get()), x, y);
                drawCornerDot(graphics, x, y, entry.kind().color());
            }
        }
    }

    private static void drawCornerDot(GuiGraphicsExtractor graphics, int x, int y, int color) {
        graphics.fill(x + 11, y + 1, x + 15, y + 5, 0xCC0D1016);
        graphics.fill(x + 12, y + 2, x + 14, y + 4, color);
    }

    /** Handles left/right click on the 9 universal filter slots or the 4 quick-toggle essence pills. */
    public static boolean handleMouseClicked(
            UniversalFilterBusMenu menu,
            int leftPos,
            int topPos,
            int filterRowY,
            double mouseX,
            double mouseY,
            int button) {
        int slotsLeft = leftPos + SLOT_X_OFFSET;
        int slotsTop = topPos + filterRowY;

        // 1. Click inside the 9 filter slots
        if (mouseY >= slotsTop && mouseY < slotsTop + SLOT_SIZE) {
            for (int i = 0; i < UniversalBusFilter.SLOTS; i++) {
                int sx = slotsLeft + i * SLOT_SIZE;
                if (mouseX >= sx && mouseX < sx + SLOT_SIZE) {
                    int action =
                            button == 1
                                    ? BusFilterClickPayload.ACTION_RIGHT_CLICK
                                    : (button == 2
                                            ? BusFilterClickPayload.ACTION_CLEAR_SLOT
                                            : BusFilterClickPayload.ACTION_LEFT_CLICK);
                    ClientPacketDistributor.sendToServer(
                            new BusFilterClickPayload(menu.menuContainerId(), i, action, BusFilterEntry.EMPTY));
                    return true;
                }
            }
        }

        // 2. Click inside the 4 essence toggle pills
        int barTop = slotsTop + SLOT_SIZE + ESSENCE_GAP;
        int pillW = 39;
        if (mouseY >= barTop && mouseY < barTop + ESSENCE_BAR_HEIGHT) {
            for (int i = 0; i < ESSENCES.length; i++) {
                int px = slotsLeft + i * (pillW + 2);
                if (mouseX >= px && mouseX < px + pillW) {
                    ClientPacketDistributor.sendToServer(
                            new BusFilterClickPayload(
                                    menu.menuContainerId(),
                                    -1,
                                    BusFilterClickPayload.ACTION_TOGGLE_ESSENCE,
                                    BusFilterEntry.ofPool(ESSENCES[i])));
                    return true;
                }
            }
        }
        return false;
    }

    /** Draws rich hover tooltip when the cursor is over any filter slot or essence pill; returns true if handled. */
    public static boolean renderTooltip(
            GuiGraphicsExtractor graphics,
            Font font,
            UniversalFilterBusMenu menu,
            int leftPos,
            int topPos,
            int filterRowY,
            int mouseX,
            int mouseY) {
        int slotsLeft = leftPos + SLOT_X_OFFSET;
        int slotsTop = topPos + filterRowY;

        if (mouseY >= slotsTop && mouseY < slotsTop + SLOT_SIZE) {
            for (int i = 0; i < UniversalBusFilter.SLOTS; i++) {
                int sx = slotsLeft + i * SLOT_SIZE;
                if (mouseX >= sx && mouseX < sx + SLOT_SIZE) {
                    BusFilterEntry entry = menu.getFilterEntry(i);
                    List<Component> lines = new ArrayList<>();
                    if (entry.isEmpty()) {
                        lines.add(Component.literal("Универсальный слот фильтра").withStyle(ChatFormatting.AQUA));
                        lines.add(Component.literal("ЛКМ с предметом — задать предмет").withStyle(ChatFormatting.GRAY));
                        lines.add(
                                Component.literal("ПКМ с ведром / баллоном — задать жидкость или газ")
                                        .withStyle(ChatFormatting.GRAY));
                        lines.add(
                                Component.literal("Кнопки ниже — добавить FE, XP, Исток или Души")
                                        .withStyle(ChatFormatting.DARK_GRAY));
                    } else {
                        lines.add(Component.literal(entry.displayTitle()).withColor(entry.kind().color()));
                        lines.add(Component.literal("Тип: " + entry.typeLabel()).withStyle(ChatFormatting.GRAY));
                        lines.add(
                                Component.literal("ЛКМ пустой рукой — очистить · ПКМ — взять из ёмкости")
                                        .withStyle(ChatFormatting.DARK_GRAY));
                    }
                    graphics.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY);
                    return true;
                }
            }
        }

        int barTop = slotsTop + SLOT_SIZE + ESSENCE_GAP;
        int pillW = 39;
        if (mouseY >= barTop && mouseY < barTop + ESSENCE_BAR_HEIGHT) {
            for (int i = 0; i < ESSENCES.length; i++) {
                int px = slotsLeft + i * (pillW + 2);
                if (mouseX >= px && mouseX < px + pillW) {
                    NetworkPoolType pool = ESSENCES[i];
                    boolean active = containsEssence(menu, pool);
                    List<Component> lines = new ArrayList<>();
                    lines.add(
                            Component.literal(BusFilterEntry.ofPool(pool).displayTitle()).withColor(ESSENCE_COLORS[i]));
                    lines.add(
                            Component.literal(
                                            active
                                                    ? "В фильтре — кликните, чтобы убрать"
                                                    : "Кликните, чтобы добавить снимок в свободный слот фильтра")
                                    .withStyle(ChatFormatting.GRAY));
                    graphics.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY);
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean containsEssence(UniversalFilterBusMenu menu, NetworkPoolType pool) {
        BusFilterEntry target = BusFilterEntry.ofPool(pool);
        for (int i = 0; i < UniversalBusFilter.SLOTS; i++) {
            if (menu.getFilterEntry(i).sameTarget(target)) {
                return true;
            }
        }
        return false;
    }
}
