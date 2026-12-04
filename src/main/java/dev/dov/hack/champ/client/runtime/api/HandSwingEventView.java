package dev.dov.hack.champ.client.runtime.api;

import dev.dov.hack.champ.client.event.interaction.HandSwingEvent;

public class HandSwingEventView extends EventView {
    private final HandSwingEvent swingEvent;

    
    public HandSwingEventView(HandSwingEvent event) {
        super(event);
        swingEvent = event;
    }

    
    public PlayerView getPlayer() { return new PlayerView(swingEvent.getPlayer()); }

    
    public String getHand() { return swingEvent.getHand().name(); }
}
