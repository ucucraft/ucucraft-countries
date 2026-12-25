package com.ucucraft.countries.command.sub;

import org.bukkit.entity.Player;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.battle.Battle;
import com.ucucraft.countries.battle.BattleManager;
import com.ucucraft.countries.battle.BattleSettings;
import com.ucucraft.countries.battle.Side;
import com.ucucraft.countries.command.SubCommand;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.raid.Durations;

/** /country battle: your country's planned or running battle; /country battle prize: the winner's choice. */
public final class BattleSub implements SubCommand {

    private final Services services;

    public BattleSub(Services services) {
        this.services = services;
    }

    @Override
    public String name() {
        return "battle";
    }

    @Override
    public void execute(Player player, String[] args) {
        Country own = services.countries.getByPlayer(player.getUniqueId());
        if (own == null) {
            services.messages.send(player, "not-in-country");
            return;
        }
        BattleManager battles = services.battles;
        BattleSettings settings = battles.settings();
        if (!settings.enabled()) {
            services.messages.send(player, "battle-disabled");
            return;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("prize")) {
            battles.spoils().menu().open(player);
            return;
        }
        battles.spoils().describeDebts(own, (key, line) -> services.messages.sendRaw(player, key, line));
        Battle b = battles.of(own);
        if (b == null) {
            services.messages.send(player, "battle-none");
            if (own.isLeader(player.getUniqueId()) && !own.getWars().isEmpty()
                    && org.bukkit.Bukkit.getServicesManager().isProvidedFor(com.ucucraft.countries.api.LeaderCheck.class)) {
                services.messages.send(player, "battle-none-arrange");
            }
            return;
        }
        long now = System.currentTimeMillis();
        services.messages.sendRaw(player, "battle-status-header", "attacker", battles.country(b, Side.ATTACK).getName(),
                "defender", battles.country(b, Side.DEFEND).getName(), "land", battles.landName(b));
        if (b.camp != null) {
            services.messages.sendRaw(player, "battle-status-camp", "x", String.valueOf(b.camp.x), "z", String.valueOf(b.camp.z));
        }
        if (!b.running()) {
            services.messages.sendRaw(player, "battle-status-start", "time", battles.when(b.startsAt),
                    "left", Durations.format(b.startsAt - now));
            if (!b.campSettled) {
                services.messages.sendRaw(player, b.camp == null ? "battle-status-no-camp" : "battle-status-camp-blocks",
                        "left", Durations.format(b.campBy - now), "built", String.valueOf(b.camp != null ? b.camp.built.size() : 0),
                        "need", String.valueOf(settings.camp().minBlocks()));
            }
            return;
        }
        Side side = b.sideOfCountry(own.getId());
        services.messages.sendRaw(player, "battle-status-running",
                "attack", String.valueOf(b.team(Side.ATTACK).present), "defend", String.valueOf(b.team(Side.DEFEND).present),
                "left", Durations.format(b.startedAt + settings.maxMillis() - now));
        services.messages.sendRaw(player, "battle-status-side",
                "lives", String.valueOf(battles.livesOf(b, side, player.getUniqueId())),
                "charges", String.valueOf(b.team(side).charges), "cap", cap(settings.charges()),
                "tnt", String.valueOf(b.team(Side.DEFEND).tnt), "tnt-cap", cap(settings.tnt()));
    }

    @Override
    public java.util.List<String> complete(Player player, String[] args) {
        return args.length == 1 && "prize".startsWith(args[0].toLowerCase(java.util.Locale.ROOT)) ? java.util.List.of("prize") : java.util.List.of();
    }

    private static String cap(int cap) {
        return cap > 0 ? String.valueOf(cap) : "∞";
    }
}
