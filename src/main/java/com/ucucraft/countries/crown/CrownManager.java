package com.ucucraft.countries.crown;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import io.papermc.paper.event.entity.EntityEquipmentChangedEvent;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.era.Unlock;
import com.ucucraft.countries.model.Country;

/**
 * The crown marks a country's leader and gives nothing else. Only the leader keeps it on: whoever
 * stops leading loses it at the next check. UCUCraft Items does the same for a crown in the wardrobe.
 */
public final class CrownManager implements Listener, Runnable {

    private final Services services;
    private final String item;
    private final boolean particles;
    private final Set<UUID> crowned = new HashSet<>();

    public CrownManager(Services services, ConfigurationSection config) {
        this.services = services;
        this.item = config.getString("item", "crown");
        this.particles = config.getBoolean("particles", true);
    }

    @EventHandler
    public void onEquip(EntityEquipmentChangedEvent event) {
        if (event.getEntity() instanceof Player && event.getEquipmentChanges().containsKey(EquipmentSlot.HEAD)) {
            // A tick later, once the game has finished putting the item on.
            Bukkit.getScheduler().runTask(services.plugin, this);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        crowned.remove(event.getPlayer().getUniqueId());
    }

    @Override
    public void run() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!wears(player)) {
                crowned.remove(player.getUniqueId());
                continue;
            }
            Country country = services.countries.getByPlayer(player.getUniqueId());
            if (country == null || !country.isLeader(player.getUniqueId())) {
                crowned.remove(player.getUniqueId());
                takeOff(player);
                continue;
            }
            if (crowned.add(player.getUniqueId())) {
                services.messages.send(player, "crown-on", "country", country.getName());
            }
            if (particles && !player.isDead() && player.getGameMode() != GameMode.SPECTATOR && !player.isInvisible()) {
                player.getWorld().spawnParticle(Particle.DUST, player.getEyeLocation().add(0, 0.6, 0), 2, 0.25, 0.08, 0.25, 0,
                        new Particle.DustOptions(Color.fromRGB(0xF7D357), 0.7f));
            }
        }
    }

    private boolean wears(Player player) {
        return item.equals(Unlock.customId(player.getInventory().getHelmet()));
    }

    private void takeOff(Player player) {
        ItemStack crown = player.getInventory().getHelmet();
        player.getInventory().setHelmet(null);
        player.getInventory().addItem(crown).values()
                .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
        services.messages.send(player, "crown-not-leader");
    }
}
