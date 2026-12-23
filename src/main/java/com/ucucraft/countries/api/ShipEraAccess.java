package com.ucucraft.countries.api;

import org.bukkit.entity.Player;

/** Country era policy for player-operated BlockShips. Look up this service at the point of use. */
public interface ShipEraAccess {
    boolean mayUse(Player player, String vesselOrItemId);

    /** Most blocks a custom ship may have when this player assembles it. Default: no limit from Countries. */
    default int maxCustomShipBlocks(Player player) {
        return Integer.MAX_VALUE;
    }
}
