package com.ucucraft.countries.era.requirement;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.inventory.ItemStack;

import com.ucucraft.countries.era.CustomItems;
import com.ucucraft.countries.era.Unlock;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.path.PathRegistry;
import com.ucucraft.countries.vault.CountryVault;
import com.ucucraft.countries.vault.VaultManager;

/** Custom items (mob drops) from the vault; the first fully funded option pays. */
public final class TrophyRequirement implements Requirement {

    private final VaultManager vaults;
    private final PathRegistry paths;
    private final Map<String, Integer> items;

    public TrophyRequirement(VaultManager vaults, PathRegistry paths, Map<String, Integer> items) {
        this.vaults = vaults;
        this.paths = paths;
        this.items = items;
    }

    /** Custom item id to the configured amount. */
    public Map<String, Integer> getItems() {
        return items;
    }

    public int required(Country country, int amount) {
        return Math.max(1, (int) Math.ceil(amount * paths.eraCostMultiplier(country)));
    }

    public int have(Country country, String id) {
        return count(vaults.get(country), id);
    }

    static int count(CountryVault vault, String id) {
        int total = 0;
        for (ItemStack stack : vault.raw()) {
            if (stack != null && id.equals(Unlock.customId(stack))) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    @Override
    public String type() {
        return "trophy";
    }

    @Override
    public boolean isMet(Country country) {
        return items.entrySet().stream().anyMatch(e -> have(country, e.getKey()) >= required(country, e.getValue()));
    }

    @Override
    public String progress(Country country) {
        List<String> parts = new ArrayList<>();
        items.forEach((id, amount) -> {
            int needed = required(country, amount);
            parts.add(name(id) + " " + Math.min(have(country, id), needed) + "/" + needed);
        });
        return String.join(" / ", parts);
    }

    @Override
    public double fraction(Country country) {
        return items.entrySet().stream()
                .mapToDouble(e -> Math.min(1, have(country, e.getKey()) / (double) required(country, e.getValue())))
                .max().orElse(1);
    }

    @Override
    public String descriptionKey() {
        return "era-req-trophy";
    }

    @Override
    public String[] placeholders(Country country) {
        return new String[]{"items", progress(country)};
    }

    @Override
    public void consume(Country country) {
        CountryVault vault = vaults.get(country);
        for (Map.Entry<String, Integer> entry : items.entrySet()) {
            int left = required(country, entry.getValue());
            if (count(vault, entry.getKey()) < left) {
                continue;
            }
            for (int slot = 0; slot < vault.size() && left > 0; slot++) {
                ItemStack stack = vault.get(slot);
                if (stack == null || !entry.getKey().equals(Unlock.customId(stack))) {
                    continue;
                }
                int taken = Math.min(left, stack.getAmount());
                left -= taken;
                if (taken == stack.getAmount()) {
                    vault.set(slot, null);
                } else {
                    stack.setAmount(stack.getAmount() - taken);
                }
            }
            return;
        }
    }

    /** The item's own name without its colour, or its id when UCUCraft Items is absent. */
    public static String name(String id) {
        ItemStack stack = CustomItems.create(id);
        Component name = stack == null ? null : stack.effectiveName();
        return name == null ? id.replace('_', ' ')
                : MiniMessage.miniMessage().stripTags(MiniMessage.miniMessage().serialize(name));
    }
}
