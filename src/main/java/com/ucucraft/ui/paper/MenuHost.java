package com.ucucraft.ui.paper;

import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiSession;
import org.bukkit.entity.Player;

/**
 * Shared Bukkit service for plugins contributing screens. Use on the server thread.
 * The host owns the pack, seat, input, theme and all interruption handling.
 */
public interface MenuHost {
    /**
     * False while the player cannot be seated (riding, swimming, gliding, recently hurt) or the
     * server has no pack to offer, so the caller can show something simpler. A pack the player
     * has not loaded does not count: {@link #openMenu} explains that and offers it again.
     */
    boolean canOpen(Player player);

    /** Replaces any open menu. Returns null after explaining a refused open to the player. */
    UiSession openMenu(Player player, Screen root);

    /** The current session, or null. Its screens may belong to a different plugin. */
    UiSession currentMenu(Player player);

    /** Adds a tile to the main screen, or replaces the one with the same id. */
    default void addTile(MenuTile tile) {
    }

    /** Takes a tile added with {@link #addTile} off the main screen. */
    default void removeTile(String id) {
    }
}
