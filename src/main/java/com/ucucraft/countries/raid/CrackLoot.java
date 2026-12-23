package com.ucucraft.countries.raid;

import java.util.Random;

/**
 * How much a breach charge spills from a container it cracks: a share of the item count, picked
 * item by item at random, so a slot's chance to lose an item follows how many it holds.
 */
public final class CrackLoot {

    private CrackLoot() {
    }

    /**
     * Items to take from each slot.
     *
     * @param amounts the stack size in each slot; 0 for an empty slot or one that never spills
     * @param percent share of the total, 0–100; the fraction left over is taken with that chance
     * @return how many to take from each slot, never more than it holds
     */
    public static int[] pick(int[] amounts, double percent, Random random) {
        int[] taken = new int[amounts.length];
        long total = 0;
        for (int a : amounts) {
            total += Math.max(0, a);
        }
        double exact = total * Math.max(0, Math.min(100, percent)) / 100.0;
        long take = (long) Math.floor(exact);
        if (random.nextDouble() < exact - take) {
            take++;
        }
        long left = total;
        for (long n = 0; n < take && left > 0; n++) {
            long roll = (long) (random.nextDouble() * left);
            for (int i = 0; i < amounts.length; i++) {
                long remaining = Math.max(0, amounts[i]) - taken[i];
                if (roll < remaining) {
                    taken[i]++;
                    break;
                }
                roll -= remaining;
            }
            left--;
        }
        return taken;
    }
}
