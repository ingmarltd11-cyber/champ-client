package dev.dov.hack.champ.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.authlib.GameProfile;
import dev.dov.hack.champ.client.ChampClient;
import dev.dov.hack.champ.client.event.interaction.CrosshairTargetEvent;
import dev.dov.hack.champ.client.event.interaction.HandSwingEvent;
import dev.dov.hack.champ.client.event.lifecycle.PlayerTickEvent;
import dev.dov.hack.champ.client.event.movement.MovementPacketEvent;
import dev.dov.hack.champ.client.event.movement.MovementSpeedEvent;
import dev.dov.hack.champ.client.handlers.rotation.PitchLimits;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMixin extends AbstractClientPlayerEntity {
    @Unique private MovementPacketEvent champ$movementPacket;

    public ClientPlayerEntityMixin(ClientWorld world, GameProfile profile) {
        super(world, profile);
    }

    @Inject(method = "sendMovementPackets", at = @At("HEAD"), cancellable = true)
    private void beforeMovementPackets(CallbackInfo callback) {
        if (ChampClient.eventsDisabled) {
            return;
        }
        float pitch = PitchLimits.clampDegrees(getPitch());
        MovementPacketEvent.Pre event = new MovementPacketEvent.Pre(
                getX(), getY(), getZ(), isOnGround(), getYaw(), pitch);
        event.post();
        if (event.cancelled) {
            champ$movementPacket = null;
            callback.cancel();
        } else {
            champ$movementPacket = event;
        }
    }

    @Inject(method = "sendMovementPackets", at = @At("RETURN"))
    private void afterMovementPackets(CallbackInfo callback) {
        if (ChampClient.eventsDisabled) {
            return;
        }
        new MovementPacketEvent.Post(getX(), getY(), getZ(), isOnGround(), getYaw(), getPitch()).post();
        champ$movementPacket = null;
    }

    @ModifyExpressionValue(method = "sendMovementPackets", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getX()D"))
    private double usePacketX(double original) {
        if (ChampClient.eventsDisabled) {
            return original;
        }
        return champ$movementPacket != null ? champ$movementPacket.getX() : original;
    }

    @ModifyExpressionValue(method = "sendMovementPackets", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getY()D"))
    private double usePacketY(double original) {
        if (ChampClient.eventsDisabled) {
            return original;
        }
        return champ$movementPacket != null ? champ$movementPacket.getY() : original;
    }

    @ModifyExpressionValue(method = "sendMovementPackets", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getZ()D"))
    private double usePacketZ(double original) {
        if (ChampClient.eventsDisabled) {
            return original;
        }
        return champ$movementPacket != null ? champ$movementPacket.getZ() : original;
    }

    @ModifyExpressionValue(method = "sendMovementPackets", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getYaw()F"))
    private float usePacketYaw(float original) {
        if (ChampClient.eventsDisabled) {
            return original;
        }
        return champ$movementPacket != null ? (float) champ$movementPacket.getYaw() : original;
    }

    @ModifyExpressionValue(method = "sendMovementPackets", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getPitch()F"))
    private float usePacketPitch(float original) {
        if (ChampClient.eventsDisabled) {
            return original;
        }
        float pitch = champ$movementPacket != null ? (float) champ$movementPacket.getPitch() : original;
        return PitchLimits.clampDegrees(pitch);
    }

    @ModifyExpressionValue(method = "sendMovementPackets", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;isOnGround()Z"))
    private boolean usePacketOnGround(boolean original) {
        if (ChampClient.eventsDisabled) {
            return original;
        }
        return champ$movementPacket != null ? champ$movementPacket.isOnGround() : original;
    }

    @ModifyExpressionValue(method = "sendMovementPackets", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getEntityPos()Lnet/minecraft/util/math/Vec3d;"))
    private Vec3d usePacketPosition(Vec3d original) {
        if (ChampClient.eventsDisabled) {
            return original;
        }
        return champ$movementPacket != null
                ? new Vec3d(champ$movementPacket.getX(), champ$movementPacket.getY(), champ$movementPacket.getZ())
                : original;
    }

    @Inject(method = "swingHand", at = @At("HEAD"), cancellable = true)
    private void beforeHandSwing(Hand hand, CallbackInfo callback) {
        if (ChampClient.eventsDisabled) {
            return;
        }
        HandSwingEvent event = new HandSwingEvent((ClientPlayerEntity) (Object) this, hand);
        event.post();
        if (event.cancelled) {
            callback.cancel();
        }
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    public void beforePlayerTick(CallbackInfo callback) {
        if (ChampClient.eventsDisabled) {
            return;
        }
        PlayerTickEvent event = new PlayerTickEvent();
        event.post();
        if (event.cancelled) {
            callback.cancel();
        }
    }

    @ModifyExpressionValue(method = "tickMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;isBlockedFromSprinting()Z"))
    private boolean modifySprintBlocking(boolean original) {
        if (ChampClient.eventsDisabled) {
            return original;
        }
        MovementSpeedEvent event = new MovementSpeedEvent(1.0F, original, false, false);
        event.post();
        return !event.cancelled && event.isBlockedFromSprinting();
    }

    @ModifyExpressionValue(method = "applyMovementSpeedFactors", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getActiveItemSpeedMultiplier()F"))
    private float modifyActiveItemSpeed(float original) {
        if (ChampClient.eventsDisabled) {
            return original;
        }
        MovementSpeedEvent event = new MovementSpeedEvent(original, false, false, false);
        event.post();
        return event.cancelled ? 1.0F : event.getActiveItemSpeedMultiplier();
    }

    @ModifyExpressionValue(method = "applyMovementSpeedFactors", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;shouldSlowDown()Z"))
    private boolean modifySneakingSlowdown(boolean original) {
        if (ChampClient.eventsDisabled) {
            return original;
        }
        MovementSpeedEvent event = new MovementSpeedEvent(1.0F, false, original, false);
        event.post();
        return !event.cancelled && event.shouldSlowDown();
    }

    @Redirect(method = "tickMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;hasVehicle()Z", ordinal = 1))
    private boolean modifyMovementVehicleCheck(ClientPlayerEntity player) {
        if (ChampClient.eventsDisabled) {
            return player.hasVehicle();
        }
        if (player.hasVehicle()) {
            return true;
        }
        MovementSpeedEvent event = new MovementSpeedEvent(1.0F, false, false, false);
        event.post();
        return event.hasVehicle();
    }

    @Redirect(method = "applyMovementSpeedFactors", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;hasVehicle()Z"))
    private boolean modifySpeedVehicleCheck(ClientPlayerEntity player) {
        if (ChampClient.eventsDisabled) {
            return player.hasVehicle();
        }
        if (player.hasVehicle()) {
            return true;
        }
        MovementSpeedEvent event = new MovementSpeedEvent(1.0F, false, false, false);
        event.post();
        return event.hasVehicle();
    }

    @Inject(method = "getCrosshairTarget", at = @At("RETURN"), cancellable = true)
    private void updateCrosshairTarget(float tickProgress, Entity cameraEntity, CallbackInfoReturnable<HitResult> callback) {
        if (ChampClient.eventsDisabled) {
            return;
        }
        CrosshairTargetEvent event = new CrosshairTargetEvent(callback.getReturnValue());
        event.post();
        if (event.target != callback.getReturnValue()) {
            callback.setReturnValue(event.target);
        }
    }
}
