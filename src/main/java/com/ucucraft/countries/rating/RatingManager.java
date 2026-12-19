package com.ucucraft.countries.rating;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import com.ucucraft.countries.config.Messages;
import com.ucucraft.countries.model.Country;

/** Players' social ratings, saved in ratings.yml. A country's rating is its members' average. */
public final class RatingManager {

    private final Plugin plugin;
    private final Messages messages;
    private final File file;
    private final Map<UUID, double[]> players = new HashMap<>();
    private final Map<String, Long> treaties = new HashMap<>();
    private RatingSettings settings;
    private boolean dirty;
    private java.util.function.Function<UUID, com.ucucraft.countries.path.PathRegistry.Standing> standing =
            uuid -> com.ucucraft.countries.path.PathRegistry.Standing.NONE;

    /** Where a player's path standing (daily bonus, loss scale, floor, ...) comes from. */
    public void standing(java.util.function.Function<UUID, com.ucucraft.countries.path.PathRegistry.Standing> standing) {
        this.standing = standing;
    }

    public com.ucucraft.countries.path.PathRegistry.Standing standingOf(UUID player) {
        com.ucucraft.countries.path.PathRegistry.Standing s = standing.apply(player);
        return s != null ? s : com.ucucraft.countries.path.PathRegistry.Standing.NONE;
    }

    public RatingManager(Plugin plugin, Messages messages, RatingSettings settings) {
        this.plugin = plugin;
        this.messages = messages;
        this.settings = settings;
        this.file = new File(plugin.getDataFolder(), "ratings.yml");
    }

    public RatingSettings settings() {
        return settings;
    }

    public void settings(RatingSettings settings) {
        this.settings = settings;
    }

    public boolean enabled() {
        return settings.enabled();
    }

    public void load() {
        players.clear();
        treaties.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("players");
        if (root != null) {
            for (String key : root.getKeys(false)) {
                try {
                    players.put(UUID.fromString(key), new double[]{
                            root.getDouble(key + ".value", settings.start()), root.getLong(key + ".anchor", 0)});
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("ratings.yml: skipping invalid player id " + key);
                }
            }
        }
        ConfigurationSection t = yaml.getConfigurationSection("treaties");
        if (t != null) {
            for (String key : t.getKeys(false)) {
                treaties.put(key, t.getLong(key));
            }
        }
    }

    public void save() {
        if (!dirty) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        players.forEach((id, v) -> {
            yaml.set("players." + id + ".value", Math.round(v[0] * 100) / 100.0);
            yaml.set("players." + id + ".anchor", (long) v[1]);
        });
        treaties.forEach((key, time) -> yaml.set("treaties." + key, time));
        try {
            plugin.getDataFolder().mkdirs();
            yaml.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save ratings.yml", e);
        }
    }

    private double[] entry(UUID player) {
        long now = System.currentTimeMillis();
        double[] v = players.computeIfAbsent(player, id -> {
            dirty = true;
            return new double[]{settings.start(), now};
        });
        double daily = settings.dailyGain() + standingOf(player).dailyBonus();
        RatingMath.Value grown = RatingMath.passive(v[0], (long) v[1], now, daily, settings.max());
        if (grown.anchor() != (long) v[1]) {
            v[0] = grown.value();
            v[1] = grown.anchor();
            dirty = true;
        }
        return v;
    }

    public double get(UUID player) {
        return entry(player)[0];
    }

    public RatingSettings.Tier tier(UUID player) {
        return settings.tier(get(player));
    }

    public double country(Country country) {
        if (country.getMembers().isEmpty()) {
            return settings.start();
        }
        double sum = 0;
        for (UUID member : country.getMembers()) {
            sum += get(member);
        }
        return sum / country.getMembers().size();
    }

    public RatingSettings.Tier countryTier(Country country) {
        return settings.tier(country(country));
    }

    /** Grace and shield factor of the country's tier; 1 when ratings are off. */
    public double multiplier(Country country) {
        if (!enabled()) {
            return 1.0;
        }
        int bonus = country.getMembers().isEmpty() ? 0 : standingOf(country.getLeader()).tierBonus();
        return settings.tierAbove(countryTier(country), bonus).multiplier();
    }

    public void lose(UUID player, double amount) {
        if (!enabled() || amount <= 0) {
            return;
        }
        double[] v = entry(player);
        com.ucucraft.countries.path.PathRegistry.Standing terms = standingOf(player);
        double after = RatingMath.lossWithFloor(v[0], amount * terms.lossMultiplier(), terms.floor());
        change(player, v, RatingMath.clamp(after, settings.max()));
        v[1] = System.currentTimeMillis();
    }

    public void gain(UUID player, double amount) {
        if (!enabled() || amount <= 0) {
            return;
        }
        double[] v = entry(player);
        change(player, v, RatingMath.clamp(v[0] + amount, settings.max()));
    }

    public void set(UUID player, double value) {
        double[] v = entry(player);
        change(player, v, RatingMath.clamp(value, settings.max()));
        v[1] = System.currentTimeMillis();
    }

    private void change(UUID player, double[] v, double value) {
        RatingSettings.Tier before = settings.tier(v[0]);
        v[0] = value;
        dirty = true;
        RatingSettings.Tier after = settings.tier(value);
        if (!before.id().equals(after.id())) {
            Player online = Bukkit.getPlayer(player);
            if (online != null) {
                messages.send(online, after.from() > before.from() ? "rating-tier-up" : "rating-tier-down",
                        "tier", after.display());
            }
        }
    }

    /** Peace or an alliance: both countries' members gain, once per pair per cooldown. */
    public void treaty(Country a, Country b) {
        if (!enabled() || settings.treatyGain() <= 0) {
            return;
        }
        String key = a.getId().compareTo(b.getId()) < 0 ? a.getId() + "_" + b.getId() : b.getId() + "_" + a.getId();
        long now = System.currentTimeMillis();
        Long last = treaties.get(key);
        if (last != null && now - last < settings.treatyCooldownMillis()) {
            return;
        }
        treaties.put(key, now);
        dirty = true;
        for (Country c : new Country[]{a, b}) {
            for (UUID member : c.getMembers()) {
                gain(member, settings.treatyGain() * standingOf(member).treatyMultiplier());
            }
        }
    }
}
