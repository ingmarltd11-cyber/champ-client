package dev.dov.hack.champ.client.modules.impl.movement;

import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.settings.BooleanSetting;
import dev.dov.hack.champ.client.settings.FloatSetting;
import dev.dov.hack.champ.client.settings.MultiChoiceSetting;
import dev.dov.hack.champ.client.init.CatalogText;

public class KeepSprint extends Module {
    private static final CharSequence GROUND = CatalogText.literal("Ground");
    private static final CharSequence AIR = CatalogText.literal("Air");
    public static FloatSetting speedKeptVelocity;
    private static BooleanSetting shouldSprint;
    private static MultiChoiceSetting sprintCondition;

    public KeepSprint() {
        super(new ModuleInfo(dev.dov.hack.champ.client.init.CatalogText.literal("Keep Sprint"), dev.dov.hack.champ.client.init.CatalogText.literal("Keeps you sprinting"), dev.dov.hack.champ.client.modules.ModuleCategory.MOVEMENT));
    }

    @Override
    public void postInitialize() {
        speedKeptVelocity.tooltip("Timing");
        sprintCondition.setSelected(CatalogText.literal("Air"), true);
        sprintCondition.setSelected(CatalogText.literal("Ground"), true);
    }

    public boolean shouldKeepSprinting() {
        if (!shouldSprint.getValue()) {
            return false;
        }
        return sprintCondition.isSelected(client.player.isOnGround() ? GROUND : AIR);
    }

    
    public static void appendBootstrapSettings(KeepSprint Module) {
        dev.dov.hack.champ.client.init.CatalogSettings.append(Module, KeepSprint.speedKeptVelocity);
        dev.dov.hack.champ.client.init.CatalogSettings.append(Module, KeepSprint.shouldSprint);
        dev.dov.hack.champ.client.init.CatalogSettings.append(Module, KeepSprint.sprintCondition);
    }

    
    public static void assignBootstrapSettings(KeepSprint Module, dev.dov.hack.champ.client.settings.MultiChoiceSetting preparedSprintCondition, dev.dov.hack.champ.client.settings.FloatSetting preparedSpeedKeptVelocity, dev.dov.hack.champ.client.settings.BooleanSetting preparedShouldSprint) {
        KeepSprint.sprintCondition = preparedSprintCondition;
        KeepSprint.speedKeptVelocity = preparedSpeedKeptVelocity;
        KeepSprint.shouldSprint = preparedShouldSprint;
    }
}
