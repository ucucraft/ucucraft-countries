package com.ucucraft.ui.paper;

import java.util.function.Function;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import com.ucucraft.ui.session.Screen;

/**
 * A tile another plugin adds to the host's main screen, leading to one of its own screens.
 * Texts are plain and already translated for the player. The tile goes away when its plugin
 * is disabled.
 *
 * @param icon an item id such as {@code minecraft:book}, or a {@code model:} reference
 */
public record MenuTile(Plugin owner, String id, String icon, Function<Player, String> title,
                       Function<Player, String> subtitle, Function<Player, String> tooltip,
                       Function<Player, Screen> open) {
}
