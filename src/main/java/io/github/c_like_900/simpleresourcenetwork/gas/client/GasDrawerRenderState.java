package io.github.c_like_900.simpleresourcenetwork.gas.client;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.core.Direction;

/** Render state for GasDrawerRenderer (Газобаллон). */
public final class GasDrawerRenderState extends BlockEntityRenderState {
    public Direction facing = Direction.NORTH;
    public boolean isLocked;
    public boolean hasGas;
    public boolean overCapacity;
    public int gasColor = 0xFF4EC79A;
    public String gasShortName = "";
    public String amountText = "";
    public String capacityText = "";
    public float fill;
}
