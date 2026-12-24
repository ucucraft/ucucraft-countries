package com.ucucraft.countries.command.sub;

import java.util.List;

import org.bukkit.entity.Player;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.command.SubCommand;

/** /country building [info]: check the building you stand in, or list what the next era's buildings need. */
public final class BuildingSub implements SubCommand {

    private final Services services;

    public BuildingSub(Services services) {
        this.services = services;
    }

    @Override
    public String name() {
        return "building";
    }

    @Override
    public void execute(Player player, String[] args) {
        if (services.eras.registry().isEmpty()) {
            services.eraMessages.send(player, "era-none-defined");
            return;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("info")) {
            services.buildings.info(player);
        } else if (args.length == 0 || args[0].equalsIgnoreCase("check")) {
            services.buildings.check(player);
        } else {
            services.eraMessages.send(player, "usage-building");
        }
    }

    @Override
    public List<String> complete(Player player, String[] args) {
        return args.length == 1 ? List.of("check", "info") : List.of();
    }
}
