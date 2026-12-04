package dev.dov.hack.champ.client.handlers.rotation;

import dev.dov.hack.champ.client.modules.internals.SilentAim;

public record RotationSettings(
        RotationVisibility visibility, AimTransition transition, float maxYawStep, float maxPitchStep) {

    public RotationVisibility visibility() {
        return SilentAim.forceVisible() ? RotationVisibility.VISIBLE : visibility;
    }

    public RotationSettings {
        maxYawStep = Math.max(0.0F, maxYawStep);
        maxPitchStep = Math.max(0.0F, maxPitchStep);
    }

    
    public static RotationSettings uniform(
            RotationVisibility visibility, AimTransition transition, float maxStep) {
        return new RotationSettings(visibility, transition, maxStep, maxStep);
    }
}
