package com.ucucraft.countries.claim;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import com.ucucraft.countries.api.ChunkPos;

public final class ClaimStorage {

    private final Plugin plugin;
    private final File file;

    public ClaimStorage(Plugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "claims.yml");
    }

    /** Country land, the part of it that is outposts, and alliance land, each keyed by owner id. */
    public record Data(Map<UUID, Set<ChunkPos>> countries, Map<UUID, Set<ChunkPos>> outposts,
                       Map<UUID, Set<ChunkPos>> alliances) {
    }

    public Data loadAll() {
        if (!file.exists()) {
            return new Data(new LinkedHashMap<>(), new LinkedHashMap<>(), new LinkedHashMap<>());
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        return new Data(section(yaml, "claims"), section(yaml, "outposts"), section(yaml, "alliance-claims"));
    }

    private Map<UUID, Set<ChunkPos>> section(YamlConfiguration yaml, String name) {
        Map<UUID, Set<ChunkPos>> result = new LinkedHashMap<>();
        ConfigurationSection root = yaml.getConfigurationSection(name);
        if (root == null) {
            return result;
        }
        for (String id : root.getKeys(false)) {
            UUID ownerId;
            try {
                ownerId = UUID.fromString(id);
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Skipping " + name + " for invalid id '" + id + "'");
                continue;
            }
            Set<ChunkPos> chunks = new LinkedHashSet<>();
            for (String raw : root.getStringList(id)) {
                ChunkPos pos = ChunkPos.parse(raw);
                if (pos == null) {
                    plugin.getLogger().warning("Skipping malformed claim '" + raw + "'");
                    continue;
                }
                chunks.add(pos);
            }
            if (!chunks.isEmpty()) {
                result.put(ownerId, chunks);
            }
        }
        return result;
    }

    public void saveAll(Data data) {
        YamlConfiguration yaml = new YamlConfiguration();
        write(yaml, "claims", data.countries());
        write(yaml, "outposts", data.outposts());
        write(yaml, "alliance-claims", data.alliances());
        try {
            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save claims.yml", e);
        }
    }

    private static void write(YamlConfiguration yaml, String name, Map<UUID, Set<ChunkPos>> claims) {
        for (Map.Entry<UUID, Set<ChunkPos>> entry : claims.entrySet()) {
            List<String> keys = new ArrayList<>();
            for (ChunkPos pos : entry.getValue()) {
                keys.add(pos.key());
            }
            yaml.set(name + "." + entry.getKey(), keys);
        }
    }
}
