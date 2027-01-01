package com.ucucraft.countries.path;

import java.util.List;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.potion.PotionEffect;

import com.ucucraft.countries.config.Messages;
import com.ucucraft.countries.manager.CountryManager;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.path.buff.OnKillBuff;

/** On-kill buffs, and the reminder that the country has branch picks to make. */
public final class PathEventListener implements Listener {

    private final PathManager paths;
    private final CountryManager countries;
    private final Messages lang;

    public PathEventListener(PathManager paths, CountryManager countries, Messages lang) {
        this.paths = paths;
        this.countries = countries;
        this.lang = lang;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || killer.equals(event.getEntity())) {
            return;
        }
        Country country = countries.getByPlayer(killer.getUniqueId());
        if (country == null) {
            return;
        }
        PathRegistry registry = paths.registry();
        for (OnKillBuff buff : paths.active(killer, country, OnKillBuff.class)) {
            if (!buff.matches(event.getEntity())) {
                continue;
            }
            PotionEffect current = killer.getPotionEffect(buff.type());
            if (current != null && current.getAmplifier() > buff.amplifier()) {
                continue;
            }
            killer.addPotionEffect(new PotionEffect(buff.type(), buff.seconds() * 20, buff.amplifier(),
                    registry.potionAmbient(), registry.potionParticles(), registry.potionIcon()));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Country country = countries.getByPlayer(player.getUniqueId());
        if (country == null || !paths.enabled()) {
            return;
        }
        if (paths.registry().leaderOnly() && !country.isLeader(player.getUniqueId())) {
            return;
        }
        if (country.isFreePathChoice()) {
            lang.send(player, "path-free-choice-waiting");
        }
        int open = paths.registry().openPicks(country);
        if (open > 0) {
            lang.send(player, "path-points-waiting", "count", String.valueOf(open));
        }
    }
}
