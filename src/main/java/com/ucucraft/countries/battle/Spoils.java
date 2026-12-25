package com.ucucraft.countries.battle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

import net.kyori.adventure.text.Component;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.battle.BattleRules.Outcome;
import com.ucucraft.countries.battle.BattleRules.Reason;
import com.ucucraft.countries.claim.ClaimManager;
import com.ucucraft.countries.era.Era;
import com.ucucraft.countries.era.requirement.Requirement;
import com.ucucraft.countries.era.requirement.ResourceRequirement;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.raid.Durations;
import com.ucucraft.countries.rank.RankPermission;
import com.ucucraft.countries.vault.CountryVault;

/**
 * What the winner of a battle gets: a share of the loser's vault, or some of the loser's land set
 * free. A vault too poor to pay leaves a debt, and a debt left unpaid costs the loser an era.
 */
public final class Spoils {

    /** Moments between the last blow and the menu, so the title is read first. */
    private static final long MENU_DELAY_TICKS = 80L;

    enum Choice { VAULT, LAND }

    /** An open prize. The loser's vault is sealed until it is settled. */
    static final class Prize {
        final int battle;
        final UUID winner;
        final UUID loser;
        long until;
        /** Null until the winner picks; stays null when they get both. */
        Choice choice;
        int items;
        int chunks;
        int itemsTaken;
        int chunksFreed;
        final Map<Material, Integer> owed = new LinkedHashMap<>();

        Prize(int battle, UUID winner, UUID loser, long until) {
            this.battle = battle;
            this.winner = winner;
            this.loser = loser;
            this.until = until;
        }
    }

    /** Materials a loser still owes a winner. */
    static final class Debt {
        final UUID debtor;
        final UUID creditor;
        final long due;
        final Map<Material, Integer> owed = new LinkedHashMap<>();

        Debt(UUID debtor, UUID creditor, long due) {
            this.debtor = debtor;
            this.creditor = creditor;
            this.due = due;
        }
    }

    private final Services services;
    private final BattleManager battles;
    private final PrizeMenu menu;
    private final List<Prize> prizes = new ArrayList<>();
    private final List<Debt> debts = new ArrayList<>();
    /** What each country paid to reach its era. */
    private final Map<UUID, Map<Material, Integer>> paid = new LinkedHashMap<>();

    Spoils(Services services, BattleManager battles) {
        this.services = services;
        this.battles = battles;
        this.menu = new PrizeMenu(services, this);
    }

    public PrizeMenu menu() {
        return menu;
    }

    private BattleSettings.Prize settings() {
        return battles.settings().prize();
    }

    // ---- lookups ----

    /** True while a winner is choosing from this country's vault: nothing may leave it. */
    public boolean sealed(Country country) {
        return prizes.stream().anyMatch(p -> p.loser.equals(country.getId()));
    }

    /** The country is waiting for its prize, or is being made to pay one. */
    public boolean settling(Country country) {
        return prizes.stream().anyMatch(p -> p.loser.equals(country.getId()) || p.winner.equals(country.getId()));
    }

    public boolean inDebt(Country country) {
        return debts.stream().anyMatch(d -> d.debtor.equals(country.getId()));
    }

    /** One line per debt: "12 iron ingot, 3 gold ingot", to whom, and the time left. */
    public void describeDebts(Country country, BiConsumer<String, String[]> line) {
        for (Debt d : debts) {
            Country creditor = d.debtor.equals(country.getId()) ? services.countries.getById(d.creditor) : null;
            if (creditor != null) {
                line.accept("battle-debt-line", new String[]{"country", creditor.getName(), "items", list(d.owed),
                        "left", Durations.format(Math.max(0, d.due - System.currentTimeMillis()))});
            }
        }
    }

    Prize prizeOf(UUID winner) {
        return prizes.stream().filter(p -> p.winner.equals(winner)).findFirst().orElse(null);
    }

    boolean open(Prize p) {
        return prizes.contains(p);
    }

    boolean offers(Prize p, Choice choice) {
        return settings().both() || p.choice == null || p.choice == choice;
    }

    boolean both() {
        return settings().both();
    }

    /** The leader chooses; while they are away, whoever may withdraw from the vault. */
    boolean mayChoose(Player player, Prize p) {
        Country own = services.countries.getByPlayer(player.getUniqueId());
        return own != null && own.getId().equals(p.winner) && (own.isLeader(player.getUniqueId())
                || Bukkit.getPlayer(own.getLeader()) == null && services.ranks.can(own, player.getUniqueId(), RankPermission.WITHDRAW));
    }

    static String list(Map<Material, Integer> amounts) {
        return amounts.entrySet().stream().map(e -> e.getValue() + " " + e.getKey().name().toLowerCase(java.util.Locale.ROOT).replace('_', ' '))
                .collect(Collectors.joining(", "));
    }

    // ---- after the battle ----

    /** Opens the winner's prize; false when there is nothing to win. */
    boolean won(Battle b, Outcome outcome) {
        Country winner = battles.country(b, outcome.winner());
        Country loser = battles.country(b, outcome.winner().other());
        if (winner == null || loser == null) {
            return false;
        }
        int losers = b.team(outcome.winner().other()).lives.size();
        // Staying away must not make the prize smaller than coming and losing would.
        double scale = PrizeRules.scale(b.team(outcome.winner()).lives.size(),
                outcome.reason() == Reason.NO_SHOW ? loser.getMembers().size() : losers, settings().minScale());
        Prize p = new Prize(b.id, winner.getId(), loser.getId(), System.currentTimeMillis() + settings().millis());
        Map<Material, Integer> inVault = services.vaults.get(loser).summary();
        Map<Material, Integer> floor = PrizeRules.part(paidFor(loser), settings().floorPercent() / 100 * scale);
        p.owed.putAll(PrizeRules.owed(floor, inVault));
        p.items = PrizeRules.items(PrizeRules.sum(inVault), settings().vaultPercent(), scale, PrizeRules.sum(floor), PrizeRules.sum(p.owed));
        p.chunks = PrizeRules.chunks(services.claims.count(loser.getId()), settings().chunksPercent(), settings().chunksMax(), scale);
        if (p.items == 0 && p.chunks == 0 && p.owed.isEmpty()) {
            return false;
        }
        prizes.add(p);
        battles.save();
        String left = Durations.format(settings().millis());
        tell(winner, "battle-prize-ready", "country", loser.getName(), "left", left);
        tell(loser, "battle-prize-sealed", "country", winner.getName(), "left", left);
        Bukkit.getScheduler().runTaskLater(services.plugin, () -> {
            Player leader = Bukkit.getPlayer(winner.getLeader());
            if (leader != null && !leader.isDead() && open(p)) {
                menu.open(leader, p);
            }
        }, MENU_DELAY_TICKS);
        return true;
    }

    /** The winner of this battle is still choosing. */
    public boolean settling(int battle) {
        return prizes.stream().anyMatch(p -> p.battle == battle);
    }

    /** What the country paid for its era, or what the era asks for when that wasn't recorded. */
    private Map<Material, Integer> paidFor(Country country) {
        Map<Material, Integer> known = paid.get(country.getId());
        Era era = services.eras.eraOf(country);
        if (known != null || era == null) {
            return known != null ? known : Map.of();
        }
        Map<Material, Integer> cost = new LinkedHashMap<>();
        for (Requirement r : era.getIndex() > 0 ? era.getRequirements() : List.<Requirement>of()) {
            if (r instanceof ResourceRequirement resource) {
                resource.getItems().entrySet().stream()
                        .sorted(resource.isChoice() ? Map.Entry.comparingByValue() : (a, b) -> 0)
                        .limit(resource.isChoice() ? 1 : Long.MAX_VALUE)
                        .forEach(e -> cost.merge(e.getKey(), resource.required(country, e.getValue()), Integer::sum));
            }
        }
        return cost;
    }

    /** A country advanced, or was put in an era by staff ({@code amounts} null: nothing known). */
    public void eraPaid(Country country, Map<Material, Integer> amounts) {
        if (amounts == null) {
            paid.remove(country.getId());
        } else {
            paid.put(country.getId(), new LinkedHashMap<>(amounts));
        }
        battles.save();
    }

    // ---- choosing ----

    /** Takes from one slot of the loser's vault; returns how many items moved. */
    int take(Prize p, int slot, int amount) {
        Country winner = services.countries.getById(p.winner);
        Country loser = services.countries.getById(p.loser);
        if (!open(p) || !offers(p, Choice.VAULT) || winner == null || loser == null) {
            return 0;
        }
        int moved = services.vaults.get(loser).transferTo(slot, Math.min(amount, p.items), services.vaults.get(winner));
        if (moved > 0) {
            p.choice = both() ? null : Choice.VAULT;
            p.items -= moved;
            p.itemsTaken += moved;
            services.vaults.save();
            battles.save();
        }
        return moved;
    }

    /** Whether the winner may free this chunk: at the edge of the loser's land, and not its last. */
    boolean freeable(Prize p, ChunkPos pos) {
        if (!p.loser.equals(services.claims.ownerOf(pos)) || battles.holds(pos)) {
            return false;
        }
        boolean outpost = services.claims.isOutpost(p.loser, pos);
        if (!outpost && services.claims.count(p.loser) - services.claims.outpostChunks(p.loser) <= 1) {
            return false;
        }
        return List.of(new ChunkPos(pos.world(), pos.x() + 1, pos.z()), new ChunkPos(pos.world(), pos.x() - 1, pos.z()),
                        new ChunkPos(pos.world(), pos.x(), pos.z() + 1), new ChunkPos(pos.world(), pos.x(), pos.z() - 1)).stream()
                .anyMatch(next -> !p.loser.equals(services.claims.ownerOf(next)));
    }

    /** The winner wants the vault although it holds nothing to take: what is owed becomes the prize. */
    void takeDebt(Prize p) {
        p.choice = both() ? null : Choice.VAULT;
        settle(p);
    }

    ClaimManager.Result free(Prize p, ChunkPos pos) {
        Country loser = services.countries.getById(p.loser);
        if (!open(p) || !offers(p, Choice.LAND) || p.chunks <= 0 || loser == null || !freeable(p, pos)) {
            return ClaimManager.Result.NOT_OWNER;
        }
        ClaimManager.Result result = services.claims.unclaim(loser, pos);
        if (result == ClaimManager.Result.OK) {
            p.choice = both() ? null : Choice.LAND;
            p.chunks--;
            p.chunksFreed++;
            battles.save();
        }
        return result;
    }

    /** Closes the prize: the rest of a vault share is filled with random stacks, a shortfall becomes a debt. */
    void settle(Prize p) {
        if (!prizes.remove(p)) {
            return;
        }
        Country winner = services.countries.getById(p.winner);
        Country loser = services.countries.getById(p.loser);
        menu.close(p);
        if (winner == null || loser == null) {
            battles.save();
            battles.fire(p.battle, true, List.of(services.messages.component("battle-prize-gone")));
            return;
        }
        List<Component> taken = new ArrayList<>();
        if (both() || p.choice != Choice.LAND) {
            p.itemsTaken += moveRandom(services.vaults.get(loser), services.vaults.get(winner), p.items);
            services.vaults.save();
            // The vault may hold more of it by now, but the debt is what was missing at the end of the battle.
            if (!p.owed.isEmpty()) {
                Debt debt = new Debt(p.loser, p.winner, System.currentTimeMillis() + settings().debtMillis());
                debt.owed.putAll(p.owed);
                debts.add(debt);
            }
        }
        battles.save();
        if (p.itemsTaken > 0) {
            taken.add(tellBoth(winner, loser, "battle-prize-items", "amount", String.valueOf(p.itemsTaken)));
        }
        if (p.chunksFreed > 0) {
            taken.add(tellBoth(winner, loser, "battle-prize-chunks", "amount", String.valueOf(p.chunksFreed)));
        }
        if (inDebt(loser) && !p.owed.isEmpty() && (both() || p.choice != Choice.LAND)) {
            taken.add(tellBoth(winner, loser, "battle-debt-new", "items", list(p.owed), "left", Durations.format(settings().debtMillis())));
        }
        if (taken.isEmpty()) {
            taken.add(services.messages.component("battle-prize-nothing", "winner", winner.getName()));
        }
        battles.fire(p.battle, true, taken);
        // Whatever of it is in the vault already goes over at once.
        pay(loser);
    }

    /** Moves up to {@code amount} items, stack by stack in random order. */
    private static int moveRandom(CountryVault from, CountryVault to, int amount) {
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < from.size(); i++) {
            if (from.get(i) != null) {
                slots.add(i);
            }
        }
        Collections.shuffle(slots);
        int moved = 0;
        for (int slot : slots) {
            moved += from.transferTo(slot, amount - moved, to);
        }
        return moved;
    }

    /** The attackers never set up their camp: part of their vault goes to the defenders. Null when it was empty. */
    Component forfeit(Country attacker, Country defender) {
        CountryVault from = services.vaults.get(attacker);
        int amount = PrizeRules.items(PrizeRules.sum(from.summary()), settings().forfeitPercent(), 1, 0, 0);
        int moved = moveRandom(from, services.vaults.get(defender), amount);
        if (moved == 0) {
            return null;
        }
        services.vaults.save();
        return tellBoth(defender, attacker, "battle-forfeit", "amount", String.valueOf(moved));
    }

    // ---- debts ----

    /** Passes what the country owes from its vault to its creditors; returns how many items went. */
    public int pay(Country debtor) {
        int total = 0;
        for (Debt d : List.copyOf(debts)) {
            Country creditor = services.countries.getById(d.creditor);
            if (!d.debtor.equals(debtor.getId()) || creditor == null || sealed(debtor)) {
                continue;
            }
            CountryVault from = services.vaults.get(debtor);
            CountryVault to = services.vaults.get(creditor);
            int moved = 0;
            for (Material m : List.copyOf(d.owed.keySet())) {
                for (int slot = 0; slot < from.size() && d.owed.containsKey(m); slot++) {
                    ItemStack stack = from.get(slot);
                    if (stack != null && stack.getType() == m) {
                        int part = from.transferTo(slot, d.owed.get(m), to);
                        moved += part;
                        d.owed.computeIfPresent(m, (k, left) -> left > part ? Integer.valueOf(left - part) : null);
                    }
                }
            }
            if (moved > 0) {
                total += moved;
                services.vaults.save();
                if (d.owed.isEmpty()) {
                    debts.remove(d);
                    tellBoth(creditor, debtor, "battle-debt-paid");
                }
                battles.save();
            }
        }
        return total;
    }

    void tick(long now) {
        for (Prize p : List.copyOf(prizes)) {
            boolean nothingLeft = !(offers(p, Choice.VAULT) && p.items > 0) && !(offers(p, Choice.LAND) && p.chunks > 0);
            if (now >= p.until || nothingLeft || services.countries.getById(p.winner) == null || services.countries.getById(p.loser) == null) {
                settle(p);
            }
        }
        for (Debt d : List.copyOf(debts)) {
            Country debtor = services.countries.getById(d.debtor);
            if (debtor == null || services.countries.getById(d.creditor) == null) {
                debts.remove(d);
                battles.save();
            } else if (now >= d.due && !sealed(debtor)) {
                overdue(d, debtor);
            }
        }
        paid.keySet().removeIf(id -> services.countries.getById(id) == null);
    }

    private void overdue(Debt d, Country debtor) {
        pay(debtor);
        if (!debts.remove(d)) {
            return;
        }
        // Everything owed may be there and only the creditor's vault too full to take it.
        CountryVault vault = services.vaults.get(debtor);
        boolean ready = d.owed.entrySet().stream().allMatch(e -> vault.count(e.getKey()) >= e.getValue());
        if (ready) {
            d.owed.forEach(vault::remove);
            services.vaults.save();
            tellBoth(services.countries.getById(d.creditor), debtor, "battle-debt-paid");
        } else if (services.eras.dropBack(debtor)) {
            paid.remove(debtor.getId());
            services.messages.broadcast("battle-debt-dropped", "country", debtor.getName(),
                    "creditor", services.countries.getById(d.creditor).getName(), "era", services.eras.eraOf(debtor).getDisplay());
        }
        battles.save();
    }

    // ---- telling people ----

    private void tell(Country country, String key, String... placeholders) {
        for (UUID member : country.getMembers()) {
            Player p = Bukkit.getPlayer(member);
            if (p != null) {
                services.messages.send(p, key, placeholders);
            }
        }
    }

    /** Returns what was said. */
    private Component tellBoth(Country winner, Country loser, String key, String... placeholders) {
        String[] all = java.util.Arrays.copyOf(placeholders, placeholders.length + 4);
        all[placeholders.length] = "winner";
        all[placeholders.length + 1] = winner.getName();
        all[placeholders.length + 2] = "loser";
        all[placeholders.length + 3] = loser.getName();
        tell(winner, key, all);
        tell(loser, key, all);
        return services.messages.component(key, all);
    }

    void joined(Player player) {
        Country own = services.countries.getByPlayer(player.getUniqueId());
        if (own == null) {
            return;
        }
        Prize p = prizeOf(own.getId());
        if (p != null && mayChoose(player, p)) {
            services.messages.send(player, "battle-prize-ready", "country", services.countries.getById(p.loser).getName(),
                    "left", Durations.format(Math.max(0, p.until - System.currentTimeMillis())));
        }
        describeDebts(own, (key, args) -> services.messages.send(player, key, args));
    }

    // ---- saving ----

    void load(BattleStorage.Data data, long down) {
        for (Prize p : data.prizes) {
            p.until += Math.max(0, down);
            prizes.add(p);
        }
        debts.addAll(data.debts);
        paid.putAll(data.paid);
    }

    void store(BattleStorage.Data data) {
        data.prizes.addAll(prizes);
        data.debts.addAll(debts);
        data.paid.putAll(paid);
    }
}
