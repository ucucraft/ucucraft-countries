package com.ucucraft.countries.api;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * Public entry point of the Countries plugin.
 *
 * <p>Obtain an instance through {@link CountriesProvider#get()} or the Bukkit
 * {@code ServicesManager}. Everything returned is read-only.
 */
public interface CountriesAPI {

    Optional<CountryView> getCountry(String name);

    Optional<CountryView> getCountry(UUID countryId);

    Optional<CountryView> getCountryOf(UUID playerId);

    default Optional<CountryView> getCountryOf(Player player) {
        return getCountryOf(player.getUniqueId());
    }

    Collection<CountryView> getCountries();

    /** Country owning the chunk, or empty for wilderness. */
    Optional<CountryView> getCountryAt(ChunkPos pos);

    default Optional<CountryView> getCountryAt(Chunk chunk) {
        return getCountryAt(ChunkPos.of(chunk));
    }

    default Optional<CountryView> getCountryAt(Location location) {
        return getCountryAt(ChunkPos.of(location));
    }

    default boolean isClaimed(ChunkPos pos) {
        return getCountryAt(pos).isPresent();
    }

    /** Total chunks claimed across all countries. */
    int getClaimCount();

    /** Position of an era id from eras.yml in the ladder, or -1 when no era has this id. */
    int eraIndexOf(String eraId);

    /** Display name of an era id from eras.yml as MiniMessage, or null when no era has this id. */
    default String eraDisplayOf(String eraId) {
        return null;
    }

    Relation getRelation(UUID countryA, UUID countryB);

    default Relation getRelation(CountryView a, CountryView b) {
        return getRelation(a.id(), b.id());
    }

    /** True when the chunk is wilderness or owned by the player's own country. */
    boolean canBuild(UUID playerId, ChunkPos pos);

    default boolean canBuild(Player player, Location location) {
        return canBuild(player.getUniqueId(), ChunkPos.of(location));
    }

    /** The player's social rating, from 0 to the configured maximum. */
    double getRating(UUID playerId);

    /** Id of the player's rating tier, such as {@code neutral} or {@code hostile}. */
    String getRatingTier(UUID playerId);

    /**
     * Colour of the player's rating tier, as written in config.yml: a colour name such as
     * {@code dark_red} or a {@code #hex} value. Null in builds before this method.
     */
    default String getRatingColor(UUID playerId) {
        return null;
    }

    /** The country's rating: the average of its members'. 0 for an unknown country. */
    double getCountryRating(UUID countryId);

    /**
     * Colour of the country's rating tier, as {@link #getRatingColor} gives a player's. Null for an
     * unknown country, with ratings off, and in builds before this method.
     */
    default String getCountryRatingColor(UUID countryId) {
        return null;
    }

    /** Raid state of the country's land: {@code open}, {@code closed}, {@code grace} or {@code shield}. */
    String getRaidState(UUID countryId);

    /** Whether Countries counts this player as away from the keyboard. */
    boolean isAfk(Player player);

    /** Arranging battles from another plugin; null in builds before battles. */
    default BattleService battles() {
        return null;
    }

    /** Picking locks on other countries' land; null in builds before it. */
    default LockService locks() {
        return null;
    }

    /** True when the raid rules let this player raid the country that owns this spot right now. */
    default boolean isOpenFor(Player player, Location location) {
        return false;
    }

    /** True inside the zone of a battle being fought now, where raid rules rest. */
    default boolean isBattleZone(Location location) {
        return false;
    }

    /**
     * Degrees Celsius the weather this player feels moves towards mild, from their country's
     * shrine relics (Hearth Ember, Sun Urn) where their scope holds, usually in the country's own
     * claims. 0 for none, and in builds before relics.
     */
    default double temper(Player player) {
        return 0;
    }

    /**
     * The chance a plant from a kindred climate grows at this spot, set by the shrine of the
     * country that owns the chunk (Seed Reliquary); 0 when no relic sets it, so the caller keeps
     * its own chance.
     */
    default double kindredGrowth(Location location) {
        return 0;
    }
}
