package com.ucucraft.countries.battle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.ItemStack;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.battle.BattleRules.Outcome;
import com.ucucraft.countries.battle.BattleRules.Reason;
import com.ucucraft.countries.model.Country;

/**
 * The white flags of running battles. Each side's leader carries one, or, while the leader is away,
 * the highest-ranked citizen in the battle. Placing it twice within five seconds is that side's
 * retreat; the flag then stands for a while and vanishes.
 */
public final class WhiteFlags {

    private static final long CONFIRM_MILLIS = 5000L;

    private final Services services;
    private final BattleManager battles;
    private final Map<UUID, Long> asked = new HashMap<>();
    private final List<BattleStorage.Flag> standing = new ArrayList<>();

    WhiteFlags(Services services, BattleManager battles) {
        this.services = services;
        this.battles = battles;
    }

    List<BattleStorage.Flag> standing() {
        return standing;
    }

    /** Makes sure each side's flag is with whoever should carry it, and nobody else. */
    void handOut(Battle b) {
        for (Side side : Side.values()) {
            Country country = battles.country(b, side);
            Player holder = holder(b, side, country);
            Battle.Team team = b.team(side);
            boolean passed = holder != null && !holder.getUniqueId().equals(team.flagHolder);
            team.flagHolder = holder != null ? holder.getUniqueId() : null;
            for (UUID member : country.getMembers()) {
                Player p = Bukkit.getPlayer(member);
                if (p == null || p.isDead()) {
                    continue;
                }
                if (p != holder) {
                    remove(p, b.id);
                } else if (!carries(p, b.id)) {
                    if (!p.getInventory().addItem(battles.items().whiteFlag(b.id)).isEmpty()) {
                        battles.notice(p, "battle-flag-no-room");
                    } else if (passed) {
                        services.messages.send(p, "battle-flag-given");
                    }
                }
            }
        }
    }

    private Player holder(Battle b, Side side, Country country) {
        Player leader = Bukkit.getPlayer(country.getLeader());
        if (leader != null) {
            return leader;
        }
        Player best = null;
        for (UUID id : b.team(side).lives.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && country.isMember(id) && (best == null
                    || services.ranks.of(country, id).index() < services.ranks.of(country, best.getUniqueId()).index())) {
                best = p;
            }
        }
        return best;
    }

    private boolean isFlagOf(ItemStack item, int battle) {
        return battles.items().isWhiteFlag(item) && battles.items().battleOf(item) == battle;
    }

    private boolean carries(Player p, int battle) {
        if (isFlagOf(p.getItemOnCursor(), battle)) {
            return true;
        }
        for (ItemStack item : p.getInventory().getContents()) {
            if (isFlagOf(item, battle)) {
                return true;
            }
        }
        return false;
    }

    private void remove(Player p, int battle) {
        if (isFlagOf(p.getItemOnCursor(), battle)) {
            p.setItemOnCursor(null);
        }
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (isFlagOf(contents[i], battle)) {
                p.getInventory().setItem(i, null);
            }
        }
    }

    /** The battle is over: its flags leave every inventory. */
    void takeBack(Battle b) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            remove(p, b.id);
        }
    }

    /** Someone came back carrying the flag of a battle that ended without them. */
    void removeStale(Player p) {
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (battles.items().isWhiteFlag(contents[i])) {
                Battle b = battles.byId(battles.items().battleOf(contents[i]));
                if (b == null || !b.running()) {
                    p.getInventory().setItem(i, null);
                }
            }
        }
    }

    /** The flag was placed: ask first, retreat the second time. The event is always cancelled. */
    void placed(BlockPlaceEvent event) {
        event.setCancelled(true);
        Player player = event.getPlayer();
        Battle b = battles.byId(battles.items().battleOf(event.getItemInHand()));
        Side side = b != null && b.running() ? battles.sideOf(b, player.getUniqueId()) : null;
        if (side == null || !player.getUniqueId().equals(b.team(side).flagHolder)) {
            Bukkit.getScheduler().runTask(services.plugin, () -> removeStale(player));
            return;
        }
        long now = System.currentTimeMillis();
        Long first = asked.remove(player.getUniqueId());
        if (first == null || now - first > CONFIRM_MILLIS) {
            asked.put(player.getUniqueId(), now);
            services.messages.send(player, "battle-flag-confirm", "seconds", String.valueOf(CONFIRM_MILLIS / 1000));
            return;
        }
        long linger = battles.settings().flagLingerMillis();
        if (linger > 0 && mayStand(b, player, event.getBlockPlaced())) {
            Block block = event.getBlockPlaced();
            BlockData data = block.getBlockData();
            standing.add(new BattleStorage.Flag(block.getWorld().getName(), block.getX(), block.getY(), block.getZ(), now + linger));
            // The cancelled event puts the old block back first.
            Bukkit.getScheduler().runTask(services.plugin, () -> block.setBlockData(data, false));
        }
        battles.finish(b, new Outcome(side.other(), Reason.WHITE_FLAG));
    }

    /** On land of a country outside the battle the retreat counts, but no block is left behind. */
    private boolean mayStand(Battle b, Player player, Block block) {
        ChunkPos pos = ChunkPos.of(block.getLocation());
        UUID owner = services.claims.ownerOf(pos);
        return services.claims.allianceOf(pos) == null && (owner == null || b.involves(owner));
    }

    boolean isStanding(Block block) {
        return find(block) != null;
    }

    private BattleStorage.Flag find(Block block) {
        for (BattleStorage.Flag f : standing) {
            if (f.x() == block.getX() && f.y() == block.getY() && f.z() == block.getZ() && f.world().equals(block.getWorld().getName())) {
                return f;
            }
        }
        return null;
    }

    void broken(Block block) {
        standing.remove(find(block));
    }

    /** Takes down flags whose time is up, in loaded chunks. */
    void sweep(long now) {
        standing.removeIf(f -> {
            World world = f.until() <= now ? Bukkit.getWorld(f.world()) : null;
            if (world == null || !world.isChunkLoaded(f.x() >> 4, f.z() >> 4)) {
                return false;
            }
            Block block = world.getBlockAt(f.x(), f.y(), f.z());
            if (block.getType() == Material.WHITE_BANNER || block.getType() == Material.WHITE_WALL_BANNER) {
                block.setType(Material.AIR);
            }
            return true;
        });
    }
}
