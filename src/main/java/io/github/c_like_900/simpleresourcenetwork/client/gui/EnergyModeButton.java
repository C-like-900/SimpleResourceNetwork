package io.github.c_like_900.simpleresourcenetwork.client.gui;

import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterEnergyMode;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentConfig;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Three-state FE supply mode toggle button for Pattern Provider screens. */
public final class EnergyModeButton extends DarkButton {
    private CrafterEnergyMode mode;
    private int upgradeLevel;

    public EnergyModeButton(
            int x, int y, int width, int height, CrafterEnergyMode mode, int upgradeLevel, OnPress onPress) {
        super(x, y, width, height, labelFor(mode, upgradeLevel), onPress);
        this.mode = mode == null ? CrafterEnergyMode.OFF : mode;
        this.upgradeLevel = Math.max(0, upgradeLevel);
        this.active = this.upgradeLevel > 0;
    }

    public void updateState(CrafterEnergyMode mode, int upgradeLevel) {
        CrafterEnergyMode resolved = mode == null ? CrafterEnergyMode.OFF : mode;
        int clampedLevel = Math.max(0, upgradeLevel);
        if (this.mode != resolved || this.upgradeLevel != clampedLevel) {
            this.mode = resolved;
            this.upgradeLevel = clampedLevel;
            this.active = clampedLevel > 0;
            setMessage(labelFor(resolved, clampedLevel));
        }
    }

    public boolean isMouseOverArea(double mouseX, double mouseY) {
        return visible
                && mouseX >= getX()
                && mouseX < getX() + getWidth()
                && mouseY >= getY()
                && mouseY < getY() + getHeight();
    }

    private static Component labelFor(CrafterEnergyMode mode, int upgradeLevel) {
        if (upgradeLevel <= 0) {
            return Component.literal(CrafterEnergyMode.lockedButtonLabel());
        }
        CrafterEnergyMode resolved = mode == null ? CrafterEnergyMode.OFF : mode;
        return Component.literal(resolved.buttonLabel());
    }

    public static List<Component> tooltip(CrafterEnergyMode mode, int upgradeLevel) {
        if (upgradeLevel <= 0) {
            return List.of(
                    Component.literal("Передача энергии: закрыто").withStyle(ChatFormatting.GOLD),
                    Component.literal(
                                    "Откройте улучшение «"
                                            + DevelopmentAttribute.CRAFTER_ENERGY_TRANSFER.label()
                                            + "» в контроллере (вкладка «Автокрафт»).")
                            .withStyle(ChatFormatting.GRAY),
                    Component.literal(
                                    "Позволяет питать механизмы энергией сети постоянно или только во время работы"
                                            + " шаблона.")
                            .withStyle(ChatFormatting.DARK_GRAY));
        }
        CrafterEnergyMode resolved = mode == null ? CrafterEnergyMode.OFF : mode;
        int rate = DevelopmentConfig.effect(DevelopmentAttribute.CRAFTER_ENERGY_TRANSFER, upgradeLevel);
        ChatFormatting headerColor =
                switch (resolved) {
                    case OFF -> ChatFormatting.GRAY;
                    case ALWAYS -> ChatFormatting.GOLD;
                    case WHILE_WORKING -> ChatFormatting.GREEN;
                };
        return List.of(
                Component.literal("Передача энергии: " + resolved.label()).withStyle(headerColor),
                Component.literal(resolved.description()).withStyle(ChatFormatting.WHITE),
                Component.literal(String.format("Лимит: до %,d FE/т (ур. %d)", rate, upgradeLevel))
                        .withStyle(ChatFormatting.AQUA),
                Component.literal("ЛКМ — переключить (Выкл → Всегда → При работе)")
                        .withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();
        boolean hovered = isHoveredOrFocused();

        int bgColor;
        int borderColor;
        int textColor;
        int iconColor;

        if (!active || upgradeLevel <= 0) {
            bgColor = 0xFF18181B;
            borderColor = 0xFF3A3A40;
            textColor = 0xFF6E6E76;
            iconColor = 0xFF55555C;
        } else {
            switch (mode) {
                case ALWAYS -> {
                    bgColor = hovered ? 0xFF3E321B : 0xFF2C2415;
                    borderColor = hovered ? 0xFFFFCC44 : 0xFFD4A024;
                    textColor = hovered ? 0xFFFFFFFF : 0xFFFFDC73;
                    iconColor = 0xFFFFCC33;
                }
                case WHILE_WORKING -> {
                    bgColor = hovered ? 0xFF1F3E2F : 0xFF162C22;
                    borderColor = hovered ? 0xFF55FF99 : 0xFF32B870;
                    textColor = hovered ? 0xFFFFFFFF : 0xFF66FFAA;
                    iconColor = 0xFF44FF88;
                }
                default -> {
                    bgColor = hovered ? 0xFF34343B : 0xFF222227;
                    borderColor = hovered ? 0xFFBB9944 : 0xFF55555E;
                    textColor = hovered ? 0xFFFFFFFF : 0xFFBBBBBF;
                    iconColor = 0xFF7A7A84;
                }
            }
        }

        extractor.fill(x, y, x + w, y + h, bgColor);
        extractor.outline(x, y, w, h, borderColor);
        if (active && w > 2 && h > 2) {
            extractor.fill(x + 1, y + 1, x + w - 1, y + 2, hovered ? 0x22FFFFFF : 0x11FFFFFF);
        }

        // Crisp 5x7 lightning bolt icon on the left side of the button
        int iconX = x + 4;
        int iconY = y + (h - 7) / 2;
        drawBoltIcon(extractor, iconX, iconY, iconColor);

        int textAreaLeft = x + 11;
        int textCenterX = textAreaLeft + (w - 13) / 2;
        int textY = y + (h - 8) / 2;
        extractor.centeredText(Minecraft.getInstance().font, getMessage(), textCenterX, textY, textColor);
    }

    private static void drawBoltIcon(GuiGraphicsExtractor extractor, int x, int y, int color) {
        extractor.fill(x + 2, y, x + 4, y + 1, color);
        extractor.fill(x + 1, y + 1, x + 3, y + 2, color);
        extractor.fill(x, y + 2, x + 3, y + 3, color);
        extractor.fill(x, y + 3, x + 5, y + 4, color);
        extractor.fill(x + 2, y + 4, x + 5, y + 5, color);
        extractor.fill(x + 2, y + 5, x + 4, y + 6, color);
        extractor.fill(x + 1, y + 6, x + 3, y + 7, color);
    }
}
