package com.ucucraft.countries.path;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import io.papermc.paper.event.player.PlayerTradeEvent;
import org.bukkit.Bukkit;
import org.bukkit.EntityEffect;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockReceiveGameEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.EntityTargetEvent.TargetReason;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import com.ucucraft.countries.claim.ClaimManager;
import com.ucucraft.countries.config.Messages;
import com.ucucraft.countries.manager.CountryManager;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.path.buff.PerkBuff;
import com.ucucraft.countries.path.buff.PerkBuff.Perk;

/** The path effects that change what an action does: see {@link PerkBuff.Perk}. */
public final class PathPerkListener implements Listener, Runnable {

    private static final int COMBO_MILLIS = 4000;
    private static final Map<Material, Material> SMELTED = Map.of(Material.RAW_IRON, Material.IRON_INGOT,
            Material.RAW_COPPER, Material.COPPER_INGOT, Material.RAW_GOLD, Material.GOLD_INGOT);
    private static final Map<Material, Material> SEEDS = Map.of(Material.WHEAT, Material.WHEAT_SEEDS,
            Material.CARROTS, Material.CARROT, Material.POTATOES, Material.POTATO,
            Material.BEETROOTS, Material.BEETROOT_SEEDS, Material.NETHER_WART, Material.NETHER_WART);
    /** Cheap blocks only: a refund on anything worth crafting back would print money. */
    private static final Set<Material> REFUNDED_EXTRA = Set.of(Material.COBBLESTONE, Material.STONE, Material.SMOOTH_STONE,
            Material.COBBLED_DEEPSLATE, Material.DEEPSLATE_BRICKS, Material.DEEPSLATE_TILES, Material.BRICKS,
            Material.MUD_BRICKS, Material.GLASS, Material.TERRACOTTA, Material.SANDSTONE, Material.SMOOTH_SANDSTONE);

    private record Combo(UUID target, int hits, long at) {
    }

    private final Plugin plugin;
    private final PathManager paths;
    private final CountryManager countries;
    private final ClaimManager claims;
    private final Messages lang;
    /** Players whose own perk is breaking blocks right now, so it doesn't start again. */
    private final Set<UUID> breaking = new HashSet<>();
    private final Map<UUID, Combo> combos = new HashMap<>();
    private final Map<UUID, Long> stands = new HashMap<>();
    private final Map<UUID, Long> chimes = new HashMap<>();

    public PathPerkListener(Plugin plugin, PathManager paths, CountryManager countries, ClaimManager claims, Messages lang) {
        this.plugin = plugin;
        this.paths = paths;
        this.countries = countries;
        this.claims = claims;
        this.lang = lang;
    }

    // ---- lookups ----

    /** The player's active perks of that kind whose chance came up. */
    private List<PerkBuff> rolled(Player player, Perk perk) {
        Country country = countries.getByPlayer(player.getUniqueId());
        if (country == null) {
            return List.of();
        }
        List<PerkBuff> found = new ArrayList<>();
        for (PerkBuff buff : paths.active(player, country, PerkBuff.class)) {
            if (buff.perk() == perk && ThreadLocalRandom.current().nextDouble() < buff.chance()) {
                found.add(buff);
            }
        }
        return found;
    }

    private PerkBuff first(Player player, Perk perk) {
        List<PerkBuff> found = rolled(player, perk);
        return found.isEmpty() ? null : found.getFirst();
    }

    private boolean has(Player player, Perk perk) {
        return first(player, perk) != null;
    }

    private static boolean mines(Player player) {
        return player.getGameMode() == GameMode.SURVIVAL;
    }

    private static void effect(LivingEntity target, PerkBuff buff) {
        target.addPotionEffect(new PotionEffect(buff.potion(), buff.seconds() * 20, buff.amplifier()));
    }

    // ---- fighting ----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player) || event.getCause() != DamageCause.ENTITY_ATTACK
                || !(event.getEntity() instanceof LivingEntity target) || player.getAttackCooldown() < 0.9f) {
            return;
        }
        double multiplier = 1;
        var health = target.getAttribute(Attribute.MAX_HEALTH);
        if (health != null && target.getHealth() >= health.getValue()) {
            for (PerkBuff buff : rolled(player, Perk.OPENER)) {
                multiplier += buff.value();
            }
        }
        PerkBuff combo = first(player, Perk.COMBO);
        if (combo != null) {
            long now = System.currentTimeMillis();
            Combo last = combos.get(player.getUniqueId());
            int hits = last != null && last.target().equals(target.getUniqueId()) && now - last.at() < COMBO_MILLIS
                    ? last.hits() + 1 : 1;
            if (hits >= Math.max(2, combo.limit())) {
                multiplier += combo.value();
                target.getWorld().playSound(target.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.PLAYERS, 0.8f, 0.7f);
                hits = 0;
            }
            combos.put(player.getUniqueId(), new Combo(target.getUniqueId(), hits, now));
        }
        if (multiplier != 1) {
            event.setDamage(event.getDamage() * multiplier);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    @SuppressWarnings("deprecation") // the only way to tell what a shield took
    public void onHitLanded(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity target)) {
            return;
        }
        Player attacker = event.getDamager() instanceof Player direct ? direct
                : event.getDamager() instanceof AbstractArrow arrow && arrow.getShooter() instanceof Player shooter ? shooter : null;
        boolean arrow = event.getDamager() instanceof AbstractArrow;
        boolean blocked = target instanceof Player && event.isApplicable(EntityDamageEvent.DamageModifier.BLOCKING)
                && event.getDamage(EntityDamageEvent.DamageModifier.BLOCKING) < 0;
        if (blocked) {
            guard((Player) target, event.getDamager());
            return;
        }
        if (attacker == null || attacker.equals(target) || event.getFinalDamage() <= 0) {
            return;
        }
        if (arrow) {
            rolled(attacker, Perk.ARROW_EFFECT).forEach(buff -> effect(target, buff));
            rolled(attacker, Perk.ARROW_RUSH).forEach(buff -> effect(attacker, buff));
        } else if (event.getCause() == DamageCause.ENTITY_ATTACK) {
            rolled(attacker, Perk.HIT_EFFECT).forEach(buff -> effect(target, buff));
        }
    }

    private void guard(Player holder, Entity source) {
        if (source instanceof Projectile projectile) {
            if (projectile.getShooter() instanceof LivingEntity shooter && !shooter.equals(holder)) {
                rolled(holder, Perk.SHIELD_MARK).forEach(buff -> effect(shooter, buff));
            }
            return;
        }
        PerkBuff bash = source instanceof LivingEntity ? first(holder, Perk.SHIELD_BASH) : null;
        if (bash != null) {
            Vector away = source.getLocation().toVector().subtract(holder.getLocation().toVector()).setY(0);
            if (away.lengthSquared() > 0.01) {
                Vector push = away.normalize().multiply(bash.value()).setY(0.3);
                // Next tick, past the game's own knockback.
                Bukkit.getScheduler().runTask(plugin, () -> source.setVelocity(push));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onKillingBlow(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (event.getCause() == DamageCause.FALL && has(player, Perk.SOFT_LANDING)) {
            event.setCancelled(true);
            return;
        }
        if (event.getFinalDamage() < player.getHealth() + player.getAbsorptionAmount() || event.getCause() == DamageCause.VOID
                || event.getCause() == DamageCause.KILL || event.getCause() == DamageCause.WORLD_BORDER
                || player.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                || player.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING) {
            return;
        }
        PerkBuff stand = first(player, Perk.LAST_STAND);
        long now = System.currentTimeMillis();
        if (stand == null || stands.getOrDefault(player.getUniqueId(), 0L) > now) {
            return;
        }
        stands.put(player.getUniqueId(), now + stand.seconds() * 1000L);
        event.setCancelled(true);
        player.setHealth(Math.min(player.getHealth(), 2));
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 100, 1));
        player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 40, 2));
        player.playEffect(EntityEffect.PROTECTED_FROM_DEATH);
        lang.send(player, "perk-last-stand", "minutes", String.valueOf(Math.max(1, stand.seconds() / 60)));
    }

    @EventHandler(ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player player && event.shouldConsumeItem() && has(player, Perk.ARROW_RETURN)
                && event.getProjectile() instanceof AbstractArrow arrow
                && arrow.getPickupStatus() == AbstractArrow.PickupStatus.ALLOWED && event.getConsumable() != null
                && event.getConsumable().getType() == Material.ARROW) {
            event.setConsumeItem(false);
            arrow.setPickupStatus(AbstractArrow.PickupStatus.CREATIVE_ONLY);
            player.updateInventory();
        }
    }

    /** Before the plugins that add trophies, so only the creature's plain drops double. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || event.getEntity() instanceof Player) {
            return;
        }
        boolean hostile = event.getEntity() instanceof Enemy;
        PerkBuff.Victims kind = hostile ? PerkBuff.Victims.HOSTILE
                : event.getEntity() instanceof Animals ? PerkBuff.Victims.ANIMALS : null;
        if (rolled(killer, Perk.DOUBLE_LOOT).stream().anyMatch(buff -> buff.victims() == kind)) {
            List<ItemStack> more = new ArrayList<>();
            for (ItemStack drop : event.getDrops()) {
                if (drop.getMaxStackSize() > 1 && !drop.hasItemMeta()) {
                    more.add(drop.clone());
                }
            }
            event.getDrops().addAll(more);
        }
        if (hostile && has(killer, Perk.BOUNTY)) {
            event.getDrops().add(new ItemStack(Material.EMERALD));
        }
    }

    // ---- unseen ----

    @EventHandler(ignoreCancelled = true)
    public void onSculk(BlockReceiveGameEvent event) {
        Entity source = event.getEntity();
        Player player = source instanceof Player direct ? direct
                : source instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter ? shooter : null;
        if (player != null && has(player, Perk.SCULK_SILENCE)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (!(event.getTarget() instanceof Player player) || !(event.getEntity() instanceof Enemy)
                || !(event.getEntity() instanceof LivingEntity monster)
                || event.getReason() != TargetReason.CLOSEST_PLAYER && event.getReason() != TargetReason.CLOSEST_ENTITY) {
            return;
        }
        var health = monster.getAttribute(Attribute.MAX_HEALTH);
        PerkBuff truce = first(player, Perk.MOB_TRUCE);
        if (truce != null && health != null && health.getValue() <= truce.value()) {
            event.setCancelled(true);
        }
    }

    // ---- working ----

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        Material type = block.getType();
        if (!mines(player) || breaking.contains(player.getUniqueId())) {
            return;
        }
        ItemStack tool = player.getInventory().getItemInMainHand();
        List<Block> more = List.of();
        if (Tag.ITEMS_PICKAXES.isTagged(tool.getType())) {
            if (ore(type) && !player.isSneaking()) {
                PerkBuff vein = first(player, Perk.VEIN);
                more = vein == null ? more : connected(block, vein.limit(), false);
            } else if (plainStone(type)) {
                chime(player, block);
                more = player.isSneaking() && has(player, Perk.TUNNEL) ? face(player, block) : more;
            }
        } else if (Tag.ITEMS_AXES.isTagged(tool.getType()) && Tag.LOGS.isTagged(type) && !player.isSneaking()) {
            PerkBuff tree = first(player, Perk.TREE);
            more = tree == null ? more : connected(block, tree.limit(), true);
        }
        if (more.isEmpty()) {
            return;
        }
        List<Block> blocks = more;
        // Next tick: the block that started it is gone by then.
        Bukkit.getScheduler().runTask(plugin, () -> breakAll(player, blocks, tool.getType()));
    }

    /** Each block goes through the player's own break, so protection, drops and wear all apply. */
    private void breakAll(Player player, List<Block> blocks, Material tool) {
        if (!player.isOnline() || !breaking.add(player.getUniqueId())) {
            return;
        }
        try {
            for (Block block : blocks) {
                if (player.getInventory().getItemInMainHand().getType() != tool) {
                    return;
                }
                if (!block.isEmpty()) {
                    player.breakBlock(block);
                }
            }
        } finally {
            breaking.remove(player.getUniqueId());
        }
    }

    static boolean ore(Material type) {
        return type.name().endsWith("_ORE");
    }

    private static boolean plainStone(Material type) {
        return Tag.BASE_STONE_OVERWORLD.isTagged(type) || Tag.BASE_STONE_NETHER.isTagged(type);
    }

    /** Stone and deepslate variants of one ore count as the same vein. */
    private static String family(Material type) {
        return type.name().replace("DEEPSLATE_", "");
    }

    /** Touching blocks of the same kind; a tree has to carry leaves that grew there, so log houses stay whole. */
    private static List<Block> connected(Block start, int limit, boolean tree) {
        String family = family(start.getType());
        List<Block> found = new ArrayList<>();
        Set<Block> seen = new HashSet<>(Set.of(start));
        ArrayDeque<Block> queue = new ArrayDeque<>(seen);
        boolean leaves = false;
        while (!queue.isEmpty() && found.size() < limit) {
            Block at = queue.poll();
            for (int x = -1; x <= 1; x++) {
                for (int y = tree ? 0 : -1; y <= 1; y++) {
                    for (int z = -1; z <= 1; z++) {
                        Block next = at.getRelative(x, y, z);
                        if (next.getBlockData() instanceof Leaves grown && !grown.isPersistent()) {
                            leaves = true;
                        }
                        if (found.size() < limit && family(next.getType()).equals(family) && seen.add(next)) {
                            found.add(next);
                            queue.add(next);
                        }
                    }
                }
            }
        }
        return tree && !leaves ? List.of() : found;
    }

    private static List<Block> face(Player player, Block center) {
        RayTraceResult hit = player.rayTraceBlocks(8, FluidCollisionMode.NEVER);
        BlockFace side = hit == null || hit.getHitBlockFace() == null ? player.getFacing() : hit.getHitBlockFace();
        List<Block> blocks = new ArrayList<>();
        for (int a = -1; a <= 1; a++) {
            for (int b = -1; b <= 1; b++) {
                Block next = side.getModY() != 0 ? center.getRelative(a, 0, b)
                        : side.getModX() != 0 ? center.getRelative(0, a, b) : center.getRelative(a, b, 0);
                if ((a != 0 || b != 0) && plainStone(next.getType())) {
                    blocks.add(next);
                }
            }
        }
        return blocks;
    }

    /** Higher the closer the gem is; it says that there is one, not where. */
    private void chime(Player player, Block block) {
        long now = System.currentTimeMillis();
        PerkBuff sense = now < chimes.getOrDefault(player.getUniqueId(), 0L) ? null : first(player, Perk.ORE_SENSE);
        if (sense == null) {
            return;
        }
        chimes.put(player.getUniqueId(), now + sense.seconds() * 1000L);
        int range = Math.min(8, sense.limit());
        int nearest = Integer.MAX_VALUE;
        for (int x = -range; x <= range; x++) {
            for (int y = -range; y <= range; y++) {
                for (int z = -range; z <= range; z++) {
                    int away = Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z)));
                    if (away < nearest && block.getWorld().isChunkLoaded((block.getX() + x) >> 4, (block.getZ() + z) >> 4)) {
                        Material type = block.getRelative(x, y, z).getType();
                        if (Tag.DIAMOND_ORES.isTagged(type) || Tag.EMERALD_ORES.isTagged(type)) {
                            nearest = away;
                        }
                    }
                }
            }
        }
        if (nearest <= range) {
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.BLOCKS, 1.5f,
                    2f - 1.2f * nearest / Math.max(1, range));
        }
    }

    /** After the yield bonuses, so a smelted or pocketed drop already carries them. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrops(BlockDropItemEvent event) {
        Player player = event.getPlayer();
        if (!mines(player)) {
            return;
        }
        Material broken = event.getBlockState().getType();
        if (SEEDS.containsKey(broken) && event.getBlockState().getBlockData() instanceof Ageable crop
                && crop.getAge() == crop.getMaximumAge() && has(player, Perk.REPLANT)) {
            replant(event, broken);
        }
        if (ore(broken) && has(player, Perk.SMELT)) {
            for (Item item : event.getItems()) {
                Material ingot = SMELTED.get(item.getItemStack().getType());
                if (ingot != null) {
                    item.setItemStack(new ItemStack(ingot, item.getItemStack().getAmount()));
                }
            }
        }
        if (has(player, Perk.MAGNET)) {
            event.getItems().removeIf(item -> {
                Map<Integer, ItemStack> left = player.getInventory().addItem(item.getItemStack());
                if (left.isEmpty()) {
                    return true;
                }
                item.setItemStack(left.values().iterator().next());
                return false;
            });
        }
    }

    private void replant(BlockDropItemEvent event, Material crop) {
        for (Item item : event.getItems()) {
            ItemStack stack = item.getItemStack();
            if (stack.getType() != SEEDS.get(crop) || stack.hasItemMeta()) {
                continue;
            }
            if (stack.getAmount() > 1) {
                stack.setAmount(stack.getAmount() - 1);
                item.setItemStack(stack);
            } else {
                event.getItems().remove(item);
            }
            Block block = event.getBlock();
            Material soil = crop == Material.NETHER_WART ? Material.SOUL_SAND : Material.FARMLAND;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (block.isEmpty() && block.getRelative(BlockFace.DOWN).getType() == soil) {
                    block.setType(crop);
                } else {
                    block.getWorld().dropItemNaturally(block.getLocation(), new ItemStack(SEEDS.get(crop)));
                }
            });
            return;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Material type = event.getBlockPlaced().getType();
        ItemStack used = event.getItemInHand();
        if (mines(event.getPlayer()) && !used.hasItemMeta() && used.getType() == type
                && (Tag.PLANKS.isTagged(type) || Tag.STONE_BRICKS.isTagged(type) || Tag.WOODEN_STAIRS.isTagged(type)
                || Tag.WOODEN_SLABS.isTagged(type) || REFUNDED_EXTRA.contains(type)) && has(event.getPlayer(), Perk.REFUND)) {
            Player player = event.getPlayer();
            Bukkit.getScheduler().runTask(plugin, () -> player.getInventory().addItem(new ItemStack(type)).values()
                    .forEach(left -> player.getWorld().dropItem(player.getLocation(), left)));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onWear(PlayerItemDamageEvent event) {
        ItemStack item = event.getItem();
        if ((Tag.ITEMS_PICKAXES.isTagged(item.getType()) || Tag.ITEMS_AXES.isTagged(item.getType())
                || Tag.ITEMS_SHOVELS.isTagged(item.getType()) || Tag.ITEMS_HOES.isTagged(item.getType()))
                && has(event.getPlayer(), Perk.TOOL_CARE)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreed(EntityBreedEvent event) {
        if (event.getBreeder() instanceof Player player && event.getEntity() instanceof Animals child && has(player, Perk.TWINS)) {
            Location at = child.getLocation();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (child.isValid()) {
                    child.copy(at);
                }
            });
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTrade(PlayerTradeEvent event) {
        if (has(event.getPlayer(), Perk.FREE_TRADE)) {
            event.setIncreaseTradeUses(false);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player && event.getFoodLevel() < player.getFoodLevel() && has(player, Perk.THRIFT)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        PerkBuff keep = event.getKeepLevel() ? null : first(event.getPlayer(), Perk.KEEP_LEVELS);
        if (keep != null) {
            double share = Math.min(1, keep.value());
            event.setNewLevel((int) Math.floor(event.getPlayer().getLevel() * share));
            event.setDroppedExp((int) (event.getDroppedExp() * (1 - share)));
        }
    }

    // ---- the country's land ----

    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL || !(event.getEntity() instanceof Enemy)) {
            return;
        }
        Country owner = ownerAt(event.getLocation());
        if (owner != null && landPerk(owner, Perk.QUIET_LAND) != null) {
            event.setCancelled(true);
        }
    }

    @Override
    public void run() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.ADVENTURE) {
                continue;
            }
            Country owner = ownerAt(player.getLocation());
            if (owner == null || owner.isMember(player.getUniqueId()) || owner.getTrusted().contains(player.getUniqueId())) {
                continue;
            }
            Country own = countries.getByPlayer(player.getUniqueId());
            PerkBuff glow = own != null && owner.isAllied(own.getId()) ? null : landPerk(owner, Perk.INTRUDER_GLOW);
            if (glow != null) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 60, 0, true, false, true));
            }
        }
    }

    private Country ownerAt(Location at) {
        UUID owner = claims.ownerOf(ChunkPos.of(at));
        return owner == null ? null : countries.getById(owner);
    }

    private PerkBuff landPerk(Country country, Perk perk) {
        if (!paths.enabled()) {
            return null;
        }
        for (PerkBuff buff : paths.registry().buffs(country, PerkBuff.class)) {
            if (buff.perk() == perk) {
                return buff;
            }
        }
        return null;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        combos.remove(event.getPlayer().getUniqueId());
        chimes.remove(event.getPlayer().getUniqueId());
        stands.values().removeIf(until -> until < System.currentTimeMillis());
    }
}
