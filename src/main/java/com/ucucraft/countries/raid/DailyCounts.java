package com.ucucraft.countries.raid;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Counters that start again at midnight server time: breach charges a player detonated today and
 * charges a country crafted today. Kept in {@code breach-limits.yml}, so a restart doesn't reset
 * them.
 */
public final class DailyCounts {

    public static final String DETONATED = "detonated";
    public static final String CRAFTED = "crafted";

    private final File file;
    private final Logger logger;
    private final Supplier<LocalDate> today;
    private LocalDate day;
    private final Map<String, Map<UUID, Integer>> counts = new HashMap<>();
    private boolean dirty;

    public DailyCounts(File file, Logger logger) {
        this(file, logger, () -> LocalDate.now(ZoneId.systemDefault()));
    }

    DailyCounts(File file, Logger logger, Supplier<LocalDate> today) {
        this.file = file;
        this.logger = logger;
        this.today = today;
        this.day = today.get();
    }

    public int get(String kind, UUID id) {
        roll();
        return counts.getOrDefault(kind, Map.of()).getOrDefault(id, 0);
    }

    public void add(String kind, UUID id, int amount) {
        roll();
        counts.computeIfAbsent(kind, k -> new HashMap<>()).merge(id, amount, Integer::sum);
        dirty = true;
    }

    /** Milliseconds until the counters start again. */
    public long millisToReset() {
        ZoneId zone = ZoneId.systemDefault();
        long midnight = today.get().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        return Math.max(0, midnight - System.currentTimeMillis());
    }

    private void roll() {
        LocalDate now = today.get();
        if (!now.equals(day)) {
            day = now;
            if (!counts.isEmpty()) {
                counts.clear();
                dirty = true;
            }
        }
    }

    public void load() {
        counts.clear();
        if (file == null || !file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        if (!today.get().toString().equals(yaml.getString("day"))) {
            return;
        }
        for (String kind : new String[]{DETONATED, CRAFTED}) {
            ConfigurationSection section = yaml.getConfigurationSection(kind);
            if (section == null) {
                continue;
            }
            for (String key : section.getKeys(false)) {
                try {
                    counts.computeIfAbsent(kind, k -> new HashMap<>()).put(UUID.fromString(key), section.getInt(key));
                } catch (IllegalArgumentException e) {
                    logger.warning(file.getName() + ": skipping '" + key + "'");
                }
            }
        }
    }

    public void save() {
        if (!dirty || file == null) {
            return;
        }
        roll();
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("day", day.toString());
        for (Map.Entry<String, Map<UUID, Integer>> kind : counts.entrySet()) {
            for (Map.Entry<UUID, Integer> e : kind.getValue().entrySet()) {
                yaml.set(kind.getKey() + "." + e.getKey(), e.getValue());
            }
        }
        try {
            file.getParentFile().mkdirs();
            yaml.save(file);
            dirty = false;
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Failed to save " + file.getName(), e);
        }
    }
}
