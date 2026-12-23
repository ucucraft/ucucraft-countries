package com.ucucraft.countries.raid;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;

import org.junit.jupiter.api.Test;

class CrackLootTest {

    @Test
    void takesTheShareOfTheItemCount() {
        int[] amounts = {64, 64, 64, 64, 64, 64, 64, 64, 64, 64};
        int[] taken = CrackLoot.pick(amounts, 10, new Random(1));
        assertEquals(64, Arrays.stream(taken).sum());
        for (int i = 0; i < amounts.length; i++) {
            assertTrue(taken[i] <= amounts[i], "slot " + i);
        }
    }

    @Test
    void neverTakesFromEmptyOrProtectedSlots() {
        int[] amounts = {0, 30, 0, 30, 0};
        for (int seed = 0; seed < 50; seed++) {
            int[] taken = CrackLoot.pick(amounts, 50, new Random(seed));
            assertEquals(0, taken[0] + taken[2] + taken[4]);
            assertEquals(30, taken[1] + taken[3]);
        }
    }

    @Test
    void theRemainderIsTakenByChance() {
        // 10 % of 5 items is half an item: taken about half the time, never more than one.
        // One generator for all runs: Random's first draw barely differs between small seeds.
        Random random = new Random(42);
        int ones = 0;
        for (int run = 0; run < 2000; run++) {
            int sum = Arrays.stream(CrackLoot.pick(new int[]{5}, 10, random)).sum();
            assertTrue(sum == 0 || sum == 1);
            ones += sum;
        }
        assertTrue(ones > 850 && ones < 1150, "about half: " + ones);
    }

    @Test
    void aBigStackLosesMoreOftenThanALoneItem() {
        // One diamond among 639 cobblestone: the diamond goes about 10 % of the time.
        Random random = new Random(7);
        int diamonds = 0;
        for (int run = 0; run < 2000; run++) {
            diamonds += CrackLoot.pick(new int[]{639, 1}, 10, random)[1];
        }
        assertTrue(diamonds > 140 && diamonds < 260, "about 200: " + diamonds);
    }

    @Test
    void zeroAndHundredPercent() {
        assertArrayEquals(new int[]{0, 0}, CrackLoot.pick(new int[]{10, 3}, 0, new Random(3)));
        assertArrayEquals(new int[]{10, 3}, CrackLoot.pick(new int[]{10, 3}, 100, new Random(3)));
    }
}
