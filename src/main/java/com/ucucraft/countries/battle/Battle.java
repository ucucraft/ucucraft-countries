package com.ucucraft.countries.battle;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.ucucraft.countries.api.ChunkPos;

/**
 * One arranged battle: who fights whom, when and over which land, the attackers' camp, and, once it
 * runs, each side's lives and what it has used up. Holds state only; {@link BattleManager} acts on it.
 */
public final class Battle {

    public static final String HOMELAND = "homeland";
    public static final String OUTPOST = "outpost";

    /** The attackers' camp: its banner and the blocks they have built in its chunk. */
    public static final class Camp {
        public final String world;
        public final int x, y, z;
        /** Blocks placed by the attackers since the banner went up, by {@link #key}. */
        public final Set<Long> built = new HashSet<>();

        public Camp(String world, int x, int y, int z) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public ChunkPos chunk() {
            return new ChunkPos(world, x >> 4, z >> 4);
        }

        /** A block position packed into a long: 26 bits of x and z, 12 of y. */
        public static long key(int x, int y, int z) {
            return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | y & 0xFFFL;
        }

        public boolean isBanner(String world, int x, int y, int z) {
            return this.x == x && this.y == y && this.z == z && this.world.equals(world);
        }
    }

    /** What one side has left, and has used. */
    public static final class Team {
        /** Lives left of everyone who has entered the zone. */
        public final Map<UUID, Integer> lives = new LinkedHashMap<>();
        /** Countries fighting along, by id. */
        public final Set<UUID> allies = new LinkedHashSet<>();
        /** When a player of this side with lives left was last in the zone; 0 for never. */
        public long lastSeen;
        public int charges;
        /** TNT explosions that have hit this side's land. */
        public int tnt;
        /** Players of this side in the zone with lives left, as of the last tick. */
        public int present;
        /** Who carries the white flag now; not saved, it is handed out again after a restart. */
        public UUID flagHolder;
    }

    public final int id;
    public final UUID attacker;
    public final UUID defender;
    /** {@link #HOMELAND}, or {@link #OUTPOST} for the outpost holding {@link #anchor}. */
    public final String target;
    public final ChunkPos anchor;
    public final long createdAt;
    public long startsAt;
    /** The time is no longer open to the defenders' answer: they gave it, or staff set the time. */
    public boolean countered;
    /** The camp must stand by then, or the battle is off. */
    public long campBy;
    /** The camp was checked and stood, or staff waived it. */
    public boolean campSettled;
    public Camp camp;
    /** 0 until the battle starts. */
    public long startedAt;
    /** The land fought over; the current claims while planned, fixed once the battle starts. */
    public final Set<ChunkPos> land = new LinkedHashSet<>();
    /** Minutes before the start of the last reminder sent. */
    public int reminded = Integer.MAX_VALUE;
    private final Map<Side, Team> teams = new EnumMap<>(Side.class);

    public Battle(int id, UUID attacker, UUID defender, String target, ChunkPos anchor, long createdAt, long startsAt) {
        this.id = id;
        this.attacker = attacker;
        this.defender = defender;
        this.target = target;
        this.anchor = anchor;
        this.createdAt = createdAt;
        this.startsAt = startsAt;
        for (Side side : Side.values()) {
            teams.put(side, new Team());
        }
    }

    public Team team(Side side) {
        return teams.get(side);
    }

    public UUID country(Side side) {
        return side == Side.ATTACK ? attacker : defender;
    }

    public boolean running() {
        return startedAt > 0;
    }

    public boolean involves(UUID country) {
        return attacker.equals(country) || defender.equals(country);
    }

    /** The side a country fights on, its own battle or as a named ally; null for neither. */
    public Side sideOfCountry(UUID country) {
        if (country == null) {
            return null;
        }
        for (Side side : Side.values()) {
            if (country(side).equals(country) || team(side).allies.contains(country)) {
                return side;
            }
        }
        return null;
    }

    /** Lives the player has, {@code full} when they haven't entered the zone yet. */
    public int lives(Side side, UUID player, int full) {
        return team(side).lives.getOrDefault(player, full);
    }

    /** Takes one life and returns what is left. */
    public int loseLife(Side side, UUID player, int full) {
        int left = Math.max(0, lives(side, player, full) - 1);
        team(side).lives.put(player, left);
        return left;
    }

    /** Moves every running clock by {@code millis}: the server was down that long. */
    public void shift(long millis) {
        if (!running() || millis <= 0) {
            return;
        }
        startedAt += millis;
        for (Team team : teams.values()) {
            if (team.lastSeen > 0) {
                team.lastSeen += millis;
            }
        }
    }
}
