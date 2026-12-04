package dev.dov.hack.champ.client.modules.impl.render;

import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.settings.IntSetting;

public class SwingSpeed extends Module {
    public static IntSetting swingSpeed;

    public SwingSpeed() {
        super(new ModuleInfo(dev.dov.hack.champ.client.init.CatalogText.literal("Swing Speed"), dev.dov.hack.champ.client.init.CatalogText.literal("Increases the speed of your swing animation"), dev.dov.hack.champ.client.modules.ModuleCategory.RENDER, false));
    }

    @Override
    public void postInitialize() {
        swingSpeed.tooltip("Timing");
    }

}
