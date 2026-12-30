package io.github.c_like_900.simpleresourcenetwork.topology.client;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;

import org.jetbrains.annotations.Nullable;

/**
 * Immutable render state submitted to MC 26.2's native PictureInPicture 3D GUI pipeline for the Network Topology Map.
 * Includes a quantized {@link RenderKey} so {@link Topology3DRenderer} can reuse its cached GPU FBO texture with zero
 * 3D geometry re-submission whenever camera, selection, hover, and filters are unchanged.
 */
public record Topology3DRenderState(
        Topology3DScene scene,
        float yaw,
        float pitch,
        float panBlocksX,
        float panBlocksY,
        int selectedNodeId,
        int hoveredNodeId,
        boolean showAccentFrames,
        boolean topDown2D,
        int x0,
        int y0,
        int x1,
        int y1,
        float scale,
        RenderKey renderKey,
        @Nullable ScreenRectangle scissorArea,
        @Nullable ScreenRectangle bounds)
        implements PictureInPictureRenderState {

    public record RenderKey(
            long sceneVersion,
            int yawQuant,
            int pitchQuant,
            int panXQuant,
            int panYQuant,
            int scaleQuant,
            int selectedNodeId,
            int hoveredNodeId,
            boolean showAccentFrames,
            boolean topDown2D,
            int width,
            int height) {}

    public Topology3DRenderState(
            Topology3DScene scene,
            float yaw,
            float pitch,
            float panBlocksX,
            float panBlocksY,
            int selectedNodeId,
            int hoveredNodeId,
            boolean showAccentFrames,
            boolean topDown2D,
            int x0,
            int y0,
            int x1,
            int y1,
            float scale,
            @Nullable ScreenRectangle scissorArea) {
        this(
                scene,
                yaw,
                pitch,
                panBlocksX,
                panBlocksY,
                selectedNodeId,
                hoveredNodeId,
                showAccentFrames,
                topDown2D,
                x0,
                y0,
                x1,
                y1,
                scale,
                new RenderKey(
                        scene.version(),
                        Math.round(yaw * 100.0f),
                        Math.round(pitch * 100.0f),
                        Math.round(panBlocksX * 200.0f),
                        Math.round(panBlocksY * 200.0f),
                        Math.round(scale * 100.0f),
                        selectedNodeId,
                        hoveredNodeId,
                        showAccentFrames,
                        topDown2D,
                        Math.max(1, x1 - x0),
                        Math.max(1, y1 - y0)),
                scissorArea,
                PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea));
    }
}
