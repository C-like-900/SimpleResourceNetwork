package io.github.c_like_900.simpleresourcenetwork.client;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.Direction;

public class StorageDrawerRenderState extends BlockEntityRenderState {
    public Direction facing = Direction.NORTH;
    public String countText = "";
    public String capacityText = "";
    public float fill;
    public boolean overCapacity;
    public boolean isLocked = false;
    public final ItemStackRenderState itemRenderState = new ItemStackRenderState();
}
