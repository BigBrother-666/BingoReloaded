package io.github.steaf23.bingoreloaded.lib.api;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.IntFunction;

/** Block coordinates, with Y measured at the player's feet. */
final class DeathReturnSearch {
    static final int RADIUS = 32;
    private static final int MAX_RISE = 8;
    private static final List<Offset> COLUMNS = columnsByDistance();

    enum Cell { AIR, WATER, UNSAFE_WATER, LAVA, OTHER }
    record Surface(int y, Cell liquid) {}
    record Spot(int x, int y, int z) {}

    @FunctionalInterface
    interface Landing {
        boolean safe(int x, int y, int z);
    }

    // Start at the feet or eyes, including a player swimming just above the liquid.
    static @Nullable Surface surface(int feet, int min, int max, IntFunction<Cell> column) {
        if (feet < min || feet >= max - 1) return null;
        int y = feet;
        if (!liquid(column.apply(y))) {
            if (liquid(column.apply(y + 1))) y++;
            else if (y > min && liquid(column.apply(y - 1))) y--;
            else return null;
        }
        boolean lava = column.apply(y) == Cell.LAVA;
        while (y + 1 < max) {
            Cell above = column.apply(y + 1);
            if (!liquid(above) || (above == Cell.LAVA) != lava) break;
            y++;
        }
        if (y + 2 >= max) return null;
        if (lava) return new Surface(y + 1, Cell.LAVA);
        if (column.apply(y) != Cell.WATER || column.apply(y + 1) != Cell.AIR
                || column.apply(y + 2) != Cell.AIR) return null;
        return new Surface(y + 1, Cell.WATER);
    }

    private static boolean liquid(Cell cell) {
        return cell == Cell.WATER || cell == Cell.UNSAFE_WATER || cell == Cell.LAVA;
    }

    static @Nullable Spot shore(int x, int surfaceY, int z, int max, Landing landing) {
        // Never descend into caves below the lava lake or use the Nether roof as a height map.
        int top = Math.min(surfaceY + MAX_RISE, max - 2);
        for (Offset offset : COLUMNS) {
            int px = x + offset.dx, pz = z + offset.dz;
            for (int y = surfaceY; y <= top; y++) {
                if (landing.safe(px, y, pz)) return new Spot(px, y, pz);
            }
        }
        return null;
    }

    private record Offset(int dx, int dz) {
        int distanceSquared() { return dx * dx + dz * dz; }
    }

    private static List<Offset> columnsByDistance() {
        var offsets = new ArrayList<Offset>();
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                var offset = new Offset(dx, dz);
                if (offset.distanceSquared() <= RADIUS * RADIUS) offsets.add(offset);
            }
        }
        offsets.sort(Comparator.comparingInt(Offset::distanceSquared));
        return offsets;
    }
}
