package io.github.c_like_900.simpleresourcenetwork.capsule.client;

import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleSerializer;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;

import org.jetbrains.annotations.Nullable;

/**
 * Immutable GPU PictureInPicture render state for {@link QuantumCapsulePreviewScreen}. Quantizes camera, rotation,
 * Y-slice, and highlighted block ID into {@link RenderKey} so {@link Capsule3DRenderer} reuses its cached FBO texture
 * at locked 144 FPS whenever idle.
 */
public record Capsule3DRenderState(
        QuantumCapsuleSerializer.DecodedCapsule capsule,
        int payloadHash,
        int rotationSteps,
        int maxSliceY,
        String highlightedBlockId,
        float yaw,
        float pitch,
        float panBlocksX,
        float panBlocksY,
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
            int payloadHash,
            int rotationSteps,
            int maxSliceY,
            String highlightedBlockId,
            int yawQuant,
            int pitchQuant,
            int panXQuant,
            int panYQuant,
            int scaleQuant,
            int width,
            int height) {}

    public Capsule3DRenderState(
            QuantumCapsuleSerializer.DecodedCapsule capsule,
            int payloadHash,
            int rotationSteps,
            int maxSliceY,
            String highlightedBlockId,
            float yaw,
            float pitch,
            float panBlocksX,
            float panBlocksY,
            int x0,
            int y0,
            int x1,
            int y1,
            float scale,
            @Nullable ScreenRectangle scissorArea) {
        this(
                capsule,
                payloadHash,
                rotationSteps,
                maxSliceY,
                highlightedBlockId == null ? "" : highlightedBlockId,
                yaw,
                pitch,
                panBlocksX,
                panBlocksY,
                x0,
                y0,
                x1,
                y1,
                scale,
                new RenderKey(
                        payloadHash,
                        rotationSteps,
                        maxSliceY,
                        highlightedBlockId == null ? "" : highlightedBlockId,
                        Math.round(yaw * 100.0f),
                        Math.round(pitch * 100.0f),
                        Math.round(panBlocksX * 200.0f),
                        Math.round(panBlocksY * 200.0f),
                        Math.round(scale * 100.0f),
                        Math.max(1, x1 - x0),
                        Math.max(1, y1 - y0)),
                scissorArea,
                PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea));
    }
}
