package dev.dov.hack.champ.client.handlers.rotation;

import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.utils.Rotation;
import net.minecraft.entity.LivingEntity;

public record RotationState(Rotation playerRotation, Rotation currentRotation, Rotation previousRotation, boolean active, Module owner, LivingEntity target, AimState state) {
}
