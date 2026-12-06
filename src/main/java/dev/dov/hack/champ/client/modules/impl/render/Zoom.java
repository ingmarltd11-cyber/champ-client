package dev.dov.hack.champ.client.modules.impl.render;

import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.settings.*;
import dev.dov.hack.champ.client.keyboard.InputKey;
public final class Zoom extends Module {
    public Zoom() {
        super(new ModuleInfo("Zoom", "Magnify the world while holding the zoom key.", ModuleCategory.RENDER));
    }

    private final KeybindSetting key = new KeybindSetting("Zoom Key", InputKey.C);
    private final FloatSetting factor = new FloatSetting("Magnification", 4f, 1f, 16f, .25f, "x");
    private final ChoiceSetting mode = new ChoiceSetting("Mode", "Hold", "Hold", "Toggle");
    private final BooleanSetting scroll = new BooleanSetting("Scroll Zoom", true);
    private final BooleanSetting smooth = new BooleanSetting("Smooth", true);
    private final BooleanSetting sensitivity = new BooleanSetting("Lower Sensitivity", true);
    private boolean down, toggled;
    private double multiplier = 1, adjustment = 1;
    private long previousFrame;

    private boolean active() {
        boolean pressed = client.currentScreen == null && key.getKey().isPressed();
        if (pressed && !down) toggled = !toggled;
        down = pressed;
        if (client.currentScreen != null || client.player == null) toggled = false;
        return client.currentScreen == null && (mode.isSelected("Toggle") ? toggled : pressed);
    }

    public boolean scroll(double amount) {
        if (!scroll.getValue() || !active()) return false;
        adjustment = Math.clamp(adjustment * Math.pow(1.2, amount), 1.0 / factor.getValue(), 32.0 / factor.getValue());
        return true;
    }

    public double sensitivityScale() {
        return sensitivity.getValue() ? 1 / multiplier : 1;
    }

    public float fov(float original) {
        boolean zooming = active();
        if (!zooming) adjustment = 1;
        double goal = zooming ? factor.getValue() * adjustment : 1;
        long now = System.nanoTime();
        double dt = previousFrame == 0 ? .016 : Math.min(.25, (now - previousFrame) / 1e9);
        previousFrame = now;
        multiplier = smooth.getValue() ? goal + (multiplier - goal) * Math.exp(-dt * 16) : goal;
        return (float) Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(original) / 2) / multiplier));
    }

    @Override public void onDisable() {
        toggled = down = false;
        multiplier = adjustment = 1;
        previousFrame = 0;
        super.onDisable();
    }
}
