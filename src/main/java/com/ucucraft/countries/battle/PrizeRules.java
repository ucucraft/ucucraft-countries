package com.ucucraft.countries.battle;

import java.util.LinkedHashMap;
import java.util.Map;

import org.bukkit.Material;

/** How big a prize is. */
final class PrizeRules {

    private PrizeRules() {
    }

    /** Shrinks the prize of a side that outnumbered the other, down to {@code min}. */
    static double scale(int winners, int losers, double min) {
        return winners <= losers ? 1 : Math.max(min, Math.max(0, losers) / (double) winners);
    }

    /**
     * Items the winner may take now: a share of the vault, or the floor when that is more, less
     * what the loser will owe in materials the vault doesn't hold.
     */
    static int items(int inVault, double percent, double scale, int floor, int owed) {
        return Math.min(inVault, Math.max(0, Math.max((int) Math.round(inVault * percent / 100 * scale), floor) - owed));
    }

    /** Chunks the winner may free; the loser always keeps one. */
    static int chunks(int claimed, double percent, int max, double scale) {
        int share = (int) Math.round(claimed * percent / 100 * scale);
        return Math.max(0, Math.min(Math.min(max, share), claimed - 1));
    }

    /** This part of every amount, rounded up; nothing for a part of zero. */
    static Map<Material, Integer> part(Map<Material, Integer> amounts, double part) {
        Map<Material, Integer> out = new LinkedHashMap<>();
        if (part > 0) {
            // The tolerance keeps 10 % of 640 at 64 whatever the doubles say.
            amounts.forEach((m, n) -> out.put(m, (int) Math.ceil(n * part - 1e-9)));
            out.values().removeIf(n -> n <= 0);
        }
        return out;
    }

    /** The part of the floor the vault doesn't hold, material by material: a vault full of cobblestone pays no iron. */
    static Map<Material, Integer> owed(Map<Material, Integer> floor, Map<Material, Integer> inVault) {
        Map<Material, Integer> out = new LinkedHashMap<>();
        floor.forEach((m, n) -> {
            int missing = n - inVault.getOrDefault(m, 0);
            if (missing > 0) {
                out.put(m, missing);
            }
        });
        return out;
    }

    static int sum(Map<Material, Integer> amounts) {
        return amounts.values().stream().mapToInt(Integer::intValue).sum();
    }
}
