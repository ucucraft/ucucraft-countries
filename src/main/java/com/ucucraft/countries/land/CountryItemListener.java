package com.ucucraft.countries.land;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.era.Unlock;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.model.Country;

/**
 * The two items of UCUCraft Items that act on a country: the border stone raises its chunk limit for
 * good (sneaking, it draws the borders nearby); the path charter lets its leader leave the path
 * (sneaking, only give the branch picks back).
 */
public final class CountryItemListener implements Listener {

    private static final int REACH = 3;

    private final Services services;
    private final String stone;
    private final String charter;
    private record Asked(boolean picksOnly, long until) {
    }

    /** Leaders who clicked a charter once, until the second click stops counting. */
    private final Map<UUID, Asked> confirming = new HashMap<>();
    private final Set<UUID> drawing = new HashSet<>();

    public CountryItemListener(Services services) {
        this.services = services;
        this.stone = services.plugin.getConfig().getString("border-stone.item", "border_stone");
        this.charter = services.plugin.getConfig().getString("path-charter.item", "path_charter");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick() || event.useItemInHand() == Event.Result.DENY || event.getItem() == null) {
            return;
        }
        String id = Unlock.customId(event.getItem());
        if (!stone.equals(id) && !charter.equals(id)) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        Country country = services.countries.getByPlayer(player.getUniqueId());
        if (country == null) {
            services.messages.send(player, "country-item-no-country");
        } else if (charter.equals(id)) {
            leavePath(player, country, event.getItem());
        } else if (player.isSneaking()) {
            drawBorders(player);
        } else {
            raiseLimit(player, country, event.getItem());
        }
    }

    private void raiseLimit(Player player, Country country, ItemStack item) {
        Location at = player.getLocation();
        if (!country.getId().equals(services.claims.ownerOf(ChunkPos.of(at)))) {
            services.messages.send(player, "border-stone-own-land");
            return;
        }
        int limit = services.config.borderStoneLimit(country.getEraIndex());
        if (country.getBorderStones() >= limit) {
            services.messages.send(player, "border-stone-full", "count", String.valueOf(limit));
            return;
        }
        country.setBorderStones(country.getBorderStones() + 1);
        services.countries.save();
        take(player, item);
        player.getWorld().playSound(at, Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 1, 1.2f);
        player.getWorld().spawnParticle(Particle.END_ROD, at.clone().add(0, 1, 0), 40, 0.6, 0.8, 0.6, 0.05);
        String chunks = services.claims.limit(country) == Integer.MAX_VALUE ? "∞" : String.valueOf(services.claims.limit(country));
        for (UUID member : country.getMembers()) {
            Player online = Bukkit.getPlayer(member);
            if (online != null) {
                services.messages.send(online, "border-stone-set", "player", player.getName(), "chunks", chunks,
                        "count", String.valueOf(country.getBorderStones()), "limit", String.valueOf(limit));
            }
        }
    }

    private void leavePath(Player player, Country country, ItemStack item) {
        if (!country.isLeader(player.getUniqueId())) {
            services.messages.send(player, "path-charter-not-leader");
            return;
        }
        switch (services.paths.canLeave(country)) {
            case NO_PATH -> services.messages.send(player, "path-charter-no-path");
            case AT_WAR -> services.messages.send(player, "path-charter-war");
            case OK -> {
                boolean picksOnly = player.isSneaking();
                if (!picksOnly && country.isFreePathChoice()) {
                    services.pathMessages.send(player, "path-free-choice-waiting");
                    return;
                }
                if (picksOnly && country.getPathNodes().isEmpty()) {
                    services.pathMessages.send(player, "path-respec-nothing");
                    return;
                }
                long now = System.currentTimeMillis();
                Asked asked = confirming.remove(player.getUniqueId());
                if (asked == null || asked.picksOnly() != picksOnly || asked.until() < now) {
                    confirming.put(player.getUniqueId(), new Asked(picksOnly, now + 10_000));
                    services.messages.send(player, picksOnly ? "path-charter-confirm-picks" : "path-charter-confirm", "path", services.paths.pathOf(country) == null
                            ? country.getPathId() : services.paths.pathOf(country).getDisplay());
                    return;
                }
                if (picksOnly) {
                    services.paths.clearPicks(country);
                } else {
                    services.paths.leave(country);
                }
                take(player, item);
                player.getWorld().playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.PLAYERS, 1, 0.7f);
                if (picksOnly) {
                    services.pathMessages.send(player, "path-respec-done", "player", player.getName());
                } else {
                    services.messages.broadcast("path-charter-used", "country", country.getName());
                }
            }
        }
    }

    private static void take(Player player, ItemStack item) {
        if (player.getGameMode() != GameMode.CREATIVE) {
            item.subtract();
        }
    }

    /** Lines along every claim border around the player, gold for their own country and red for others. */
    private void drawBorders(Player player) {
        if (!drawing.add(player.getUniqueId())) {
            return;
        }
        services.messages.send(player, "border-stone-borders");
        new BukkitRunnable() {
            private int left = 20;

            @Override
            public void run() {
                if (!player.isOnline() || left-- <= 0) {
                    drawing.remove(player.getUniqueId());
                    cancel();
                    return;
                }
                ChunkPos center = ChunkPos.of(player.getLocation());
                Country own = services.countries.getByPlayer(player.getUniqueId());
                for (int dx = -REACH; dx <= REACH; dx++) {
                    for (int dz = -REACH; dz <= REACH; dz++) {
                        edges(player, own, center.x() + dx, center.z() + dz);
                    }
                }
            }
        }.runTaskTimer(services.plugin, 0, 10);
    }

    private void edges(Player player, Country own, int x, int z) {
        World world = player.getWorld();
        UUID owner = owner(world, x, z);
        if (owner == null) {
            return;
        }
        var dust = new Particle.DustOptions(own != null && owner.equals(own.getId())
                ? Color.fromRGB(0xFFD65A) : Color.fromRGB(0xE05A4E), 1.3f);
        double y = player.getY() + 0.3;
        int x0 = x << 4;
        int z0 = z << 4;
        for (int i = 0; i <= 16; i += 2) {
            if (!owner.equals(owner(world, x, z - 1))) dot(player, x0 + i, y, z0 + 0.1, dust);
            if (!owner.equals(owner(world, x, z + 1))) dot(player, x0 + i, y, z0 + 15.9, dust);
            if (!owner.equals(owner(world, x - 1, z))) dot(player, x0 + 0.1, y, z0 + i, dust);
            if (!owner.equals(owner(world, x + 1, z))) dot(player, x0 + 15.9, y, z0 + i, dust);
        }
    }

    private static void dot(Player player, double x, double y, double z, Particle.DustOptions dust) {
        player.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, dust);
        player.spawnParticle(Particle.DUST, x, y + 1.4, z, 1, 0, 0, 0, 0, dust);
    }

    private UUID owner(World world, int x, int z) {
        return services.claims.ownerOf(new ChunkPos(world.getName(), x, z));
    }
}
