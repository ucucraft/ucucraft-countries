package com.ucucraft.countries.api.impl;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.BattleService;
import com.ucucraft.countries.battle.Battle;
import com.ucucraft.countries.battle.BattleManager;
import com.ucucraft.countries.battle.BattleRules;
import com.ucucraft.countries.battle.BattleRules.Refusal;
import com.ucucraft.countries.battle.Side;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.raid.Durations;

/** Puts {@link BattleManager} behind the public {@link BattleService}. */
final class BattleServiceImpl implements BattleService {

    private final Services services;

    BattleServiceImpl(Services services) {
        this.services = services;
    }

    private BattleManager battles() {
        return services.battles;
    }

    @Override
    public boolean enabled() {
        return battles().settings().enabled();
    }

    @Override
    public ZoneId zone() {
        return battles().settings().zone();
    }

    @Override
    public List<String> lands(UUID country) {
        Country c = services.countries.getById(country);
        List<String> lands = new ArrayList<>();
        if (c != null) {
            lands.add(Battle.HOMELAND);
            for (int i = 1; i <= battles().outposts(c).size(); i++) {
                lands.add(Battle.OUTPOST + i);
            }
        }
        return lands;
    }

    @Override
    public boolean open(int battle) {
        return battles().byId(battle) != null || battles().spoils().settling(battle);
    }

    @Override
    public Leaders leaders(int battle) {
        Battle b = battles().byId(battle);
        Country attacker = b != null ? battles().country(b, Side.ATTACK) : null;
        Country defender = b != null ? battles().country(b, Side.DEFEND) : null;
        return attacker != null && defender != null ? new Leaders(attacker.getLeader(), defender.getLeader()) : null;
    }

    @Override
    public long counterUntil(int battle) {
        Battle b = battles().byId(battle);
        long until = b != null && !b.running() && !b.countered ? BattleRules.counterUntil(b, battles().settings()) : 0;
        return until > System.currentTimeMillis() ? until : 0;
    }

    @Override
    public Answer arrange(UUID leader, UUID defender, long startsAt, String land) {
        Country attacker = services.countries.getByPlayer(leader);
        Country target = services.countries.getById(defender);
        if (attacker == null || !attacker.isLeader(leader)) {
            return refused(Refusal.NOT_LEADER, attacker, target);
        }
        int outpost = outpost(land);
        if (target == null || outpost < 0) {
            return refused(Refusal.NO_LAND, attacker, target);
        }
        BattleManager.Arranged made = battles().arrange(attacker, target, startsAt, outpost, false);
        if (made.refusal() != null) {
            return refused(made.refusal(), attacker, target);
        }
        Battle b = made.battle();
        return new Answer(b.id, services.messages.component("battle-arranged", "attacker", attacker.getName(), "defender", target.getName(),
                "land", battles().landName(b), "time", battles().when(startsAt),
                "left", Durations.format(startsAt - System.currentTimeMillis())));
    }

    /** 0 for the homeland, the outpost's number, or -1 for anything else. */
    static int outpost(String land) {
        String id = land.toLowerCase(Locale.ROOT);
        if (id.equals(Battle.HOMELAND)) {
            return 0;
        }
        return id.matches(Battle.OUTPOST + "[1-9][0-9]{0,2}") ? Integer.parseInt(id.substring(Battle.OUTPOST.length())) : -1;
    }

    @Override
    public Answer counter(int battle, UUID leader, long startsAt) {
        Battle b = battles().byId(battle);
        if (b == null) {
            return refused(Refusal.GONE, null, null);
        }
        Country defender = battles().country(b, Side.DEFEND);
        Refusal refusal = defender == null || !defender.isLeader(leader) ? Refusal.NOT_DEFENDER : battles().counter(b, startsAt);
        return refusal != null ? refused(refusal, b) : moved(b);
    }

    @Override
    public Answer move(int battle, long startsAt) {
        Battle b = battles().byId(battle);
        if (b == null) {
            return refused(Refusal.GONE, null, null);
        }
        if (b.running() || startsAt <= System.currentTimeMillis()) {
            return refused(b.running() ? Refusal.RUNNING : Refusal.PAST, b);
        }
        battles().move(b, startsAt);
        return moved(b);
    }

    @Override
    public Answer cancel(int battle) {
        Battle b = battles().byId(battle);
        if (b == null) {
            return refused(Refusal.GONE, null, null);
        }
        Answer done = new Answer(b.id, services.messages.component("battle-off-staff",
                "attacker", name(battles().country(b, Side.ATTACK)), "defender", name(battles().country(b, Side.DEFEND))));
        battles().stop(b, "battle-off-staff");
        return done;
    }

    private Answer moved(Battle b) {
        return new Answer(b.id, services.messages.component("battle-moved", "time", battles().when(b.startsAt),
                "left", Durations.format(b.startsAt - System.currentTimeMillis())));
    }

    private Answer refused(Refusal refusal, Battle b) {
        return refused(refusal, battles().country(b, Side.ATTACK), battles().country(b, Side.DEFEND));
    }

    private Answer refused(Refusal refusal, Country attacker, Country defender) {
        return new Answer(0, services.messages.component(refusal.key(), battles().refusalPlaceholders(attacker, defender)));
    }

    private static String name(Country country) {
        return country != null ? country.getName() : "?";
    }
}
