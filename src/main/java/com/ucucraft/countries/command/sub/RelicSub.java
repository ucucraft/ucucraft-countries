package com.ucucraft.countries.command.sub;

import java.util.List;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.command.SubCommand;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.rank.RankPermission;
import com.ucucraft.countries.relic.RelicManager;

/**
 * /country relic [place [slot] | take &lt;slot&gt; | list]: the country shrine. Without arguments it opens
 * the shrine screen. Place sets the relic held in the main hand (or in an inventory slot) in the
 * first free shrine slot; take returns one to the inventory. The leader and those who may take
 * from the vault can place and take.
 */
public final class RelicSub implements SubCommand {

    private final Services services;

    public RelicSub(Services services) {
        this.services = services;
    }

    @Override
    public String name() {
        return "relic";
    }

    @Override
    public void execute(Player player, String[] args) {
        Country country = services.countries.getByPlayer(player.getUniqueId());
        if (country == null) {
            services.messages.send(player, "not-in-country");
            return;
        }
        String action = args.length > 0 ? args[0].toLowerCase() : "";
        switch (action) {
            case "" -> services.menus.shrine(player);
            case "place" -> place(player, country, args);
            case "take" -> take(player, country, args);
            case "list" -> list(player, country);
            default -> services.messages.send(player, "relic-usage");
        }
    }

    private boolean allowed(Player player, Country country) {
        if (services.ranks.can(country, player.getUniqueId(), RankPermission.WITHDRAW)) {
            return true;
        }
        services.messages.send(player, "relic-not-allowed");
        return false;
    }

    private void place(Player player, Country country, String[] args) {
        if (!allowed(player, country)) {
            return;
        }
        int slot = player.getInventory().getHeldItemSlot();
        if (args.length > 1) {
            try {
                slot = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                services.messages.send(player, "relic-usage");
                return;
            }
        }
        if (slot < 0 || slot > 35) {
            services.messages.send(player, "relic-usage");
            return;
        }
        ItemStack stack = player.getInventory().getItem(slot);
        RelicManager relics = services.relics;
        RelicManager.Placed result = stack == null ? RelicManager.Placed.NOT_RELIC : relics.place(country, stack);
        switch (result) {
            case OK -> {
                String name = name(stack);
                stack.setAmount(stack.getAmount() - 1);
                player.getInventory().setItem(slot, stack.getAmount() > 0 ? stack : null);
                services.countries.save();
                services.messages.send(player, "relic-placed", "relic", name,
                        "strength", services.messages.text(relics.fullStrength(country) ? "relic-strength-full" : "relic-strength-half"));
            }
            case DISABLED -> services.messages.send(player, "relic-disabled");
            case NOT_RELIC -> services.messages.send(player, "relic-not-relic");
            case NO_SLOT -> services.messages.send(player, "relic-no-slot", "slots", String.valueOf(relics.slots(country)));
            case DUPLICATE -> services.messages.send(player, "relic-duplicate");
            case WAITING -> services.messages.send(player, "relic-waiting", "time", hours(earliestWait(country)));
        }
    }

    private void take(Player player, Country country, String[] args) {
        if (!allowed(player, country)) {
            return;
        }
        int slot;
        try {
            slot = Integer.parseInt(args.length > 1 ? args[1] : "") - 1;
        } catch (NumberFormatException e) {
            services.messages.send(player, "relic-usage");
            return;
        }
        ItemStack stack = services.relics.take(country, slot);
        if (stack == null) {
            services.messages.send(player, "relic-empty-slot");
            return;
        }
        player.getInventory().addItem(stack).values()
                .forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
        services.countries.save();
        services.messages.send(player, "relic-taken", "relic", name(stack), "time", hours(services.relics.waitMillis()));
    }

    private void list(Player player, Country country) {
        RelicManager relics = services.relics;
        int slots = relics.slots(country);
        services.messages.send(player, "relic-list-header", "slots", String.valueOf(slots),
                "strength", services.messages.text(relics.fullStrength(country) ? "relic-strength-full" : "relic-strength-half"));
        for (int slot = 0; slot < Math.max(slots, country.getRelics().isEmpty() ? 0 : java.util.Collections.max(country.getRelics().keySet()) + 1); slot++) {
            ItemStack stack = country.getRelics().get(slot);
            long wait = relics.waitLeft(country, slot);
            String number = String.valueOf(slot + 1);
            if (stack != null) {
                services.messages.send(player, slot < slots ? "relic-list-set" : "relic-list-closed", "slot", number, "relic", name(stack));
            } else if (wait > 0) {
                services.messages.send(player, "relic-list-waiting", "slot", number, "time", hours(wait));
            } else {
                services.messages.send(player, "relic-list-free", "slot", number);
            }
        }
    }

    private long earliestWait(Country country) {
        long best = Long.MAX_VALUE;
        for (int slot = 0; slot < services.relics.slots(country); slot++) {
            long wait = services.relics.waitLeft(country, slot);
            if (wait > 0 && !country.getRelics().containsKey(slot)) {
                best = Math.min(best, wait);
            }
        }
        return best == Long.MAX_VALUE ? 0 : best;
    }

    static String name(ItemStack stack) {
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(stack.effectiveName());
    }

    /** Hours and minutes, such as 23h 5m. */
    static String hours(long millis) {
        long minutes = Math.max(1, (millis + 59_999) / 60_000);
        return minutes >= 60 ? (minutes / 60) + "h " + (minutes % 60) + "m" : minutes + "m";
    }

    @Override
    public List<String> complete(Player player, String[] args) {
        if (args.length == 1) {
            return List.of("place", "take", "list");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("take")) {
            Country country = services.countries.getByPlayer(player.getUniqueId());
            return country == null ? List.of() : country.getRelics().keySet().stream().map(slot -> String.valueOf(slot + 1)).toList();
        }
        return List.of();
    }
}
