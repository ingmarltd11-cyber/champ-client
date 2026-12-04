package dev.dov.hack.champ.client.gui.dashboard;

import dev.dov.hack.champ.client.settings.Setting;

public record SettingRow(Setting setting, float x, float y, float height, int column) {
}
