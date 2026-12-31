package com.ucucraft.countries.era;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import com.ucucraft.countries.vault.Reserve;

/** The shipped eras.yml: every line resolves, nothing is gated twice, and no era asks for what it locks away. */
class EraLadderTest {

    private static final YamlConfiguration ERAS = YamlConfiguration.loadConfiguration(new File("src/main/resources/eras.yml"));

    private static List<ConfigurationSection> eras() {
        List<ConfigurationSection> out = new ArrayList<>();
        for (Map<?, ?> raw : ERAS.getMapList("eras")) {
            MemoryConfiguration section = new MemoryConfiguration();
            raw.forEach((k, v) -> section.set(String.valueOf(k), v));
            out.add(section);
        }
        return out;
    }

    /** Material to the index of the era that unlocks it. */
    private static Map<Material, Integer> gates(List<String> warnings) {
        Map<Material, Integer> gated = new HashMap<>();
        Map<String, Integer> items = new HashMap<>();
        List<ConfigurationSection> eras = eras();
        for (int i = 0; i < eras.size(); i++) {
            for (String line : eras.get(i).getStringList("unlocks")) {
                Unlock unlock = Unlock.parse(line, List.of(Material.values()), warnings::add);
                if (unlock == null) continue;
                if (unlock.customId() != null && items.put(unlock.customId(), i) != null) warnings.add("twice: " + line);
                for (Material m : unlock.materials()) {
                    if (gated.put(m, i) != null) warnings.add("twice: " + m);
                }
            }
        }
        return gated;
    }

    @Test
    void everyUnlockResolvesOnce() {
        List<String> warnings = new ArrayList<>();
        Map<Material, Integer> gated = gates(warnings);
        assertEquals(List.of(), warnings);
        assertTrue(gated.size() > 250, "the ladder gates a lot: " + gated.size());
    }

    /** Every item held back from use is one an era unlocks, and looted gear (armour, bows) is not among them. */
    @Test
    void onlyRedstoneIsHeldBackFromUse() {
        Map<Material, Integer> gated = gates(new ArrayList<>());
        List<String> warnings = new ArrayList<>();
        List<Material> used = new ArrayList<>();
        for (String line : ERAS.getStringList("settings.gate.use-and-place")) {
            Unlock unlock = Unlock.parse(line, List.of(Material.values()), warnings::add);
            if (unlock != null) used.addAll(unlock.materials());
        }
        assertEquals(List.of(), warnings);
        for (Material m : used) assertTrue(gated.containsKey(m), m + " is unlocked by an era");
        assertTrue(used.contains(Material.REDSTONE));
        for (Material m : List.of(Material.IRON_CHESTPLATE, Material.BOW, Material.CROSSBOW, Material.GOLDEN_APPLE, Material.MACE)) {
            assertTrue(!used.contains(m), m + " works when looted");
        }
    }

    /** What is off in every era must not be listed as an unlock too. */
    @Test
    void netheriteArmourIsOffInEveryEra() {
        Map<Material, Integer> gated = gates(new ArrayList<>());
        List<String> warnings = new ArrayList<>();
        List<Material> never = new ArrayList<>();
        for (String line : ERAS.getStringList("settings.gate.never")) {
            Unlock unlock = Unlock.parse(line, List.of(Material.values()), warnings::add);
            if (unlock != null) never.addAll(unlock.materials());
        }
        assertEquals(List.of(), warnings);
        assertEquals(List.of(Material.NETHERITE_HELMET, Material.NETHERITE_CHESTPLATE, Material.NETHERITE_LEGGINGS,
                Material.NETHERITE_BOOTS), never);
        for (Material m : never) assertTrue(!gated.containsKey(m), m + " is not an unlock");
    }

    @Test
    void familiesShowTheirPlainMember() {
        Unlock lanterns = Unlock.parse("*COPPER_LANTERN", List.of(Material.values()), w -> { });
        assertNotNull(lanterns);
        assertEquals(Material.COPPER_LANTERN, lanterns.shown());
        assertEquals(8, lanterns.materials().size());
        Unlock boxes = Unlock.parse("*SHULKER_BOX", List.of(Material.values()), w -> { });
        assertEquals(Material.SHULKER_BOX, boxes.shown());
        assertEquals(17, boxes.materials().size());
        assertEquals("rose_gold_ingot", Unlock.parse("item:rose_gold_ingot", List.of(), w -> { }).customId());
    }

    /** A payment can't need an item the country is only allowed to make in that era or later. */
    @Test
    void paymentsUseWhatIsAlreadyUnlocked() {
        Map<Material, Integer> gated = gates(new ArrayList<>());
        List<ConfigurationSection> eras = eras();
        List<String> problems = new ArrayList<>();
        for (int i = 0; i < eras.size(); i++) {
            for (Map<?, ?> req : eras.get(i).getMapList("requirements")) {
                if ("trophy".equals(req.get("type")) || !(req.get("items") instanceof Map<?, ?> items)) continue;
                for (Object key : items.keySet()) {
                    Material m = Material.matchMaterial(String.valueOf(key));
                    assertNotNull(m, "material " + key);
                    // Mined drops (redstone) may be paid in the era that unlocks them; made things may not.
                    int gate = gated.getOrDefault(m, 0);
                    if (gate > i || (gate == i && m != Material.REDSTONE)) {
                        problems.add(eras.get(i).getString("id") + " pays " + m);
                    }
                }
            }
        }
        assertEquals(List.of(), problems);
    }

    /** Payments are saved up in the vault under the caps of the era before, so every option has to fit there. */
    @Test
    void paymentsFitTheVaultOfTheEraBefore() {
        List<ConfigurationSection> eras = eras();
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (int i = 1; i < eras.size(); i++) {
            if (!(eras.get(i - 1).get("vault-caps") instanceof Map<?, ?> caps)) continue;
            Map<String, Integer> needed = new HashMap<>();
            for (Map<?, ?> req : eras.get(i).getMapList("requirements")) {
                if ("trophy".equals(req.get("type")) || !(req.get("items") instanceof Map<?, ?> items)) continue;
                Map<String, Integer> dearest = new HashMap<>();
                for (Map.Entry<?, ?> item : items.entrySet()) {
                    Reserve reserve = Reserve.of(Material.matchMaterial(String.valueOf(item.getKey())));
                    if (reserve != null) dearest.merge(reserve.family(), reserve.units() * ((Number) item.getValue()).intValue(), Math::max);
                }
                dearest.forEach((family, units) -> needed.merge(family, units, Integer::sum));
            }
            for (var need : needed.entrySet()) {
                checked++;
                int cap = ((Number) caps.get(need.getKey())).intValue();
                if (need.getValue() > cap * 9) {
                    problems.add(eras.get(i).getString("id") + " asks " + need.getValue() / 9 + " " + need.getKey() + ", the vault holds " + cap);
                }
            }
        }
        assertEquals(List.of(), problems);
        assertTrue(checked > 8, "payments checked: " + checked);
    }

    @Test
    void namedErasExist() {
        List<String> ids = eras().stream().map(e -> e.getString("id")).toList();
        YamlConfiguration config = YamlConfiguration.loadConfiguration(new File("src/main/resources/config.yml"));
        ConfigurationSection ships = config.getConfigurationSection("blockships.eras");
        for (String ship : ships.getKeys(false)) {
            assertTrue(ids.contains(ships.getString(ship)), ship);
        }
        YamlConfiguration paths = YamlConfiguration.loadConfiguration(new File("src/main/resources/paths.yml"));
        for (String path : paths.getConfigurationSection("paths").getKeys(false)) {
            ConfigurationSection tiers = paths.getConfigurationSection("paths." + path + ".tiers");
            if (tiers == null) continue;
            for (String era : tiers.getKeys(false)) assertTrue(ids.contains(era), path + " tier " + era);
        }
        YamlConfiguration uk = YamlConfiguration.loadConfiguration(new File("src/main/resources/lang/eras/uk.yml"));
        for (String id : ids) assertNotNull(uk.getString("era." + id), "Ukrainian name for " + id);
    }
}
