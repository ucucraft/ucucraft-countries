package com.ucucraft.countries.path;

import com.ucucraft.countries.config.ConfigText;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import com.ucucraft.countries.config.Sections;
import com.ucucraft.countries.era.Era;
import com.ucucraft.countries.era.EraRegistry;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.path.buff.BuffFactory;
import com.ucucraft.countries.path.buff.ClaimBuff;
import com.ucucraft.countries.path.buff.EraCostBuff;
import com.ucucraft.countries.path.buff.AllianceBuff;
import com.ucucraft.countries.path.buff.PathBuff;
import com.ucucraft.countries.path.buff.RaidTermsBuff;
import com.ucucraft.countries.path.buff.StandingBuff;

/**
 * paths.yml, plus the country-wide buffs that other systems ask for directly.
 * Holds no runtime state, so it can be handed to services built before the path manager.
 */
public final class PathRegistry {

    private final Plugin plugin;
    private final List<Path> paths = new ArrayList<>();
    private final List<PathTier> milestones = new ArrayList<>();
    private FileConfiguration config = new YamlConfiguration();

    public PathRegistry(Plugin plugin) {
        this.plugin = plugin;
    }

    /** Reads paths.yml; tiers are keyed by era id, so eras have to be loaded first. */
    public void load(EraRegistry eras) {
        paths.clear();
        milestones.clear();

        File file = new File(plugin.getDataFolder(), "paths.yml");
        if (!file.exists()) {
            plugin.saveResource("paths.yml", false);
        }
        config = YamlConfiguration.loadConfiguration(file);

        BuffFactory factory = new BuffFactory(plugin.getLogger());
        ConfigurationSection root = config.getConfigurationSection("paths");
        if (root == null) {
            return;
        }
        for (String id : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(id);
            if (section == null) {
                continue;
            }
            String key = "path." + id.toLowerCase();
            paths.add(new Path(id.toLowerCase(), ConfigText.display(key + ".display", section.getString("display", id)),
                    ConfigText.lines(key + ".description", section.getStringList("description")),
                    tiers(section.getConfigurationSection("tiers"), eras, factory, id, key + ".tiers."),
                    branches(section, eras, factory, id)));
        }
        loadMilestones(eras);
    }

    /** settings.milestones, or every era some branch has a node for. */
    private void loadMilestones(EraRegistry eras) {
        List<String> ids = new ArrayList<>(config.getStringList("settings.milestones"));
        if (ids.isEmpty()) {
            for (Path path : paths) {
                for (PathBranch branch : path.getBranches()) {
                    for (PathTier node : branch.nodes()) {
                        if (!ids.contains(node.getEraId())) {
                            ids.add(node.getEraId());
                        }
                    }
                }
            }
        }
        for (String id : ids) {
            Era era = eras.byId(id);
            if (era == null) {
                plugin.getLogger().warning("paths.yml: settings.milestones names unknown era '" + id + "'");
                continue;
            }
            milestones.add(new PathTier(era.getId(), era.getIndex(), era.getDisplay(), List.of(), List.of()));
        }
        milestones.sort(Comparator.comparingInt(PathTier::getEraIndex));
        for (Path path : paths) {
            for (PathBranch branch : path.getBranches()) {
                for (PathTier node : branch.nodes()) {
                    if (milestone(node.getEraId()) == null) {
                        plugin.getLogger().warning("Path '" + path.getId() + "' branch '" + branch.id()
                                + "' has a node at '" + node.getEraId() + "', which is not a milestone; it can't be picked");
                    }
                }
            }
        }
    }

    private List<PathBranch> branches(ConfigurationSection section, EraRegistry eras,
                                      BuffFactory factory, String pathId) {
        List<PathBranch> branches = new ArrayList<>();
        ConfigurationSection root = section.getConfigurationSection("branches");
        if (root == null) {
            return branches;
        }
        for (String id : root.getKeys(false)) {
            ConfigurationSection branch = root.getConfigurationSection(id);
            if (branch == null) {
                continue;
            }
            String key = "path." + pathId.toLowerCase() + ".branches." + id.toLowerCase();
            branches.add(new PathBranch(id.toLowerCase(),
                    ConfigText.display(key + ".display", branch.getString("display", id)),
                    ConfigText.lines(key + ".description", branch.getStringList("description")),
                    tiers(branch.getConfigurationSection("nodes"), eras, factory, pathId + "/" + id, key + ".nodes.")));
        }
        return branches;
    }

    private List<PathTier> tiers(ConfigurationSection root, EraRegistry eras,
                                 BuffFactory factory, String pathId, String keyPrefix) {
        List<PathTier> tiers = new ArrayList<>();
        if (root == null) {
            return tiers;
        }
        for (String eraId : root.getKeys(false)) {
            ConfigurationSection tier = root.getConfigurationSection(eraId);
            if (tier == null) {
                continue;
            }
            Era era = eras.byId(eraId);
            if (era == null) {
                plugin.getLogger().warning("Path '" + pathId + "' has a tier for unknown era '" + eraId + "'");
                continue;
            }
            List<PathBuff> buffs = new ArrayList<>();
            for (Map<?, ?> raw : tier.getMapList("effects")) {
                PathBuff buff = factory.create(Sections.of(raw));
                if (buff != null) {
                    buffs.add(buff);
                }
            }
            String key = keyPrefix + eraId;
            tiers.add(new PathTier(eraId, era.getIndex(), ConfigText.display(key + ".display", tier.getString("display", eraId)),
                    ConfigText.lines(key + ".description", tier.getStringList("description")), buffs));
        }
        tiers.sort(Comparator.comparingInt(PathTier::getEraIndex));
        return tiers;
    }

    public List<Path> all() {
        return paths;
    }

    public boolean isEmpty() {
        return paths.isEmpty();
    }

    public Path byId(String id) {
        if (id == null) {
            return null;
        }
        for (Path path : paths) {
            if (path.getId().equalsIgnoreCase(id)) {
                return path;
            }
        }
        return null;
    }

    public Path of(Country country) {
        return byId(country.getPathId());
    }

    /** Tiers the country has already reached. */
    public List<PathTier> unlocked(Country country) {
        List<PathTier> tiers = new ArrayList<>();
        Path path = of(country);
        if (path == null) {
            return tiers;
        }
        for (PathTier tier : path.getTiers()) {
            if (tier.getEraIndex() <= country.getEraIndex()) {
                tiers.add(tier);
            }
        }
        return tiers;
    }

    /** First tier the country has not reached yet, or null when the path is complete. */
    public PathTier next(Country country) {
        Path path = of(country);
        if (path == null) {
            return null;
        }
        for (PathTier tier : path.getTiers()) {
            if (tier.getEraIndex() > country.getEraIndex()) {
                return tier;
            }
        }
        return null;
    }

    /** Tiers unlocked by the era the country just entered. */
    public List<PathTier> tiersAt(Country country, int eraIndex) {
        List<PathTier> tiers = new ArrayList<>();
        Path path = of(country);
        if (path == null) {
            return tiers;
        }
        for (PathTier tier : path.getTiers()) {
            if (tier.getEraIndex() == eraIndex) {
                tiers.add(tier);
            }
        }
        return tiers;
    }

    private java.util.function.Function<Country, List<PathBuff>> extra = country -> List.of();

    /** Effects from outside the path, such as the shrine's relics, counted like path effects. */
    public void setExtra(java.util.function.Function<Country, List<PathBuff>> extra) {
        this.extra = extra;
    }

    /** Trunk tiers the country has reached, the branch nodes it picked, and the extra effects (relics). */
    public List<PathBuff> buffs(Country country) {
        List<PathBuff> buffs = new ArrayList<>(extra.apply(country));
        for (PathTier tier : unlocked(country)) {
            buffs.addAll(tier.getBuffs());
        }
        for (PathTier node : picked(country)) {
            buffs.addAll(node.getBuffs());
        }
        return buffs;
    }

    // ---- branches ----

    /** Milestone eras in order; their display is the era's name. */
    public List<PathTier> milestones() {
        return milestones;
    }

    public PathTier milestone(String eraId) {
        for (PathTier milestone : milestones) {
            if (milestone.getEraId().equalsIgnoreCase(eraId)) {
                return milestone;
            }
        }
        return null;
    }

    /** The last milestone; its node in a branch is that branch's capstone. */
    public PathTier capstoneMilestone() {
        return milestones.isEmpty() ? null : milestones.getLast();
    }

    /** Picked nodes whose era the country has reached (a stored pick past the era is ignored). */
    public List<PathTier> picked(Country country) {
        List<PathTier> nodes = new ArrayList<>();
        Path path = of(country);
        if (path == null) {
            return nodes;
        }
        for (Map.Entry<String, String> pick : country.getPathPicks().entrySet()) {
            PathBranch branch = path.branch(pick.getValue());
            PathTier node = branch != null ? branch.node(pick.getKey()) : null;
            if (node != null && node.getEraIndex() <= country.getEraIndex()) {
                nodes.add(node);
            }
        }
        return nodes;
    }

    /** Milestones the country has reached and not picked at yet, where its path has branches. */
    public List<PathTier> openPicks(Country country) {
        List<PathTier> open = new ArrayList<>();
        Path path = of(country);
        if (path == null || path.getBranches().isEmpty()) {
            return open;
        }
        for (PathTier milestone : milestones) {
            if (milestone.getEraIndex() <= country.getEraIndex()
                    && !country.getPathPicks().containsKey(milestone.getEraId())) {
                open.add(milestone);
            }
        }
        return open;
    }

    /** How many of the country's picks went to that branch. */
    public int picksIn(Country country, String branchId) {
        int count = 0;
        for (String picked : country.getPathPicks().values()) {
            if (picked.equalsIgnoreCase(branchId)) {
                count++;
            }
        }
        return count;
    }

    /** The branch with at least settings.title-picks picks, or null. */
    public PathBranch title(Country country) {
        Path path = of(country);
        if (path == null) {
            return null;
        }
        for (PathBranch branch : path.getBranches()) {
            if (picksIn(country, branch.id()) >= titlePicks()) {
                return branch;
            }
        }
        return null;
    }

    /** Index of the latest milestone the country has reached; -1 for none. */
    public int latestMilestone(Country country) {
        int latest = -1;
        for (PathTier milestone : milestones) {
            if (milestone.getEraIndex() <= country.getEraIndex()) {
                latest = milestone.getEraIndex();
            }
        }
        return latest;
    }

    // ---- diplomacy buffs ----

    private <T extends PathBuff> List<T> countryBuffs(Country country, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (country == null || !enabled()) {
            return result;
        }
        for (T buff : buffs(country, type)) {
            if (buff.scope().testCountry(country)) {
                result.add(buff);
            }
        }
        return result;
    }

    public List<StandingBuff> standing(Country country) {
        return countryBuffs(country, StandingBuff.class);
    }

    public List<RaidTermsBuff> raidTerms(Country country) {
        return countryBuffs(country, RaidTermsBuff.class);
    }

    public List<AllianceBuff> alliances(Country country) {
        return countryBuffs(country, AllianceBuff.class);
    }

    private java.util.function.Predicate<PathBuff> added = buff -> false;

    /** Marks effects that add to the path's instead of competing with it (relics). */
    public void setAdded(java.util.function.Predicate<PathBuff> added) {
        this.added = added;
    }

    /** Hours of notice a war declared on the country waits: the largest path buff, plus any relic's. */
    public double warNoticeHours(Country country) {
        double hours = 0;
        double extraHours = 0;
        for (RaidTermsBuff terms : raidTerms(country)) {
            if (added.test(terms)) {
                extraHours += terms.warNoticeHours();
            } else {
                hours = Math.max(hours, terms.warNoticeHours());
            }
        }
        return hours + extraHours;
    }

    public double shieldMultiplier(Country country) {
        double multiplier = 1.0;
        for (RaidTermsBuff terms : raidTerms(country)) {
            multiplier *= terms.shieldMultiplier();
        }
        return multiplier;
    }

    public boolean enemiesOnly(Country country) {
        for (RaidTermsBuff terms : raidTerms(country)) {
            if (terms.enemiesOnly()) {
                return true;
            }
        }
        return false;
    }

    public double raiderLossMultiplier(Country country) {
        double multiplier = 1.0;
        for (RaidTermsBuff terms : raidTerms(country)) {
            multiplier *= terms.raiderLossMultiplier();
        }
        return multiplier;
    }

    /** Longest offer time the country's buffs set; 0 keeps the configured one. */
    public int offerSeconds(Country country) {
        int seconds = 0;
        for (RaidTermsBuff terms : raidTerms(country)) {
            seconds = Math.max(seconds, terms.offerSeconds());
        }
        return seconds;
    }

    public boolean sharesBuffs(Country country) {
        for (AllianceBuff alliance : alliances(country)) {
            if (alliance.shareBuffs()) {
                return true;
            }
        }
        return false;
    }

    /** The standing terms of a citizen's country, folded into one. */
    public Standing standingOf(Country country) {
        double daily = 0;
        double loss = 1;
        double treaty = 1;
        double floor = 0;
        int tier = 0;
        boolean named = false;
        for (StandingBuff buff : standing(country)) {
            daily += buff.dailyBonus();
            loss *= buff.lossMultiplier();
            treaty *= buff.treatyMultiplier();
            floor = Math.max(floor, buff.floor());
            tier += buff.tierBonus();
            named |= buff.namedAlerts();
        }
        return new Standing(daily, loss, treaty, floor, tier, named);
    }

    /** Rating terms a country's path gives its citizens. */
    public record Standing(double dailyBonus, double lossMultiplier, double treatyMultiplier, double floor,
                           int tierBonus, boolean namedAlerts) {
        public static final Standing NONE = new Standing(0, 1, 1, 0, 0, false);
    }

    public int capstoneRequires() {
        return Math.max(0, config.getInt("settings.capstone-requires", 2));
    }

    public int titlePicks() {
        return Math.max(1, config.getInt("settings.title-picks", 4));
    }

    /** "MATERIAL:amount" entries a paid respec takes from whoever runs it. */
    public List<String> respecCost() {
        return config.isList("settings.respec.cost") ? config.getStringList("settings.respec.cost") : List.of("DIAMOND:8");
    }

    public long respecCooldownMillis() {
        return Math.round(Math.max(0, config.getDouble("settings.respec.cooldown-hours", 24)) * 3_600_000L);
    }

    public <T extends PathBuff> List<T> buffs(Country country, Class<T> type) {
        List<T> result = new ArrayList<>();
        for (PathBuff buff : buffs(country)) {
            if (type.isInstance(buff)) {
                result.add(type.cast(buff));
            }
        }
        return result;
    }

    /** Extra chunks the path grants; claim limits are country-wide, not per player. */
    public int claimBonus(Country country) {
        if (!enabled()) {
            return 0;
        }
        int bonus = 0;
        for (ClaimBuff buff : buffs(country, ClaimBuff.class)) {
            bonus += buff.bonus(country);
        }
        for (AllianceBuff alliance : alliances(country)) {
            bonus += alliance.chunksPerAlly() * alliance.counted(country);
        }
        return bonus;
    }

    /** Factor applied to era resource requirements; 1.0 when the path grants no discount. */
    public double eraCostMultiplier(Country country) {
        if (!enabled()) {
            return 1.0;
        }
        double multiplier = 1.0;
        for (EraCostBuff buff : buffs(country, EraCostBuff.class)) {
            multiplier *= buff.multiplier();
        }
        for (AllianceBuff alliance : alliances(country)) {
            multiplier *= Math.max(0, 1 - alliance.eraCostPerAlly() * alliance.counted(country));
        }
        return multiplier;
    }

    public boolean enabled() {
        return config.getBoolean("settings.enabled", true);
    }

    public boolean leaderOnly() {
        return config.getBoolean("settings.leader-only", true);
    }

    public boolean allowChange() {
        return config.getBoolean("settings.allow-change", false);
    }

    public boolean announceChoice() {
        return config.getBoolean("settings.announce-choice", true);
    }

    public boolean announceUnlock() {
        return config.getBoolean("settings.announce-unlock", true);
    }

    public long effectIntervalTicks() {
        return Math.max(1L, config.getLong("settings.effect-interval-ticks", 40));
    }

    public boolean potionAmbient() {
        return config.getBoolean("settings.potion.ambient", true);
    }

    public boolean potionParticles() {
        return config.getBoolean("settings.potion.particles", false);
    }

    public boolean potionIcon() {
        return config.getBoolean("settings.potion.icon", true);
    }

    public int undergroundY() {
        return config.getInt("settings.underground-y", 40);
    }
}
