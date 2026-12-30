package io.github.c_like_900.simpleresourcenetwork.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Custom dark industrial-themed button styled for technical GUIs (AE/RS/Create style). Inherits AbstractWidget to
 * cleanly integrate with MC 26.2 GuiGraphicsExtractor.
 */
public class DarkButton extends AbstractWidget {

    @FunctionalInterface
    public interface OnPress {
        void onPress(DarkButton button);
    }

    private final OnPress onPress;
    private boolean highlighted;

    public DarkButton(int x, int y, int width, int height, Component message, OnPress onPress) {
        super(x, y, width, height, message);
        this.onPress = onPress;
    }

    public void setHighlighted(boolean highlighted) {
        this.highlighted = highlighted;
    }

    public static Builder builder(Component message, OnPress onPress) {
        return new Builder(message, onPress);
    }

    public static class Builder {
        private final Component message;
        private final OnPress onPress;
        private int x = 0;
        private int y = 0;
        private int width = 150;
        private int height = 20;

        public Builder(Component message, OnPress onPress) {
            this.message = message;
            this.onPress = onPress;
        }

        public Builder bounds(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            return this;
        }

        public DarkButton build() {
            return new DarkButton(x, y, width, height, message, onPress);
        }
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        if (this.onPress != null) {
            this.onPress.onPress(this);
        }
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        int x = this.getX();
        int y = this.getY();
        int w = this.getWidth();
        int h = this.getHeight();

        int bgColor;
        int borderColor;
        int textColor;

        if (!this.active) {
            bgColor = 0xFF18181A;
            borderColor = 0xFF383838;
            textColor = 0xFF666666;
        } else if (this.isHoveredOrFocused()) {
            bgColor = 0xFF35353C;
            borderColor = 0xFFBB9944; // Brass/gold technical accent on hover
            textColor = 0xFFFFFFFF;
        } else if (this.highlighted) {
            bgColor = 0xFF23303C;
            borderColor = 0xFF4BE5FF;
            textColor = 0xFFFFFFFF;
        } else {
            bgColor = 0xFF222226;
            borderColor = 0xFF555555;
            textColor = 0xFFDDDDDD;
        }

        // Base fill
        extractor.fill(x, y, x + w, y + h, bgColor);

        // Border outline
        extractor.outline(x, y, w, h, borderColor);

        // Subtle inner shine highlight if active
        if (this.active && w > 2 && h > 2) {
            int highlightColor = this.isHoveredOrFocused() ? 0x22FFFFFF : 0x11FFFFFF;
            extractor.fill(x + 1, y + 1, x + w - 1, y + 2, highlightColor);
        }

        // Centered text
        int textY = y + (h - 8) / 2;
        extractor.centeredText(Minecraft.getInstance().font, this.getMessage(), x + w / 2, textY, textColor);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        this.defaultButtonNarrationText(output);
    }
}
