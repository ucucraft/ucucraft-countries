package com.ucucraft.countries.api;

import net.kyori.adventure.text.Component;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * Something both sides of a battle were told: it was arranged or moved, a camp was set up, it
 * started or ended, or the prize was settled. Fired on the server thread, after the change.
 */
public final class BattleEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final int battle;
    private final Component text;
    private final boolean last;

    public BattleEvent(int battle, Component text, boolean last) {
        this.battle = battle;
        this.text = text;
        this.last = last;
    }

    /** The battle's id; ids are never used again. */
    public int battle() {
        return battle;
    }

    /** What happened, in the server's language, without a prefix. */
    public Component text() {
        return text;
    }

    /** True when nothing more will come of this battle: it was called off, or its prize is settled. */
    public boolean last() {
        return last;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
