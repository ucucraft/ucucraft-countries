package com.ucucraft.countries.raid;

import net.kyori.adventure.bossbar.BossBar;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.api.IntrusionStealth;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.path.buff.StealthBuff;
import com.ucucraft.countries.rating.RatingMath;
import com.ucucraft.countries.rating.RatingManager;
import com.ucucraft.countries.rating.RatingSettings;

/**
 * Decides when a country's land can be raided and keeps track of each raid.
 *
 * <p>Every second it counts the defenders near each country's land (online, not AFK members
 * within the radius) and the outsiders standing on it. Land is open while defenders are near
 * and for the linger time after the last one leaves. A raid session runs while the land is
 * open or a breach charge went off recently. When a session in which the land was damaged
 * ends, the land gets a shield and its damage is scheduled to come back.
 */
public final class RaidManager {

    public static final String BYPASS_PERMISSION = "ucucraft.countries.admin.bypassclaim";
    /** A breach on closed land keeps the raid going at least this long, even with no linger. */
    private static final long MIN_BREACH_WINDOW = 60_000L;
    /** The owners hear about tries on the same lock at most this often. */
    private static final long LOCK_ALERT_COOLDOWN = 60_000L;

    private final Services services;
    private final AfkTracker afk;
    private final RatingManager ratings;
    private final RestoreJournal journal;
    private RaidSettings settings;

    private final Map<UUID, Session> sessions = new HashMap<>();
    /** Owner country to intruder to their visit. */
    private final Map<UUID, Map<UUID, Intrusion>> intrusions = new HashMap<>();
    /** "country:intruder" to the time its alert cooldown ends. */
    private final Map<String, Long> alertCooldowns = new HashMap<>();
    private final RaidBars bars = new RaidBars();
    private final DigSlow dig;

    static final class Session {
        boolean defended;
        int defenders;
        long openUntil;
        long lastBreach;
        /** A charge was lit or cracked a container: keeps the raid going like a breach. */
        long lastCharge;
        boolean active;
        boolean raided;
        RaidState state = RaidState.CLOSED;
        final Set<UUID> defendersSeen = new HashSet<>();
        final Map<UUID, Double> lost = new HashMap<>();
        /** Raiding country (or a countryless player) to the charges it lit on this land. */
        final Map<UUID, Integer> charges = new HashMap<>();
        /** Containers cracked this raid, by "world:x:y:z". */
        final Set<String> cracked = new HashSet<>();
        /** Containers whose lock was picked this raid, by the same key. */
        final Set<String> picked = new HashSet<>();
    }

    static final class Intrusion {
        final long entered;
        final int delaySeconds;
        final boolean silent;
        boolean alerted;

        Intrusion(long entered, int delaySeconds, boolean silent) {
            this.entered = entered;
            this.delaySeconds = delaySeconds;
            this.silent = silent;
        }
    }

    public RaidManager(Services services, RaidSettings settings, AfkTracker afk, RatingManager ratings, RestoreJournal journal) {
        this.services = services;
        this.settings = settings;
        this.afk = afk;
        this.ratings = ratings;
        this.journal = journal;
        this.dig = new DigSlow(new org.bukkit.NamespacedKey(services.plugin, "raid_dig"));
    }

    public RaidSettings settings() {
        return settings;
    }

    public void settings(RaidSettings settings) {
        this.settings = settings;
        afk.configure(settings.afkMillis(), settings.afkHooks());
    }

    public AfkTracker afk() {
        return afk;
    }

    public RestoreJournal journal() {
        return journal;
    }

    // ---- state ----

    public long graceUntil(Country country) {
        if (country.getFounded() <= 0 || country.isGraceEnded() || settings.graceMillis() <= 0) {
            return 0;
        }
        return country.getFounded() + Math.round(settings.graceMillis() * ratings.multiplier(country));
    }

    public RaidState state(Country country) {
        if (!settings.enabled()) {
            return RaidState.CLOSED;
        }
        Session s = sessions.get(country.getId());
        long now = System.currentTimeMillis();
        return RaidState.of(now, graceUntil(country), country.getShieldUntil(),
                s != null && s.defended, s != null ? s.openUntil : 0);
    }

    public int defenders(Country country) {
        Session s = sessions.get(country.getId());
        return s != null ? s.defenders : 0;
    }

    /** Intruders on the country's land whose alert has gone out. */
    public int intruders(Country country) {
        Map<UUID, Intrusion> map = intrusions.get(country.getId());
        if (map == null) {
            return 0;
        }
        int n = 0;
        for (Intrusion i : map.values()) {
            if (i.alerted) {
                n++;
            }
        }
        return n;
    }

    public boolean raidActive(Country country) {
        Session s = sessions.get(country.getId());
        return s != null && s.active;
    }

    /**
     * True while raiders are at it: an intruder has been announced, or the land was damaged, robbed or
     * breached. Land that is only open, because its citizens are home, doesn't count.
     */
    public boolean raidUnderWay(Country country) {
        Session s = sessions.get(country.getId());
        return s != null && s.active && (s.raided || s.lastBreach > 0 || s.lastCharge > 0 || intruders(country) > 0);
    }

    /** Players who may never raid this country: members, bypass, and the exempt relations. */
    public boolean exempt(Player player, Country owner) {
        if (owner.isMember(player.getUniqueId()) || player.hasPermission(BYPASS_PERMISSION)) {
            return true;
        }
        Country own = services.countries.getByPlayer(player.getUniqueId());
        if (own == null) {
            return settings.exempt().contains("countryless");
        }
        if (settings.exempt().contains("ally") && owner.isAllied(own.getId())) {
            return true;
        }
        if (!owner.isAtWar(own.getId()) && services.paths.registry().enemiesOnly(owner)) {
            return true;
        }
        return settings.exempt().contains("neutral") && !owner.isAtWar(own.getId());
    }

    /** True when the outsider may do this on the owner's land right now. */
    public boolean permits(Player player, Country owner, RaidAction action) {
        return settings.enabled() && settings.allows(action) && !exempt(player, owner)
                && state(owner) == RaidState.OPEN;
    }

    /** The message key explaining why an outsider was stopped. */
    public String denyKey(Player player, Country owner, RaidAction action) {
        if (!settings.enabled()) {
            return "claim-protected";
        }
        if (exempt(player, owner)) {
            return "claim-protected";
        }
        return switch (state(owner)) {
            case GRACE -> "raid-denied-grace";
            case SHIELD -> "raid-denied-shield";
            case CLOSED -> "raid-denied-closed";
            case OPEN -> action == RaidAction.CONTAINER || action == RaidAction.BREAK_CONTAINER
                    ? "raid-denied-container" : "raid-denied-action";
        };
    }

    // ---- what raiders did ----

    /** An outsider did something on the owner's land that the rules allowed. */
    public void acted(Player raider, Country owner, RaidAction action) {
        Session s = session(owner);
        if (!s.active) {
            begin(s);
        }
        alertEarly(owner, raider);
        if (!action.damaging()) {
            return;
        }
        s.raided = true;
        endOwnGrace(raider.getUniqueId());
        loseForRaid(raider.getUniqueId(), owner, s, ratings.settings().blockLoss(), ratings.settings().blockLossCap());
    }

    /** True while a breach charge would fizzle on this land. */
    public boolean breachBlocked(Country owner) {
        RaidState state = state(owner);
        return settings.enabled() && (state == RaidState.GRACE || state == RaidState.SHIELD
                || state == RaidState.CLOSED && !settings.breach().closedLand());
    }

    /** Who a charge counts against: the placer's country, or the placer when they have none. */
    public UUID chargeSide(UUID placer) {
        Country own = services.countries.getByPlayer(placer);
        return own != null ? own.getId() : placer;
    }

    /** Charges {@code side} (see {@link #chargeSide}) lit on the owner's land in the current raid. */
    public int chargesUsed(Country owner, UUID side) {
        Session s = sessions.get(owner.getId());
        return s != null && s.active ? s.charges.getOrDefault(side, 0) : 0;
    }

    /** Countries with a raid running on their land where {@code side} has lit charges, with how many. */
    public Map<Country, Integer> chargesBy(UUID side) {
        Map<Country, Integer> out = new java.util.LinkedHashMap<>();
        for (Map.Entry<UUID, Session> e : sessions.entrySet()) {
            Integer used = e.getValue().active ? e.getValue().charges.get(side) : null;
            Country owner = used != null ? services.countries.getById(e.getKey()) : null;
            if (owner != null) {
                out.put(owner, used);
            }
        }
        return out;
    }

    /** True while this player's digging is slowed for raiding. */
    public boolean digSlowed(Player player) {
        return dig.slowed(player);
    }

    /** A charge aimed at the owner's land was lit; starts the raid if none is running. */
    public void chargeLit(Country owner, UUID side) {
        Session s = touch(owner);
        s.charges.merge(side, 1, Integer::sum);
    }

    /** True the first time this raid that a charge reaches this container. */
    public boolean crack(Country owner, Block block) {
        Session s = touch(owner);
        return s.cracked.add(key(block));
    }

    private static String key(Block block) {
        return block.getWorld().getName() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    /** The container's key, or the keys of both halves of a double chest. */
    private static List<String> keys(Block container) {
        if (container.getState(false) instanceof Chest chest
                && chest.getInventory().getHolder(false) instanceof DoubleChest both
                && both.getLeftSide(false) instanceof Chest left && both.getRightSide(false) instanceof Chest right) {
            return List.of(key(left.getBlock()), key(right.getBlock()));
        }
        return List.of(key(container));
    }

    /** True when this container's lock was already picked in the current raid. */
    public boolean lockPicked(Country owner, Block container) {
        Session s = sessions.get(owner.getId());
        return s != null && s.active && keys(container).stream().anyMatch(s.picked::contains);
    }

    /** An outsider starts on a container's lock: the raid begins and the owners hear where. */
    public void lockTried(Player raider, Country owner, Block container, boolean hidden) {
        Session s = session(owner);
        if (!s.active) {
            begin(s);
        }
        // The lock warning takes the place of the general one.
        intrusions.computeIfAbsent(owner.getId(), k -> new HashMap<>())
                .computeIfAbsent(raider.getUniqueId(), k -> new Intrusion(System.currentTimeMillis(), 0, false)).alerted = true;
        String cooldown = owner.getId() + ":lock:" + keys(container).get(0);
        long now = System.currentTimeMillis();
        if (alertCooldowns.getOrDefault(cooldown, 0L) > now) {
            return;
        }
        alertCooldowns.put(cooldown, now + LOCK_ALERT_COOLDOWN);
        alertMembers(owner, hidden ? "intrusion-lock-hidden" : "intrusion-lock", "country", owner.getName(),
                "x", String.valueOf(container.getX()), "z", String.valueOf(container.getZ()));
    }

    /** A lock gave way: rating like a broken block. False when it was already picked this raid. */
    public boolean pickLock(Player raider, Country owner, Block container) {
        if (lockPicked(owner, container)) {
            return false;
        }
        Session s = session(owner);
        if (!s.active) {
            begin(s);
        }
        s.picked.addAll(keys(container));
        s.raided = true;
        robbed(raider.getUniqueId(), owner);
        endOwnGrace(raider.getUniqueId());
        loseForRaid(raider.getUniqueId(), owner, s, ratings.settings().blockLoss(), ratings.settings().blockLossCap());
        return true;
    }

    private Session touch(Country owner) {
        Session s = session(owner);
        if (!s.active) {
            begin(s);
        }
        s.lastCharge = System.currentTimeMillis();
        return s;
    }

    /** A breach charge damaged the owner's land; {@code placer} may be null. */
    public void breached(UUID placer, Country owner) {
        breached(placer, owner, 0);
    }

    /** A breach charge damaged the owner's land and cracked {@code cracked} containers on it. */
    public void breached(UUID placer, Country owner, int cracked) {
        Session s = session(owner);
        long now = System.currentTimeMillis();
        if (!s.active) {
            begin(s);
        }
        s.lastBreach = now;
        s.raided = true;
        Country raiderCountry = placer != null ? services.countries.getByPlayer(placer) : null;
        String raider = raiderCountry != null ? raiderCountry.getName() : services.messages.text("raid-lone-raider");
        alertMembers(owner, "intrusion-breach", "country", owner.getName(), "raider", raider);
        if (cracked > 0) {
            for (Player member : online(owner)) {
                services.messages.send(member, "intrusion-breach-cracked", "count", String.valueOf(cracked));
            }
        }
        if (placer != null) {
            endOwnGrace(placer);
            loseForRaid(placer, owner, s, ratings.settings().breachLoss(), 0);
            if (cracked > 0) {
                robbed(placer, owner);
            }
        }
    }

    /** A raider got into a container: a plundering country's next era gets cheaper, unless the victim is far smaller. */
    private void robbed(UUID raider, Country owner) {
        Country own = services.countries.getByPlayer(raider);
        if (own == null || own == owner || RatingMath.smallTarget(owner.getMembers().size(), own.getMembers().size(),
                ratings.settings().smallTargetRatio())) {
            return;
        }
        if (services.paths.plunderRaid(own, owner)) {
            services.eras.checkAuto(own);
        }
    }

    /** A player died on claimed land: rating for defending, or for killing a defender. */
    public void killed(Player victim, Player killer) {
        if (killer == null || killer.equals(victim) || services.battles.at(victim.getLocation()) != null) {
            return;
        }
        UUID ownerId = services.claims.ownerOf(ChunkPos.of(victim.getLocation()));
        Country owner = ownerId != null ? services.countries.getById(ownerId) : null;
        if (owner == null) {
            return;
        }
        RatingSettings r = ratings.settings();
        if (owner.isMember(victim.getUniqueId()) && !owner.isMember(killer.getUniqueId())) {
            loseForRaid(killer.getUniqueId(), owner, session(owner), r.killDefenderLoss(), 0);
        } else if (owner.isMember(killer.getUniqueId()) && !exempt(victim, owner)) {
            ratings.gain(killer.getUniqueId(), r.defendKillGain());
        }
    }

    private void loseForRaid(UUID raider, Country owner, Session s, double base, double cap) {
        if (!ratings.enabled() || base <= 0) {
            return;
        }
        RatingSettings r = ratings.settings();
        Country own = services.countries.getByPlayer(raider);
        double path = r.pathMultiplier(own != null ? own.getPathId() : null);
        boolean small = RatingMath.smallTarget(owner.getMembers().size(), own != null ? own.getMembers().size() : 1,
                r.smallTargetRatio());
        double already = cap > 0 ? s.lost.getOrDefault(raider, 0.0) : 0;
        double terms = services.paths.registry().raiderLossMultiplier(owner);
        double amount = RatingMath.loss(base, path * terms, small, r.smallTargetMultiplier(), already, cap);
        if (amount <= 0) {
            return;
        }
        if (cap > 0) {
            s.lost.merge(raider, amount, Double::sum);
        }
        ratings.lose(raider, amount);
    }

    private void endOwnGrace(UUID raider) {
        if (!settings.graceEndsOnRaid()) {
            return;
        }
        Country own = services.countries.getByPlayer(raider);
        if (own != null && !own.isGraceEnded() && System.currentTimeMillis() < graceUntil(own)) {
            own.setGraceEnded(true);
            services.countries.save();
            for (Player member : online(own)) {
                services.messages.send(member, "raid-grace-lost");
            }
        }
    }

    // ---- the per-second tick ----

    public void tick() {
        if (!settings.enabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        Map<UUID, Integer> defenders = new HashMap<>();
        Map<UUID, List<UUID>> onlineMembers = new HashMap<>();
        Map<UUID, List<Player>> present = new HashMap<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Country own = services.countries.getByPlayer(p.getUniqueId());
            if (own != null) {
                onlineMembers.computeIfAbsent(own.getId(), k -> new ArrayList<>()).add(p.getUniqueId());
                if (p.getGameMode() != GameMode.SPECTATOR && !afk.isAfk(p) && nearOwnLand(p, own)) {
                    defenders.merge(own.getId(), 1, Integer::sum);
                }
            }
            if (p.getGameMode() == GameMode.SPECTATOR || p.hasPermission(BYPASS_PERMISSION)) {
                continue;
            }
            if (services.battles.at(p.getLocation()) != null) {
                // Raid rules rest inside a battle's zone.
                continue;
            }
            UUID ownerId = services.claims.ownerOf(ChunkPos.of(p.getLocation()));
            if (ownerId != null && (own == null || !own.getId().equals(ownerId))) {
                Country owner = services.countries.getById(ownerId);
                if (owner != null && !exempt(p, owner)) {
                    present.computeIfAbsent(ownerId, k -> new ArrayList<>()).add(p);
                }
            }
        }

        for (Country country : services.countries.all()) {
            if (services.claims.claimsOf(country.getId()).isEmpty()) {
                sessions.remove(country.getId());
                continue;
            }
            Session s = session(country);
            s.defenders = defenders.getOrDefault(country.getId(), 0);
            s.defended = s.defenders >= settings.defendersMin();
            if (s.defended) {
                s.openUntil = now + settings.lingerMillis();
            }
            RaidState before = s.state;
            s.state = RaidState.of(now, graceUntil(country), country.getShieldUntil(), s.defended, s.openUntil);
            if (settings.stateNotices() && before != s.state && (before == RaidState.OPEN || s.state == RaidState.OPEN)) {
                for (Player member : online(country)) {
                    services.messages.send(member, s.state == RaidState.OPEN ? "raid-land-open" : "raid-land-closed");
                }
            }
            long breachWindow = Math.max(settings.lingerMillis(), MIN_BREACH_WINDOW);
            boolean active = s.state == RaidState.OPEN || (s.lastBreach > 0 && now - s.lastBreach < breachWindow)
                    || (s.lastCharge > 0 && now - s.lastCharge < MIN_BREACH_WINDOW);
            if (active && !s.active) {
                begin(s);
            }
            if (active) {
                s.defendersSeen.addAll(onlineMembers.getOrDefault(country.getId(), List.of()));
            } else if (s.active) {
                end(country, s, now);
            }
        }
        sessions.keySet().removeIf(id -> services.countries.getById(id) == null);

        updateIntrusions(present, now);
        updateBars(present, now);
        updateDigging(present);
        alertCooldowns.values().removeIf(until -> until < now);
    }

    /**
     * Boss bars while a raid touches a player. Members see one once an intruder has been
     * announced, a breach charge went off or their land was damaged; raiders see one while they
     * stand in land that is open or was just breached.
     */
    private void updateBars(Map<UUID, List<Player>> present, long now) {
        if (!services.plugin.getConfig().getBoolean("raid.alerts.boss-bar", true)) {
            bars.clear();
            return;
        }
        Map<UUID, RaidBars.View> views = new HashMap<>();
        long breachWindow = Math.max(settings.lingerMillis(), MIN_BREACH_WINDOW);
        for (Country country : services.countries.all()) {
            Session s = sessions.get(country.getId());
            if (s == null || !s.active) {
                continue;
            }
            boolean breach = s.lastBreach > 0 && now - s.lastBreach < breachWindow;
            int seen = intruders(country);
            if (seen > 0 || breach || s.raided) {
                var title = services.messages.component(breach ? "raid-bar-breach" : "raid-bar-defend",
                        "intruders", String.valueOf(seen));
                float progress = breach ? 1f - (now - s.lastBreach) / (float) breachWindow : 1f;
                for (Player member : online(country)) {
                    views.put(member.getUniqueId(), new RaidBars.View(title, BossBar.Color.RED, progress));
                }
            }
            List<Player> raiders = present.getOrDefault(country.getId(), List.of());
            if (raiders.isEmpty() || (s.state != RaidState.OPEN && !breach)) {
                continue;
            }
            boolean closing = s.state == RaidState.OPEN && !s.defended;
            long left = Math.max(0, s.openUntil - now);
            float progress = closing && settings.lingerMillis() > 0 ? left / (float) settings.lingerMillis() : 1f;
            int cap = settings.breach().limits().perRaid();
            for (Player raider : raiders) {
                // Each raider's own charges on this land and whether their digging is slowed.
                String extra = "";
                if (settings.breach().enabled() && cap > 0) {
                    extra += services.messages.text("raid-bar-charges", "used",
                            String.valueOf(s.charges.getOrDefault(chargeSide(raider.getUniqueId()), 0)), "cap", String.valueOf(cap));
                }
                if (dig.slowed(raider)) {
                    extra += services.messages.text("raid-bar-slow", "speed", String.valueOf(Math.round(settings.breakSpeed() * 100)));
                }
                var title = services.messages.component(closing ? "raid-bar-raid-closing" : "raid-bar-raid",
                        "country", country.getName(), "time", Durations.format(left), "extra", extra);
                views.putIfAbsent(raider.getUniqueId(), new RaidBars.View(title, BossBar.Color.YELLOW, progress));
            }
        }
        bars.show(views);
    }

    /** Raiders standing on open foreign land dig at {@code break-speed}; everyone else at full speed. */
    private void updateDigging(Map<UUID, List<Player>> present) {
        Set<Player> slow = new HashSet<>();
        if (settings.breakSpeed() < 1.0) {
            for (Map.Entry<UUID, List<Player>> e : present.entrySet()) {
                Session s = sessions.get(e.getKey());
                if (s != null && s.state == RaidState.OPEN) {
                    slow.addAll(e.getValue());
                }
            }
        }
        dig.apply(slow, settings.breakSpeed());
    }

    /** Hides every raid boss bar and restores digging speed, for plugin shutdown. */
    public void shutdown() {
        bars.clear();
        dig.clear();
    }

    private void begin(Session s) {
        s.active = true;
        s.raided = false;
        s.defendersSeen.clear();
        s.lost.clear();
        s.charges.clear();
        s.cracked.clear();
        s.picked.clear();
    }

    private void end(Country country, Session s, long now) {
        s.active = false;
        s.lastBreach = 0;
        s.lastCharge = 0;
        if (!s.raided) {
            return;
        }
        s.raided = false;
        long shield = Math.round(settings.shieldMillis() * ratings.multiplier(country)
                * services.paths.registry().shieldMultiplier(country));
        if (shield > 0) {
            country.setShieldUntil(now + shield);
            services.countries.save();
        }
        if (settings.restoreEnabled()) {
            journal.schedule(country.getId(), now + settings.restoreDelayMillis());
        }
        for (UUID member : s.defendersSeen) {
            if (country.isMember(member)) {
                ratings.gain(member, ratings.settings().defendRaidGain());
            }
        }
        for (Player member : online(country)) {
            services.messages.send(member, "raid-ended", "shield", Durations.format(shield),
                    "restore", settings.restoreEnabled() ? Durations.format(settings.restoreDelayMillis()) : "-");
        }
    }

    private boolean nearOwnLand(Player p, Country own) {
        ChunkPos at = ChunkPos.of(p.getLocation());
        int r = settings.radiusChunks();
        UUID id = own.getId();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (id.equals(services.claims.ownerOf(new ChunkPos(at.world(), at.x() + dx, at.z() + dz)))) {
                    return true;
                }
            }
        }
        return false;
    }

    private Session session(Country country) {
        return sessions.computeIfAbsent(country.getId(), k -> new Session());
    }

    // ---- intrusion alerts ----

    private void updateIntrusions(Map<UUID, List<Player>> present, long now) {
        for (Iterator<Map.Entry<UUID, Map<UUID, Intrusion>>> it = intrusions.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Map<UUID, Intrusion>> entry = it.next();
            Set<UUID> here = new HashSet<>();
            for (Player p : present.getOrDefault(entry.getKey(), List.of())) {
                here.add(p.getUniqueId());
            }
            entry.getValue().keySet().retainAll(here);
            if (entry.getValue().isEmpty()) {
                it.remove();
            }
        }
        for (Map.Entry<UUID, List<Player>> entry : present.entrySet()) {
            Country owner = services.countries.getById(entry.getKey());
            if (owner == null || state(owner).sheltered()) {
                // Nobody can raid it, so a visitor is no news; one who stays until that ends is announced then.
                continue;
            }
            Map<UUID, Intrusion> visits = intrusions.computeIfAbsent(entry.getKey(), k -> new HashMap<>());
            for (Player p : entry.getValue()) {
                Intrusion visit = visits.computeIfAbsent(p.getUniqueId(), k -> {
                    IntrusionStealth.Stealth stealth = stealth(p);
                    return new Intrusion(now, stealth.delaySeconds(), stealth.silent());
                });
                if (!visit.alerted && !visit.silent && now - visit.entered >= visit.delaySeconds * 1000L) {
                    alert(owner, p, visit);
                }
            }
        }
    }

    private void alertEarly(Country owner, Player raider) {
        Map<UUID, Intrusion> visits = intrusions.computeIfAbsent(owner.getId(), k -> new HashMap<>());
        Intrusion visit = visits.computeIfAbsent(raider.getUniqueId(),
                k -> new Intrusion(System.currentTimeMillis(), 0, false));
        if (!visit.alerted) {
            alert(owner, raider, visit);
        }
    }

    private void alert(Country owner, Player intruder, Intrusion visit) {
        visit.alerted = true;
        String key = owner.getId() + ":" + intruder.getUniqueId();
        long now = System.currentTimeMillis();
        Long until = alertCooldowns.get(key);
        if (until != null && until > now) {
            return;
        }
        alertCooldowns.put(key, now + settings.alertCooldownMillis());
        boolean named = (ratings.enabled() && ratings.tier(intruder.getUniqueId()).named())
                || services.paths.registry().standingOf(owner).namedAlerts();
        if (named) {
            alertMembers(owner, "intrusion-alert-named", "country", owner.getName(), "player", intruder.getName());
        } else {
            alertMembers(owner, "intrusion-alert", "country", owner.getName());
        }
    }

    private void alertMembers(Country owner, String key, String... placeholders) {
        for (Player member : online(owner)) {
            services.messages.send(member, key, placeholders);
            String sound = settings.alertSound();
            if (sound != null && !sound.isBlank()) {
                try {
                    member.playSound(net.kyori.adventure.sound.Sound.sound(net.kyori.adventure.key.Key.key(sound),
                            net.kyori.adventure.sound.Sound.Source.MASTER, settings.alertVolume(), 1f));
                } catch (RuntimeException ignored) {
                    // A bad key in config: the message still goes out.
                }
            }
        }
    }

    /** Path stealth of the intruder's country plus every registered provider (the Thief class). */
    private IntrusionStealth.Stealth stealth(Player p) {
        int delay = 0;
        boolean silent = false;
        Country own = services.countries.getByPlayer(p.getUniqueId());
        if (own != null) {
            for (StealthBuff buff : services.paths.active(p, own, StealthBuff.class)) {
                delay += buff.delaySeconds();
            }
        }
        for (RegisteredServiceProvider<IntrusionStealth> reg
                : Bukkit.getServicesManager().getRegistrations(IntrusionStealth.class)) {
            try {
                IntrusionStealth.Stealth s = reg.getProvider().stealth(p);
                if (s != null) {
                    delay += Math.max(0, s.delaySeconds());
                    silent |= s.silent();
                }
            } catch (RuntimeException e) {
                services.plugin.getLogger().warning("Stealth provider from " + reg.getPlugin().getName() + " failed: " + e);
            }
        }
        return new IntrusionStealth.Stealth(delay, silent);
    }

    private List<Player> online(Country country) {
        List<Player> list = new ArrayList<>();
        for (UUID member : country.getMembers()) {
            Player p = Bukkit.getPlayer(member);
            if (p != null) {
                list.add(p);
            }
        }
        return list;
    }

    /** Forgets a disbanded country's raid state and pending restores. */
    public void forget(Country country) {
        sessions.remove(country.getId());
        intrusions.remove(country.getId());
        journal.forget(country.getId());
    }
}
