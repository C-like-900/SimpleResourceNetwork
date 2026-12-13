package io.github.c_like_900.simpleresourcenetwork.ponder;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.core.BlockPos;

import org.jetbrains.annotations.Nullable;

/** Render state submitted to MC 26.2's native PictureInPicture 3D GUI pipeline for Ponder dioramas. */
public record PonderDioramaRenderState(
        PonderTimeline.Frame frame,
        float yaw,
        float pitch,
        @Nullable BlockPos hoveredBlock,
        boolean identifyMode,
        int x0,
        int y0,
        int x1,
        int y1,
        float scale,
        @Nullable ScreenRectangle scissorArea,
        @Nullable ScreenRectangle bounds)
        implements PictureInPictureRenderState {

    public PonderDioramaRenderState(
            PonderTimeline.Frame frame,
            float yaw,
            float pitch,
            @Nullable BlockPos hoveredBlock,
            boolean identifyMode,
            int x0,
            int y0,
            int x1,
            int y1,
            float scale,
            @Nullable ScreenRectangle scissorArea) {
        this(
                frame,
                yaw,
                pitch,
                hoveredBlock,
                identifyMode,
                x0,
                y0,
                x1,
                y1,
                scale,
                scissorArea,
                PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea));
    }
}
