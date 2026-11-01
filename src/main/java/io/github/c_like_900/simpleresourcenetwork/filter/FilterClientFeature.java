package io.github.c_like_900.simpleresourcenetwork.filter;

import io.github.c_like_900.simpleresourcenetwork.client.FilterManagerScreen;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

public final class FilterClientFeature {
    private FilterClientFeature() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(FilterFeature.FILTER_MANAGER.get(), FilterManagerScreen::new);
    }
}
