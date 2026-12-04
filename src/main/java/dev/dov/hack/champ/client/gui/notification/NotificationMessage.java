package dev.dov.hack.champ.client.gui.notification;

import dev.dov.hack.champ.client.hud.HudIcon;

public record NotificationMessage(long id, CharSequence text, HudIcon icon) {
}
