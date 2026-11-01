package io.github.c_like_900.simpleresourcenetwork.monitor;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;

public class MonitorRenderState extends BlockEntityRenderState {
    public boolean anchor;
    public int width = 1, height = 1;
    public int scalePercent = 100;
    public Direction facing = Direction.NORTH;
    public MonitorSnapshot snapshot = MonitorSnapshot.offline("Ожидание данных");
    public final List<ItemStackRenderState> icons = new ArrayList<>();
}
