package io.github.c_like_900.simpleresourcenetwork.network;

import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;

import org.jetbrains.annotations.Nullable;

/**
 * Implemented exclusively by portable field machines (Matter Projector and Spatial Quarry) that can link to a network
 * in 1 click using a Network Linker's remembered home transceiver ({@code Ctrl+RMB} on a relay).
 */
public interface IFieldWirelessMachine {
    @Nullable
    NetworkLinkData getRemoteRelay();

    void setRemoteRelay(@Nullable NetworkLinkData relay);

    default boolean hasRemoteRelay() {
        return getRemoteRelay() != null;
    }
}
