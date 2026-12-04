package dev.dov.hack.champ.client.config;

import dev.dov.hack.champ.client.modules.ModuleCategory;
import java.util.Objects;

public record SnapshotEntry(String id, CharSequence name, ModuleCategory moduleCategory, String keyLabel, boolean enabled, boolean pressed) {
    
    public SnapshotEntry {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(keyLabel, "keyLabel");
    }
}
