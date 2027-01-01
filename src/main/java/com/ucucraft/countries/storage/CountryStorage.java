package com.ucucraft.countries.storage;

import com.ucucraft.countries.era.EraRegistry;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import com.ucucraft.countries.model.Country;

public final class CountryStorage {

    private final Plugin plugin;
    private final File file;

    private final EraRegistry eras;

    public CountryStorage(Plugin plugin, EraRegistry eras) {
        this.eras = eras;
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "countries.yml");
    }

    public List<Country> loadAll() {
        List<Country> result = new ArrayList<>();
        if (!file.exists()) {
            return result;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("countries");
        if (root == null) {
            return result;
        }
        for (String key : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(key);
            if (section == null) {
                continue;
            }
            String name = section.getString("name", key);
            String leaderRaw = section.getString("leader");
            if (leaderRaw == null) {
                continue;
            }
            String idRaw = section.getString("id");
            UUID id = idRaw != null ? UUID.fromString(idRaw) : UUID.randomUUID();
            Country country = new Country(id, name, UUID.fromString(leaderRaw));
            for (String member : section.getStringList("members")) {
                country.addMember(UUID.fromString(member));
            }
            for (String trusted : section.getStringList("trusted")) {
                country.getTrusted().add(UUID.fromString(trusted));
            }
            ConfigurationSection ranks = section.getConfigurationSection("ranks");
            if (ranks != null) {
                for (String member : ranks.getKeys(false)) {
                    country.getRanks().put(UUID.fromString(member), ranks.getString(member));
                }
            }
            String flag = section.getString("flag");
            if (flag != null) {
                try {
                    country.setFlag(ItemStack.deserializeBytes(Base64.getDecoder().decode(flag)));
                } catch (RuntimeException e) {
                    plugin.getLogger().warning("Dropping the unreadable flag of " + name);
                }
            }
            for (String ally : section.getStringList("allies")) {
                country.getAllies().add(UUID.fromString(ally));
            }
            for (String war : section.getStringList("wars")) {
                country.getWars().add(UUID.fromString(war));
            }
            country.getCompletedCriteria().addAll(section.getStringList("completed-criteria"));
            ConfigurationSection sites = section.getConfigurationSection("buildings");
            if (sites != null) {
                for (String building : sites.getKeys(false)) {
                    country.getBuildingSites().put(building, new ArrayList<>(sites.getStringList(building)));
                }
            }
            ConfigurationSection reviews = section.getConfigurationSection("building-reviews");
            if (reviews != null) {
                for (String building : reviews.getKeys(false)) {
                    country.getBuildingReviews().put(building, new Country.BuildingReview(
                            reviews.getString(building + ".site", ""), reviews.getLong(building + ".at"),
                            reviews.getString(building + ".player", "")));
                }
            }
            int oldIndex = section.getInt("era", 0);
            String eraId = section.getString("era-id");
            List<String> legacy = eras.config().getStringList("settings.legacy-era-order");
            if (eraId == null && oldIndex >= 0 && oldIndex < legacy.size()) eraId = legacy.get(oldIndex);
            var era = eraId == null ? null : eras.byId(eraId);
            country.setEraIndex(era == null ? oldIndex : era.getIndex());
            country.setActiveEraMinutes(section.getInt("era-active-minutes", 0));
            country.setEraSince(section.getLong("era-since", System.currentTimeMillis()));
            country.setPathId(section.getString("path"));
            country.setPathSince(section.getLong("path-since", 0));
            country.setFounded(section.getLong("founded", 0));
            country.setGraceEnded(section.getBoolean("grace-ended", false));
            country.setShieldUntil(section.getLong("shield-until", 0));
            ConfigurationSection access = section.getConfigurationSection("ally-access");
            if (access != null) {
                for (String ally : access.getKeys(false)) {
                    try {
                        country.getAllyAccess().put(UUID.fromString(ally), access.getString(ally));
                    } catch (IllegalArgumentException ignored) {
                        // a broken id is dropped
                    }
                }
            }
            for (String node : section.getStringList("path-nodes")) {
                country.getPathNodes().add(node.toLowerCase());
            }
            country.setPathRevision(section.getInt("path-revision", 0));
            country.setFreePathChoice(section.getBoolean("path-free-choice", false));
            ConfigurationSection relics = section.getConfigurationSection("relics");
            if (relics != null) {
                for (String slot : relics.getKeys(false)) {
                    try {
                        country.getRelics().put(Integer.parseInt(slot),
                                ItemStack.deserializeBytes(Base64.getDecoder().decode(relics.getString(slot, ""))));
                    } catch (RuntimeException e) {
                        plugin.getLogger().warning("Dropping an unreadable relic of " + name + " in slot " + slot);
                    }
                }
            }
            ConfigurationSection emptied = section.getConfigurationSection("relic-emptied");
            if (emptied != null) {
                for (String slot : emptied.getKeys(false)) {
                    try {
                        country.getRelicEmptied().put(Integer.parseInt(slot), emptied.getLong(slot));
                    } catch (NumberFormatException ignored) {
                        // a hand-edited key; the slot is simply free
                    }
                }
            }
            country.setPathRespecFreeUsed(section.getInt("path-respec-free-used", -1));
            country.setPathRespecAt(section.getLong("path-respec-at", 0));
            ConfigurationSection pending = section.getConfigurationSection("pending-wars");
            if (pending != null) {
                for (String other : pending.getKeys(false)) {
                    try {
                        country.getPendingWars().put(UUID.fromString(other), pending.getLong(other));
                    } catch (IllegalArgumentException ignored) {
                        // a hand-edited id; the war simply never starts
                    }
                }
            }
            country.setBorderStones(section.getInt("border-stones", 0));
            country.setPlunder(section.getDouble("plunder", 0));
            country.setMovedAt(section.getLong("moved-at", 0));
            ConfigurationSection plundered = section.getConfigurationSection("plundered");
            if (plundered != null) {
                for (String other : plundered.getKeys(false)) {
                    try {
                        country.getPlundered().put(UUID.fromString(other), plundered.getLong(other));
                    } catch (IllegalArgumentException ignored) {
                        // a hand-edited id; that country simply counts again
                    }
                }
            }
            ConfigurationSection cooldowns = section.getConfigurationSection("ability-cooldowns");
            if (cooldowns != null) {
                for (String ability : cooldowns.getKeys(false)) {
                    country.getAbilityCooldowns().put(ability, cooldowns.getLong(ability));
                }
            }
            result.add(country);
        }
        return result;
    }

    public void saveAll(Collection<Country> countries) {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Country country : countries) {
            String path = "countries." + country.key();
            yaml.set(path + ".id", country.getId().toString());
            yaml.set(path + ".name", country.getName());
            yaml.set(path + ".leader", country.getLeader().toString());
            yaml.set(path + ".members", toStrings(country.getMembers()));
            yaml.set(path + ".trusted", toStrings(country.getTrusted()));
            for (Map.Entry<UUID, String> rank : country.getRanks().entrySet()) {
                yaml.set(path + ".ranks." + rank.getKey(), rank.getValue());
            }
            ItemStack flag = country.getFlag();
            if (flag != null) {
                yaml.set(path + ".flag", Base64.getEncoder().encodeToString(flag.serializeAsBytes()));
            }
            yaml.set(path + ".allies", toStrings(country.getAllies()));
            yaml.set(path + ".wars", toStrings(country.getWars()));
            yaml.set(path + ".completed-criteria", new ArrayList<>(country.getCompletedCriteria()));
            for (Map.Entry<String, List<String>> site : country.getBuildingSites().entrySet()) {
                yaml.set(path + ".buildings." + site.getKey(), new ArrayList<>(site.getValue()));
            }
            for (Map.Entry<String, Country.BuildingReview> review : country.getBuildingReviews().entrySet()) {
                String at = path + ".building-reviews." + review.getKey();
                yaml.set(at + ".site", review.getValue().site());
                yaml.set(at + ".at", review.getValue().at());
                yaml.set(at + ".player", review.getValue().player());
            }
            yaml.set(path + ".era", country.getEraIndex());
            var era = eras.byIndex(country.getEraIndex());
            if (era != null) yaml.set(path + ".era-id", era.getId());
            yaml.set(path + ".era-active-minutes", country.getActiveEraMinutes());
            yaml.set(path + ".era-since", country.getEraSince());
            yaml.set(path + ".path", country.getPathId());
            yaml.set(path + ".path-since", country.getPathSince());
            for (Map.Entry<UUID, String> access : country.getAllyAccess().entrySet()) {
                yaml.set(path + ".ally-access." + access.getKey(), access.getValue());
            }
            if (!country.getPathNodes().isEmpty()) {
                yaml.set(path + ".path-nodes", new java.util.ArrayList<>(country.getPathNodes()));
            }
            if (country.getPathRevision() > 0) {
                yaml.set(path + ".path-revision", country.getPathRevision());
            }
            if (country.isFreePathChoice()) {
                yaml.set(path + ".path-free-choice", true);
            }
            for (Map.Entry<Integer, ItemStack> relic : country.getRelics().entrySet()) {
                yaml.set(path + ".relics." + relic.getKey(), Base64.getEncoder().encodeToString(relic.getValue().serializeAsBytes()));
            }
            for (Map.Entry<Integer, Long> emptied : country.getRelicEmptied().entrySet()) {
                yaml.set(path + ".relic-emptied." + emptied.getKey(), emptied.getValue());
            }
            if (country.getPathRespecFreeUsed() >= 0) {
                yaml.set(path + ".path-respec-free-used", country.getPathRespecFreeUsed());
            }
            if (country.getBorderStones() > 0) {
                yaml.set(path + ".border-stones", country.getBorderStones());
            }
            if (country.getPlunder() > 0) {
                yaml.set(path + ".plunder", country.getPlunder());
            }
            if (country.getMovedAt() > 0) {
                yaml.set(path + ".moved-at", country.getMovedAt());
            }
            for (Map.Entry<UUID, Long> robbed : country.getPlundered().entrySet()) {
                yaml.set(path + ".plundered." + robbed.getKey(), robbed.getValue());
            }
            if (country.getPathRespecAt() > 0) {
                yaml.set(path + ".path-respec-at", country.getPathRespecAt());
            }
            for (Map.Entry<UUID, Long> pending : country.getPendingWars().entrySet()) {
                yaml.set(path + ".pending-wars." + pending.getKey(), pending.getValue());
            }
            yaml.set(path + ".founded", country.getFounded());
            yaml.set(path + ".grace-ended", country.isGraceEnded());
            yaml.set(path + ".shield-until", country.getShieldUntil());
            for (Map.Entry<String, Long> cooldown : country.getAbilityCooldowns().entrySet()) {
                yaml.set(path + ".ability-cooldowns." + cooldown.getKey(), cooldown.getValue());
            }
        }
        try {
            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save countries.yml", e);
        }
    }

    private List<String> toStrings(Collection<UUID> uuids) {
        List<String> list = new ArrayList<>();
        for (UUID uuid : uuids) {
            list.add(uuid.toString());
        }
        return list;
    }
}
