package dev.dov.hack.champ.client.modules.impl.render;

import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.settings.*;

public final class Aspect extends Module {
    public Aspect() {
        super(new ModuleInfo("Aspect Ratio", "Set the horizontal aspect ratio of the world.", ModuleCategory.RENDER));
    }

    private final FloatSetting ratio = new FloatSetting("Ratio", 1.33f, .75f, 3f, .01f, "");
    public float ratio() { return ratio.getValue(); }
}
