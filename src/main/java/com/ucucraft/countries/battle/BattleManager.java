package com.ucucraft.countries.battle;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.BattleEvent;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.battle.BattleRules.Outcome;
import com.ucucraft.countries.battle.BattleRules.Reason;
import com.ucucraft.countries.battle.BattleRules.Refusal;
import com.ucucraft.countries.claim.Outposts;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.raid.Durations;
import com.ucucraft.countries.raid.RaidAction;
import com.ucucraft.countries.raid.RaidBars;
import com.ucucraft.countries.raid.RaidManager;
import com.ucucraft.countries.raid.RaidState;

/**
 * Arranged battles: a fight between two countries at war at an hour both know, over the defenders'
 * homeland or one outpost. Twice a second it checks camps and start times, keeps outsiders and
 * players without lives out of each running battle's zone, and decides when a side has lost.
 * Raid rules don't apply inside a zone; {@link #verdict} and {@link #blast} replace them.
 */
public final class BattleManager {

    /** What battles say about an action; NONE leaves it to the claim and raid rules. */
    public enum Verdict { NONE, ALLOW, DENY }

    public record Arranged(Battle battle, Refusal refusal) {
    }

    /** A planned battle whose start passed while the server was down begins this long after it is back. */
    private static final long LATE_DELAY = 10 * 60_000L;
    /** Later than this, it is called off instead. */
    private static final long LATE_LIMIT = 3 * 3_600_000L;

    private final Services services;
    private final BattleItems items;
    private final WhiteFlags flags;
    private final Spoils spoils;
    private final BattleStorage storage;
    private BattleSettings settings;

    private final Map<Integer, Battle> battles = new LinkedHashMap<>();
    /** Zones of the running battles, by battle id. */
    private final Map<Integer, Set<ChunkPos>> zones = new HashMap<>();
    private final Map<UUID, Long> lastFought = new HashMap<>();
    private final Map<UUID, Location> lastOutside = new HashMap<>();
    /** Players of a side inside their battle's zone as of the last tick. */
    private final Set<UUID> inside = new HashSet<>();
    private final Map<UUID, Long> lastNotice = new HashMap<>();
    private final RaidBars bars = new RaidBars();
    private int nextId = 1;
    private boolean dirty;

    public BattleManager(Services services, BattleSettings settings) {
        this.services = services;
        this.settings = settings;
        this.items = new BattleItems(services);
        this.flags = new WhiteFlags(services, this);
        this.spoils = new Spoils(services, this);
        this.storage = new BattleStorage(new File(services.plugin.getDataFolder(), "battles.yml"), services.plugin.getLogger());
    }

    public BattleSettings settings() {
        return settings;
    }

    public void settings(BattleSettings settings) {
        this.settings = settings;
        items.registerRecipes(settings);
        zones.clear();
        for (Battle b : battles.values()) {
            if (b.running()) {
                zones.put(b.id, zoneOf(b));
            }
        }
    }

    public BattleItems items() {
        return items;
    }

    public WhiteFlags flags() {
        return flags;
    }

    public Spoils spoils() {
        return spoils;
    }

    // ---- lookups ----

    public Collection<Battle> all() {
        return battles.values();
    }

    public Battle byId(int id) {
        return battles.get(id);
    }

    /** The country's planned or running battle, its own or one it joined as an ally; null for none. */
    public Battle of(Country country) {
        if (country == null) {
            return null;
        }
        Battle found = null;
        for (Battle b : battles.values()) {
            if (b.sideOfCountry(country.getId()) != null && (found == null || b.involves(country.getId()) && !found.involves(country.getId()))) {
                found = b;
            }
        }
        return found;
    }

    /** The running battle whose zone holds the chunk, or null. */
    public Battle at(ChunkPos pos) {
        for (Map.Entry<Integer, Set<ChunkPos>> e : zones.entrySet()) {
            if (e.getValue().contains(pos)) {
                return battles.get(e.getKey());
            }
        }
        return null;
    }

    public Battle at(Location location) {
        return zones.isEmpty() ? null : at(ChunkPos.of(location));
    }

    /** The battle whose camp is in the chunk, planned or running, or null. */
    public Battle campAt(ChunkPos pos) {
        for (Battle b : battles.values()) {
            if (b.camp != null && b.camp.chunk().equals(pos)) {
                return b;
            }
        }
        return null;
    }

    public Side sideOf(Battle b, UUID player) {
        Country own = services.countries.getByPlayer(player);
        return own != null ? b.sideOfCountry(own.getId()) : null;
    }

    public int livesOf(Battle b, Side side, UUID player) {
        return b.lives(side, player, settings.lives());
    }

    public Country country(Battle b, Side side) {
        return services.countries.getById(b.country(side));
    }

    /** True for land that can't change hands now: fought over soon or now, or a camp. */
    public boolean holds(ChunkPos pos) {
        for (Battle b : battles.values()) {
            if (b.land.contains(pos) || b.camp != null && b.camp.chunk().equals(pos)) {
                return true;
            }
        }
        return false;
    }

    public String landName(Battle b) {
        return services.messages.text("battle-land-" + b.target);
    }

    // ---- arranging ----

    /**
     * Arranges a battle over the defender's homeland, or the {@code outpost}-th of its outposts
     * counting from 1. {@code staff} skips the rules about notice, hours, grace and cooldown.
     */
    public Arranged arrange(Country attacker, Country defender, long startsAt, int outpost, boolean staff) {
        long now = System.currentTimeMillis();
        ChunkPos anchor = null;
        if (outpost > 0) {
            List<ChunkPos> anchors = outposts(defender);
            if (outpost > anchors.size()) {
                return new Arranged(null, Refusal.NO_LAND);
            }
            anchor = anchors.get(outpost - 1);
        }
        Battle b = new Battle(nextId, attacker.getId(), defender.getId(),
                anchor != null ? Battle.OUTPOST : Battle.HOMELAND, anchor, now, startsAt);
        b.land.addAll(currentLand(b));
        Refusal refusal = refusal(attacker, defender, b, now, staff);
        if (refusal != null) {
            return new Arranged(null, refusal);
        }
        nextId++;
        b.campBy = BattleRules.campBy(now, startsAt, settings.camp().beforeMillis());
        skipPastReminders(b, now);
        battles.put(b.id, b);
        save();
        post(b, false, "battle-arranged", "land", landName(b), "time", when(startsAt), "left", Durations.format(startsAt - now));
        tell(b, Side.ATTACK, "battle-camp-needed", "left", Durations.format(b.campBy - now),
                "chunks", String.valueOf(settings.camp().maxChunks()), "blocks", String.valueOf(settings.camp().minBlocks()));
        return new Arranged(b, null);
    }

    private Refusal refusal(Country attacker, Country defender, Battle b, long now, boolean staff) {
        if (!settings.enabled()) {
            return Refusal.OFF;
        }
        if (attacker.getId().equals(defender.getId())) {
            return Refusal.SAME;
        }
        if (!attacker.isAtWar(defender.getId())) {
            return Refusal.NOT_AT_WAR;
        }
        if (b.land.isEmpty()) {
            return Refusal.NO_LAND;
        }
        for (Battle other : battles.values()) {
            if (other.sideOfCountry(attacker.getId()) != null || other.sideOfCountry(defender.getId()) != null) {
                return Refusal.PENDING;
            }
        }
        if (staff) {
            return null;
        }
        if (spoils.inDebt(attacker)) {
            return Refusal.DEBT;
        }
        if (services.raids.state(defender) == RaidState.GRACE) {
            return Refusal.GRACE;
        }
        if (b.startsAt - lastFought.getOrDefault(defender.getId(), 0L) < cooldownMillis(attacker)) {
            return Refusal.COOLDOWN;
        }
        return BattleRules.checkTime(now, b.startsAt, noticeMillis(attacker), settings, settings.zone());
    }

    /** How far ahead this country has to arrange a battle; its path may shorten it. */
    private long noticeMillis(Country attacker) {
        return Math.round(settings.noticeMillis() * services.paths.registry().battleNoticeMultiplier(attacker));
    }

    /** How long after a battle this country may attack the same defenders; its path may shorten it. */
    private long cooldownMillis(Country attacker) {
        return Math.round(settings.cooldownMillis() * services.paths.registry().battleCooldownMultiplier(attacker));
    }

    /** One chunk of each of the country's outposts, in the order they were founded. */
    public List<ChunkPos> outposts(Country country) {
        Set<ChunkPos> left = new LinkedHashSet<>(services.claims.outpostsOf(country.getId()));
        List<ChunkPos> anchors = new ArrayList<>();
        while (!left.isEmpty()) {
            ChunkPos first = left.iterator().next();
            anchors.add(first);
            left.removeAll(BattleRules.clusterOf(first, left));
        }
        return anchors;
    }

    private Set<ChunkPos> currentLand(Battle b) {
        Set<ChunkPos> outposts = services.claims.outpostsOf(b.defender);
        if (b.anchor != null) {
            return BattleRules.clusterOf(b.anchor, outposts);
        }
        Set<ChunkPos> home = new LinkedHashSet<>(services.claims.claimsOf(b.defender));
        home.removeAll(outposts);
        return home;
    }

    /** Placeholders of the refusal texts: who asked, and the numbers behind the rules. */
    public String[] refusalPlaceholders(Country attacker, Country defender) {
        return new String[]{"attacker", attacker != null ? attacker.getName() : "?",
                "defender", defender != null ? defender.getName() : "?",
                "notice", Durations.format(noticeMillis(attacker)), "ahead", Durations.format(settings.maxAheadMillis()),
                "from", settings.hoursFrom().toString(), "to", settings.hoursTo().toString(),
                "counter", Durations.format(settings.counterMillis()), "within", Durations.format(settings.counterWithinMillis())};
    }

    /** The defenders' one answer with another time; null when it was taken. */
    public Refusal counter(Battle b, long startsAt) {
        Refusal refusal = BattleRules.checkCounter(b, System.currentTimeMillis(), startsAt, settings, settings.zone());
        if (refusal == null) {
            move(b, startsAt, "battle-countered");
        }
        return refusal;
    }

    /** Staff move a planned battle, whatever the rules about time say. */
    public void move(Battle b, long startsAt) {
        move(b, startsAt, "battle-moved");
    }

    /** The camp gets a new deadline unless it already passed its check. */
    private void move(Battle b, long startsAt, String key) {
        long now = System.currentTimeMillis();
        b.startsAt = startsAt;
        b.countered = true;
        if (!b.campSettled) {
            b.campBy = BattleRules.campBy(now, startsAt, settings.camp().beforeMillis());
        }
        b.reminded = Integer.MAX_VALUE;
        skipPastReminders(b, now);
        save();
        post(b, false, key, "time", when(startsAt), "left", Durations.format(startsAt - now));
    }

    public void waiveCamp(Battle b) {
        b.campSettled = true;
        save();
    }

    public void startNow(Battle b) {
        b.campSettled = true;
        b.startsAt = System.currentTimeMillis();
        save();
    }

    public void join(Battle b, Side side, Country ally) {
        b.team(side).allies.add(ally.getId());
        save();
        post(b, false, "battle-ally-joined", "country", ally.getName(), "side", country(b, side).getName());
    }

    /** Calls off a planned battle, or ends a running one as a draw. */
    public void stop(Battle b, String reasonKey) {
        if (b.running()) {
            finish(b, new Outcome(null, Reason.CALLED_OFF));
            return;
        }
        battles.remove(b.id);
        save();
        post(b, true, reasonKey);
    }

    /** No camp in time: the battle is off, and the attackers pay for having called everyone up. */
    private void stopWithoutCamp(Battle b) {
        battles.remove(b.id);
        tell(b, null, "battle-off-no-camp");
        Component off = line(b, "battle-off-no-camp");
        Component paid = spoils.forfeit(country(b, Side.ATTACK), country(b, Side.DEFEND));
        save();
        fire(b.id, true, paid != null ? List.of(off, paid) : List.of(off));
    }

    public String when(long millis) {
        return java.time.format.DateTimeFormatter.ofPattern("dd.MM HH:mm")
                .format(java.time.Instant.ofEpochMilli(millis).atZone(settings.zone()));
    }

    // ---- twice a second ----

    public void tick() {
        long now = System.currentTimeMillis();
        flags.sweep(now);
        spoils.tick(now);
        if (battles.isEmpty()) {
            return;
        }
        Map<UUID, RaidBars.View> views = new HashMap<>();
        for (Battle b : List.copyOf(battles.values())) {
            Country attacker = country(b, Side.ATTACK);
            Country defender = country(b, Side.DEFEND);
            if (!settings.enabled()) {
                if (b.running()) {
                    finish(b, new Outcome(null, Reason.CALLED_OFF));
                }
            } else if (attacker == null || defender == null) {
                stop(b, "battle-off-gone");
            } else if (!attacker.isAtWar(defender.getId())) {
                stop(b, "battle-off-peace");
            } else if (b.running()) {
                run(b, now, views);
            } else {
                plan(b, now);
            }
        }
        bars.show(views);
        if (dirty) {
            dirty = false;
            save();
        }
    }

    private void plan(Battle b, long now) {
        b.land.clear();
        b.land.addAll(currentLand(b));
        if (b.land.isEmpty()) {
            stop(b, "battle-off-no-land");
            return;
        }
        if (b.camp != null && campGone(b)) {
            b.camp = null;
            dirty = true;
            tell(b, Side.ATTACK, "battle-camp-lost");
        }
        if (!b.campSettled && now >= b.campBy) {
            if (b.camp == null || b.camp.built.size() < settings.camp().minBlocks()) {
                stopWithoutCamp(b);
                return;
            }
            b.campSettled = true;
            dirty = true;
        }
        if (now >= b.startsAt) {
            start(b, now);
            return;
        }
        int minutes = (int) ((b.startsAt - now + 59_999) / 60_000);
        for (int mark : settings.reminders()) {
            if (minutes <= mark && b.reminded > mark) {
                b.reminded = mark;
                String[] about = {"land", landName(b), "left", Durations.format(b.startsAt - now)};
                tell(b, null, "battle-reminder", about);
                // Once is enough for those who only read about it.
                if (mark == settings.reminders().getFirst()) {
                    fire(b.id, false, List.of(line(b, "battle-reminder", about)));
                }
            }
        }
    }

    /** Reminders whose time had already passed when the battle was arranged or loaded aren't sent. */
    private void skipPastReminders(Battle b, long now) {
        int minutes = (int) ((b.startsAt - now + 59_999) / 60_000);
        for (int mark : settings.reminders()) {
            if (minutes <= mark) {
                b.reminded = mark;
            }
        }
    }

    private boolean campGone(Battle b) {
        World world = Bukkit.getWorld(b.camp.world);
        return world != null && world.isChunkLoaded(b.camp.x >> 4, b.camp.z >> 4)
                && !Tag.BANNERS.isTagged(world.getBlockAt(b.camp.x, b.camp.y, b.camp.z).getType());
    }

    private Set<ChunkPos> zoneOf(Battle b) {
        Set<ChunkPos> zone = BattleRules.zone(b.land, settings.band(), b.camp != null ? b.camp.chunk() : null);
        // Neighbours keep their own land: nobody is pushed out of a home that isn't part of the war.
        zone.removeIf(pos -> {
            UUID owner = services.claims.ownerOf(pos);
            return services.claims.allianceOf(pos) != null || owner != null && !b.involves(owner);
        });
        return zone;
    }

    private void start(Battle b, long now) {
        b.startedAt = now;
        zones.put(b.id, zoneOf(b));
        save();
        Country attacker = country(b, Side.ATTACK);
        Country defender = country(b, Side.DEFEND);
        services.messages.broadcast("battle-started", "attacker", attacker.getName(), "defender", defender.getName(), "land", landName(b));
        fire(b.id, false, List.of(line(b, "battle-started", "land", landName(b))));
        for (Player p : fighters(b, null)) {
            show(p, "battle-title-start", "battle-title-start-sub", "attacker", attacker.getName(), "defender", defender.getName());
            services.messages.send(p, sideOf(b, p.getUniqueId()) == Side.ATTACK ? "battle-how-attack" : "battle-how-defend",
                    "lives", String.valueOf(settings.lives()), "height", String.valueOf(settings.ladder().height()),
                    "charges", String.valueOf(settings.charges()));
        }
    }

    private void run(Battle b, long now, Map<UUID, RaidBars.View> views) {
        Set<ChunkPos> zone = zones.computeIfAbsent(b.id, id -> zoneOf(b));
        if (b.camp != null && campGone(b)) {
            campFell(b);
        }
        for (Side side : Side.values()) {
            b.team(side).present = 0;
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            if (!zone.contains(ChunkPos.of(p.getLocation()))) {
                if (at(p.getLocation()) == null) {
                    lastOutside.put(id, p.getLocation());
                }
                Side side = sideOf(b, id);
                if (side != null && inside.remove(id) && !p.isDead() && livesOf(b, side, id) > 0) {
                    services.messages.send(p, "battle-left-zone", "time", Durations.format(settings.emptyMillis()));
                }
                continue;
            }
            if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            Side side = sideOf(b, id);
            if (side == null) {
                if (!p.hasPermission(RaidManager.BYPASS_PERMISSION)) {
                    pushOut(p, "battle-zone-closed");
                }
                continue;
            }
            if (livesOf(b, side, id) <= 0) {
                pushOut(p, "battle-no-lives");
                continue;
            }
            Battle.Team team = b.team(side);
            if (!team.lives.containsKey(id)) {
                if (sideFull(b, side)) {
                    pushOut(p, "battle-side-full");
                    continue;
                }
                team.lives.put(id, settings.lives());
                dirty = true;
            }
            if (inside.add(id)) {
                services.messages.send(p, "battle-entered-zone", "lives", String.valueOf(livesOf(b, side, id)));
            }
            team.present++;
            team.lastSeen = now;
        }
        flags.handOut(b);
        Outcome outcome = BattleRules.judge(now, b.startedAt, b.team(Side.ATTACK).lastSeen, b.team(Side.DEFEND).lastSeen,
                settings.showUpMillis(), settings.emptyMillis(), settings.maxMillis());
        if (outcome != null) {
            finish(b, outcome);
            return;
        }
        addBars(b, now, views);
    }

    /** {@code max-side-ratio}: a side may field at most that many times the other country's citizens. */
    private boolean sideFull(Battle b, Side side) {
        if (settings.maxSideRatio() <= 0) {
            return false;
        }
        Country other = country(b, side.other());
        return b.team(side).lives.size() >= Math.max(1, Math.floor(settings.maxSideRatio() * other.getMembers().size()));
    }

    private void addBars(Battle b, long now, Map<UUID, RaidBars.View> views) {
        float left = 1f - (now - b.startedAt) / (float) settings.maxMillis();
        for (Player p : fighters(b, null)) {
            Side side = sideOf(b, p.getUniqueId());
            int lives = livesOf(b, side, p.getUniqueId());
            views.put(p.getUniqueId(), new RaidBars.View(services.messages.component("battle-bar",
                    "attacker", country(b, Side.ATTACK).getName(), "defender", country(b, Side.DEFEND).getName(),
                    "attack", String.valueOf(b.team(Side.ATTACK).present), "defend", String.valueOf(b.team(Side.DEFEND).present),
                    "lives", lives > 0 ? services.messages.text("battle-bar-lives", "lives", String.valueOf(lives))
                            : services.messages.text("battle-bar-out")),
                    side == Side.ATTACK ? BossBar.Color.RED : BossBar.Color.BLUE, left));
        }
    }

    /** Ends a running battle, tells everyone and takes the white flags back. */
    public void finish(Battle b, Outcome outcome) {
        battles.remove(b.id);
        zones.remove(b.id);
        flags.takeBack(b);
        lastFought.put(b.defender, System.currentTimeMillis());
        for (Player p : fighters(b, null)) {
            inside.remove(p.getUniqueId());
        }
        save();
        Country attacker = country(b, Side.ATTACK);
        Country defender = country(b, Side.DEFEND);
        String attackerName = attacker != null ? attacker.getName() : "?";
        String defenderName = defender != null ? defender.getName() : "?";
        boolean attackersWon = outcome.winner() == Side.ATTACK;
        String key = (outcome.winner() == null ? "battle-draw-" : "battle-won-") + outcome.reason().id();
        String[] names = {"attacker", attackerName, "defender", defenderName, "winner", attackersWon ? attackerName : defenderName,
                "loser", attackersWon ? defenderName : attackerName};
        services.messages.broadcast(key, names);
        for (Player p : fighters(b, null)) {
            boolean won = sideOf(b, p.getUniqueId()) == outcome.winner();
            show(p, outcome.winner() == null ? "battle-title-draw" : won ? "battle-title-won" : "battle-title-lost",
                    "battle-title-end-sub", "attacker", attackerName, "defender", defenderName);
        }
        boolean prize = outcome.winner() != null && spoils.won(b, outcome);
        fire(b.id, !prize, List.of(services.messages.component(key, names)));
        Country winner = outcome.winner() == null ? null : attackersWon ? attacker : defender;
        Country loser = attackersWon ? defender : attacker;
        if (winner != null && loser != null && outcome.reason() != BattleRules.Reason.NO_SHOW
                && services.paths.plunderBattle(winner, loser)) {
            services.eras.checkAuto(winner);
        }
        if (battles.isEmpty()) {
            bars.clear();
            lastOutside.clear();
            inside.clear();
        }
    }

    // ---- players ----

    /** A fighter died: a death in the zone costs a life. */
    public void died(Player player) {
        Battle b = at(player.getLocation());
        Side side = b != null ? sideOf(b, player.getUniqueId()) : null;
        if (side == null || livesOf(b, side, player.getUniqueId()) <= 0) {
            return;
        }
        loseLife(b, side, player);
        inside.remove(player.getUniqueId());
    }

    /** Logging out in the zone costs a life too, unless the player was dead already. */
    public void left(Player player) {
        inside.remove(player.getUniqueId());
        lastOutside.remove(player.getUniqueId());
        lastNotice.remove(player.getUniqueId());
        if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR || Bukkit.isStopping()) {
            return;
        }
        Battle b = at(player.getLocation());
        Side side = b != null ? sideOf(b, player.getUniqueId()) : null;
        if (side != null && livesOf(b, side, player.getUniqueId()) > 0) {
            loseLife(b, side, player);
        }
    }

    private void loseLife(Battle b, Side side, Player player) {
        int left = b.loseLife(side, player.getUniqueId(), settings.lives());
        dirty = true;
        if (left > 0) {
            services.messages.send(player, "battle-life-lost", "lives", String.valueOf(left));
        } else {
            services.messages.send(player, "battle-last-life");
            tell(b, null, "battle-player-out", "player", player.getName(), "country", country(b, side).getName());
        }
    }

    /** Where a fighter with lives left comes back, or null for their usual respawn. */
    public Location respawn(Player player, boolean ownSpawn) {
        Country own = services.countries.getByPlayer(player.getUniqueId());
        Battle b = of(own);
        if (b == null || !b.running()) {
            return null;
        }
        Side side = b.sideOfCountry(own.getId());
        Integer lives = b.team(side).lives.get(player.getUniqueId());
        if (lives == null || lives <= 0) {
            return null;
        }
        if (side == Side.ATTACK) {
            World world = b.camp != null ? Bukkit.getWorld(b.camp.world) : null;
            return world != null ? Spots.beside(world.getBlockAt(b.camp.x, b.camp.y, b.camp.z)) : null;
        }
        // Without a bed they would come back at the world's spawn, far from the land they defend.
        return ownSpawn || b.land.isEmpty() ? null : Spots.surface(b.land.iterator().next());
    }

    public void joined(Player player) {
        flags.removeStale(player);
        spoils.joined(player);
        Battle b = of(services.countries.getByPlayer(player.getUniqueId()));
        if (b == null) {
            return;
        }
        long now = System.currentTimeMillis();
        String[] names = {"attacker", country(b, Side.ATTACK).getName(), "defender", country(b, Side.DEFEND).getName(),
                "land", landName(b), "time", when(b.startsAt), "left", Durations.format(b.startsAt - now)};
        services.messages.send(player, b.running() ? "battle-join-running" : "battle-join-planned", names);
    }

    private void pushOut(Player player, String key) {
        Location to = lastOutside.get(player.getUniqueId());
        if (to == null || !to.getWorld().equals(player.getWorld()) || at(to) != null) {
            to = Spots.outside(player.getLocation(), pos -> at(pos) != null);
        }
        if (to == null) {
            to = player.getWorld().getSpawnLocation();
        }
        player.leaveVehicle();
        player.setFallDistance(0);
        player.teleport(to, PlayerTeleportEvent.TeleportCause.PLUGIN);
        notice(player, key);
    }

    /** A message at most every two seconds. */
    public void notice(Player player, String key, String... placeholders) {
        long now = System.currentTimeMillis();
        Long last = lastNotice.get(player.getUniqueId());
        if (last == null || now - last >= 2000L) {
            lastNotice.put(player.getUniqueId(), now);
            services.messages.send(player, key, placeholders);
        }
    }

    /** Whether the attacker may hurt the victim standing in this battle's zone. */
    public boolean mayFight(Battle b, Player attacker, Player victim) {
        Side one = sideOf(b, attacker.getUniqueId());
        Side two = sideOf(b, victim.getUniqueId());
        return one != null && two != null && one != two
                && livesOf(b, one, attacker.getUniqueId()) > 0 && livesOf(b, two, victim.getUniqueId()) > 0;
    }

    // ---- land and blocks ----

    /** What a battle says about someone's action on a block. */
    public Verdict verdict(Player player, Block block, RaidAction action) {
        if (battles.isEmpty()) {
            return Verdict.NONE;
        }
        ChunkPos pos = ChunkPos.of(block.getLocation());
        Battle camp = campAt(pos);
        if (camp != null) {
            Side side = sideOf(camp, player.getUniqueId());
            boolean banner = isCampBanner(block);
            if (side == Side.ATTACK) {
                return banner && camp.running() && action == RaidAction.BREAK ? Verdict.DENY : Verdict.NONE;
            }
            return side == Side.DEFEND && banner && camp.running() && action == RaidAction.BREAK ? Verdict.ALLOW : Verdict.DENY;
        }
        Battle b = at(pos);
        if (b == null || !b.land.contains(pos)) {
            return Verdict.NONE;
        }
        Side side = sideOf(b, player.getUniqueId());
        if (side == Side.DEFEND) {
            return Verdict.NONE;
        }
        return side == Side.ATTACK && action == RaidAction.DOOR && settings.doors() ? Verdict.ALLOW : Verdict.DENY;
    }

    public String denyKey(Player player, Block block) {
        Battle camp = campAt(ChunkPos.of(block.getLocation()));
        if (camp != null) {
            return sideOf(camp, player.getUniqueId()) == Side.ATTACK ? "battle-camp-own-banner" : "battle-camp-protected";
        }
        return "battle-no-hands";
    }

    public boolean isCampBanner(Block block) {
        for (Battle b : battles.values()) {
            if (b.camp != null && b.camp.isBanner(block.getWorld().getName(), block.getX(), block.getY(), block.getZ())) {
                return true;
            }
        }
        return false;
    }

    /** Follows one explosion through the blocks it would break. */
    public final class Blast {
        private final boolean tnt;
        private final Map<Side, Boolean> within = new java.util.EnumMap<>(Side.class);

        private Blast(boolean tnt) {
            this.tnt = tnt;
        }

        /** True to spare the block, false to let it break, null when no battle has a say. */
        public Boolean spares(Block block) {
            if (battles.isEmpty()) {
                return null;
            }
            ChunkPos pos = ChunkPos.of(block.getLocation());
            Battle camp = campAt(pos);
            Battle b = at(pos);
            if (camp != null && !camp.running() || isCampBanner(block)) {
                return true;
            }
            Side hit = b == null ? null : camp == b ? Side.ATTACK : b.land.contains(pos) ? Side.DEFEND : null;
            if (hit == null) {
                return null;
            }
            if (!tnt || block.getState(false) instanceof Container
                    || services.raids.settings().breach().immune().contains(block.getType())) {
                return true;
            }
            return !within.computeIfAbsent(hit, side -> {
                Battle.Team team = b.team(side);
                if (settings.tnt() > 0 && team.tnt >= settings.tnt()) {
                    return false;
                }
                team.tnt++;
                dirty = true;
                return true;
            });
        }
    }

    public Blast blast(boolean tnt) {
        return new Blast(tnt);
    }

    /** Counts a breach charge against the side; false when it has used them all. */
    public boolean useCharge(Battle b, Side side) {
        Battle.Team team = b.team(side);
        if (settings.charges() > 0 && team.charges >= settings.charges()) {
            return false;
        }
        team.charges++;
        dirty = true;
        return true;
    }

    // ---- the camp ----

    /** Why the camp banner can't stand here, or null when it may. */
    public String campRefusal(Player player, Block block) {
        Country own = services.countries.getByPlayer(player.getUniqueId());
        Battle b = of(own);
        if (b == null || !b.attacker.equals(own.getId())) {
            return "battle-camp-no-battle";
        }
        if (b.running()) {
            return "battle-camp-too-late";
        }
        var rank = services.ranks.byId(settings.camp().rank());
        if (rank != null && services.ranks.of(own, player.getUniqueId()).index() > rank.index()) {
            return "battle-camp-rank";
        }
        if (b.camp != null) {
            return "battle-camp-stands";
        }
        ChunkPos pos = ChunkPos.of(block.getLocation());
        if (services.claims.ownerOf(pos) != null || services.claims.allianceOf(pos) != null || campAt(pos) != null
                || services.serverLand.holds(pos)) {
            return "battle-camp-claimed";
        }
        int distance = Outposts.distance(pos, b.land);
        return distance < settings.camp().minChunks() || distance > settings.camp().maxChunks() ? "battle-camp-distance" : null;
    }

    public String[] campPlaceholders(Player player) {
        Battle b = of(services.countries.getByPlayer(player.getUniqueId()));
        return new String[]{"min", String.valueOf(settings.camp().minChunks()), "max", String.valueOf(settings.camp().maxChunks()),
                "x", b != null && b.camp != null ? String.valueOf(b.camp.x) : "?",
                "z", b != null && b.camp != null ? String.valueOf(b.camp.z) : "?"};
    }

    public void campPlaced(Player player, Block block) {
        Battle b = of(services.countries.getByPlayer(player.getUniqueId()));
        b.camp = new Battle.Camp(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
        save();
        post(b, false, "battle-camp-placed", "country", country(b, Side.ATTACK).getName(),
                "x", String.valueOf(block.getX()), "z", String.valueOf(block.getZ()));
        if (settings.camp().minBlocks() > 0 && !b.campSettled) {
            tell(b, Side.ATTACK, "battle-camp-build", "blocks", String.valueOf(settings.camp().minBlocks()),
                    "left", Durations.format(b.campBy - System.currentTimeMillis()));
        }
    }

    /** A block changed in a chunk that may be a camp. */
    public void campChanged(Player player, Block block, boolean placed) {
        Battle b = battles.isEmpty() ? null : campAt(ChunkPos.of(block.getLocation()));
        if (b == null || isCampBanner(block) || sideOf(b, player.getUniqueId()) != Side.ATTACK) {
            return;
        }
        long key = Battle.Camp.key(block.getX(), block.getY(), block.getZ());
        int need = settings.camp().minBlocks();
        int before = b.camp.built.size();
        dirty |= placed ? b.camp.built.add(key) : b.camp.built.remove(key);
        if (!b.campSettled && before < need && b.camp.built.size() >= need) {
            tell(b, Side.ATTACK, "battle-camp-ready");
        }
    }

    /** The camp banner was broken by hand: taken down by its owners, or fallen in the battle. */
    public void campBroken(Block block) {
        Battle b = campAt(ChunkPos.of(block.getLocation()));
        if (b.running()) {
            campFell(b);
        } else {
            b.camp = null;
            save();
            tell(b, Side.ATTACK, "battle-camp-lost");
        }
    }

    private void campFell(Battle b) {
        b.camp = null;
        save();
        post(b, false, "battle-camp-fell", "country", country(b, Side.ATTACK).getName());
    }

    // ---- telling people ----

    /** Online citizens of a side and its named allies, of both sides for null. */
    public List<Player> fighters(Battle b, Side only) {
        List<Player> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Side side = sideOf(b, p.getUniqueId());
            if (side != null && (only == null || side == only)) {
                out.add(p);
            }
        }
        return out;
    }

    /** Tells both sides in chat and other plugins by event. */
    private void post(Battle b, boolean last, String key, String... placeholders) {
        tell(b, null, key, placeholders);
        fire(b.id, last, List.of(line(b, key, placeholders)));
    }

    void fire(int battle, boolean last, List<Component> lines) {
        Bukkit.getPluginManager().callEvent(new BattleEvent(battle, Component.join(JoinConfiguration.newlines(), lines), last));
    }

    private Component line(Battle b, String key, String... placeholders) {
        return services.messages.component(key, named(b, placeholders));
    }

    void tell(Battle b, Side only, String key, String... placeholders) {
        String[] all = named(b, placeholders);
        for (Player p : fighters(b, only)) {
            services.messages.send(p, key, all);
        }
    }

    /** The placeholders with both countries' names added. */
    private String[] named(Battle b, String... placeholders) {
        Country attacker = country(b, Side.ATTACK);
        Country defender = country(b, Side.DEFEND);
        String[] all = java.util.Arrays.copyOf(placeholders, placeholders.length + 4);
        all[placeholders.length] = "attacker";
        all[placeholders.length + 1] = attacker != null ? attacker.getName() : "?";
        all[placeholders.length + 2] = "defender";
        all[placeholders.length + 3] = defender != null ? defender.getName() : "?";
        return all;
    }

    private void show(Player player, String title, String subtitle, String... placeholders) {
        player.showTitle(Title.title(services.messages.component(title, placeholders), services.messages.component(subtitle, placeholders)));
        player.playSound(Sound.sound(Key.key("minecraft:item.goat_horn.sound.2"), Sound.Source.MASTER, 1f, 1f));
    }

    // ---- saving ----

    public void load() {
        BattleStorage.Data data = storage.load();
        long now = System.currentTimeMillis();
        nextId = data.nextId;
        lastFought.putAll(data.lastFought);
        flags.standing().addAll(data.flags);
        spoils.load(data, now - data.savedAt);
        for (Battle b : data.battles) {
            if (b.running()) {
                b.shift(now - data.savedAt);
                zones.put(b.id, zoneOf(b));
            } else if (now - b.startsAt > LATE_LIMIT) {
                services.plugin.getLogger().info("Battle " + b.id + " was due while the server was down; called off");
                continue;
            } else if (b.startsAt <= now) {
                b.startsAt = now + LATE_DELAY;
            }
            battles.put(b.id, b);
            if (!b.running()) {
                b.land.addAll(currentLand(b));
                skipPastReminders(b, now);
            }
        }
        items.registerRecipes(settings);
    }

    public void save() {
        BattleStorage.Data data = new BattleStorage.Data();
        data.nextId = nextId;
        data.savedAt = System.currentTimeMillis();
        data.battles.addAll(battles.values());
        data.lastFought.putAll(lastFought);
        data.flags.addAll(flags.standing());
        spoils.store(data);
        storage.save(data);
    }

    /** Keeps the clocks of running battles fresh on disk, in case the server crashes. */
    public void saveRunning() {
        if (!zones.isEmpty()) {
            save();
        }
    }

    public void shutdown() {
        bars.clear();
        save();
        items.unregisterRecipes();
    }
}
