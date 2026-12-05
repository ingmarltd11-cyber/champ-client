package dev.dov.hack.champ.client.modules.impl.world;

import java.util.List;
import java.util.Set;
import net.minecraft.util.math.BlockPos;

public record GeodeCluster(List<BlockPos> blockPositions, Set<Long> chunkKeys, double clusterScore, double centerX, double centerZ) {

    public List<BlockPos> cells() {
        return this.blockPositions;
    }

    public Set<Long> chunks() {
        return this.chunkKeys;
    }

    public double score() {
        return this.clusterScore;
    }

    public double centroidX() {
        return this.centerX;
    }

    public double centroidZ() {
        return this.centerZ;
    }
}
