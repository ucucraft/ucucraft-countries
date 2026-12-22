package com.ucucraft.countries.alliance;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.regex.Pattern;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import com.ucucraft.countries.claim.ClaimManager;
import com.ucucraft.countries.config.PluginConfig;
import com.ucucraft.countries.manager.CountryManager;
import com.ucucraft.countries.model.Country;

/**
 * Named alliances of countries, kept in alliances.yml. Joining one allies the country with every
 * member; an alliance left with fewer than two members dissolves and its common land goes back to
 * the wild. Invitations live in memory only.
 */
public final class AllianceManager {

    public enum NameStatus { OK, TOO_SHORT, TOO_LONG, INVALID, TAKEN }

    private final Plugin plugin;
    private final PluginConfig config;
    private final CountryManager countries;
    private final ClaimManager claims;
    private final File file;
    private final Map<UUID, Alliance> byId = new LinkedHashMap<>();
    /** Invited country id to alliance id to when the invitation runs out. */
    private final Map<UUID, Map<UUID, Long>> invites = new HashMap<>();

    public AllianceManager(Plugin plugin, PluginConfig config, CountryManager countries, ClaimManager claims) {
        this.plugin = plugin;
        this.config = config;
        this.countries = countries;
        this.claims = claims;
        this.file = new File(plugin.getDataFolder(), "alliances.yml");
    }

    public void load() {
        byId.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("alliances");
        if (root == null) {
            return;
        }
        for (String key : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(key);
            try {
                UUID id = UUID.fromString(key);
                Alliance alliance = new Alliance(id, section.getString("name", key),
                        UUID.fromString(section.getString("founder", "")), section.getLong("created", 0));
                for (String member : section.getStringList("members")) {
                    UUID country = UUID.fromString(member);
                    if (countries.getById(country) != null) {
                        alliance.getMembers().add(country);
                    }
                }
                if (!alliance.getMembers().isEmpty()) {
                    if (!alliance.isMember(alliance.getFounder())) {
                        alliance.setFounder(alliance.getMembers().iterator().next());
                    }
                    byId.put(id, alliance);
                }
            } catch (IllegalArgumentException | NullPointerException e) {
                plugin.getLogger().warning("Skipping broken alliance '" + key + "' in alliances.yml");
            }
        }
    }

    public void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Alliance alliance : byId.values()) {
            String path = "alliances." + alliance.getId();
            yaml.set(path + ".name", alliance.getName());
            yaml.set(path + ".founder", alliance.getFounder().toString());
            yaml.set(path + ".created", alliance.getCreated());
            List<String> members = new ArrayList<>();
            for (UUID member : alliance.getMembers()) {
                members.add(member.toString());
            }
            yaml.set(path + ".members", members);
        }
        try {
            plugin.getDataFolder().mkdirs();
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save alliances.yml", e);
        }
    }

    public Collection<Alliance> all() {
        return byId.values();
    }

    public Alliance byId(UUID id) {
        return id == null ? null : byId.get(id);
    }

    public Alliance byName(String name) {
        String key = Alliance.key(name);
        for (Alliance alliance : byId.values()) {
            if (alliance.key().equals(key)) {
                return alliance;
            }
        }
        return null;
    }

    /** The alliance the country belongs to, or null. */
    public Alliance of(UUID country) {
        for (Alliance alliance : byId.values()) {
            if (alliance.isMember(country)) {
                return alliance;
            }
        }
        return null;
    }

    public NameStatus checkName(String name) {
        if (name.length() < config.nameMinLength()) {
            return NameStatus.TOO_SHORT;
        }
        if (name.length() > config.allianceNameMaxLength()) {
            return NameStatus.TOO_LONG;
        }
        if (!Pattern.matches(config.namePattern(), name)) {
            return NameStatus.INVALID;
        }
        return byName(name) != null ? NameStatus.TAKEN : NameStatus.OK;
    }

    public Alliance create(String name, Country founder) {
        Alliance alliance = new Alliance(UUID.randomUUID(), name.trim(), founder.getId(), System.currentTimeMillis());
        alliance.getMembers().add(founder.getId());
        byId.put(alliance.getId(), alliance);
        save();
        return alliance;
    }

    // ---- invitations ----

    public void invite(Alliance alliance, Country target) {
        invites.computeIfAbsent(target.getId(), id -> new HashMap<>())
                .put(alliance.getId(), System.currentTimeMillis() + config.allianceInviteSeconds() * 1000L);
    }

    public boolean invited(Alliance alliance, Country target) {
        Map<UUID, Long> mine = invites.get(target.getId());
        Long until = mine != null ? mine.get(alliance.getId()) : null;
        return until != null && until > System.currentTimeMillis();
    }

    /** Uses up the invitation; true when there was a live one. */
    public boolean take(Alliance alliance, Country target) {
        boolean live = invited(alliance, target);
        Map<UUID, Long> mine = invites.get(target.getId());
        if (mine != null) {
            mine.remove(alliance.getId());
        }
        return live;
    }

    /** Alliances that invited the country and are still waiting. */
    public List<Alliance> invitesFor(Country target) {
        List<Alliance> out = new ArrayList<>();
        for (Alliance alliance : byId.values()) {
            if (invited(alliance, target)) {
                out.add(alliance);
            }
        }
        return out;
    }

    // ---- membership ----

    /** A member country at war, or with a war pending, with the target; null when there is none. */
    public Country enemyInside(Alliance alliance, Country target) {
        for (UUID member : alliance.getMembers()) {
            Country other = countries.getById(member);
            if (other != null && (other.isAtWar(target.getId()) || countries.warPending(other, target))) {
                return other;
            }
        }
        return null;
    }

    /** Adds the country and allies it with every member it isn't allied with yet. */
    public void join(Alliance alliance, Country country) {
        for (UUID member : new ArrayList<>(alliance.getMembers())) {
            Country other = countries.getById(member);
            if (other != null && !other.isAllied(country.getId())) {
                countries.ally(other, country);
            }
        }
        alliance.getMembers().add(country.getId());
        invites.remove(country.getId());
        save();
    }

    /**
     * Takes the country out. Returns true when that dissolved the alliance (fewer than two members
     * were left), which also releases its land. Alliances between the countries stay signed.
     */
    public boolean leave(Alliance alliance, Country country) {
        alliance.getMembers().remove(country.getId());
        if (alliance.getMembers().size() < 2) {
            dissolve(alliance);
            return true;
        }
        if (country.getId().equals(alliance.getFounder())) {
            alliance.setFounder(alliance.getMembers().iterator().next());
        }
        save();
        return false;
    }

    public void dissolve(Alliance alliance) {
        byId.remove(alliance.getId());
        claims.releaseAlliance(alliance.getId());
        for (Map<UUID, Long> mine : invites.values()) {
            mine.remove(alliance.getId());
        }
        save();
    }

    /** A disbanded country leaves its alliance. */
    public void countryGone(Country country) {
        Alliance alliance = of(country.getId());
        if (alliance != null) {
            leave(alliance, country);
        }
        invites.remove(country.getId());
    }

    /** Common chunks the alliance may hold: chunks-per-member for each member. */
    public int landLimit(Alliance alliance) {
        return config.allianceChunksPerMember() * alliance.getMembers().size();
    }

    /** Names of the member countries, founder first. */
    public List<String> memberNames(Alliance alliance) {
        List<String> names = new ArrayList<>();
        for (UUID member : alliance.getMembers()) {
            Country country = countries.getById(member);
            if (country != null) {
                names.add(country.getName());
            }
        }
        return names;
    }
}
