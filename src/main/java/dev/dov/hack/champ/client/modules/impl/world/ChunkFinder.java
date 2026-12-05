package dev.dov.hack.champ.client.modules.impl.world;

import dev.dov.hack.champ.client.event.Subscribe;
import dev.dov.hack.champ.client.event.lifecycle.ClientTickEvent;
import dev.dov.hack.champ.client.event.render.WorldRenderEvent;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.settings.IntSetting;
import net.minecraft.client.world.ClientWorld;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

public final class ChunkFinder extends Module {

    private ClientWorld world;
    private final IntSetting mergeRadius = new IntSetting("Merge Radius", 4, 1, 8, " chunks");

    private final Set<Long> beehiveChunks = ConcurrentHashMap.newKeySet();

    private final Set<Long> notifiedChunks = ConcurrentHashMap.newKeySet();

    private final Map<Long, Integer> firstLoadedTicks = new ConcurrentHashMap<>();

    private volatile Set<Long> displayChunks = Set.of();

    private int scanCursor;

    private int tickCounter;

    private boolean displayDirty;

    private int lastMergeRadius;

    public ChunkFinder() {
        super(new ModuleInfo("Chunk Finder", "Marks loaded chunks containing full bee nests or beehives.", ModuleCategory.WORLD));
    }

    @Override
    public void onEnable() {
        super.onEnable();
        this.clear();
    }

    @Override
    public void onDisable() {
        super.onDisable();
        world = null;
        this.clear();
    }

    @Subscribe
    private void onTick(ClientTickEvent event) {
        if (world != client.world) { clear(); world = client.world; }
        if (client.world != null && client.player != null) {
            this.tickCounter++;
            int viewDistance = (Integer) client.options.getViewDistance().getValue();
            ChunkPos playerChunk = client.player.getChunkPos();
            int chunkDiameter = viewDistance * 2 + 1;
            int visibleChunkCount = chunkDiameter * chunkDiameter;
            if (visibleChunkCount > 0) {
                for (int scanStep = 0; scanStep < 8; scanStep++) {
                    int scanIndex = this.scanCursor % visibleChunkCount;
                    this.scanCursor = (this.scanCursor + 1) % visibleChunkCount;
                    int chunkOffsetX = scanIndex % chunkDiameter - viewDistance;
                    int chunkOffsetZ = scanIndex / chunkDiameter - viewDistance;
                    int chunkX = playerChunk.x + chunkOffsetX;
                    int chunkZ = playerChunk.z + chunkOffsetZ;
                    WorldChunk worldChunk = FinderOverlay.loaded(world, chunkX, chunkZ);
                    if (worldChunk != null) {
                        long chunkKey = ChunkPos.toLong(chunkX, chunkZ);
                        this.firstLoadedTicks.putIfAbsent(chunkKey, this.tickCounter);
                        boolean mature = this.tickCounter - this.firstLoadedTicks.get(chunkKey) >= 200;
                        if (mature && hasTargetSignal(worldChunk)) {
                            if (this.beehiveChunks.add(chunkKey)) {
                                this.displayDirty = true;
                            }
                            if (this.notifiedChunks.add(chunkKey)) {
                                this.showToast(new ChunkPos(chunkX, chunkZ));
                            }
                        } else if (this.beehiveChunks.remove(chunkKey)) {
                            this.displayDirty = true;
                        }
                    } else {
                        long key = ChunkPos.toLong(chunkX, chunkZ);
                        firstLoadedTicks.remove(key);
                        displayDirty |= beehiveChunks.remove(key);
                    }
                }
                if (this.beehiveChunks.removeIf(staleKey -> outOfRange(staleKey, playerChunk, viewDistance))) {
                    this.displayDirty = true;
                }
                this.firstLoadedTicks.keySet().removeIf(staleKey -> outOfRange(staleKey, playerChunk, viewDistance));
                if (this.displayDirty || this.mergeRadius.getValue() != this.lastMergeRadius) {
                    this.rebuildDisplay();
                }
            }
        }
    }

    private void rebuildDisplay() {
        this.displayDirty = false;
        this.lastMergeRadius = this.mergeRadius.getValue();
        HashSet<Long> candidates = new HashSet<>(this.beehiveChunks);
        if (candidates.size() < 2) {
            this.displayChunks = Set.copyOf(candidates);
        } else {
            int mergeRadiusChunks = Math.max(1, this.lastMergeRadius);
            HashSet<Long> mergedChunks = new HashSet<>();
            HashSet<Long> visited = new HashSet<>();
            for (long seedKey : candidates) {
                if (visited.add(seedKey)) {
                    ArrayList<Long> cluster = new ArrayList<>();
                    ArrayDeque<Long> pending = new ArrayDeque<>();
                    pending.add(seedKey);
                    while (!pending.isEmpty()) {
                        long currentKey = (Long) pending.poll();
                        cluster.add(currentKey);
                        int centerX = ChunkPos.getPackedX(currentKey);
                        int centerZ = ChunkPos.getPackedZ(currentKey);
                        for (int offsetX = -mergeRadiusChunks; offsetX <= mergeRadiusChunks; offsetX++) {
                            for (int offsetZ = -mergeRadiusChunks; offsetZ <= mergeRadiusChunks; offsetZ++) {
                                if (offsetX != 0 || offsetZ != 0) {
                                    long neighbourKey = ChunkPos.toLong(centerX + offsetX, centerZ + offsetZ);
                                    if (candidates.contains(neighbourKey) && visited.add(neighbourKey)) {
                                        pending.add(neighbourKey);
                                    }
                                }
                            }
                        }
                    }
                    mergedChunks.add(cluster.size() == 1 ? (Long) cluster.get(0) : middleChunk(cluster));
                }
            }
            this.displayChunks = Set.copyOf(mergedChunks);
        }
    }

    private static long middleChunk(List<Long> cluster) {
        long sumX = 0L;
        long sumZ = 0L;
        for (long chunkKey : cluster) {
            sumX += ChunkPos.getPackedX(chunkKey);
            sumZ += ChunkPos.getPackedZ(chunkKey);
        }
        int centerX = (int) Math.round((double) sumX / cluster.size());
        int centerZ = (int) Math.round((double) sumZ / cluster.size());
        return ChunkPos.toLong(centerX, centerZ);
    }

    private static boolean hasTargetSignal(WorldChunk chunk) {
        for (ChunkSection chunkSection : chunk.getSectionArray()) {
            if (chunkSection != null && !chunkSection.isEmpty() && chunkSection.hasAny(ChunkFinder::isFullHoney)) {
                for (int blockX = 0; blockX < 16; blockX++) {
                    for (int blockZ = 0; blockZ < 16; blockZ++) {
                        for (int blockY = 0; blockY < 16; blockY++) {
                            if (isFullHoney(chunkSection.getBlockState(blockX, blockY, blockZ))) {
                                return true;
                            }
                        }
                    }
                }
            }
        }
        return false;
    }

    private static boolean isFullHoney(BlockState blockState) {
        return (blockState.isOf(Blocks.BEEHIVE) || blockState.isOf(Blocks.BEE_NEST)) && blockState.contains(Properties.HONEY_LEVEL) && (Integer) blockState.get(Properties.HONEY_LEVEL) == 5;
    }

    private static boolean outOfRange(long packedChunk, ChunkPos center, int radius) {
        return Math.abs(ChunkPos.getPackedX(packedChunk) - center.x) > radius || Math.abs(ChunkPos.getPackedZ(packedChunk) - center.z) > radius;
    }

    private void showToast(ChunkPos chunkPos) {
        FinderOverlay.notify(client, "Chunk Finder", chunkPos.getCenterX() + ", " + chunkPos.getCenterZ());
    }

    @Subscribe private void render(WorldRenderEvent event) {
        if (world == null || world != client.world) return;
        for (long key : displayChunks) {
            ChunkPos pos = new ChunkPos(key);
            FinderOverlay.draw(event, pos.getStartX(), pos.getStartZ(), 16, 55, 190, 255);
        }
    }

    public Set<Long> flaggedChunks() {
        return this.displayChunks;
    }

    public void clear() {
        this.beehiveChunks.clear();
        this.notifiedChunks.clear();
        this.firstLoadedTicks.clear();
        this.displayChunks = Set.of();
        this.scanCursor = 0;
        this.tickCounter = 0;
        this.displayDirty = false;
        this.lastMergeRadius = this.mergeRadius.getValue();
    }

}
