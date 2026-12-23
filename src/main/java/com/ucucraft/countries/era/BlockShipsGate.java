package com.ucucraft.countries.era;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.api.ShipEraAccess;
import com.ucucraft.countries.model.Country;
import org.bukkit.Keyed;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.inventory.Recipe;

public final class BlockShipsGate implements ShipEraAccess, Listener {
    private static final String RECIPE_SUFFIX = "_kit_recipe";
    private final Services services;

    public BlockShipsGate(Services services) {
        this.services = services;
    }

    @Override
    public boolean mayUse(Player player, String id) {
        return !services.eras.gateEnabled("use") || allowPlayer(player, id);
    }

    /** Limit of the player's current era, else the nearest lower era with one; 0 below the first entry. */
    @Override
    public int maxCustomShipBlocks(Player player) {
        var section = services.plugin.getConfig().getConfigurationSection("blockships.custom-max-blocks");
        if (section == null) return Integer.MAX_VALUE;
        int playerIndex = services.eras.indexOf(player);
        int bestIndex = -1;
        int limit = 0;
        for (String id : section.getKeys(false)) {
            Era era = services.eras.registry().byId(id);
            if (era != null && era.getIndex() <= playerIndex && era.getIndex() > bestIndex) {
                bestIndex = era.getIndex();
                limit = section.getInt(id);
            }
        }
        return limit;
    }

    private String requiredId(String id) {
        return services.plugin.getConfig().getString("blockships.eras." + id);
    }

    private boolean allowPlayer(Player player, String id) {
        String required = requiredId(id);
        if (required == null) return true;
        Era era = services.eras.registry().byId(required);
        if (era != null && services.eras.indexOf(player) >= era.getIndex()) return true;
        services.eraMessages.send(player, "era-locked", "item", id.replace('_', ' '),
                "era", era == null ? required : era.getDisplay());
        return false;
    }

    private String shipRecipe(Recipe recipe) {
        if (!(recipe instanceof Keyed keyed) || !keyed.getKey().getNamespace().equals("blockships")) return null;
        String key = keyed.getKey().getKey();
        return key.endsWith(RECIPE_SUFFIX) ? key.substring(0, key.length() - RECIPE_SUFFIX.length()) : null;
    }

    @EventHandler(ignoreCancelled = true)
    public void craft(CraftItemEvent event) {
        if (!services.eras.gateEnabled("craft") || !(event.getWhoClicked() instanceof Player player)) return;
        String id = shipRecipe(event.getRecipe());
        if (id != null && !allowPlayer(player, id)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void autoCraft(CrafterCraftEvent event) {
        if (!services.eras.gateEnabled("craft")) return;
        String id = shipRecipe(event.getRecipe());
        String required = id == null ? null : requiredId(id);
        if (required == null) return;
        Era era = services.eras.registry().byId(required);
        var owner = services.claims.ownerOf(ChunkPos.of(event.getBlock().getChunk()));
        Country country = owner == null ? null : services.countries.getById(owner);
        if (era == null || (country == null ? 0 : country.getEraIndex()) < era.getIndex()) {
            event.setCancelled(true);
        }
    }
}
