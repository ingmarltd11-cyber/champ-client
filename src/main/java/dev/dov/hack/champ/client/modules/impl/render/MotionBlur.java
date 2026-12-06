package dev.dov.hack.champ.client.modules.impl.render;

import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.settings.*;

public final class MotionBlur extends Module {
    public MotionBlur() {
        super(new ModuleInfo("Motion Blur", "Blend successive world frames.", ModuleCategory.RENDER));
    }

    private final ChoiceSetting preset = new ChoiceSetting("Preset", "Light", "Light", "Medium", "Strong");
    public String effect() { return "motionblur_" + preset.getValue().toString().toLowerCase(java.util.Locale.ROOT); }
}
