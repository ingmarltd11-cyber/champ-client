package dev.dov.hack.champ.client.modules.impl.world;

import dev.dov.hack.champ.client.event.Subscribe;
import dev.dov.hack.champ.client.event.lifecycle.ClientTickEvent;
import dev.dov.hack.champ.client.event.render.WorldRenderEvent;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.settings.*;
import net.minecraft.client.world.ClientWorld;

import net.minecraft.util.math.ChunkPos;

public final class SusChunkFinder extends Module {
    private ClientWorld world;
    final IntSetting sensitivity = new IntSetting("Sensitivity", 3, 1, 10);

    final BooleanSetting amethyst = new BooleanSetting("Amethyst", true);

    final BooleanSetting kelp = new BooleanSetting("Kelp", true);

    final BooleanSetting bamboo = new BooleanSetting("Bamboo", true);

    final BooleanSetting berries = new BooleanSetting("Berries", true);

    final BooleanSetting vines = new BooleanSetting("Vines", true);

    final BooleanSetting dripstone = new BooleanSetting("Dripstone", true);

    final IntSetting scanSpeed = new IntSetting("Scan Speed", 10, 2, 24);

    final IntSetting renderY = new IntSetting("Render Y", 100, -64, 320);

    final IntSetting fillOpacity = new IntSetting("Fill Opacity", 90, 0, 255);

    final BooleanSetting outline = new BooleanSetting("Outline", true);

    final IntSetting outlineOpacity = new IntSetting("Outline Opacity", 200, 0, 255);

    final BooleanSetting smartMode = new BooleanSetting("Smart Mode", true);

    final IntSetting mergeRadius = new IntSetting("Merge Radius", 3, 1, 8);

    final BooleanSetting centroidMarker = new BooleanSetting("Centroid Marker", true);

    final ChoiceSetting notifications = new ChoiceSetting("Notifications", "Toast", "Toast", "Chat", "Off");
    private final SuspiciousChunkScanner scanner = new SuspiciousChunkScanner(this);

    public SusChunkFinder() {
        super(new ModuleInfo("Sus Chunk Finder", "Marks loaded chunks with mature growth or amethyst clusters.", ModuleCategory.WORLD));
    }

    @Override public void postInitialize() {
        for (var setting : java.util.List.of(amethyst, kelp, bamboo, berries, vines, dripstone)) {
            setting.onChange(scanner::clear);
        }
        outlineOpacity.setVisibilityPredicate(v -> outline.getValue());
        centroidMarker.setVisibilityPredicate(v -> smartMode.getValue());
    }

    @Override public void onDisable() {
        scanner.clear();
        world = null;
        super.onDisable();
    }

    @Subscribe private void tick(ClientTickEvent event) {
        if (world != client.world) { scanner.clear(); world = client.world; }
        if (world != null && client.player != null) scanner.tick();
    }

    @Subscribe private void render(WorldRenderEvent event) {
        if (world == null || world != client.world) return;
        int y = renderY.getValue(), fill = fillOpacity.getValue();
        int edge = outline.getValue() ? outlineOpacity.getValue() : 0;
        if (smartMode.getValue()) {
            for (var zone : scanner.zones()) {
                if (zone.members().size() == 1) {
                    var pos = new ChunkPos(zone.members().iterator().next());
                    FinderOverlay.draw(event, pos.getStartX(), pos.getStartZ(), 16, y, fill, edge);
                } else {
                    int size = Math.min(48, 16 + (zone.members().size() - 1) * 8);
                    FinderOverlay.draw(event, zone.centroidX() - size / 2., zone.centroidZ() - size / 2., size, y, fill, edge);
                    if (centroidMarker.getValue()) FinderOverlay.draw(event, zone.centroidX()-1, zone.centroidZ()-1, 2, y+.05, 245, 255);
                }
            }
        } else {
            for (var flag : scanner.flags()) {
                var pos = new ChunkPos(flag.chunkKey());
                FinderOverlay.draw(event, pos.getStartX(), pos.getStartZ(), 16, y, fill, edge);
            }
        }
    }
}
