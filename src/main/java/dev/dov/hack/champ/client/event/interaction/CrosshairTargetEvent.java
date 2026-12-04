package dev.dov.hack.champ.client.event.interaction;

import dev.dov.hack.champ.client.event.Event;
import net.minecraft.util.hit.HitResult;

public class CrosshairTargetEvent extends Event {
    
    public HitResult target;

    
    public CrosshairTargetEvent(HitResult target) {
        this.target = target;
    }
}
