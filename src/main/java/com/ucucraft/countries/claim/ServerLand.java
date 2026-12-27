package com.ucucraft.countries.claim;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

import org.bukkit.configuration.ConfigurationSection;

import com.ucucraft.countries.api.ChunkPos;

/**
 * Named land that belongs to the server, such as the camps at the starting places. No country can
 * claim, raid or fight over it, and it is not a country itself.
 */
public final class ServerLand {

    /** One named area. {@code color} is a MiniMessage colour, {@code rgb} the same for Dynmap. */
    public record Area(String id, String name, String color, int rgb, Set<ChunkPos> chunks) {
    }

    public static final ServerLand NONE = new ServerLand(Map.of());

    private final Map<String, Area> areas;
    private final Map<ChunkPos, Area> byChunk = new HashMap<>();

    private ServerLand(Map<String, Area> areas) {
        this.areas = areas;
        for (Area area : areas.values()) {
            for (ChunkPos pos : area.chunks()) {
                byChunk.put(pos, area);
            }
        }
    }

    /** Reads {@code server-land}; bad entries are skipped with a warning. */
    public static ServerLand parse(ConfigurationSection root, String defaultWorld, Logger log) {
        ConfigurationSection places = root == null || !root.getBoolean("enabled", true) ? null
                : root.getConfigurationSection("places");
        if (places == null) {
            return NONE;
        }
        Map<String, Area> areas = new java.util.LinkedHashMap<>();
        for (String id : places.getKeys(false)) {
            ConfigurationSection place = places.getConfigurationSection(id);
            if (place == null) {
                continue;
            }
            String world = place.getString("world", defaultWorld);
            Set<ChunkPos> chunks = new LinkedHashSet<>();
            for (String raw : place.getStringList("chunks")) {
                int[] xz = chunk(raw);
                if (xz == null) {
                    log.warning("server-land.places." + id + ": \"" + raw + "\" is not a chunk like \"24,-30\"; skipped.");
                } else {
                    chunks.add(new ChunkPos(world, xz[0], xz[1]));
                }
            }
            if (chunks.isEmpty()) {
                continue;
            }
            String color = place.getString("color", "#ffffff");
            if (!color.matches("#[0-9a-fA-F]{6}")) {
                log.warning("server-land.places." + id + ": color must look like \"#ffd34d\"; using white.");
                color = "#ffffff";
            }
            areas.put(id, new Area(id, place.getString("name", id), color, Integer.parseInt(color.substring(1), 16), chunks));
        }
        return new ServerLand(areas);
    }

    /** {x, z} from "24,-30", or null. */
    static int[] chunk(String raw) {
        String[] parts = raw.split(",");
        try {
            return parts.length == 2 ? new int[]{Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim())} : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The server's land at this chunk, or null. */
    public Area at(ChunkPos pos) {
        return byChunk.get(pos);
    }

    public boolean holds(ChunkPos pos) {
        return byChunk.containsKey(pos);
    }

    public Collection<Area> all() {
        return List.copyOf(areas.values());
    }
}
