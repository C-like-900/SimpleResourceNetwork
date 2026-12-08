package io.github.c_like_900.simpleresourcenetwork.fluid.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import org.jetbrains.annotations.Nullable;

/** Client-only lookup for MC 26.2 FluidModel sprites and tint colors. */
public final class FluidVisuals {
    private static final int DEFAULT_WATER_COLOR = 0xFF3F76E4;
    private static final int DEFAULT_LAVA_COLOR = 0xFFEA5C16;
    private static final int DEFAULT_FLUID_COLOR = 0xFF46B8D6;

    private FluidVisuals() {}

    public static @Nullable TextureAtlasSprite stillSprite(FluidResource resource) {
        if (resource == null || resource.isEmpty()) {
            return null;
        }
        FluidModel model = modelOf(resource);
        return model != null && model.stillMaterial() != null ? model.stillMaterial().sprite() : null;
    }

    public static int tintColor(FluidResource resource) {
        if (resource == null || resource.isEmpty()) {
            return 0xFFFFFFFF;
        }
        FluidModel model = modelOf(resource);
        if (model != null && model.fluidTintSource() != null) {
            int raw = model.fluidTintSource().colorAsStack(resource.toStack(1_000));
            return ensureOpaque(raw);
        }
        return 0xFFFFFFFF;
    }

    public static int accentColor(FluidResource resource) {
        if (resource == null || resource.isEmpty()) {
            return DEFAULT_FLUID_COLOR;
        }
        if (resource.getFluid() == Fluids.LAVA || resource.getFluid() == Fluids.FLOWING_LAVA) {
            return DEFAULT_LAVA_COLOR;
        }
        if (resource.getFluid() == Fluids.WATER || resource.getFluid() == Fluids.FLOWING_WATER) {
            return DEFAULT_WATER_COLOR;
        }
        int tint = tintColor(resource);
        if ((tint & 0x00FFFFFF) != 0x00FFFFFF) {
            return tint;
        }
        return DEFAULT_FLUID_COLOR;
    }

    private static @Nullable FluidModel modelOf(FluidResource resource) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getModelManager() == null || mc.getModelManager().getFluidStateModelSet() == null) {
            return null;
        }
        FluidState state = resource.getFluid().defaultFluidState();
        return mc.getModelManager().getFluidStateModelSet().get(state);
    }

    private static int ensureOpaque(int argb) {
        return (argb & 0xFF000000) == 0 ? (0xFF000000 | argb) : argb;
    }
}
