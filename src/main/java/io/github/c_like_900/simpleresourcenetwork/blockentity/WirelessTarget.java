package io.github.c_like_900.simpleresourcenetwork.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Resolved target endpoint for a wireless or dimensional transceiver link.
 */
public record WirelessTarget(Level level, BlockPos pos, boolean sameDim) {}
