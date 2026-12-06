package dev.dov.hack.champ.client.modules.impl.render;

import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.settings.*;
import net.minecraft.client.option.Perspective;
import net.minecraft.util.math.MathHelper;
public final class Freelook extends Module {
    public Freelook() {
        super(new ModuleInfo("Freelook", "Look around independently of your movement direction.", ModuleCategory.RENDER));
    }

    private final FloatSetting distance = new FloatSetting("Distance", 4f, 1f, 24f, .5f, " blocks");
    private final BooleanSetting clip = new BooleanSetting("Through Walls", false);
    public float yaw, pitch;
    public void scroll(double amount) {
        distance.setValue((float) Math.clamp(distance.getValue() - amount, 1, 24));
    }
    public float distance() { return distance.getValue(); }
    public boolean throughWalls() { return clip.getValue(); }
    private Perspective previous;

    @Override public boolean canEnable() { return super.canEnable() && !isOutsideWorld(); }
    @Override public void onEnable() {
        super.onEnable();
        yaw = client.player.getYaw();
        pitch = client.player.getPitch();
        previous = client.options.getPerspective();
        client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
    }
    public void turn(double dx, double dy) {
        yaw += (float) dx * .15f;
        pitch = MathHelper.clamp(pitch + (float) dy * .15f, -90f, 90f);
    }
    @Override public void onDisable() {
        if (previous != null && client.options.getPerspective() == Perspective.THIRD_PERSON_BACK)
            client.options.setPerspective(previous);
        previous = null;
        super.onDisable();
    }
}
