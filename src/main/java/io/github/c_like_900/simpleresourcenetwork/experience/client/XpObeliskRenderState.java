package io.github.c_like_900.simpleresourcenetwork.experience.client;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;

public final class XpObeliskRenderState extends BlockEntityRenderState {
    public final ItemStackRenderState crystal = new ItemStackRenderState();
    public float angleY;
    public float bob;
    public float scale = 0.36f;
    public boolean luminous;
}
