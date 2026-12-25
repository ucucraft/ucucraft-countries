package com.ucucraft.countries.command.sub;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.bukkit.entity.Player;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.alliance.Alliance;
import com.ucucraft.countries.alliance.AllianceManager.NameStatus;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.claim.ClaimManager.Result;
import com.ucucraft.countries.command.NameArgs;
import com.ucucraft.countries.command.SubCommand;
import com.ucucraft.countries.model.Country;

/**
 * /country alliance …: named alliances of several countries, and their common land. Leaders found,
 * invite, accept, leave and disband; whoever may claim their country's land may claim the
 * alliance's.
 */
public final class BlocSub implements SubCommand {

    private final Services services;

    public BlocSub(Services services) {
        this.services = services;
    }

    @Override
    public String name() {
        return "alliance";
    }

    @Override
    public void execute(Player player, String[] args) {
        if (args.length == 0) {
            info(player, new String[] {"info"});
            return;
        }
        switch (args[0].toLowerCase()) {
            case "create" -> create(player, args);
            case "invite" -> invite(player, args);
            case "accept" -> accept(player, args);
            case "leave" -> leave(player);
            case "kick" -> kick(player, args);
            case "disband" -> disband(player);
            case "info" -> info(player, args);
            case "list" -> list(player);
            case "claim" -> claim(player, args);
            case "unclaim" -> unclaim(player, args);
            default -> services.messages.send(player, "usage-alliance");
        }
    }

    private void create(Player player, String[] args) {
        if (args.length < 2) {
            services.messages.send(player, "usage-alliance");
            return;
        }
        Country own = Diplo.own(services, player, true);
        if (own == null) {
            return;
        }
        Alliance current = services.alliances.of(own.getId());
        if (current != null) {
            services.messages.send(player, "alliance-already-in", "alliance", current.getName());
            return;
        }
        String name = Names.join(args, 1);
        NameStatus status = services.alliances.checkName(name);
        switch (status) {
            case TOO_SHORT -> services.messages.send(player, "name-too-short",
                    "min", String.valueOf(services.config.nameMinLength()));
            case TOO_LONG -> services.messages.send(player, "name-too-long",
                    "max", String.valueOf(services.config.allianceNameMaxLength()));
            case INVALID -> services.messages.send(player, "name-invalid");
            case TAKEN -> services.messages.send(player, "alliance-name-taken", "alliance", name);
            case OK -> {
                Alliance alliance = services.alliances.create(name, own);
                if (services.config.announce("alliance")) {
                    services.messages.broadcast("announce-alliance-founded", "alliance", alliance.getName(),
                            "country", own.getName());
                } else {
                    services.messages.send(player, "alliance-founded", "alliance", alliance.getName());
                }
                services.messages.send(player, "alliance-founded-hint");
            }
        }
    }

    private void invite(Player player, String[] args) {
        if (args.length < 2) {
            services.messages.send(player, "usage-alliance");
            return;
        }
        Country own = Diplo.own(services, player, true);
        Alliance alliance = own == null ? null : mine(player, own);
        if (alliance == null) {
            return;
        }
        Country target = Diplo.target(services, player, Names.join(args, 1));
        if (target == null) {
            return;
        }
        if (alliance.isMember(target.getId())) {
            services.messages.send(player, "alliance-already-member", "country", target.getName());
            return;
        }
        Alliance theirs = services.alliances.of(target.getId());
        if (theirs != null) {
            services.messages.send(player, "alliance-other-member", "country", target.getName(),
                    "alliance", theirs.getName());
            return;
        }
        Country enemy = services.alliances.enemyInside(alliance, target);
        if (enemy != null) {
            services.messages.send(player, "alliance-enemy-inside", "country", target.getName(),
                    "enemy", enemy.getName());
            return;
        }
        services.alliances.invite(alliance, target);
        services.messages.send(player, "alliance-invite-sent", "country", target.getName(),
                "seconds", String.valueOf(services.config.allianceInviteSeconds()));
        Diplo.notifyLeader(services, target, "alliance-invite-click", "alliance", alliance.getName(),
                "country", own.getName());
    }

    private void accept(Player player, String[] args) {
        Country own = Diplo.own(services, player, true);
        if (own == null) {
            return;
        }
        Alliance current = services.alliances.of(own.getId());
        if (current != null) {
            services.messages.send(player, "alliance-already-in", "alliance", current.getName());
            return;
        }
        Alliance alliance;
        if (args.length < 2) {
            List<Alliance> waiting = services.alliances.invitesFor(own);
            if (waiting.size() != 1) {
                services.messages.send(player, waiting.isEmpty() ? "alliance-invite-none-any" : "usage-alliance");
                return;
            }
            alliance = waiting.get(0);
        } else {
            alliance = services.alliances.byName(Names.join(args, 1));
            if (alliance == null) {
                services.messages.send(player, "alliance-not-found", "alliance", Names.join(args, 1));
                return;
            }
        }
        Country enemy = services.alliances.enemyInside(alliance, own);
        if (enemy != null) {
            services.messages.send(player, "alliance-enemy-inside", "country", own.getName(), "enemy", enemy.getName());
            return;
        }
        if (!services.alliances.take(alliance, own)) {
            services.messages.send(player, "alliance-invite-none", "alliance", alliance.getName());
            return;
        }
        services.alliances.join(alliance, own);
        if (services.config.announce("alliance")) {
            services.messages.broadcast("announce-alliance-joined", "alliance", alliance.getName(),
                    "country", own.getName());
        } else {
            services.messages.send(player, "alliance-joined", "alliance", alliance.getName());
        }
    }

    private void leave(Player player) {
        Country own = Diplo.own(services, player, true);
        Alliance alliance = own == null ? null : mine(player, own);
        if (alliance == null) {
            return;
        }
        String name = alliance.getName();
        boolean dissolved = services.alliances.leave(alliance, own);
        announceLeave(player, name, own.getName(), dissolved);
    }

    private void kick(Player player, String[] args) {
        if (args.length < 2) {
            services.messages.send(player, "usage-alliance");
            return;
        }
        Country own = Diplo.own(services, player, true);
        Alliance alliance = own == null ? null : mine(player, own);
        if (alliance == null) {
            return;
        }
        if (!alliance.getFounder().equals(own.getId())) {
            services.messages.send(player, "alliance-not-founder");
            return;
        }
        Country target = Diplo.target(services, player, Names.join(args, 1));
        if (target == null) {
            return;
        }
        if (!alliance.isMember(target.getId()) || target.getId().equals(own.getId())) {
            services.messages.send(player, "alliance-not-member", "country", target.getName());
            return;
        }
        String name = alliance.getName();
        boolean dissolved = services.alliances.leave(alliance, target);
        Diplo.notifyLeader(services, target, "alliance-kicked", "alliance", name);
        announceLeave(player, name, target.getName(), dissolved);
    }

    private void announceLeave(Player player, String alliance, String country, boolean dissolved) {
        String key = dissolved ? "announce-alliance-dissolved" : "announce-alliance-left";
        if (services.config.announce("alliance")) {
            services.messages.broadcast(key, "alliance", alliance, "country", country);
        } else {
            services.messages.send(player, key, "alliance", alliance, "country", country);
        }
    }

    private void disband(Player player) {
        Country own = Diplo.own(services, player, true);
        Alliance alliance = own == null ? null : mine(player, own);
        if (alliance == null) {
            return;
        }
        if (!alliance.getFounder().equals(own.getId())) {
            services.messages.send(player, "alliance-not-founder");
            return;
        }
        String name = alliance.getName();
        services.alliances.dissolve(alliance);
        announceLeave(player, name, own.getName(), true);
    }

    private void info(Player player, String[] args) {
        Alliance alliance;
        if (args.length >= 2) {
            alliance = services.alliances.byName(Names.join(args, 1));
            if (alliance == null) {
                services.messages.send(player, "alliance-not-found", "alliance", Names.join(args, 1));
                return;
            }
        } else {
            Country own = services.countries.getByPlayer(player.getUniqueId());
            alliance = own == null ? null : services.alliances.of(own.getId());
            if (alliance == null) {
                services.messages.send(player, "alliance-none-yet");
                List<Alliance> waiting = own == null ? List.of() : services.alliances.invitesFor(own);
                for (Alliance invited : waiting) {
                    services.messages.send(player, "alliance-invite-waiting-row", "alliance", invited.getName());
                }
                return;
            }
        }
        Country founder = services.countries.getById(alliance.getFounder());
        services.messages.sendRaw(player, "alliance-info",
                "alliance", alliance.getName(),
                "founder", founder != null ? founder.getName() : "?",
                "members", String.join(", ", services.alliances.memberNames(alliance)),
                "land", String.valueOf(services.claims.allianceClaims(alliance.getId()).size()),
                "limit", String.valueOf(services.alliances.landLimit(alliance)));
    }

    private void list(Player player) {
        if (services.alliances.all().isEmpty()) {
            services.messages.send(player, "alliance-list-empty");
            return;
        }
        services.messages.send(player, "alliance-list-header");
        for (Alliance alliance : services.alliances.all()) {
            services.messages.sendRaw(player, "alliance-list-row", "alliance", alliance.getName(),
                    "members", String.join(", ", services.alliances.memberNames(alliance)));
        }
    }

    private void claim(Player player, String[] args) {
        Country own = Claims.manager(services, player);
        Alliance alliance = own == null ? null : mine(player, own);
        if (alliance == null) {
            return;
        }
        ChunkPos pos = Claims.target(services, player, tail(args));
        if (pos == null) {
            return;
        }
        int limit = services.alliances.landLimit(alliance);
        Result result = services.claims.claimForAlliance(alliance.getId(), alliance.getMembers(), limit, pos);
        switch (result) {
            case OK -> services.messages.send(player, "alliance-claim-success", "alliance", alliance.getName(),
                    "x", String.valueOf(pos.x()), "z", String.valueOf(pos.z()),
                    "used", String.valueOf(services.claims.allianceClaims(alliance.getId()).size()),
                    "limit", String.valueOf(limit));
            case WORLD_DISABLED -> services.messages.send(player, "claim-world-disabled", "world", pos.world());
            case ALREADY_OWNED -> services.messages.send(player, "alliance-claim-already");
            case HELD_BY_BATTLE -> services.messages.send(player, "battle-land-held");
            case TAKEN -> services.messages.send(player, "claim-taken", "country", Claims.landName(services, pos));
            case ALLIANCE_TOO_SMALL -> services.messages.send(player, "alliance-claim-too-small",
                    "min", String.valueOf(services.config.allianceMinMembers()));
            case ALLIANCE_LIMIT -> services.messages.send(player, "alliance-claim-limit",
                    "limit", String.valueOf(limit),
                    "per", String.valueOf(services.config.allianceChunksPerMember()));
            case ALLIANCE_NOT_ADJACENT -> services.messages.send(player, "alliance-claim-not-adjacent");
            case ALLIANCE_LAND_OFF -> services.messages.send(player, "alliance-land-off");
            default -> services.messages.send(player, "claim-failed");
        }
    }

    private void unclaim(Player player, String[] args) {
        Country own = Claims.manager(services, player);
        Alliance alliance = own == null ? null : mine(player, own);
        if (alliance == null) {
            return;
        }
        ChunkPos pos = Claims.target(services, player, tail(args));
        if (pos == null) {
            return;
        }
        switch (services.claims.unclaimForAlliance(alliance.getId(), pos)) {
            case OK -> services.messages.send(player, "alliance-unclaim-success", "alliance", alliance.getName(),
                    "x", String.valueOf(pos.x()), "z", String.valueOf(pos.z()));
            case WILDERNESS -> services.messages.send(player, "unclaim-wilderness");
            case HELD_BY_BATTLE -> services.messages.send(player, "battle-land-held");
            case WOULD_SPLIT -> services.messages.send(player, "alliance-unclaim-would-split",
                    "x", String.valueOf(pos.x()), "z", String.valueOf(pos.z()));
            default -> services.messages.send(player, "alliance-unclaim-not-ours");
        }
    }

    /** The player's alliance, or null after saying their country has none. */
    private Alliance mine(Player player, Country own) {
        Alliance alliance = services.alliances.of(own.getId());
        if (alliance == null) {
            services.messages.send(player, "alliance-none-yet");
        }
        return alliance;
    }

    private static String[] tail(String[] args) {
        String[] rest = new String[Math.max(0, args.length - 1)];
        System.arraycopy(args, 1, rest, 0, rest.length);
        return rest;
    }

    @Override
    public List<String> complete(Player player, String[] args) {
        if (args.length == 1) {
            return Diplo.filter(List.of("create", "invite", "accept", "leave", "kick", "disband", "info", "list",
                    "claim", "unclaim"), args[0]);
        }
        Country own = services.countries.getByPlayer(player.getUniqueId());
        Alliance alliance = own == null ? null : services.alliances.of(own.getId());
        List<String> names = switch (args[0].toLowerCase()) {
            case "invite" -> own == null ? List.of() : Diplo.otherCountryNames(services, own);
            case "kick" -> {
                if (alliance == null) {
                    yield List.of();
                }
                List<String> members = new ArrayList<>();
                for (UUID member : alliance.getMembers()) {
                    Country c = services.countries.getById(member);
                    if (c != null && !c.getId().equals(own.getId())) {
                        members.add(c.getName());
                    }
                }
                yield members;
            }
            case "accept" -> {
                List<String> waiting = new ArrayList<>();
                if (own != null) {
                    services.alliances.invitesFor(own).forEach(a -> waiting.add(a.getName()));
                }
                yield waiting;
            }
            case "info" -> {
                List<String> all = new ArrayList<>();
                services.alliances.all().forEach(a -> all.add(a.getName()));
                yield all;
            }
            default -> List.of();
        };
        return NameArgs.completeName(names, args, 1);
    }
}
