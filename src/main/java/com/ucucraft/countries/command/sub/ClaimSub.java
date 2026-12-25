package com.ucucraft.countries.command.sub;

import org.bukkit.entity.Player;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.claim.ClaimManager.Result;
import com.ucucraft.countries.command.SubCommand;
import com.ucucraft.countries.model.Country;

public final class ClaimSub implements SubCommand {

    private final Services services;

    public ClaimSub(Services services) {
        this.services = services;
    }

    @Override
    public String name() {
        return "claim";
    }

    @Override
    public void execute(Player player, String[] args) {
        Country country = Claims.manager(services, player);
        if (country == null) {
            return;
        }
        ChunkPos pos = Claims.target(services, player, args);
        if (pos == null) {
            return;
        }
        int outpostsBefore = services.claims.outpostCount(country.getId());
        Result result = services.claims.claim(country, pos);
        int[] outposts = services.claims.outpostLimits(country);
        switch (result) {
            case OK -> {
                if (!services.claims.isOutpost(country.getId(), pos)) {
                    services.messages.send(player, "claim-success",
                            "x", String.valueOf(pos.x()), "z", String.valueOf(pos.z()),
                            "world", pos.world(),
                            "used", String.valueOf(services.claims.count(country.getId())),
                            "limit", Claims.limitText(services, services.claims.limit(country)));
                } else {
                    boolean founded = services.claims.outpostCount(country.getId()) > outpostsBefore;
                    services.messages.send(player, founded ? "claim-outpost-founded" : "claim-outpost-success",
                            "x", String.valueOf(pos.x()), "z", String.valueOf(pos.z()),
                            "used", String.valueOf(services.claims.outpostChunks(country.getId())),
                            "limit", String.valueOf(outposts[1]),
                            "outposts", String.valueOf(services.claims.outpostCount(country.getId())),
                            "max", String.valueOf(outposts[0]));
                }
            }
            case OUTPOSTS_LOCKED -> {
                var era = services.claims.firstOutpostEra();
                services.messages.send(player, "claim-outposts-locked",
                        "era", era != null ? era.getDisplay() : "?");
            }
            case OUTPOSTS_FULL -> services.messages.send(player, "claim-outposts-full",
                    "max", String.valueOf(outposts[0]));
            case OUTPOST_LIMIT -> services.messages.send(player, "claim-outpost-limit",
                    "limit", String.valueOf(outposts[1]));
            case OUTPOST_TOO_CLOSE -> services.messages.send(player, "claim-outpost-too-close",
                    "distance", String.valueOf(services.config.outpostMinDistance()));
            case WORLD_DISABLED -> services.messages.send(player, "claim-world-disabled", "world", pos.world());
            case ALREADY_OWNED -> services.messages.send(player, "claim-already-owned");
            case TAKEN -> services.messages.send(player, "claim-taken",
                    "country", Claims.landName(services, pos));
            case LIMIT_REACHED -> services.messages.send(player, "claim-limit-reached",
                    "limit", Claims.limitText(services, services.claims.limit(country)));
            case HELD_BY_BATTLE -> services.messages.send(player, "battle-land-held");
            case NOT_ADJACENT -> services.messages.send(player, "claim-not-adjacent");
            default -> services.messages.send(player, "claim-failed");
        }
    }
}
