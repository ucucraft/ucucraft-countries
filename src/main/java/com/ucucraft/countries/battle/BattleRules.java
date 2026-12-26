package com.ucucraft.countries.battle;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.Set;
import java.util.function.IntPredicate;

import com.ucucraft.countries.api.ChunkPos;

/** The rules of a battle that need no server: when it may be, how it ends, where it is fought. */
public final class BattleRules {

    private BattleRules() {
    }

    /** Why a battle can't be arranged or moved. */
    public enum Refusal {
        OFF, SAME, NOT_AT_WAR, NO_LAND, PENDING, GRACE, COOLDOWN, DEBT, TOO_SOON, TOO_FAR, BAD_HOUR,
        /** Refusals of a change to a battle, or of who asks for it. */
        NOT_LEADER, NOT_DEFENDER, GONE, RUNNING, PAST, COUNTERED, COUNTER_LATE, COUNTER_FAR;

        public String key() {
            return "battle-refused-" + name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
        }
    }

    /** How a battle ended. A null winner is a draw. */
    public record Outcome(Side winner, Reason reason) {
    }

    public enum Reason {
        /** One side had nobody left in the zone. */
        EMPTY,
        /** One side never came. */
        NO_SHOW,
        WHITE_FLAG,
        /** The time limit, or neither side came. */
        TIME,
        /** Peace, or staff ended it. */
        CALLED_OFF;

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
        }
    }

    /** Whether the start is far enough ahead, not too far, and at an hour people are awake; null when it is. */
    public static Refusal checkTime(long now, long startsAt, BattleSettings s, ZoneId zone) {
        return checkTime(now, startsAt, s.noticeMillis(), s, zone);
    }

    /** The same with the attacker's own notice, which a path may shorten. */
    public static Refusal checkTime(long now, long startsAt, long notice, BattleSettings s, ZoneId zone) {
        if (startsAt < now + notice) {
            return Refusal.TOO_SOON;
        }
        if (startsAt > now + s.maxAheadMillis()) {
            return Refusal.TOO_FAR;
        }
        return withinHours(LocalTime.ofInstant(Instant.ofEpochMilli(startsAt), zone), s.hoursFrom(), s.hoursTo())
                ? null : Refusal.BAD_HOUR;
    }

    /**
     * Whether the defenders may answer with this other time: once, soon after the battle was
     * arranged, not far from the time proposed, and by the same rules; null when they may.
     */
    public static Refusal checkCounter(Battle b, long now, long startsAt, BattleSettings s, ZoneId zone) {
        if (b.running()) {
            return Refusal.RUNNING;
        }
        if (b.countered) {
            return Refusal.COUNTERED;
        }
        if (now > counterUntil(b, s)) {
            return Refusal.COUNTER_LATE;
        }
        if (Math.abs(startsAt - b.startsAt) > s.counterWithinMillis()) {
            return Refusal.COUNTER_FAR;
        }
        return checkTime(now, startsAt, s, zone);
    }

    public static long counterUntil(Battle b, BattleSettings s) {
        return b.createdAt + s.counterMillis();
    }

    /** {@code from} and {@code to} included; {@code to} before {@code from} runs past midnight; equal means any hour. */
    static boolean withinHours(LocalTime at, LocalTime from, LocalTime to) {
        if (from.equals(to)) {
            return true;
        }
        return from.isBefore(to) ? !at.isBefore(from) && !at.isAfter(to) : !at.isBefore(from) || !at.isAfter(to);
    }

    /**
     * When the camp must stand: {@code before} ahead of the start, but never less than half the time
     * there is from arranging the battle to its start, so a battle at short notice leaves time for it.
     */
    public static long campBy(long createdAt, long startsAt, long before) {
        return Math.max(startsAt - before, createdAt + (startsAt - createdAt) / 2);
    }

    /**
     * Whether the battle is over. A side is gone when nobody of it with lives left has been in the
     * zone for {@code empty}, or when it hasn't come at all within {@code showUp} of the start.
     */
    public static Outcome judge(long now, long startedAt, long attackSeen, long defendSeen,
                                long showUp, long empty, long max) {
        boolean attackGone = gone(now, startedAt, attackSeen, showUp, empty);
        boolean defendGone = gone(now, startedAt, defendSeen, showUp, empty);
        if (attackGone && defendGone) {
            if (attackSeen == defendSeen) {
                return new Outcome(null, Reason.TIME);
            }
            return win(attackSeen > defendSeen ? Side.ATTACK : Side.DEFEND, attackSeen, defendSeen);
        }
        if (attackGone || defendGone) {
            return win(defendGone ? Side.ATTACK : Side.DEFEND, attackSeen, defendSeen);
        }
        return max > 0 && now - startedAt >= max ? new Outcome(null, Reason.TIME) : null;
    }

    private static Outcome win(Side winner, long attackSeen, long defendSeen) {
        long loserSeen = winner == Side.ATTACK ? defendSeen : attackSeen;
        return new Outcome(winner, loserSeen == 0 ? Reason.NO_SHOW : Reason.EMPTY);
    }

    private static boolean gone(long now, long startedAt, long seen, long showUp, long empty) {
        return seen == 0 ? now - startedAt >= showUp : now - seen >= empty;
    }

    /** The chunks of a battle: the land, {@code band} chunks around it, and the camp. */
    public static Set<ChunkPos> zone(Set<ChunkPos> land, int band, ChunkPos camp) {
        Set<ChunkPos> zone = new HashSet<>();
        for (ChunkPos pos : land) {
            for (int dx = -band; dx <= band; dx++) {
                for (int dz = -band; dz <= band; dz++) {
                    zone.add(new ChunkPos(pos.world(), pos.x() + dx, pos.z() + dz));
                }
            }
        }
        if (camp != null) {
            zone.add(camp);
        }
        return zone;
    }

    /** The side-touching chunks that {@code start} belongs to within {@code chunks}; empty when it isn't one of them. */
    public static Set<ChunkPos> clusterOf(ChunkPos start, Set<ChunkPos> chunks) {
        Set<ChunkPos> cluster = new java.util.LinkedHashSet<>();
        if (start == null || !chunks.contains(start)) {
            return cluster;
        }
        java.util.Deque<ChunkPos> queue = new java.util.ArrayDeque<>();
        cluster.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            for (ChunkPos next : queue.poll().neighbours()) {
                if (chunks.contains(next) && cluster.add(next)) {
                    queue.add(next);
                }
            }
        }
        return cluster;
    }

    /** A siege ladder's lowest block and how many blocks it has. */
    public record Column(int from, int count) {
    }

    /** How far below the clicked block a ladder starts, so it can be climbed from the ground. */
    static final int REACH_DOWN = 4;

    /**
     * The ladder column for a wall clicked at height {@code y}: down to the ground within reach, then
     * up to {@code height} blocks, stopping at the first block where {@code fits} is false. Null when
     * the clicked block itself doesn't fit.
     */
    public static Column column(int y, int height, IntPredicate fits) {
        if (height <= 0 || !fits.test(y)) {
            return null;
        }
        int from = y;
        while (y - from < Math.min(REACH_DOWN, height - 1) && fits.test(from - 1)) {
            from--;
        }
        int count = y - from + 1;
        while (count < height && fits.test(from + count)) {
            count++;
        }
        return new Column(from, count);
    }
}
