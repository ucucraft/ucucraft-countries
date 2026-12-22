package com.ucucraft.countries.raid;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.era.Era;
import com.ucucraft.countries.model.Country;

/**
 * A small, costly TNT that lights the moment it is placed and works on protected land, closed
 * or open. It never breaks containers or immune blocks, and fizzles on land in grace or under a
 * shield. The owners get an alert naming the raider's country.
 */
public final class BreachCharge implements Listener {

    private final Services services;
    private final NamespacedKey itemKey;
    private final NamespacedKey placerKey;
    private final NamespacedKey recipeKey;

    public BreachCharge(Services services) {
        this.services = services;
        this.itemKey = new NamespacedKey(services.plugin, "breach_charge");
        this.placerKey = new NamespacedKey(services.plugin, "breach_placer");
        this.recipeKey = new NamespacedKey(services.plugin, "breach_charge");
    }

    private RaidSettings.Breach settings() {
        return services.raids.settings().breach();
    }

    // ---- the item and its recipe ----

    public ItemStack create(int amount) {
        ItemStack item = new ItemStack(Material.TNT, Math.max(1, Math.min(64, amount)));
        ItemMeta meta = item.getItemMeta();
        meta.itemName(services.messages.component("breach-item-name"));
        meta.lore(List.of(services.messages.component("breach-item-lore-1"),
                services.messages.component("breach-item-lore-2")));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean isCharge(ItemStack item) {
        return item != null && item.getType() == Material.TNT && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(itemKey, PersistentDataType.BYTE);
    }

    private boolean isCharge(Entity entity) {
        return entity instanceof TNTPrimed && entity.getPersistentDataContainer().has(itemKey, PersistentDataType.BYTE);
    }

    public boolean isChargeEntity(Entity entity) {
        return isCharge(entity);
    }

    /** (Re)registers the recipe from config; safe to call on reload. */
    public void registerRecipe() {
        Bukkit.removeRecipe(recipeKey);
        RaidSettings.Breach b = settings();
        if (!b.enabled() || b.shape().isEmpty() || b.ingredients().isEmpty()) {
            return;
        }
        try {
            ShapedRecipe recipe = new ShapedRecipe(recipeKey, create(1));
            recipe.shape(b.shape().toArray(String[]::new));
            for (Map.Entry<Character, Material> e : b.ingredients().entrySet()) {
                recipe.setIngredient(e.getKey(), e.getValue());
            }
            Bukkit.addRecipe(recipe);
        } catch (IllegalArgumentException | IllegalStateException e) {
            services.plugin.getLogger().warning("breach.recipe is invalid, the charge can't be crafted: " + e.getMessage());
        }
    }

    public void unregisterRecipe() {
        Bukkit.removeRecipe(recipeKey);
    }

    /** True when the player's country has reached the era the charge needs. */
    private boolean eraReached(Player player) {
        String eraId = settings().era();
        if (eraId == null || eraId.isBlank()) {
            return true;
        }
        Era era = services.eras.registry().byId(eraId);
        if (era == null) {
            return true;
        }
        Country own = services.countries.getByPlayer(player.getUniqueId());
        int index = own != null ? own.getEraIndex() : services.eras.startingIndex();
        return index >= era.getIndex();
    }

    @EventHandler
    public void onPrepare(PrepareItemCraftEvent event) {
        if (event.getRecipe() == null || !isCharge(event.getRecipe().getResult())
                || !(event.getView().getPlayer() instanceof Player player)) {
            return;
        }
        if (!settings().enabled() || !eraReached(player)) {
            event.getInventory().setResult(null);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (!isCharge(event.getRecipe().getResult()) || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!settings().enabled() || !eraReached(player)) {
            event.setCancelled(true);
            Era era = services.eras.registry().byId(settings().era());
            services.messages.send(player, "breach-era-locked", "era", era != null ? era.getDisplay() : "?");
        }
    }

    // ---- placing lights it ----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!isCharge(event.getItemInHand())) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!settings().enabled()) {
            services.messages.send(player, "breach-disabled");
            return;
        }
        Block block = event.getBlockPlaced();
        UUID ownerId = services.claims.ownerOf(ChunkPos.of(block.getLocation()));
        Country owner = ownerId != null ? services.countries.getById(ownerId) : null;
        if (owner != null && !owner.isMember(player.getUniqueId()) && services.raids.breachBlocked(owner)) {
            services.messages.send(player, "breach-fizzle", "country", owner.getName(),
                    "state", services.messages.text("raid-state-" + services.raids.state(owner).id()));
            return;
        }
        if (player.getGameMode() != GameMode.CREATIVE) {
            ItemStack hand = player.getInventory().getItem(event.getHand());
            hand.setAmount(hand.getAmount() - 1);
            player.getInventory().setItem(event.getHand(), hand.getAmount() > 0 ? hand : null);
        }
        Location at = block.getLocation().add(0.5, 0, 0.5);
        RaidSettings.Breach b = settings();
        block.getWorld().spawn(at, TNTPrimed.class, tnt -> {
            tnt.setFuseTicks(b.fuseTicks());
            tnt.setYield(b.power());
            tnt.setIsIncendiary(false);
            tnt.setSource(player);
            tnt.getPersistentDataContainer().set(itemKey, PersistentDataType.BYTE, (byte) 1);
            tnt.getPersistentDataContainer().set(placerKey, PersistentDataType.STRING, player.getUniqueId().toString());
        });
        block.getWorld().playSound(at, Sound.ENTITY_TNT_PRIMED, 1.2f, 0.8f);
    }

    /** A dispenser would light it as plain TNT, bypassing every rule: refuse. */
    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        if (isCharge(event.getItem())) {
            event.setCancelled(true);
        }
    }

    // ---- the blast ----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        if (!isCharge(event.getEntity())) {
            return;
        }
        RaidSettings raid = services.raids.settings();
        UUID placer = placer(event.getEntity());
        Map<Country, List<Block>> foreign = new HashMap<>();
        for (Iterator<Block> it = event.blockList().iterator(); it.hasNext(); ) {
            Block block = it.next();
            if (raid.breach().immune().contains(block.getType()) || block.getState(false) instanceof Container) {
                it.remove();
                continue;
            }
            if (services.claims.allianceOf(ChunkPos.of(block.getLocation())) != null) {
                // Alliance land is common land: no one raids it.
                it.remove();
                continue;
            }
            UUID ownerId = services.claims.ownerOf(ChunkPos.of(block.getLocation()));
            Country owner = ownerId != null ? services.countries.getById(ownerId) : null;
            if (owner == null || (placer != null && owner.isMember(placer))) {
                continue;
            }
            if (services.raids.breachBlocked(owner)) {
                it.remove();
                continue;
            }
            foreign.computeIfAbsent(owner, k -> new ArrayList<>()).add(block);
        }
        boolean restore = raid.restoreEnabled() && raid.restoreBreach();
        for (Map.Entry<Country, List<Block>> e : foreign.entrySet()) {
            if (restore) {
                // Recorded and cleared here, without drops, so the restore can't duplicate them.
                event.blockList().removeAll(e.getValue());
                for (Block block : e.getValue()) {
                    BlockState snapshot = block.getState();
                    services.raids.journal().record(e.getKey().getId(), block, snapshot, Material.AIR.createBlockData());
                    block.setType(Material.AIR, false);
                }
            }
            services.raids.breached(placer, e.getKey());
        }
    }

    private UUID placer(Entity entity) {
        String raw = entity.getPersistentDataContainer().get(placerKey, PersistentDataType.STRING);
        try {
            return raw != null ? UUID.fromString(raw) : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
