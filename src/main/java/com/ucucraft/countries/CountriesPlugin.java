package com.ucucraft.countries;

import com.ucucraft.countries.config.ConfigText;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import com.ucucraft.countries.api.CountriesAPI;
import com.ucucraft.countries.api.impl.CountriesAPIImpl;
import com.ucucraft.countries.claim.ClaimManager;
import com.ucucraft.countries.claim.ClaimProtectionListener;
import com.ucucraft.countries.claim.ClaimStorage;
import com.ucucraft.countries.command.AcceptCommand;
import com.ucucraft.countries.command.CountryCommand;
import com.ucucraft.countries.command.PathCommand;
import com.ucucraft.countries.api.ShipEraAccess;
import com.ucucraft.countries.era.BlockShipsGate;
import com.ucucraft.countries.config.Messages;
import com.ucucraft.countries.config.PluginConfig;
import com.ucucraft.countries.era.EraGateListener;
import com.ucucraft.countries.hook.CountryPlaceholders;
import com.ucucraft.countries.hook.DynmapHook;
import com.ucucraft.countries.era.EraManager;
import com.ucucraft.countries.era.EraRegistry;
import com.ucucraft.countries.manager.CountryManager;
import com.ucucraft.countries.manager.DiplomacyManager;
import com.ucucraft.countries.manager.InviteManager;
import com.ucucraft.countries.menu.Menus;
import com.ucucraft.countries.path.PathBuffTask;
import com.ucucraft.countries.path.PathCombatListener;
import com.ucucraft.countries.path.PathDropListener;
import com.ucucraft.countries.path.PathManager;
import com.ucucraft.countries.path.PathRegistry;
import com.ucucraft.countries.raid.AfkTracker;
import com.ucucraft.countries.raid.BreachCharge;
import com.ucucraft.countries.raid.RaidManager;
import com.ucucraft.countries.raid.RaidSettings;
import com.ucucraft.countries.raid.RestoreJournal;
import com.ucucraft.countries.rank.RankRegistry;
import com.ucucraft.countries.rating.RatingManager;
import com.ucucraft.countries.rating.RatingSettings;
import com.ucucraft.countries.storage.CountryStorage;
import com.ucucraft.countries.title.TitleIntegration;
import com.ucucraft.countries.vault.VaultManager;
import com.ucucraft.countries.vault.VaultStorage;

public final class CountriesPlugin extends JavaPlugin {

    private CountryManager countries;
    private InviteManager invites;
    private DiplomacyManager diplomacy;
    private VaultManager vaults;
    private ClaimManager claims;
    private CountryPlaceholders placeholders;
    private DynmapHook dynmap;
    private Runnable detachTitles;
    private Menus menus;
    private RatingManager ratings;
    private RestoreJournal journal;
    private BreachCharge breach;
    private com.ucucraft.countries.raid.RaidManager raids;
    private com.ucucraft.countries.battle.BattleManager battles;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        // Add keys introduced by newer versions to an existing config.yml. copyDefaults only
        // materialises them on save, so read the merged file back before anything uses it.
        getConfig().options().copyDefaults(true);
        migrateNameRules();
        saveConfig();
        reloadConfig();
        migrateRanks();

        PluginConfig config = new PluginConfig(this);
        Messages messages = new Messages(this);
        messages.load(config.language());
        Messages eraMessages = new Messages(this, "lang/eras");
        eraMessages.load(config.language());
        Messages pathMessages = new Messages(this, "lang/paths");
        pathMessages.load(config.language());

        vaults = new VaultManager(config, new VaultStorage(this));
        vaults.load();

        PathRegistry pathRegistry = new PathRegistry(this);
        EraRegistry registry = new EraRegistry(this, vaults, pathRegistry);
        registry.load();
        pathRegistry.load(registry);

        countries = new CountryManager(config, new CountryStorage(this, registry));
        countries.load();
        invites = new InviteManager(config);
        diplomacy = new DiplomacyManager(config);

        claims = new ClaimManager(config, new ClaimStorage(this), registry, pathRegistry);
        claims.load();

        com.ucucraft.countries.relic.RelicManager relics = new com.ucucraft.countries.relic.RelicManager(this, claims);
        relics.load(registry);
        pathRegistry.setExtra(relics::buffs);
        pathRegistry.setAdded(relics::fromRelic);

        RankRegistry ranks = new RankRegistry();
        ranks.load(getConfig(), getLogger());

        EraManager eras = new EraManager(registry, countries, eraMessages);
        PathManager paths = new PathManager(pathRegistry, countries, claims, pathMessages);
        int reset = paths.applyRevision();
        if (reset > 0) {
            getLogger().info("The path trees changed: " + reset + " countries got their path points back and may choose a path again");
        }
        eras.setPaths(paths);

        Services services = new Services(this, config, messages, eraMessages, pathMessages,
                countries, invites, diplomacy, eras, paths, vaults, claims, ranks);
        services.buildings = new com.ucucraft.countries.era.building.BuildingService(services);
        services.alliances = new com.ucucraft.countries.alliance.AllianceManager(this, config, countries, claims);
        services.alliances.load();

        ratings = new RatingManager(this, messages, RatingSettings.parse(getConfig(), getLogger()));
        ratings.load();
        countries.onTreaty(ratings::treaty);
        paths.setRatings(ratings);
        diplomacy.offerSeconds(id -> {
            com.ucucraft.countries.model.Country c = countries.getById(id);
            return c != null && c.hasPath() ? pathRegistry.offerSeconds(c) : 0;
        });
        ratings.standing(uuid -> {
            com.ucucraft.countries.model.Country own = countries.getByPlayer(uuid);
            return own != null && own.hasPath() ? pathRegistry.standingOf(own) : PathRegistry.Standing.NONE;
        });
        RaidSettings raidSettings = RaidSettings.parse(getConfig(), getLogger());
        AfkTracker afk = new AfkTracker(getLogger(), raidSettings.afkMillis(), raidSettings.afkHooks());
        journal = new RestoreJournal(this);
        journal.load();
        journal.scheduleAll(System.currentTimeMillis() + raidSettings.restoreDelayMillis());
        services.ratings = ratings;
        services.relics = relics;
        services.raids = new RaidManager(services, raidSettings, afk, ratings, journal);
        raids = services.raids;
        paths.setRaidCheck(services.raids::raidUnderWay);
        services.breach = new BreachCharge(services);
        services.breach.registerRecipe();
        breach = services.breach;
        services.battles = new com.ucucraft.countries.battle.BattleManager(services,
                com.ucucraft.countries.battle.BattleSettings.parse(getConfig(), getLogger()));
        services.battles.load();
        battles = services.battles;
        claims.setHeld(battles::holds);
        services.serverLand = com.ucucraft.countries.claim.ServerLand.parse(getConfig().getConfigurationSection("server-land"),
                getServer().getWorlds().getFirst().getName(), getLogger());
        claims.setReserved(services.serverLand::holds);
        getServer().getPluginManager().registerEvents(new com.ucucraft.countries.claim.ServerLandListener(services), this);
        services.eras.setBattleHooks(battles.spoils()::sealed, battles.spoils()::eraPaid);
        getServer().getPluginManager().registerEvents(afk, this);
        getServer().getPluginManager().registerEvents(services.breach, this);
        getServer().getPluginManager().registerEvents(new com.ucucraft.countries.battle.BattleListener(services), this);
        getServer().getPluginManager().registerEvents(services.battles.spoils().menu(), this);
        RaidManager raids = services.raids;
        getServer().getScheduler().runTaskTimer(this, raids::tick, 20L, 20L);
        getServer().getScheduler().runTaskTimer(this, services.battles::tick, 20L, 10L);
        getServer().getScheduler().runTaskTimer(this, services.battles::saveRunning, 1200L, 1200L);
        getServer().getScheduler().runTaskTimer(this, () -> journal.tick(raids.settings().restorePerTick()), 40L, 1L);
        getServer().getScheduler().runTaskTimer(this, () -> {
            ratings.save();
            journal.save();
            services.breach.counts().save();
        }, 6000L, 6000L);

        getServer().getServicesManager().register(CountriesAPI.class,
                new CountriesAPIImpl(services), this, ServicePriority.Normal);

        if (config.placeholdersEnabled() && getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            placeholders = new CountryPlaceholders(services);
            placeholders.register();
        }

        BlockShipsGate shipGate = new BlockShipsGate(services);
        getServer().getServicesManager().register(ShipEraAccess.class, shipGate, this, ServicePriority.Normal);
        getServer().getPluginManager().registerEvents(shipGate, this);
        getServer().getPluginManager().registerEvents(new EraGateListener(services), this);
        services.protection = new ClaimProtectionListener(services);
        getServer().getPluginManager().registerEvents(services.protection, this);

        if (paths.enabled()) {
            getServer().getPluginManager().registerEvents(new PathCombatListener(paths, countries), this);
            getServer().getPluginManager().registerEvents(new PathDropListener(paths, countries), this);
            getServer().getPluginManager().registerEvents(new com.ucucraft.countries.path.PathEventListener(paths, countries, pathMessages), this);
            var perks = new com.ucucraft.countries.path.PathPerkListener(this, paths, countries, claims, pathMessages);
            getServer().getPluginManager().registerEvents(perks, this);
            getServer().getScheduler().runTaskTimer(this, perks, 40L, 40L);
            long buffInterval = pathRegistry.effectIntervalTicks();
            getServer().getScheduler().runTaskTimer(this,
                    new PathBuffTask(this, paths, countries), buffInterval, buffInterval);
        }

        getServer().getPluginManager().registerEvents(new com.ucucraft.countries.land.CountryItemListener(services), this);

        if (getConfig().getBoolean("crown.enabled", true)) {
            var crown = new com.ucucraft.countries.crown.CrownManager(services, getConfig().getConfigurationSection("crown"));
            getServer().getPluginManager().registerEvents(crown, this);
            getServer().getScheduler().runTaskTimer(this, crown, 20L, 20L);
        }

        if (getServer().getPluginManager().isPluginEnabled("Titles")) {
            detachTitles = java.util.ServiceLoader.load(TitleIntegration.class, getClass().getClassLoader())
                    .findFirst().map(adapter -> adapter.register(services)).orElse(null);
        }
        if (detachTitles == null) {
            com.ucucraft.countries.title.LandTitles titles = new com.ucucraft.countries.title.LandTitles(services);
            getServer().getPluginManager().registerEvents(titles, this);
            getServer().getScheduler().runTaskTimer(this, titles, 40L, 10L);
        }

        CountryCommand countryCommand = new CountryCommand(services);
        menus = new Menus(services, countryCommand);
        services.menus = menus;
        getServer().getServicesManager().register(com.ucucraft.ui.paper.MenuHost.class, menus, this, ServicePriority.Normal);
        bind("country", countryCommand);
        bind("accept", new AcceptCommand(services));
        bind("path", new PathCommand(services));

        getServer().getScheduler().runTaskTimer(this, () -> eras.tickActivity(getServer().getOnlinePlayers()), 1200L, 1200L);
        getServer().getScheduler().runTaskTimer(this, () -> startDueWars(services), 200L, 200L);

        long sweep = Math.max(1L, config.inviteSweepSeconds()) * 20L;
        getServer().getScheduler().runTaskTimer(this, () -> {
            invites.sweep();
            diplomacy.sweep();
        }, sweep, sweep);

        if (config.dynmapEnabled()) {
            DynmapHook hook = new DynmapHook(services);
            if (hook.enable()) {
                dynmap = hook;
                long dynmapInterval = Math.max(5L, config.dynmapUpdateIntervalSeconds()) * 20L;
                getServer().getScheduler().runTaskTimer(this, hook::update, 20L, dynmapInterval);
            } else {
                getLogger().info("Dynmap not found; skipping map integration.");
            }
        }
    }

    /**
     * Configs written before Ukrainian names were allowed hold the old ASCII pattern and the
     * 24-character limit explicitly, so copyDefaults never replaces them. Move those untouched
     * old defaults to the new ones; anything an admin customised stays as it is.
     */
    private void migrateNameRules() {
        if ("^[A-Za-z0-9_ ]+$".equals(getConfig().getString("country.name-pattern"))) {
            getConfig().set("country.name-pattern", PluginConfig.DEFAULT_NAME_PATTERN);
        }
        if (getConfig().getInt("country.name-max-length") == 24) {
            getConfig().set("country.name-max-length", PluginConfig.DEFAULT_NAME_MAX_LENGTH);
        }
    }

    /** Wars whose notice ran out start now. */
    private void startDueWars(Services services) {
        long now = System.currentTimeMillis();
        for (com.ucucraft.countries.model.Country a : new java.util.ArrayList<>(services.countries.all())) {
            for (java.util.Map.Entry<java.util.UUID, Long> pending : new java.util.ArrayList<>(a.getPendingWars().entrySet())) {
                com.ucucraft.countries.model.Country b = services.countries.getById(pending.getKey());
                if (b == null) {
                    a.getPendingWars().remove(pending.getKey());
                    continue;
                }
                if (pending.getValue() > now || a.getId().compareTo(b.getId()) > 0 && b.getPendingWars().containsKey(a.getId())) {
                    continue;
                }
                if (a.isAllied(b.getId())) {
                    services.countries.unally(a, b);
                }
                services.countries.declareWar(a, b);
                services.messages.broadcast("announce-war-started", "a", a.getName(), "b", b.getName());
            }
        }
    }

    @Override
    public void onDisable() {
        if (raids != null) {
            raids.shutdown();
        }
        if (battles != null) {
            battles.shutdown();
        }
        if (menus != null) {
            menus.shutdown();
        }
        if (placeholders != null) {
            placeholders.unregister();
        }
        if (dynmap != null) {
            dynmap.disable();
        }
        if (detachTitles != null) {
            detachTitles.run();
        }
        getServer().getServicesManager().unregisterAll(this);
        if (countries != null) {
            countries.save();
        }
        if (vaults != null) {
            vaults.save();
        }
        if (claims != null) {
            claims.save();
        }
        if (breach != null) {
            breach.unregisterRecipe();
            breach.counts().save();
        }
        if (ratings != null) {
            ratings.save();
        }
        if (journal != null) {
            journal.save();
        }
        if (invites != null) {
            invites.clear();
        }
        if (diplomacy != null) {
            diplomacy.clear();
        }
    }

    /** The top rank was called king before; servers keep their config, so rename it once. */
    private void migrateRanks() {
        java.util.List<java.util.Map<?, ?>> ranks = getConfig().getMapList("ranks");
        if (ranks.isEmpty() || !"king".equalsIgnoreCase(String.valueOf(ranks.getFirst().get("id")))) {
            return;
        }
        java.util.List<java.util.Map<String, Object>> renamed = new java.util.ArrayList<>();
        for (java.util.Map<?, ?> rank : ranks) {
            java.util.Map<String, Object> copy = new java.util.LinkedHashMap<>();
            rank.forEach((k, v) -> copy.put(String.valueOf(k), v));
            renamed.add(copy);
        }
        renamed.getFirst().put("id", "leader");
        Object display = renamed.getFirst().get("display");
        if (display instanceof String text) {
            renamed.getFirst().put("display", text.replace("King", "Leader").replace("king", "leader"));
        }
        getConfig().set("ranks", renamed);
        saveConfig();
        getLogger().info("Renamed the top rank from king to leader in config.yml.");
    }

    private void bind(String name, TabExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command != null) {
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        } else {
            getLogger().warning("Command '" + name + "' is missing from plugin.yml");
        }
    }
}
