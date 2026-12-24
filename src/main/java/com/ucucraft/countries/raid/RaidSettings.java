package com.ucucraft.countries.raid;

import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

/** The raid:, breach: and restore: settings of config.yml. */
public record RaidSettings(
        boolean enabled,
        int defendersMin,
        int radiusChunks,
        long lingerMillis,
        Set<String> exempt,
        Set<RaidAction> allowed,
        double breakSpeed,
        long alertCooldownMillis,
        String alertSound,
        float alertVolume,
        boolean stateNotices,
        long afkMillis,
        boolean afkHooks,
        long graceMillis,
        boolean graceEndsOnRaid,
        long shieldMillis,
        boolean restoreEnabled,
        long restoreDelayMillis,
        int restorePerTick,
        boolean restoreBreach,
        Breach breach) {

    /** The breach charge. */
    public record Breach(boolean enabled, int fuseTicks, float power, Set<Material> immune, String era,
                         List<String> shape, java.util.Map<Character, Material> ingredients,
                         double lootPercent, int lootRadius, Set<Material> lootNever, Limits limits,
                         boolean closedLand) {
    }

    /** Caps on breach charges; 0 means no cap. */
    public record Limits(int perRaid, int perPlayerDay, int craftPerCountryDay) {
    }

    public static final List<String> EXEMPT_KINDS = List.of("ally", "neutral", "countryless");

    public boolean allows(RaidAction action) {
        return allowed.contains(action);
    }

    public static RaidSettings parse(ConfigurationSection root, Logger logger) {
        ConfigurationSection raid = section(root, "raid");
        Set<String> exempt = new LinkedHashSet<>();
        for (String kind : raid.getStringList("exempt")) {
            String k = kind.trim().toLowerCase(Locale.ROOT);
            if (EXEMPT_KINDS.contains(k)) {
                exempt.add(k);
            } else {
                logger.warning("raid.exempt: unknown kind '" + kind + "' (known: " + EXEMPT_KINDS + ")");
            }
        }
        ConfigurationSection allow = section(raid, "allow");
        Set<RaidAction> allowed = EnumSet.noneOf(RaidAction.class);
        put(allowed, RaidAction.BREAK, allow.getBoolean("break", true));
        put(allowed, RaidAction.PLACE, allow.getBoolean("place", true));
        put(allowed, RaidAction.CONTAINER, allow.getBoolean("containers", false));
        put(allowed, RaidAction.BREAK_CONTAINER, allow.getBoolean("break-containers", false));
        put(allowed, RaidAction.DOOR, allow.getBoolean("doors", true));
        put(allowed, RaidAction.BUCKET, allow.getBoolean("buckets", false));
        put(allowed, RaidAction.FIRE, allow.getBoolean("fire", false));
        put(allowed, RaidAction.ENTITY, allow.getBoolean("entities", true));
        put(allowed, RaidAction.EXPLOSION, allow.getBoolean("explosions", false));
        ConfigurationSection alerts = section(raid, "alerts");
        ConfigurationSection afk = section(raid, "afk");
        ConfigurationSection grace = section(raid, "grace");
        ConfigurationSection shield = section(raid, "shield");
        ConfigurationSection restore = section(raid, "restore");
        return new RaidSettings(
                raid.getBoolean("enabled", true),
                Math.max(1, raid.getInt("defenders.min", 1)),
                Math.max(0, Math.min(16, raid.getInt("defenders.radius-chunks", 7))),
                Math.max(0, raid.getLong("linger-seconds", 300)) * 1000L,
                Set.copyOf(exempt),
                Set.copyOf(allowed),
                Math.max(0.05, Math.min(1.0, raid.getDouble("break-speed", 0.33))),
                Math.max(0, alerts.getLong("cooldown-seconds", 180)) * 1000L,
                alerts.getString("sound", "minecraft:block.bell.use"),
                (float) alerts.getDouble("volume", 1.0),
                alerts.getBoolean("state-changes", true),
                Math.max(0, afk.getLong("minutes", 5)) * 60_000L,
                afk.getBoolean("use-afk-plugins", true),
                Math.round(Math.max(0, grace.getDouble("hours", 72)) * 3_600_000L),
                grace.getBoolean("ends-on-raid", true),
                Math.round(Math.max(0, shield.getDouble("hours", 2)) * 3_600_000L),
                restore.getBoolean("enabled", true),
                Math.max(0, restore.getLong("delay-minutes", 30)) * 60_000L,
                Math.max(1, restore.getInt("blocks-per-tick", 8)),
                restore.getBoolean("breach", true),
                breach(section(root, "breach"), logger));
    }

    private static Breach breach(ConfigurationSection s, Logger logger) {
        Set<Material> immune = materials(s.getStringList("immune"), "breach.immune", logger);
        Set<Material> never = materials(s.getStringList("loot.never"), "breach.loot.never", logger);
        Limits limits = new Limits(Math.max(0, s.getInt("limits.per-raid", 3)),
                Math.max(0, s.getInt("limits.per-player-day", 2)),
                Math.max(0, s.getInt("limits.craft-per-country-day", 4)));
        List<String> shape = s.getStringList("recipe.shape");
        java.util.Map<Character, Material> ingredients = new java.util.LinkedHashMap<>();
        ConfigurationSection ing = s.getConfigurationSection("recipe.ingredients");
        if (ing != null) {
            for (String key : ing.getKeys(false)) {
                Material m = Material.matchMaterial(ing.getString(key, ""));
                if (key.length() != 1 || m == null) {
                    logger.warning("breach.recipe.ingredients: bad entry '" + key + "'");
                } else {
                    ingredients.put(key.charAt(0), m);
                }
            }
        }
        return new Breach(s.getBoolean("enabled", true), Math.max(1, s.getInt("fuse-ticks", 60)),
                (float) Math.max(0.5, Math.min(8, s.getDouble("power", 2.0))), Set.copyOf(immune),
                s.getString("era", ""), List.copyOf(shape), java.util.Map.copyOf(ingredients),
                Math.max(0, Math.min(100, s.getDouble("loot.percent", 10))),
                Math.max(0, Math.min(8, s.getInt("loot.radius", 3))), never, limits,
                s.getBoolean("closed-land", false));
    }

    /** Materials by name; {@code *_SHULKER_BOX} style patterns match every material ending in the rest. */
    private static Set<Material> materials(List<String> names, String path, Logger logger) {
        Set<Material> out = new LinkedHashSet<>();
        for (String name : names) {
            if (name.startsWith("*")) {
                String tail = name.substring(1).toUpperCase(Locale.ROOT);
                int before = out.size();
                for (Material m : Material.values()) {
                    if (!m.name().startsWith("LEGACY_") && m.name().endsWith(tail)) {
                        out.add(m);
                    }
                }
                if (out.size() == before) {
                    logger.warning(path + ": '" + name + "' matches nothing");
                }
                continue;
            }
            Material m = Material.matchMaterial(name);
            if (m == null) {
                logger.warning(path + ": unknown material '" + name + "'");
            } else {
                out.add(m);
            }
        }
        return Set.copyOf(out);
    }

    private static void put(Set<RaidAction> set, RaidAction action, boolean on) {
        if (on) {
            set.add(action);
        }
    }

    private static ConfigurationSection section(ConfigurationSection parent, String path) {
        ConfigurationSection s = parent.getConfigurationSection(path);
        return s != null ? s : new MemoryConfiguration();
    }
}
