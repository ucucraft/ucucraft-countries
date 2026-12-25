package com.ucucraft.countries.battle;

/** The two sides of a battle. */
public enum Side {
    ATTACK, DEFEND;

    public Side other() {
        return this == ATTACK ? DEFEND : ATTACK;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
