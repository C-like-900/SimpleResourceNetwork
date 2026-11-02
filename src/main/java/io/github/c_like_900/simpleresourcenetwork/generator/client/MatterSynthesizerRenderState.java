package io.github.c_like_900.simpleresourcenetwork.generator.client;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;

public final class MatterSynthesizerRenderState extends BlockEntityRenderState {
    public final ItemStackRenderState sample = new ItemStackRenderState();
    public float angleX;
    public float angleY;
    public float angleZ;
    public float bob;
    public boolean running;
}
