package com.ucucraft.countries.claim;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.ChunkPos;

/**
 * Keeps {@link ServerLand} as it was built: nobody builds, breaks, burns or fights there. Chests,
 * doors and workstations stay open to everyone.
 */
public final class ServerLandListener implements Listener {

    private static final String BYPASS_PERMISSION = "ucucraft.countries.admin.bypassclaim";

    private final Services services;
    private final Map<UUID, Long> lastMessage = new HashMap<>();

    public ServerLandListener(Services services) {
        this.services = services;
    }

    private ServerLand.Area at(Block block) {
        return services.serverLand.at(new ChunkPos(block.getWorld().getName(), block.getX() >> 4, block.getZ() >> 4));
    }

    private ServerLand.Area at(Entity entity) {
        return services.serverLand.at(ChunkPos.of(entity.getLocation()));
    }

    /** The land that stops this player at the block, or null. */
    private ServerLand.Area stops(Player player, Block block) {
        ServerLand.Area area = at(block);
        return area == null || player.hasPermission(BYPASS_PERMISSION) ? null : area;
    }

    private void guard(Player player, Block block, Cancellable event) {
        ServerLand.Area area = stops(player, block);
        if (area != null) {
            event.setCancelled(true);
            tell(player, "server-land-protected", area);
        }
    }

    private void tell(Player player, String key, ServerLand.Area area) {
        long now = System.currentTimeMillis();
        Long last = lastMessage.put(player.getUniqueId(), now);
        if (last != null && now - last < 1500L) {
            lastMessage.put(player.getUniqueId(), last);
            return;
        }
        services.messages.send(player, key, "land", area.name());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        guard(event.getPlayer(), event.getBlock(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        guard(event.getPlayer(), event.getBlock(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        guard(event.getPlayer(), event.getBlock(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        guard(event.getPlayer(), event.getBlock(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent event) {
        if (event.getPlayer() != null) {
            guard(event.getPlayer(), event.getEntity().getLocation().getBlock(), event);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent event) {
        Entity remover = source(event.getRemover());
        if (remover instanceof Player player) {
            guard(player, event.getEntity().getLocation().getBlock(), event);
        } else if (at(event.getEntity()) != null) {
            event.setCancelled(true);
        }
    }

    /** Tools that change a block without breaking it: stripping, digging paths, tilling, lighting. */
    @EventHandler
    public void onTool(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null || event.getItem() == null
                || !changesBlocks(event.getItem().getType()) || stops(event.getPlayer(), event.getClickedBlock()) == null) {
            return;
        }
        event.setUseItemInHand(Event.Result.DENY);
    }

    private static boolean changesBlocks(Material item) {
        String name = item.name();
        return name.endsWith("_AXE") || name.endsWith("_SHOVEL") || name.endsWith("_HOE") || item == Material.BONE_MEAL
                || item == Material.FLINT_AND_STEEL || item == Material.FIRE_CHARGE || item == Material.SHEARS;
    }

    /** Endermen, ravagers, falling blocks, trampling. */
    @EventHandler(ignoreCancelled = true)
    public void onChange(EntityChangeBlockEvent event) {
        if (event.getEntity() instanceof Player player ? stops(player, event.getBlock()) != null : at(event.getBlock()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> at(block) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(block -> at(block) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        if (at(event.getBlock()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        if (at(event.getBlock()) != null) {
            event.setCancelled(true);
        }
    }

    /** Water and lava stop at the border; what is inside flows as before. */
    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent event) {
        ServerLand.Area to = at(event.getToBlock());
        if (to != null && to != at(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onExtend(BlockPistonExtendEvent event) {
        push(event.getBlock(), event.getBlocks(), event.getDirection(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onRetract(BlockPistonRetractEvent event) {
        push(event.getBlock(), event.getBlocks(), event.getDirection(), event);
    }

    private void push(Block piston, List<Block> moved, BlockFace direction, Cancellable event) {
        ServerLand.Area home = at(piston);
        for (Block block : moved) {
            ServerLand.Area from = at(block);
            ServerLand.Area to = at(block.getRelative(direction));
            if (from != null && from != home || to != null && to != home) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(source(event.getDamager()) instanceof Player attacker) || attacker.equals(event.getEntity())) {
            return;
        }
        Entity victim = event.getEntity();
        if (victim instanceof Hanging || victim instanceof ArmorStand) {
            guard(attacker, victim.getLocation().getBlock(), event);
        } else if (victim instanceof Player && !services.config.serverLandPvp()) {
            ServerLand.Area area = at(victim) != null ? at(victim) : at(attacker);
            if (area != null) {
                event.setCancelled(true);
                tell(attacker, "server-land-no-pvp", area);
            }
        }
    }

    private static Entity source(Entity entity) {
        return entity instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter ? shooter : entity;
    }
}
