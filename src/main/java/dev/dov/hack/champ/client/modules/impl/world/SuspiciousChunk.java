package dev.dov.hack.champ.client.modules.impl.world;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map.Entry;
import net.minecraft.util.math.BlockPos;

public final class SuspiciousChunk {

    public final long chunkKey;

    public final EnumMap<SuspiciousFeature, Integer> hitCounts = new EnumMap<>(SuspiciousFeature.class);

    public final List<BlockPos> amethystCells = new ArrayList<>();

    public double score;

    double totalWeight;

    double weightedXSum;

    double weightedZSum;

    SuspiciousChunk(long x) {
        this.chunkKey = x;
    }

    void add(SuspiciousFeature suspiciousFeature, BlockPos pos) {
        this.hitCounts.merge(suspiciousFeature, 1, Integer::sum);
        this.totalWeight = this.totalWeight + suspiciousFeature.weight;
        this.weightedXSum = this.weightedXSum + (pos.getX() + 0.5) * suspiciousFeature.weight;
        this.weightedZSum = this.weightedZSum + (pos.getZ() + 0.5) * suspiciousFeature.weight;
    }

    void computeScore() {
        double value = 0.0;
        for (Entry<SuspiciousFeature, Integer> entry : this.hitCounts.entrySet()) {
            value += ((SuspiciousFeature) entry.getKey()).weight * Math.min((Integer) entry.getValue(), ((SuspiciousFeature) entry.getKey()).countCap);
        }
        this.score = value;
    }
}
