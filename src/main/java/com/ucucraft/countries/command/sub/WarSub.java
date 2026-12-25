package com.ucucraft.countries.command.sub;

import java.util.List;

import net.kyori.adventure.text.Component;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.LeaderCheck;
import com.ucucraft.countries.command.NameArgs;
import com.ucucraft.countries.command.SubCommand;
import com.ucucraft.countries.manager.DiplomacyManager.Kind;
import com.ucucraft.countries.model.Country;

public final class WarSub implements SubCommand {

    private final Services services;

    public WarSub(Services services) {
        this.services = services;
    }

    @Override
    public String name() {
        return "war";
    }

    @Override
    public void execute(Player player, String[] args) {
        if (args.length < 1) {
            services.messages.send(player, "usage-war");
            return;
        }
        Country own = Diplo.own(services, player, true);
        if (own == null) {
            return;
        }
        Country target = Diplo.target(services, player, Names.join(args, 0));
        if (target == null) {
            return;
        }
        if (target.getId().equals(own.getId())) {
            services.messages.send(player, "diplo-self");
            return;
        }
        if (own.isAtWar(target.getId())) {
            services.messages.send(player, "war-already", "country", target.getName());
            return;
        }
        if (services.countries.warPending(own, target)) {
            services.messages.send(player, "war-pending-already", "country", target.getName(),
                    "time", com.ucucraft.countries.raid.Durations.format(
                            Math.max(0, own.getPendingWars().get(target.getId()) - System.currentTimeMillis())));
            return;
        }
        com.ucucraft.countries.alliance.Alliance bloc = services.alliances.of(own.getId());
        if (bloc != null && bloc.isMember(target.getId())) {
            services.messages.send(player, "war-same-alliance", "country", target.getName(), "alliance", bloc.getName());
            return;
        }
        if (own.isAllied(target.getId())) {
            services.messages.send(player, "war-allied", "country", target.getName());
            return;
        }
        if (services.battles.settings().enabled()) {
            // War is where battles come from, so its leader has to be within reach.
            LeaderCheck check = Bukkit.getServicesManager().load(LeaderCheck.class);
            Component missing = check != null ? check.missing(player) : null;
            if (missing != null) {
                player.sendMessage(missing);
                return;
            }
        }
        services.diplomacy.take(own.getId(), Kind.PEACE, target.getId());
        services.diplomacy.take(target.getId(), Kind.PEACE, own.getId());
        double notice = services.paths.registry().warNoticeHours(target);
        if (notice > 0) {
            long millis = Math.round(notice * 3_600_000L);
            services.countries.declareWarWithNotice(own, target, System.currentTimeMillis() + millis);
            String time = com.ucucraft.countries.raid.Durations.format(millis);
            if (services.config.announce("war")) {
                services.messages.broadcast("announce-war-notice", "a", own.getName(), "b", target.getName(), "time", time);
            } else {
                services.messages.send(player, "war-declared-notice", "country", target.getName(), "time", time);
            }
            Diplo.notifyLeader(services, target, "war-notice-click", "country", own.getName(), "time", time);
            return;
        }
        services.countries.declareWar(own, target);
        if (services.config.announce("war")) {
            services.messages.broadcast("announce-war", "a", own.getName(), "b", target.getName());
        } else {
            services.messages.send(player, "war-declared", "country", target.getName());
        }
    }

    @Override
    public List<String> complete(Player player, String[] args) {
        Country own = services.countries.getByPlayer(player.getUniqueId());
        if (own == null) {
            return List.of();
        }
        return NameArgs.completeName(Diplo.otherCountryNames(services, own), args, 0);
    }
}
