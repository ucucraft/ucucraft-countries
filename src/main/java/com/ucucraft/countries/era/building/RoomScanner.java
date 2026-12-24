package com.ucucraft.countries.era.building;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.bukkit.Material;

/**
 * Finds the closed room around a block and counts what it holds.
 *
 * <p>The room is every open block (air, torches, carpets aside) reached from the start without
 * passing a solid one. Doors, glass and furniture are solid, so they close a room off; open
 * doorways join rooms into one building. A room that spills past {@code maxVolume} blocks is
 * taken as open to the sky or the outside. What the room holds is every open block in it plus
 * every solid block touching it: walls, floor, roof, furniture.
 */
public final class RoomScanner {

    /**
     * What one block is, as far as the scan cares. The {@code toMain} offsets point from the second
     * half of a door or bed to its first, so the block counts once whichever half touches the room.
     */
    public record Cell(Material material, boolean open, boolean full, int toMainX, int toMainY, int toMainZ) {

        public Cell(Material material, boolean open, boolean full) {
            this(material, open, full, 0, 0, 0);
        }
    }

    /** The world around the start. Kept small so tests can build rooms without a server. */
    public interface Grid {
        /** The block, or null when it is outside the world or in a chunk that isn't loaded. */
        Cell at(int x, int y, int z);

        /** True when the column belongs to the country that asks. */
        boolean own(int x, int z);
    }

    public enum Problem { NONE, SOLID_START, OPEN, FOREIGN_LAND, UNLOADED }

    /**
     * @param interior     packed positions of the room's open blocks, see {@link #key}
     * @param floor        floor area: how many columns the room covers, furniture included
     * @param stonePercent stone share of the full blocks around the room, 0 to 100
     * @param blocks       how many of each block the room holds or touches, each bed and door once
     */
    public record Room(Problem problem, Set<Long> interior, int floor, int stonePercent, Map<Material, Integer> blocks) {

        public boolean ok() {
            return problem == Problem.NONE;
        }

        public int count(Collection<Material> materials) {
            int sum = 0;
            for (Material material : materials) sum += blocks.getOrDefault(material, 0);
            return sum;
        }

        public boolean contains(int x, int y, int z) {
            return interior.contains(key(x, y, z));
        }

        static Room failed(Problem problem) {
            return new Room(problem, Set.of(), 0, 0, Map.of());
        }
    }

    private static final int[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    private RoomScanner() {
    }

    public static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    /** Scans from the block at the player's feet, or the one above when the feet stand in a carpet or slab. */
    public static Room scan(Grid grid, int x, int y, int z, int maxVolume, Set<Material> stone) {
        Cell start = grid.at(x, y, z);
        if (start != null && !start.open()) {
            y++;
            start = grid.at(x, y, z);
        }
        if (start == null) return Room.failed(Problem.UNLOADED);
        if (!start.open()) return Room.failed(Problem.SOLID_START);

        Set<Long> interior = new HashSet<>();
        Set<Long> shell = new HashSet<>();
        Map<Material, Integer> blocks = new EnumMap<>(Material.class);
        Set<Long> counted = new HashSet<>();
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        interior.add(key(x, y, z));
        queue.add(new int[]{x, y, z});
        Set<Long> columns = new HashSet<>();
        int full = 0;
        int stoneFull = 0;
        boolean foreign = false;
        while (!queue.isEmpty()) {
            int[] at = queue.poll();
            Cell here = grid.at(at[0], at[1], at[2]);
            if (columns.add(key(at[0], 0, at[2])) && !grid.own(at[0], at[2])) foreign = true;
            tally(blocks, counted, here, at[0], at[1], at[2]);
            for (int[] side : SIDES) {
                int nx = at[0] + side[0];
                int ny = at[1] + side[1];
                int nz = at[2] + side[2];
                long k = key(nx, ny, nz);
                if (interior.contains(k)) continue;
                Cell next = grid.at(nx, ny, nz);
                if (next == null) return Room.failed(side[1] > 0 ? Problem.OPEN : Problem.UNLOADED);
                if (next.open()) {
                    interior.add(k);
                    if (interior.size() > maxVolume) return Room.failed(Problem.OPEN);
                    queue.add(new int[]{nx, ny, nz});
                    continue;
                }
                if (!shell.add(k)) continue;
                tally(blocks, counted, next, nx, ny, nz);
                if (next.full()) {
                    full++;
                    if (stone.contains(next.material())) stoneFull++;
                }
            }
        }
        if (foreign) return Room.failed(Problem.FOREIGN_LAND);
        int percent = full == 0 ? 0 : stoneFull * 100 / full;
        return new Room(Problem.NONE, Set.copyOf(interior), columns.size(), percent, blocks);
    }

    private static void tally(Map<Material, Integer> blocks, Set<Long> counted, Cell cell, int x, int y, int z) {
        Material m = cell.material();
        if (m == null || m == Material.AIR || m == Material.CAVE_AIR || m == Material.VOID_AIR) return;
        if (!counted.add(key(x + cell.toMainX(), y + cell.toMainY(), z + cell.toMainZ()))) return;
        blocks.merge(m, 1, Integer::sum);
    }
}
