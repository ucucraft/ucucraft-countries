package com.ucucraft.countries.claim;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

import com.ucucraft.countries.api.ChunkPos;

/**
 * Where a new claim lands for a country: next to its homeland, next to one of its outposts, or on
 * its own, which founds a new outpost. Pure, so the rules can be tested without a server.
 */
public final class Outposts {

    public enum Kind { HOME, OUTPOST, NEW_OUTPOST }

    private Outposts() {
    }

    /**
     * The kind of a claim at pos for a country owning home (its homeland chunks) and outposts.
     * A chunk touching the homeland is homeland even when it also touches an outpost. With no
     * homeland, a claim that touches no outpost founds the homeland.
     */
    public static Kind classify(ChunkPos pos, Set<ChunkPos> home, Set<ChunkPos> outposts) {
        if (touches(home, pos)) {
            return Kind.HOME;
        }
        if (touches(outposts, pos)) {
            return Kind.OUTPOST;
        }
        // With no homeland left, a free-standing claim starts a new one.
        return home.isEmpty() ? Kind.HOME : Kind.NEW_OUTPOST;
    }

    /** Separate clusters among the chunks (side-touching chunks belong together). */
    public static int clusters(Set<ChunkPos> chunks) {
        Set<ChunkPos> seen = new HashSet<>();
        int count = 0;
        for (ChunkPos start : chunks) {
            if (!seen.add(start)) {
                continue;
            }
            count++;
            Deque<ChunkPos> queue = new ArrayDeque<>();
            queue.add(start);
            while (!queue.isEmpty()) {
                for (ChunkPos next : queue.poll().neighbours()) {
                    if (chunks.contains(next) && seen.add(next)) {
                        queue.add(next);
                    }
                }
            }
        }
        return count;
    }

    /**
     * Whether taking pos out of the chunks leaves its neighbours in more pieces than before. Land
     * that already lies in pieces may still be released from its edges.
     */
    public static boolean splits(Set<ChunkPos> chunks, ChunkPos pos) {
        if (!chunks.contains(pos)) {
            return false;
        }
        Set<ChunkPos> rest = new HashSet<>(chunks);
        rest.remove(pos);
        return clusters(rest) > clusters(chunks);
    }

    /** Distance in chunks (the larger of the x and z gaps) from pos to the nearest chunk of the set in its world. */
    public static int distance(ChunkPos pos, Set<ChunkPos> chunks) {
        int best = Integer.MAX_VALUE;
        for (ChunkPos other : chunks) {
            if (other.world().equals(pos.world())) {
                best = Math.min(best, Math.max(Math.abs(other.x() - pos.x()), Math.abs(other.z() - pos.z())));
            }
        }
        return best;
    }

    /** The same shape of land carried over so that its middle chunk lies at center. */
    public static Set<ChunkPos> shifted(Set<ChunkPos> home, ChunkPos center) {
        Set<ChunkPos> moved = new java.util.LinkedHashSet<>();
        if (home.isEmpty()) {
            return moved;
        }
        double mx = home.stream().mapToInt(ChunkPos::x).average().orElse(0);
        double mz = home.stream().mapToInt(ChunkPos::z).average().orElse(0);
        ChunkPos middle = home.stream().min(java.util.Comparator
                .comparingDouble((ChunkPos p) -> (p.x() - mx) * (p.x() - mx) + (p.z() - mz) * (p.z() - mz))
                .thenComparingInt(ChunkPos::x).thenComparingInt(ChunkPos::z)).orElseThrow();
        for (ChunkPos pos : home) {
            moved.add(new ChunkPos(center.world(), pos.x() - middle.x() + center.x(), pos.z() - middle.z() + center.z()));
        }
        return moved;
    }

    public static boolean touches(Set<ChunkPos> chunks, ChunkPos pos) {
        for (ChunkPos neighbour : pos.neighbours()) {
            if (chunks.contains(neighbour)) {
                return true;
            }
        }
        return false;
    }
}
