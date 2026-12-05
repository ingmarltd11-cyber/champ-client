package dev.dov.hack.champ.client.modules.impl.world;

public enum SuspiciousFeature {

    GEODE(6.0, 16),
    KELP(2.0, 6),
    BAMBOO(2.0, 6),
    BERRIES(2.0, 5),
    VINES(2.0, 6),
    DRIPSTONE(2.0, 5);

    public final double weight;

    public final int countCap;

    SuspiciousFeature(double x, int y) {
        this.weight = x;
        this.countCap = y;
    }
}
