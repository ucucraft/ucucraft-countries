package com.ucucraft.countries.era;

import com.ucucraft.countries.config.ConfigText;
import com.ucucraft.countries.config.StockPreset;
import java.util.Set;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import com.ucucraft.countries.config.Sections;
import com.ucucraft.countries.era.requirement.Requirement;
import com.ucucraft.countries.era.requirement.RequirementFactory;
import com.ucucraft.countries.path.PathRegistry;
import com.ucucraft.countries.vault.VaultManager;

public final class EraRegistry {

    /** SHA-256 of every earlier stock eras.yml: the six-era, eight-era and twelve-era ladders and their revisions. */
    private static final Set<String> STOCK = Set.of(
            "0d07b9c99806b0fbbad500f54a8c22ea13c82cd262869210d3bbe0d1b602d5c8",
            "98b61a5cc8b4017db38db9efd2d68577ecde92768232566e0052dbcdfcfa5ad0",
            "cdc74c163e5132e527df7ba7ed530a69de7bd995b1717b22a5766411443363a8",
            "ff21e792f63bcd1b54b49a207486b243d85a239e1aebfa0d717b504ffe9f9f77",
            "673e3ccaad54979fa2bb8e9477900c5cd1d683f7b5e4c2105f256b1cb1fa0762",
            "700548d515c20a84abc8f45a269ffce9396d2cd5851f1024f0f3efd00dada968",
            "23e41002a9399baa700ca85778ef140672d1b619228f874119891b46e3121a13",
            "bbcead94b5d672c1b751262e32166bec01a538a1e27fecdef0c759712337e4e1",
            "db674d27b3b2eeb5f3a7ea0f1927772a685ef97761e49f568fb45af7556236e2",
            "77140265d8355de90276421bd552858000e8defc7260e2ff0264238b6bdc074b",
            "134333b2d0fd2fb85780e2a644f15876b1813bda91ce61306795fb669a2b98d3",
            "eda5575ad25914bd0dd18fbe2e82cb4d28a4e090e06748bdee69f44a2ef7958b",
            "8fb6ea3ac22ea76fb7896899ce6971779eb89cda63008ddea4340454ec1039cb",
            "85c4ebdcc79e1d2b6586a37f40a91a3ac89286c9d5c34a2992ed17324d45cd23",
            "b0d586fc031f309ca16a5940189e524c1d056170d92b1368ede96d1a3a9940ee");

    private final Plugin plugin;
    private final VaultManager vaults;
    private final PathRegistry paths;
    private final List<Era> eras = new ArrayList<>();
    private final Map<Material, Integer> gated = new HashMap<>();
    private final Map<String, Integer> gatedItems = new HashMap<>();
    private final Map<Integer, List<Unlock>> entries = new HashMap<>();
    private final java.util.Set<Material> useGated = new java.util.HashSet<>();
    private final java.util.Set<String> useGatedItems = new java.util.HashSet<>();
    private final java.util.Set<Material> never = new java.util.HashSet<>();
    private final java.util.Set<String> neverItems = new java.util.HashSet<>();
    private FileConfiguration config;
    private com.ucucraft.countries.era.building.BuildingSpec.Groups buildingGroups =
            new com.ucucraft.countries.era.building.BuildingSpec.Groups(Map.of());
    private final Map<String, com.ucucraft.countries.era.building.BuildingSpec> buildings = new java.util.LinkedHashMap<>();

    public EraRegistry(Plugin plugin, VaultManager vaults, PathRegistry paths) {
        this.plugin = plugin;
        this.vaults = vaults;
        this.paths = paths;
    }

    public void load() {
        eras.clear();
        gated.clear();
        gatedItems.clear();
        entries.clear();
        useGated.clear();
        useGatedItems.clear();
        never.clear();
        neverItems.clear();

        File file = new File(plugin.getDataFolder(), "eras.yml");
        if (!file.exists()) {
            plugin.saveResource("eras.yml", false);
        }
        StockPreset.upgrade(plugin, file, STOCK);
        config = YamlConfiguration.loadConfiguration(file);

        buildings.clear();
        buildingGroups = com.ucucraft.countries.era.building.BuildingSpec.Groups.read(
                config.getConfigurationSection("building-blocks"), List.of(Material.values()), plugin.getLogger()::warning);
        ConfigurationSection buildingSection = config.getConfigurationSection("buildings");
        if (buildingSection != null) {
            for (String id : buildingSection.getKeys(false)) {
                ConfigurationSection one = buildingSection.getConfigurationSection(id);
                if (one == null) continue;
                buildings.put(id, com.ucucraft.countries.era.building.BuildingSpec.read(id, one, buildingGroups,
                        ConfigText.display("building." + id, one.getString("display", id)), plugin.getLogger()::warning));
            }
        }
        RequirementFactory factory = new RequirementFactory(vaults, paths, buildings, plugin.getLogger());
        List<Map<?, ?>> raw = config.getMapList("eras");
        int index = 0;
        for (Map<?, ?> entry : raw) {
            ConfigurationSection section = Sections.of(entry);
            String id = section.getString("id");
            if (id == null) {
                plugin.getLogger().warning("Era at position " + index + " has no id, skipping");
                continue;
            }
            List<Requirement> requirements = new ArrayList<>();
            for (Map<?, ?> reqEntry : section.getMapList("requirements")) {
                Requirement requirement = factory.create(Sections.of(reqEntry), index);
                if (requirement != null) {
                    requirements.add(requirement);
                }
            }
            int baseLimit = section.getInt("base-chunk-limit", -1);
            int chunksPerPlayer = section.getInt("additional-chunks-per-player", 0);
            var caps = new HashMap<String, Integer>();
            var limits = section.getConfigurationSection("vault-caps");
            if (limits != null) {
                for (String key : limits.getKeys(false)) caps.put(key, limits.getInt(key));
            }
            Material icon = Material.matchMaterial(section.getString("icon", ""));
            if (icon == null || !icon.isItem()) icon = defaultIcon(id, section.getStringList("unlocks"));
            String sprite = section.getString("sprite", "block/" + icon.getKey().getKey());
            eras.add(new Era(id, index, ConfigText.display("era." + id, section.getString("display", id)), requirements, baseLimit, chunksPerPlayer, caps,
                    icon, sprite));
            List<Unlock> lines = new ArrayList<>();
            for (String name : section.getStringList("unlocks")) {
                Unlock unlock = Unlock.parse(name, List.of(Material.values()), plugin.getLogger()::warning);
                if (unlock == null) continue;
                lines.add(unlock);
                if (unlock.customId() != null) gatedItems.merge(unlock.customId(), index, Math::min);
                for (Material material : unlock.materials()) gated.merge(material, index, Math::min);
            }
            entries.put(index, List.copyOf(lines));
            index++;
        }
        for (String name : config.getStringList("settings.gate.use-and-place")) {
            Unlock unlock = Unlock.parse(name, List.of(Material.values()), plugin.getLogger()::warning);
            if (unlock == null) continue;
            if (unlock.customId() != null) useGatedItems.add(unlock.customId());
            useGated.addAll(unlock.materials());
        }
        for (String name : config.getStringList("settings.gate.never")) {
            Unlock unlock = Unlock.parse(name, List.of(Material.values()), plugin.getLogger()::warning);
            if (unlock == null) continue;
            if (unlock.customId() != null) neverItems.add(unlock.customId());
            never.addAll(unlock.materials());
        }
        if (eras.isEmpty()) {
            plugin.getLogger().warning("No eras defined in eras.yml; era gating is disabled");
        }
    }

    public com.ucucraft.countries.era.building.BuildingSpec.Groups buildingGroups() {
        return buildingGroups;
    }

    public Map<String, com.ucucraft.countries.era.building.BuildingSpec> buildings() {
        return buildings;
    }

    /** Guesses an icon for eras.yml files written before eras had one. */
    private static Material defaultIcon(String id, List<String> unlocks) {
        String lower = id.toLowerCase();
        for (String word : List.of("netherite", "diamond", "gold", "iron", "copper", "emerald", "redstone")) {
            if (lower.contains(word)) return Material.valueOf(word.toUpperCase() + "_BLOCK");
        }
        if (lower.contains("stone")) return Material.COBBLESTONE;
        for (String name : unlocks) {
            Material material = Material.matchMaterial(name);
            if (material != null && material.isBlock() && material.isOccluding()) return material;
        }
        return Material.BOOKSHELF;
    }

    com.ucucraft.countries.vault.CountryVault vaultOf(com.ucucraft.countries.model.Country country) {
        return vaults.get(country);
    }

    void saveVaults() {
        vaults.save();
    }

    public List<Era> all() {
        return eras;
    }

    public boolean isEmpty() {
        return eras.isEmpty();
    }

    public int size() {
        return eras.size();
    }

    public Era byIndex(int index) {
        if (eras.isEmpty()) {
            return null;
        }
        return eras.get(Math.max(0, Math.min(index, eras.size() - 1)));
    }

    public Era byId(String id) {
        for (Era era : eras) {
            if (era.getId().equalsIgnoreCase(id)) {
                return era;
            }
        }
        return null;
    }

    /** Minimum era index needed to craft/place/use the material; 0 when never gated. */
    public int requiredIndex(Material material) {
        return gated.getOrDefault(material, 0);
    }

    /**
     * Minimum era index needed for this stack. A UCUCraft custom item follows its own
     * {@code item:<id>} entry only, never the vanilla item it is built on.
     */
    public int requiredIndex(org.bukkit.inventory.ItemStack stack) {
        if (stack == null) return 0;
        String id = Unlock.customId(stack);
        return id != null ? gatedItems.getOrDefault(id, 0) : requiredIndex(stack.getType());
    }

    /**
     * Minimum era index needed to place or use the stack: its crafting era when
     * {@code settings.gate.use-and-place} lists it, else 0, so found and looted gear always works.
     */
    public int usageIndex(org.bukkit.inventory.ItemStack stack) {
        if (stack == null) return 0;
        String id = Unlock.customId(stack);
        if (id != null) return useGatedItems.contains(id) ? gatedItems.getOrDefault(id, 0) : 0;
        return usageIndex(stack.getType());
    }

    /** Minimum era index needed to place or use a block or item of this material. */
    public int usageIndex(Material material) {
        return useGated.contains(material) ? requiredIndex(material) : 0;
    }

    /** Whether {@code settings.gate.never} lists the stack: no era lets anyone make or wear it. */
    public boolean forbidden(org.bukkit.inventory.ItemStack stack) {
        if (stack == null) return false;
        String id = Unlock.customId(stack);
        return id != null ? neverItems.contains(id) : never.contains(stack.getType());
    }

    /** The era's unlocks as written, one entry per line, for the menus. */
    public List<Unlock> entries(int index) {
        return entries.getOrDefault(index, List.of());
    }

    /** Materials the era at this index unlocks, by name. */
    public List<Material> unlocks(int index) {
        List<Material> result = new ArrayList<>();
        for (Map.Entry<Material, Integer> entry : gated.entrySet()) {
            if (entry.getValue() == index) result.add(entry.getKey());
        }
        result.sort(java.util.Comparator.comparing(Material::name));
        return result;
    }

    public FileConfiguration config() {
        return config;
    }
}
