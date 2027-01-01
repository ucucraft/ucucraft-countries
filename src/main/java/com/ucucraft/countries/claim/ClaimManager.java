package com.ucucraft.countries.claim;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.config.PluginConfig;
import com.ucucraft.countries.era.Era;
import com.ucucraft.countries.era.EraRegistry;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.path.PathRegistry;

/**
 * Who owns which chunk. Country land is the homeland plus any outposts (clusters that don't touch
 * the homeland, with an allowance of their own). Alliance land is kept apart: {@link #ownerOf}
 * only ever names countries, and {@link #allianceOf} names the alliance holding common land.
 */
public final class ClaimManager {

    public enum Result { OK, WORLD_DISABLED, ALREADY_OWNED, TAKEN, LIMIT_REACHED, NOT_ADJACENT, WILDERNESS, NOT_OWNER,
        OUTPOSTS_LOCKED, OUTPOSTS_FULL, OUTPOST_LIMIT, OUTPOST_TOO_CLOSE, ALLIANCE_TOO_SMALL, ALLIANCE_LIMIT,
        ALLIANCE_NOT_ADJACENT, ALLIANCE_LAND_OFF, WOULD_SPLIT, HELD_BY_BATTLE }

    private final PluginConfig config;
    private final ClaimStorage storage;
    private final EraRegistry eras;
    private final PathRegistry paths;
    private final Map<ChunkPos, UUID> owners = new HashMap<>();
    private final Map<UUID, Set<ChunkPos>> byCountry = new LinkedHashMap<>();
    private final Map<UUID, Set<ChunkPos>> outposts = new LinkedHashMap<>();
    private final Map<ChunkPos, UUID> allianceOwners = new HashMap<>();
    private final Map<UUID, Set<ChunkPos>> byAlliance = new LinkedHashMap<>();
    /** Chunks a battle holds: they can't be claimed or released until it is over. */
    private java.util.function.Predicate<ChunkPos> held = pos -> false;
    private java.util.function.Predicate<ChunkPos> reserved = pos -> false;

    public ClaimManager(PluginConfig config, ClaimStorage storage, EraRegistry eras, PathRegistry paths) {
        this.config = config;
        this.storage = storage;
        this.eras = eras;
        this.paths = paths;
    }

    /** Land no country or alliance may claim: the server's own. */
    public void setReserved(java.util.function.Predicate<ChunkPos> reserved) {
        this.reserved = reserved;
    }

    public void setHeld(java.util.function.Predicate<ChunkPos> held) {
        this.held = held;
    }

    public void load() {
        owners.clear();
        byCountry.clear();
        outposts.clear();
        allianceOwners.clear();
        byAlliance.clear();
        ClaimStorage.Data data = storage.loadAll();
        for (Map.Entry<UUID, Set<ChunkPos>> entry : data.countries().entrySet()) {
            byCountry.put(entry.getKey(), entry.getValue());
            for (ChunkPos pos : entry.getValue()) {
                owners.put(pos, entry.getKey());
            }
        }
        for (Map.Entry<UUID, Set<ChunkPos>> entry : data.outposts().entrySet()) {
            Set<ChunkPos> own = byCountry.getOrDefault(entry.getKey(), Set.of());
            Set<ChunkPos> kept = new LinkedHashSet<>(entry.getValue());
            kept.retainAll(own);
            if (!kept.isEmpty()) {
                outposts.put(entry.getKey(), kept);
            }
        }
        for (Map.Entry<UUID, Set<ChunkPos>> entry : data.alliances().entrySet()) {
            Set<ChunkPos> land = new LinkedHashSet<>();
            for (ChunkPos pos : entry.getValue()) {
                if (!owners.containsKey(pos)) {
                    land.add(pos);
                    allianceOwners.put(pos, entry.getKey());
                }
            }
            if (!land.isEmpty()) {
                byAlliance.put(entry.getKey(), land);
            }
        }
    }

    public void save() {
        storage.saveAll(new ClaimStorage.Data(byCountry, outposts, byAlliance));
    }

    /** The country owning the chunk, or null (wilderness or alliance land). */
    public UUID ownerOf(ChunkPos pos) {
        return owners.get(pos);
    }

    /** The alliance holding the chunk as common land, or null. */
    public UUID allianceOf(ChunkPos pos) {
        return allianceOwners.get(pos);
    }

    /** Every chunk of the country, homeland and outposts. */
    public Set<ChunkPos> claimsOf(UUID countryId) {
        return Collections.unmodifiableSet(byCountry.getOrDefault(countryId, Set.of()));
    }

    public Set<ChunkPos> outpostsOf(UUID countryId) {
        return Collections.unmodifiableSet(outposts.getOrDefault(countryId, Set.of()));
    }

    public boolean isOutpost(UUID countryId, ChunkPos pos) {
        return outposts.getOrDefault(countryId, Set.of()).contains(pos);
    }

    public Set<ChunkPos> allianceClaims(UUID allianceId) {
        return Collections.unmodifiableSet(byAlliance.getOrDefault(allianceId, Set.of()));
    }

    /** Homeland chunks: what the main allowance ({@link #limit}) counts. */
    public int count(UUID countryId) {
        return byCountry.getOrDefault(countryId, Set.of()).size() - outposts.getOrDefault(countryId, Set.of()).size();
    }

    public int outpostChunks(UUID countryId) {
        return outposts.getOrDefault(countryId, Set.of()).size();
    }

    /** How many separate outposts the country holds. */
    public int outpostCount(UUID countryId) {
        return Outposts.clusters(outposts.getOrDefault(countryId, Set.of()));
    }

    public int total() {
        return owners.size() + allianceOwners.size();
    }

    /** Chunk allowance of the homeland; {@link Integer#MAX_VALUE} when unlimited. */
    public int limit(Country country) {
        Era era = eras.byIndex(country.getEraIndex());
        int base;
        int perPlayer;

        if (era != null && era.getBaseChunkLimit() >= 0) {
            base = era.getBaseChunkLimit();
            perPlayer = era.getAdditionalChunksPerPlayer();
        } else {
            base = config.claimBaseLimit();
            if (base <= 0) {
                return Integer.MAX_VALUE;
            }
            perPlayer = config.claimPerEraBonus();
        }

        if (base <= 0) {
            return Integer.MAX_VALUE;
        }

        return base + memberChunks(perPlayer, country.getMembers().size(), config.claimFullMembers())
                + country.getBorderStones() * config.borderStoneChunks() + paths.claimBonus(country);
    }

    /** Members past {@code full} bring one chunk less each, but never less than one. */
    static int memberChunks(int perPlayer, int members, int full) {
        int first = Math.min(members, full);
        return perPlayer * first + Math.min(perPlayer, Math.max(1, perPlayer - 1)) * (members - first);
    }

    /** {outposts allowed, chunks they may share} at the country's era; zeros before the first listed era. */
    public int[] outpostLimits(Country country) {
        int[] best = {0, 0};
        if (!config.outpostsEnabled()) {
            return best;
        }
        int bestIndex = -1;
        for (Map.Entry<String, int[]> entry : config.outpostsByEra().entrySet()) {
            Era era = eras.byId(entry.getKey());
            if (era != null && era.getIndex() <= country.getEraIndex() && era.getIndex() > bestIndex) {
                bestIndex = era.getIndex();
                best = entry.getValue();
            }
        }
        return best;
    }

    /** The first era that allows an outpost, or null when none does. */
    public Era firstOutpostEra() {
        Era first = null;
        for (Map.Entry<String, int[]> entry : config.outpostsByEra().entrySet()) {
            Era era = eras.byId(entry.getKey());
            if (era != null && entry.getValue()[0] > 0 && (first == null || era.getIndex() < first.getIndex())) {
                first = era;
            }
        }
        return first;
    }

    /** What a claim at pos would be for the country: homeland, a grown outpost, or a new one. */
    public Outposts.Kind kindOf(Country country, ChunkPos pos) {
        Set<ChunkPos> outs = outposts.getOrDefault(country.getId(), Set.of());
        return Outposts.classify(pos, homeOf(country.getId()), outs);
    }

    public Result claim(Country country, ChunkPos pos) {
        if (config.claimDisabledWorlds().contains(pos.world())) {
            return Result.WORLD_DISABLED;
        }
        UUID owner = owners.get(pos);
        if (country.getId().equals(owner)) {
            return Result.ALREADY_OWNED;
        }
        if (owner != null || allianceOwners.containsKey(pos) || reserved.test(pos)) {
            return Result.TAKEN;
        }
        if (held.test(pos)) {
            return Result.HELD_BY_BATTLE;
        }
        Outposts.Kind kind = config.claimRequireAdjacent() ? kindOf(country, pos) : Outposts.Kind.HOME;
        if (kind == Outposts.Kind.HOME) {
            if (count(country.getId()) >= limit(country)) {
                return Result.LIMIT_REACHED;
            }
        } else {
            int[] limits = outpostLimits(country);
            if (limits[0] <= 0) {
                return config.outpostsEnabled() && firstOutpostEra() != null ? Result.OUTPOSTS_LOCKED : Result.NOT_ADJACENT;
            }
            if (outpostChunks(country.getId()) >= limits[1]) {
                return Result.OUTPOST_LIMIT;
            }
            if (kind == Outposts.Kind.NEW_OUTPOST) {
                if (outpostCount(country.getId()) >= limits[0]) {
                    return Result.OUTPOSTS_FULL;
                }
                if (Outposts.distance(pos, homeOf(country.getId())) < config.outpostMinDistance()) {
                    return Result.OUTPOST_TOO_CLOSE;
                }
            }
            outposts.computeIfAbsent(country.getId(), id -> new LinkedHashSet<>()).add(pos);
        }
        byCountry.computeIfAbsent(country.getId(), id -> new LinkedHashSet<>()).add(pos);
        owners.put(pos, country.getId());
        save();
        return Result.OK;
    }

    /** The country's land without its outposts. */
    private Set<ChunkPos> homeOf(UUID countryId) {
        Set<ChunkPos> home = new HashSet<>(byCountry.getOrDefault(countryId, Set.of()));
        home.removeAll(outposts.getOrDefault(countryId, Set.of()));
        return home;
    }

    /**
     * Releases a chunk, unless that would cut the homeland or an outpost in two: claims have to
     * touch land the country owns, so releasing must not leave pieces apart either.
     */
    public Result unclaim(Country country, ChunkPos pos) {
        UUID owner = owners.get(pos);
        if (owner == null) {
            return Result.WILDERNESS;
        }
        if (!owner.equals(country.getId())) {
            return Result.NOT_OWNER;
        }
        if (held.test(pos)) {
            return Result.HELD_BY_BATTLE;
        }
        if (config.claimRequireAdjacent()) {
            Set<ChunkPos> part = isOutpost(country.getId(), pos) ? outpostsOf(country.getId()) : homeOf(country.getId());
            if (Outposts.splits(part, pos)) {
                return Result.WOULD_SPLIT;
            }
        }
        owners.remove(pos);
        Set<ChunkPos> own = byCountry.get(country.getId());
        if (own != null) {
            own.remove(pos);
            if (own.isEmpty()) {
                byCountry.remove(country.getId());
            }
        }
        Set<ChunkPos> outs = outposts.get(country.getId());
        if (outs != null) {
            outs.remove(pos);
            if (outs.isEmpty()) {
                outposts.remove(country.getId());
            }
        }
        save();
        return Result.OK;
    }

    /** What a move came to; {@code at} is the chunk in the way, when one is. */
    public record Move(Result result, ChunkPos at, int chunks) {
    }

    /** Carries the homeland, in the same shape, to where its middle chunk is center. With {@code dry} it only checks. */
    public Move moveHome(Country country, ChunkPos center, boolean dry) {
        UUID id = country.getId();
        Set<ChunkPos> home = homeOf(id);
        if (home.isEmpty()) {
            return new Move(Result.WILDERNESS, center, 0);
        }
        if (config.claimDisabledWorlds().contains(center.world())) {
            return new Move(Result.WORLD_DISABLED, center, 0);
        }
        for (ChunkPos pos : home) {
            if (held.test(pos)) {
                return new Move(Result.HELD_BY_BATTLE, pos, 0);
            }
        }
        Set<ChunkPos> target = Outposts.shifted(home, center);
        if (target.equals(home)) {
            return new Move(Result.ALREADY_OWNED, center, 0);
        }
        for (ChunkPos pos : target) {
            UUID owner = owners.get(pos);
            if (allianceOwners.containsKey(pos) || reserved.test(pos) || owner != null && !home.contains(pos)) {
                return new Move(Result.TAKEN, pos, 0);
            }
            if (held.test(pos)) {
                return new Move(Result.HELD_BY_BATTLE, pos, 0);
            }
            if (Outposts.distance(pos, outpostsOf(id)) < config.outpostMinDistance()) {
                return new Move(Result.OUTPOST_TOO_CLOSE, pos, 0);
            }
        }
        if (!dry) {
            Set<ChunkPos> own = byCountry.get(id);
            own.removeAll(home);
            owners.keySet().removeAll(home);
            own.addAll(target);
            for (ChunkPos pos : target) {
                owners.put(pos, id);
            }
            save();
        }
        return new Move(Result.OK, center, target.size());
    }

    public void releaseAll(Country country) {
        Set<ChunkPos> own = byCountry.remove(country.getId());
        outposts.remove(country.getId());
        if (own == null) {
            return;
        }
        owners.keySet().removeAll(own);
        save();
    }

    // ---- alliance land ----

    /**
     * Claims pos as the alliance's common land. The first chunk may go anywhere; later ones must
     * touch the alliance's land or the land of one of its members.
     */
    public Result claimForAlliance(UUID allianceId, Set<UUID> members, int limit, ChunkPos pos) {
        if (!config.allianceLandEnabled()) {
            return Result.ALLIANCE_LAND_OFF;
        }
        if (config.claimDisabledWorlds().contains(pos.world())) {
            return Result.WORLD_DISABLED;
        }
        if (allianceId.equals(allianceOwners.get(pos))) {
            return Result.ALREADY_OWNED;
        }
        if (owners.containsKey(pos) || allianceOwners.containsKey(pos) || reserved.test(pos)) {
            return Result.TAKEN;
        }
        if (held.test(pos)) {
            return Result.HELD_BY_BATTLE;
        }
        if (members.size() < config.allianceMinMembers()) {
            return Result.ALLIANCE_TOO_SMALL;
        }
        Set<ChunkPos> land = byAlliance.getOrDefault(allianceId, Set.of());
        if (land.size() >= limit) {
            return Result.ALLIANCE_LIMIT;
        }
        if (config.claimRequireAdjacent() && !land.isEmpty() && !Outposts.touches(land, pos)
                && !touchesAny(members, pos)) {
            return Result.ALLIANCE_NOT_ADJACENT;
        }
        byAlliance.computeIfAbsent(allianceId, id -> new LinkedHashSet<>()).add(pos);
        allianceOwners.put(pos, allianceId);
        save();
        return Result.OK;
    }

    public Result unclaimForAlliance(UUID allianceId, ChunkPos pos) {
        UUID holder = allianceOwners.get(pos);
        if (holder == null) {
            return owners.containsKey(pos) ? Result.NOT_OWNER : Result.WILDERNESS;
        }
        if (!holder.equals(allianceId)) {
            return Result.NOT_OWNER;
        }
        if (config.claimRequireAdjacent() && Outposts.splits(byAlliance.getOrDefault(allianceId, Set.of()), pos)) {
            return Result.WOULD_SPLIT;
        }
        allianceOwners.remove(pos);
        Set<ChunkPos> land = byAlliance.get(allianceId);
        if (land != null) {
            land.remove(pos);
            if (land.isEmpty()) {
                byAlliance.remove(allianceId);
            }
        }
        save();
        return Result.OK;
    }

    public void releaseAlliance(UUID allianceId) {
        Set<ChunkPos> land = byAlliance.remove(allianceId);
        if (land == null) {
            return;
        }
        allianceOwners.keySet().removeAll(land);
        save();
    }

    private boolean touchesAny(Set<UUID> countries, ChunkPos pos) {
        for (ChunkPos neighbour : pos.neighbours()) {
            UUID owner = owners.get(neighbour);
            if (owner != null && countries.contains(owner)) {
                return true;
            }
        }
        return false;
    }
}
