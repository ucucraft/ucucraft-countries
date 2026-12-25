package com.ucucraft.countries.battle;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import com.ucucraft.countries.api.ChunkPos;

/** battles.yml: planned and running battles, when each country last fought, and white flags left standing. */
final class BattleStorage {

    /** A white flag standing in the world until {@code until}. */
    record Flag(String world, int x, int y, int z, long until) {
    }

    static final class Data {
        int nextId = 1;
        /** When the file was written: a running battle's clocks stop from then until it is loaded. */
        long savedAt;
        final List<Battle> battles = new ArrayList<>();
        /** Country id to when its last battle as the defender ended. */
        final Map<UUID, Long> lastFought = new LinkedHashMap<>();
        final List<Flag> flags = new ArrayList<>();
        final List<Spoils.Prize> prizes = new ArrayList<>();
        final List<Spoils.Debt> debts = new ArrayList<>();
        final Map<UUID, Map<Material, Integer>> paid = new LinkedHashMap<>();
    }

    private final File file;
    private final Logger logger;

    BattleStorage(File file, Logger logger) {
        this.file = file;
        this.logger = logger;
    }

    void save(Data data) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("next-id", data.nextId);
        yaml.set("saved-at", data.savedAt);
        for (Battle b : data.battles) {
            ConfigurationSection s = yaml.createSection("battles." + b.id);
            s.set("attacker", b.attacker.toString());
            s.set("defender", b.defender.toString());
            s.set("target", b.target);
            s.set("anchor", b.anchor != null ? b.anchor.key() : null);
            s.set("created-at", b.createdAt);
            s.set("starts-at", b.startsAt);
            s.set("countered", b.countered);
            s.set("camp-by", b.campBy);
            s.set("camp-settled", b.campSettled);
            s.set("started-at", b.startedAt);
            s.set("land", b.running() ? b.land.stream().map(ChunkPos::key).toList() : null);
            if (b.camp != null) {
                s.set("camp.world", b.camp.world);
                s.set("camp.at", List.of(b.camp.x, b.camp.y, b.camp.z));
                s.set("camp.built", new ArrayList<>(b.camp.built));
            }
            for (Side side : Side.values()) {
                Battle.Team team = b.team(side);
                ConfigurationSection t = s.createSection(side.id());
                t.set("last-seen", team.lastSeen);
                t.set("charges", team.charges);
                t.set("tnt", team.tnt);
                t.set("allies", team.allies.stream().map(UUID::toString).toList());
                team.lives.forEach((id, left) -> t.set("lives." + id, left));
            }
        }
        data.lastFought.forEach((id, at) -> yaml.set("last-fought." + id, at));
        List<Map<String, Object>> flags = new ArrayList<>();
        for (Flag f : data.flags) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("world", f.world());
            m.put("x", f.x());
            m.put("y", f.y());
            m.put("z", f.z());
            m.put("until", f.until());
            flags.add(m);
        }
        yaml.set("flags", flags);
        for (Spoils.Prize p : data.prizes) {
            ConfigurationSection s = yaml.createSection("prizes." + p.battle);
            s.set("winner", p.winner.toString());
            s.set("loser", p.loser.toString());
            s.set("until", p.until);
            s.set("choice", p.choice != null ? p.choice.name() : null);
            s.set("items", p.items);
            s.set("items-taken", p.itemsTaken);
            s.set("chunks", p.chunks);
            s.set("chunks-freed", p.chunksFreed);
            amounts(s, "owed", p.owed);
        }
        int n = 0;
        for (Spoils.Debt d : data.debts) {
            ConfigurationSection s = yaml.createSection("debts." + n++);
            s.set("debtor", d.debtor.toString());
            s.set("creditor", d.creditor.toString());
            s.set("due", d.due);
            amounts(s, "owed", d.owed);
        }
        data.paid.forEach((id, amounts) -> amounts(yaml, "era-paid." + id, amounts));
        try {
            file.getParentFile().mkdirs();
            yaml.save(file);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Failed to save " + file.getName(), e);
        }
    }

    Data load() {
        Data data = new Data();
        if (!file.exists()) {
            return data;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        data.nextId = Math.max(1, yaml.getInt("next-id", 1));
        data.savedAt = yaml.getLong("saved-at");
        ConfigurationSection battles = yaml.getConfigurationSection("battles");
        if (battles != null) {
            for (String key : battles.getKeys(false)) {
                try {
                    Battle b = read(Integer.parseInt(key), battles.getConfigurationSection(key));
                    data.battles.add(b);
                    data.nextId = Math.max(data.nextId, b.id + 1);
                } catch (RuntimeException e) {
                    logger.warning(file.getName() + ": skipping battle '" + key + "': " + e.getMessage());
                }
            }
        }
        ConfigurationSection fought = yaml.getConfigurationSection("last-fought");
        if (fought != null) {
            for (String key : fought.getKeys(false)) {
                data.lastFought.put(UUID.fromString(key), fought.getLong(key));
            }
        }
        for (Map<?, ?> m : yaml.getMapList("flags")) {
            data.flags.add(new Flag(String.valueOf(m.get("world")), num(m.get("x")), num(m.get("y")), num(m.get("z")),
                    ((Number) m.get("until")).longValue()));
        }
        readSpoils(yaml, data);
        return data;
    }

    private static void amounts(ConfigurationSection s, String path, Map<Material, Integer> amounts) {
        ConfigurationSection out = s.createSection(path);
        amounts.forEach((m, n) -> out.set(m.name(), n));
    }

    private static Map<Material, Integer> amounts(ConfigurationSection s) {
        Map<Material, Integer> out = new LinkedHashMap<>();
        if (s != null) {
            for (String key : s.getKeys(false)) {
                Material m = Material.getMaterial(key);
                if (m != null && s.getInt(key) > 0) {
                    out.put(m, s.getInt(key));
                }
            }
        }
        return out;
    }

    private static void readSpoils(YamlConfiguration yaml, Data data) {
        ConfigurationSection prizes = yaml.getConfigurationSection("prizes");
        for (String key : prizes != null ? prizes.getKeys(false) : java.util.Set.<String>of()) {
            ConfigurationSection s = prizes.getConfigurationSection(key);
            Spoils.Prize p = new Spoils.Prize(Integer.parseInt(key), UUID.fromString(s.getString("winner", "")),
                    UUID.fromString(s.getString("loser", "")), s.getLong("until"));
            p.choice = s.isString("choice") ? Spoils.Choice.valueOf(s.getString("choice")) : null;
            p.items = s.getInt("items");
            p.itemsTaken = s.getInt("items-taken");
            p.chunks = s.getInt("chunks");
            p.chunksFreed = s.getInt("chunks-freed");
            p.owed.putAll(amounts(s.getConfigurationSection("owed")));
            data.prizes.add(p);
        }
        ConfigurationSection debts = yaml.getConfigurationSection("debts");
        for (String key : debts != null ? debts.getKeys(false) : java.util.Set.<String>of()) {
            ConfigurationSection s = debts.getConfigurationSection(key);
            Spoils.Debt d = new Spoils.Debt(UUID.fromString(s.getString("debtor", "")), UUID.fromString(s.getString("creditor", "")), s.getLong("due"));
            d.owed.putAll(amounts(s.getConfigurationSection("owed")));
            data.debts.add(d);
        }
        ConfigurationSection paid = yaml.getConfigurationSection("era-paid");
        for (String key : paid != null ? paid.getKeys(false) : java.util.Set.<String>of()) {
            data.paid.put(UUID.fromString(key), amounts(paid.getConfigurationSection(key)));
        }
    }

    private static Battle read(int id, ConfigurationSection s) {
        String anchor = s.getString("anchor");
        Battle b = new Battle(id, UUID.fromString(s.getString("attacker", "")), UUID.fromString(s.getString("defender", "")),
                s.getString("target", Battle.HOMELAND), anchor != null ? ChunkPos.parse(anchor) : null,
                s.getLong("created-at"), s.getLong("starts-at"));
        b.countered = s.getBoolean("countered");
        b.campBy = s.getLong("camp-by");
        b.campSettled = s.getBoolean("camp-settled");
        b.startedAt = s.getLong("started-at");
        for (String key : s.getStringList("land")) {
            ChunkPos pos = ChunkPos.parse(key);
            if (pos != null) {
                b.land.add(pos);
            }
        }
        List<Integer> at = s.getIntegerList("camp.at");
        if (at.size() == 3) {
            b.camp = new Battle.Camp(s.getString("camp.world", ""), at.get(0), at.get(1), at.get(2));
            b.camp.built.addAll(s.getLongList("camp.built"));
        }
        for (Side side : Side.values()) {
            ConfigurationSection t = s.getConfigurationSection(side.id());
            if (t == null) {
                continue;
            }
            Battle.Team team = b.team(side);
            team.lastSeen = t.getLong("last-seen");
            team.charges = t.getInt("charges");
            team.tnt = t.getInt("tnt");
            for (String ally : t.getStringList("allies")) {
                team.allies.add(UUID.fromString(ally));
            }
            ConfigurationSection lives = t.getConfigurationSection("lives");
            if (lives != null) {
                for (String player : lives.getKeys(false)) {
                    team.lives.put(UUID.fromString(player), lives.getInt(player));
                }
            }
        }
        return b;
    }

    private static int num(Object o) {
        return ((Number) o).intValue();
    }
}
