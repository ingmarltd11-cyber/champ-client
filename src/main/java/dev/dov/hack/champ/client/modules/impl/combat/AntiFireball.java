package dev.dov.hack.champ.client.modules.impl.combat;

import dev.dov.hack.champ.client.event.Subscribe;
import dev.dov.hack.champ.client.event.input.MouseMovementEvent;
import dev.dov.hack.champ.client.event.lifecycle.ClientTickEvent;
import dev.dov.hack.champ.client.event.movement.MovementPacketEvent;
import dev.dov.hack.champ.client.handlers.rotation.*;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.settings.*;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.projectile.FireballEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

public final class AntiFireball extends Module {
    private final FloatSetting range = new FloatSetting("Range", 5f, 1f, 12f, .1f, " blocks");
    private final IntSetting chance = new IntSetting("Roll Chance", 100, 0, 100, "%");
    private final BooleanSetting silent = new BooleanSetting("Silent Aim", false);
    private final ChoiceSetting mode = new ChoiceSetting("Aim Mode", "Fast", "Blatant", "Smooth", "Fast");
    private final IntSetting fov = new IntSetting("Max FOV", 180, 1, 360, "°");
    private final BooleanSetting shootBack = new BooleanSetting("Shoot Back at Opponent", false);
    private final Map<FireballEntity, Boolean> rolls = new WeakHashMap<>();
    private ClientWorld world;
    private FireballEntity target;
    private FireballEntity preparedStrike;

    public AntiFireball() {
        super(new ModuleInfo("Anti Fireball", "Deflect approaching fireballs within reach.", ModuleCategory.COMBAT));
    }

    private boolean ready() {
        return !isOutsideWorld() && client.currentScreen == null && client.interactionManager != null
                && client.player.isAlive() && !client.player.isSpectator();
    }

    private boolean inView(Vec3d direction) {
        return client.player.getRotationVector(client.player.getPitch(), client.player.getYaw()).dotProduct(direction.normalize())
                >= Math.cos(Math.toRadians(fov.getValue() * .5));
    }

    // Time of closest approach, in ticks. Infinity means the trajectory misses.
    private double approach(FireballEntity ball) {
        if (!ball.isAlive() || ball.getOwner() == client.player || ball.getEntityWorld() != client.world)
            return Double.POSITIVE_INFINITY;
        var center = ball.getBoundingBox().getCenter();
        var eyes = client.player.getEyePos();
        if (ball.getBoundingBox().squaredMagnitude(eyes) > range.getValue() * range.getValue()
                || !inView(center.subtract(eyes)) || !client.player.canSee(ball)) return Double.POSITIVE_INFINITY;
        var body = client.player.getBoundingBox();
        var velocity = ball.getVelocity().subtract(client.player.getVelocity());
        double speed = velocity.lengthSquared();
        if (speed < 1e-8) return Double.POSITIVE_INFINITY;
        double time = body.getCenter().subtract(center).dotProduct(velocity) / speed;
        if (time <= 0) return Double.POSITIVE_INFINITY;
        var hitZone = body.expand(ball.getWidth() * .5, ball.getHeight() * .5, ball.getWidth() * .5);
        var end = center.add(velocity.multiply(time + 1));
        return hitZone.contains(center) || hitZone.raycast(center, end).isPresent() ? time : Double.POSITIVE_INFINITY;
    }

    @Subscribe private void choose(ClientTickEvent event) {
        if (world != client.world) {
            rolls.clear();
            world = client.world;
        }
        target = null;
        preparedStrike = null;
        if (ready()) {
            double soonest = Double.POSITIVE_INFINITY;
            for (var ball : world.getEntitiesByClass(FireballEntity.class, client.player.getBoundingBox().expand(range.getValue()+1), e -> true)) {
                double time = approach(ball);
                if (!Double.isFinite(time)) continue;
                boolean accepted = rolls.computeIfAbsent(ball, ignored -> ThreadLocalRandom.current().nextInt(100) < chance.getValue());
                if (accepted && time < soonest) {
                    soonest = time;
                    target = ball;
                }
            }
        }
        if (target == null) rotations().beginReturn(this);
        else aim();
    }

    private Vec3d direction(FireballEntity ball) {
        var shooter = ball.getOwner();
        var center = ball.getBoundingBox().getCenter();
        if (shootBack.getValue() && shooter != null && shooter.isAlive() && shooter.getEntityWorld() == world) {
            var back = shooter.getEyePos().subtract(center);
            if (back.lengthSquared() > 1e-8 && inView(back)) return back.normalize();
        }
        return center.subtract(client.player.getEyePos()).normalize();
    }

    @Subscribe private void updateAim(MouseMovementEvent.Post event) {
        if (target != null && ready() && target.isAlive() && world == client.world) aim();
        else rotations().beginReturn(this);
    }

    private void aim() {
        var transition = mode.isSelected("Blatant") ? AimTransition.SNAP : AimTransition.EASED;
        var visibility = silent.getValue() ? RotationVisibility.SILENT : RotationVisibility.VISIBLE;
        rotations().aim(this, RotationPriority.HIGH, client.player.getEyePos().add(direction(target).multiply(8)),
                RotationSettings.uniform(visibility, transition, mode.isSelected("Fast") ? 720f : 150f));
    }

    private boolean withinStrikeRange() {
        if (target == null || !ready() || !rotations().isOwnedBy(this) || !Double.isFinite(approach(target))) return false;
        double reach = client.player.getEntityInteractionRange();
        return target.getBoundingBox().squaredMagnitude(client.player.getEyePos()) <= reach * reach;
    }

    public boolean prepareStrike() {
        preparedStrike = null;
        if (!withinStrikeRange()) return false;
        var look = rotations().effectiveRotation();
        if (client.player.getRotationVector(look.pitch(), look.yaw()).dotProduct(direction(target)) < .997) return false;
        preparedStrike = target;
        client.player.setSprinting(false);
        return true;
    }

    @Subscribe private void deflect(MovementPacketEvent.Post event) {
        if (preparedStrike == null || preparedStrike != target || !withinStrikeRange()) return;
        var look = rotations().serverRotation();
        if (look == null || client.player.getRotationVector(look.pitch(),look.yaw()).dotProduct(direction(target)) < .997) return;
        client.interactionManager.attackEntity(client.player, target);
        client.player.swingHand(Hand.MAIN_HAND);
        rolls.put(target, false);
        target = null;
        rotations().beginReturn(this);
    }

    @Override public void onDisable() {
        rolls.clear();
        preparedStrike = null;
        target = null;
        world = null;
        rotations().cancel(this);
        super.onDisable();
    }
}
