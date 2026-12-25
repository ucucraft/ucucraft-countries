package com.ucucraft.countries.claim;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.block.BlockBreakEvent;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.raid.RaidAction;
import com.ucucraft.countries.raid.RaidState;

public final class ClaimProtectionListener implements Listener {

    private static final String BYPASS_PERMISSION = "ucucraft.countries.admin.bypassclaim";

    private final Services services;
    private final Map<UUID, Long> lastMessage = new HashMap<>();

    public ClaimProtectionListener(Services services) {
        this.services = services;
    }

    /** Country owning the chunk, or null when the chunk is unowned or the player may act freely there. */
    private Country restrictedOwner(Player player, ChunkPos pos) {
        if (!services.config.claimProtectionEnabled() || player.hasPermission(BYPASS_PERMISSION)) {
            return null;
        }
        UUID ownerId = services.claims.ownerOf(pos);
        if (ownerId == null) {
            return null;
        }
        Country owner = services.countries.getById(ownerId);
        if (owner != null && owner.isMember(player.getUniqueId())) {
            return null;
        }
        return owner;
    }

    /** True when the player's country is allied with the owner and the owner lets its allies do this. */
    private boolean allyAllowed(Player player, Country owner, RaidAction action) {
        Country own = services.countries.getByPlayer(player.getUniqueId());
        return own != null && owner.isAllied(own.getId())
                && AllyAccess.of(owner, own.getId(), services.config.allianceDefaultAccess()).permits(action);
    }

    /** The alliance holding the chunk when the player is no citizen of one of its members, else null. */
    private com.ucucraft.countries.alliance.Alliance foreignAlliance(Player player, ChunkPos pos) {
        if (!services.config.claimProtectionEnabled() || player.hasPermission(BYPASS_PERMISSION)) {
            return null;
        }
        com.ucucraft.countries.alliance.Alliance alliance = services.alliances.byId(services.claims.allianceOf(pos));
        if (alliance == null) {
            return null;
        }
        Country own = services.countries.getByPlayer(player.getUniqueId());
        return own != null && alliance.isMember(own.getId()) ? null : alliance;
    }

    /** Alliance land, or land some country owns. */
    private boolean claimed(Block block) {
        ChunkPos pos = ChunkPos.of(block.getLocation());
        return services.claims.ownerOf(pos) != null || services.claims.allianceOf(pos) != null;
    }

    /** Why an outsider is stopped: a message key and its placeholders. */
    private record Denial(String key, String... placeholders) {
    }

    /** What stops this player here, or null; open land lets raiders through within the allow switches. */
    private Denial denial(Player player, Block block, RaidAction action) {
        ChunkPos pos = ChunkPos.of(block.getLocation());
        if (services.config.claimProtectionEnabled() && !player.hasPermission(BYPASS_PERMISSION)) {
            switch (services.battles.verdict(player, block, action)) {
                case ALLOW -> {
                    return null;
                }
                case DENY -> {
                    return new Denial(services.battles.denyKey(player, block));
                }
                case NONE -> { }
            }
        }
        com.ucucraft.countries.alliance.Alliance alliance = foreignAlliance(player, pos);
        if (alliance != null) {
            return new Denial("claim-protected-alliance", "alliance", alliance.getName());
        }
        Country owner = restrictedOwner(player, pos);
        if (owner == null || allyAllowed(player, owner, action) || services.raids.permits(player, owner, action)) {
            return null;
        }
        return new Denial(services.raids.denyKey(player, owner, action), "country", owner.getName());
    }

    /** True when the outsider is stopped; tells them why. */
    private boolean blocked(Player player, Block block, RaidAction action) {
        Denial denial = denial(player, block, action);
        if (denial != null) {
            notifyKey(player, denial.key(), denial.placeholders());
        }
        return denial != null;
    }

    /** True when this container won't open for the player, without telling them. */
    public boolean locked(Player player, Block container) {
        return services.config.claimProtectionContainers() && denial(player, container, RaidAction.CONTAINER) != null;
    }

    /** The outsider owner of the block's land when the action went through as a raid, else null. */
    private Country raided(Player player, Block block, RaidAction action) {
        UUID ownerId = services.claims.ownerOf(ChunkPos.of(block.getLocation()));
        Country owner = ownerId != null ? services.countries.getById(ownerId) : null;
        return owner == null || services.battles.at(block.getLocation()) != null || services.raids.exempt(player, owner)
                || allyAllowed(player, owner, action) ? null : owner;
    }

    private void notify(Player player, Country owner, String key) {
        String name = owner != null ? owner.getName() : services.messages.text("claim-wilderness");
        notifyKey(player, key, "country", name);
    }

    private void notifyKey(Player player, String key, String... placeholders) {
        long now = System.currentTimeMillis();
        Long last = lastMessage.get(player.getUniqueId());
        if (last != null && now - last < 1500L) {
            return;
        }
        lastMessage.put(player.getUniqueId(), now);
        services.messages.send(player, key, placeholders);
    }

    private static boolean isContainer(Block block) {
        return block.getState(false) instanceof Container;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (!services.config.claimProtectionBuild()) {
            return;
        }
        Block block = event.getBlock();
        if (blocked(event.getPlayer(), block, isContainer(block) ? RaidAction.BREAK_CONTAINER : RaidAction.BREAK)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!services.config.claimProtectionBuild() || services.breach.isCharge(event.getItemInHand())) {
            return;
        }
        if (blocked(event.getPlayer(), event.getBlock(), RaidAction.PLACE)) {
            event.setCancelled(true);
        }
    }

    private boolean isProtectedInteraction(Block block) {
        if (isContainer(block)) {
            return true;
        }
        return Tag.DOORS.isTagged(block.getType())
                || Tag.TRAPDOORS.isTagged(block.getType())
                || Tag.FENCE_GATES.isTagged(block.getType())
                || Tag.BUTTONS.isTagged(block.getType())
                || Tag.PRESSURE_PLATES.isTagged(block.getType())
                || block.getType().name().equals("LEVER");
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (!services.config.claimProtectionContainers()
                || event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.getClickedBlock() == null
                || !isProtectedInteraction(event.getClickedBlock())) {
            return;
        }
        Block block = event.getClickedBlock();
        if (blocked(event.getPlayer(), block, isContainer(block) ? RaidAction.CONTAINER : RaidAction.DOOR)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        if (!services.config.claimProtectionBuckets()) {
            return;
        }
        if (blocked(event.getPlayer(), event.getBlock(), RaidAction.BUCKET)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (!services.config.claimProtectionBuckets()) {
            return;
        }
        if (blocked(event.getPlayer(), event.getBlock(), RaidAction.BUCKET)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent event) {
        if (!services.config.claimProtectionBuild() || !(event.getRemover() instanceof Player player)) {
            return;
        }
        if (blocked(player, event.getEntity().getLocation().getBlock(), RaidAction.ENTITY)) {
            event.setCancelled(true);
        }
    }

    /** Vanilla explosions spare claimed land unless it is open and the explosions switch is on. */
    private boolean spared(Block block) {
        if (services.claims.allianceOf(ChunkPos.of(block.getLocation())) != null) {
            return true;
        }
        UUID ownerId = services.claims.ownerOf(ChunkPos.of(block.getLocation()));
        if (ownerId == null) {
            return false;
        }
        Country owner = services.countries.getById(ownerId);
        return owner == null || !services.raids.settings().enabled()
                || !services.raids.settings().allows(RaidAction.EXPLOSION)
                || services.raids.state(owner) != RaidState.OPEN;
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        if (!services.config.claimProtectionExplosions() || services.breach.isChargeEntity(event.getEntity())) {
            return;
        }
        spare(event.blockList(), event.getEntity() instanceof org.bukkit.entity.TNTPrimed
                || event.getEntity() instanceof org.bukkit.entity.minecart.ExplosiveMinecart);
    }

    /** Battles decide about the blocks they cover, claims about the rest. */
    private void spare(List<Block> blocks, boolean tnt) {
        var battle = services.battles.blast(tnt);
        blocks.removeIf(block -> {
            Boolean spared = battle.spares(block);
            return spared != null ? spared : spared(block);
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (!services.config.claimProtectionExplosions()) {
            return;
        }
        spare(event.blockList(), false);
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        if (!services.config.claimProtectionFire()) {
            return;
        }
        UUID ownerId = services.claims.ownerOf(ChunkPos.of(event.getBlock().getLocation()));
        if (ownerId == null) {
            if (claimed(event.getBlock())) {
                event.setCancelled(true);
            }
            return;
        }
        Player player = event.getPlayer();
        Country owner = services.countries.getById(ownerId);
        if (player != null && owner != null && !owner.isMember(player.getUniqueId())
                && services.raids.permits(player, owner, RaidAction.FIRE)) {
            services.raids.acted(player, owner, RaidAction.FIRE);
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        if (!services.config.claimProtectionFire()) {
            return;
        }
        if (claimed(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent event) {
        if (!services.config.claimProtectionFire() || event.getSource().getType() != org.bukkit.Material.FIRE) {
            return;
        }
        if (claimed(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        if (!services.config.claimProtectionMobGriefing() || event.getEntity() instanceof Player) {
            return;
        }
        if (claimed(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    // ---- what raids did, once nothing else cancelled it ----

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void recordBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        RaidAction action = isContainer(block) ? RaidAction.BREAK_CONTAINER : RaidAction.BREAK;
        Country owner = raided(player, block, action);
        if (owner == null) {
            return;
        }
        services.raids.acted(player, owner, action);
        if (services.raids.settings().restoreEnabled()) {
            event.setDropItems(false);
            event.setExpToDrop(0);
            for (Block part : parts(block)) {
                services.raids.journal().record(owner.getId(), part, part.getState(), Material.AIR.createBlockData());
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void recordPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlockPlaced();
        Country owner = raided(player, block, RaidAction.PLACE);
        if (owner == null) {
            return;
        }
        services.raids.acted(player, owner, RaidAction.PLACE);
        if (services.raids.settings().restoreEnabled()) {
            services.raids.journal().record(owner.getId(), block, event.getBlockReplacedState(), block.getBlockData());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void recordInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null
                || event.useInteractedBlock() == org.bukkit.event.Event.Result.DENY
                || !isProtectedInteraction(event.getClickedBlock())) {
            return;
        }
        RaidAction action = isContainer(event.getClickedBlock()) ? RaidAction.CONTAINER : RaidAction.DOOR;
        Country owner = raided(event.getPlayer(), event.getClickedBlock(), action);
        if (owner != null) {
            services.raids.acted(event.getPlayer(), owner, action);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void recordBucket(PlayerBucketEmptyEvent event) {
        Country owner = raided(event.getPlayer(), event.getBlock(), RaidAction.BUCKET);
        if (owner != null) {
            services.raids.acted(event.getPlayer(), owner, RaidAction.BUCKET);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void recordHanging(HangingBreakByEntityEvent event) {
        if (event.getRemover() instanceof Player player) {
            Country owner = raided(player, event.getEntity().getLocation().getBlock(), RaidAction.ENTITY);
            if (owner != null) {
                services.raids.acted(player, owner, RaidAction.ENTITY);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void recordDeath(PlayerDeathEvent event) {
        services.raids.killed(event.getEntity(), event.getEntity().getKiller());
    }

    /** The block and the other half of a door, tall plant or bed, which break with it. */
    private static List<Block> parts(Block block) {
        List<Block> parts = new ArrayList<>(2);
        parts.add(block);
        BlockData data = block.getBlockData();
        if (data instanceof Bisected bisected) {
            Block other = block.getRelative(bisected.getHalf() == Bisected.Half.TOP ? BlockFace.DOWN : BlockFace.UP);
            if (other.getType() == block.getType()) {
                parts.add(other);
            }
        } else if (data instanceof Bed bed) {
            BlockFace toOther = bed.getPart() == Bed.Part.HEAD ? bed.getFacing().getOppositeFace() : bed.getFacing();
            Block other = block.getRelative(toOther);
            if (other.getType() == block.getType()) {
                parts.add(other);
            }
        }
        return parts;
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        if (damager instanceof org.bukkit.entity.Projectile projectile
                && projectile.getShooter() instanceof Player shooter) {
            damager = shooter;
        }
        Entity victim = event.getEntity();
        if (damager.equals(victim)) {
            return;
        }

        if (damager instanceof Player attacker && victim instanceof Player defender) {
            onPvp(event, attacker, defender);
            return;
        }
        if (services.config.claimProtectionBuild() && damager instanceof Player attacker
                && (victim instanceof Hanging || victim instanceof ArmorStand)) {
            if (blocked(attacker, victim.getLocation().getBlock(), RaidAction.ENTITY)) {
                event.setCancelled(true);
            }
        }
    }

    private void onPvp(EntityDamageByEntityEvent event, Player attacker, Player defender) {
        if (!services.config.claimPvpEnabled()) {
            return;
        }
        ChunkPos pos = ChunkPos.of(defender.getLocation());
        UUID ownerId = services.claims.ownerOf(pos);
        if (defender.hasPermission(BYPASS_PERMISSION) || attacker.hasPermission(BYPASS_PERMISSION)) {
            return;
        }
        com.ucucraft.countries.battle.Battle battle = services.battles.at(defender.getLocation());
        if (battle != null) {
            if (!services.battles.mayFight(battle, attacker, defender)) {
                event.setCancelled(true);
                notifyKey(attacker, "battle-no-fight");
            }
            return;
        }
        if (ownerId == null) {
            com.ucucraft.countries.alliance.Alliance alliance = services.alliances.byId(services.claims.allianceOf(pos));
            if (alliance != null && !"always-allowed".equals(services.config.claimPvpMode())) {
                Country a = services.countries.getByPlayer(attacker.getUniqueId());
                Country d = services.countries.getByPlayer(defender.getUniqueId());
                boolean war = a != null && d != null && a.isAtWar(d.getId());
                if ("always-blocked".equals(services.config.claimPvpMode()) || !war) {
                    event.setCancelled(true);
                    notifyKey(attacker, "claim-protected-alliance-pvp", "alliance", alliance.getName());
                }
            }
            return;
        }
        Country owner = services.countries.getById(ownerId);
        Country attackerCountry = services.countries.getByPlayer(attacker.getUniqueId());

        Country defenderCountry = services.countries.getByPlayer(defender.getUniqueId());

        if (owner != null && attackerCountry != null && owner.getId().equals(attackerCountry.getId())
                && (defenderCountry == null || !owner.isAtWar(defenderCountry.getId()))) {
            if (!services.config.claimPvpFriendlyFire()) {
                event.setCancelled(true);
                notify(attacker, owner, "claim-protected-pvp");
            }
            return;
        }

        String mode = services.config.claimPvpMode();
        boolean allowed = switch (mode) {
            case "always-allowed" -> true;
            case "always-blocked" -> false;
            // Raiders may fight on the land of a country they are at war with, and anyone at war with a
            // raider may hit back, on their own land or an ally's.
            default -> attackerCountry != null && (owner != null && owner.isAtWar(attackerCountry.getId())
                    || defenderCountry != null && attackerCountry.isAtWar(defenderCountry.getId()));
        };
        if (!allowed) {
            event.setCancelled(true);
            notify(attacker, owner, "claim-protected-pvp");
        }
    }
}
