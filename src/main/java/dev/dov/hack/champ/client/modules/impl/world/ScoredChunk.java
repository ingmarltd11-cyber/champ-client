package dev.dov.hack.champ.client.modules.impl.world;

public record ScoredChunk(long packedChunkKey, double suspicionScore) {

    public long chunkKey() {
        return this.packedChunkKey;
    }

    public double score() {
        return this.suspicionScore;
    }
}
