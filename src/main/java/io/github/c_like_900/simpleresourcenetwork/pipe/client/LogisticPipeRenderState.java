package io.github.c_like_900.simpleresourcenetwork.pipe.client;

import io.github.c_like_900.simpleresourcenetwork.pipe.LogisticPipeBlockEntity;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;

/** Render snapshot carrying per-direction connector collar accents for LogisticPipeRenderer. */
public final class LogisticPipeRenderState extends BlockEntityRenderState {
    public final LogisticPipeBlockEntity.ArmAccent[] accents = new LogisticPipeBlockEntity.ArmAccent[6];
    public boolean hasAnyAccent;

    public LogisticPipeRenderState() {
        for (int i = 0; i < 6; i++) {
            accents[i] = LogisticPipeBlockEntity.ArmAccent.NONE;
        }
    }
}
