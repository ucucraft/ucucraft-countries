package com.ucucraft.countries.api;

import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import net.kyori.adventure.text.Component;

/**
 * Arranging battles from another plugin, such as UCUCraft Tickets; see {@link CountriesAPI#battles()}.
 * Every rule is checked here, so callers only pass on what a player asked for. What happens to a
 * battle afterwards arrives as {@link BattleEvent}s. Server thread only.
 */
public interface BattleService {

    /** What came of a request: the battle and a line about it, or battle 0 and the reason it was refused. */
    record Answer(int battle, Component text) {
        public boolean ok() {
            return battle > 0;
        }
    }

    /** The current leaders of the two countries. */
    record Leaders(UUID attacker, UUID defender) {
    }

    /** Whether battles are turned on. */
    boolean enabled();

    /** The time zone battles are arranged in. */
    ZoneId zone();

    /** What can be fought over in a country: {@code homeland}, then {@code outpost1}, {@code outpost2} and so on. */
    List<String> lands(UUID country);

    /** True while the battle is planned or fought, or its winner is still choosing the prize. */
    boolean open(int battle);

    /** The leaders of a planned or running battle, or null for any other. */
    Leaders leaders(int battle);

    /** Until when the defenders' leader may still answer with another time, or 0 when they can't. */
    long counterUntil(int battle);

    /** Arranges a battle for the country {@code leader} leads, over one of the defender's {@link #lands}. */
    Answer arrange(UUID leader, UUID defender, long startsAt, String land);

    /** The defenders' leader answers, once, with another time. */
    Answer counter(int battle, UUID leader, long startsAt);

    /** Staff move a planned battle, to any time ahead. */
    Answer move(int battle, long startsAt);

    /** Staff call a planned battle off, or end a running one as a draw. */
    Answer cancel(int battle);
}
