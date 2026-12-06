package dev.dov.hack.champ.client.modules.impl.render;

import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.settings.*;
import net.minecraft.client.gui.DrawContext;
public final class Crosshair extends Module {
    public Crosshair() {
        super(new ModuleInfo("Custom Crosshair", "Draw a configurable crosshair at the center of the screen.", ModuleCategory.RENDER));
    }

    private final ColorSetting color = new ColorSetting("Color", 180, 145, 255, 255);
    private final IntSetting length = new IntSetting("Length", 5, 1, 16, " px");
    private final IntSetting gap = new IntSetting("Gap", 2, 0, 12, " px");
    private final BooleanSetting dot = new BooleanSetting("Center Dot", true);
    public void draw(DrawContext context) {
        int x = context.getScaledWindowWidth() / 2, y = context.getScaledWindowHeight() / 2;
        int g = gap.getValue(), l = length.getValue(), c = color.getArgb();
        context.fill(x-g-l, y, x-g, y+1, c);
        context.fill(x+g+1, y, x+g+l+1, y+1, c);
        context.fill(x, y-g-l, x+1, y-g, c);
        context.fill(x, y+g+1, x+1, y+g+l+1, c);
        if (dot.getValue()) context.fill(x,y,x+1,y+1,c);
    }
}
