package io.github.c_like_900.simpleresourcenetwork.progression;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

/** Shared controller-owned effects; consulting a cached network never loads its controller chunk. */
public final class NetworkDevelopment {
    private NetworkDevelopment() {}

    public static ControllerBlockEntity controller(ResourceNetwork network) {
        ControllerBlockEntity controller = network == null ? null : network.getController();
        if (controller == null
                || controller.isRemoved()
                || controller.getLevel() == null
                || !controller.getLevel().isLoaded(controller.getBlockPos())) {
            return null;
        }
        return controller;
    }

    public static int effect(ResourceNetwork network, DevelopmentAttribute attribute) {
        ControllerBlockEntity controller = controller(network);
        return DevelopmentConfig.effect(attribute, controller == null ? 0 : controller.getDevelopmentLevel(attribute));
    }
}
