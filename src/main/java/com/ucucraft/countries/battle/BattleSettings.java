package com.ucucraft.countries.battle;

import java.time.DateTimeException;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

/** The battle: settings of config.yml. */
public record BattleSettings(
        boolean enabled,
        long noticeMillis,
        long maxAheadMillis,
        long counterMillis,
        long counterWithinMillis,
        LocalTime hoursFrom,
        LocalTime hoursTo,
        ZoneId zone,
        long cooldownMillis,
        List<Integer> reminders,
        int lives,
        long showUpMillis,
        long emptyMillis,
        long maxMillis,
        int band,
        boolean doors,
        boolean allies,
        double maxSideRatio,
        Camp camp,
        Ladder ladder,
        int charges,
        int tnt,
        long flagLingerMillis,
        Prize prize) {

    public record Camp(long beforeMillis, int minChunks, int maxChunks, int minBlocks, String rank, Recipe recipe) {
    }

    public record Ladder(int height, Recipe recipe) {
    }

    /** What the winner gets, and what becomes of a loser who can't pay. */
    public record Prize(boolean both, double vaultPercent, double floorPercent, double chunksPercent, int chunksMax,
                        double minScale, long millis, long debtMillis, double forfeitPercent) {
    }

    /** A shaped recipe; empty when the item can't be crafted. */
    public record Recipe(List<String> shape, Map<Character, Material> ingredients) {
        public boolean isEmpty() {
            return shape.isEmpty() || ingredients.isEmpty();
        }
    }

    private static final long MINUTE = 60_000L;
    private static final long HOUR = 60 * MINUTE;

    public static BattleSettings parse(ConfigurationSection root, Logger logger) {
        ConfigurationSection b = section(root, "battle");
        ConfigurationSection camp = section(b, "camp");
        ConfigurationSection ladder = section(b, "ladder");
        ConfigurationSection prize = section(b, "prize");
        int near = Math.max(1, camp.getInt("min-chunks", 2));
        return new BattleSettings(
                b.getBoolean("enabled", true),
                Math.round(Math.max(0, b.getDouble("notice-hours", 24)) * HOUR),
                Math.round(Math.max(0, b.getDouble("max-ahead-days", 7)) * 24 * HOUR),
                Math.round(Math.max(0, b.getDouble("counter.hours", 12)) * HOUR),
                Math.round(Math.max(0, b.getDouble("counter.within-hours", 48)) * HOUR),
                time(b, "hours.from", "18:00", logger),
                time(b, "hours.to", "23:00", logger),
                zone(b.getString("time-zone", ""), logger),
                Math.round(Math.max(0, b.getDouble("cooldown-hours", 72)) * HOUR),
                b.getIntegerList("reminder-minutes").stream().filter(m -> m > 0).distinct()
                        .sorted(Comparator.reverseOrder()).toList(),
                Math.max(1, b.getInt("lives", 3)),
                Math.max(1, b.getLong("show-up-minutes", 15)) * MINUTE,
                Math.max(1, b.getLong("empty-seconds", 120)) * 1000L,
                Math.max(1, b.getLong("max-minutes", 180)) * MINUTE,
                Math.max(0, Math.min(8, b.getInt("zone-band-chunks", 2))),
                b.getBoolean("doors", false),
                b.getBoolean("allies", true),
                Math.max(0, b.getDouble("max-side-ratio", 0)),
                new Camp(Math.round(Math.max(0, camp.getDouble("hours-before", 24)) * HOUR), near,
                        Math.max(near, camp.getInt("max-chunks", 6)), Math.max(0, camp.getInt("min-blocks", 30)),
                        camp.getString("rank", "noble"), recipe(camp, "battle.camp", logger)),
                new Ladder(Math.max(1, Math.min(64, ladder.getInt("height", 12))), recipe(ladder, "battle.ladder", logger)),
                Math.max(0, b.getInt("limits.charges", 6)),
                Math.max(0, b.getInt("limits.tnt", 128)),
                Math.max(0, b.getLong("flag.linger-minutes", 30)) * MINUTE,
                new Prize("both".equalsIgnoreCase(prize.getString("choice", "one")), percent(prize, "vault-percent", 15),
                        percent(prize, "floor-percent", 10), percent(prize, "free-chunks-percent", 10),
                        Math.max(0, prize.getInt("free-chunks-max", 8)), Math.max(0, Math.min(1, prize.getDouble("min-scale", 0.25))),
                        Math.max(1, prize.getLong("minutes", 10)) * MINUTE, Math.round(Math.max(0, prize.getDouble("debt-days", 7)) * 24 * HOUR),
                        percent(camp, "forfeit-percent", 3)));
    }

    private static double percent(ConfigurationSection s, String path, double fallback) {
        return Math.max(0, Math.min(100, s.getDouble(path, fallback)));
    }

    private static Recipe recipe(ConfigurationSection s, String path, Logger logger) {
        Map<Character, Material> ingredients = new LinkedHashMap<>();
        ConfigurationSection ing = s.getConfigurationSection("recipe.ingredients");
        if (ing != null) {
            for (String key : ing.getKeys(false)) {
                Material m = Material.matchMaterial(ing.getString(key, ""));
                if (key.length() != 1 || m == null) {
                    logger.warning(path + ".recipe.ingredients: bad entry '" + key + "'");
                } else {
                    ingredients.put(key.charAt(0), m);
                }
            }
        }
        return new Recipe(List.copyOf(s.getStringList("recipe.shape")), Map.copyOf(ingredients));
    }

    private static LocalTime time(ConfigurationSection s, String path, String fallback, Logger logger) {
        String raw = s.getString(path, fallback);
        try {
            return LocalTime.parse(raw);
        } catch (DateTimeException e) {
            logger.warning("battle." + path + ": '" + raw + "' is not a time like 18:00");
            return LocalTime.parse(fallback);
        }
    }

    private static ZoneId zone(String raw, Logger logger) {
        if (raw == null || raw.isBlank()) {
            return ZoneId.systemDefault();
        }
        try {
            return ZoneId.of(raw);
        } catch (DateTimeException e) {
            logger.warning("battle.time-zone: unknown zone '" + raw + "', using the server's");
            return ZoneId.systemDefault();
        }
    }

    private static ConfigurationSection section(ConfigurationSection parent, String path) {
        ConfigurationSection s = parent.getConfigurationSection(path);
        return s != null ? s : new MemoryConfiguration();
    }
}
