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
import com.ucucraft.countries.path.buff.PerkBuff;
import com.ucucraft.countries.rating.RatingMath;

/**
 * The shipped paths.yml is a set of skill trees: one tree per path, a single root that forks into three
 * branches, each ending in a capstone that rules the other two out, every node translated, nothing unknown.
 */
class PathTreeTest {

    private static final YamlConfiguration PATHS = YamlConfiguration.loadConfiguration(new File("src/main/resources/paths.yml"));
    private static final YamlConfiguration ERAS = YamlConfiguration.loadConfiguration(new File("src/main/resources/eras.yml"));
    private static final Set<String> TYPES = Set.of("attribute", "potion", "damage", "drops", "on-kill", "claim-limit",
            "era-cost", "intrusion-stealth", "standing", "raid-terms", "battle-terms", "alliance", "ability", "perk",
            "nomad", "plunder");
    private static final Set<String> COUNTRY_WIDE = Set.of("standing", "raid-terms", "battle-terms");

    private static final YamlConfiguration UK = YamlConfiguration.loadConfiguration(new File("src/main/resources/lang/paths/uk.yml"));
    private static final List<String> ROWS = List.of("copper-age", "iron-age", "gold-age", "diamond-age", "netherite-age");

    private static List<String> eraOrder() {
        List<String> order = new ArrayList<>();
        for (Map<?, ?> era : ERAS.getMapList("eras")) {
            order.add(String.valueOf(era.get("id")));
        }
        return order;
    }

    /** Seven points for 12 to 14 nodes: a country takes about half its tree. */
    @Test
    void pointsCoverAboutHalfATree() {
        List<String> at = PATHS.getStringList("settings.points-at");
        assertEquals(7, at.size());
        assertTrue(eraOrder().containsAll(at), "points come at real eras");
        assertTrue(at.containsAll(ROWS), "every column brings a point");
        assertEquals(3, PATHS.getInt("settings.title-picks"));
    }

    /** War saves on eras by raiding: the gains add up to the cap, and never lower what is saved already. */
    @Test
    void plunderStopsAtItsCap() {
        var terms = new com.ucucraft.countries.path.buff.PlunderBuff(0.03, 0.06, 0.12, 72);
        double saved = 0;
        for (int i = 0; i < 3; i++) {
            saved = terms.after(saved, terms.perRaid());
        }
        assertEquals(0.09, saved, 1e-9);
        assertEquals(0.12, terms.after(saved, terms.perBattle()), 1e-9);
        assertEquals(0.2, terms.after(0.2, terms.perRaid()), 1e-9);
        assertEquals("3", PathManager.percent(0.03));
        assertEquals("2.5", PathManager.percent(0.025));
    }

    @Test
    void nomadsBuildAgainFromARealEra() {
        for (Map<?, ?> effect : PATHS.getMapList("paths.war.tiers.copper-age.effects")) {
            if ("nomad".equals(effect.get("type"))) {
                assertTrue(eraOrder().contains(String.valueOf(effect.get("buildings-from"))));
                return;
            }
        }
        throw new AssertionError("the Path of War has no nomad terms");
    }

    @Test
    void everyPathIsOneTree() {
        ConfigurationSection paths = PATHS.getConfigurationSection("paths");
        assertEquals(Set.of("war", "shadows", "industry", "trade", "diplomacy"), paths.getKeys(false));
        for (String id : paths.getKeys(false)) {
            ConfigurationSection root = paths.getConfigurationSection(id + ".root");
            assertEquals(1, root.getKeys(false).size(), id + " grows from one node");
            String rootId = root.getKeys(false).iterator().next();
            assertEquals(0, ROWS.indexOf(root.getString(rootId + ".era")), id + " starts at Copper");
            described(root.getConfigurationSection(rootId), "path." + id + ".root." + rootId);
            assertEquals(3, paths.getConfigurationSection(id + ".tiers").getKeys(false).size(), id + " era perks");
            ConfigurationSection branches = paths.getConfigurationSection(id + ".branches");
            assertEquals(3, branches.getKeys(false).size(), id);
            Set<String> pathNodes = new HashSet<>(Set.of(rootId));
            Set<String> capstones = new HashSet<>();
            Set<String> shapes = new HashSet<>();
            int ends = 0;
            for (String branch : branches.getKeys(false)) {
                ConfigurationSection nodes = branches.getConfigurationSection(branch + ".nodes");
                String where = id + "/" + branch;
                assertEquals(nodes.getKeys(false), UK.getConfigurationSection("path." + id + ".branches." + branch + ".nodes").getKeys(false), where);
                StringBuilder shape = new StringBuilder();
                Set<String> parents = new HashSet<>();
                int first = 0;
                for (String node : nodes.getKeys(false)) {
                    String at = where + "/" + node;
                    assertTrue(pathNodes.add(node), "node id used twice in " + id + ": " + node);
                    int row = ROWS.indexOf(nodes.getString(node + ".era"));
                    assertTrue(row > 0, at + " sits at a tree column after the root");
                    List<String> requires = nodes.getStringList(node + ".requires");
                    assertEquals(1, requires.size(), at + " grows from one node");
                    String parent = requires.getFirst();
                    assertTrue((parent.equals(rootId) ? 0 : ROWS.indexOf(nodes.getString(parent + ".era", ""))) < row
                            && (parent.equals(rootId) || nodes.contains(parent)), at + " grows from an earlier node: " + parent);
                    first += parent.equals(rootId) ? 1 : 0;
                    parents.add(parent);
                    shape.append(row).append(parent.equals(rootId) ? "r" : ROWS.indexOf(nodes.getString(parent + ".era"))).append(' ');
                    if (row == 4) {
                        capstones.add(node);
                    }
                    described(nodes.getConfigurationSection(node), "path." + id + ".branches." + branch + ".nodes." + node);
                }
                assertEquals(1, first, where + " starts with one node");
                ends += (int) nodes.getKeys(false).stream().filter(n -> !parents.contains(n)).count();
                shapes.add(shape.toString());
            }
            assertEquals(3, shapes.size(), id + ": every branch has a shape of its own");
            assertTrue(ends <= 5, id + " fits the menu: " + ends);
            assertTrue(pathNodes.size() >= 11 && pathNodes.size() <= 14, id + " has " + pathNodes.size() + " nodes");
            assertEquals(2, capstones.size(), id + " capstones");
            for (String branch : branches.getKeys(false)) {
                ConfigurationSection nodes = branches.getConfigurationSection(branch + ".nodes");
                for (String node : nodes.getKeys(false)) {
                    Set<String> others = new HashSet<>(capstones);
                    others.remove(node);
                    assertEquals(capstones.contains(node) ? others : Set.of(), Set.copyOf(nodes.getStringList(node + ".excludes")),
                            node + ": a country holds one capstone");
                }
            }
        }
    }

    private static void described(ConfigurationSection node, String uk) {
        assertTrue(!node.getStringList("description").isEmpty() && !node.getMapList("effects").isEmpty(), uk);
        assertTrue(UK.isString(uk + ".display") && !UK.getStringList(uk + ".description").isEmpty(), uk + " in Ukrainian");
        for (Map<?, ?> effect : node.getMapList("effects")) {
            if ("ability".equals(effect.get("type"))) {
                String name = UK.getString("ability." + effect.get("id"));
                assertTrue(name != null, "ability " + effect.get("id") + " in Ukrainian");
                assertTrue(UK.getStringList(uk + ".description").getFirst().contains(plain(name) + ":"), uk + " names its ability");
            }
        }
    }

    private static String plain(String text) {
        return text.replaceAll("<[^>]*>", "");
    }

    @Test
    void everyNodeHasAnItemIcon() {
        ConfigurationSection paths = PATHS.getConfigurationSection("paths");
        for (String id : paths.getKeys(false)) {
            ConfigurationSection branches = paths.getConfigurationSection(id + ".branches");
            for (String branch : branches.getKeys(false)) {
                ConfigurationSection nodes = branches.getConfigurationSection(branch + ".nodes");
                Set<org.bukkit.Material> seen = new HashSet<>();
                for (String node : nodes.getKeys(false)) {
                    String name = nodes.getString(node + ".icon", "");
                    org.bukkit.Material icon = org.bukkit.Material.matchMaterial(name);
                    assertTrue(icon != null, id + "/" + branch + "/" + node + " icon " + name);
                    assertTrue(seen.add(icon), branch + " uses " + name + " twice");
                }
            }
        }
        for (String type : TYPES) {
            assertTrue(PathRegistry.defaultIcon(type) != org.bukkit.Material.PAPER, type + " has a default icon");
        }
    }

    /** Names of eras, paths, branches and nodes stay readable on the menu's panels, by the same limit as VisualLint. */
    @Test
    void namesAreReadable() {
        List<String> problems = new ArrayList<>();
        int panel = 0xFF29333A;
        for (YamlConfiguration file : List.of(PATHS, UK)) {
            for (String key : file.getKeys(true)) {
                if (key.endsWith("display")) {
                    contrast(problems, panel, key, file.getString(key));
                }
            }
        }
        for (Map<?, ?> era : ERAS.getMapList("eras")) {
            contrast(problems, panel, String.valueOf(era.get("id")), String.valueOf(era.get("display")));
        }
        ConfigurationSection uk = YamlConfiguration.loadConfiguration(new File("src/main/resources/lang/eras/uk.yml"))
                .getConfigurationSection("era");
        for (String id : uk.getKeys(false)) {
            contrast(problems, panel, "uk " + id, uk.getString(id));
        }
        assertEquals(List.of(), problems);
    }

    private static void contrast(List<String> problems, int panel, String where, String display) {
        var color = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(display).color();
        if (color != null) {
            double contrast = com.ucucraft.ui.core.Argb.contrast(0xFF000000 | color.value(), panel);
            if (contrast < 3) {
                problems.add(where + " " + display + " contrast " + Math.round(contrast * 10) / 10.0);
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
            if ("perk".equals(type)) {
                String perk = String.valueOf(effect.get("perk"));
                PerkBuff.Perk known = PerkBuff.Perk.of(perk);
                if (known == null) {
                    problems.add("perk " + perk);
                } else if (known.needsPotion() != effect.containsKey("potion")) {
                    problems.add("potion of perk " + perk);
                }
            }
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
            ConfigurationSection root = paths.getConfigurationSection(id + ".root");
            for (String node : root.getKeys(false)) {
                effects.addAll(root.getMapList(node + ".effects"));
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
