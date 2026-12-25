package com.ucucraft.countries.raid;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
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
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.era.Era;
import com.ucucraft.countries.model.Country;

/**
 * A small, costly TNT that lights the moment it is placed and breaks blocks on open foreign land,
 * where vanilla TNT does nothing. It never breaks containers or immune blocks, and fizzles on land
 * that is closed (no citizen around who isn't AFK, unless {@code breach.closed-land}), in grace or
 * under a shield. The owners get an alert naming the raider's country.
 *
 * <p>Containers in the blast crack instead: a share of what they hold spills out, once per
 * container per raid. Charges are capped per raid on one target, per player per day and, for
 * crafting, per country per day.
 */
public final class BreachCharge implements Listener {

    /** Marks a charge lit in a battle: it only harms the land fought over. */
    private static final String BATTLE_TARGET = "battle";

    private final Services services;
    private final NamespacedKey itemKey;
    private final NamespacedKey placerKey;
    private final NamespacedKey recipeKey;
    /** The country whose per-raid count this charge was already charged to when it was lit. */
    private final NamespacedKey targetKey;
    private final DailyCounts counts;

    public BreachCharge(Services services) {
        this.services = services;
        this.itemKey = new NamespacedKey(services.plugin, "breach_charge");
        this.placerKey = new NamespacedKey(services.plugin, "breach_placer");
        this.recipeKey = new NamespacedKey(services.plugin, "breach_charge");
        this.targetKey = new NamespacedKey(services.plugin, "breach_target");
        this.counts = new DailyCounts(new java.io.File(services.plugin.getDataFolder(), "breach-limits.yml"),
                services.plugin.getLogger());
        counts.load();
    }

    /** Today's detonations per player and crafts per country. */
    public DailyCounts counts() {
        return counts;
    }

    private static boolean unlimited(Player player) {
        return player.hasPermission(RaidManager.BYPASS_PERMISSION);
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
        if (!settings().enabled() || !eraReached(player) || craftCapReached(player)) {
            event.getInventory().setResult(null);
        }
    }

    private boolean craftCapReached(Player player) {
        int cap = settings().limits().craftPerCountryDay();
        return cap > 0 && !unlimited(player)
                && counts.get(DailyCounts.CRAFTED, services.raids.chargeSide(player.getUniqueId())) >= cap;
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
            return;
        }
        if (settings().limits().craftPerCountryDay() <= 0 || unlimited(player)) {
            return;
        }
        if (event.isShiftClick()) {
            // A shift-click crafts as many as the grid allows, past the cap: one at a time instead.
            event.setCancelled(true);
            services.messages.send(player, "breach-craft-one");
            return;
        }
        if (craftCapReached(player)) {
            event.setCancelled(true);
            services.messages.send(player, "breach-limit-craft", "time", Durations.format(counts.millisToReset()));
            return;
        }
        counts.add(DailyCounts.CRAFTED, services.raids.chargeSide(player.getUniqueId()),
                Math.max(1, event.getRecipe().getResult().getAmount()));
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
        com.ucucraft.countries.battle.Battle battle = services.battles.at(block.getLocation());
        if (battle != null) {
            com.ucucraft.countries.battle.Side fights = services.battles.sideOf(battle, player.getUniqueId());
            if (fights == null || services.battles.livesOf(battle, fights, player.getUniqueId()) <= 0) {
                services.messages.send(player, "battle-no-fight");
            } else if (!services.battles.useCharge(battle, fights)) {
                services.messages.send(player, "battle-limit-charges",
                        "cap", String.valueOf(services.battles.settings().charges()));
            } else {
                light(player, block, event.getHand(), BATTLE_TARGET);
            }
            return;
        }
        UUID ownerId = services.claims.ownerOf(ChunkPos.of(block.getLocation()));
        Country owner = ownerId != null ? services.countries.getById(ownerId) : null;
        var alliance = ownerId != null ? null
                : services.alliances.byId(services.claims.allianceOf(ChunkPos.of(block.getLocation())));
        if (alliance != null && !unlimited(player)) {
            services.messages.send(player, "breach-fizzle-alliance", "alliance", alliance.getName());
            return;
        }
        if (owner != null && !owner.isMember(player.getUniqueId()) && services.raids.breachBlocked(owner)) {
            RaidState state = services.raids.state(owner);
            if (state == RaidState.CLOSED) {
                services.messages.send(player, "breach-fizzle-closed", "country", owner.getName());
            } else {
                services.messages.send(player, "breach-fizzle", "country", owner.getName(),
                        "state", services.messages.text("raid-state-" + state.id()));
            }
            return;
        }
        RaidSettings.Limits limits = settings().limits();
        boolean capped = !unlimited(player);
        if (capped && limits.perPlayerDay() > 0
                && counts.get(DailyCounts.DETONATED, player.getUniqueId()) >= limits.perPlayerDay()) {
            services.messages.send(player, "breach-limit-day", "time", Durations.format(counts.millisToReset()));
            return;
        }
        UUID side = services.raids.chargeSide(player.getUniqueId());
        boolean foreign = owner != null && !owner.isMember(player.getUniqueId());
        if (capped && foreign && limits.perRaid() > 0 && services.raids.chargesUsed(owner, side) >= limits.perRaid()) {
            services.messages.send(player, "breach-limit-raid", "country", owner.getName());
            return;
        }
        if (capped) {
            counts.add(DailyCounts.DETONATED, player.getUniqueId(), 1);
        }
        if (foreign) {
            services.raids.chargeLit(owner, side);
        }
        light(player, block, event.getHand(), !capped ? "*" : foreign ? owner.getId().toString() : null);
    }

    /** Takes one charge from the hand and sets it off at the block. */
    private void light(Player player, Block block, org.bukkit.inventory.EquipmentSlot slot, String target) {
        if (player.getGameMode() != GameMode.CREATIVE) {
            ItemStack hand = player.getInventory().getItem(slot);
            hand.setAmount(hand.getAmount() - 1);
            player.getInventory().setItem(slot, hand.getAmount() > 0 ? hand : null);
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
            if (target != null) {
                tnt.getPersistentDataContainer().set(targetKey, PersistentDataType.STRING, target);
            }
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
        RaidSettings.Breach b = raid.breach();
        UUID placer = placer(event.getEntity());
        String target = event.getEntity().getPersistentDataContainer().get(targetKey, PersistentDataType.STRING);
        UUID side = placer != null ? services.raids.chargeSide(placer) : null;
        Map<UUID, Boolean> withinCap = new HashMap<>();
        Map<Country, List<Block>> foreign = new HashMap<>();
        for (Iterator<Block> it = event.blockList().iterator(); it.hasNext(); ) {
            Block block = it.next();
            // Containers never break; they may crack below.
            if (b.immune().contains(block.getType()) || block.getState(false) instanceof Container
                    || services.battles.isCampBanner(block)) {
                it.remove();
                continue;
            }
            Land land = land(block, placer, side, target, withinCap);
            if (land.leaveAlone()) {
                it.remove();
            } else if (land.owner() != null) {
                foreign.computeIfAbsent(land.owner(), k -> new ArrayList<>()).add(block);
            }
        }
        Map<Country, Integer> cracked = new HashMap<>();
        if (b.lootPercent() > 0 && b.lootRadius() > 0) {
            for (Block block : containersAround(event.getLocation(), b.lootRadius())) {
                Country owner = land(block, placer, side, target, withinCap).owner();
                if (owner != null && services.raids.crack(owner, block) && spill(block, b) > 0) {
                    cracked.merge(owner, 1, Integer::sum);
                }
            }
        }
        boolean restore = raid.restoreEnabled() && raid.restoreBreach();
        Set<Country> hit = new HashSet<>(foreign.keySet());
        hit.addAll(cracked.keySet());
        for (Country owner : hit) {
            List<Block> blocks = foreign.getOrDefault(owner, List.of());
            if (restore) {
                // Recorded and cleared here, without drops, so the restore can't duplicate them.
                event.blockList().removeAll(blocks);
                for (Block block : blocks) {
                    BlockState snapshot = block.getState();
                    services.raids.journal().record(owner.getId(), block, snapshot, Material.AIR.createBlockData());
                    block.setType(Material.AIR, false);
                }
            }
            services.raids.breached(placer, owner, cracked.getOrDefault(owner, 0));
        }
    }

    /**
     * What a block's land means for a charge. {@code owner} is set for foreign land the charge
     * may damage. Neither set: the wilderness or the placer's own land, where it is plain TNT.
     * {@code leaveAlone}: alliance land, land in grace or under a shield, or land the placer's
     * side has used up its per-raid charges on.
     */
    private record Land(Country owner, boolean leaveAlone) {
        static final Land FREE = new Land(null, false);
        static final Land OFF = new Land(null, true);
    }

    private Land land(Block block, UUID placer, UUID side, String target, Map<UUID, Boolean> withinCap) {
        ChunkPos pos = ChunkPos.of(block.getLocation());
        com.ucucraft.countries.battle.Battle battle = services.battles.at(pos);
        if (battle != null && battle.land.contains(pos)) {
            // No restore, cracked chests or rating in a battle: it breaks what it reaches.
            return Land.FREE;
        }
        com.ucucraft.countries.battle.Battle camp = services.battles.campAt(pos);
        if (camp != null && !camp.running() || BATTLE_TARGET.equals(target) && services.claims.ownerOf(pos) != null) {
            return Land.OFF;
        }
        if (services.claims.allianceOf(pos) != null) {
            // Alliance land is common land: no one raids it.
            return Land.OFF;
        }
        UUID ownerId = services.claims.ownerOf(pos);
        Country owner = ownerId != null ? services.countries.getById(ownerId) : null;
        if (owner == null || (placer != null && owner.isMember(placer))) {
            return Land.FREE;
        }
        if (services.raids.breachBlocked(owner)
                || !withinCap.computeIfAbsent(owner.getId(), id -> withinCap(owner, side, target, placer))) {
            return Land.OFF;
        }
        return new Land(owner, false);
    }

    /** Containers within {@code radius} blocks of the blast, nearest first. */
    private static List<Block> containersAround(Location center, int radius) {
        List<Block> found = new ArrayList<>();
        Block middle = center.getBlock();
        int r2 = radius * radius;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dy * dy + dz * dz > r2) {
                        continue;
                    }
                    Block block = middle.getRelative(dx, dy, dz);
                    if (!block.getType().isAir() && block.getState(false) instanceof Container) {
                        found.add(block);
                    }
                }
            }
        }
        found.sort(java.util.Comparator.comparingDouble(bl -> bl.getLocation().add(0.5, 0.5, 0.5).distanceSquared(center)));
        return found;
    }

    /**
     * Whether this charge may still damage the owner's land under the per-raid cap. The land it
     * was lit on was counted then; any other land it reaches is counted now.
     */
    private boolean withinCap(Country owner, UUID side, String target, UUID placer) {
        int cap = settings().limits().perRaid();
        if (cap <= 0 || side == null || "*".equals(target) || owner.getId().toString().equals(target)) {
            return true;
        }
        if (services.raids.chargesUsed(owner, side) >= cap) {
            Player p = placer != null ? Bukkit.getPlayer(placer) : null;
            if (p != null) {
                services.messages.send(p, "breach-limit-raid", "country", owner.getName());
            }
            return false;
        }
        services.raids.chargeLit(owner, side);
        return true;
    }

    /** Spills a share of the container's items next to it; returns how many items came out. */
    private int spill(Block block, RaidSettings.Breach b) {
        if (!(block.getState(false) instanceof Container container)) {
            return 0;
        }
        // One half of a double chest at a time: each half is its own block and cracks on its own.
        Inventory inventory = container instanceof Chest chest ? chest.getBlockInventory() : container.getInventory();
        ItemStack[] contents = inventory.getContents();
        int[] amounts = new int[contents.length];
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            amounts[i] = item == null || item.getType().isAir() || b.lootNever().contains(item.getType()) ? 0 : item.getAmount();
        }
        int[] take = CrackLoot.pick(amounts, b.lootPercent(), ThreadLocalRandom.current());
        Location at = block.getLocation().add(0.5, 0.5, 0.5);
        int total = 0;
        for (int i = 0; i < contents.length; i++) {
            if (take[i] <= 0) {
                continue;
            }
            ItemStack out = contents[i].clone();
            out.setAmount(take[i]);
            int left = contents[i].getAmount() - take[i];
            if (left > 0) {
                contents[i].setAmount(left);
            } else {
                contents[i] = null;
            }
            block.getWorld().dropItemNaturally(at, out);
            total += take[i];
        }
        if (total > 0) {
            inventory.setContents(contents);
        }
        return total;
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
