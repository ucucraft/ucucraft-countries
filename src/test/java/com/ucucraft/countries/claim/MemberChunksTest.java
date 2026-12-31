package com.ucucraft.countries.claim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MemberChunksTest {

    @Test
    void membersPastTheFullOnesBringOneLess() {
        assertEquals(30, ClaimManager.memberChunks(3, 10, 10));
        assertEquals(34, ClaimManager.memberChunks(3, 12, 10));
        assertEquals(12, ClaimManager.memberChunks(1, 12, 10));
        assertEquals(0, ClaimManager.memberChunks(0, 12, 10));
    }

    /** Raising a rate by one never leaves a big country with less than the old flat rate gave. */
    @Test
    void noCountryLosesLand() {
        for (int old = 1; old < 6; old++) {
            for (int members = 1; members < 80; members++) {
                assertTrue(ClaimManager.memberChunks(old + 1, members, 10) >= old * members);
            }
        }
    }
}
