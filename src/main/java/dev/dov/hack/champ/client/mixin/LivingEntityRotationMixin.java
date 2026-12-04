package dev.dov.hack.champ.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.dov.hack.champ.client.ChampClient;
import dev.dov.hack.champ.client.event.movement.RotationContext;
import dev.dov.hack.champ.client.event.movement.RotationEvent;
import dev.dov.hack.champ.client.modules.impl.render.SwingSpeed;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityRotationMixin extends Entity {
    @Unique private boolean champ$rotationOverridden;
    @Unique private float champ$savedYaw;
    @Unique private float champ$savedPitch;

    public LivingEntityRotationMixin(EntityType<?> type, World world) {
        super(type, world);
    }

    @Inject(method = "tickMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;tickMovementInput()V", shift = At.Shift.AFTER))
    private void applyMovementRotation(CallbackInfo callback) {
        if (!ChampClient.eventsDisabled && (Object) this == MinecraftClient.getInstance().player) {
            RotationEvent rotation = RotationEvent.dispatch(RotationContext.MOVEMENT, getYaw(), getPitch());
            champ$rotationOverridden = rotation.getYaw() != getYaw() || rotation.getPitch() != getPitch();
            if (champ$rotationOverridden) {
                champ$savedYaw = getYaw();
                champ$savedPitch = getPitch();
                setYaw(rotation.getYaw());
                setPitch(rotation.getPitch());
            }
        }
    }

    @Inject(method = "tickMovement", at = @At("RETURN"))
    private void restoreMovementRotation(CallbackInfo callback) {
        if (champ$rotationOverridden) {
            champ$rotationOverridden = false;
            setYaw(champ$savedYaw);
            setPitch(champ$savedPitch);
        }
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;getYaw()F", ordinal = 0))
    private float modifyFirstTickYaw(float original) {
        return champ$resolveBodyYaw(original);
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;getYaw()F", ordinal = 1))
    private float modifySecondTickYaw(float original) {
        return champ$resolveBodyYaw(original);
    }

    @ModifyExpressionValue(method = "turnHead", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;getYaw()F"))
    private float modifyHeadTurnYaw(float original) {
        return champ$resolveBodyYaw(original);
    }

    @Unique
    private float champ$resolveBodyYaw(float original) {
        return (Object) this != MinecraftClient.getInstance().player ? original
                : RotationEvent.dispatch(RotationContext.BODY, original, MinecraftClient.getInstance().player.getPitch()).getYaw();
    }

    @Inject(method = "getHandSwingDuration", at = @At("HEAD"), cancellable = true)
    private void modifyHandSwingDuration(CallbackInfoReturnable<Integer> callback) {
        if (!ChampClient.eventsDisabled && ChampClient.ModuleManager != null && (Object) this == MinecraftClient.getInstance().player) {
            SwingSpeed swing = (SwingSpeed) ChampClient.ModuleManager.findFeature(SwingSpeed.class);
            if (swing != null && swing.isEnabled()) {
                callback.setReturnValue(SwingSpeed.swingSpeed.getValue());
            }
        }
    }
}
