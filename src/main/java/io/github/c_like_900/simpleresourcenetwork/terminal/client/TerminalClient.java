package io.github.c_like_900.simpleresourcenetwork.terminal.client;

import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalMenus;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

public final class TerminalClient {
    private TerminalClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(TerminalMenus.SETTINGS.get(), TerminalSettingsScreen::new);
    }
}
