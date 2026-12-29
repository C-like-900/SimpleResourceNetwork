package io.github.c_like_900.simpleresourcenetwork.deconstructor.client;

import io.github.c_like_900.simpleresourcenetwork.deconstructor.DeconstructorFeature;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Client-only screen registration for the Quantum Deconstructor. */
public final class DeconstructorClient {
    private DeconstructorClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(DeconstructorFeature.MENU.get(), QuantumDeconstructorScreen::new);
    }
}
