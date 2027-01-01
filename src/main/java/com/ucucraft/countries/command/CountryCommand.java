package com.ucucraft.countries.command;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.command.sub.AcceptSub;
import com.ucucraft.countries.command.sub.AllianceSub;
import com.ucucraft.countries.command.sub.BlocSub;
import com.ucucraft.countries.command.sub.ClaimSub;
import com.ucucraft.countries.command.sub.CreateSub;
import com.ucucraft.countries.command.sub.DisbandSub;
import com.ucucraft.countries.command.sub.EraSub;
import com.ucucraft.countries.command.sub.InfoSub;
import com.ucucraft.countries.command.sub.InviteSub;
import com.ucucraft.countries.command.sub.LeaveSub;
import com.ucucraft.countries.command.sub.ListSub;
import com.ucucraft.countries.command.sub.PathSub;
import com.ucucraft.countries.command.sub.PeaceSub;
import com.ucucraft.countries.command.sub.RenameSub;
import com.ucucraft.countries.command.sub.UnclaimSub;
import com.ucucraft.countries.command.sub.UiSub;
import com.ucucraft.countries.command.sub.VaultSub;
import com.ucucraft.countries.command.sub.WarSub;
import com.ucucraft.countries.command.sub.FlagSub;
import com.ucucraft.countries.command.sub.KickSub;
import com.ucucraft.countries.command.sub.TransferSub;
import com.ucucraft.countries.command.sub.MenuSub;
import com.ucucraft.countries.command.sub.RankSub;
import com.ucucraft.countries.menu.Menus;

public final class CountryCommand implements TabExecutor {

    private final Services services;
    private final Map<String, SubCommand> subs = new LinkedHashMap<>();

    private final AdminCommand admin;

    public CountryCommand(Services services) {
        this.services = services;
        this.admin = new AdminCommand(services);
        register(new CreateSub(services));
        register(new InviteSub(services));
        register(new AcceptSub(services));
        register(new LeaveSub(services));
        register(new DisbandSub(services));
        register(new RenameSub(services));
        register(new InfoSub(services));
        register(new ListSub(services));
        register(new EraSub(services));
        register(new com.ucucraft.countries.command.sub.BuildingSub(services));
        register(new PathSub(services));
        register(new ClaimSub(services));
        register(new UnclaimSub(services));
        register(new com.ucucraft.countries.command.sub.MoveSub(services));
        register(new VaultSub(services));
        register(new com.ucucraft.countries.command.sub.RelicSub(services));
        register(new AllianceSub(services));
        register(new BlocSub(services));
        register(new WarSub(services));
        register(new PeaceSub(services));
        register(new com.ucucraft.countries.command.sub.RaidSub(services));
        register(new com.ucucraft.countries.command.sub.BattleSub(services));
        register(new com.ucucraft.countries.command.sub.RatingSub(services));
        register(new RankSub(services, true));
        register(new RankSub(services, false));
        register(new KickSub(services));
        register(new TransferSub(services));
        register(new FlagSub(services));
        register(new MenuSub(services, "registry", Menus::registry));
        register(new MenuSub(services, "map", Menus::land));
        register(new UiSub(services));
    }

    private void register(SubCommand sub) {
        subs.put(sub.name(), sub);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (args.length > 0 && "admin".equalsIgnoreCase(args[0])) {
            return admin.onCommand(sender, command, label, Arrays.copyOfRange(args, 1, args.length));
        }
        if (!(sender instanceof Player player)) {
            services.messages.send(sender, "player-only");
            return true;
        }
        if (args.length == 0) {
            services.menus.hub(player);
            return true;
        }
        if ("help".equalsIgnoreCase(args[0])) {
            sendHelp(player);
            return true;
        }
        dispatch(player, args);
        return true;
    }

    /** Runs a subcommand as if typed; menus use this so they share every check with chat. */
    public void dispatch(Player player, String... args) {
        SubCommand sub = args.length == 0 ? null : subs.get(args[0].toLowerCase());
        if (sub == null) {
            services.messages.send(player, "unknown-subcommand");
            return;
        }
        sub.execute(player, Arrays.copyOfRange(args, 1, args.length));
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String label, @NotNull String[] args) {
        boolean isAdmin = sender.hasPermission(AdminCommand.ADMIN);
        if (args.length > 1 && "admin".equalsIgnoreCase(args[0])) {
            return isAdmin ? admin.onTabComplete(sender, command, label, Arrays.copyOfRange(args, 1, args.length)) : List.of();
        }
        if (!(sender instanceof Player player)) {
            return args.length == 1 && isAdmin && "admin".startsWith(args[0].toLowerCase()) ? List.of("admin") : List.of();
        }
        if (args.length == 1) {
            List<String> result = new ArrayList<>();
            String prefix = args[0].toLowerCase();
            if (isAdmin && "admin".startsWith(prefix)) {
                result.add("admin");
            }
            for (String name : subs.keySet()) {
                if (name.startsWith(prefix)) {
                    result.add(name);
                }
            }
            return result;
        }
        SubCommand sub = subs.get(args[0].toLowerCase());
        if (sub == null) {
            return List.of();
        }
        return sub.complete(player, Arrays.copyOfRange(args, 1, args.length));
    }

    private void sendHelp(Player player) {
        services.messages.sendRaw(player, "help-header");
        for (String key : new String[]{"create", "invite", "accept", "leave",
                "disband", "rename", "info", "list", "registry", "promote", "demote", "kick", "transfer", "flag",
                "era", "building", "path", "claim", "unclaim", "move", "map", "vault", "relic", "ally", "alliance", "war", "peace", "raid", "battle", "rating"}) {
            services.messages.sendRaw(player, "help-" + key);
        }
        if (player.hasPermission(AdminCommand.ADMIN)) {
            services.messages.sendRaw(player, "help-admin");
        }
    }
}
