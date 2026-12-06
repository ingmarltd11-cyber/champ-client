package dev.dov.hack.champ.client.mixin;

import dev.dov.hack.champ.client.ChampClient;
import dev.dov.hack.champ.client.event.input.MouseMovementEvent;
import dev.dov.hack.champ.client.keyboard.KeybindingCache;
import dev.dov.hack.champ.client.render.RenderBackendManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import org.lwjgl.glfw.GLFW;
import dev.dov.hack.champ.client.modules.impl.render.Zoom;
import dev.dov.hack.champ.client.modules.impl.render.Freelook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mouse.class)
public class MouseMixin {
    @Shadow private double cursorDeltaX;
    @Shadow private double cursorDeltaY;

    @ModifyVariable(method = "onMouseButton", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private long normalizeButtonWindow(long window) {
        return champ$normalizeWindow(window);
    }

    @Inject(method = "onMouseButton", at = @At("HEAD"))
    private void cacheMouseButton(long window, MouseInput input, int action, CallbackInfo callback) {
        if (ChampClient.eventsDisabled) {
            return;
        }
        KeybindingCache.setMousePressed(input.button(), action == GLFW.GLFW_PRESS);
    }

    @ModifyVariable(method = "onCursorPos", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private long normalizeCursorWindow(long window) {
        return champ$normalizeWindow(window);
    }

    @ModifyVariable(method = "onMouseScroll", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private long normalizeScrollWindow(long window) {
        return champ$normalizeWindow(window);
    }

    @Unique
    private static long champ$normalizeWindow(long window) {
        RenderBackendManager backend = ChampClient.externalRenderer;
        return backend != null && window == backend.windowHandle()
                ? MinecraftClient.getInstance().getWindow().getHandle() : window;
    }

    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void champ$cameraScroll(long window, double horizontal, double vertical, CallbackInfo callback) {
        if (ChampClient.eventsDisabled || ChampClient.ModuleManager == null || MinecraftClient.getInstance().currentScreen != null
                || window != MinecraftClient.getInstance().getWindow().getHandle() || vertical == 0) return;
        Zoom zoom = (Zoom) ChampClient.ModuleManager.findFeature(Zoom.class);
        if (zoom != null && zoom.isEnabled() && zoom.scroll(vertical)) {
            callback.cancel();
            return;
        }
        Freelook look = (Freelook) ChampClient.ModuleManager.findFeature(Freelook.class);
        if (look != null && look.isEnabled()) {
            look.scroll(vertical);
            callback.cancel();
        }
    }

    @Inject(method = "updateMouse", at = @At("HEAD"))
    private void updateMouseDeltas(CallbackInfo callback) {
        if (ChampClient.eventsDisabled) {
            return;
        }
        MouseMovementEvent.Pre event = new MouseMovementEvent.Pre(cursorDeltaX, cursorDeltaY);
        event.post();
        Zoom zoom = ChampClient.ModuleManager == null ? null : (Zoom) ChampClient.ModuleManager.findFeature(Zoom.class);
        double scale = zoom != null && zoom.isEnabled() ? zoom.sensitivityScale() : 1;
        cursorDeltaX = event.deltaX * scale;
        cursorDeltaY = event.deltaY * scale;
    }

    @Inject(method = "updateMouse", at = @At("TAIL"), cancellable = true)
    private void afterMouseUpdate(CallbackInfo callback) {
        if (ChampClient.eventsDisabled) {
            return;
        }
        MouseMovementEvent.Post event = new MouseMovementEvent.Post(cursorDeltaX, cursorDeltaY);
        event.post();
        if (event.cancelled) {
            callback.cancel();
        }
    }
}
