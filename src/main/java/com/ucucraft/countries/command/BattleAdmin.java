package com.ucucraft.countries.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.battle.Battle;
import com.ucucraft.countries.battle.BattleManager;
import com.ucucraft.countries.battle.Side;
import com.ucucraft.countries.model.Country;

/** /country admin battle …: arranges and runs battles, and hands out their items. Works from the console. */
final class BattleAdmin {

    private static final List<String> ACTIONS = List.of("create", "list", "start", "stop", "move", "nocamp", "ally", "give");
    private static final String VERSUS = "vs";

    private final Services services;

    BattleAdmin(Services services) {
        this.services = services;
    }

    /** {@code args[0]} is "battle". */
    void run(CommandSender sender, String[] args) {
        if (!sender.hasPermission("ucucraft.countries.admin.raids")) {
            services.eraMessages.send(sender, "admin-no-permission");
            return;
        }
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        try {
            switch (action) {
                case "create" -> create(sender, args);
                case "list" -> list(sender);
                case "give" -> give(sender, args);
                case "start", "stop", "move", "nocamp", "ally" -> change(sender, action, args);
                default -> usage(sender);
            }
        } catch (NumberFormatException | IndexOutOfBoundsException e) {
            usage(sender);
        }
    }

    private void usage(CommandSender sender) {
        services.messages.send(sender, "admin-battle-usage");
    }

    /** create <attacker> vs <defender> <minutes from now> [homeland|outpost1] */
    private void create(CommandSender sender, String[] args) {
        int vs = versus(args);
        int end = args.length;
        int outpost = 0;
        String last = args[end - 1].toLowerCase(Locale.ROOT);
        if (last.equals(Battle.HOMELAND)) {
            end--;
        } else if (last.startsWith(Battle.OUTPOST)) {
            String number = last.substring(Battle.OUTPOST.length());
            outpost = number.isEmpty() ? 1 : Integer.parseInt(number);
            end--;
        }
        double minutes = Double.parseDouble(args[end - 1]);
        if (vs < 0 || end - 1 <= vs + 1) {
            usage(sender);
            return;
        }
        Country attacker = country(sender, NameArgs.join(args, 2, vs));
        Country defender = attacker != null ? country(sender, NameArgs.join(args, vs + 1, end - 1)) : null;
        if (defender == null) {
            return;
        }
        BattleManager.Arranged made = services.battles.arrange(attacker, defender,
                System.currentTimeMillis() + Math.round(minutes * 60_000), outpost, true);
        if (made.refusal() != null) {
            services.messages.send(sender, made.refusal().key(), services.battles.refusalPlaceholders(attacker, defender));
        } else {
            services.messages.send(sender, "admin-battle-created", describe(made.battle()));
        }
    }

    private static int versus(String[] args) {
        for (int i = 3; i < args.length; i++) {
            if (args[i].equalsIgnoreCase(VERSUS)) {
                return i;
            }
        }
        return -1;
    }

    private Country country(CommandSender sender, String name) {
        Country country = services.countries.getByName(name);
        if (country == null) {
            services.eraMessages.send(sender, "admin-country-not-found", "country", name);
        }
        return country;
    }

    private void list(CommandSender sender) {
        if (services.battles.all().isEmpty()) {
            services.messages.send(sender, "admin-battle-none");
        }
        for (Battle b : services.battles.all()) {
            services.messages.sendRaw(sender, b.running() ? "admin-battle-running" : "admin-battle-planned", describe(b));
        }
    }

    private String[] describe(Battle b) {
        Country attacker = services.battles.country(b, Side.ATTACK);
        Country defender = services.battles.country(b, Side.DEFEND);
        return new String[]{"id", String.valueOf(b.id), "attacker", attacker != null ? attacker.getName() : "?",
                "defender", defender != null ? defender.getName() : "?", "land", services.battles.landName(b),
                "time", services.battles.when(b.running() ? b.startedAt : b.startsAt)};
    }

    private void change(CommandSender sender, String action, String[] args) {
        Battle b = services.battles.byId(Integer.parseInt(args[2]));
        if (b == null) {
            services.messages.send(sender, "admin-battle-unknown", "id", args[2]);
            return;
        }
        if (b.running() && !action.equals("stop") && !action.equals("ally")) {
            services.messages.send(sender, "admin-battle-already-running", describe(b));
            return;
        }
        switch (action) {
            case "start" -> services.battles.startNow(b);
            case "stop" -> services.battles.stop(b, "battle-off-staff");
            case "move" -> services.battles.move(b, System.currentTimeMillis() + Math.round(Double.parseDouble(args[3]) * 60_000));
            case "nocamp" -> services.battles.waiveCamp(b);
            default -> {
                Side side = Side.valueOf(args[3].toUpperCase(Locale.ROOT));
                Country ally = country(sender, NameArgs.join(args, 4));
                if (ally == null) {
                    return;
                }
                if (!services.battles.settings().allies() || services.battles.of(ally) != null) {
                    services.messages.send(sender, "admin-battle-ally-refused", "country", ally.getName());
                    return;
                }
                services.battles.join(b, side, ally);
            }
        }
        services.messages.send(sender, "admin-battle-done", describe(b));
    }

    /** give <player> <camp|ladder> [amount] */
    private void give(CommandSender sender, String[] args) {
        Player target = services.plugin.getServer().getPlayerExact(args[2]);
        if (target == null) {
            services.messages.send(sender, "player-not-found", "player", args[2]);
            return;
        }
        int amount = args.length > 4 ? Integer.parseInt(args[4]) : 1;
        ItemStack item = switch (args[3].toLowerCase(Locale.ROOT)) {
            case "camp" -> services.battles.items().campBanner(amount);
            case "ladder" -> services.battles.items().siegeLadder(amount);
            default -> null;
        };
        if (item == null) {
            usage(sender);
            return;
        }
        target.getInventory().addItem(item).values().forEach(left -> target.getWorld().dropItem(target.getLocation(), left));
        services.messages.send(sender, "admin-battle-given", "player", target.getName(), "amount", String.valueOf(amount));
    }

    List<String> complete(String[] args) {
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        String action = args.length > 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (args.length == 2) {
            out.addAll(ACTIONS);
        } else if (action.equals("create")) {
            List<String> names = services.countries.allSorted().stream().map(Country::getName).toList();
            int vs = versus(java.util.Arrays.copyOf(args, args.length - 1));
            List<String> words = new ArrayList<>(NameArgs.completeName(names, args, vs < 0 ? 2 : vs + 1));
            Country named = services.countries.getByName(NameArgs.join(args, vs < 0 ? 2 : vs + 1, args.length - 1));
            if (named != null) {
                words.addAll(vs < 0 ? List.of(VERSUS) : List.of("30"));
            }
            return words;
        } else if (action.equals("give")) {
            if (args.length == 3) {
                return null;
            }
            if (args.length == 4) {
                out.addAll(List.of("camp", "ladder"));
            }
        } else if (args.length == 3 && !action.equals("list")) {
            services.battles.all().forEach(b -> out.add(String.valueOf(b.id)));
        } else if (action.equals("ally")) {
            if (args.length == 4) {
                out.addAll(List.of(Side.ATTACK.id(), Side.DEFEND.id()));
            } else {
                return NameArgs.completeName(services.countries.allSorted().stream().map(Country::getName).toList(), args, 4);
            }
        }
        out.removeIf(s -> !s.startsWith(typed));
        return out;
    }
}
