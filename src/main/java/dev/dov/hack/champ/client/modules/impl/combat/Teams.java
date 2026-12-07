package dev.dov.hack.champ.client.modules.impl.combat;

import dev.dov.hack.champ.client.ChampClient;
import dev.dov.hack.champ.client.config.NameRegistry;
import dev.dov.hack.champ.client.event.Subscribe;
import dev.dov.hack.champ.client.event.lifecycle.ClientTickEvent;
import dev.dov.hack.champ.client.keyboard.InputKey;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.internals.Targets;
import net.minecraft.util.math.Vec3d;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.settings.BooleanSetting;
import dev.dov.hack.champ.client.settings.IntSetting;
import dev.dov.hack.champ.client.settings.KeybindSetting;
import dev.dov.hack.champ.client.utils.targeting.EntityRaycasts;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;

public final class Teams extends Module {
    private final BooleanSetting scoreboard = new BooleanSetting("Server Scoreboard Teams", true);
    private final BooleanSetting nameColors = new BooleanSetting("Use Name Colors Without Scoreboard Teams", false);
    private final KeybindSetting quickKey = new KeybindSetting("Quick Team", InputKey.NONE);
    private final IntSetting duration = new IntSetting("Quick Team Duration", 60, 5, 600, " seconds");
    private final Map<UUID, Long> until = new ConcurrentHashMap<>();
    private volatile ClientPlayNetworkHandler connection;
    private boolean wasPressed;

    public Teams() {
        super(new ModuleInfo("Teams", "Exclude server teammates and temporarily marked players from targeting.", ModuleCategory.COMBAT));
        quickKey.description("Look at a player and press to add them temporarily. Press again to remove the mark.");
    }

    public static boolean protects(Entity entity) {
        if (!(entity instanceof PlayerEntity player) || player == client.player || client.player == null
                || player.getEntityWorld() != client.world || ChampClient.ModuleManager == null) return false;
        Teams teams = (Teams) ChampClient.ModuleManager.findFeature(Teams.class);
        if (teams == null || !teams.isEnabled()) return false;
        if (teams.scoreboard.getValue() && client.player.isTeammate(player)) return true;
        if (teams.nameColors.getValue() && (client.player.getScoreboardTeam() == null || player.getScoreboardTeam() == null)) {
            var localColor = Targets.getNameColor(client.player);
            if (localColor != null && localColor.equals(Targets.getNameColor(player))) return true;
        }
        Long expires = teams.until.get(player.getUuid());
        return expires != null && teams.connection == client.getNetworkHandler() && expires - System.nanoTime() > 0;
    }

    public static boolean nearTeammate(Vec3d center, double radius) {
        if (client.world == null || ChampClient.ModuleManager == null) return false;
        var teams = ChampClient.ModuleManager.findFeature(Teams.class);
        if (teams == null || !teams.isEnabled()) return false;
        for (var player : client.world.getPlayers()) {
            if (player.isAlive() && !player.isSpectator() && player.squaredDistanceTo(center) <= radius * radius && protects(player)) return true;
        }
        return false;
    }

    @Subscribe
    private void tick(ClientTickEvent event) {
        var current = client.getNetworkHandler();
        if (connection != current) {
            until.clear();
            connection = current;
        }
        long now = System.nanoTime();
        until.values().removeIf(expires -> expires - now <= 0);
        boolean pressed = quickKey.getKey().isPressed();
        boolean justPressed = pressed && !wasPressed;
        wasPressed = pressed;
        if (!justPressed || current == null || isOutsideWorld() || client.currentScreen != null || !client.isWindowFocused()) return;
        var hit = EntityRaycasts.raycastView(client.player, 32, client.player.getRotationVec(1));
        if (hit == null || !(hit.getEntity() instanceof PlayerEntity player)) return;
        String name = player.getName().getString();
        if (until.remove(player.getUuid()) != null) {
            NameRegistry.postNotification(this, "Quick Team mark removed: " + name);
        } else {
            until.put(player.getUuid(), now + TimeUnit.SECONDS.toNanos(duration.getValue()));
            NameRegistry.postNotification(this, "Quick Team: " + name + " (" + duration.getValue() + "s)");
        }
    }

    @Override public void onDisable() {
        connection = null;
        until.clear();
        wasPressed = false;
        super.onDisable();
    }
}
