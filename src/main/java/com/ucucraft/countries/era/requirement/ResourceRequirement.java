package com.ucucraft.countries.era.requirement;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.bukkit.Material;

import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.path.PathRegistry;
import com.ucucraft.countries.vault.CountryVault;
import com.ucucraft.countries.vault.VaultManager;

public final class ResourceRequirement implements Requirement {

    private final VaultManager vaults;
    private final PathRegistry paths;
    private final Map<Material, Integer> items;

    private final boolean choice;

    public ResourceRequirement(VaultManager vaults, PathRegistry paths, Map<Material, Integer> items, boolean choice) {
        this.choice = choice;
        this.vaults = vaults;
        this.paths = paths;
        this.items = items;
    }

    public Map<Material, Integer> getItems() {
        return items;
    }

    /** Whether any one of the items is enough. */
    public boolean isChoice() {
        return choice;
    }

    /** Configured amount after the country's path discount. */
    public int required(Country country, int amount) {
        return Math.max(1, (int) Math.ceil(amount * paths.eraCostMultiplier(country)));
    }

    @Override
    public String type() {
        return choice ? "resource_choice" : "resource";
    }

    @Override
    public boolean isMet(Country country) {
        CountryVault vault = vaults.get(country);
        for (Map.Entry<Material, Integer> entry : items.entrySet()) {
            boolean funded = vault.count(entry.getKey()) >= required(country, entry.getValue());
            if (choice && funded) return true;
            if (!choice && !funded) return false;
        }
        return !choice;
    }

    @Override
    public String progress(Country country) {
        CountryVault vault = vaults.get(country);
        List<String> parts = new ArrayList<>();
        for (Map.Entry<Material, Integer> entry : items.entrySet()) {
            int needed = required(country, entry.getValue());
            int have = Math.min(vault.count(entry.getKey()), needed);
            parts.add(pretty(entry.getKey()) + " " + have + "/" + needed);
        }
        return String.join(choice ? " / " : ", ", parts);
    }

    /** All items count for a full requirement; a choice is as far along as its best option. */
    @Override
    public double fraction(Country country) {
        CountryVault vault = vaults.get(country);
        double best = 0;
        double sum = 0;
        for (Map.Entry<Material, Integer> entry : items.entrySet()) {
            int needed = required(country, entry.getValue());
            double share = Math.min(1, vault.count(entry.getKey()) / (double) needed);
            best = Math.max(best, share);
            sum += share;
        }
        return items.isEmpty() ? 1 : choice ? best : sum / items.size();
    }

    @Override
    public String descriptionKey() {
        return choice ? "era-req-choice" : "era-req-resource";
    }

    @Override
    public String[] placeholders(Country country) {
        return new String[]{"items", progress(country)};
    }

    @Override
    public void consume(Country country) {
        CountryVault vault = vaults.get(country);
        for (Map.Entry<Material, Integer> entry : items.entrySet()) {
            int needed = required(country, entry.getValue());
            if (choice && vault.count(entry.getKey()) < needed) continue;
            vault.remove(entry.getKey(), needed);
            if (choice) break;
        }
    }

    static String pretty(Material material) {
        return material.name().toLowerCase().replace('_', ' ');
    }
}
