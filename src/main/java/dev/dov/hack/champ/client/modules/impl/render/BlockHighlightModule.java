package dev.dov.hack.champ.client.modules.impl.render;

import dev.dov.hack.champ.client.event.render.WorldRenderEvent;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.render.world.WorldProjection;
import dev.dov.hack.champ.client.settings.BooleanSetting;
import dev.dov.hack.champ.client.settings.ColorSetting;
import dev.dov.hack.champ.client.settings.IntSetting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;

abstract class BlockHighlightModule extends Module {
    private static final int PER_CHUNK = 256;
    private static final int DRAW_LIMIT = 1024;
    private final IntSetting range = new IntSetting("Range", 64, 16, 128, " blocks");
    private final BooleanSetting fill = new BooleanSetting("Fill", true);
    private final BooleanSetting tracers = new BooleanSetting("Tracers", false);
    private final ColorSetting color = new ColorSetting("Color", 157, 111, 255, 64);
    private final Map<ChunkPos, List<BlockPos>> matches = new HashMap<>();
    private final List<ChunkPos> order = new ArrayList<>();
    private ClientWorld world;
    private BlockPos origin;
    private ChunkPos center;
    private int previousRange, cursor;

    BlockHighlightModule(String name, String description) {
        super(new ModuleInfo(name, description, ModuleCategory.RENDER));
        fill.tooltip("Appearance");
        color.tooltip("Appearance");
        tracers.tooltip("Appearance");
    }

    abstract boolean accepts(BlockState state);
    abstract void collect(WorldChunk chunk, Nearest nearest, int minY, int maxY);

    final void clearScan() {
        matches.clear();
        order.clear();
        center = null;
        cursor = 0;
    }

    @Override public void onDisable() {
        clearScan();
        world = null;
        super.onDisable();
    }

    final void tickScan() {
        if (world != client.world) {
            clearScan();
            world = client.world;
        }
        if (world == null || client.player == null) return;
        ChunkPos current = client.player.getChunkPos();
        int distance = range.getValue();
        if (!current.equals(center) || previousRange != distance || Math.abs(client.player.getBlockY() - origin.getY()) >= 8) {
            int radius = (distance + 15) / 16;
            origin = client.player.getBlockPos();
            center = current;
            previousRange = distance;
            order.clear();
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) order.add(new ChunkPos(center.x + dx, center.z + dz));
            }
            order.sort(Comparator.comparingInt(pos -> {
                int dx = pos.x - current.x, dz = pos.z - current.z;
                return dx * dx + dz * dz;
            }));
            matches.keySet().removeIf(pos -> Math.abs(pos.x-current.x)>radius || Math.abs(pos.z-current.z)>radius);
            cursor = 0;
        }
        for (int i = 0; i < 2; i++) {
            ChunkPos pos = order.get(cursor);
            cursor = (cursor + 1) % order.size();
            if (!(world.getChunk(pos.x, pos.z, ChunkStatus.FULL, false) instanceof WorldChunk chunk)) {
                matches.remove(pos);
                continue;
            }
            var nearest = new Nearest(client.player.getEyePos(), distance);
            int y = client.player.getBlockY();
            collect(chunk, nearest, y-distance-1, y+distance+2);
            if (nearest.points.isEmpty()) matches.remove(pos);
            else matches.put(pos, nearest.points.stream().sorted(Comparator.comparingDouble(Hit::distance)).map(Hit::pos).toList());
        }
    }

    static final class Nearest {
        private final Vec3d eye;
        private final double rangeSquared;
        private final PriorityQueue<Hit> points = new PriorityQueue<>(Comparator.comparingDouble(Hit::distance).reversed());
        Nearest(Vec3d eye, int range) { this.eye = eye; rangeSquared = range * range; }
        void add(int x, int y, int z) {
            double d = eye.squaredDistanceTo(x+.5, y+.5, z+.5);
            if (d > rangeSquared) return;
            if (points.size() == PER_CHUNK) {
                if (d >= points.element().distance()) return;
                points.remove();
            }
            points.add(new Hit(new BlockPos(x,y,z), d));
        }
    }
    private record Hit(BlockPos pos, double distance) {}

    final void draw(WorldRenderEvent event) {
        if (world == null || world != client.world || client.player == null) return;
        var geometry = event.getRenderContext().getOverlayGeometry();
        var camera = dev.dov.hack.champ.client.render.bridge.MinecraftRenderState.getCamera(client).getCameraPos();
        var frustum = new Frustum(event.getViewMatrix(), event.getProjectionMatrix());
        frustum.setPosition(camera.x, camera.y, camera.z);
        int face = color.getArgb(), edge = face | 0xff000000, drawn = 0;
        int distance = range.getValue();
        Vec3d eye = client.player.getEyePos();
        for (ChunkPos chunk : order) {
            var points = matches.get(chunk);
            if (points == null || world.getChunk(chunk.x, chunk.z, ChunkStatus.FULL, false) == null) continue;
            for (BlockPos pos : points) {
                if (eye.squaredDistanceTo(pos.getX()+.5, pos.getY()+.5, pos.getZ()+.5) > distance*distance) continue;
                Box box = new Box(pos);
                if (!frustum.isVisible(box) || !accepts(world.getBlockState(pos))) continue;
                if (fill.getValue()) geometry.drawBox(box.minX, box.minY, box.minZ, 1, 1, 1, face);
                WorldProjection.drawBoxOutline(geometry, box, edge);
                if (tracers.getValue()) geometry.drawTracer(box.minX+.5, box.minY+.5, box.minZ+.5, edge);
                if (++drawn >= DRAW_LIMIT) return;
            }
        }
    }
}
