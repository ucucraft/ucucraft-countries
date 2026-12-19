package com.ucucraft.countries.rating;

import com.ucucraft.countries.config.ConfigText;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

import com.ucucraft.countries.config.Sections;

/** The rating: section of config.yml. */
public record RatingSettings(
        boolean enabled,
        double start,
        double max,
        double blockLoss,
        double blockLossCap,
        double breachLoss,
        double killDefenderLoss,
        double smallTargetRatio,
        double smallTargetMultiplier,
        double dailyGain,
        double defendKillGain,
        double defendRaidGain,
        double treatyGain,
        long treatyCooldownMillis,
        Map<String, Double> pathMultipliers,
        List<Tier> tiers) {

    /**
     * A band of the rating scale, from its own lower bound up to the next tier's.
     *
     * @param from       lowest rating in this tier
     * @param display    MiniMessage name
     * @param color      text colour name or #hex, for placeholders
     * @param multiplier grace and shield length factor
     * @param named      alerts about intruders of this tier name them
     */
    public record Tier(String id, double from, String display, String color, double multiplier, boolean named) {
    }

    public double pathMultiplier(String pathId) {
        String key = pathId == null || pathId.isBlank() ? "none" : pathId.toLowerCase(Locale.ROOT);
        return pathMultipliers.getOrDefault(key, 1.0);
    }

    public Tier tier(double value) {
        Tier found = tiers.getFirst();
        for (Tier tier : tiers) {
            if (value >= tier.from()) {
                found = tier;
            }
        }
        return found;
    }

    /** The tier {@code steps} above the given one, held at the top tier. */
    public Tier tierAbove(Tier tier, int steps) {
        int index = tiers.indexOf(tier);
        if (index < 0 || steps <= 0) {
            return tier;
        }
        return tiers.get(Math.min(tiers.size() - 1, index + steps));
    }

    public Tier tierById(String id) {
        for (Tier tier : tiers) {
            if (tier.id().equalsIgnoreCase(id)) {
                return tier;
            }
        }
        return null;
    }

    public static RatingSettings parse(ConfigurationSection root, Logger logger) {
        ConfigurationSection s = root.getConfigurationSection("rating");
        if (s == null) {
            s = new MemoryConfiguration();
        }
        double max = Math.max(1, s.getDouble("max", 100));
        Map<String, Double> paths = new LinkedHashMap<>();
        ConfigurationSection pm = s.getConfigurationSection("path-multiplier");
        if (pm != null) {
            for (String key : pm.getKeys(false)) {
                paths.put(key.toLowerCase(Locale.ROOT), Math.max(0, pm.getDouble(key, 1.0)));
            }
        }
        List<Tier> tiers = new ArrayList<>();
        for (Map<?, ?> raw : s.getMapList("tiers")) {
            ConfigurationSection t = Sections.of(raw);
            String id = t.getString("id");
            if (id == null || id.isBlank()) {
                logger.warning("rating.tiers: skipping a tier without an id");
                continue;
            }
            tiers.add(new Tier(id.toLowerCase(Locale.ROOT), t.getDouble("from", 0), ConfigText.display("rating-tier." + id.toLowerCase(Locale.ROOT), t.getString("display", id)),
                    t.getString("color", "gray"), Math.max(0, t.getDouble("multiplier", 1.0)),
                    t.getBoolean("named-alerts", false)));
        }
        if (tiers.isEmpty()) {
            tiers.add(new Tier("neutral", 0, "<gray>Neutral</gray>", "gray", 1.0, false));
        }
        tiers.sort(Comparator.comparingDouble(Tier::from));
        return new RatingSettings(
                s.getBoolean("enabled", true),
                Math.max(0, Math.min(max, s.getDouble("start", 50))),
                max,
                Math.max(0, s.getDouble("losses.block", 0.1)),
                Math.max(0, s.getDouble("losses.block-cap-per-raid", 5)),
                Math.max(0, s.getDouble("losses.breach", 3)),
                Math.max(0, s.getDouble("losses.kill-defender", 2)),
                Math.max(0, s.getDouble("losses.small-target.ratio", 0.5)),
                Math.max(1, s.getDouble("losses.small-target.multiplier", 2)),
                Math.max(0, s.getDouble("gains.daily", 1)),
                Math.max(0, s.getDouble("gains.defend-kill", 2)),
                Math.max(0, s.getDouble("gains.defend-raid", 1)),
                Math.max(0, s.getDouble("gains.treaty", 3)),
                Math.max(0, s.getLong("gains.treaty-cooldown-days", 7)) * 86_400_000L,
                Map.copyOf(paths),
                List.copyOf(tiers));
    }
}
