package com.ucucraft.countries.api.impl;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.BattleService;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.api.CountriesAPI;
import com.ucucraft.countries.api.CountryView;
import com.ucucraft.countries.api.Relation;
import com.ucucraft.countries.model.Country;

public final class CountriesAPIImpl implements CountriesAPI {

    private final Services services;
    private final BattleService battles;
    private final LockServiceImpl locks;

    public CountriesAPIImpl(Services services) {
        this.services = services;
        this.battles = new BattleServiceImpl(services);
        this.locks = new LockServiceImpl(services);
    }

    private Optional<CountryView> wrap(Country country) {
        return country == null ? Optional.empty() : Optional.of(new CountryViewImpl(services, country));
    }

    @Override
    public Optional<CountryView> getCountry(String name) {
        return wrap(services.countries.getByName(name));
    }

    @Override
    public Optional<CountryView> getCountry(UUID countryId) {
        return wrap(services.countries.getById(countryId));
    }

    @Override
    public Optional<CountryView> getCountryOf(UUID playerId) {
        return wrap(services.countries.getByPlayer(playerId));
    }

    @Override
    public Collection<CountryView> getCountries() {
        List<CountryView> views = new ArrayList<>();
        for (Country country : services.countries.allSorted()) {
            views.add(new CountryViewImpl(services, country));
        }
        return views;
    }

    @Override
    public Optional<CountryView> getCountryAt(ChunkPos pos) {
        UUID owner = services.claims.ownerOf(pos);
        return owner == null ? Optional.empty() : getCountry(owner);
    }

    @Override
    public int getClaimCount() {
        return services.claims.total();
    }

    @Override
    public int eraIndexOf(String eraId) {
        var era = eraId == null ? null : services.eras.registry().byId(eraId);
        return era == null ? -1 : era.getIndex();
    }

    @Override
    public String eraDisplayOf(String eraId) {
        var era = eraId == null ? null : services.eras.registry().byId(eraId);
        return era == null ? null : era.getDisplay();
    }

    @Override
    public Relation getRelation(UUID countryA, UUID countryB) {
        if (countryA.equals(countryB)) {
            return Relation.SELF;
        }
        Country a = services.countries.getById(countryA);
        if (a == null) {
            return Relation.NEUTRAL;
        }
        if (a.isAtWar(countryB)) {
            return Relation.WAR;
        }
        return a.isAllied(countryB) ? Relation.ALLY : Relation.NEUTRAL;
    }

    @Override
    public boolean canBuild(UUID playerId, ChunkPos pos) {
        UUID owner = services.claims.ownerOf(pos);
        Country country = services.countries.getByPlayer(playerId);
        if (owner == null) {
            var alliance = services.alliances.byId(services.claims.allianceOf(pos));
            return alliance == null || (country != null && alliance.isMember(country.getId()));
        }
        if (country == null) {
            return false;
        }
        if (country.getId().equals(owner)) {
            return true;
        }
        Country landOwner = services.countries.getById(owner);
        return landOwner != null && landOwner.isAllied(country.getId())
                && com.ucucraft.countries.claim.AllyAccess.of(landOwner, country.getId(),
                        services.config.allianceDefaultAccess()).permits(com.ucucraft.countries.raid.RaidAction.PLACE);
    }

    @Override
    public double getRating(UUID playerId) {
        return services.ratings.get(playerId);
    }

    @Override
    public String getRatingTier(UUID playerId) {
        return services.ratings.tier(playerId).id();
    }

    @Override
    public String getRatingColor(UUID playerId) {
        return services.ratings.tier(playerId).color();
    }

    @Override
    public double getCountryRating(UUID countryId) {
        Country country = services.countries.getById(countryId);
        return country != null ? services.ratings.country(country) : 0;
    }

    @Override
    public String getCountryRatingColor(UUID countryId) {
        Country country = services.countries.getById(countryId);
        return country != null && services.ratings.enabled() ? services.ratings.countryTier(country).color() : null;
    }

    @Override
    public double temper(org.bukkit.entity.Player player) {
        Country country = services.countries.getByPlayer(player.getUniqueId());
        if (country == null || !country.hasRelics()) {
            return 0;
        }
        double degrees = 0;
        for (var buff : services.paths.active(player, country, com.ucucraft.countries.path.buff.TemperBuff.class)) {
            degrees += buff.degrees();
        }
        return degrees;
    }

    @Override
    public double kindredGrowth(org.bukkit.Location location) {
        UUID owner = services.claims.ownerOf(ChunkPos.of(location));
        Country country = owner == null ? null : services.countries.getById(owner);
        if (country == null || !country.hasRelics()) {
            return 0;
        }
        double chance = 0;
        for (var buff : services.paths.registry().buffs(country, com.ucucraft.countries.path.buff.GrowthBuff.class)) {
            chance = Math.max(chance, buff.kindredChance());
        }
        return chance;
    }

    @Override
    public String getRaidState(UUID countryId) {
        Country country = services.countries.getById(countryId);
        return country != null ? services.raids.state(country).id() : "closed";
    }

    @Override
    public BattleService battles() {
        return battles;
    }

    @Override
    public com.ucucraft.countries.api.LockService locks() {
        return locks;
    }

    @Override
    public boolean isOpenFor(org.bukkit.entity.Player player, org.bukkit.Location location) {
        return locks.open(player, location.getBlock());
    }

    @Override
    public boolean isBattleZone(org.bukkit.Location location) {
        return services.battles != null && services.battles.at(location) != null;
    }

    @Override
    public boolean isAfk(org.bukkit.entity.Player player) {
        return services.raids.afk().isAfk(player);
    }
}
