package dev.dov.hack.champ.client.modules.impl.world;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.BlockPos.Mutable;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

public class SuspiciousChunkScanner {

    private static final int SCORE_PER_SENSITIVITY = 5;

    private static final int GEODE_RADIUS = 24;

    private final SusChunkFinder chunkFinder;

    private final Map<Long, SuspiciousChunk> chunkScans = new ConcurrentHashMap<>();

    private final Deque<Long> scanQueue = new ArrayDeque<>();

    private final Set<Long> alertedChunks = new HashSet<>();

    private volatile List<ScoredChunk> flaggedChunks = List.of();

    private volatile List<SuspiciousZone> suspiciousZones = List.of();

    private ChunkPos lastPlayerChunk;

    private int tickCounter;

    public SuspiciousChunkScanner(SusChunkFinder susChunkFinder) {
        this.chunkFinder = susChunkFinder;

    }

    public List<ScoredChunk> flags() {
        return this.flaggedChunks;
    }

    public List<SuspiciousZone> zones() {
        return this.suspiciousZones;
    }

    public int threshold() {
        return this.chunkFinder.sensitivity.getValue() * SCORE_PER_SENSITIVITY;
    }

    public void clear() {
        this.chunkScans.clear();
        this.scanQueue.clear();
        tickCounter = 0;
        this.alertedChunks.clear();
        this.flaggedChunks = List.of();
        this.suspiciousZones = List.of();
        this.lastPlayerChunk = null;
    }

    public void tick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world != null && client.player != null) {
            refillQueueIfNeeded(client);
            scanQueue(client, chunkFinder.scanSpeed.getValue(), System.nanoTime() + 2_000_000L);
            if (++tickCounter % 10 == 0) rebuild(client);
        }
    }

    private void scanQueue(MinecraftClient client, int maxScans, long deadline) {
        int scanned = 0;
        int attempts = 0;
        while (scanned < maxScans && attempts < 128 && !this.scanQueue.isEmpty() && System.nanoTime() < deadline) {
            attempts++;
            long chunkKey = this.scanQueue.pollFirst();
            WorldChunk chunk = FinderOverlay.loaded(client.world, ChunkPos.getPackedX(chunkKey), ChunkPos.getPackedZ(chunkKey));
            if (chunk != null) {
                this.chunkScans.put(chunkKey, this.scanChunk(client, chunk));
                scanned++;
            }
        }
    }

    private void refillQueueIfNeeded(MinecraftClient client) {
        ChunkPos playerChunk = client.player.getChunkPos();
        if (this.scanQueue.isEmpty() || this.lastPlayerChunk == null || Math.max(Math.abs(playerChunk.x - this.lastPlayerChunk.x), Math.abs(playerChunk.z - this.lastPlayerChunk.z)) >= 3) {
            this.lastPlayerChunk = playerChunk;
            this.scanQueue.clear();
            int radius = Math.min((Integer) client.options.getViewDistance().getValue() + 1, 16);
            ArrayList<Long> pending = new ArrayList<>();
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    long chunkKey = ChunkPos.toLong(playerChunk.x + dx, playerChunk.z + dz);
                    pending.add(chunkKey);
                }
            }
            pending.sort(Comparator.comparingDouble(chunkKey -> Math.hypot(ChunkPos.getPackedX(chunkKey) - playerChunk.x, ChunkPos.getPackedZ(chunkKey) - playerChunk.z)));
            this.scanQueue.addAll(pending);
        }
    }

    private static boolean isPlantTarget(BlockState blockState) {
        Block block = blockState.getBlock();
        return block == Blocks.KELP || block == Blocks.KELP_PLANT || block == Blocks.BAMBOO || block == Blocks.SWEET_BERRY_BUSH || block == Blocks.VINE || block == Blocks.POINTED_DRIPSTONE;
    }

    private SuspiciousChunk scanChunk(MinecraftClient client, WorldChunk chunk) {
        SuspiciousChunk suspiciousChunk = new SuspiciousChunk(chunk.getPos().toLong());
        if (this.chunkFinder.amethyst.getValue()) {
            this.detectAmethyst(client, chunk, suspiciousChunk);
        }
        this.detectGrowth(client, chunk, suspiciousChunk);
        suspiciousChunk.computeScore();

        return suspiciousChunk;
    }

    private void detectAmethyst(MinecraftClient client, WorldChunk chunk, SuspiciousChunk suspicious) {
        ChunkSection[] sections = chunk.getSectionArray();
        for (int i = 0; i < sections.length; i++) {
            int base = (chunk.getBottomSectionCoord() + i) << 4;
            if (base > 31 || base + 15 < -60 || !sections[i].hasAny(state -> state.isOf(Blocks.AMETHYST_CLUSTER))) continue;
            for (int y = Math.max(0, -60 - base); y < 16 && base + y <= 31; y++) {
                for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                    if (sections[i].getBlockState(x,y,z).isOf(Blocks.AMETHYST_CLUSTER))
                        suspicious.amethystCells.add(new BlockPos(chunk.getPos().getStartX()+x, base+y, chunk.getPos().getStartZ()+z));
                }
            }

        }
    }

    private void detectGrowth(MinecraftClient client, WorldChunk chunk, SuspiciousChunk suspicious) {
        ChunkSection[] sections = chunk.getSectionArray();
        int bottomSection = chunk.getBottomSectionCoord();
        int minSection = ChunkSectionPos.getSectionCoord(-12);
        int maxSection = ChunkSectionPos.getSectionCoord(80);
        int startX = chunk.getPos().getStartX();
        int startZ = chunk.getPos().getStartZ();
        Mutable cursor = new Mutable();
        for (int sectionIndex = 0; sectionIndex < sections.length; sectionIndex++) {
            int sectionY = bottomSection + sectionIndex;
            if (sectionY >= minSection && sectionY <= maxSection) {
                ChunkSection section = sections[sectionIndex];
                if (!section.isEmpty() && section.hasAny(SuspiciousChunkScanner::isPlantTarget)) {
                    int sectionBaseY = sectionY << 4;
                    for (int y = 0; y < 16; y++) {
                        int worldY = sectionBaseY + y;
                        if (worldY >= -12 && worldY <= 80) {
                            for (int z = 0; z < 16; z++) {
                                for (int x = 0; x < 16; x++) {
                                    BlockState state = section.getBlockState(x, y, z);
                                    if (isPlantTarget(state)) {
                                        cursor.set(startX + x, worldY, startZ + z);
                                        this.inspectPlant(client, state, cursor, suspicious);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private void inspectPlant(MinecraftClient client, BlockState state, BlockPos pos, SuspiciousChunk suspicious) {
        Block block = state.getBlock();
        if ((block == Blocks.KELP || block == Blocks.KELP_PLANT) && this.chunkFinder.kelp.getValue()) {
            BlockState above = client.world.getBlockState(pos.up());
            if (above.isOf(Blocks.KELP) || above.isOf(Blocks.KELP_PLANT)) {
                return;
            }
            int kelpHeight = columnLength(client, pos, Direction.DOWN, Blocks.KELP, Blocks.KELP_PLANT);
            boolean fullyGrown = block == Blocks.KELP && state.contains(Properties.AGE_25) && (Integer) state.get(Properties.AGE_25) == 25;
            if (fullyGrown && kelpHeight >= 8 || kelpHeight >= 14) {
                suspicious.add(SuspiciousFeature.KELP, pos);

            }
        } else if (block == Blocks.BAMBOO && this.chunkFinder.bamboo.getValue()) {
            if (client.world.getBlockState(pos.down()).isOf(Blocks.BAMBOO)) {
                return;
            }
            int bambooHeight = columnLength(client, pos, Direction.UP, Blocks.BAMBOO);
            if (bambooHeight >= 12) {
                suspicious.add(SuspiciousFeature.BAMBOO, pos);

            }
        } else if (block == Blocks.SWEET_BERRY_BUSH && this.chunkFinder.berries.getValue()) {
            if (state.contains(Properties.AGE_3) && (Integer) state.get(Properties.AGE_3) == 3) {
                suspicious.add(SuspiciousFeature.BERRIES, pos);

            }
        } else if (block == Blocks.VINE && this.chunkFinder.vines.getValue()) {
            if (client.world.getBlockState(pos.up()).isOf(Blocks.VINE)) {
                return;
            }
            int vineLength = columnLength(client, pos, Direction.DOWN, Blocks.VINE);
            if (vineLength >= 7) {
                suspicious.add(SuspiciousFeature.VINES, pos);

            }
        } else if (block == Blocks.POINTED_DRIPSTONE && this.chunkFinder.dripstone.getValue()) {
            if (client.world.getBlockState(pos.up()).isOf(Blocks.POINTED_DRIPSTONE) || !client.world.getBlockState(pos.down()).isOf(Blocks.POINTED_DRIPSTONE)) {
                return;
            }
            int dripstoneLength = columnLength(client, pos, Direction.DOWN, Blocks.POINTED_DRIPSTONE);
            if (dripstoneLength >= 5) {
                suspicious.add(SuspiciousFeature.DRIPSTONE, pos);

            }
        }
    }

    private static int columnLength(MinecraftClient client, BlockPos origin, Direction direction, Block... blocks) {
        int length = 1;
        Mutable cursor = origin.mutableCopy();
        label22: while (length < 40) {
            cursor.move(direction);
            BlockState state = client.world.getBlockState(cursor);
            for (Block candidateBlock : blocks) {
                if (state.isOf(candidateBlock)) {
                    length++;
                    continue label22;
                }
            }
            break;
        }
        return length;
    }

    private void rebuild(MinecraftClient client) {
        this.chunkScans.keySet().removeIf(chunkKey -> FinderOverlay.loaded(client.world, ChunkPos.getPackedX(chunkKey), ChunkPos.getPackedZ(chunkKey)) == null);
        int minScore = this.threshold();
        HashMap<Long, ChunkScoreAccumulator> accumulators = new HashMap<>();
        for (SuspiciousChunk chunk : this.chunkScans.values()) {
            if (chunk.score >= minScore) {
                ChunkScoreAccumulator accumulator = accumulators.computeIfAbsent(chunk.chunkKey, ChunkScoreAccumulator::new);
                accumulator.suspicionScore = Math.max(accumulator.suspicionScore, chunk.score);
                accumulator.evidenceWeight = accumulator.evidenceWeight + chunk.totalWeight;
                accumulator.weightedXSum = accumulator.weightedXSum + chunk.weightedXSum;
                accumulator.weightedZSum = accumulator.weightedZSum + chunk.weightedZSum;
            }
        }
        for (GeodeCluster geodeCluster : this.clusterGeodes()) {
            if (!(geodeCluster.score() < minScore)) {
                for (long chunkKey : geodeCluster.chunks()) {
                    ChunkScoreAccumulator accumulator = accumulators.computeIfAbsent(chunkKey, ChunkScoreAccumulator::new);
                    accumulator.suspicionScore = Math.max(accumulator.suspicionScore, geodeCluster.score());
                }
                double geodeWeight = SuspiciousFeature.GEODE.weight;
                for (BlockPos cell : geodeCluster.cells()) {
                    ChunkScoreAccumulator accumulator = accumulators.get(ChunkPos.toLong(cell.getX() >> 4, cell.getZ() >> 4));
                    if (accumulator != null) {
                        accumulator.evidenceWeight += geodeWeight;
                        accumulator.weightedXSum = accumulator.weightedXSum + (cell.getX() + 0.5) * geodeWeight;
                        accumulator.weightedZSum = accumulator.weightedZSum + (cell.getZ() + 0.5) * geodeWeight;
                    }
                }

            }
        }
        ArrayList<ScoredChunk> scored = new ArrayList<>();
        for (ChunkScoreAccumulator accumulator : accumulators.values()) {
            scored.add(new ScoredChunk(accumulator.packedChunkKey, accumulator.suspicionScore));
        }
        this.flaggedChunks = List.copyOf(scored);
        this.suspiciousZones = this.buildZones(scored, accumulators);
        this.fireAlerts(client);
    }

    private List<GeodeCluster> clusterGeodes() {
        LinkedHashSet<BlockPos> linkedHashSet = new LinkedHashSet<>();
        for (SuspiciousChunk chunk : this.chunkScans.values()) {
            linkedHashSet.addAll(chunk.amethystCells);
        }
        ArrayList<BlockPos> cells = new ArrayList<>(linkedHashSet);
        int cellCount = cells.size();
        if (cellCount == 0) {
            return List.of();
        }
        int[] parent = new int[cellCount];
        int initIndex = 0;
        while (initIndex < cellCount) {
            parent[initIndex] = initIndex++;
        }
        for (int outerIndex = 0; outerIndex < cellCount; outerIndex++) {
            BlockPos first = (BlockPos) cells.get(outerIndex);
            for (int innerIndex = outerIndex + 1; innerIndex < cellCount; innerIndex++) {
                BlockPos second = (BlockPos) cells.get(innerIndex);
                long dx = first.getX() - second.getX();
                long dz = first.getZ() - second.getZ();
                if (dx * dx + dz * dz <= GEODE_RADIUS * GEODE_RADIUS) {
                    parent[find(parent, outerIndex)] = find(parent, innerIndex);
                }
            }
        }
        HashMap<Integer, List<BlockPos>> groups = new HashMap<>();
        for (int groupIndex = 0; groupIndex < cellCount; groupIndex++) {
            groups.computeIfAbsent(find(parent, groupIndex), key -> new ArrayList<>()).add((BlockPos) cells.get(groupIndex));
        }
        List<GeodeCluster> clusters = new ArrayList<>();
        for (List<BlockPos> groupCells : groups.values()) {
            HashSet<Long> chunkKeys = new HashSet<>();
            double sumX = 0.0;
            double sumZ = 0.0;
            for (BlockPos cell : groupCells) {
                chunkKeys.add(ChunkPos.toLong(cell.getX() >> 4, cell.getZ() >> 4));
                sumX += cell.getX() + 0.5;
                sumZ += cell.getZ() + 0.5;
            }
            double geodeWeight = SuspiciousFeature.GEODE.weight * Math.min(groupCells.size(), SuspiciousFeature.GEODE.countCap);
            clusters.add(new GeodeCluster(List.copyOf(groupCells), Set.copyOf(chunkKeys), geodeWeight, sumX / groupCells.size(), sumZ / groupCells.size()));
        }
        return clusters;
    }

    private static int find(int[] parent, int node) {
        while (parent[node] != node) {
            parent[node] = parent[parent[node]];
            node = parent[node];
        }
        return node;
    }

    private List<SuspiciousZone> buildZones(List<ScoredChunk> scored, Map<Long, ChunkScoreAccumulator> accumulators) {
        int mergeRadius = Math.max(1, this.chunkFinder.mergeRadius.getValue());
        HashMap<Long, ScoredChunk> byChunk = new HashMap<>();
        for (ScoredChunk entry : scored) {
            byChunk.put(entry.chunkKey(), entry);
        }
        ArrayList<SuspiciousZone> zones = new ArrayList<>();
        HashSet<Long> visited = new HashSet<>();
        for (ScoredChunk start : scored) {
            if (visited.add(start.chunkKey())) {
                ArrayList<ScoredChunk> members = new ArrayList<>();
                ArrayDeque<ScoredChunk> queue = new ArrayDeque<>(List.of(start));
                while (!queue.isEmpty()) {
                    ScoredChunk current = (ScoredChunk) queue.poll();
                    members.add(current);
                    int centerX = ChunkPos.getPackedX(current.chunkKey());
                    int centerZ = ChunkPos.getPackedZ(current.chunkKey());
                    for (int dx = -mergeRadius; dx <= mergeRadius; dx++) {
                        for (int dz = -mergeRadius; dz <= mergeRadius; dz++) {
                            if (dx != 0 || dz != 0) {
                                ScoredChunk neighbor = (ScoredChunk) byChunk.get(ChunkPos.toLong(centerX + dx, centerZ + dz));
                                if (neighbor != null && visited.add(neighbor.chunkKey())) {
                                    queue.add(neighbor);
                                }
                            }
                        }
                    }
                }
                zones.add(this.makeZone(members, accumulators));
            }
        }
        zones.sort(Comparator.comparingDouble(SuspiciousZone::totalScore).reversed());
        return zones;
    }

    private SuspiciousZone makeZone(List<ScoredChunk> members, Map<Long, ChunkScoreAccumulator> accumulators) {
        HashSet<Long> chunkKeys = new HashSet<>();
        double totalScore = 0.0;
        double maxScore = 0.0;
        double evidenceWeight = 0.0;
        double weightedX = 0.0;
        double weightedZ = 0.0;
        double scoreWeightedX = 0.0;
        double scoreWeightedZ = 0.0;
        for (ScoredChunk chunk : members) {
            chunkKeys.add(chunk.chunkKey());
            totalScore += chunk.score();
            maxScore = Math.max(maxScore, chunk.score());
            ChunkScoreAccumulator accumulator = accumulators.get(chunk.chunkKey());
            if (accumulator != null && accumulator.evidenceWeight > 0.0) {
                evidenceWeight += accumulator.evidenceWeight;
                weightedX += accumulator.weightedXSum;
                weightedZ += accumulator.weightedZSum;
            }
            scoreWeightedX += (ChunkPos.getPackedX(chunk.chunkKey()) * 16 + 8) * chunk.score();
            scoreWeightedZ += (ChunkPos.getPackedZ(chunk.chunkKey()) * 16 + 8) * chunk.score();
        }
        double centroidX = evidenceWeight > 0.0 ? weightedX / evidenceWeight : scoreWeightedX / totalScore;
        double centroidZ = evidenceWeight > 0.0 ? weightedZ / evidenceWeight : scoreWeightedZ / totalScore;
        return new SuspiciousZone(Set.copyOf(chunkKeys), centroidX, centroidZ, totalScore, maxScore);
    }

    private void fireAlerts(MinecraftClient client) {
        for (SuspiciousZone suspiciousZone : this.suspiciousZones) {
            boolean allAlerted = true;
            for (long chunkKey : suspiciousZone.members()) {
                if (this.alertedChunks.contains(chunkKey)) {
                    allAlerted = false;
                    break;
                }
            }
            if (!allAlerted) {
                this.alertedChunks.addAll(suspiciousZone.members());
                if (!this.chunkFinder.notifications.isSelected("Off")) {
                    int zoneX = (int) Math.round(suspiciousZone.centroidX());
                    int zoneZ = (int) Math.round(suspiciousZone.centroidZ());
                    int distance = (int) Math.hypot(zoneX - client.player.getX(), zoneZ - client.player.getZ());
                    String message = "Sus zone · " + distance + "m · " + zoneX + ", " + zoneZ;
                    if (this.chunkFinder.notifications.isSelected("Toast")) {
                        FinderOverlay.notify(client, "Sus Chunk Finder", message);
                    } else if (this.chunkFinder.notifications.isSelected("Chat")) {
                        client.player.sendMessage(Text.literal("§d[Champ] §f" + message), false);
                    }
                }
            }
        }
    }

}
