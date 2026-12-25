package com.ucucraft.countries.api;

import net.kyori.adventure.text.Component;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/**
 * Picking locks on another country's land. The raid rules live here; the plugin with the lockpick
 * runs the attempt and hands out the loot. Call from the main thread.
 */
public interface LockService {

    /** True when this container is on land that keeps the player out of it, so there is a lock to pick. */
    boolean locked(Player player, Block container);

    /** Why the player can't pick this lock now, without a prefix; null when they can. */
    Component refusal(Player player, Block container);

    /**
     * The player starts on a lock: the owners are warned and the raid begins.
     *
     * @param hidden leaves the coordinates out of the warning
     */
    void tried(Player player, Block container, boolean hidden);

    /**
     * The lock gave way. Costs the raider rating like a broken block. False when someone already
     * picked this container in the same raid; both halves of a double chest count as one.
     */
    boolean picked(Player player, Block container);
}
