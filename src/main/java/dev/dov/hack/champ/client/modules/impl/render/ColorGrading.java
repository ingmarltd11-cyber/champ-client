package dev.dov.hack.champ.client.modules.impl.render;

import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.settings.*;

public final class ColorGrading extends Module {
    public ColorGrading() {
        super(new ModuleInfo("Color Grading", "Apply a color grade to the world before drawing the HUD.", ModuleCategory.RENDER));
    }

    private final ChoiceSetting preset = new ChoiceSetting("Preset", "Warm", "Warm", "Cool", "Vivid");
    public String effect() { return "colorgrading_" + preset.getValue().toString().toLowerCase(java.util.Locale.ROOT); }
}
