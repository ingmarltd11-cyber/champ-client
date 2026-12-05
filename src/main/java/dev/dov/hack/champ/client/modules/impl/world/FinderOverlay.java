package dev.dov.hack.champ.client.modules.impl.world;

import dev.dov.hack.champ.client.event.render.WorldRenderEvent;
import dev.dov.hack.champ.client.render.world.WorldProjection;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;

final class FinderOverlay {
    private FinderOverlay() {}

    static WorldChunk loaded(ClientWorld world, int x, int z) {
        return world.getChunk(x, z, ChunkStatus.FULL, false) instanceof WorldChunk chunk ? chunk : null;
    }

    static void notify(MinecraftClient client, String title, String message) {
        SystemToast.add(client.getToastManager(), SystemToast.Type.PERIODIC_NOTIFICATION,
                Text.literal(title), Text.literal(message));
    }

    static void draw(WorldRenderEvent event, double x, double z, double size, double y, int fill, int edge) {
        var geometry = event.getRenderContext().getOverlayGeometry();
        int rgb = 0x9966ff;
        if (fill > 0) geometry.drawBox(x, y, z, size, 0.02, size, fill << 24 | rgb);
        if (edge > 0) WorldProjection.drawBoxOutline(geometry, new Box(x, y, z, x + size, y + 0.02, z + size), edge << 24 | rgb);
    }
}
