package com.ucucraft.countries.command.sub;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.entity.Player;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.command.SubCommand;
import com.ucucraft.countries.config.Messages;
import com.ucucraft.countries.era.Era;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.path.Path;
import com.ucucraft.countries.path.PathManager.AbilityResult;
import com.ucucraft.countries.path.PathManager.ChoiceResult;
import com.ucucraft.countries.path.PathTier;
import com.ucucraft.countries.path.buff.AbilityBuff;

public final class PathSub implements SubCommand {

    private final Services services;

    public PathSub(Services services) {
        this.services = services;
    }

    private Messages lang() {
        return services.pathMessages;
    }

    @Override
    public String name() {
        return "path";
    }

    @Override
    public void execute(Player player, String[] args) {
        if (!services.paths.enabled()) {
            lang().send(player, services.paths.registry().isEmpty() ? "path-none-defined" : "path-disabled");
            return;
        }
        String action = args.length > 0 ? args[0].toLowerCase() : "";
        switch (action) {
            case "" -> current(player);
            case "list" -> list(player);
            case "info" -> info(player, args);
            case "choose" -> choose(player, args);
            case "use" -> use(player, args);
            case "pick" -> pick(player, args);
            case "respec" -> respec(player);
            case "tree" -> tree(player, args);
            default -> lang().send(player, "usage-paths");
        }
    }

    private Country requireCountry(Player player) {
        Country country = services.countries.getByPlayer(player.getUniqueId());
        if (country == null) {
            lang().send(player, "path-no-country");
        }
        return country;
    }

    private void current(Player player) {
        Country country = requireCountry(player);
        if (country == null) {
            return;
        }
        Path path = services.paths.pathOf(country);
        if (path == null) {
            lang().send(player, "path-current-none");
            return;
        }
        lang().sendRaw(player, "path-current", "path", path.getDisplay());
        for (PathTier tier : path.getTiers()) {
            boolean unlocked = tier.getEraIndex() <= country.getEraIndex();
            String era = eraDisplay(tier);
            lang().sendRaw(player, unlocked ? "path-tier-unlocked" : "path-tier-locked",
                    "tier", tier.getDisplay(), "era", era);
            if (unlocked) {
                for (String line : tier.getDescription()) {
                    lang().sendRaw(player, "path-tier-line", "text", line);
                }
            }
        }
        if (country.isFreePathChoice()) {
            lang().sendRaw(player, "path-free-choice-waiting");
        }
        branches(player, country, path);
        PathTier next = services.paths.registry().next(country);
        if (next != null) {
            lang().sendRaw(player, "path-next-unlock", "tier", next.getDisplay(), "era", eraDisplay(next));
        } else {
            lang().sendRaw(player, "path-no-more-tiers");
        }
        abilities(player, country);
    }

    /** The branch tree in chat: points, the nodes taken, and the nodes that can be taken next. */
    private void branches(Player player, Country country, Path path) {
        if (path.nodes().isEmpty()) {
            return;
        }
        com.ucucraft.countries.path.PathRegistry registry = services.paths.registry();
        com.ucucraft.countries.path.PathBranch title = registry.title(country);
        if (title != null) {
            lang().sendRaw(player, "path-branches-header-title", "title", title.display());
        } else {
            lang().sendRaw(player, "path-branches-header");
        }
        lang().sendRaw(player, "path-tree-points", "left", String.valueOf(registry.pointsLeft(country)),
                "spent", String.valueOf(registry.taken(country).size()),
                "total", String.valueOf(registry.points(country)));
        for (PathTier node : registry.taken(country)) {
            lang().sendRaw(player, "path-node-taken", "node", node.getDisplay(),
                    "branch", branchName(path, node));
        }
        if (registry.pointsLeft(country) > 0) {
            for (PathTier node : registry.reachable(country)) {
                lang().sendRaw(player, "path-node-open", "node", node.getDisplay(),
                        "branch", branchName(path, node), "id", node.getId());
            }
        }
    }

    private void tree(Player player, String[] args) {
        Country country;
        if (args.length > 1) {
            country = services.countries.getByName(Names.join(args, 1));
            if (country == null) {
                services.messages.send(player, "country-not-found", "country", Names.join(args, 1));
                return;
            }
        } else {
            country = requireCountry(player);
            if (country == null) {
                return;
            }
        }
        Path path = services.paths.pathOf(country);
        if (path == null) {
            lang().send(player, "path-tree-none", "country", country.getName());
            return;
        }
        lang().sendRaw(player, "path-tree-header", "country", country.getName(), "path", path.getDisplay());
        com.ucucraft.countries.path.PathRegistry registry = services.paths.registry();
        lang().sendRaw(player, "path-tree-points", "left", String.valueOf(registry.pointsLeft(country)),
                "spent", String.valueOf(registry.taken(country).size()),
                "total", String.valueOf(registry.points(country)));
        treeRows(player, country, path);
    }

    /** Every node of the path, with how it stands for the country that walks it; {@code country} may be null. */
    private void treeRows(Player player, Country country, Path path) {
        if (path.getRoot() != null) {
            row(player, country, path, path.getRoot());
        }
        for (com.ucucraft.countries.path.PathBranch branch : path.getBranches()) {
            lang().sendRaw(player, country == null ? "path-tree-branch-plain" : "path-tree-branch", "branch", branch.display(),
                    "count", country == null ? "" : String.valueOf(services.paths.registry().picksIn(country, branch.id())));
            for (PathTier node : branch.nodes()) {
                row(player, country, path, node);
            }
        }
    }

    private void row(Player player, Country country, Path path, PathTier node) {
        String key = country == null ? "path-tree-row-locked"
                : country.getPathNodes().contains(node.getId()) ? "path-tree-row-taken"
                : services.paths.registry().reachable(country, node) ? "path-tree-row-open" : "path-tree-row-locked";
        String needs = node.getRequires().isEmpty() ? ""
                : lang().text("path-tree-after", "parents", parents(path, node));
        lang().sendRaw(player, key, "node", node.getDisplay(), "id", node.getId(), "era", eraDisplay(node),
                "needs", needs, "text", String.join(" ", node.getDescription()));
    }

    /** The branch a node belongs to; the root goes by the path's own name. */
    private static String branchName(Path path, PathTier node) {
        com.ucucraft.countries.path.PathBranch branch = path.branchOf(node.getId());
        return branch != null ? branch.display() : path.getDisplay();
    }

    /** "Tempo or Heavy Hand": the node's parents by name. */
    private String parents(Path path, PathTier node) {
        List<String> names = new ArrayList<>();
        for (String id : node.getRequires()) {
            PathTier parent = path.node(id);
            names.add(parent != null ? parent.getDisplay() : id);
        }
        return String.join(lang().text("path-tree-or"), names);
    }

    private void pick(Player player, String[] args) {
        Country country = requireCountry(player);
        if (country == null) {
            return;
        }
        if (args.length < 2) {
            lang().send(player, "usage-path-pick-node");
            return;
        }
        if (services.paths.registry().leaderOnly() && !country.isLeader(player.getUniqueId())) {
            lang().send(player, "path-pick-not-leader");
            return;
        }
        String nodeId = args[1];
        com.ucucraft.countries.path.PathManager.PickResult result = services.paths.pick(country, nodeId);
        com.ucucraft.countries.path.PathRegistry registry = services.paths.registry();
        Path path = services.paths.pathOf(country);
        PathTier node = path != null ? path.node(nodeId) : null;
        com.ucucraft.countries.path.PathBranch branch = node != null ? path.branchOf(node.getId()) : null;
        switch (result) {
            case DISABLED -> lang().send(player, "path-disabled");
            case NO_PATH -> lang().send(player, "path-current-none");
            case NO_BRANCHES -> lang().send(player, "path-no-branches");
            case UNKNOWN_NODE -> lang().send(player, "path-pick-unknown-node", "node", nodeId);
            case ALREADY_PICKED -> lang().send(player, "path-pick-taken", "node", node.getDisplay());
            case NOT_REACHED -> lang().send(player, "path-pick-not-reached", "era", eraDisplay(node));
            case NEEDS_PARENT -> lang().send(player, "path-pick-needs-parent", "node", node.getDisplay(),
                    "parents", parents(path, node));
            case EXCLUDED -> lang().send(player, "path-pick-excluded", "node", node.getDisplay());
            case NO_POINTS -> lang().send(player, "path-pick-no-points");
            case OK -> {
                for (Player member : services.paths.online(country)) {
                    lang().send(member, "path-node-picked", "player", player.getName(), "node", node.getDisplay(),
                            "branch", branchName(path, node));
                }
                com.ucucraft.countries.path.PathBranch title = registry.title(country);
                if (title != null && branch != null && registry.picksIn(country, title.id()) == registry.titlePicks()
                        && title.id().equals(branch.id())) {
                    lang().broadcast("path-title-earned", "country", country.getName(), "title", title.display());
                }
            }
        }
    }

    private void respec(Player player) {
        Country country = requireCountry(player);
        if (country == null) {
            return;
        }
        if (services.paths.registry().leaderOnly() && !country.isLeader(player.getUniqueId())) {
            lang().send(player, "path-pick-not-leader");
            return;
        }
        switch (services.paths.respec(player, country)) {
            case NOTHING -> lang().send(player, "path-respec-nothing");
            case AT_WAR -> lang().send(player, "path-respec-war");
            case COOLDOWN -> lang().send(player, "path-respec-cooldown",
                    "time", time(services.paths.respecCooldownLeft(country)));
            case COST -> lang().send(player, "path-respec-cost", "cost", services.paths.costText());
            case FREE, PAID -> {
                for (Player member : services.paths.online(country)) {
                    lang().send(member, "path-respec-done", "player", player.getName());
                }
            }
        }
    }

    private void abilities(Player player, Country country) {
        List<AbilityBuff> abilities = services.paths.abilities(country);
        if (abilities.isEmpty()) {
            return;
        }
        lang().sendRaw(player, "path-abilities-header");
        for (AbilityBuff ability : abilities) {
            long left = services.paths.cooldownLeft(country, ability, player);
            if (left <= 0) {
                lang().sendRaw(player, "path-ability-ready",
                        "ability", ability.display(), "id", ability.id());
            } else {
                lang().sendRaw(player, "path-ability-cooling",
                        "ability", ability.display(), "time", time(left));
            }
        }
    }

    private void list(Player player) {
        Country country = services.countries.getByPlayer(player.getUniqueId());
        String own = country != null ? country.getPathId() : null;
        lang().sendRaw(player, "path-list-header");
        for (Path path : services.paths.registry().all()) {
            boolean mine = path.getId().equalsIgnoreCase(own);
            lang().sendRaw(player, mine ? "path-list-current" : "path-list-entry",
                    "id", path.getId(), "path", path.getDisplay());
            for (String line : path.getDescription()) {
                lang().sendRaw(player, "path-list-line", "text", line);
            }
        }
        lang().sendRaw(player, "path-list-footer");
    }

    private void info(Player player, String[] args) {
        if (args.length < 2) {
            lang().send(player, "usage-paths");
            return;
        }
        Path path = services.paths.registry().byId(args[1]);
        if (path == null) {
            lang().send(player, "path-unknown", "path", args[1]);
            return;
        }
        lang().sendRaw(player, "path-info-header", "path", path.getDisplay());
        for (String line : path.getDescription()) {
            lang().sendRaw(player, "path-list-line", "text", line);
        }
        Country country = services.countries.getByPlayer(player.getUniqueId());
        int era = country != null ? country.getEraIndex() : -1;
        for (PathTier tier : path.getTiers()) {
            lang().sendRaw(player, tier.getEraIndex() <= era ? "path-tier-unlocked" : "path-tier-locked",
                    "tier", tier.getDisplay(), "era", eraDisplay(tier));
            for (String line : tier.getDescription()) {
                lang().sendRaw(player, "path-tier-line", "text", line);
            }
        }
        treeRows(player, country != null && path == services.paths.pathOf(country) ? country : null, path);
    }

    private void choose(Player player, String[] args) {
        Country country = requireCountry(player);
        if (country == null) {
            return;
        }
        if (args.length < 2) {
            lang().send(player, "usage-paths");
            return;
        }
        if (services.paths.registry().leaderOnly() && !country.isLeader(player.getUniqueId())) {
            lang().send(player, "path-not-leader");
            return;
        }
        ChoiceResult result = services.paths.choose(country, args[1]);
        switch (result) {
            case DISABLED -> lang().send(player, "path-disabled");
            case UNKNOWN -> lang().send(player, "path-unknown", "path", args[1]);
            case SAME -> lang().send(player, "path-already-walking", "path", services.paths.pathOf(country).getDisplay());
            case AT_WAR -> lang().send(player, "path-choose-war");
            case LOCKED -> lang().send(player, "path-already-chosen",
                    "path", services.paths.pathOf(country).getDisplay());
            case OK -> {
                String display = services.paths.pathOf(country).getDisplay();
                if (services.paths.registry().announceChoice()) {
                    lang().broadcast("path-announce-chosen", "country", country.getName(), "path", display);
                } else {
                    lang().send(player, "path-chosen", "path", display);
                }
            }
        }
    }

    private void use(Player player, String[] args) {
        Country country = requireCountry(player);
        if (country == null) {
            return;
        }
        if (services.paths.abilities(country).isEmpty()) {
            lang().send(player, "ability-none");
            return;
        }
        if (args.length < 2) {
            abilities(player, country);
            return;
        }
        String id = args[1];
        AbilityBuff ability = services.paths.ability(country, id);
        AbilityResult result = services.paths.use(player, country, id, args.length > 2 ? args[2] : null);
        switch (result) {
            case UNKNOWN -> lang().send(player, "ability-unknown", "ability", id);
            case ON_COOLDOWN -> lang().send(player, "ability-cooldown", "ability", ability.display(),
                    "time", time(services.paths.cooldownLeft(country, ability, player)));
            case NEEDS_PLAYER -> lang().send(player, "ability-needs-player", "ability", ability.display(), "id", ability.id());
            case NOT_CITIZEN -> lang().send(player, "ability-not-citizen", "player", args[2]);
            case UNAVAILABLE -> lang().send(player, "ability-unavailable", "ability", ability.display());
            case OK -> {
            }
        }
    }

    private String eraDisplay(PathTier tier) {
        Era era = services.eras.registry().byId(tier.getEraId());
        return era != null ? era.getDisplay() : tier.getEraId();
    }

    private String time(long seconds) {
        long minutes = seconds / 60;
        return minutes > 0 ? minutes + "m " + seconds % 60 + "s" : seconds + "s";
    }

    @Override
    public List<String> complete(Player player, String[] args) {
        if (args.length == 1) {
            return Diplo.filter(List.of("list", "info", "choose", "use", "pick", "respec", "tree"), args[0]);
        }
        if (args.length == 2) {
            if ("use".equalsIgnoreCase(args[0])) {
                Country country = services.countries.getByPlayer(player.getUniqueId());
                List<String> ids = new ArrayList<>();
                if (country != null) {
                    for (AbilityBuff ability : services.paths.abilities(country)) {
                        ids.add(ability.id());
                    }
                }
                return Diplo.filter(ids, args[1]);
            }
            if ("pick".equalsIgnoreCase(args[0])) {
                Country country = services.countries.getByPlayer(player.getUniqueId());
                List<String> ids = new ArrayList<>();
                if (country != null) {
                    for (PathTier node : services.paths.registry().reachable(country)) {
                        ids.add(node.getId());
                    }
                }
                return Diplo.filter(ids, args[1]);
            }
            if ("tree".equalsIgnoreCase(args[0])) {
                Country own = services.countries.getByPlayer(player.getUniqueId());
                return Diplo.filter(own != null ? Diplo.otherCountryNames(services, own)
                        : new ArrayList<>(services.countries.all().stream().map(Country::getName).toList()), args[1]);
            }
            if ("info".equalsIgnoreCase(args[0]) || "choose".equalsIgnoreCase(args[0])) {
                List<String> ids = new ArrayList<>();
                for (Path path : services.paths.registry().all()) {
                    ids.add(path.getId());
                }
                return Diplo.filter(ids, args[1]);
            }
        }
        return List.of();
    }
}
