package dev.dov.hack.champ.client.mixin;

import dev.dov.hack.champ.client.ChampClient;
import dev.dov.hack.champ.client.modules.impl.render.Freelook;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import dev.dov.hack.champ.client.MinecraftAccess;
import dev.dov.hack.champ.client.modules.impl.render.Freecam;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow protected abstract void setPos(Vec3d position);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "clipToSpace", at = @At("HEAD"), argsOnly = true)
    private float champ$orbitDistance(float original) {
        if (ChampClient.eventsDisabled || ChampClient.ModuleManager == null) return original;
        Freelook look = (Freelook) ChampClient.ModuleManager.findFeature(Freelook.class);
        return look != null && look.isEnabled() ? look.distance() : original;
    }

    @Inject(method = "clipToSpace", at = @At("HEAD"), cancellable = true)
    private void champ$unclip(float distance, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> callback) {
        if (ChampClient.eventsDisabled || ChampClient.ModuleManager == null) return;
        Freelook look = (Freelook) ChampClient.ModuleManager.findFeature(Freelook.class);
        if (look != null && look.isEnabled() && look.throughWalls()) callback.setReturnValue(look.distance());
    }

    @ModifyArgs(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V"))
    private void champ$orbit(Args args) {
        if (ChampClient.eventsDisabled || ChampClient.ModuleManager == null) return;
        Freelook look = (Freelook) ChampClient.ModuleManager.findFeature(Freelook.class);
        if (look != null && look.isEnabled()) {
            args.set(0, look.yaw);
            args.set(1, look.pitch);
        }
    }

    @Inject(method = "update", at = @At("RETURN"), cancellable = true)
    private void onUpdateReturn(World world, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickProgress, CallbackInfo callback) {
        if (!ChampClient.eventsDisabled && world != null && focusedEntity != null
                && MinecraftAccess.CLIENT.player != null && ChampClient.ModuleManager != null) {
            Freecam freecam = (Freecam) ChampClient.ModuleManager.findFeature(Freecam.class);
            if (freecam != null && freecam.isEnabled()) {
                Vec3d position = freecam.getCameraPosition();
                if (position == null) {
                    return;
                }
                setRotation(freecam.getCameraYaw(), freecam.getCameraPitch());
                setPos(position);
            }
        }
    }
}
