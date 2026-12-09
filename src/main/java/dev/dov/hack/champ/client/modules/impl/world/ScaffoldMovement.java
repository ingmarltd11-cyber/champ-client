package dev.dov.hack.champ.client.modules.impl.world;

import dev.dov.hack.champ.client.MinecraftAccess;
import dev.dov.hack.champ.client.event.input.PlayerInputEvent;
import dev.dov.hack.champ.client.settings.BooleanSetting;
import dev.dov.hack.champ.client.settings.ChoiceSetting;
import dev.dov.hack.champ.client.settings.FloatSetting;
import dev.dov.hack.champ.client.settings.IntSetting;
import dev.dov.hack.champ.client.settings.Setting;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

final class ScaffoldMovement implements MinecraftAccess {
    private final ChoiceSetting ledge = new ChoiceSetting("Ledge Action", "Jump", "Jump", "Sneak", "Stop Input", "Backwards");
    private final IntSetting reserve = new IntSetting("Sneak Below Block Count", 3, 0, 10);
    private final BooleanSetting eagle = new BooleanSetting("Eagle", false);
    private final BooleanSetting headHitter = new BooleanSetting("Head Hitter", false);
    private final ChoiceSetting sprint = new ChoiceSetting("Sprint Control", "Keep", "Keep", "Sprint", "Walk");
    private final BooleanSetting limit = new BooleanSetting("Limit Speed", false);
    private final FloatSetting speed = new FloatSetting("Speed Limit", 0.11f, 0.01f, 0.4f, 0.01f);

    void addSettings(List<Setting> settings, Predicate<Object> visible, ChoiceSetting technique) {
        for (Setting setting : List.of(ledge, reserve, eagle, headHitter, sprint, limit, speed)) {
            setting.tooltip("Blatant");
            setting.setVisibilityPredicate(visible);
            settings.add(setting);
        }
        for (Setting setting : List.of(ledge, reserve)) {
            setting.setVisibilityPredicate(v -> visible.test(v) && technique.isSelected("GodBridge"));
        }
        speed.setVisibilityPredicate(v -> visible.test(v) && limit.getValue());
    }

    void input(PlayerInputEvent input, boolean godBridge) {
        var player = CLIENT.player;
        var velocity = player.getVelocity();
        if (sprint.isSelected("Walk")) input.sprint = false;
        if (sprint.isSelected("Sprint") && input.forward) input.sprint = true;
        double horizontal = Math.sqrt(velocity.horizontalLengthSquared());
        if (limit.getValue() && horizontal > speed.getValue()) {
            double ratio = speed.getValue() / horizontal;
            player.setVelocity(velocity.x * ratio, velocity.y, velocity.z * ratio);
        }
        if (!player.isOnGround() || horizontal < 0.001) return;
        if (headHitter.getValue() && !CLIENT.world.getBlockState(player.getBlockPos().up(2)).isReplaceable()) input.jump = true;
        var next = player.getEntityPos().add(velocity.x * 2, -0.05, velocity.z * 2);
        if (!CLIENT.world.getBlockState(BlockPos.ofFloored(next)).isReplaceable()) return;
        if (!godBridge) {
            if (eagle.getValue()) input.sneak = true;
            return;
        }
        int count = 0;
        for (int i = 0; i < 9; i++) {
            var stack = player.getInventory().getStack(i);
            if (Scaffold.isAllowedStack(stack)) count += stack.getCount();
        }
        if (count < reserve.getValue() || ledge.isSelected("Sneak")) input.sneak = true;
        else if (ledge.isSelected("Jump")) input.jump = true;
        else {
            input.forward = input.left = input.right = false;
            input.backward = ledge.isSelected("Backwards");
        }
    }
}
