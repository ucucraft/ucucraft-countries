package com.ucucraft.countries.path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import com.ucucraft.countries.path.buff.BuffScope;
import com.ucucraft.countries.rating.RatingMath;

/** The shipped paths.yml is a full tree: three branches per path, a node at every milestone, nothing unknown. */
class PathTreeTest {

    private static final YamlConfiguration PATHS = YamlConfiguration.loadConfiguration(new File("src/main/resources/paths.yml"));
    private static final YamlConfiguration ERAS = YamlConfiguration.loadConfiguration(new File("src/main/resources/eras.yml"));
    private static final Set<String> TYPES = Set.of("attribute", "potion", "damage", "drops", "on-kill", "claim-limit",
            "era-cost", "intrusion-stealth", "standing", "raid-terms", "alliance", "ability");
    private static final Set<String> COUNTRY_WIDE = Set.of("standing", "raid-terms");

    private static List<String> milestones() {
        return PATHS.getStringList("settings.milestones");
    }

    @Test
    void milestonesAreRealErasInOrder() {
        List<String> order = new ArrayList<>();
        for (Map<?, ?> era : ERAS.getMapList("eras")) {
            order.add(String.valueOf(era.get("id")));
        }
        List<String> milestones = milestones();
        assertEquals(5, milestones.size());
        int last = -1;
        for (String id : milestones) {
            int index = order.indexOf(id);
            assertTrue(index > last, id + " is a real era after the one before it");
            last = index;
        }
    }

    @Test
    void everyPathHasThreeFullBranches() {
        ConfigurationSection paths = PATHS.getConfigurationSection("paths");
        assertEquals(Set.of("war", "shadows", "industry", "trade", "diplomacy"), paths.getKeys(false));
        for (String id : paths.getKeys(false)) {
            ConfigurationSection branches = paths.getConfigurationSection(id + ".branches");
            assertEquals(3, branches.getKeys(false).size(), id);
            for (String branch : branches.getKeys(false)) {
                ConfigurationSection nodes = branches.getConfigurationSection(branch + ".nodes");
                assertEquals(new HashSet<>(milestones()), nodes.getKeys(false), id + "/" + branch);
                for (String era : nodes.getKeys(false)) {
                    assertTrue(!nodes.getStringList(era + ".description").isEmpty(), id + "/" + branch + "/" + era);
                    assertTrue(!nodes.getMapList(era + ".effects").isEmpty(), id + "/" + branch + "/" + era);
                }
            }
        }
    }

    @Test
    void effectsUseKnownTypesAndScopes() {
        List<String> problems = new ArrayList<>();
        Set<String> abilities = new HashSet<>();
        Set<String> scopes = new HashSet<>();
        for (BuffScope.Condition c : BuffScope.Condition.values()) {
            scopes.add(c.name().toLowerCase().replace('_', '-'));
        }
        for (Map<?, ?> effect : allEffects()) {
            String type = String.valueOf(effect.get("type"));
            if (!TYPES.contains(type)) {
                problems.add("type " + type);
            }
            Object scope = effect.get("scope");
            List<?> names = scope instanceof List<?> list ? list : scope == null ? List.of() : List.of(scope);
            for (Object name : names) {
                if (!scopes.contains(String.valueOf(name))) {
                    problems.add("scope " + name);
                }
                if (COUNTRY_WIDE.contains(type) && !Set.of("at-war", "at-peace", "always").contains(String.valueOf(name))) {
                    problems.add(type + " can't use scope " + name);
                }
            }
            if ("ability".equals(type) && !abilities.add(String.valueOf(effect.get("id")))) {
                problems.add("ability id twice: " + effect.get("id"));
            }
        }
        assertEquals(List.of(), problems);
    }

    /** With two picks needed, four earlier picks always leave a branch whose capstone is open. */
    @Test
    void someCapstoneIsAlwaysReachable() {
        int need = PATHS.getInt("settings.capstone-requires");
        int earlier = milestones().size() - 1;
        for (int build = 0; build < Math.pow(3, earlier); build++) {
            int[] counts = new int[3];
            for (int i = 0, b = build; i < earlier; i++, b /= 3) {
                counts[b % 3]++;
            }
            assertTrue(Math.max(counts[0], Math.max(counts[1], counts[2])) >= need, "build " + build);
        }
    }

    @Test
    void ratingFloorStopsLossesButNeverRaises() {
        assertEquals(20, RatingMath.lossWithFloor(25, 10, 20));
        assertEquals(15, RatingMath.lossWithFloor(15, 10, 20));
        assertEquals(15, RatingMath.lossWithFloor(25, 10, 0));
        assertEquals(22, RatingMath.lossWithFloor(25, 3, 20));
    }

    private static List<Map<?, ?>> allEffects() {
        List<Map<?, ?>> effects = new ArrayList<>();
        ConfigurationSection paths = PATHS.getConfigurationSection("paths");
        for (String id : paths.getKeys(false)) {
            ConfigurationSection tiers = paths.getConfigurationSection(id + ".tiers");
            for (String era : tiers.getKeys(false)) {
                effects.addAll(tiers.getMapList(era + ".effects"));
            }
            ConfigurationSection branches = paths.getConfigurationSection(id + ".branches");
            for (String branch : branches.getKeys(false)) {
                ConfigurationSection nodes = branches.getConfigurationSection(branch + ".nodes");
                for (String era : nodes.getKeys(false)) {
                    effects.addAll(nodes.getMapList(era + ".effects"));
                }
            }
        }
        return effects;
    }
}
