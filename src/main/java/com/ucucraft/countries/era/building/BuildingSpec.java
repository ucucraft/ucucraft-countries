package com.ucucraft.countries.era.building;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

/**
 * One building from the {@code buildings} section of eras.yml: what a room must hold to count.
 *
 * @param staff  true when a passed check opens a ticket and staff decide, false when it counts at once
 * @param count  how many separate rooms of this kind the country needs
 * @param floor  floor tiles: how many columns the room covers
 * @param stone  share of full wall, floor and roof blocks that must be stone or brick, 0 to 100
 * @param needs  block group id to how many of them the room must hold or touch
 */
public record BuildingSpec(String id, String display, boolean staff, int count, int floor, int stone,
                           Map<String, Integer> needs) {

    /** The groups a building may ask for, read from {@code building-blocks}; each keeps its blocks in the order listed. */
    public record Groups(Map<String, Set<Material>> groups) {

        public Set<Material> of(String group) {
            return groups.getOrDefault(group, Set.of());
        }

        public boolean has(String group) {
            return groups.containsKey(group);
        }

        /** Reads each group's patterns; warns about patterns that name nothing. */
        public static Groups read(ConfigurationSection section, Collection<Material> materials, Consumer<String> warn) {
            Map<String, Set<Material>> map = new LinkedHashMap<>();
            if (section != null) {
                for (String group : section.getKeys(false)) {
                    Set<Material> set = new LinkedHashSet<>();
                    for (String pattern : section.getStringList(group)) {
                        List<Material> found = match(pattern, materials);
                        if (found.isEmpty()) warn.accept("Block pattern '" + pattern + "' in building-blocks." + group + " matches nothing");
                        set.addAll(found);
                    }
                    map.put(group, java.util.Collections.unmodifiableSet(set));
                }
            }
            return new Groups(map);
        }

        /** A material name, or a name with {@code *} standing for any run of letters, such as {@code *_BED}. */
        static List<Material> match(String pattern, Collection<Material> materials) {
            String upper = pattern.trim().toUpperCase();
            Pattern regex = Pattern.compile(upper.replace("*", "[A-Z_]*"));
            List<Material> out = new ArrayList<>();
            for (Material material : materials) {
                if (!material.name().startsWith("LEGACY_") && regex.matcher(material.name()).matches()) out.add(material);
            }
            return out;
        }
    }

    public static BuildingSpec read(String id, ConfigurationSection section, Groups groups, String display,
                                    Consumer<String> warn) {
        Map<String, Integer> needs = new LinkedHashMap<>();
        ConfigurationSection raw = section.getConfigurationSection("needs");
        if (raw != null) {
            for (String group : raw.getKeys(false)) {
                if (!groups.has(group)) {
                    warn.accept("Building '" + id + "' needs unknown block group '" + group + "'");
                    continue;
                }
                needs.put(group, Math.max(1, raw.getInt(group, 1)));
            }
        }
        String review = section.getString("review", "auto");
        return new BuildingSpec(id, display, "staff".equalsIgnoreCase(review), Math.max(1, section.getInt("count", 1)),
                Math.max(0, section.getInt("floor", 0)), Math.max(0, Math.min(100, section.getInt("stone", 0))),
                java.util.Collections.unmodifiableMap(needs));
    }

    /** One thing a room falls short of. {@code what} is a group id, or "floor" or "stone". */
    public record Shortfall(String what, int have, int need) {
    }

    /** What the room still lacks for this building; empty when it passes. */
    public List<Shortfall> missing(RoomScanner.Room room, Groups groups) {
        List<Shortfall> out = new ArrayList<>();
        if (room.floor() < floor) out.add(new Shortfall("floor", room.floor(), floor));
        if (room.stonePercent() < stone) out.add(new Shortfall("stone", room.stonePercent(), stone));
        for (Map.Entry<String, Integer> need : needs.entrySet()) {
            int have = room.count(groups.of(need.getKey()));
            if (have < need.getValue()) out.add(new Shortfall(need.getKey(), have, need.getValue()));
        }
        return out;
    }
}
