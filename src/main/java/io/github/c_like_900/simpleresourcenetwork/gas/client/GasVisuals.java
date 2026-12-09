package io.github.c_like_900.simpleresourcenetwork.gas.client;

import io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

/** Client-only sprite, tint, and procedural vapor rendering for Mekanism gases. */
public final class GasVisuals {
    private static final int DEFAULT_GAS_COLOR = 0xFF4EC79A;
    private static final int GLASS_HIGHLIGHT = 0x33E0FFF4;

    private GasVisuals() {}

    public static int accentColor(ChemicalResource resource) {
        if (resource == null || resource.isEmpty()) {
            return DEFAULT_GAS_COLOR;
        }
        return resource.getTintColor();
    }

    public static @Nullable TextureAtlasSprite chemicalSprite(ChemicalResource resource) {
        if (resource == null || resource.isEmpty()) {
            return null;
        }
        Identifier icon = MekanismChemicalBridge.getIconLocation(resource.id());
        if (icon == null) {
            return null;
        }
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.getAtlasManager() == null) {
                return null;
            }
            TextureAtlas atlas = mc.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
            TextureAtlasSprite sprite = atlas.getSprite(icon);
            return sprite != null && sprite != atlas.missingSprite() ? sprite : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Renders a tinted pressurized gas cell (using Mekanism's sprite when available, or layered vapor fallback). */
    public static void renderGasFill(
            GuiGraphicsExtractor graphics, int drawX, int drawY, int width, int height, ChemicalResource resource) {
        int color = accentColor(resource);
        TextureAtlasSprite sprite = chemicalSprite(resource);
        if (sprite != null) {
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, drawX, drawY, width, height, color);
        } else {
            // Layered pressurized vapor appearance clearly distinct from flat solid rectangles
            graphics.fill(drawX, drawY, drawX + width, drawY + height, darken(color, 0.12f));
            if (height >= 4) {
                graphics.fill(drawX + 1, drawY + 1, drawX + width - 1, drawY + height - 1, color);
                int mistColor = lighten(color, 0.25f);
                for (int stripeY = drawY + 2; stripeY < drawY + height - 1; stripeY += 4) {
                    graphics.fill(drawX + 2, stripeY, drawX + width - 2, stripeY + 1, mistColor);
                }
            }
        }
        if (width >= 6 && height >= 4) {
            graphics.fill(drawX + 1, drawY + 1, drawX + 3, drawY + height - 1, GLASS_HIGHLIGHT);
        }
    }

    public static int lighten(int argb, float factor) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        r = Math.min(255, Math.round(r + (255 - r) * factor));
        g = Math.min(255, Math.round(g + (255 - g) * factor));
        b = Math.min(255, Math.round(b + (255 - b) * factor));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int darken(int argb, float factor) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        float mult = Math.max(0f, 1f - factor);
        r = Math.round(r * mult);
        g = Math.round(g * mult);
        b = Math.round(b * mult);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
