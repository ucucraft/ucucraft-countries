package com.ucucraft.countries.title;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.alliance.Alliance;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.claim.ServerLand;
import com.ucucraft.countries.model.Country;

import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.title.Title;

/**
 * The name of the land across the screen on entering it, drawn with the game's own titles. Stands in
 * for the Titles plugin when that is not installed.
 */
public final class LandTitles implements Listener, Runnable {

    private static final String WILDERNESS = "wilderness";

    /** What to show for a piece of land; {@code color} is a MiniMessage colour, empty for the text's own. */
    private record Land(String id, String title, String subtitle, String color, String sound) {
    }

    private final Services services;
    /** The land each player stood on at the last look. */
    private final Map<UUID, String> standing = new HashMap<>();
    /** When each player last saw each land's title. */
    private final Map<UUID, Map<String, Long>> shown = new HashMap<>();

    public LandTitles(Services services) {
        this.services = services;
    }

    /** Looks where everyone stands, so walking, riding, sailing and teleporting all count. */
    @Override
    public void run() {
        if (!services.config.titlesEnabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        for (Player player : services.plugin.getServer().getOnlinePlayers()) {
            Land land = at(player);
            String before = standing.put(player.getUniqueId(), land.id());
            if (land.id().equals(before) || land.id().equals(WILDERNESS) && (before == null || !services.config.titlesWilderness())) {
                continue;
            }
            Map<String, Long> seen = shown.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>());
            Long last = seen.get(land.id());
            if (last != null && now - last < services.config.titleRepeatSeconds() * 1000L) {
                continue;
            }
            seen.put(land.id(), now);
            show(player, land);
        }
    }

    private Land at(Player player) {
        ChunkPos pos = ChunkPos.of(player.getLocation());
        ServerLand.Area area = services.serverLand.at(pos);
        if (area != null) {
            return new Land("server:" + area.id(), services.messages.text("title-server-land", "land", area.name()),
                    services.messages.text("subtitle-server-land", "land", area.name()), area.color(), "");
        }
        UUID ownerId = services.claims.ownerOf(pos);
        Country owner = ownerId == null ? null : services.countries.getById(ownerId);
        if (owner != null) {
            String color = services.ratings.enabled() ? services.ratings.countryTier(owner).color() : "";
            return new Land("country:" + owner.getId(), services.messages.text("title-country", "country", owner.getName()),
                    services.messages.text("subtitle-country", "country", owner.getName()), color,
                    services.config.titleSound(owner.getName()));
        }
        Alliance alliance = services.alliances.byId(services.claims.allianceOf(pos));
        if (alliance != null) {
            return new Land("alliance:" + alliance.getId(), services.messages.text("title-alliance", "alliance", alliance.getName()),
                    services.messages.text("subtitle-alliance", "alliance", alliance.getName()), "",
                    services.config.titleSound(alliance.getName()));
        }
        return new Land(WILDERNESS, services.messages.text("title-wilderness"), services.messages.text("subtitle-wilderness"),
                "gray", services.config.titleWildernessSound());
    }

    private void show(Player player, Land land) {
        String title = land.color() == null || land.color().isEmpty() ? land.title()
                : "<color:" + land.color() + ">" + land.title() + "</color>";
        player.showTitle(Title.title(services.messages.parse(title), services.messages.parse("<gray>" + land.subtitle() + "</gray>"),
                Title.Times.times(Duration.ofMillis(500), Duration.ofMillis(2500), Duration.ofMillis(1000))));
        if (land.sound() != null && !land.sound().isEmpty()) {
            try {
                player.playSound(Sound.sound(Key.key(land.sound()), Sound.Source.AMBIENT,
                        services.config.titleSoundVolume(), services.config.titleSoundPitch()));
            } catch (InvalidKeyException e) {
                services.plugin.getLogger().warning("titles.sounds: \"" + land.sound() + "\" is not a sound key.");
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        standing.remove(event.getPlayer().getUniqueId());
        shown.remove(event.getPlayer().getUniqueId());
    }
}
