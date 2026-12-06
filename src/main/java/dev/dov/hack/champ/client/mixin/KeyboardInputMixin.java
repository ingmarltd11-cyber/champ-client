package dev.dov.hack.champ.client.mixin;

import dev.dov.hack.champ.client.ChampClient;
import dev.dov.hack.champ.client.event.input.PlayerInputEvent;
import dev.dov.hack.champ.client.modules.impl.render.Freecam;
import dev.dov.hack.champ.client.modules.impl.combat.AntiFireball;
import dev.dov.hack.champ.client.keyboard.KeybindingCache;
import dev.dov.hack.champ.client.mixin.accessor.KeyBindingAccessor;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec2f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends Input {
    @Shadow @Final private GameOptions settings;

    @Inject(method = "tick", at = @At("HEAD"))
    public void onTickHead(CallbackInfo callback) {
        if (ChampClient.eventsDisabled) {
            clearInputOverrides();
            return;
        }
        PlayerInputEvent.inputProcessed = false;
        PlayerInputEvent event = new PlayerInputEvent(
            settings.forwardKey.isPressed(), settings.backKey.isPressed(), settings.leftKey.isPressed(), settings.rightKey.isPressed(), settings.jumpKey.isPressed(), settings.sneakKey.isPressed(), settings.sprintKey.isPressed()
        );
        event.post();
        PlayerInputEvent.lastInput = event;
        PlayerInputEvent.inputProcessed = true;
        updateKeyOverride(settings.forwardKey, event.forward, event.originalInput.forward());
        updateKeyOverride(settings.backKey, event.backward, event.originalInput.backward());
        updateKeyOverride(settings.leftKey, event.left, event.originalInput.left());
        updateKeyOverride(settings.rightKey, event.right, event.originalInput.right());
        updateKeyOverride(settings.jumpKey, event.jump, event.originalInput.jump());
        updateKeyOverride(settings.sneakKey, event.sneak, event.originalInput.sneak());
        updateKeyOverride(settings.sprintKey, event.sprint, event.originalInput.sprint());
    }

    @Inject(method = "tick", at = @At("RETURN"))
    public void onTickReturn(CallbackInfo callback) {
        PlayerInputEvent event = PlayerInputEvent.lastInput;
        if (!ChampClient.eventsDisabled && event != null) {
            Freecam freecam = ChampClient.ModuleManager == null
                ? null : (Freecam) ChampClient.ModuleManager.findFeature(Freecam.class);
            if (freecam != null && freecam.isEnabled() && !event.allowMovementInFreecam) {
                playerInput = new PlayerInput(false, false, false, false, false, false, false);
                movementVector = Vec2f.ZERO;
            }
            AntiFireball antiFireball = ChampClient.ModuleManager == null ? null
                    : (AntiFireball) ChampClient.ModuleManager.findFeature(AntiFireball.class);
            if (antiFireball != null && antiFireball.isEnabled() && antiFireball.prepareStrike()) {
                playerInput = new PlayerInput(false, false, false, false, playerInput.jump(), playerInput.sneak(), false);
                movementVector = Vec2f.ZERO;
            }
        }
    }

    @Unique
    private void updateKeyOverride(KeyBinding binding, boolean overridden, boolean original) {
        InputUtil.Key key = ((KeyBindingAccessor) binding).getBoundKey();
        if (key != null && key.getCategory() == InputUtil.Type.KEYSYM) {
            KeybindingCache.updateOverride(key.getCode(), overridden, original);
        }
    }

    @Unique
    private void clearInputOverrides() {
        PlayerInputEvent.lastInput = null;
        PlayerInputEvent.inputProcessed = false;
        KeybindingCache.clearOverrides();
    }
}
