package com.ucucraft.countries.command.sub;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.entity.Player;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.claim.ClaimManager.Move;
import com.ucucraft.countries.claim.ClaimManager.Result;
import com.ucucraft.countries.command.SubCommand;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.path.PathManager.LeaveResult;
import com.ucucraft.countries.path.buff.NomadBuff;
import com.ucucraft.countries.raid.Durations;

/** /country move: a nomad country carries its homeland to where the leader stands. */
public final class MoveSub implements SubCommand {

    private static final long CONFIRM_MILLIS = 30_000L;

    private record Asked(ChunkPos at, long until) {
    }

    private final Services services;
    private final Map<UUID, Asked> asked = new HashMap<>();

    public MoveSub(Services services) {
        this.services = services;
    }

    @Override
    public String name() {
        return "move";
    }

    @Override
    public void execute(Player player, String[] args) {
        Country country = services.countries.getByPlayer(player.getUniqueId());
        if (country == null) {
            services.messages.send(player, "not-in-country");
            return;
        }
        if (!country.isLeader(player.getUniqueId())) {
            services.messages.send(player, "not-leader");
            return;
        }
        NomadBuff nomad = services.paths.registry().nomad(country);
        if (nomad == null) {
            services.messages.send(player, "move-not-nomad");
            return;
        }
        long now = System.currentTimeMillis();
        long ready = country.getMovedAt() + Math.round(nomad.moveCooldownHours() * 3_600_000L);
        if (country.getMovedAt() > 0 && ready > now) {
            services.messages.send(player, "move-cooldown", "left", Durations.format(ready - now));
            return;
        }
        if (services.paths.canLeave(country) == LeaveResult.AT_WAR) {
            services.messages.send(player, "move-war");
            return;
        }
        ChunkPos here = ChunkPos.of(player.getLocation());
        Asked before = asked.remove(player.getUniqueId());
        boolean confirmed = args.length > 0 && "confirm".equalsIgnoreCase(args[0])
                && before != null && before.until() >= now && before.at().equals(here);
        Move move = services.claims.moveHome(country, here, !confirmed);
        if (move.result() != Result.OK) {
            refuse(player, move);
            return;
        }
        if (!confirmed) {
            asked.put(player.getUniqueId(), new Asked(here, now + CONFIRM_MILLIS));
            services.messages.send(player, "move-confirm", "chunks", String.valueOf(move.chunks()),
                    "cooldown", Durations.format(Math.round(nomad.moveCooldownHours() * 3_600_000L)));
            return;
        }
        country.setMovedAt(now);
        services.countries.save();
        services.messages.broadcast("move-done", "country", country.getName());
    }

    private void refuse(Player player, Move move) {
        ChunkPos at = move.at();
        String x = String.valueOf(at.x() * 16 + 8);
        String z = String.valueOf(at.z() * 16 + 8);
        switch (move.result()) {
            case WILDERNESS -> services.messages.send(player, "move-no-land");
            case ALREADY_OWNED -> services.messages.send(player, "move-same-place");
            case WORLD_DISABLED -> services.messages.send(player, "claim-world-disabled", "world", at.world());
            case HELD_BY_BATTLE -> services.messages.send(player, "battle-land-held");
            case OUTPOST_TOO_CLOSE -> services.messages.send(player, "move-outpost-close",
                    "distance", String.valueOf(services.config.outpostMinDistance()));
            default -> services.messages.send(player, "move-taken",
                    "country", Claims.landName(services, at), "x", x, "z", z);
        }
    }

    @Override
    public List<String> complete(Player player, String[] args) {
        return args.length == 1 && asked.containsKey(player.getUniqueId()) ? List.of("confirm") : List.of();
    }
}
