package dev.dov.hack.champ.client.modules.impl.world;

import java.util.ArrayList;
import java.util.List;

/** Enumerates face-connected floor cells along the heading, including at diagonal corners. */
final class BridgePath {
    record Cell(int x, int z) {}

    static List<Cell> trace(double x, double z, double yaw, int distance) {
        double angle = Math.toRadians(yaw);
        double dx = -Math.sin(angle);
        double dz = Math.cos(angle);
        int column = (int) Math.floor(x);
        int row = (int) Math.floor(z);
        int stepX = Double.compare(dx, 0);
        int stepZ = Double.compare(dz, 0);
        double strideX = Math.abs(dx) < 1e-10 ? Double.POSITIVE_INFINITY : 1 / Math.abs(dx);
        double strideZ = Math.abs(dz) < 1e-10 ? Double.POSITIVE_INFINITY : 1 / Math.abs(dz);
        double crossX = Double.isInfinite(strideX) ? strideX : (stepX > 0 ? column + 1 - x : x - column) * strideX;
        double crossZ = Double.isInfinite(strideZ) ? strideZ : (stepZ > 0 ? row + 1 - z : z - row) * strideZ;
        var path = new ArrayList<Cell>();
        path.add(new Cell(column, row));
        while (distance > 0 && Math.min(crossX, crossZ) <= distance) {
            if (crossX <= crossZ) {
                column += stepX;
                crossX += strideX;
            } else {
                row += stepZ;
                crossZ += strideZ;
            }
            path.add(new Cell(column, row));
        }
        return path;
    }
}
