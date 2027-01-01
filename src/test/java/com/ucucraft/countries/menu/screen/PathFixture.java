package com.ucucraft.countries.menu.screen;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import com.ucucraft.countries.menu.view.MenuData.ItemAmount;
import com.ucucraft.countries.menu.view.MenuData.NodeState;
import com.ucucraft.countries.menu.view.MenuData.OwnTree;
import com.ucucraft.countries.menu.view.MenuData.PathBranchRow;
import com.ucucraft.countries.menu.view.MenuData.PathCard;
import com.ucucraft.countries.menu.view.MenuData.PathChoice;
import com.ucucraft.countries.menu.view.MenuData.PathNode;
import com.ucucraft.countries.menu.view.MenuData.PathTier;
import com.ucucraft.countries.menu.view.MenuData.PathTree;
import com.ucucraft.ui.core.IconRef;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;

/** Path trees for the screen tests, built from the shipped paths.yml and its translation. */
final class PathFixture {

    static final YamlConfiguration PATHS = YamlConfiguration.loadConfiguration(new File("src/main/resources/paths.yml"));
    private static final YamlConfiguration UK = YamlConfiguration.loadConfiguration(new File("src/main/resources/lang/paths/uk.yml"));
    private static final List<String> COLUMNS = List.of("copper-age", "iron-age", "gold-age", "diamond-age", "netherite-age");
    private static final List<String> EN_ERAS = List.of("Copper Age", "Iron Age", "Golden Age", "Diamond Age", "Netherite Age");
    private static final List<String> UK_ERAS = List.of("Мідна доба", "Залізна доба", "Золота доба", "Діамантова доба", "Незеритова доба");

    private PathFixture() {
    }

    static PathCard card(String path, String language, boolean mine) {
        ConfigurationSection text = text(path, language);
        return new PathCard(path, parse(text.getString("display")), lines(text), mine);
    }

    /** {@code taken} null makes it a tree the viewer's country doesn't walk. */
    static PathTree tree(String path, String language, PathCard card, Set<String> taken, int reached, int points, boolean stress,
                         String pickLock, String chooseLock) {
        ConfigurationSection file = PATHS.getConfigurationSection("paths." + path);
        ConfigurationSection text = text(path, language);
        List<String> eras = "uk".equals(language) ? UK_ERAS : EN_ERAS;
        int left = taken == null ? 0 : points - taken.size();
        String rootId = file.getConfigurationSection("root").getKeys(false).iterator().next();
        List<PathBranchRow> rows = new ArrayList<>();
        for (String branch : file.getConfigurationSection("branches").getKeys(false)) {
            ConfigurationSection nodes = file.getConfigurationSection("branches." + branch + ".nodes");
            ConfigurationSection words = text.getConfigurationSection("branches." + branch);
            List<String> ids = List.copyOf(nodes.getKeys(false));
            List<PathNode> list = new ArrayList<>();
            for (String id : ids) {
                list.add(node(nodes.getConfigurationSection(id), words.getConfigurationSection("nodes." + id), ids, taken, reached, left, stress));
            }
            rows.add(new PathBranchRow(branch, name(words, stress),
                    taken == null ? 0 : (int) ids.stream().filter(taken::contains).count(), list));
        }
        List<PathTier> tiers = new ArrayList<>();
        for (String era : file.getConfigurationSection("tiers").getKeys(false)) {
            ConfigurationSection words = text.getConfigurationSection("tiers." + era);
            tiers.add(new PathTier(name(words, stress), Component.text(eras.get(COLUMNS.indexOf(era))),
                    taken != null && COLUMNS.indexOf(era) <= reached, lines(words)));
        }
        return new PathTree(card, eras.stream().map(e -> (Component) Component.text(stress ? e + " of the Long Name" : e)).toList(),
                node(file.getConfigurationSection("root." + rootId), text.getConfigurationSection("root." + rootId), List.of(),
                        taken, reached, left, stress), rows, tiers, reached,
                taken == null ? null : new OwnTree(null, 5, left, points, pickLock, stress, "8 Diamond",
                        List.of(new ItemAmount(IconRef.of("minecraft:diamond"), Component.text("diamond"), 8)), 0, null),
                taken == null ? new PathChoice(chooseLock, true, false) : null);
    }

    private static PathNode node(ConfigurationSection node, ConfigurationSection words, List<String> branch, Set<String> taken,
                                 int reached, int left, boolean stress) {
        int column = COLUMNS.indexOf(node.getString("era"));
        List<String> requires = node.getStringList("requires");
        NodeState state;
        if (taken == null) {
            state = NodeState.BROWSE;
        } else if (taken.contains(node.getName())) {
            state = NodeState.TAKEN;
        } else if (column > reached) {
            state = NodeState.LOCKED;
        } else if (!requires.isEmpty() && requires.stream().noneMatch(taken::contains)) {
            state = NodeState.NEEDS_PARENT;
        } else {
            state = left > 0 ? NodeState.OPEN : NodeState.NO_POINTS;
        }
        // indexOf gives -1, which is PathNode.ROOT, for a parent outside the branch.
        return new PathNode(node.getName(), column, name(words, stress), lines(words), requires.stream().map(branch::indexOf).toList(),
                state, "minecraft:" + node.getString("icon").replace("minecraft:", ""));
    }

    private static ConfigurationSection text(String path, String language) {
        return "uk".equals(language) ? UK.getConfigurationSection("path." + path) : PATHS.getConfigurationSection("paths." + path);
    }

    private static Component name(ConfigurationSection words, boolean stress) {
        Component name = parse(words.getString("display"));
        return stress ? name.append(Component.text(" of the Hundred Banners")) : name;
    }

    private static List<Component> lines(ConfigurationSection words) {
        return words.getStringList("description").stream().map(PathFixture::parse).toList();
    }

    private static Component parse(String text) {
        return MiniMessage.miniMessage().deserialize(text);
    }
}
