package io.github.c_like_900.simpleresourcenetwork.storage.client;

import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

public final class StorageClient {
    private StorageClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(BulkStorageFeature.MENU.get(), BulkStorageScreen::new);
    }
}
