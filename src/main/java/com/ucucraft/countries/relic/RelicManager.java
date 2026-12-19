package com.ucucraft.countries.relic;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.claim.ClaimManager;
import com.ucucraft.countries.config.Sections;
import com.ucucraft.countries.era.Era;
import com.ucucraft.countries.era.EraRegistry;
import com.ucucraft.countries.era.Unlock;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.path.buff.BuffFactory;
import com.ucucraft.countries.path.buff.PathBuff;

/**
 * The country shrine: relics mobs drop in poor regions (relics.yml), set in a few slots for
 * effects of the same kinds paths grant. A relic works at full strength when most of the
 * country's land lies in a poor region and at half strength anywhere else. Raids never take one.
 */
public final class RelicManager {

    /** What happened when a relic was offered to the shrine. */
    public enum Placed { OK, DISABLED, NOT_RELIC, NO_SLOT, DUPLICATE, WAITING }

    private static final long STRENGTH_TTL = 10 * 60_000L;
    private static final String CLIMATE_MAP = "net.ucucraft.naturalresources.api.ClimateMap";

    private final Plugin plugin;
    private final ClaimManager claims;
    private YamlConfiguration config = new YamlConfiguration();
    private EraRegistry eras;
    private final Map<String, List<PathBuff>> full = new LinkedHashMap<>();
    private final Map<String, List<PathBuff>> half = new LinkedHashMap<>();
    private final Set<PathBuff> owned = Collections.newSetFromMap(new IdentityHashMap<>());
    private final TreeMap<Integer, Integer> slotSteps = new TreeMap<>();
    private Set<String> poor = Set.of();
    private final Map<UUID, Strength> strength = new HashMap<>();
    private Object climate;
    private Method column;
    private Method region;

    private record Strength(boolean full, long at) {
    }

    public RelicManager(Plugin plugin, ClaimManager claims) {
        this.plugin = plugin;
        this.claims = claims;
    }

    public void load(EraRegistry eras) {
        this.eras = eras;
        File file = new File(plugin.getDataFolder(), "relics.yml");
        if (!file.exists()) {
            plugin.saveResource("relics.yml", false);
        }
        config = YamlConfiguration.loadConfiguration(file);
        full.clear();
        half.clear();
        owned.clear();
        slotSteps.clear();
        strength.clear();
        BuffFactory factory = new BuffFactory(plugin.getLogger());
        ConfigurationSection relics = config.getConfigurationSection("relics");
        if (relics != null) {
            for (String id : relics.getKeys(false)) {
                full.put(id.toLowerCase(), buffs(relics.getMapList(id + ".full"), factory));
                half.put(id.toLowerCase(), buffs(relics.getMapList(id + ".half"), factory));
            }
        }
        ConfigurationSection slots = config.getConfigurationSection("settings.slots");
        if (slots != null) {
            for (String eraId : slots.getKeys(false)) {
                Era era = eras.byId(eraId);
                if (era == null) {
                    plugin.getLogger().warning("relics.yml: unknown era '" + eraId + "' in settings.slots");
                } else {
                    slotSteps.put(era.getIndex(), Math.max(0, slots.getInt(eraId)));
                }
            }
        }
        poor = new java.util.HashSet<>();
        for (String id : config.getStringList("settings.poor-regions")) {
            poor.add(id.toLowerCase());
        }
    }

    private List<PathBuff> buffs(List<Map<?, ?>> raw, BuffFactory factory) {
        List<PathBuff> list = new ArrayList<>();
        for (Map<?, ?> entry : raw) {
            PathBuff buff = factory.create(Sections.of(entry));
            if (buff != null) {
                list.add(buff);
                owned.add(buff);
            }
        }
        return List.copyOf(list);
    }

    public boolean enabled() {
        return config.getBoolean("settings.enabled", true);
    }

    /** True for a buff that came from a relic rather than from a path. */
    public boolean fromRelic(PathBuff buff) {
        return owned.contains(buff);
    }

    /** The relic id of a stack (relic_hearth_ember), or null when it is no relic this shrine knows. */
    public String relicId(ItemStack stack) {
        String id = Unlock.customId(stack);
        return id != null && full.containsKey(id.toLowerCase()) ? id.toLowerCase() : null;
    }

    public List<String> relicIds() {
        return List.copyOf(full.keySet());
    }

    /** Shrine slots the country's era opens. */
    public int slots(Country country) {
        if (!enabled()) {
            return 0;
        }
        Map.Entry<Integer, Integer> step = slotSteps.floorEntry(country.getEraIndex());
        if (step == null) {
            step = slotSteps.firstEntry();
        }
        return step == null ? 0 : step.getValue();
    }

    /** The next era that opens more slots (its index to the slot count), or null when none does. */
    public Map.Entry<Integer, Integer> nextStep(Country country) {
        int now = slots(country);
        for (Map.Entry<Integer, Integer> step : slotSteps.tailMap(country.getEraIndex(), false).entrySet()) {
            if (step.getValue() > now) {
                return step;
            }
        }
        return null;
    }

    public long waitMillis() {
        return Math.round(Math.max(0, config.getDouble("settings.swap-wait-hours", 24)) * 3_600_000L);
    }

    /** Millis before an emptied slot takes a new relic; 0 when it is free now. */
    public long waitLeft(Country country, int slot) {
        Long emptied = country.getRelicEmptied().get(slot);
        return emptied == null ? 0 : Math.max(0, emptied + waitMillis() - System.currentTimeMillis());
    }

    /** Effects the country's shrine grants now: relics in open slots, at full or half strength. */
    public List<PathBuff> buffs(Country country) {
        if (!enabled() || country == null || country.getRelics().isEmpty()) {
            return List.of();
        }
        int open = slots(country);
        boolean strong = fullStrength(country);
        List<PathBuff> result = new ArrayList<>();
        for (Map.Entry<Integer, ItemStack> relic : country.getRelics().entrySet()) {
            String id = relicId(relic.getValue());
            if (relic.getKey() < open && id != null) {
                result.addAll((strong ? full : half).getOrDefault(id, List.of()));
            }
        }
        return result;
    }

    /** Sets the stack (one item of it) in the first free slot. The caller takes the item away on OK. */
    public Placed place(Country country, ItemStack stack) {
        if (!enabled()) {
            return Placed.DISABLED;
        }
        String id = relicId(stack);
        if (id == null) {
            return Placed.NOT_RELIC;
        }
        for (ItemStack set : country.getRelics().values()) {
            if (id.equals(relicId(set))) {
                return Placed.DUPLICATE;
            }
        }
        boolean waiting = false;
        for (int slot = 0; slot < slots(country); slot++) {
            if (country.getRelics().containsKey(slot)) {
                continue;
            }
            if (waitLeft(country, slot) > 0) {
                waiting = true;
                continue;
            }
            ItemStack one = stack.clone();
            one.setAmount(1);
            country.getRelics().put(slot, one);
            country.getRelicEmptied().remove(slot);
            return Placed.OK;
        }
        return waiting ? Placed.WAITING : Placed.NO_SLOT;
    }

    /** Takes the relic out of a slot and starts the slot's wait; null when the slot was empty. */
    public ItemStack take(Country country, int slot) {
        ItemStack stack = country.getRelics().remove(slot);
        if (stack != null) {
            country.getRelicEmptied().put(slot, System.currentTimeMillis());
        }
        return stack;
    }

    /** True when most of the country's claimed chunks lie in a poor region (cached for ten minutes). */
    public boolean fullStrength(Country country) {
        Strength cached = strength.get(country.getId());
        long now = System.currentTimeMillis();
        if (cached != null && now - cached.at() < STRENGTH_TTL) {
            return cached.full();
        }
        Map<String, Integer> counts = new HashMap<>();
        for (ChunkPos pos : claims.claimsOf(country.getId())) {
            World world = Bukkit.getWorld(pos.world());
            String key = world == null ? null : region(world, (pos.x() << 4) + 8, (pos.z() << 4) + 8);
            if (key != null) {
                counts.merge(key, 1, Integer::sum);
            }
        }
        String home = null;
        int best = 0;
        for (Map.Entry<String, Integer> count : counts.entrySet()) {
            if (count.getValue() > best) {
                home = count.getKey();
                best = count.getValue();
            }
        }
        boolean strong = home != null && poor.contains(home.toLowerCase());
        strength.put(country.getId(), new Strength(strong, now));
        return strong;
    }

    /** Drops the cached strength, after the country claims or loses land. */
    public void forget(Country country) {
        strength.remove(country.getId());
    }

    /** Natural Resources' region key at a block, or null without that plugin or over open sea. */
    private String region(World world, int x, int z) {
        try {
            if (climate == null) {
                for (Class<?> type : Bukkit.getServicesManager().getKnownServices()) {
                    if (type.getName().equals(CLIMATE_MAP)) {
                        climate = Bukkit.getServicesManager().load(type);
                        column = type.getMethod("column", World.class, int.class, int.class);
                        region = column.getReturnType().getMethod("region");
                    }
                }
                if (climate == null) {
                    return null;
                }
            }
            Object found = column.invoke(climate, world, x, z);
            return found == null ? null : (String) region.invoke(found);
        } catch (ReflectiveOperationException | RuntimeException e) {
            climate = null;
            return null;
        }
    }
}
