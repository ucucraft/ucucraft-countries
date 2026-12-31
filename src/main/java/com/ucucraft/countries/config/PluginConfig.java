package com.ucucraft.countries.config;

import java.util.List;
import java.util.Set;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;

public final class PluginConfig {

    public static final int DEFAULT_NAME_MAX_LENGTH = 32;
    /**
     * Latin and Ukrainian letters, digits, underscore and space, plus an apostrophe (' ’ ʼ) that
     * sits between two letters, as in Подвір'я.
     */
    public static final String DEFAULT_NAME_PATTERN =
            "^(?:[A-Za-z0-9_ АБВГҐДЕЄЖЗИІЇЙКЛМНОПРСТУФХЦЧШЩЬЮЯабвгґдеєжзиіїйклмнопрстуфхцчшщьюя]*[A-Za-zАБВГҐДЕЄЖЗИІЇЙКЛМНОПРСТУФХЦЧШЩЬЮЯабвгґдеєжзиіїйклмнопрстуфхцчшщьюя]['’ʼ](?=[A-Za-zАБВГҐДЕЄЖЗИІЇЙКЛМНОПРСТУФХЦЧШЩЬЮЯабвгґдеєжзиіїйклмнопрстуфхцчшщьюя]))*[A-Za-z0-9_ АБВГҐДЕЄЖЗИІЇЙКЛМНОПРСТУФХЦЧШЩЬЮЯабвгґдеєжзиіїйклмнопрстуфхцчшщьюя]+$";

    private final Plugin plugin;

    public PluginConfig(Plugin plugin) {
        this.plugin = plugin;
    }

    private FileConfiguration cfg() {
        return plugin.getConfig();
    }

    public String language() {
        return cfg().getString("language", "en");
    }




    public long inviteDurationSeconds() {
        return cfg().getLong("invite.duration-seconds", 60);
    }

    public long inviteSweepSeconds() {
        return cfg().getLong("invite.sweep-seconds", 20);
    }

    public int nameMinLength() {
        return cfg().getInt("country.name-min-length", 3);
    }

    public int nameMaxLength() {
        return cfg().getInt("country.name-max-length", DEFAULT_NAME_MAX_LENGTH);
    }

    public String namePattern() {
        return cfg().getString("country.name-pattern", DEFAULT_NAME_PATTERN);
    }

    public int listPageSize() {
        return cfg().getInt("list.page-size", 10);
    }

    public long diplomacyDurationSeconds() {
        return cfg().getLong("diplomacy.invite-duration-seconds", 60);
    }

    public boolean announce(String event) {
        return cfg().getBoolean("announce." + event, true);
    }

    public int vaultPages() {
        return Math.max(1, cfg().getInt("vault.pages", 3));
    }

    public int vaultRows() {
        return Math.min(5, Math.max(1, cfg().getInt("vault.rows", 5)));
    }

    /** Base chunk allowance; 0 or less means unlimited. */
    public int claimBaseLimit() {
        return cfg().getInt("claim.base-limit", 16);
    }

    public int claimPerEraBonus() {
        return cfg().getInt("claim.per-member-bonus", 4);
    }

    /** How far from the player, in chunks, the land office map may claim or release land. */
    public int claimRemoteRadius() {
        return Math.max(0, cfg().getInt("claim.remote-radius", 7));
    }

    // ---- outposts ----

    public boolean outpostsEnabled() {
        return cfg().getBoolean("outposts.enabled", true);
    }

    public int outpostMinDistance() {
        return Math.max(0, cfg().getInt("outposts.min-distance", 6));
    }

    /** Era id to {outposts allowed, chunks they may share}, as listed under outposts.by-era. */
    public java.util.Map<String, int[]> outpostsByEra() {
        java.util.Map<String, int[]> out = new java.util.LinkedHashMap<>();
        org.bukkit.configuration.ConfigurationSection section = cfg().getConfigurationSection("outposts.by-era");
        if (section != null) {
            for (String era : section.getKeys(false)) {
                out.put(era, new int[] {Math.max(0, section.getInt(era + ".count")),
                        Math.max(0, section.getInt(era + ".chunks"))});
            }
        }
        return out;
    }

    // ---- alliances ----

    public String allianceDefaultAccess() {
        return cfg().getString("alliances.default-access", "build");
    }

    public int allianceNameMaxLength() {
        return Math.max(3, cfg().getInt("alliances.name-max-length", 24));
    }

    public long allianceInviteSeconds() {
        return Math.max(10, cfg().getLong("alliances.invite-seconds", 300));
    }

    public boolean allianceLandEnabled() {
        return cfg().getBoolean("alliances.land.enabled", true);
    }

    public int allianceChunksPerMember() {
        return Math.max(0, cfg().getInt("alliances.land.chunks-per-member", 6));
    }

    public int allianceMinMembers() {
        return Math.max(1, cfg().getInt("alliances.land.min-members", 2));
    }

    public boolean claimRequireAdjacent() {
        return cfg().getBoolean("claim.require-adjacent", true);
    }

    public List<String> claimDisabledWorlds() {
        return cfg().getStringList("claim.disabled-worlds");
    }

    public boolean claimProtectionEnabled() {
        return cfg().getBoolean("claim.protection.enabled", true);
    }

    public boolean claimProtectionBuild() {
        return cfg().getBoolean("claim.protection.build", true);
    }

    public boolean claimProtectionContainers() {
        return cfg().getBoolean("claim.protection.containers", true);
    }

    public boolean claimProtectionBuckets() {
        return cfg().getBoolean("claim.protection.buckets", true);
    }

    public boolean claimProtectionExplosions() {
        return cfg().getBoolean("claim.protection.explosions", true);
    }

    public boolean claimProtectionFire() {
        return cfg().getBoolean("claim.protection.fire", true);
    }

    public boolean claimProtectionMobGriefing() {
        return cfg().getBoolean("claim.protection.mob-griefing", true);
    }

    public boolean claimPvpEnabled() {
        return cfg().getBoolean("claim.protection.pvp.enabled", true);
    }

    /** war-only, always-blocked, or always-allowed. */
    public String claimPvpMode() {
        return cfg().getString("claim.protection.pvp.mode", "war-only");
    }

    public boolean claimPvpFriendlyFire() {
        return cfg().getBoolean("claim.protection.pvp.friendly-fire", false);
    }

    /** Members who bring the era's full chunks per member; the rest bring one less. */
    public int claimFullMembers() {
        return Math.max(0, cfg().getInt("claim.full-members", 10));
    }

    public int borderStoneChunks() {
        return Math.max(0, cfg().getInt("border-stone.chunks", 1));
    }

    /** Border stones a country can hold in all at that era index. */
    public int borderStoneLimit(int eraIndex) {
        return Math.max(0, Math.min(cfg().getInt("border-stone.max", 24), cfg().getInt("border-stone.per-era", 2) * (eraIndex + 1)));
    }

    /** Hand claimed land to the Titles plugin so it can show location titles. */
    public boolean titlesEnabled() {
        return cfg().getBoolean("titles.enabled", true);
    }

    /** How long a land's title stays away after it was shown, without the Titles plugin. */
    public int titleRepeatSeconds() {
        return Math.max(0, cfg().getInt("titles.repeat-seconds", 60));
    }

    /** Whether players may fight on the server's own land. */
    public boolean serverLandPvp() {
        return cfg().getBoolean("server-land.pvp", false);
    }

    /** Style section the Titles plugin renders claimed land with. */
    public String titleStyle() {
        return cfg().getString("titles.style", "country");
    }

    public int titlePriority() {
        return cfg().getInt("titles.priority", 0);
    }

    /** Show a title when leaving claimed land for unclaimed land. */
    public boolean titlesWilderness() {
        return cfg().getBoolean("titles.wilderness.enabled", true);
    }

    public String titleWildernessStyle() {
        return cfg().getString("titles.wilderness.style", "wilderness");
    }

    public int titleWildernessPriority() {
        return cfg().getInt("titles.wilderness.priority", -100);
    }

    /** Sound played on entering that country's land; empty when it has none. */
    public String titleSound(String country) {
        String own = cfg().getString("titles.sounds.by-country." + country);
        if (own == null) {
            for (String key : soundKeys()) {
                if (key.equalsIgnoreCase(country)) {
                    own = cfg().getString("titles.sounds.by-country." + key);
                    break;
                }
            }
        }
        return own != null ? own : cfg().getString("titles.sounds.default", "");
    }

    public String titleWildernessSound() {
        return cfg().getString("titles.wilderness.sound", "");
    }

    public float titleSoundVolume() {
        return (float) cfg().getDouble("titles.sounds.volume", 1.0);
    }

    public float titleSoundPitch() {
        return (float) cfg().getDouble("titles.sounds.pitch", 1.0);
    }

    private Set<String> soundKeys() {
        ConfigurationSection section = cfg().getConfigurationSection("titles.sounds.by-country");
        return section != null ? section.getKeys(false) : Set.of();
    }

    public boolean placeholdersEnabled() {
        return cfg().getBoolean("placeholders.enabled", true);
    }

    /** Placeholder identifier, i.e. the "country" in %country_name%. */
    public String placeholderIdentifier() {
        return cfg().getString("placeholders.identifier", "country");
    }

    /** How far the land map scrolls from the player, in chunks. */
    public int menuMapPanRange() {
        return Math.max(0, Math.min(1024, cfg().getInt("menu.map.pan-range", 128)));
    }

    public boolean dynmapEnabled() {
        return cfg().getBoolean("dynmap.enabled", true);
    }

    public String dynmapMarkerSetId() {
        return cfg().getString("dynmap.markerset-id", "countries.claims");
    }

    public String dynmapMarkerSetLabel() {
        return cfg().getString("dynmap.markerset-label", "Countries");
    }

    public long dynmapUpdateIntervalSeconds() {
        return cfg().getLong("dynmap.update-interval-seconds", 30);
    }

    /** Marker hover label; {country} is replaced with the country's name. */
    public String dynmapLabelFormat() {
        return cfg().getString("dynmap.label-format", "{country}");
    }

    public int dynmapLineWeight() {
        return cfg().getInt("dynmap.style.line-weight", 2);
    }

    public double dynmapLineOpacity() {
        return cfg().getDouble("dynmap.style.line-opacity", 0.8);
    }

    public double dynmapFillOpacity() {
        return cfg().getDouble("dynmap.style.fill-opacity", 0.35);
    }
}
