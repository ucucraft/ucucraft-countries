package com.ucucraft.countries.command.sub;

import java.util.List;

import org.bukkit.entity.Player;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.command.NameArgs;
import com.ucucraft.countries.command.SubCommand;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.path.Path;

public final class InfoSub implements SubCommand {

    private final Services services;

    public InfoSub(Services services) {
        this.services = services;
    }

    @Override
    public String name() {
        return "info";
    }

    @Override
    public void execute(Player player, String[] args) {
        Country country;
        if (args.length >= 1) {
            String name = Names.join(args, 0);
            country = services.countries.getByName(name);
            if (country == null) {
                services.messages.send(player, "country-not-found", "country", name);
                return;
            }
        } else {
            country = services.countries.getByPlayer(player.getUniqueId());
            if (country == null) {
                services.messages.send(player, "not-in-country");
                return;
            }
        }
        services.messages.sendRaw(player, "info-header", "country", country.getName());
        services.messages.sendRaw(player, "info-leader", "leader", country.getLeaderName());
        if (!services.eras.registry().isEmpty()) {
            services.messages.sendRaw(player, "info-era",
                    "era", services.eras.eraOf(country).getDisplay());
        }
        if (services.paths.enabled()) {
            Path path = services.paths.pathOf(country);
            services.messages.sendRaw(player, "info-path",
                    "path", path != null ? path.getDisplay() : services.messages.text("none"));
        }
        services.messages.sendRaw(player, "info-members",
                "members", String.join(", ", country.getMemberNames()));
        services.messages.sendRaw(player, "info-chunks",
                "chunks", String.valueOf(services.claims.count(country.getId())),
                "limit", Claims.limitText(services, services.claims.limit(country)));
        int[] outposts = services.claims.outpostLimits(country);
        if (outposts[0] > 0 || services.claims.outpostChunks(country.getId()) > 0) {
            services.messages.sendRaw(player, "info-outposts",
                    "outposts", String.valueOf(services.claims.outpostCount(country.getId())),
                    "max", String.valueOf(outposts[0]),
                    "chunks", String.valueOf(services.claims.outpostChunks(country.getId())),
                    "limit", String.valueOf(outposts[1]));
        }
        services.messages.sendRaw(player, "info-allies",
                "allies", Diplo.names(services, country.getAllies()));
        com.ucucraft.countries.alliance.Alliance alliance = services.alliances.of(country.getId());
        if (alliance != null) {
            services.messages.sendRaw(player, "info-alliance", "alliance", alliance.getName());
        }
        services.messages.sendRaw(player, "info-wars",
                "wars", Diplo.names(services, country.getWars()));
        services.battles.spoils().describeDebts(country, (key, args2) -> services.messages.sendRaw(player, key, args2));
        if (services.ratings.enabled()) {
            services.messages.sendRaw(player, "info-rating",
                    "rating", String.valueOf(Math.round(services.ratings.country(country))),
                    "tier", services.ratings.countryTier(country).display());
        }
    }

    @Override
    public List<String> complete(Player player, String[] args) {
        return NameArgs.completeName(services.countries.allSorted().stream()
                .map(Country::getName).toList(), args, 0);
    }
}
