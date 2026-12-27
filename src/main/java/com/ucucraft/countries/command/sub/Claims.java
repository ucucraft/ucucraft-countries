package com.ucucraft.countries.command.sub;

import java.util.UUID;

import org.bukkit.entity.Player;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.rank.RankPermission;

/** Shared helpers for the land subcommands (claim / unclaim). */
final class Claims {

    private Claims() {
    }

    /** Country of the player when they are allowed to manage land, otherwise null. */
    static Country manager(Services services, Player player) {
        UUID uuid = player.getUniqueId();
        Country country = services.countries.getByPlayer(uuid);
        if (country == null) {
            services.messages.send(player, "not-in-country");
            return null;
        }
        if (!services.ranks.can(country, uuid, RankPermission.CLAIM)) {
            services.messages.send(player, "claim-not-trusted");
            return null;
        }
        return country;
    }

    /**
     * The chunk to act on: the one underfoot, or chunk coordinates in the player's world when
     * given (used by the land office map). Null after telling the player what is wrong.
     */
    static ChunkPos target(Services services, Player player, String[] args) {
        ChunkPos here = ChunkPos.of(player.getLocation());
        if (args.length < 2) {
            return here;
        }
        int x;
        int z;
        try {
            x = Integer.parseInt(args[0]);
            z = Integer.parseInt(args[1]);
        } catch (NumberFormatException e) {
            services.messages.send(player, "usage-claim");
            return null;
        }
        int radius = services.config.claimRemoteRadius();
        if (Math.abs(x - here.x()) > radius || Math.abs(z - here.z()) > radius) {
            services.messages.send(player, "claim-out-of-reach", "radius", String.valueOf(radius));
            return null;
        }
        return new ChunkPos(here.world(), x, z);
    }

    static String limitText(Services services, int limit) {
        return limit == Integer.MAX_VALUE ? services.messages.text("claim-unlimited") : String.valueOf(limit);
    }

    /** Name of the country owning the chunk, or the wilderness label. */
    /** The country or alliance holding the chunk, or the word for wilderness. */
    static String landName(Services services, ChunkPos pos) {
        var server = services.serverLand.at(pos);
        if (server != null) {
            return server.name();
        }
        UUID owner = services.claims.ownerOf(pos);
        if (owner == null) {
            var alliance = services.alliances.byId(services.claims.allianceOf(pos));
            if (alliance != null) {
                return alliance.getName();
            }
        }
        return ownerName(services, owner);
    }

    static String ownerName(Services services, UUID owner) {
        if (owner == null) {
            return services.messages.text("claim-wilderness");
        }
        Country country = services.countries.getById(owner);
        return country != null ? country.getName() : services.messages.text("claim-wilderness");
    }
}
