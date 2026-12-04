package dev.dov.hack.champ.client.gui.dashboard;

import dev.dov.hack.champ.client.settings.Setting;
import java.util.List;

public record SettingSection(CharSequence title, List<Setting> settings) {
}
