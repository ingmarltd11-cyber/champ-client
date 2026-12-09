package dev.dov.hack.champ.client.modules.impl.world;

import dev.dov.hack.champ.client.MinecraftAccess;
import dev.dov.hack.champ.client.event.input.PlayerInputEvent;
import dev.dov.hack.champ.client.settings.BooleanSetting;
import dev.dov.hack.champ.client.settings.ChoiceSetting;
import dev.dov.hack.champ.client.settings.IntSetting;
import dev.dov.hack.champ.client.settings.Setting;
import java.util.List;
import java.util.function.Predicate;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

final class BlatantScaffold implements MinecraftAccess {
    private final ChoiceSetting technique = new ChoiceSetting("Technique", "Normal", "Normal", "Expand", "Breezily", "GodBridge");
    private final IntSetting expand = new IntSetting("Expand Length", 4, 1, 10, " blocks");
    private final IntSetting minDelay = new IntSetting("Minimum Place Delay", 0, 0, 40, " ticks");
    private final IntSetting maxDelay = new IntSetting("Maximum Place Delay", 0, 0, 40, " ticks");
    private final BooleanSetting sameY = new BooleanSetting("Same Y", false);
    private final BooleanSetting down = new BooleanSetting("Build Down While Sneaking", false);
    private final BooleanSetting ceiling = new BooleanSetting("Build Ceiling", false);
    private final BooleanSetting autoBlock = new BooleanSetting("Auto Block", true);
    private final ChoiceSetting tower = new ChoiceSetting("Tower", "None", "None", "Jump", "Pulldown");
    private final ScaffoldMovement movement = new ScaffoldMovement();
    private ClientPlayerEntity tracked;
    private int startY;
    private int nextPlace;
    private boolean strafeLeft;

    void addSettings(List<Setting> settings, Predicate<Object> visible) {
        for (Setting setting : List.of(technique, expand, minDelay, maxDelay, sameY, down, ceiling, autoBlock, tower)) {
            setting.setVisibilityPredicate(visible);
            setting.tooltip("Blatant");
            settings.add(setting);
        }
        movement.addSettings(settings, visible, technique);
        expand.setVisibilityPredicate(v -> visible.test(v) && technique.isSelected("Expand"));
    }

    void reset() {
        tracked = null;
        nextPlace = 0;
        strafeLeft = false;
    }

    void input(PlayerInputEvent input) {
        var player = CLIENT.player;
        if (player == null || CLIENT.world == null || CLIENT.currentScreen != null || player.isSpectator()) return;
        movement.input(input, technique.isSelected("GodBridge"));
        if (technique.isSelected("Breezily") && input.forward && !input.sneak) {
            var facing = player.getHorizontalFacing();
            double across = facing.getOffsetZ() * (MathHelper.fractionalPart(player.getX()) - 0.5)
                    - facing.getOffsetX() * (MathHelper.fractionalPart(player.getZ()) - 0.5);
            if (across > 0.05) strafeLeft = false;
            if (across < -0.05) strafeLeft = true;
            input.left = strafeLeft;
            input.right = !strafeLeft;
        }
        if (down.getValue() && input.sneak && !CLIENT.world.getBlockState(player.getBlockPos().down(2)).isReplaceable()) {
            input.sneak = false;
        }
    }

    void tick() {
        var player = CLIENT.player;
        if (player == null || CLIENT.world == null || CLIENT.currentScreen != null || player.isSpectator()
                || player.hasVehicle() || player.isGliding() || player.getAbilities().flying) {
            reset();
            return;
        }
        int floor = MathHelper.floor(player.getY()) - 1;
        if (tracked != player) {
            reset();
            tracked = player;
            startY = floor;
        }
        if (player.age < nextPlace) return;
        int slot = autoBlock.getValue() ? BridgePlacement.slot(Scaffold::isAllowedStack) : player.getInventory().getSelectedSlot();
        if (slot < 0 || !Scaffold.isAllowedStack(player.getInventory().getStack(slot))) return;

        boolean towering = !tower.isSelected("None") && CLIENT.options.jumpKey.isPressed();
        var velocity = player.getVelocity();
        if (towering && tower.isSelected("Pulldown") && !player.isOnGround() && velocity.y < 0.1
                && !CLIENT.world.getBlockState(player.getBlockPos().down()).isReplaceable()) {
            player.setVelocity(velocity.x, -1.0, velocity.z);
        }
        int y = sameY.getValue() && !towering ? startY : floor;
        if (down.getValue() && CLIENT.options.sneakKey.isPressed()) y--;
        var predicted = player.getEntityPos().add(velocity.x, 0, velocity.z);
        BlockPos base = BlockPos.ofFloored(predicted.x, y, predicted.z);
        if (ceiling.getValue() && !CLIENT.world.getBlockState(player.getBlockPos().down()).isReplaceable()) {
            base = base.withY(MathHelper.floor(player.getY()) + 2);
        }
        int length = technique.isSelected("Expand") ? expand.getValue() : 0;
        for (var cell : BridgePath.trace(predicted.x, predicted.z, player.getYaw(), length)) {
            var pos = new BlockPos(cell.x(), base.getY(), cell.z());
            if (!BridgePlacement.place(pos, slot)) continue;
            int low = Math.min(minDelay.getValue(), maxDelay.getValue());
            int high = Math.max(minDelay.getValue(), maxDelay.getValue());
            nextPlace = player.age + 1 + ThreadLocalRandom.current().nextInt(low, high + 1);
            return;
        }
    }
}
