package dev.dov.hack.champ.client.modules.impl.combat;

import dev.dov.hack.champ.client.event.EventPriority;
import dev.dov.hack.champ.client.event.Subscribe;
import dev.dov.hack.champ.client.event.input.AttackKeyEvent;
import dev.dov.hack.champ.client.event.input.MouseMovementEvent;
import dev.dov.hack.champ.client.handlers.rotation.*;
import dev.dov.hack.champ.client.keyboard.InputKey;
import dev.dov.hack.champ.client.keyboard.KeybindingCache;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.settings.*;
import dev.dov.hack.champ.client.utils.targeting.*;
import java.util.Comparator;
import java.util.Locale;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;

public final class SilentAura extends Module {
    private final ChoiceSetting mode = new ChoiceSetting("Mode", "Cooldown", "CPS", "Cooldown");
    private final IntSetting minimum = new IntSetting("Minimum CPS", 8, 1, 20, " CPS");
    private final IntSetting maximum = new IntSetting("Maximum CPS", 12, 1, 20, " CPS");
    private final ChoiceSetting variation = new ChoiceSetting("Randomization", "Normal", "Normal", "Extra", "Extra Plus");
    private final ChoiceSetting rotation = new ChoiceSetting("Rotations", "Legit", "Legit", "Smooth", "Blatant", "Natural");
    private final ChoiceSetting point = new ChoiceSetting("Aim Point", "Straight", "Straight", "Closest", "Head", "Chest", "Legs", "Feet", "Crosshair");
    private final FloatSetting range = new FloatSetting("Aim Range", 3f, 1f, 6f, .1f, " blocks");
    private final BooleanSetting jitter = new BooleanSetting("Jitter", false);
    private final ChoiceSetting activation = new ChoiceSetting("Activation", "Only on Left Click", "Hold Key", "Only on Left Click", "Only on Right Click");
    private final KeybindSetting key = new KeybindSetting("Hold Key", InputKey.NONE);
    private LivingEntity target;
    private long nextClick;

    public SilentAura() {
        super(new ModuleInfo("Silent Aura", "Aim and attack while the activation input is held.", ModuleCategory.COMBAT));
    }

    @Override public void postInitialize() {
        mode.tooltip("Timing");
        minimum.tooltip("Timing");
        maximum.tooltip("Timing");
        variation.tooltip("Timing");
        minimum.setVisibilityPredicate(v -> mode.isSelected("CPS"));
        maximum.setVisibilityPredicate(v -> mode.isSelected("CPS"));
        variation.setVisibilityPredicate(v -> mode.isSelected("CPS"));
        rotation.tooltip("Aim");
        point.tooltip("Aim");
        range.tooltip("Aim");
        jitter.tooltip("Aim");
        activation.tooltip("Activation");
        key.tooltip("Activation");
        key.setVisibilityPredicate(v -> activation.isSelected("Hold Key"));
    }

    private boolean activeInput() {
        if (isOutsideWorld() || client.currentScreen != null || client.interactionManager == null
                || !client.player.isAlive() || client.player.isSpectator()) return false;
        if (activation.isSelected("Hold Key")) return key.getKey().isPressed();
        return KeybindingCache.isPressed(activation.isSelected("Only on Right Click")
                ? client.options.useKey : client.options.attackKey);
    }

    @Subscribe private void aim(MouseMovementEvent.Post event) {
        target = null;
        if (activeInput()) {
            var eyes = client.player.getEyePos();
            double radius = range.getValue();
            var candidates = client.world.getEntitiesByClass(LivingEntity.class, client.player.getBoundingBox().expand(radius),
                    entity -> entity != client.player && entity.isAlive() && TargetSelection.isValidTarget(entity)
                            && entity.getBoundingBox().squaredMagnitude(eyes) <= radius * radius && client.player.canSee(entity));
            var nearest = candidates.stream().min(Comparator.comparingDouble(entity -> entity.getBoundingBox().squaredMagnitude(eyes))).orElse(null);
            var selected = TargetSelection.resolveTarget(nearest);
            if (selected != null && candidates.contains(selected)) {
                AimTransition transition = rotation.isSelected("Blatant") ? AimTransition.SNAP
                        : rotation.isSelected("Smooth") ? AimTransition.EASED : AimTransition.NATURAL;
                float speed = rotation.isSelected("Legit") ? 90f : 220f;
                var targeting = new AimPointSettings(AimPointMode.valueOf(point.getValue().toString().toUpperCase(Locale.ROOT)),
                        100f, false, false, jitter.getValue());
                if (rotations().aim(this, RotationPriority.NORMAL, selected, targeting,
                        RotationSettings.uniform(RotationVisibility.SILENT, transition, speed))) target = selected;
            }
        }
        if (target == null) rotations().beginReturn(this);
    }

    @Subscribe(priority = EventPriority.LOWEST)
    private void attack(AttackKeyEvent event) {
        if (!activeInput() || target == null || !rotations().isOwnedBy(this) || !target.isAlive()
                || target.getEntityWorld() != client.world || !TargetSelection.isValidTarget(target) || client.player.isUsingItem()) return;
        var look = rotations().effectiveRotation();
        double reach = Math.min(range.getValue(), client.player.getEntityInteractionRange());
        EntityHitResult hit = EntityRaycasts.raycastDirection(client.player, reach, client.player.getRotationVector(look.pitch(), look.yaw()));
        if (hit == null || hit.getEntity() != target) return;
        event.setClickCount(0);
        long now = System.nanoTime();
        if (mode.isSelected("CPS")) {
            if (now - nextClick < 0 && nextClick != 0) return;
            nextClick = now + sampleInterval();
        } else if (!TriggerBot.cooldownReady(client.player, target, 1.0)) return;
        client.interactionManager.attackEntity(client.player, target);
        client.player.swingHand(Hand.MAIN_HAND);
    }

    private long sampleInterval() {
        int low = Math.min(minimum.getValue(), maximum.getValue());
        int high = Math.max(minimum.getValue(), maximum.getValue());
        float spread = variation.isSelected("Extra Plus") ? 3f : variation.isSelected("Extra") ? 2f : 1f;
        return Math.round(1_000_000_000.0 / FloatRangeSetting.sampleGaussian(low, high, spread));
    }

    @Override public void onDisable() {
        target = null;
        nextClick = 0;
        rotations().cancel(this);
        super.onDisable();
    }
}
