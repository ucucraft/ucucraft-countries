package com.ucucraft.countries.battle;

import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.data.type.Ladder;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.ChunkPos;

/** What players do in and around battles: siege ladders, the camp banner, the white flag, dying and leaving. */
public final class BattleListener implements Listener {

    private static final int LADDER_COOLDOWN_TICKS = 20;

    private final Services services;
    private final BattleManager battles;

    public BattleListener(Services services) {
        this.services = services;
        this.battles = services.battles;
    }

    // ---- siege ladders ----

    @EventHandler(priority = EventPriority.LOW)
    public void onLadder(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || !battles.items().isSiegeLadder(event.getItem())) {
            return;
        }
        // Never placed as a plain ladder, whatever happens next.
        event.setUseItemInHand(Event.Result.DENY);
        Player player = event.getPlayer();
        Block wall = event.getClickedBlock();
        Battle b = battles.at(wall.getLocation());
        if (b == null || battles.sideOf(b, player.getUniqueId()) != Side.ATTACK
                || battles.livesOf(b, Side.ATTACK, player.getUniqueId()) <= 0) {
            battles.notice(player, "battle-ladder-only-attack");
            return;
        }
        event.setCancelled(true);
        if (player.hasCooldown(event.getItem())) {
            return;
        }
        if (!b.land.contains(ChunkPos.of(wall.getLocation()))) {
            battles.notice(player, "battle-ladder-only-attack");
            return;
        }
        BlockFace face = event.getBlockFace();
        BattleRules.Column column = face.getModY() != 0 || !mayStand(b, wall.getRelative(face)) ? null
                : BattleRules.column(wall.getY(), battles.settings().ladder().height(), y -> fits(at(wall, y), face));
        if (column == null) {
            battles.notice(player, "battle-ladder-no-wall");
            return;
        }
        player.setCooldown(event.getItem(), LADDER_COOLDOWN_TICKS);
        for (int i = 0; i < column.count(); i++) {
            Block cell = at(wall, column.from() + i).getRelative(face);
            Ladder ladder = (Ladder) Material.LADDER.createBlockData();
            ladder.setFacing(face);
            ladder.setWaterlogged(cell.getType() == Material.WATER);
            cell.setBlockData(ladder);
        }
        if (player.getGameMode() != GameMode.CREATIVE) {
            event.getItem().subtract();
        }
        Location sound = wall.getRelative(face).getLocation().add(0.5, 0.5, 0.5);
        wall.getWorld().playSound(sound, Sound.BLOCK_LADDER_PLACE, 1.5f, 0.7f);
        wall.getWorld().playSound(sound, Sound.ITEM_ARMOR_EQUIP_CHAIN, 1.2f, 0.6f);
    }

    private static Block at(Block wall, int y) {
        return wall.getWorld().getBlockAt(wall.getX(), y, wall.getZ());
    }

    /** The ladder may lean on the wall at this height: the wall holds it and nothing is in its place. */
    private static boolean fits(Block wall, BlockFace face) {
        Block cell = wall.getRelative(face);
        return wall.getY() >= wall.getWorld().getMinHeight() && wall.getY() < wall.getWorld().getMaxHeight()
                && cell.isReplaceable() && cell.getType() != Material.LAVA
                && wall.getBlockData().isFaceSturdy(face, BlockSupport.FULL);
    }

    /** The ladder itself stands on the land fought over, or on land nobody else owns. */
    private boolean mayStand(Battle b, Block cell) {
        ChunkPos pos = ChunkPos.of(cell.getLocation());
        UUID owner = services.claims.ownerOf(pos);
        return b.land.contains(pos) || owner == null && services.claims.allianceOf(pos) == null
                || b.attacker.equals(owner);
    }

    // ---- the white flag and the camp banner ----

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlaceFlag(BlockPlaceEvent event) {
        if (battles.items().isWhiteFlag(event.getItemInHand())) {
            battles.flags().placed(event);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlaceCamp(BlockPlaceEvent event) {
        if (!battles.items().isCampBanner(event.getItemInHand())) {
            return;
        }
        String refusal = battles.settings().enabled() ? battles.campRefusal(event.getPlayer(), event.getBlockPlaced()) : "battle-disabled";
        if (refusal != null) {
            event.setCancelled(true);
            services.messages.send(event.getPlayer(), refusal, battles.campPlaceholders(event.getPlayer()));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterPlace(BlockPlaceEvent event) {
        if (battles.items().isCampBanner(event.getItemInHand())) {
            battles.campPlaced(event.getPlayer(), event.getBlockPlaced());
        } else {
            battles.campChanged(event.getPlayer(), event.getBlockPlaced(), true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreakBanner(BlockBreakEvent event) {
        if (battles.isCampBanner(event.getBlock()) || battles.flags().isStanding(event.getBlock())) {
            event.setDropItems(false);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (battles.flags().isStanding(block)) {
            battles.flags().broken(block);
        } else if (battles.isCampBanner(block)) {
            Battle b = battles.campAt(ChunkPos.of(block.getLocation()));
            if (!b.running() && event.getPlayer().getGameMode() != GameMode.CREATIVE) {
                block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), battles.items().campBanner(1));
            }
            battles.campBroken(block);
        } else {
            battles.campChanged(event.getPlayer(), block, false);
        }
    }

    // ---- the flag stays with its carrier ----

    private boolean flag(ItemStack item) {
        return battles.items().isWhiteFlag(item);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (flag(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
            battles.notice(event.getPlayer(), "battle-flag-kept");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        ItemStack swapped = event.getClick() == ClickType.NUMBER_KEY
                ? event.getWhoClicked().getInventory().getItem(event.getHotbarButton())
                : event.getClick() == ClickType.SWAP_OFFHAND ? event.getWhoClicked().getInventory().getItemInOffHand() : null;
        boolean moved = flag(event.getCurrentItem()) || flag(event.getCursor()) || flag(swapped);
        if (moved && (event.getView().getTopInventory().getType() != InventoryType.CRAFTING
                || bundle(event.getCurrentItem()) || bundle(event.getCursor()))) {
            event.setCancelled(true);
        }
    }

    private static boolean bundle(ItemStack item) {
        return item != null && item.getType().name().endsWith("BUNDLE");
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (flag(event.getOldCursor()) && event.getView().getTopInventory().getType() != InventoryType.CRAFTING) {
            event.setCancelled(true);
        }
    }

    /** No item frames, armour stands or allays. */
    @EventHandler(ignoreCancelled = true)
    public void onGive(PlayerInteractEntityEvent event) {
        if (flag(inHand(event.getPlayer(), event.getHand()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onGiveAt(PlayerInteractAtEntityEvent event) {
        onGive(event);
    }

    /** No decorated pots or shelves: they would take the flag in. */
    @EventHandler(priority = EventPriority.LOW)
    public void onStow(PlayerInteractEvent event) {
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && flag(event.getItem())
                && (event.getClickedBlock().getType() == Material.DECORATED_POT
                || event.getClickedBlock().getType().name().endsWith("_SHELF"))) {
            event.setCancelled(true);
        }
    }

    private static ItemStack inHand(Player player, EquipmentSlot hand) {
        return player.getInventory().getItem(hand);
    }

    // ---- dying, coming back, leaving ----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeathDrops(PlayerDeathEvent event) {
        event.getDrops().removeIf(this::flag);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        battles.died(event.getEntity());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent event) {
        Location spot = battles.respawn(event.getPlayer(), event.isBedSpawn() || event.isAnchorSpawn());
        if (spot != null) {
            event.setRespawnLocation(spot);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        battles.left(event.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(services.plugin, () -> {
            if (player.isOnline()) {
                battles.joined(player);
            }
        }, 40L);
    }
}
