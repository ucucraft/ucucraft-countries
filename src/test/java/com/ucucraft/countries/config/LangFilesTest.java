package com.ucucraft.countries.config;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/**
 * Every translation has the English messages with the same {placeholders}, and every name it
 * translates by id (era, path, ability, rank, rating tier) names something that exists.
 */
class LangFilesTest {

    private static final String[] FOLDERS = {"lang", "lang/eras", "lang/paths"};
    private static final String[] LANGS = {"uk"};
    private static final Set<String> OVERRIDES = Set.of("era", "path", "ability", "rank", "rating-tier", "requirement", "building");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-z_]+)}");
    private static final Pattern USAGE = Pattern.compile("(.*[.-])?(help|usage).*");

    private static YamlConfiguration load(String path) {
        return YamlConfiguration.loadConfiguration(new File("src/main/resources/" + path));
    }

    @Test
    void translationsMatchEnglish() {
        List<String> problems = new ArrayList<>();
        for (String folder : FOLDERS) {
            YamlConfiguration en = load(folder + "/en.yml");
            for (String lang : LANGS) {
                YamlConfiguration other = load(folder + "/" + lang + ".yml");
                for (String key : en.getKeys(false)) {
                    if (!other.contains(key)) {
                        problems.add(folder + "/" + lang + ": missing " + key);
                    } else if (!USAGE.matcher(key).matches()
                            && !placeholders(en.getString(key, "")).equals(placeholders(other.getString(key, "")))) {
                        problems.add(folder + "/" + lang + ": placeholders differ in " + key);
                    }
                }
                for (String key : other.getKeys(false)) {
                    if (!en.contains(key) && !OVERRIDES.contains(key)) {
                        problems.add(folder + "/" + lang + ": unknown key " + key);
                    }
                }
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void overridesNameRealIds() {
        Set<String> eras = new TreeSet<>();
        for (var era : load("eras.yml").getMapList("eras")) {
            eras.add(String.valueOf(era.get("id")));
        }
        YamlConfiguration paths = load("paths.yml");
        Set<String> abilities = new TreeSet<>();
        Matcher m = Pattern.compile("type: ability, id: ([a-z-]+)").matcher(read("paths.yml"));
        while (m.find()) {
            abilities.add(m.group(1));
        }
        YamlConfiguration config = load("config.yml");
        Set<String> ranks = new TreeSet<>();
        for (var rank : config.getMapList("ranks")) {
            ranks.add(String.valueOf(rank.get("id")));
        }
        Set<String> tiers = new TreeSet<>();
        for (var tier : config.getMapList("rating.tiers")) {
            tiers.add(String.valueOf(tier.get("id")));
        }

        List<String> problems = new ArrayList<>();
        for (String folder : FOLDERS) {
            for (String lang : LANGS) {
                YamlConfiguration file = load(folder + "/" + lang + ".yml");
                check(problems, file, "era", eras);
                check(problems, file, "ability", abilities);
                check(problems, file, "rank", ranks);
                check(problems, file, "rating-tier", tiers);
                ConfigurationSection path = file.getConfigurationSection("path");
                if (path != null) {
                    for (String id : path.getKeys(false)) {
                        if (!paths.isConfigurationSection("paths." + id)) {
                            problems.add("path." + id + " is not in paths.yml");
                            continue;
                        }
                        ConfigurationSection t = path.getConfigurationSection(id + ".tiers");
                        for (String era : t == null ? Set.<String>of() : t.getKeys(false)) {
                            if (!paths.isConfigurationSection("paths." + id + ".tiers." + era)) {
                                problems.add("path." + id + ".tiers." + era + " is not in paths.yml");
                            }
                        }
                    }
                }
            }
        }
        assertTrue(!eras.isEmpty() && !ranks.isEmpty() && !tiers.isEmpty(), "could not read ids from the configs");
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    private static void check(List<String> problems, YamlConfiguration file, String root, Set<String> ids) {
        ConfigurationSection section = file.getConfigurationSection(root);
        if (section == null) {
            return;
        }
        for (String id : section.getKeys(false)) {
            if (!ids.contains(id)) {
                problems.add(root + "." + id + " names no known id " + ids);
            }
        }
    }

    private static String read(String path) {
        try {
            return java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/" + path));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static Set<String> placeholders(String text) {
        Set<String> found = new TreeSet<>();
        Matcher m = PLACEHOLDER.matcher(text);
        while (m.find()) {
            found.add(m.group(1));
        }
        return found;
    }
}
