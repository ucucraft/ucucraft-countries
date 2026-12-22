package com.ucucraft.countries.path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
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

/**
 * The shipped paths.yml is a set of skill trees: three branches per path, each a root that forks into two
 * routes and joins at a capstone, every link between neighbouring rows, every node translated, nothing unknown.
 */
class PathTreeTest {

    private static final YamlConfiguration PATHS = YamlConfiguration.loadConfiguration(new File("src/main/resources/paths.yml"));
    private static final YamlConfiguration ERAS = YamlConfiguration.loadConfiguration(new File("src/main/resources/eras.yml"));
    private static final Set<String> TYPES = Set.of("attribute", "potion", "damage", "drops", "on-kill", "claim-limit",
            "era-cost", "intrusion-stealth", "standing", "raid-terms", "alliance", "ability");
    private static final Set<String> COUNTRY_WIDE = Set.of("standing", "raid-terms");

    private static final YamlConfiguration UK = YamlConfiguration.loadConfiguration(new File("src/main/resources/lang/paths/uk.yml"));
    private static final List<String> ROWS = List.of("copper-age", "iron-age", "gold-age", "diamond-age", "netherite-age");

    private static List<String> eraOrder() {
        List<String> order = new ArrayList<>();
        for (Map<?, ?> era : ERAS.getMapList("eras")) {
            order.add(String.valueOf(era.get("id")));
        }
        return order;
    }

    /** Copper to Netherite gives ten points; a branch has eight nodes, so one branch fills and another starts. */
    @Test
    void pointsCoverOneBranchAndAPart() {
        List<String> order = eraOrder();
        int from = order.indexOf(PATHS.getString("settings.points-from"));
        assertTrue(from >= 0, "points-from is a real era");
        assertEquals(10, order.indexOf("netherite-age") - from + 1);
        assertEquals(5, PATHS.getInt("settings.title-picks"));
    }

    @Test
    void everyBranchIsARootTwoRoutesAndACapstone() {
        ConfigurationSection paths = PATHS.getConfigurationSection("paths");
        assertEquals(Set.of("war", "shadows", "industry", "trade", "diplomacy"), paths.getKeys(false));
        for (String id : paths.getKeys(false)) {
            ConfigurationSection branches = paths.getConfigurationSection(id + ".branches");
            assertEquals(3, branches.getKeys(false).size(), id);
            Set<String> pathNodes = new HashSet<>();
            for (String branch : branches.getKeys(false)) {
                ConfigurationSection nodes = branches.getConfigurationSection(branch + ".nodes");
                String where = id + "/" + branch;
                assertEquals(8, nodes.getKeys(false).size(), where);
                int[] perRow = new int[ROWS.size()];
                for (String node : nodes.getKeys(false)) {
                    String at = where + "/" + node;
                    assertTrue(pathNodes.add(node), "node id used twice in " + id + ": " + node);
                    int row = ROWS.indexOf(nodes.getString(node + ".era"));
                    assertTrue(row >= 0, at + " sits at a tree row");
                    perRow[row]++;
                    List<String> requires = nodes.getStringList(node + ".requires");
                    assertEquals(row == 0, requires.isEmpty(), at + ": only the Copper node is a root");
                    for (String parent : requires) {
                        assertTrue(nodes.contains(parent), at + " requires a node of its own branch: " + parent);
                        assertEquals(row - 1, ROWS.indexOf(nodes.getString(parent + ".era")),
                                at + " requires a node in the row before: " + parent);
                    }
                    assertEquals(row == 4 ? 2 : row == 0 ? 0 : 1, requires.size(), at + " parents");
                    assertTrue(!nodes.getStringList(node + ".description").isEmpty(), at);
                    assertTrue(!nodes.getMapList(node + ".effects").isEmpty(), at);
                    String uk = "path." + id + ".branches." + branch + ".nodes." + node;
                    assertTrue(UK.isString(uk + ".display") && !UK.getStringList(uk + ".description").isEmpty(),
                            at + " has a Ukrainian name and description");
                }
                assertArrayEquals(new int[] {1, 2, 2, 2, 1}, perRow, where);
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
                for (String node : nodes.getKeys(false)) {
                    effects.addAll(nodes.getMapList(node + ".effects"));
                }
            }
        }
        return effects;
    }
}
