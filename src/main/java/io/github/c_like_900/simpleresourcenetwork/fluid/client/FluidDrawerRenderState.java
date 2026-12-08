package io.github.c_like_900.simpleresourcenetwork.fluid.client;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.Direction;

/** Render state for FluidDrawerRenderer (Резервуар). */
public final class FluidDrawerRenderState extends BlockEntityRenderState {
    public Direction facing = Direction.NORTH;
    public boolean isLocked;
    public boolean hasFluid;
    public boolean overCapacity;
    public int fluidColor = 0xFF46B8D6;
    public String amountText = "";
    public String capacityText = "";
    public float fill;
    public final ItemStackRenderState iconRenderState = new ItemStackRenderState();
}
