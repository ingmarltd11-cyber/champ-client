package dev.dov.hack.champ.client.settings.ui;

import dev.dov.hack.champ.client.hud.ItemHudLayout;

@FunctionalInterface
public interface SettingWidgetRenderer {
    void render(ItemHudLayout context);
}
