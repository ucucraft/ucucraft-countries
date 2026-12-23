package com.ucucraft.countries.command.sub;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.command.SubCommand;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.rank.Rank;

/**
 * /country transfer &lt;player&gt; [confirm]: the leader hands the country to another citizen and
 * takes the rank just below leader. Without {@code confirm} it only asks.
 */
public final class TransferSub implements SubCommand {

    private final Services services;

    public TransferSub(Services services) {
        this.services = services;
    }

    @Override
    public String name() {
        return "transfer";
    }

    @Override
    public void execute(Player player, String[] args) {
        if (args.length < 1) {
            services.messages.send(player, "usage-transfer");
            return;
        }
        Country country = services.countries.getByPlayer(player.getUniqueId());
        if (country == null) {
            services.messages.send(player, "not-in-country");
            return;
        }
        if (!country.isLeader(player.getUniqueId())) {
            services.messages.send(player, "transfer-not-leader");
            return;
        }
        UUID target = Names.member(country, args[0]);
        if (target == null) {
            services.messages.send(player, "rank-not-member", "player", args[0]);
            return;
        }
        if (target.equals(player.getUniqueId())) {
            services.messages.send(player, "transfer-self");
            return;
        }
        String name = Bukkit.getOfflinePlayer(target).getName();
        if (name == null) name = args[0];
        Rank former = formerRank(services);
        if (args.length < 2 || !"confirm".equalsIgnoreCase(args[1])) {
            services.messages.send(player, "transfer-confirm", "player", name, "country", country.getName(),
                    "rank", former.display());
            return;
        }
        hand(services, country, target);
        services.messages.send(player, "transfer-you-stepped-down", "country", country.getName(), "rank", former.display());
        announce(services, country, target, name, player.getUniqueId());
    }

    /** The rank a leader steps down to: the one just below leader. */
    static Rank formerRank(Services services) {
        Rank below = services.ranks.byIndex(1);
        return below != null ? below : services.ranks.lowest();
    }

    /** The display name of {@link #formerRank}, for the menu. */
    public static String formerRankDisplay(Services services) {
        return formerRank(services).display();
    }

    /** Makes {@code next} the leader; the old leader, if still a citizen, takes {@link #formerRank}. */
    public static void hand(Services services, Country country, UUID next) {
        UUID old = country.getLeader();
        Rank former = formerRank(services);
        country.getRanks().remove(next);
        country.setLeader(next);
        if (!old.equals(next) && country.isMember(old)) {
            if (former.index() == services.ranks.lowest().index()) country.getRanks().remove(old);
            else country.getRanks().put(old, former.id());
        }
        services.countries.save();
    }

    /** Tells every online citizen but {@code skip}, and the new leader in more words. */
    public static void announce(Services services, Country country, UUID next, String name, UUID skip) {
        for (UUID member : country.getMembers()) {
            Player online = Bukkit.getPlayer(member);
            if (online == null || member.equals(skip)) continue;
            if (member.equals(next)) services.messages.send(online, "transfer-you-lead", "country", country.getName());
            else services.messages.send(online, "transfer-done", "player", name, "country", country.getName());
        }
    }

    @Override
    public List<String> complete(Player player, String[] args) {
        Country country = services.countries.getByPlayer(player.getUniqueId());
        if (country == null || !country.isLeader(player.getUniqueId())) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        if (args.length == 1) {
            for (UUID member : country.getMembers()) {
                String name = Bukkit.getOfflinePlayer(member).getName();
                if (name != null && !member.equals(player.getUniqueId())
                        && name.toLowerCase().startsWith(args[0].toLowerCase())) {
                    names.add(name);
                }
            }
        } else if (args.length == 2 && "confirm".startsWith(args[1].toLowerCase())) {
            names.add("confirm");
        }
        return names;
    }
}
