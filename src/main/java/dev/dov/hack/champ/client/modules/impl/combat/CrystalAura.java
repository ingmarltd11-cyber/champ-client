package dev.dov.hack.champ.client.modules.impl.combat;

import dev.dov.hack.champ.client.event.Subscribe;
import dev.dov.hack.champ.client.event.input.MouseMovementEvent;
import dev.dov.hack.champ.client.event.lifecycle.ClientTickEvent;
import dev.dov.hack.champ.client.event.render.WorldRenderEvent;
import dev.dov.hack.champ.client.handlers.rotation.*;
import dev.dov.hack.champ.client.keyboard.InputKey;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.render.world.WorldProjection;
import dev.dov.hack.champ.client.settings.*;
import dev.dov.hack.champ.client.utils.items.InventoryItems;
import dev.dov.hack.champ.client.utils.placement.BlockPlacement;
import dev.dov.hack.champ.client.utils.targeting.ExplosionDamage;
import dev.dov.hack.champ.client.utils.targeting.TargetSelection;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.*;

public final class CrystalAura extends Module {
    private final BooleanSetting hold = new BooleanSetting("Require Hold", false);
    private final KeybindSetting key = new KeybindSetting("Hold Key", InputKey.MOUSE_4);
    private final IntSetting placeDelay = new IntSetting("Place Delay", 0, 0, 10, " ticks");
    private final IntSetting breakDelay = new IntSetting("Break Delay", 0, 0, 10, " ticks");
    private final FloatSetting minDamage = new FloatSetting("Min Damage", 4f, 0f, 20f, .5f, "");
    private final FloatSetting maxSelf = new FloatSetting("Max Self Damage", 8f, 0f, 20f, .5f, "");
    private final BooleanSetting face = new BooleanSetting("Face Place", true);
    private final KeybindSetting force = new KeybindSetting("Force Face Place", InputKey.NONE);
    private final BooleanSetting obsidian = new BooleanSetting("Auto Obsidian", true);
    private final BooleanSetting restore = new BooleanSetting("Switch Back", true);
    private final FloatSetting speed = new FloatSetting("Turn Speed", 4.5f, 1f, 10f, .5f, "");
    private final IntSetting angle = new IntSetting("View Angle", 90, 30, 180, "°");
    private final BooleanSetting pace = new BooleanSetting("Human Pace", true);
    private final BooleanSetting loot = new BooleanSetting("Protect Loot", true);
    private final BooleanSetting render = new BooleanSetting("Render", true);
    private final ColorSetting color = new ColorSetting("Render Color", 214,92,255,255);
    private final BooleanSetting silent = new BooleanSetting("Silent Rotations", false);
    private final BooleanSetting smooth = new BooleanSetting("Smooth Aim", true);
    private int placeWait, breakWait;
    private Box marker;

    public CrystalAura() {
        super(new ModuleInfo("Crystal Aura", "Place and break crystals around a combat target.", ModuleCategory.COMBAT));
        key.setVisibilityPredicate(v -> hold.getValue());
        color.setVisibilityPredicate(v -> render.getValue());
    }

    private record Shot(Vec3d aim, BlockHitResult hit, Item item, EndCrystalEntity crystal, double score) {}

    @Subscribe private void tick(ClientTickEvent event) {
        marker = null;
        if (placeWait > 0) placeWait--;
        if (breakWait > 0) breakWait--;
        Shot shot = choose();
        if (shot == null) {
            rotations().beginReturn(this);
            return;
        }
        marker = shot.crystal == null ? new Box(shot.hit.getBlockPos()) : shot.crystal.getBoundingBox();
        var visibility = silent.getValue() ? RotationVisibility.SILENT : RotationVisibility.VISIBLE;
        var transition = smooth.getValue() ? AimTransition.EASED : AimTransition.SNAP;
        var settings = RotationSettings.uniform(visibility, transition, speed.getValue() * 35);
        if (!rotations().aim(this, RotationPriority.NORMAL, shot.aim, settings)) return;
        var look = rotations().effectiveRotation();
        var direction = client.player.getRotationVector(look.pitch(), look.yaw());
        if (direction.dotProduct(shot.aim.subtract(client.player.getEyePos()).normalize()) < .998) return;
        int jitter = pace.getValue() ? ThreadLocalRandom.current().nextInt(2) : 0;
        if (shot.crystal != null) {
            client.interactionManager.attackEntity(client.player, shot.crystal);
            client.player.swingHand(Hand.MAIN_HAND);
            breakWait = 1 + breakDelay.getValue() + jitter;
        } else {
            var inv = client.player.getInventory();
            int previous = inv.getSelectedSlot();
            Hand hand = client.player.getOffHandStack().isOf(shot.item) ? Hand.OFF_HAND : Hand.MAIN_HAND;
            if (hand == Hand.MAIN_HAND && !InventoryItems.selectItemFromHotbar(shot.item)) return;
            try {
                if (client.interactionManager.interactBlock(client.player, hand, shot.hit).isAccepted()) {
                    client.player.swingHand(hand);
                    placeWait = 1 + placeDelay.getValue() + jitter;
                }
            } finally {
                if (restore.getValue()) InventoryItems.selectHotbarSlot(previous);
            }
        }
    }

    @Subscribe private void refreshAim(MouseMovementEvent.Post event) {
        if (canAim()) rotations().refreshAim(this);
        else rotations().beginReturn(this);
    }

    private boolean canAim() {
        return !isOutsideWorld() && client.currentScreen == null && client.interactionManager != null
                && client.player.isAlive() && !client.player.isSpectator() && !client.player.isUsingItem()
                && (!hold.getValue() || key.getKey().isPressed());
    }

    private Shot choose() {
        if (!canAim()) return null;
        PlayerEntity target = null;
        for (var player : client.world.getPlayers()) {
            if (player == client.player || !player.isAlive() || !TargetSelection.isValidTarget(player)
                    || player.squaredDistanceTo(client.player) > 144) continue;
            if (target == null || player.squaredDistanceTo(client.player) < target.squaredDistanceTo(client.player)) target = player;
        }
        if (target == null) return null;
        Shot best = null;
        var eye = client.player.getEyePos();
        double reach = client.player.getEntityInteractionRange();
        if (breakWait == 0) for (var crystal : client.world.getEntitiesByClass(EndCrystalEntity.class,
                client.player.getBoundingBox().expand(reach), e -> e.isAlive() && client.player.canSee(e))) {
            var aim = crystal.getBoundingBox().getCenter();
            if (eye.distanceTo(aim) > reach || !inView(aim)) continue;
            double score = score(target, crystal.getEntityPos());
            if (score > 0 && (best == null || score > best.score)) best = new Shot(aim,null,null,crystal,score);
        }
        if (best != null || placeWait > 0 || !available(Items.END_CRYSTAL)) return best;
        var origin = target.getBlockPos();
        reach = client.player.getBlockInteractionRange();
        boolean allowBase = obsidian.getValue() && available(Items.OBSIDIAN);
        for (var cursor : BlockPos.iterate(origin.add(-3,-2,-3), origin.add(3,1,3))) {
            var pos = cursor.toImmutable();
            var top = Vec3d.ofBottomCenter(pos.up());
            if (eye.distanceTo(top) > reach || !inView(top) || !client.world.isAir(pos.up())) continue;
            boolean existing = BlockPlacement.isEndCrystalBase(client.world.getBlockState(pos));
            if (!existing && (!allowBase || !BlockPlacement.isReplaceable(pos))) continue;
            if (!client.world.getOtherEntities(null, new Box(pos.up()).stretch(0,1,0)).isEmpty()) continue;
            BlockHitResult hit;
            if (existing) {
                hit = new BlockHitResult(top, Direction.UP, pos, false);
                if (!BlockPlacement.canSeeHit(eye, hit)) continue;
            } else {
                var placement = BlockPlacement.find(pos,true);
                if (placement == null) continue;
                hit = placement.hitResult();
            }
            double score = score(target, top) - (existing ? 0 : .25);
            if (score > 0 && (best == null || score > best.score))
                best = new Shot(hit.getPos(),hit,existing ? Items.END_CRYSTAL : Items.OBSIDIAN,null,score);
        }
        return best;
    }

    private double dot(Vec3d point) {
        return client.player.getRotationVector().dotProduct(point.subtract(client.player.getEyePos()).normalize());
    }
    private boolean inView(Vec3d point) { return dot(point) >= Math.cos(Math.toRadians(angle.getValue())); }
    private boolean available(Item item) {
        return client.player.getOffHandStack().isOf(item) || InventoryItems.containsItemInHotbar(i -> i == item);
    }
    private double score(PlayerEntity target, Vec3d pos) {
        boolean weakened = target.getHealth() + target.getAbsorptionAmount() <= 8;
        for (var slot : new net.minecraft.entity.EquipmentSlot[]{net.minecraft.entity.EquipmentSlot.HEAD, net.minecraft.entity.EquipmentSlot.CHEST, net.minecraft.entity.EquipmentSlot.LEGS, net.minecraft.entity.EquipmentSlot.FEET}) {
            var armor = target.getEquippedStack(slot);
            if (armor.isDamageable() && armor.getDamage() > armor.getMaxDamage() * .85) weakened = true;
        }
        float minimum = force.getKey().isPressed() || face.getValue() && weakened ? 1f : minDamage.getValue();
        float damage = ExplosionDamage.exposedCrystalDamage(target,pos);
        if (damage < minimum || Teams.nearTeammate(pos, 12)) return 0;
        float self = ExplosionDamage.exposedCrystalDamage(client.player,pos);
        if (self > maxSelf.getValue() || self >= client.player.getHealth()+client.player.getAbsorptionAmount()) return 0;
        if (loot.getValue() && !client.world.getEntitiesByClass(ItemEntity.class, Box.of(pos,12,12,12),
                item -> item.squaredDistanceTo(pos) < 36).isEmpty()) return 0;
        return damage - self * .05;
    }

    @Subscribe private void draw(WorldRenderEvent event) {
        if (marker != null && render.getValue()) WorldProjection.drawBoxOutline(event.getRenderContext().getOverlayGeometry(), marker, color.getArgb());
    }
    @Override public void onDisable() {
        marker = null;
        placeWait = breakWait = 0;
        rotations().cancel(this);
        super.onDisable();
    }
}
