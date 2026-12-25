package com.ucucraft.countries.raid;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * One boss bar per player while a raid touches them: defenders see how many intruders are on
 * their land, raiders see whose land they are in and, once no defender is near, how long it
 * stays open. Bars are created, updated and hidden from {@link RaidManager#tick()}; battles keep
 * their own set.
 */
public final class RaidBars {

    public record View(Component title, BossBar.Color color, float progress) {
    }

    private final Map<UUID, BossBar> bars = new HashMap<>();

    /** Shows each player's view, updates bars that already show, and hides the rest. */
    public void show(Map<UUID, View> views) {
        Set<UUID> gone = new HashSet<>(bars.keySet());
        views.forEach((id, view) -> {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                return;
            }
            gone.remove(id);
            BossBar bar = bars.get(id);
            float progress = Math.max(0f, Math.min(1f, view.progress()));
            if (bar == null) {
                bar = BossBar.bossBar(view.title(), progress, view.color(), BossBar.Overlay.PROGRESS);
                bars.put(id, bar);
                player.showBossBar(bar);
            } else {
                bar.name(view.title());
                bar.color(view.color());
                bar.progress(progress);
            }
        });
        for (UUID id : gone) {
            hide(id);
        }
    }

    void hide(UUID id) {
        BossBar bar = bars.remove(id);
        Player player = Bukkit.getPlayer(id);
        if (bar != null && player != null) {
            player.hideBossBar(bar);
        }
    }

    public void clear() {
        for (UUID id : Set.copyOf(bars.keySet())) {
            hide(id);
        }
    }
}
