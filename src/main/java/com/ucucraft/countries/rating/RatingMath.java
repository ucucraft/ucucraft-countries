package com.ucucraft.countries.rating;

/** Pure rating arithmetic, kept apart from storage so it can be tested. */
public final class RatingMath {

    public static final long DAY = 86_400_000L;

    private RatingMath() {
    }

    /** A rating with its passive growth anchor. */
    public record Value(double value, long anchor) {
    }

    /**
     * Adds the daily gain for every whole day since {@code anchor}, the later of the last loss
     * and the last passive gain, without passing {@code max}. The anchor moves by whole days so
     * part of a day is never lost.
     */
    public static Value passive(double value, long anchor, long now, double daily, double max) {
        if (daily <= 0 || now <= anchor) {
            return new Value(value, anchor);
        }
        long days = (now - anchor) / DAY;
        if (days <= 0) {
            return new Value(value, anchor);
        }
        return new Value(Math.min(max, Math.max(value, value + days * daily)), anchor + days * DAY);
    }

    /** A loss scaled by the path and target size, held to what is left of the per-raid cap. */
    public static double loss(double base, double pathMultiplier, boolean smallTarget, double smallMultiplier,
                              double alreadyLost, double cap) {
        double scale = pathMultiplier * (smallTarget ? smallMultiplier : 1);
        double amount = base * scale;
        if (cap > 0) {
            // The cap scales too, so a harsher path still loses more over a whole raid.
            amount = Math.min(amount, Math.max(0, cap * scale - alreadyLost));
        }
        return Math.max(0, amount);
    }

    /** True when the target country is small compared with the attacker's. */
    public static boolean smallTarget(int targetMembers, int attackerMembers, double ratio) {
        return ratio > 0 && attackerMembers > 1 && targetMembers < attackerMembers * ratio;
    }

    /** The rating after a loss that may not take it below {@code floor}; a rating already under it stays put. */
    public static double lossWithFloor(double value, double amount, double floor) {
        double after = value - Math.max(0, amount);
        if (floor <= 0) {
            return after;
        }
        return value <= floor ? value : Math.max(floor, after);
    }

    public static double clamp(double value, double max) {
        return Math.max(0, Math.min(max, value));
    }
}
