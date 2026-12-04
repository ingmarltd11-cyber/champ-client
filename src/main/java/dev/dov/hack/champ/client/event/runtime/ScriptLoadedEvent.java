package dev.dov.hack.champ.client.event.runtime;

import dev.dov.hack.champ.client.event.Event;
import dev.dov.hack.champ.client.runtime.ScriptFeature;

public class ScriptLoadedEvent extends Event {
    private final ScriptFeature Module;
    private final String scriptName;

    public ScriptLoadedEvent(ScriptFeature Module, String scriptName) {
        this.Module = Module;
        this.scriptName = scriptName;
    }

    public ScriptFeature getFeature() { return Module; }

    
    public String getScriptName() { return scriptName; }
}
