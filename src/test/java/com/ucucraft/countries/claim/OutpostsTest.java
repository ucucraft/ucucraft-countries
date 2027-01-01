package com.ucucraft.countries.claim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.claim.Outposts.Kind;
import com.ucucraft.countries.raid.RaidAction;

/** Where a claim lands (homeland, outpost or a new outpost), and what each ally access level permits. */
class OutpostsTest {

    private static ChunkPos at(int x, int z) {
        return new ChunkPos("world", x, z);
    }

    private static Set<ChunkPos> square(int x0, int z0, int size) {
        Set<ChunkPos> out = new HashSet<>();
        for (int x = x0; x < x0 + size; x++) {
            for (int z = z0; z < z0 + size; z++) {
                out.add(at(x, z));
            }
        }
        return out;
    }

    @Test
    void firstClaimFoundsTheHomeland() {
        assertEquals(Kind.HOME, Outposts.classify(at(40, 40), Set.of(), Set.of()));
    }

    @Test
    void touchingTheHomelandIsHomelandEvenNextToAnOutpost() {
        Set<ChunkPos> home = square(0, 0, 2);
        Set<ChunkPos> outposts = Set.of(at(3, 0));
        assertEquals(Kind.HOME, Outposts.classify(at(2, 0), home, outposts));
    }

    @Test
    void touchingAnOutpostGrowsIt() {
        assertEquals(Kind.OUTPOST, Outposts.classify(at(21, 20), square(0, 0, 2), Set.of(at(20, 20))));
    }

    @Test
    void diagonalIsNotTouching() {
        assertEquals(Kind.NEW_OUTPOST, Outposts.classify(at(2, 2), square(0, 0, 2), Set.of()));
    }

    @Test
    void farAwayFoundsANewOutpost() {
        assertEquals(Kind.NEW_OUTPOST, Outposts.classify(at(30, 30), square(0, 0, 2), Set.of(at(20, 20))));
    }

    @Test
    void withNoHomelandLeftAFreeClaimStartsOne() {
        assertEquals(Kind.HOME, Outposts.classify(at(0, 0), Set.of(), Set.of(at(20, 20))));
        assertEquals(Kind.OUTPOST, Outposts.classify(at(20, 21), Set.of(), Set.of(at(20, 20))));
    }

    @Test
    void clustersCountSeparateOutposts() {
        Set<ChunkPos> chunks = new HashSet<>(square(10, 10, 2));
        chunks.addAll(square(30, 30, 3));
        chunks.add(at(50, 50));
        chunks.add(at(51, 51)); // diagonal: a fourth cluster
        assertEquals(4, Outposts.clusters(chunks));
        assertEquals(0, Outposts.clusters(Set.of()));
    }

    @Test
    void releasingAChunkBetweenTwoOthersSplits() {
        Set<ChunkPos> row = Set.of(at(0, 0), at(1, 0), at(2, 0));
        assertTrue(Outposts.splits(row, at(1, 0)));
        assertFalse(Outposts.splits(row, at(0, 0)));
        assertFalse(Outposts.splits(row, at(2, 0)));
        // A corner still joined around the square is fine; a diagonal is no join.
        assertFalse(Outposts.splits(square(0, 0, 3), at(1, 1)));
        assertTrue(Outposts.splits(Set.of(at(0, 0), at(1, 0), at(1, 1)), at(1, 0)));
    }

    @Test
    void theLastChunkAndForeignChunksNeverSplit() {
        assertFalse(Outposts.splits(Set.of(at(0, 0)), at(0, 0)));
        assertFalse(Outposts.splits(Set.of(at(0, 0), at(2, 0)), at(1, 0)));
    }

    /** Land cut before the rule existed can still be given up piece by piece. */
    @Test
    void landAlreadyInPiecesCanBeReleased() {
        Set<ChunkPos> land = new HashSet<>(square(0, 0, 2));
        land.add(at(9, 9));
        assertFalse(Outposts.splits(land, at(9, 9)));
        assertFalse(Outposts.splits(land, at(0, 0)));
    }

    @Test
    void distanceIsTheLargerGapAndIgnoresOtherWorlds() {
        Set<ChunkPos> home = square(0, 0, 2);
        assertEquals(5, Outposts.distance(at(6, 3), home));
        assertEquals(Integer.MAX_VALUE, Outposts.distance(new ChunkPos("nether", 1, 1), home));
    }

    @Test
    void accessLevelsAreCumulative() {
        assertFalse(AllyAccess.NONE.permits(RaidAction.DOOR));
        assertTrue(AllyAccess.DOORS.permits(RaidAction.DOOR));
        assertFalse(AllyAccess.DOORS.permits(RaidAction.PLACE));
        assertTrue(AllyAccess.BUILD.permits(RaidAction.PLACE));
        assertTrue(AllyAccess.BUILD.permits(RaidAction.BUCKET));
        assertFalse(AllyAccess.BUILD.permits(RaidAction.CONTAINER));
        assertTrue(AllyAccess.CONTAINERS.permits(RaidAction.CONTAINER));
        assertTrue(AllyAccess.CONTAINERS.permits(RaidAction.BREAK_CONTAINER));
        for (AllyAccess level : AllyAccess.values()) {
            assertFalse(level.permits(RaidAction.FIRE));
            assertFalse(level.permits(RaidAction.EXPLOSION));
        }
    }

    @Test
    void accessParsesConfigNames() {
        assertEquals(AllyAccess.BUILD, AllyAccess.parse(" Build "));
        assertNull(AllyAccess.parse("everything"));
        assertNull(AllyAccess.parse(null));
    }

    @Test
    void movedLandKeepsItsShapeAroundTheNewMiddle() {
        Set<ChunkPos> home = Set.of(new ChunkPos("world", 0, 0), new ChunkPos("world", 1, 0), new ChunkPos("world", 2, 0),
                new ChunkPos("world", 1, 1));
        assertEquals(Set.of(new ChunkPos("other", 9, -5), new ChunkPos("other", 10, -5), new ChunkPos("other", 11, -5),
                new ChunkPos("other", 10, -4)), Outposts.shifted(home, new ChunkPos("other", 10, -5)));
        assertEquals(home, Outposts.shifted(home, new ChunkPos("world", 1, 0)));
        assertTrue(Outposts.shifted(Set.of(), new ChunkPos("world", 0, 0)).isEmpty());
    }
}
