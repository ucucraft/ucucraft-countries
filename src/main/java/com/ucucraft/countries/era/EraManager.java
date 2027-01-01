package com.ucucraft.countries.era;

import com.ucucraft.countries.era.requirement.ActiveMinutesRequirement;
import org.bukkit.GameMode;
import java.util.function.Predicate;
import java.util.function.BiConsumer;
import java.util.Map;
import java.util.HashSet;
import java.util.Collection;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.entity.Player;

import com.ucucraft.countries.config.Messages;
import com.ucucraft.countries.era.requirement.AdminRequirement;
import com.ucucraft.countries.era.requirement.Requirement;
import com.ucucraft.countries.manager.CountryManager;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.path.PathManager;

public final class EraManager {

    private final EraRegistry registry;
    private final CountryManager countries;
    private final Messages lang;
    private PathManager paths;

    public EraManager(EraRegistry registry, CountryManager countries, Messages lang) {
        this.registry = registry;
        this.countries = countries;
        this.lang = lang;
    }

    /** Set once at startup; ascension then reports the path tier the new era unlocks. */
    private Predicate<Country> sealed = country -> false;
    private BiConsumer<Country, Map<Material, Integer>> paid = (country, cost) -> { };

    public void setPaths(PathManager paths) {
        this.paths = paths;
    }

    public EraRegistry registry() {
        return registry;
    }

    public Era eraOf(Country country) {
        return registry.byIndex(country.getEraIndex());
    }

    public int indexOf(Player player) {
        Country country = countries.getByPlayer(player.getUniqueId());
        return country != null ? country.getEraIndex() : 0;
    }

    public Era nextEra(Country country) {
        int next = country.getEraIndex() + 1;
        return next < registry.size() ? registry.byIndex(next) : null;
    }

    public boolean isAllowed(Player player, Material material) {
        return indexOf(player) >= registry.requiredIndex(material);
    }

    public boolean autoAdvance() {
        return registry.config().getBoolean("settings.auto-advance", true);
    }

    public boolean broadcastEnabled() {
        return registry.config().getBoolean("settings.broadcast", true);
    }

    public boolean gateEnabled(String what) {
        return registry.config().getBoolean("settings.gate." + what, true);
    }

    public long gateCooldownMs() {
        return registry.config().getLong("settings.gate.message-cooldown-ms", 2000);
    }

    /** Era index a freshly created country starts at. */
    public int startingIndex() {
        if (registry.isEmpty()) {
            return 0;
        }
        String mode = registry.config().getString("settings.starting-era.mode", "relative");
        if ("fixed".equalsIgnoreCase(mode)) {
            Era era = registry.byId(registry.config().getString("settings.starting-era.fixed", ""));
            return era != null ? era.getIndex() : 0;
        }
        if (!"relative".equalsIgnoreCase(mode)) {
            return 0;
        }
        List<Country> all = countries.allSorted();
        if (all.isEmpty()) {
            return 0;
        }
        double sum = 0;
        for (Country country : all) {
            sum += country.getEraIndex();
        }
        int offset = registry.config().getInt("settings.starting-era.offset", 3);
        int start = (int) Math.round(sum / all.size()) - offset;
        return Math.max(0, Math.min(start, registry.size() - 1));
    }

    public List<Requirement> unmet(Country country) {
        Era next = nextEra(country);
        List<Requirement> list = new ArrayList<>();
        if (next == null) {
            return list;
        }
        for (Requirement requirement : next.getRequirements()) {
            if (!requirement.isMet(country)) {
                list.add(requirement);
            }
        }
        return list;
    }

    public boolean isReady(Country country) {
        return nextEra(country) != null && unmet(country).isEmpty();
    }

    /** Advances when every requirement is met. Returns true when the country ascended. */
    public boolean tryAdvance(Country country) {
        Era next = nextEra(country);
        if (next == null || sealed.test(country) || !unmet(country).isEmpty()) {
            return false;
        }
        // Trophies go first: they are built on vanilla items and would be recorded as those.
        for (Requirement requirement : next.getRequirements()) {
            if (requirement instanceof com.ucucraft.countries.era.requirement.TrophyRequirement) {
                requirement.consume(country);
            }
        }
        Map<Material, Integer> cost = registry.vaultOf(country).summary();
        for (Requirement requirement : next.getRequirements()) {
            if (!(requirement instanceof com.ucucraft.countries.era.requirement.TrophyRequirement)) {
                requirement.consume(country);
            }
            if (requirement instanceof AdminRequirement admin) {
                country.getCompletedCriteria().remove(admin.getId());
            }
        }
        Map<Material, Integer> left = registry.vaultOf(country).summary();
        cost.replaceAll((material, before) -> before - left.getOrDefault(material, 0));
        cost.values().removeIf(n -> n <= 0);
        paid.accept(country, cost);
        country.setEraIndex(next.getIndex());
        country.setPlunder(0);
        country.setActiveEraMinutes(0);
        country.setEraSince(System.currentTimeMillis());
        registry.saveVaults();
        countries.save();
        if (broadcastEnabled()) {
            lang.broadcast("era-ascended-broadcast",
                    "country", country.getName(), "era", next.getDisplay());
        }
        if (paths != null) {
            paths.announceUnlock(country);
        }
        return true;
    }

    /** Puts the country one era back; false when it is in the first already. */
    public boolean dropBack(Country country) {
        if (country.getEraIndex() <= 0) {
            return false;
        }
        country.setEraIndex(country.getEraIndex() - 1);
        country.setActiveEraMinutes(0);
        country.setEraSince(System.currentTimeMillis());
        countries.save();
        return true;
    }

    /** {@code sealed}: whose vault nothing may leave now. {@code paid}: told what an advance cost. */
    public void setBattleHooks(Predicate<Country> sealed, BiConsumer<Country, Map<Material, Integer>> paid) {
        this.sealed = sealed;
        this.paid = paid;
    }

    /** Called once per minute. Multiple active members share one country clock. */
    public void tickActivity(Collection<? extends Player> players) {
        var active = new HashSet<Country>();
        for (Player player : players) {
            if (player.getGameMode() == GameMode.SPECTATOR || player.getIdleDuration().toSeconds() >= 60) continue;
            Country country = countries.getByPlayer(player.getUniqueId());
            if (country != null) active.add(country);
        }
        boolean changed = false;
        for (Country country : active) {
            Era next = nextEra(country);
            if (next == null) continue;
            for (Requirement requirement : next.getRequirements()) {
                if (requirement instanceof ActiveMinutesRequirement
                        && !requirement.isMet(country)) {
                    country.setActiveEraMinutes(country.getActiveEraMinutes() + 1);
                    changed = true;
                    checkAuto(country);
                    break;
                }
            }
        }
        if (changed) countries.save();
    }

    public void checkAuto(Country country) {
        if (autoAdvance()) {
            tryAdvance(country);
        }
    }
}
