package com.ucucraft.countries.api;

import net.kyori.adventure.text.Component;

import org.bukkit.entity.Player;

/**
 * Whether a leader can be reached about battles. A plugin that knows, such as UCUCraft Tickets with
 * its Telegram bot, registers one with the Bukkit {@code ServicesManager}; while battles are on,
 * {@code /country war} asks it first.
 */
public interface LeaderCheck {

    /** What the leader still has to do, ready to send, or null when nothing is missing. */
    Component missing(Player leader);
}
