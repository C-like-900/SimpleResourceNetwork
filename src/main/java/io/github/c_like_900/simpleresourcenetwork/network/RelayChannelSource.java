package io.github.c_like_900.simpleresourcenetwork.network;

import net.minecraft.core.Direction;

/** A single output face can assign a data role to a directly adjacent relay. */
public interface RelayChannelSource {
    RelayChannel relayChannel();

    Direction relayOutputDirection();
}
