package dev.dov.hack.champ.client.handlers.rotation;

import dev.dov.hack.champ.client.event.EventBus;
import dev.dov.hack.champ.client.event.world.EntityHitboxEvent;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.utils.Rotation;
import dev.dov.hack.champ.client.utils.targeting.AimPointMode;
import dev.dov.hack.champ.client.utils.targeting.AimPointSettings;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

public final class RotationRequest {
    private final RotationManager manager;
    private final Module owner;
    private final RotationPriority priority;
    private RotationSettings settings;
    private Rotation desiredRotation;
    private LivingEntity target;
    private int refreshedTick;
    private boolean active = true;
    private boolean returning;
    private long previousUpdateNanos;
    private float yawVelocity;
    private float pitchVelocity;
    private LivingEntity cachedTarget;
    private Vec3d cachedLocalPoint;

    RotationRequest(RotationManager manager, Module owner, RotationPriority priority) {
        this.manager = manager;
        this.owner = owner;
        this.priority = priority;
    }

    
    public boolean aim(Vec3d point, RotationSettings settings) {
        return manager.aimAt(this, point, settings);
    }

    
    public boolean aim(LivingEntity target, AimPointSettings targeting, RotationSettings settings) {
        return manager.aimAt(this, target, targeting, settings);
    }

    
    public void refresh() {
        manager.refresh(this);
    }

    
    public void release() {
        manager.release(this);
    }

    
    public boolean isActive() {
        return active && manager.isCurrent(this);
    }

    Module owner() { return owner; }
    RotationPriority priority() { return priority; }
    RotationSettings settings() { return settings; }
    Rotation desiredRotation() { return desiredRotation; }
    LivingEntity target() { return target; }
    int refreshedTick() { return refreshedTick; }
    boolean returning() { return returning; }
    void settings(RotationSettings value) { settings = value; }
    void target(Rotation rotation, LivingEntity entity) { desiredRotation = rotation; target = entity; }
    void refreshedTick(int tick) { refreshedTick = tick; }
    void returning(boolean value) { returning = value; }

    Rotation transition(Rotation current, Rotation desired, RotationSettings settings, float elapsedSeconds) {
        return switch (settings.transition()) {
            case SNAP -> desired;
            case EASED -> eased(current, desired, settings.maxYawStep(), settings.maxPitchStep(), elapsedSeconds);
            case NATURAL -> natural(current, desired, settings.maxYawStep(), settings.maxPitchStep(), elapsedSeconds);
        };
    }

    float elapsedSeconds(long now) {
        if (previousUpdateNanos == 0L) {
            previousUpdateNanos = now;
            return 0.016666668F;
        }
        float elapsed = Math.clamp((float) (now - previousUpdateNanos) / 1.0E9F, 0.001F, 0.1F);
        previousUpdateNanos = now;
        return elapsed;
    }

    void resetClock() { previousUpdateNanos = 0L; }

    void invalidate() {
        active = false;
        returning = false;
        previousUpdateNanos = 0L;
        yawVelocity = 0.0F;
        pitchVelocity = 0.0F;
        cachedTarget = null;
        cachedLocalPoint = null;
    }

    Optional<Vec3d> targetPoint(LivingEntity entity, AimPointSettings targeting, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (entity == null || client.player == null || client.world == null) return Optional.empty();
        Box box = interpolatedHitbox(entity, tickDelta);
        Vec3d center = box.getCenter();
        Vec3d selected = switch (targeting.mode()) {
            case STRAIGHT -> new Vec3d(center.x, box.maxY - 0.1, center.z);
            case CLOSEST -> {
                Vec3d eyes = client.player.getCameraPosVec(tickDelta);
                yield new Vec3d(MathHelper.clamp(eyes.x, box.minX, box.maxX), MathHelper.clamp(eyes.y, box.minY, box.maxY), MathHelper.clamp(eyes.z, box.minZ, box.maxZ));
            }
            case RANDOM -> RotationMath.randomPoint(box);
            case CENTER -> center;
            case HEAD -> new Vec3d(center.x, box.minY + box.getLengthY() * .91, center.z);
            case CHEST -> new Vec3d(center.x, box.minY + box.getLengthY() * .70, center.z);
            case LEGS -> new Vec3d(center.x, box.minY + box.getLengthY() * .30, center.z);
            case FEET -> new Vec3d(center.x, box.minY + box.getLengthY() * .06, center.z);
            case CROSSHAIR -> nearestToSightline(box, client.player.getCameraPosVec(tickDelta),
                    client.player.getRotationVector(client.player.getPitch(), client.player.getYaw()));
        };
        boolean precise = switch (targeting.mode()) {
            case HEAD, CHEST, LEGS, FEET, CROSSHAIR -> true;
            default -> false;
        };
        if (!precise && targeting.randomize()) selected = randomizePoint(selected, box, targeting.mode());
        Vec3d preferred = precise ? selected : center.lerp(selected, (double) targeting.pointWeight() / 100.0);
        if (targeting.jitter()) {
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            preferred = new Vec3d(
                    MathHelper.clamp(preferred.x + rng.nextDouble(-0.035, 0.035), box.minX, box.maxX),
                    MathHelper.clamp(preferred.y + rng.nextDouble(-0.035, 0.035), box.minY, box.maxY),
                    MathHelper.clamp(preferred.z + rng.nextDouble(-0.035, 0.035), box.minZ, box.maxZ));
        }
        if (visible(preferred, tickDelta)) {
            cachedTarget = null;
            cachedLocalPoint = null;
            return Optional.of(preferred);
        }
        if (cachedTarget == entity && cachedLocalPoint != null) {
            Vec3d previous = cachedLocalPoint.add(box.minX, box.minY, box.minZ);
            if (containsInclusive(previous, box) && visible(previous, tickDelta)) return Optional.of(previous);
        }
        Vec3d alternative = closestVisibleGridPoint(box, preferred, tickDelta);
        if (alternative != null) {
            cachedTarget = entity;
            cachedLocalPoint = alternative.subtract(box.minX, box.minY, box.minZ);
            return Optional.of(alternative);
        }
        cachedTarget = null;
        cachedLocalPoint = null;
        return targeting.allowOccluded() ? Optional.of(preferred) : Optional.empty();
    }

    private static Vec3d nearestToSightline(Box box, Vec3d eye, Vec3d direction) {
        double far = eye.distanceTo(box.getCenter()) + box.getLengthX() + box.getLengthY() + box.getLengthZ();
        Optional<Vec3d> hit = box.raycast(eye, eye.add(direction.multiply(far)));
        if (hit.isPresent()) return hit.get();
        // Distance squared to a box is convex along a ray. Bisect its derivative.
        double low = 0, high = far;
        for (int step = 0; step < 26; step++) {
            double mid = (low + high) * .5;
            Vec3d ray = eye.add(direction.multiply(mid));
            if (ray.subtract(clampPoint(box, ray)).dotProduct(direction) < 0) low = mid;
            else high = mid;
        }
        return clampPoint(box, eye.add(direction.multiply((low + high) * .5)));
    }

    private static Vec3d clampPoint(Box box, Vec3d point) {
        return new Vec3d(MathHelper.clamp(point.x, box.minX, box.maxX),
                MathHelper.clamp(point.y, box.minY, box.maxY), MathHelper.clamp(point.z, box.minZ, box.maxZ));
    }

    private static Box interpolatedHitbox(LivingEntity entity, float tickDelta) {
        EntityHitboxEvent event = new EntityHitboxEvent(entity, entity.getBoundingBox().expand(entity.getTargetingMargin()));
        EventBus.post(event);
        Vec3d interpolated = entity.getLerpedPos(tickDelta);
        return event.getBoundingBox().offset(interpolated.x - entity.getX(), interpolated.y - entity.getY(), interpolated.z - entity.getZ());
    }

    private static Rotation eased(Rotation current, Rotation desired, float yawSpeed, float pitchSpeed, float elapsed) {
        float yaw = MathHelper.wrapDegrees(desired.yaw() - current.yaw());
        float pitch = desired.pitch() - current.pitch();
        float yawStep = Math.min(Math.abs(yaw), Math.max(yawSpeed * elapsed * 0.2F, Math.abs(yaw) * (1.0F - (float) Math.exp(-yawSpeed * elapsed * 0.1F))));
        float pitchStep = Math.min(Math.abs(pitch), Math.max(pitchSpeed * elapsed * 0.2F, Math.abs(pitch) * (1.0F - (float) Math.exp(-pitchSpeed * elapsed * 0.1F))));
        return new Rotation(current.yaw() + Math.signum(yaw) * yawStep, current.pitch() + Math.signum(pitch) * pitchStep);
    }

    private Rotation natural(Rotation current, Rotation desired, float yawSpeed, float pitchSpeed, float elapsed) {
        elapsed = MathHelper.clamp(elapsed, 0.001F, 0.1F);
        float yaw = MathHelper.wrapDegrees(desired.yaw() - current.yaw());
        float pitch = desired.pitch() - current.pitch();
        yawVelocity = RotationMath.smoothVelocity(yawVelocity, yaw, yawSpeed, elapsed);
        pitchVelocity = RotationMath.smoothVelocity(pitchVelocity, pitch, pitchSpeed, elapsed);
        return new Rotation(current.yaw() + yawVelocity * elapsed, current.pitch() + pitchVelocity * elapsed);
    }

    private static Vec3d randomizePoint(Vec3d point, Box box, AimPointMode mode) {
        if (mode != AimPointMode.CLOSEST) return point.lerp(RotationMath.randomPoint(box), 0.5);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Vec3d offset = new Vec3d(point.x + (random.nextDouble() - 0.5) * (box.maxX - box.minX) * 0.9, point.y + (random.nextDouble() - 0.5) * (box.maxY - box.minY) * 0.9, point.z + (random.nextDouble() - 0.5) * (box.maxZ - box.minZ) * 0.9);
        return point.lerp(new Vec3d(MathHelper.clamp(offset.x, box.minX, box.maxX), MathHelper.clamp(offset.y, box.minY, box.maxY), MathHelper.clamp(offset.z, box.minZ, box.maxZ)), 0.5);
    }

    private static Vec3d closestVisibleGridPoint(Box box, Vec3d preferred, float tickDelta) {
        Vec3d closest = null;
        double distance = Double.MAX_VALUE;
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 3; z++) {
                    Vec3d point = new Vec3d(box.minX + (double) x / 2.0 * (box.maxX - box.minX), box.minY + (double) y / 4.0 * (box.maxY - box.minY), box.minZ + (double) z / 2.0 * (box.maxZ - box.minZ));
                    if (visible(point, tickDelta) && point.squaredDistanceTo(preferred) < distance) {
                        distance = point.squaredDistanceTo(preferred);
                        closest = point;
                    }
                }
            }
        }
        return closest;
    }

    private static boolean visible(Vec3d point, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) return true;
        HitResult hit = client.world.raycast(new RaycastContext(client.player.getCameraPosVec(tickDelta), point, RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, client.player));
        return hit == null || hit.getType() == HitResult.Type.MISS || hit.getPos().squaredDistanceTo(point) < 1.0E-6;
    }

    private static boolean containsInclusive(Vec3d point, Box box) {
        return point.x >= box.minX && point.x <= box.maxX && point.y >= box.minY
                && point.y <= box.maxY && point.z >= box.minZ && point.z <= box.maxZ;
    }
}
