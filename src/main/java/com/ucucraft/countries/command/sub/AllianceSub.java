package com.ucucraft.countries.command.sub;

import java.util.List;

import org.bukkit.entity.Player;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.claim.AllyAccess;
import com.ucucraft.countries.command.NameArgs;
import com.ucucraft.countries.command.SubCommand;
import com.ucucraft.countries.manager.DiplomacyManager.Kind;
import com.ucucraft.countries.manager.DiplomacyManager.Offer;
import com.ucucraft.countries.model.Country;

public final class AllianceSub implements SubCommand {

    private final Services services;

    public AllianceSub(Services services) {
        this.services = services;
    }

    @Override
    public String name() {
        return "ally";
    }

    @Override
    public void execute(Player player, String[] args) {
        if (args.length == 0) {
            services.messages.send(player, "usage-ally-full");
            return;
        }
        switch (args[0].toLowerCase()) {
            case "list" -> list(player);
            case "invite" -> invite(player, args);
            case "accept" -> accept(player, args);
            case "disband" -> disband(player, args);
            case "access" -> access(player, args);
            default -> services.messages.send(player, "usage-ally-full");
        }
    }

    private void list(Player player) {
        Country own = Diplo.own(services, player, false);
        if (own == null) {
            return;
        }
        services.messages.send(player, "ally-list", "allies", Diplo.names(services, own.getAllies()));
    }

    private void invite(Player player, String[] args) {
        if (args.length < 2) {
            services.messages.send(player, "usage-ally-full");
            return;
        }
        Country own = Diplo.own(services, player, true);
        if (own == null) {
            return;
        }
        Country target = Diplo.target(services, player, Names.join(args, 1));
        if (target == null) {
            return;
        }
        if (target.getId().equals(own.getId())) {
            services.messages.send(player, "diplo-self");
            return;
        }
        if (own.isAllied(target.getId())) {
            services.messages.send(player, "ally-already", "country", target.getName());
            return;
        }
        if (own.isAtWar(target.getId()) || services.countries.warPending(own, target)) {
            services.messages.send(player, "ally-at-war", "country", target.getName());
            return;
        }
        if (services.diplomacy.has(target.getId(), Kind.ALLY, own.getId())) {
            services.messages.send(player, "ally-invite-already", "country", target.getName());
            return;
        }
        services.diplomacy.offer(target.getId(), Kind.ALLY, own.getId(), own.getName());
        services.messages.send(player, "ally-invite-sent", "country", target.getName(),
                "seconds", String.valueOf(services.diplomacy.durationSeconds(target.getId(), own.getId())));
        Diplo.notifyLeader(services, target, "ally-invite-click", "country", own.getName());
    }

    private void accept(Player player, String[] args) {
        if (args.length < 2) {
            services.messages.send(player, "usage-ally-full");
            return;
        }
        Country own = Diplo.own(services, player, true);
        if (own == null) {
            return;
        }
        Country target = Diplo.target(services, player, Names.join(args, 1));
        if (target == null) {
            return;
        }
        Offer offer = services.diplomacy.take(own.getId(), Kind.ALLY, target.getId());
        if (offer == null || offer.isExpired()) {
            services.messages.send(player, "ally-invite-none", "country", target.getName());
            return;
        }
        // War may have been declared after the invitation was sent.
        if (own.isAtWar(target.getId()) || services.countries.warPending(own, target)) {
            services.messages.send(player, "ally-at-war", "country", target.getName());
            return;
        }
        services.countries.ally(own, target);
        if (services.config.announce("alliance")) {
            services.messages.broadcast("announce-alliance", "a", target.getName(), "b", own.getName());
        } else {
            services.messages.send(player, "ally-formed", "country", target.getName());
        }
    }

    private void disband(Player player, String[] args) {
        if (args.length < 2) {
            services.messages.send(player, "usage-ally-full");
            return;
        }
        Country own = Diplo.own(services, player, true);
        if (own == null) {
            return;
        }
        Country target = Diplo.target(services, player, Names.join(args, 1));
        if (target == null) {
            return;
        }
        if (!own.isAllied(target.getId())) {
            services.messages.send(player, "ally-not-allied", "country", target.getName());
            return;
        }
        com.ucucraft.countries.alliance.Alliance bloc = services.alliances.of(own.getId());
        if (bloc != null && bloc.isMember(target.getId())) {
            services.messages.send(player, "ally-same-alliance", "country", target.getName(), "alliance", bloc.getName());
            return;
        }
        services.countries.unally(own, target);
        if (services.config.announce("alliance")) {
            services.messages.broadcast("announce-alliance-ended", "a", own.getName(), "b", target.getName());
        } else {
            services.messages.send(player, "ally-ended", "country", target.getName());
        }
    }

    /** /country ally access [country] [level]: what an ally's citizens may do on this country's land. */
    private void access(Player player, String[] args) {
        Country own = Diplo.own(services, player, args.length >= 3);
        if (own == null) {
            return;
        }
        String fallback = services.config.allianceDefaultAccess();
        if (args.length < 3) {
            if (own.getAllies().isEmpty()) {
                services.messages.send(player, "ally-access-none");
                return;
            }
            services.messages.send(player, "ally-access-header");
            for (java.util.UUID ally : own.getAllies()) {
                Country other = services.countries.getById(ally);
                if (other != null) {
                    AllyAccess level = AllyAccess.of(own, ally, fallback);
                    services.messages.sendRaw(player, "ally-access-row", "country", other.getName(),
                            "level", services.messages.text("ally-access-level-" + level.id()));
                }
            }
            return;
        }
        AllyAccess level = AllyAccess.parse(args[args.length - 1]);
        if (level == null) {
            services.messages.send(player, "usage-ally-access");
            return;
        }
        Country target = Diplo.target(services, player, Names.join(java.util.Arrays.copyOf(args, args.length - 1), 1));
        if (target == null) {
            return;
        }
        if (!own.isAllied(target.getId())) {
            services.messages.send(player, "ally-not-allied", "country", target.getName());
            return;
        }
        if (level == AllyAccess.parse(fallback)) {
            own.getAllyAccess().remove(target.getId());
        } else {
            own.getAllyAccess().put(target.getId(), level.id());
        }
        services.countries.save();
        String levelName = services.messages.text("ally-access-level-" + level.id());
        services.messages.send(player, "ally-access-set", "country", target.getName(), "level", levelName);
        Diplo.notifyLeader(services, target, "ally-access-changed", "country", own.getName(), "level", levelName);
    }

    @Override
    public List<String> complete(Player player, String[] args) {
        if (args.length == 1) {
            return Diplo.filter(List.of("invite", "accept", "disband", "list", "access"), args[0]);
        }
        Country own = services.countries.getByPlayer(player.getUniqueId());
        if (own == null) {
            return List.of();
        }
        List<String> names = switch (args[0].toLowerCase()) {
            case "invite", "accept" -> Diplo.otherCountryNames(services, own);
            case "disband" -> Diplo.countryNames(services, own.getAllies());
            case "access" -> {
                if (args.length >= 3 && services.countries.getByName(Names.join(
                        java.util.Arrays.copyOf(args, args.length - 1), 1)) != null) {
                    List<String> levels = new java.util.ArrayList<>();
                    for (AllyAccess level : AllyAccess.values()) {
                        levels.add(level.id());
                    }
                    yield Diplo.filter(levels, args[args.length - 1]);
                }
                yield Diplo.countryNames(services, own.getAllies());
            }
            default -> List.of();
        };
        return NameArgs.completeName(names, args, 1);
    }
}
