package com.ucucraft.countries.battle;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

import com.ucucraft.countries.api.ChunkPos;

/** Places to put a player: beside the camp banner, on the surface of a chunk, just outside a zone. */
final class Spots {

    /** How far, in chunks, to look for a way out of a zone. */
    private static final int SEARCH = 64;

    private Spots() {
    }

    /** A free spot to stand near the block, or the block's own position when there is none. */
    static Location beside(Block block) {
        for (int r = 1; r <= 3; r++) {
            for (int dy : new int[]{0, 1, -1, 2, -2}) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        Block feet = block.getRelative(dx, dy, dz);
                        if (Math.max(Math.abs(dx), Math.abs(dz)) == r && standable(feet)) {
                            return feet.getLocation().add(0.5, 0, 0.5);
                        }
                    }
                }
            }
        }
        return block.getLocation().add(0.5, 0, 0.5);
    }

    private static boolean standable(Block feet) {
        Block head = feet.getRelative(0, 1, 0);
        return feet.isPassable() && head.isPassable() && !feet.isLiquid() && !head.isLiquid()
                && feet.getType() != Material.FIRE && feet.getRelative(0, -1, 0).isSolid();
    }

    /** The middle of the chunk, on top; null when its world isn't loaded. */
    static Location surface(ChunkPos pos) {
        World world = Bukkit.getWorld(pos.world());
        return world == null || world.hasCeiling() ? null : top(world, pos.x() * 16 + 8, pos.z() * 16 + 8);
    }

    private static Location top(World world, int x, int z) {
        return world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES).getLocation().add(0.5, 1, 0.5);
    }

    /**
     * The nearest surface spot whose chunk isn't {@code closed}: dry land when the first ring with a
     * way out has any, else water. Null under a ceiling, or when there is none.
     */
    static Location outside(Location from, Predicate<ChunkPos> closed) {
        World world = from.getWorld();
        if (world.hasCeiling()) {
            return null;
        }
        ChunkPos at = ChunkPos.of(from);
        for (int r = 1; r <= SEARCH; r++) {
            List<int[]> ring = new ArrayList<>();
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    ChunkPos pos = new ChunkPos(at.world(), at.x() + dx, at.z() + dz);
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == r && !closed.test(pos)) {
                        ring.add(new int[]{into(from.getBlockX(), pos.x()), into(from.getBlockZ(), pos.z())});
                    }
                }
            }
            ring.sort(Comparator.comparingDouble(p -> Math.hypot(p[0] - from.getX(), p[1] - from.getZ())));
            Location wet = null;
            for (int[] p : ring) {
                Material ground = world.getHighestBlockAt(p[0], p[1], HeightMap.MOTION_BLOCKING_NO_LEAVES).getType();
                if (ground == Material.LAVA) {
                    continue;
                }
                if (ground != Material.WATER) {
                    return top(world, p[0], p[1]);
                }
                wet = wet == null ? top(world, p[0], p[1]) : wet;
            }
            if (wet != null) {
                return wet;
            }
        }
        return null;
    }

    /** The coordinate moved into the chunk, a block clear of its edge. */
    private static int into(int value, int chunk) {
        return Math.max(chunk * 16 + 1, Math.min(chunk * 16 + 14, value));
    }
}
