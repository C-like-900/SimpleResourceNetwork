package io.github.c_like_900.simpleresourcenetwork.spawncontrol.client;

import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnControlFeature;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client-only screen and 3D suppression-zone overlay registration for Spawn Control blocks. */
public final class SpawnControlClient {
    private static boolean eventsRegistered;

    private SpawnControlClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(SpawnControlFeature.SUPPRESSOR_MENU.get(), SpawnSuppressorScreen::new);
        event.register(SpawnControlFeature.MODULATOR_MENU.get(), SpawnerModulatorScreen::new);
        if (!eventsRegistered) {
            eventsRegistered = true;
            NeoForge.EVENT_BUS.addListener(SpawnSuppressorOverlayRenderer::onSubmitCustomGeometry);
        }
    }
}
