package com.ucucraft.countries.path;

import com.ucucraft.countries.config.ConfigText;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import com.ucucraft.countries.config.Sections;
import com.ucucraft.countries.config.StockPreset;
import com.ucucraft.countries.era.Era;
import com.ucucraft.countries.era.EraRegistry;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.path.buff.BuffFactory;
import com.ucucraft.countries.path.buff.ClaimBuff;
import com.ucucraft.countries.path.buff.EraCostBuff;
import com.ucucraft.countries.path.buff.AllianceBuff;
import com.ucucraft.countries.path.buff.NomadBuff;
import com.ucucraft.countries.path.buff.PathBuff;
import com.ucucraft.countries.path.buff.PlunderBuff;
import com.ucucraft.countries.path.buff.BattleTermsBuff;
import com.ucucraft.countries.path.buff.RaidTermsBuff;
import com.ucucraft.countries.path.buff.StandingBuff;

/**
 * paths.yml, plus the country-wide buffs that other systems ask for directly.
 * Holds no runtime state, so it can be handed to services built before the path manager.
 */
public final class PathRegistry {

    /** SHA-256 of earlier stock paths.yml files with skill trees. */
    private static final Set<String> STOCK = Set.of(
            "346d665a25c66c2620710ec142dad236b24b344669e9a0c48771ce999b37d630",
            "44d8ad220225efe7ab223e15c907644eb09feec1340e2b30f5d5b81b81985803",
            "09aa525b899d6bd7e8b5a37506bc33e3e1ac7eb560263beda6e86cf67d997421");

    private final Plugin plugin;
    private final List<Path> paths = new ArrayList<>();
    private final List<PathTier> milestones = new ArrayList<>();
    private FileConfiguration config = new YamlConfiguration();
    /** Indexes of the eras that give a path point. */
    private final List<Integer> pointEras = new ArrayList<>();
    private EraRegistry eras;

    public PathRegistry(Plugin plugin) {
        this.plugin = plugin;
    }

    /** Reads paths.yml; tiers are keyed by era id, so eras have to be loaded first. */
    public void load(EraRegistry eras) {
        this.eras = eras;
        paths.clear();
        milestones.clear();

        File file = new File(plugin.getDataFolder(), "paths.yml");
        if (!file.exists()) {
            plugin.saveResource("paths.yml", false);
        }
        StockPreset.upgrade(plugin, file, STOCK);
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
            Set<String> seen = new java.util.HashSet<>();
            List<PathTier> roots = nodes(section.getConfigurationSection("root"), eras, factory, id, key + ".root.", seen);
            if (roots.size() > 1) {
                plugin.getLogger().warning("Path '" + id + "' has more than one root node; only the first is used");
            }
            paths.add(new Path(id.toLowerCase(), ConfigText.display(key + ".display", section.getString("display", id)),
                    ConfigText.lines(key + ".description", section.getStringList("description")),
                    tiers(section.getConfigurationSection("tiers"), eras, factory, id, key + ".tiers."),
                    roots.isEmpty() ? null : roots.getFirst(), branches(section, eras, factory, id, seen)));
        }
        loadMilestones(eras);
    }

    /** The eras nodes sit at, in era order: the columns of the tree. Warns about broken requires and excludes. */
    private void loadMilestones(EraRegistry eras) {
        for (Path path : paths) {
            for (PathTier node : path.nodes()) {
                if (milestone(node.getEraId()) == null) {
                    Era era = eras.byId(node.getEraId());
                    milestones.add(new PathTier(era.getId(), era.getIndex(), era.getDisplay(), List.of(), List.of()));
                }
                List<String> named = new ArrayList<>(node.getRequires());
                named.addAll(node.getExcludes());
                for (String other : named) {
                    if (path.node(other) == null) {
                        plugin.getLogger().warning("Path '" + path.getId() + "' node '" + node.getId()
                                + "' names '" + other + "', which is not a node of that path");
                    }
                }
            }
        }
        milestones.sort(Comparator.comparingInt(PathTier::getEraIndex));
        pointEras.clear();
        if (config.isList("settings.points-at")) {
            for (String id : config.getStringList("settings.points-at")) {
                Era era = eras.byId(id);
                if (era == null) {
                    plugin.getLogger().warning("paths.yml: settings.points-at names an unknown era: " + id);
                } else if (!pointEras.contains(era.getIndex())) {
                    pointEras.add(era.getIndex());
                }
            }
            return;
        }
        Era from = eras.byId(config.getString("settings.points-from", "copper-age"));
        if (from == null) {
            plugin.getLogger().warning("paths.yml: settings.points-from names an unknown era; points start at the first tree row");
        }
        int first = from != null ? from.getIndex() : milestones.isEmpty() ? 0 : milestones.getFirst().getEraIndex();
        for (int i = first; i < eras.size(); i++) {
            pointEras.add(i);
        }
    }

    private List<PathBranch> branches(ConfigurationSection section, EraRegistry eras,
                                      BuffFactory factory, String pathId, Set<String> seen) {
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
            List<PathTier> nodes = nodes(branch.getConfigurationSection("nodes"), eras, factory, pathId, key + ".nodes.", seen);
            branches.add(new PathBranch(id.toLowerCase(),
                    ConfigText.display(key + ".display", branch.getString("display", id)),
                    ConfigText.lines(key + ".description", branch.getStringList("description")), nodes));
        }
        return branches;
    }

    private List<PathTier> nodes(ConfigurationSection nodeRoot, EraRegistry eras, BuffFactory factory, String pathId,
                                 String keyPrefix, Set<String> seen) {
        List<PathTier> nodes = new ArrayList<>();
        for (String nodeId : nodeRoot != null ? nodeRoot.getKeys(false) : java.util.Set.<String>of()) {
            ConfigurationSection node = nodeRoot.getConfigurationSection(nodeId);
            if (node == null) {
                continue;
            }
            String lower = nodeId.toLowerCase();
            Era era = eras.byId(node.getString("era", ""));
            if (era == null) {
                plugin.getLogger().warning("Path '" + pathId + "' node '" + nodeId + "' has no known era; skipped");
                continue;
            }
            if (!seen.add(lower)) {
                plugin.getLogger().warning("Path '" + pathId + "' has two nodes called '" + nodeId + "'; the second is skipped");
                continue;
            }
            List<String> requires = lower(node.getStringList("requires"));
            String nodeKey = keyPrefix + lower;
            nodes.add(new PathTier(lower, era.getId(), requires, lower(node.getStringList("excludes")), era.getIndex(),
                    ConfigText.display(nodeKey + ".display", node.getString("display", nodeId)),
                    ConfigText.lines(nodeKey + ".description", node.getStringList("description")),
                    buffs(node, factory), icon(node, pathId + "/" + nodeId)));
        }
        return nodes;
    }

    private static List<String> lower(List<String> ids) {
        return ids.stream().map(String::toLowerCase).toList();
    }

    /** The node's icon, or one for its first effect when none is set. */
    private Material icon(ConfigurationSection node, String where) {
        String name = node.getString("icon");
        if (name != null) {
            Material icon = Material.matchMaterial(name);
            if (icon != null && icon.isItem() && !icon.isAir()) {
                return icon;
            }
            plugin.getLogger().warning("Path node " + where + " has an unknown icon '" + name + "'");
        }
        List<Map<?, ?>> effects = node.getMapList("effects");
        return defaultIcon(effects.isEmpty() ? "" : String.valueOf(effects.getFirst().get("type")));
    }

    static Material defaultIcon(String effect) {
        return switch (effect) {
            case "attribute" -> Material.IRON_CHESTPLATE;
            case "potion" -> Material.POTION;
            case "damage" -> Material.IRON_SWORD;
            case "perk" -> Material.NETHER_STAR;
            case "drops" -> Material.IRON_PICKAXE;
            case "on-kill" -> Material.REDSTONE;
            case "claim-limit" -> Material.MAP;
            case "era-cost" -> Material.GOLD_INGOT;
            case "intrusion-stealth" -> Material.TRIPWIRE_HOOK;
            case "standing" -> Material.NAME_TAG;
            case "raid-terms" -> Material.SHIELD;
            case "battle-terms" -> Material.CLOCK;
            case "nomad" -> Material.SADDLE;
            case "plunder" -> Material.CHEST;
            case "alliance" -> Material.WHITE_BANNER;
            case "ability" -> Material.GOAT_HORN;
            default -> Material.PAPER;
        };
    }

    private static List<PathBuff> buffs(ConfigurationSection section, BuffFactory factory) {
        List<PathBuff> buffs = new ArrayList<>();
        for (Map<?, ?> raw : section.getMapList("effects")) {
            PathBuff buff = factory.create(Sections.of(raw));
            if (buff != null) {
                buffs.add(buff);
            }
        }
        return buffs;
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
            List<PathBuff> buffs = buffs(tier, factory);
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

    /** The tree's rows: every era some branch node sits at, in order; their display is the era's name. */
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

    /** Path points the country has earned: one for every era from settings.points-from on. */
    public int points(Country country) {
        return pointsAt(country.getEraIndex());
    }

    /** Points earned once the country reaches that era index. */
    public int pointsAt(int eraIndex) {
        return (int) pointEras.stream().filter(era -> era <= eraIndex).count();
    }

    /** Stored node ids that are nodes of the country's path (a node removed from paths.yml is ignored). */
    public List<PathTier> taken(Country country) {
        List<PathTier> nodes = new ArrayList<>();
        Path path = of(country);
        if (path == null) {
            return nodes;
        }
        for (String id : country.getPathNodes()) {
            PathTier node = path.node(id);
            if (node != null) {
                nodes.add(node);
            }
        }
        return nodes;
    }

    /** Points the country has not spent yet; 0 when its path has no branches. */
    public int pointsLeft(Country country) {
        Path path = of(country);
        if (path == null || path.nodes().isEmpty()) {
            return 0;
        }
        return Math.max(0, points(country) - taken(country).size());
    }

    /** Taken nodes whose era the country has reached (a node above it, after an admin setera, waits). */
    public List<PathTier> picked(Country country) {
        List<PathTier> nodes = new ArrayList<>();
        for (PathTier node : taken(country)) {
            if (node.getEraIndex() <= country.getEraIndex()) {
                nodes.add(node);
            }
        }
        return nodes;
    }

    /** True when the country already holds a node that can't go together with this one. */
    public boolean excluded(Country country, PathTier node) {
        for (String other : node.getExcludes()) {
            if (country.getPathNodes().contains(other)) {
                return true;
            }
        }
        return false;
    }

    /** True when the node's era is reached, it isn't taken or ruled out, and it is a root or one of its parents is taken. */
    public boolean reachable(Country country, PathTier node) {
        if (node.getEraIndex() > country.getEraIndex() || country.getPathNodes().contains(node.getId())) {
            return false;
        }
        if (excluded(country, node)) {
            return false;
        }
        if (node.getRequires().isEmpty()) {
            return true;
        }
        for (String parent : node.getRequires()) {
            if (country.getPathNodes().contains(parent)) {
                return true;
            }
        }
        return false;
    }

    /** Nodes the country could take now if it has a point to spend. */
    public List<PathTier> reachable(Country country) {
        List<PathTier> nodes = new ArrayList<>();
        Path path = of(country);
        if (path == null) {
            return nodes;
        }
        for (PathTier node : path.nodes()) {
            if (reachable(country, node)) {
                nodes.add(node);
            }
        }
        return nodes;
    }

    /** Points the country can spend now: unspent points, when some node is reachable. */
    public int openPicks(Country country) {
        int left = pointsLeft(country);
        return left > 0 && !reachable(country).isEmpty() ? left : 0;
    }

    /** How many nodes the country took in that branch. */
    public int picksIn(Country country, String branchId) {
        Path path = of(country);
        PathBranch branch = path != null ? path.branch(branchId) : null;
        if (branch == null) {
            return 0;
        }
        int count = 0;
        for (String id : country.getPathNodes()) {
            if (branch.node(id) != null) {
                count++;
            }
        }
        return count;
    }

    /** The branch with at least settings.title-picks nodes taken, or null. */
    public PathBranch title(Country country) {
        Path path = of(country);
        if (path == null) {
            return null;
        }
        PathBranch best = null;
        for (PathBranch branch : path.getBranches()) {
            int picks = picksIn(country, branch.id());
            if (picks >= titlePicks() && (best == null || picks > picksIn(country, best.id()))) {
                best = branch;
            }
        }
        return best;
    }

    /** Era index of the latest tree row the country has reached; -1 for none. */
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

    /** Scales how far ahead the country arranges a battle as the attacker. */
    public double battleNoticeMultiplier(Country country) {
        double multiplier = 1.0;
        for (BattleTermsBuff terms : countryBuffs(country, BattleTermsBuff.class)) {
            multiplier *= terms.noticeMultiplier();
        }
        return multiplier;
    }

    /** Scales the break after a battle before the country may attack the same defenders. */
    public double battleCooldownMultiplier(Country country) {
        double multiplier = 1.0;
        for (BattleTermsBuff terms : countryBuffs(country, BattleTermsBuff.class)) {
            multiplier *= terms.cooldownMultiplier();
        }
        return multiplier;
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

    /** Raised when the trees change so much that every country gets its points back and may choose its path again. */
    public int revision() {
        return config.getInt("settings.revision", 0);
    }

    public int titlePicks() {
        return Math.max(1, config.getInt("settings.title-picks", 3));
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

    /** The country's nomad terms, or null for a settled one. */
    public NomadBuff nomad(Country country) {
        List<NomadBuff> buffs = enabled() ? buffs(country, NomadBuff.class) : List.of();
        return buffs.isEmpty() ? null : buffs.getFirst();
    }

    /** Whether the country may enter the era at this index without its buildings. */
    public boolean skipsBuildings(Country country, int eraIndex) {
        NomadBuff nomad = nomad(country);
        Era from = nomad != null && eras != null ? eras.byId(nomad.buildingsFrom()) : null;
        return from != null && eraIndex < from.getIndex();
    }

    /** The country's plunder terms, or null. */
    public PlunderBuff plunder(Country country) {
        List<PlunderBuff> buffs = enabled() ? buffs(country, PlunderBuff.class) : List.of();
        return buffs.isEmpty() ? null : buffs.getFirst();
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
        PlunderBuff plunder = plunder(country);
        if (plunder != null) {
            multiplier *= 1 - Math.min(plunder.max(), country.getPlunder());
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
