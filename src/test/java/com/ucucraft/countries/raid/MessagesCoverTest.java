package com.ucucraft.countries.raid;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/** Every raid, rating, breach and battle message the code sends exists in the bundled language file (buff type names aside). */
class MessagesCoverTest {

    private static final Pattern KEY = Pattern.compile(
            "\"((?:raid|intrusion|breach|rating|battle)-[a-z-]+|admin-(?:raid|rating|breach|battle)[a-z-]*|info-rating|help-ra[a-z]+)\"");

    @Test
    void everyKeyIsInEnglish() throws IOException {
        YamlConfiguration en = YamlConfiguration.loadConfiguration(new File("src/main/resources/lang/en.yml"));
        List<String> missing = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                Matcher m = KEY.matcher(Files.readString(file));
                while (m.find()) {
                    String key = m.group(1);
                    if (key.endsWith("-") || key.equals("intrusion-stealth") || key.equals("raid-terms") || key.equals("battle-terms")) {
                        continue;
                    }
                    if (!en.contains(key)) {
                        missing.add(key + " (" + file.getFileName() + ")");
                    }
                }
            }
        }
        for (RaidState state : RaidState.values()) {
            if (!en.contains("raid-state-" + state.id())) {
                missing.add("raid-state-" + state.id());
            }
        }
        assertTrue(missing.isEmpty(), "missing messages: " + missing);
    }
}
