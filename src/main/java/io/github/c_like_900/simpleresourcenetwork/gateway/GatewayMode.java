package io.github.c_like_900.simpleresourcenetwork.gateway;

import net.minecraft.util.StringRepresentable;

/** Operating mode for a Network Gateway: either exposing network stock for extraction or accepting insertions. */
public enum GatewayMode implements StringRepresentable {
    EXTRACT("extract"),
    INSERT("insert");

    private final String serializedName;

    GatewayMode(String serializedName) {
        this.serializedName = serializedName;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public GatewayMode toggled() {
        return this == EXTRACT ? INSERT : EXTRACT;
    }
}
