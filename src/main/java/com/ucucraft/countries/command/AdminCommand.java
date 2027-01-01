package com.ucucraft.countries.command;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.era.Era;
import com.ucucraft.countries.era.requirement.AdminRequirement;
import com.ucucraft.countries.era.requirement.Requirement;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.path.Path;

/** /country admin …: era criteria, paths, reload, menu tests and raid tools. Works from the console. */
public final class AdminCommand implements TabExecutor {

    public static final String ADMIN = "ucucraft.countries.admin";


    private final Services services;
    private final BattleAdmin battle;

    public AdminCommand(Services services) {
        this.services = services;
        this.battle = new BattleAdmin(services);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            services.eraMessages.send(sender, "admin-usage");
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "complete" -> criteria(sender, args, true);
            case "revoke" -> criteria(sender, args, false);
            case "setera" -> setEra(sender, args);
            case "setleader" -> setLeader(sender, args);
            case "setpath" -> setPath(sender, args);
            case "setpick" -> setPick(sender, args);
            case "pathinfo" -> pathInfo(sender, args);
            case "reload" -> reload(sender);
            case "uitest" -> uiTest(sender, args);
            case "rating" -> rating(sender, args);
            case "grace" -> grace(sender, args);
            case "shield" -> shield(sender, args);
            case "breach" -> breach(sender, args);
            case "battle" -> battle.run(sender, args);
            default -> services.eraMessages.send(sender, "admin-usage");
        }
        return true;
    }

    private boolean denied(CommandSender sender, String permission) {
        if (sender.hasPermission(permission)) {
            return false;
        }
        services.eraMessages.send(sender, "admin-no-permission");
        return true;
    }

    private Country country(CommandSender sender, String name) {
        Country country = services.countries.getByName(name);
        if (country == null) {
            services.eraMessages.send(sender, "admin-country-not-found", "country", name);
        }
        return country;
    }

    private void criteria(CommandSender sender, String[] args, boolean complete) {
        if (denied(sender, "ucucraft.countries.admin.criteria")) {
            return;
        }
        if (args.length < 3) {
            services.eraMessages.send(sender, "admin-usage");
            return;
        }
        Country target = country(sender, NameArgs.join(args, 1, args.length - 1));
        if (target == null) {
            return;
        }
        String id = args[args.length - 1];
        if (id.toLowerCase().startsWith(com.ucucraft.countries.era.building.BuildingService.CRITERIA_PREFIX)) {
            String building = id.substring(com.ucucraft.countries.era.building.BuildingService.CRITERIA_PREFIX.length());
            boolean done = complete ? services.buildings.approve(target, building) : services.buildings.reject(target, building);
            services.eraMessages.send(sender, !done ? "admin-criteria-not-found" : complete ? "admin-criteria-completed"
                    : "admin-criteria-revoked", "criteria", id, "country", target.getName());
            return;
        }
        if (complete) {
            if (!hasCriteria(target, id)) {
                services.eraMessages.send(sender, "admin-criteria-not-found", "criteria", id);
                return;
            }
            if (!target.getCompletedCriteria().add(id)) {
                services.eraMessages.send(sender, "admin-criteria-already");
                return;
            }
            services.countries.save();
            services.eraMessages.send(sender, "admin-criteria-completed",
                    "criteria", id, "country", target.getName());
            services.eras.checkAuto(target);
        } else {
            if (!target.getCompletedCriteria().remove(id)) {
                services.eraMessages.send(sender, "admin-criteria-not-found", "criteria", id);
                return;
            }
            services.countries.save();
            services.eraMessages.send(sender, "admin-criteria-revoked",
                    "criteria", id, "country", target.getName());
        }
    }

    private boolean hasCriteria(Country country, String id) {
        Era next = services.eras.nextEra(country);
        if (next == null) {
            return false;
        }
        for (Requirement requirement : next.getRequirements()) {
            if (requirement instanceof AdminRequirement admin && admin.getId().equalsIgnoreCase(id)) {
                return true;
            }
        }
        return false;
    }

    private void setEra(CommandSender sender, String[] args) {
        if (denied(sender, "ucucraft.countries.admin.setera")) {
            return;
        }
        if (args.length < 3) {
            services.eraMessages.send(sender, "admin-usage");
            return;
        }
        Country target = country(sender, NameArgs.join(args, 1, args.length - 1));
        if (target == null) {
            return;
        }
        String eraId = args[args.length - 1];
        Era era = services.eras.registry().byId(eraId);
        if (era == null) {
            services.eraMessages.send(sender, "admin-era-not-found", "era", eraId);
            return;
        }
        target.setEraIndex(era.getIndex());
        services.battles.spoils().eraPaid(target, null);
        target.setActiveEraMinutes(0);
        target.setEraSince(System.currentTimeMillis());
        services.countries.save();
        services.eraMessages.send(sender, "admin-era-set",
                "country", target.getName(), "era", era.getDisplay());
    }

    /** /country admin setleader <country> <player>: for a country whose leader is gone. */
    private void setLeader(CommandSender sender, String[] args) {
        if (denied(sender, "ucucraft.countries.admin.setleader")) {
            return;
        }
        if (args.length < 3) {
            services.eraMessages.send(sender, "admin-usage-setleader");
            return;
        }
        Country target = country(sender, NameArgs.join(args, 1, args.length - 1));
        if (target == null) {
            return;
        }
        String playerName = args[args.length - 1];
        java.util.UUID next = null;
        for (java.util.UUID member : target.getMembers()) {
            if (playerName.equalsIgnoreCase(org.bukkit.Bukkit.getOfflinePlayer(member).getName())) {
                next = member;
            }
        }
        if (next == null) {
            services.eraMessages.send(sender, "admin-not-member", "player", playerName, "country", target.getName());
            return;
        }
        String name = org.bukkit.Bukkit.getOfflinePlayer(next).getName();
        if (name == null) name = playerName;
        if (!target.isLeader(next)) {
            com.ucucraft.countries.command.sub.TransferSub.hand(services, target, next);
            com.ucucraft.countries.command.sub.TransferSub.announce(services, target, next, name, null);
        }
        services.eraMessages.send(sender, "admin-leader-set", "player", name, "country", target.getName());
    }

    private void setPath(CommandSender sender, String[] args) {
        if (denied(sender, "ucucraft.countries.admin.setpath")) {
            return;
        }
        if (args.length < 3) {
            services.eraMessages.send(sender, "admin-usage");
            return;
        }
        Country target = country(sender, NameArgs.join(args, 1, args.length - 1));
        if (target == null) {
            return;
        }
        String pathId = args[args.length - 1];
        if ("none".equalsIgnoreCase(pathId)) {
            services.paths.set(target, null);
            services.pathMessages.send(sender, "admin-path-cleared", "country", target.getName());
            return;
        }
        Path path = services.paths.registry().byId(pathId);
        if (path == null) {
            services.pathMessages.send(sender, "admin-path-not-found", "path", pathId);
            return;
        }
        services.paths.set(target, path.getId());
        services.pathMessages.send(sender, "admin-path-set",
                "country", target.getName(), "path", path.getDisplay());
    }

    /** setpick <country> <node> [off], or setpick <country> clear: tree nodes without the rules. */
    private void setPick(CommandSender sender, String[] args) {
        if (denied(sender, "ucucraft.countries.admin.setpath")) {
            return;
        }
        if (args.length >= 3 && "clear".equalsIgnoreCase(args[args.length - 1])) {
            Country target = services.countries.getByName(NameArgs.join(args, 1, args.length - 1));
            if (target != null) {
                target.getPathNodes().clear();
                services.countries.save();
                services.pathMessages.send(sender, "admin-picks-cleared", "country", target.getName());
                return;
            }
        }
        if (args.length < 3) {
            services.pathMessages.send(sender, "admin-usage-setnode");
            return;
        }
        boolean off = "off".equalsIgnoreCase(args[args.length - 1]) && args.length >= 4;
        int nodeArg = off ? args.length - 2 : args.length - 1;
        Country target = country(sender, NameArgs.join(args, 1, nodeArg));
        if (target == null) {
            return;
        }
        Path path = services.paths.pathOf(target);
        com.ucucraft.countries.path.PathTier node = path != null ? path.node(args[nodeArg]) : null;
        if (node == null) {
            services.pathMessages.send(sender, "path-pick-unknown-node", "node", args[nodeArg]);
            return;
        }
        if (off) {
            target.getPathNodes().remove(node.getId());
        } else {
            target.getPathNodes().add(node.getId());
        }
        services.countries.save();
        services.pathMessages.send(sender, off ? "admin-node-removed" : "admin-node-added",
                "country", target.getName(), "node", node.getDisplay());
    }

    /** What a country's path adds up to right now: picks, land, era costs, rating and raid terms. */
    private void pathInfo(CommandSender sender, String[] args) {
        if (denied(sender, "ucucraft.countries.admin.setpath")) {
            return;
        }
        if (args.length < 2) {
            services.pathMessages.send(sender, "admin-usage-setnode");
            return;
        }
        Country target = country(sender, NameArgs.join(args, 1, args.length));
        if (target == null) {
            return;
        }
        com.ucucraft.countries.path.PathRegistry registry = services.paths.registry();
        com.ucucraft.countries.path.PathRegistry.Standing standing = registry.standingOf(target);
        services.pathMessages.send(sender, "admin-path-info",
                "country", target.getName(),
                "path", String.valueOf(target.getPathId()),
                "picks", target.getPathNodes().toString(),
                "open", String.valueOf(registry.pointsLeft(target)),
                "chunks", String.valueOf(registry.claimBonus(target)),
                "cost", String.format(java.util.Locale.ROOT, "%.3f", registry.eraCostMultiplier(target)),
                "notice", String.valueOf(registry.warNoticeHours(target)),
                "shield", String.valueOf(registry.shieldMultiplier(target)),
                "standing", standing.toString(),
                "title", registry.title(target) != null ? registry.title(target).id() : "-",
                "pending", target.getPendingWars().toString());
    }

    private void uiTest(CommandSender sender, String[] args) {
        if (denied(sender, "ucucraft.countries.admin.reload") || services.menus == null) {
            return;
        }
        if (args.length > 1 && "purge".equalsIgnoreCase(args[1])) {
            int removed = services.menus.paper().purgeStrays();
            sender.sendMessage(net.kyori.adventure.text.Component.text("Removed " + removed + " leftover menu entities."));
            return;
        }
        if (args.length > 2 && ("open".equalsIgnoreCase(args[1]) || "look".equalsIgnoreCase(args[1]))) {
            Player target = services.plugin.getServer().getPlayerExact(args[2]);
            if (target == null) {
                sender.sendMessage(net.kyori.adventure.text.Component.text("No player " + args[2] + " online."));
                return;
            }
            if ("open".equalsIgnoreCase(args[1])) {
                switch (args.length > 3 ? args[3].toLowerCase(java.util.Locale.ROOT) : "hub") {
                    case "land" -> services.menus.land(target);
                    case "countries" -> services.menus.registry(target);
                    default -> services.menus.hub(target);
                }
                sender.sendMessage(net.kyori.adventure.text.Component.text(
                        services.menus.paper().overlayStatus(target)));
                return;
            }
            // Turns the player's view, as their mouse would: checks the overlay's cursor from the console.
            try {
                float yaw = args.length > 3 ? Float.parseFloat(args[3]) : 0;
                float pitch = args.length > 4 ? Float.parseFloat(args[4]) : 0;
                target.setRotation(target.getLocation().getYaw() + yaw, target.getLocation().getPitch() + pitch);
                var menu = services.menus.paper().session(target);
                sender.sendMessage(net.kyori.adventure.text.Component.text("looking at " + target.getLocation().getYaw()
                        + " / " + target.getLocation().getPitch() + (menu == null ? ", no menu" : ", hovering " + menu.hovered())));
            } catch (NumberFormatException e) {
                sender.sendMessage(net.kyori.adventure.text.Component.text("uitest look <player> <yaw> <pitch>: turns by degrees"));
            }
            return;
        }
        services.menus.selfTest(sender, args.length > 1 && "live".equalsIgnoreCase(args[1]));
    }

    /** /country admin rating <player> [value]: shows or sets a player's rating. */
    private void rating(CommandSender sender, String[] args) {
        if (denied(sender, "ucucraft.countries.admin.raids")) {
            return;
        }
        if (args.length < 2) {
            services.messages.send(sender, "admin-raid-usage");
            return;
        }
        org.bukkit.OfflinePlayer target = org.bukkit.Bukkit.getOfflinePlayerIfCached(args[1]);
        if (target == null) {
            services.messages.send(sender, "player-not-found", "player", args[1]);
            return;
        }
        if (args.length >= 3) {
            try {
                services.ratings.set(target.getUniqueId(), Double.parseDouble(args[2]));
            } catch (NumberFormatException e) {
                services.messages.send(sender, "admin-raid-usage");
                return;
            }
        }
        services.messages.send(sender, "admin-rating", "player", args[1],
                "rating", String.format(java.util.Locale.ROOT, "%.1f", services.ratings.get(target.getUniqueId())),
                "tier", services.ratings.tier(target.getUniqueId()).display());
    }

    /** /country admin grace <country> <hours|end>: grace counted from now, or ended. */
    private void grace(CommandSender sender, String[] args) {
        if (denied(sender, "ucucraft.countries.admin.raids")) {
            return;
        }
        if (args.length < 3) {
            services.messages.send(sender, "admin-raid-usage");
            return;
        }
        Country target = country(sender, NameArgs.join(args, 1, args.length - 1));
        if (target == null) {
            return;
        }
        String value = args[args.length - 1];
        if ("end".equalsIgnoreCase(value)) {
            target.setGraceEnded(true);
        } else {
            try {
                double hours = Double.parseDouble(value);
                long base = Math.max(1, services.raids.settings().graceMillis());
                // Grace runs from founding for the configured length (times the rating factor):
                // move the founding time so that it ends the given hours from now.
                double factor = services.ratings.multiplier(target);
                target.setFounded(System.currentTimeMillis() + Math.round(hours * 3_600_000L) - Math.round(base * factor));
                target.setGraceEnded(false);
            } catch (NumberFormatException e) {
                services.messages.send(sender, "admin-raid-usage");
                return;
            }
        }
        services.countries.save();
        services.messages.send(sender, "admin-raid-state", "country", target.getName(),
                "state", services.messages.text("raid-state-" + services.raids.state(target).id()));
    }

    /** /country admin shield <country> <minutes|end>. */
    private void shield(CommandSender sender, String[] args) {
        if (denied(sender, "ucucraft.countries.admin.raids")) {
            return;
        }
        if (args.length < 3) {
            services.messages.send(sender, "admin-raid-usage");
            return;
        }
        Country target = country(sender, NameArgs.join(args, 1, args.length - 1));
        if (target == null) {
            return;
        }
        String value = args[args.length - 1];
        if ("end".equalsIgnoreCase(value)) {
            target.setShieldUntil(0);
        } else {
            try {
                target.setShieldUntil(System.currentTimeMillis() + Math.round(Double.parseDouble(value) * 60_000L));
            } catch (NumberFormatException e) {
                services.messages.send(sender, "admin-raid-usage");
                return;
            }
        }
        services.countries.save();
        services.messages.send(sender, "admin-raid-state", "country", target.getName(),
                "state", services.messages.text("raid-state-" + services.raids.state(target).id()));
    }

    /** /country admin breach [player] [amount]: hands out breach charges. */
    private void breach(CommandSender sender, String[] args) {
        if (denied(sender, "ucucraft.countries.admin.raids")) {
            return;
        }
        Player target = args.length >= 2 ? services.plugin.getServer().getPlayerExact(args[1])
                : sender instanceof Player self ? self : null;
        if (target == null) {
            services.messages.send(sender, "player-not-found", "player", args.length >= 2 ? args[1] : "?");
            return;
        }
        int amount = 1;
        if (args.length >= 3) {
            try {
                amount = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                services.messages.send(sender, "admin-raid-usage");
                return;
            }
        }
        target.getInventory().addItem(services.breach.create(amount)).values()
                .forEach(left -> target.getWorld().dropItem(target.getLocation(), left));
        services.messages.send(sender, "admin-breach-given", "player", target.getName(), "amount", String.valueOf(amount));
    }

    private void reload(CommandSender sender) {
        if (denied(sender, "ucucraft.countries.admin.reload")) {
            return;
        }
        services.plugin.reloadConfig();
        services.messages.load(services.config.language());
        services.eraMessages.load(services.config.language());
        services.pathMessages.load(services.config.language());
        services.ranks.load(services.plugin.getConfig(), services.plugin.getLogger());
        var registry = services.eras.registry();
        var saved = new HashMap<Country, String>();
        for (Country country : services.countries.allSorted()) {
            var era = registry.byIndex(country.getEraIndex());
            if (era != null) saved.put(country, era.getId());
        }
        registry.load();
        saved.forEach((country, id) -> {
            var era = registry.byId(id);
            if (era != null) country.setEraIndex(era.getIndex());
        });
        services.countries.save();
        services.paths.registry().load(services.eras.registry());
        services.paths.applyRevision();
        services.relics.load(services.eras.registry());
        services.ratings.settings(com.ucucraft.countries.rating.RatingSettings.parse(
                services.plugin.getConfig(), services.plugin.getLogger()));
        services.raids.settings(com.ucucraft.countries.raid.RaidSettings.parse(
                services.plugin.getConfig(), services.plugin.getLogger()));
        services.breach.registerRecipe();
        services.battles.settings(com.ucucraft.countries.battle.BattleSettings.parse(
                services.plugin.getConfig(), services.plugin.getLogger()));
        if (services.menus != null) {
            services.menus.reload();
        }
        services.eraMessages.send(sender, "admin-reloaded");
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            String typed = args[0].toLowerCase();
            return List.of("complete", "revoke", "setera", "setleader", "setpath", "setpick", "pathinfo", "reload", "uitest",
                    "rating", "grace", "shield", "breach", "battle").stream().filter(s -> s.startsWith(typed)).toList();
        }
        if ("battle".equalsIgnoreCase(args[0])) {
            return battle.complete(args);
        }
        if (args.length == 2 && ("rating".equalsIgnoreCase(args[0]) || "breach".equalsIgnoreCase(args[0]))) {
            return null;
        }
        if (args.length > 2 && ("rating".equalsIgnoreCase(args[0]) || "breach".equalsIgnoreCase(args[0]))) {
            return List.of();
        }
        if (args.length == 2 && "uitest".equalsIgnoreCase(args[0])) {
            return List.of("live", "purge", "open", "look");
        }
        if (args.length == 3 && "uitest".equalsIgnoreCase(args[0])
                && ("open".equalsIgnoreCase(args[1]) || "look".equalsIgnoreCase(args[1]))) {
            return null;
        }
        if (args.length < 2 || "reload".equalsIgnoreCase(args[0]) || "uitest".equalsIgnoreCase(args[0])) {
            return List.of();
        }
        // The country name may span several arguments, so offer both the next word of a name
        // and the value list once the words before the last one already name a country.
        List<String> names = new ArrayList<>();
        for (Country country : services.countries.allSorted()) {
            names.add(country.getName());
        }
        List<String> suggestions = new ArrayList<>(NameArgs.completeName(names, args, 1));
        Country target = services.countries.getByName(NameArgs.join(args, 1, args.length - 1));
        if (target != null) {
            for (String value : values(args[0], target)) {
                if (value.toLowerCase().startsWith(args[args.length - 1].toLowerCase())) {
                    suggestions.add(value);
                }
            }
        }
        return suggestions;
    }

    private List<String> values(String action, Country target) {
        List<String> ids = new ArrayList<>();
        switch (action.toLowerCase()) {
            case "setleader" -> {
                for (java.util.UUID member : target.getMembers()) {
                    String name = org.bukkit.Bukkit.getOfflinePlayer(member).getName();
                    if (name != null && !target.isLeader(member)) {
                        ids.add(name);
                    }
                }
            }
            case "setera" -> {
                for (Era era : services.eras.registry().all()) {
                    ids.add(era.getId());
                }
            }
            case "setpath" -> {
                ids.add("none");
                for (Path path : services.paths.registry().all()) {
                    ids.add(path.getId());
                }
            }
            case "setpick" -> {
                ids.add("clear");
                ids.add("off");
                Path path = services.paths.pathOf(target);
                if (path != null) {
                    for (com.ucucraft.countries.path.PathBranch branch : path.getBranches()) {
                        for (com.ucucraft.countries.path.PathTier node : branch.nodes()) {
                            ids.add(node.getId());
                        }
                    }
                }
            }
            case "grace", "shield" -> ids.add("end");
            case "complete" -> {
                ids.addAll(criteriaIds(target));
                ids.addAll(services.buildings.completable(target));
            }
            case "revoke" -> {
                ids.addAll(target.getCompletedCriteria());
                ids.addAll(services.buildings.revocable(target));
            }
            default -> {
            }
        }
        return ids;
    }

    private List<String> criteriaIds(Country country) {
        List<String> ids = new ArrayList<>();
        Era next = services.eras.nextEra(country);
        if (next != null) {
            for (Requirement requirement : next.getRequirements()) {
                if (requirement instanceof AdminRequirement admin) {
                    ids.add(admin.getId());
                }
            }
        }
        return ids;
    }
}
