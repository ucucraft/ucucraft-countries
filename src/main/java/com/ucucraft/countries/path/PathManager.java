package com.ucucraft.countries.path;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;

import com.ucucraft.countries.claim.ClaimManager;
import com.ucucraft.countries.config.Messages;
import com.ucucraft.countries.manager.CountryManager;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.path.buff.AbilityBuff;
import com.ucucraft.countries.path.buff.BuffContext;
import com.ucucraft.countries.path.buff.PathBuff;
import com.ucucraft.countries.path.buff.PlunderBuff;

public final class PathManager {

    public enum ChoiceResult { OK, DISABLED, UNKNOWN, SAME, LOCKED, AT_WAR }

    public enum AbilityResult { OK, UNKNOWN, ON_COOLDOWN, UNAVAILABLE, NEEDS_PLAYER, NOT_CITIZEN }

    public enum PickResult { OK, DISABLED, NO_PATH, NO_BRANCHES, UNKNOWN_NODE, ALREADY_PICKED, NOT_REACHED,
        NEEDS_PARENT, EXCLUDED, NO_POINTS }

    public enum LeaveResult { OK, NO_PATH, AT_WAR }

    public enum RespecResult { FREE, PAID, NOTHING, AT_WAR, COOLDOWN, COST }

    private com.ucucraft.countries.rating.RatingManager ratings;

    private final PathRegistry registry;
    private final CountryManager countries;
    private final ClaimManager claims;
    private final Messages lang;

    public PathManager(PathRegistry registry, CountryManager countries, ClaimManager claims, Messages lang) {
        this.registry = registry;
        this.countries = countries;
        this.claims = claims;
        this.lang = lang;
    }

    private java.util.function.Predicate<Country> raidUnderWay = country -> false;

    /** A land-closing ability can't end a raid that is under way. */
    public void setRaidCheck(java.util.function.Predicate<Country> raidUnderWay) {
        this.raidUnderWay = raidUnderWay;
    }

    /** Set once at startup, after the rating manager exists. */
    public void setRatings(com.ucucraft.countries.rating.RatingManager ratings) {
        this.ratings = ratings;
    }

    public PathRegistry registry() {
        return registry;
    }

    public boolean enabled() {
        return registry.enabled() && !registry.isEmpty();
    }

    public Path pathOf(Country country) {
        return registry.of(country);
    }

    public ChoiceResult choose(Country country, String pathId) {
        if (!enabled()) {
            return ChoiceResult.DISABLED;
        }
        Path path = registry.byId(pathId);
        if (path == null) {
            return ChoiceResult.UNKNOWN;
        }
        if (path == pathOf(country)) {
            return ChoiceResult.SAME;
        }
        if (country.hasPath() && !registry.allowChange()) {
            if (!country.isFreePathChoice()) {
                return ChoiceResult.LOCKED;
            }
            if (canLeave(country) == LeaveResult.AT_WAR) {
                return ChoiceResult.AT_WAR;
            }
        }
        set(country, path.getId());
        return ChoiceResult.OK;
    }

    /** Sets the path without any rule check; used by the admin command. */
    public void set(Country country, String pathId) {
        country.setPathId(pathId);
        country.setPathSince(System.currentTimeMillis());
        country.getAbilityCooldowns().clear();
        country.getPathNodes().clear();
        country.setPathRespecFreeUsed(-1);
        country.setPathRespecAt(0);
        country.setPathRevision(registry.revision());
        country.setFreePathChoice(false);
        country.setPlunder(0);
        countries.save();
    }

    /** {@code raider} robbed {@code victim}: takes a share off its next era, once per victim in a while. */
    public boolean plunderRaid(Country raider, Country victim) {
        PlunderBuff terms = registry.plunder(raider);
        long now = System.currentTimeMillis();
        if (terms == null || raider == victim || raider.getPlundered().getOrDefault(victim.getId(), 0L) > now
                || !gainPlunder(raider, terms, terms.perRaid(), victim)) {
            return false;
        }
        raider.getPlundered().values().removeIf(until -> until <= now);
        raider.getPlundered().put(victim.getId(), now + Math.round(terms.targetCooldownHours() * 3_600_000L));
        countries.save();
        return true;
    }

    /** {@code winner} beat {@code loser} in a battle. */
    public boolean plunderBattle(Country winner, Country loser) {
        PlunderBuff terms = registry.plunder(winner);
        return terms != null && gainPlunder(winner, terms, terms.perBattle(), loser);
    }

    private boolean gainPlunder(Country country, PlunderBuff terms, double gain, Country from) {
        double after = terms.after(country.getPlunder(), gain);
        if (after <= country.getPlunder()) {
            return false;
        }
        double gained = after - country.getPlunder();
        country.setPlunder(after);
        countries.save();
        for (Player member : online(country)) {
            lang.send(member, "path-plunder-gained", "country", from.getName(), "gain", percent(gained),
                    "total", percent(after), "max", percent(terms.max()));
        }
        return true;
    }

    /** 0.03 as "3", 0.025 as "2.5". */
    public static String percent(double share) {
        return java.math.BigDecimal.valueOf(Math.round(share * 1000) / 10.0).stripTrailingZeros().toPlainString();
    }

    /**
     * Countries whose picks were made on an older revision of the trees get every point back and one
     * free change of path. Returns how many did.
     */
    public int applyRevision() {
        int moved = 0;
        for (Country country : countries.all()) {
            if (!country.hasPath() || country.getPathRevision() >= registry.revision()) {
                continue;
            }
            long since = country.getPathSince();
            set(country, country.getPathId());
            country.setPathSince(since);
            country.setFreePathChoice(true);
            moved++;
        }
        if (moved > 0) {
            countries.save();
        }
        return moved;
    }

    /** Whether the country may give its path up now; a war or a raid under way holds it. */
    public LeaveResult canLeave(Country country) {
        if (!country.hasPath()) {
            return LeaveResult.NO_PATH;
        }
        if (!country.getWars().isEmpty() || !country.getPendingWars().isEmpty() || raidUnderWay.test(country)) {
            return LeaveResult.AT_WAR;
        }
        return LeaveResult.OK;
    }

    /** Clears the path and every pick; the leader chooses again. */
    public void leave(Country country) {
        set(country, null);
    }

    /** Gives every branch pick back and keeps the path. */
    public void clearPicks(Country country) {
        country.getPathNodes().clear();
        countries.save();
    }

    // ---- branches ----

    /** Why the country may not take that node, or OK. Changes nothing. */
    public PickResult canPick(Country country, String nodeId) {
        if (!enabled()) {
            return PickResult.DISABLED;
        }
        Path path = pathOf(country);
        if (path == null) {
            return PickResult.NO_PATH;
        }
        if (path.nodes().isEmpty()) {
            return PickResult.NO_BRANCHES;
        }
        PathTier node = path.node(nodeId);
        if (node == null) {
            return PickResult.UNKNOWN_NODE;
        }
        if (country.getPathNodes().contains(node.getId())) {
            return PickResult.ALREADY_PICKED;
        }
        if (node.getEraIndex() > country.getEraIndex()) {
            return PickResult.NOT_REACHED;
        }
        if (registry.excluded(country, node)) {
            return PickResult.EXCLUDED;
        }
        if (!registry.reachable(country, node)) {
            return PickResult.NEEDS_PARENT;
        }
        if (registry.pointsLeft(country) <= 0) {
            return PickResult.NO_POINTS;
        }
        return PickResult.OK;
    }

    public PickResult pick(Country country, String nodeId) {
        PickResult result = canPick(country, nodeId);
        if (result == PickResult.OK) {
            country.getPathNodes().add(pathOf(country).node(nodeId).getId());
            countries.save();
        }
        return result;
    }

    /** A free respec is waiting: the country reached a milestone after it last used one. */
    public boolean freeRespec(Country country) {
        int latest = registry.latestMilestone(country);
        return latest >= 0 && latest > country.getPathRespecFreeUsed();
    }

    public long respecCooldownLeft(Country country) {
        long left = country.getPathRespecAt() + registry.respecCooldownMillis() - System.currentTimeMillis();
        return Math.max(0, left / 1000L);
    }

    /** Clears every branch pick. Free once per milestone, otherwise it costs items and has a cooldown. */
    public RespecResult respec(Player player, Country country) {
        if (country.getPathNodes().isEmpty()) {
            return RespecResult.NOTHING;
        }
        if (!country.getWars().isEmpty() || !country.getPendingWars().isEmpty()) {
            return RespecResult.AT_WAR;
        }
        if (freeRespec(country)) {
            country.setPathRespecFreeUsed(registry.latestMilestone(country));
            country.getPathNodes().clear();
            countries.save();
            return RespecResult.FREE;
        }
        if (respecCooldownLeft(country) > 0) {
            return RespecResult.COOLDOWN;
        }
        List<org.bukkit.inventory.ItemStack> cost = cost();
        for (org.bukkit.inventory.ItemStack stack : cost) {
            if (!player.getInventory().containsAtLeast(stack, stack.getAmount())) {
                return RespecResult.COST;
            }
        }
        for (org.bukkit.inventory.ItemStack stack : cost) {
            player.getInventory().removeItem(stack.clone());
        }
        country.setPathRespecAt(System.currentTimeMillis());
        country.getPathNodes().clear();
        countries.save();
        return RespecResult.PAID;
    }

    public List<org.bukkit.inventory.ItemStack> cost() {
        List<org.bukkit.inventory.ItemStack> stacks = new ArrayList<>();
        for (String entry : registry.respecCost()) {
            String[] parts = entry.split(":");
            org.bukkit.Material material = org.bukkit.Material.matchMaterial(parts[0].trim());
            int amount = 1;
            if (parts.length > 1) {
                try {
                    amount = Math.max(1, Integer.parseInt(parts[1].trim()));
                } catch (NumberFormatException ignored) {
                    // keep 1
                }
            }
            if (material != null && material.isItem()) {
                stacks.add(new org.bukkit.inventory.ItemStack(material, amount));
            }
        }
        return stacks;
    }

    /** "8 Diamond" style text of the paid respec cost. */
    public String costText() {
        List<String> parts = new ArrayList<>();
        for (org.bukkit.inventory.ItemStack stack : cost()) {
            String name = stack.getType().name().toLowerCase().replace('_', ' ');
            parts.add(stack.getAmount() + " " + Character.toUpperCase(name.charAt(0)) + name.substring(1));
        }
        return String.join(", ", parts);
    }

    public BuffContext context(Player player, Country country) {
        return new BuffContext(player, country, claims, registry.undergroundY());
    }

    /** Buffs of the given kind whose scope currently holds for that player. */
    public <T extends PathBuff> List<T> active(Player player, Country country, Class<T> type) {
        if (!enabled()) {
            return List.of();
        }
        List<T> all = registry.buffs(country, type);
        BuffContext context = context(player, country);
        List<T> result = new ArrayList<>();
        for (T buff : all) {
            if (buff.scope().test(context)) {
                result.add(buff);
            }
        }
        shared(player, country, type, context, result);
        return result;
    }

    /** An ally that shares its buffs lends its at-peace ones to this player while on its land. */
    private <T extends PathBuff> void shared(Player player, Country country, Class<T> type,
                                             BuffContext context, List<T> result) {
        java.util.UUID owner = context.owner();
        if (owner == null || owner.equals(country.getId()) || !country.isAllied(owner)
                || AbilityBuff.class.isAssignableFrom(type)) {
            return;
        }
        Country host = countries.getById(owner);
        if (host == null || !host.hasPath() || !registry.sharesBuffs(host)) {
            return;
        }
        BuffContext hostContext = context(player, host);
        for (T buff : registry.buffs(host, type)) {
            if (buff.scope().has(com.ucucraft.countries.path.buff.BuffScope.Condition.AT_PEACE)
                    && buff.scope().test(hostContext)) {
                result.add(buff);
            }
        }
    }

    public List<AbilityBuff> abilities(Country country) {
        return registry.buffs(country, AbilityBuff.class);
    }

    public AbilityBuff ability(Country country, String id) {
        for (AbilityBuff ability : abilities(country)) {
            if (ability.id().equalsIgnoreCase(id)) {
                return ability;
            }
        }
        return null;
    }

    /** Seconds left before the ability can be used again; 0 when it is ready. */
    public long cooldownLeft(Country country, AbilityBuff ability) {
        return cooldownLeft(country, ability, null);
    }

    private static String cooldownKey(AbilityBuff ability, Player player) {
        return ability.perPlayer() && player != null ? ability.id() + "@" + player.getUniqueId() : ability.id();
    }

    public long cooldownLeft(Country country, AbilityBuff ability, Player player) {
        Long used = country.getAbilityCooldowns().get(cooldownKey(ability, player));
        if (used == null) {
            return 0;
        }
        long left = ability.cooldownSeconds() - (System.currentTimeMillis() - used) / 1000L;
        return Math.max(0, left);
    }

    public AbilityResult use(Player player, Country country, String id) {
        return use(player, country, id, null);
    }

    /** {@code citizen} names who an ability such as Amnesty is for; ignored by the others. */
    public AbilityResult use(Player player, Country country, String id, String citizen) {
        AbilityBuff ability = ability(country, id);
        if (ability == null) {
            return AbilityResult.UNKNOWN;
        }
        if (cooldownLeft(country, ability, player) > 0) {
            return AbilityResult.ON_COOLDOWN;
        }
        if (!ability.scope().test(context(player, country))
                || (ability.shieldHours() > 0 && raidUnderWay.test(country))) {
            return AbilityResult.UNAVAILABLE;
        }
        java.util.UUID chosen = null;
        if (ability.needsPlayer()) {
            if (citizen == null || citizen.isBlank()) {
                return AbilityResult.NEEDS_PLAYER;
            }
            org.bukkit.OfflinePlayer named = Bukkit.getOfflinePlayerIfCached(citizen);
            if (named == null || !country.isMember(named.getUniqueId())) {
                return AbilityResult.NOT_CITIZEN;
            }
            chosen = named.getUniqueId();
        }
        if (ability.shieldHours() > 0) {
            long until = System.currentTimeMillis() + Math.round(ability.shieldHours() * 3_600_000L);
            country.setShieldUntil(Math.max(country.getShieldUntil(), until));
        }
        if (chosen != null && ratings != null) {
            ratings.gain(chosen, ability.restoreRating());
        }
        List<Player> targets = targets(player, country, ability);
        for (Player target : targets) {
            for (AbilityBuff.TimedPotion potion : ability.effects()) {
                target.addPotionEffect(new PotionEffect(potion.type(), potion.seconds() * 20,
                        potion.amplifier(), registry.potionAmbient(), registry.potionParticles(),
                        registry.potionIcon()));
            }
            if (!target.equals(player)) {
                lang.send(target, "ability-received", "player", player.getName(),
                        "ability", ability.display());
            }
        }
        country.getAbilityCooldowns().put(cooldownKey(ability, player), System.currentTimeMillis());
        countries.save();
        lang.send(player, "ability-used", "ability", ability.display(),
                "targets", String.valueOf(targets.size()));
        if (ability.broadcast()) {
            lang.broadcast("ability-broadcast", "country", country.getName(),
                    "ability", ability.display());
        }
        return AbilityResult.OK;
    }

    private List<Player> targets(Player player, Country country, AbilityBuff ability) {
        List<Player> pool = online(country);
        if (ability.includeAllies()) {
            for (java.util.UUID ally : country.getAllies()) {
                Country other = countries.getById(ally);
                if (other != null) {
                    pool.addAll(online(other));
                }
            }
        }
        return switch (ability.target()) {
            case SELF -> List.of(player);
            case COUNTRY -> pool;
            case NEARBY -> {
                List<Player> nearby = new ArrayList<>();
                double radiusSquared = ability.radius() * ability.radius();
                for (Player member : pool) {
                    if (member.equals(player) || (member.getWorld().equals(player.getWorld())
                            && member.getLocation().distanceSquared(player.getLocation()) <= radiusSquared)) {
                        nearby.add(member);
                    }
                }
                yield nearby;
            }
        };
    }

    public List<Player> online(Country country) {
        List<Player> players = new ArrayList<>();
        for (UUID member : country.getMembers()) {
            Player player = Bukkit.getPlayer(member);
            if (player != null) {
                players.add(player);
            }
        }
        return players;
    }

    /** Tells the citizens which tier the era they just entered unlocked. */
    public void announceUnlock(Country country) {
        if (!enabled() || !registry.announceUnlock()) {
            return;
        }
        Path path = pathOf(country);
        if (path == null) {
            return;
        }
        int left = registry.openPicks(country);
        if (left > 0 && registry.pointsAt(country.getEraIndex()) > registry.pointsAt(country.getEraIndex() - 1)) {
            for (Player member : online(country)) {
                lang.send(member, country.isLeader(member.getUniqueId()) || !registry.leaderOnly()
                        ? "path-point-earned-leader" : "path-point-earned", "count", String.valueOf(left));
            }
        }
        List<PathTier> tiers = registry.tiersAt(country, country.getEraIndex());
        if (tiers.isEmpty()) {
            return;
        }
        for (Player member : online(country)) {
            for (PathTier tier : tiers) {
                lang.send(member, "path-buff-unlocked",
                        "path", path.getDisplay(), "tier", tier.getDisplay());
                for (String line : tier.getDescription()) {
                    lang.sendRaw(member, "path-tier-line", "text", line);
                }
            }
        }
    }
}
