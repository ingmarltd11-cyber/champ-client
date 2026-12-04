package dev.dov.hack.champ.client.modules.impl.world;

import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.utils.strings.SegmentedText;

public class NoBreakDelay extends Module {
    public NoBreakDelay() {
        super(new ModuleInfo(dev.dov.hack.champ.client.init.CatalogText.literal("No Break Delay"), dev.dov.hack.champ.client.init.CatalogText.literal("Removes block break delay"), dev.dov.hack.champ.client.modules.ModuleCategory.WORLD));
    }

}
