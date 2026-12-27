package com.ucucraft.countries.raid;

/** Whether a country's land can be raided right now. */
public enum RaidState {
    /** Nobody is around to defend it: fully protected. */
    CLOSED,
    /** Defenders are around (or just left): outsiders may raid within the allow switches. */
    OPEN,
    /** A new country's founding protection. */
    GRACE,
    /** Rest after a raid. */
    SHIELD;

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** Founding protection or a shield: safe from raids whoever is around. */
    public boolean sheltered() {
        return this == GRACE || this == SHIELD;
    }

    /**
     * The state from its inputs. Grace beats a shield, which beats defenders; once the last
     * defender leaves, the land stays open until {@code openUntil}.
     */
    public static RaidState of(long now, long graceUntil, long shieldUntil, boolean defended, long openUntil) {
        if (now < graceUntil) {
            return GRACE;
        }
        if (now < shieldUntil) {
            return SHIELD;
        }
        return defended || now < openUntil ? OPEN : CLOSED;
    }
}
