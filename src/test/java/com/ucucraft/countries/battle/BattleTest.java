package com.ucucraft.countries.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.battle.BattleRules.Column;
import com.ucucraft.countries.battle.BattleRules.Outcome;
import com.ucucraft.countries.battle.BattleRules.Reason;
import com.ucucraft.countries.battle.BattleRules.Refusal;

class BattleTest {

    private static final Logger LOG = Logger.getAnonymousLogger();
    private static final long MIN = 60_000L;
    private static final long HOUR = 60 * MIN;
    private static final ZoneId KYIV = ZoneId.of("Europe/Kyiv");

    private static BattleSettings shipped() {
        return BattleSettings.parse(YamlConfiguration.loadConfiguration(new File("src/main/resources/config.yml")), LOG);
    }

    private static long at(int day, int hour, int minute) {
        return LocalDateTime.of(2027, 1, day, hour, minute).atZone(KYIV).toInstant().toEpochMilli();
    }

    @Test
    void shippedSettingsMatchThePlan() {
        BattleSettings s = shipped();
        assertTrue(s.enabled(), "battles ship turned on");
        assertEquals(3, s.lives());
        assertEquals(KYIV, s.zone());
        assertEquals(LocalTime.of(18, 0), s.hoursFrom());
        assertEquals(java.util.List.of(60, 10, 1), s.reminders());
        assertEquals(12, s.ladder().height());
        assertEquals(6, s.charges());
        assertEquals(128, s.tnt());
        // 7 ladders and 2 iron ingots.
        String cells = String.join("", s.ladder().recipe().shape());
        assertEquals(7, cells.chars().filter(c -> s.ladder().recipe().ingredients().get((char) c) == Material.LADDER).count());
        assertEquals(2, cells.chars().filter(c -> s.ladder().recipe().ingredients().get((char) c) == Material.IRON_INGOT).count());
        assertFalse(s.camp().recipe().isEmpty());
    }

    @Test
    void emptyConfigFallsBackToTheSameNumbers() {
        BattleSettings bare = BattleSettings.parse(new YamlConfiguration(), LOG);
        BattleSettings s = shipped();
        assertEquals(s.noticeMillis(), bare.noticeMillis());
        assertEquals(s.showUpMillis(), bare.showUpMillis());
        assertEquals(s.emptyMillis(), bare.emptyMillis());
        assertEquals(s.maxMillis(), bare.maxMillis());
        assertEquals(s.camp().minBlocks(), bare.camp().minBlocks());
        assertTrue(bare.ladder().recipe().isEmpty());
    }

    @Test
    void startTimeNeedsNoticeAndAnEveningHour() {
        BattleSettings s = shipped();
        long now = at(10, 19, 0);
        assertEquals(Refusal.TOO_SOON, BattleRules.checkTime(now, at(11, 18, 59), s, KYIV));
        assertNull(BattleRules.checkTime(now, at(11, 19, 0), s, KYIV));
        assertNull(BattleRules.checkTime(now, at(11, 18, 0), 12 * HOUR, s, KYIV), "a path may shorten the notice");
        assertNull(BattleRules.checkTime(now, at(12, 23, 0), s, KYIV));
        assertEquals(Refusal.BAD_HOUR, BattleRules.checkTime(now, at(12, 23, 1), s, KYIV));
        assertEquals(Refusal.BAD_HOUR, BattleRules.checkTime(now, at(13, 4, 0), s, KYIV));
        assertEquals(Refusal.TOO_FAR, BattleRules.checkTime(now, at(17, 19, 1), s, KYIV));
    }

    @Test
    void defendersMayAnswerOnceWithAnotherTime() {
        BattleSettings s = shipped();
        long now = at(10, 19, 0);
        Battle b = new Battle(1, UUID.randomUUID(), UUID.randomUUID(), Battle.HOMELAND, null, now, at(13, 20, 0));
        assertNull(BattleRules.checkCounter(b, now, at(12, 20, 0), s, KYIV));
        assertNull(BattleRules.checkCounter(b, now, at(15, 20, 0), s, KYIV));
        assertEquals(Refusal.COUNTER_FAR, BattleRules.checkCounter(b, now, at(15, 20, 1), s, KYIV));
        Battle sooner = new Battle(2, b.attacker, b.defender, Battle.HOMELAND, null, now, at(12, 20, 0));
        assertEquals(Refusal.TOO_SOON, BattleRules.checkCounter(sooner, now + HOUR, at(11, 19, 30), s, KYIV), "the usual rules hold");
        assertEquals(Refusal.BAD_HOUR, BattleRules.checkCounter(b, now, at(13, 12, 0), s, KYIV));
        assertNull(BattleRules.checkCounter(b, now + 12 * HOUR, at(12, 20, 0), s, KYIV));
        assertEquals(Refusal.COUNTER_LATE, BattleRules.checkCounter(b, now + 12 * HOUR + 1, at(12, 20, 0), s, KYIV));
        b.countered = true;
        assertEquals(Refusal.COUNTERED, BattleRules.checkCounter(b, now, at(12, 20, 0), s, KYIV));
        b.startedAt = now;
        assertEquals(Refusal.RUNNING, BattleRules.checkCounter(b, now, at(12, 20, 0), s, KYIV));
    }

    @Test
    void hoursMayRunPastMidnight() {
        LocalTime from = LocalTime.of(20, 0);
        LocalTime to = LocalTime.of(1, 0);
        assertTrue(BattleRules.withinHours(LocalTime.of(0, 30), from, to));
        assertTrue(BattleRules.withinHours(LocalTime.of(23, 0), from, to));
        assertFalse(BattleRules.withinHours(LocalTime.of(12, 0), from, to));
        assertTrue(BattleRules.withinHours(LocalTime.of(4, 0), from, from));
    }

    @Test
    void shortNoticeStillLeavesTimeForTheCamp() {
        assertEquals(24 * HOUR, BattleRules.campBy(0, 48 * HOUR, 24 * HOUR));
        assertEquals(76 * HOUR, BattleRules.campBy(0, 100 * HOUR, 24 * HOUR));
        assertEquals(12 * HOUR, BattleRules.campBy(0, 24 * HOUR, 24 * HOUR));
        assertEquals(15 * MIN, BattleRules.campBy(0, 30 * MIN, 24 * HOUR));
    }

    private static Outcome judge(long now, long attackSeen, long defendSeen) {
        return BattleRules.judge(now, MIN, attackSeen, defendSeen, 15 * MIN, 2 * MIN, 180 * MIN);
    }

    @Test
    void aSideLosesByLeavingOrNotComing() {
        assertNull(judge(10 * MIN, 10 * MIN, 0), "the defenders still have time to come");
        assertEquals(new Outcome(Side.ATTACK, Reason.NO_SHOW), judge(16 * MIN, 16 * MIN, 0));
        assertNull(judge(20 * MIN, 20 * MIN, 18 * MIN + 1));
        assertEquals(new Outcome(Side.ATTACK, Reason.EMPTY), judge(20 * MIN, 20 * MIN, 18 * MIN));
        assertEquals(new Outcome(Side.DEFEND, Reason.EMPTY), judge(20 * MIN, 18 * MIN, 20 * MIN));
        // Attackers came and died before the defenders ever showed up.
        assertEquals(new Outcome(Side.DEFEND, Reason.EMPTY), judge(6 * MIN, 4 * MIN, 0));
    }

    @Test
    void whenBothAreGoneTheLastOneStandingWins() {
        assertEquals(new Outcome(Side.DEFEND, Reason.EMPTY), judge(30 * MIN, 20 * MIN, 21 * MIN));
        assertEquals(new Outcome(null, Reason.TIME), judge(30 * MIN, 20 * MIN, 20 * MIN));
        assertEquals(new Outcome(null, Reason.TIME), judge(16 * MIN, 0, 0));
        assertEquals(new Outcome(null, Reason.TIME), judge(181 * MIN, 181 * MIN, 181 * MIN));
    }

    @Test
    void everyOutcomeAndRefusalHasItsMessage() {
        YamlConfiguration en = YamlConfiguration.loadConfiguration(new File("src/main/resources/lang/en.yml"));
        for (Refusal r : Refusal.values()) {
            assertTrue(en.contains(r.key()), r.key());
        }
        for (Reason r : new Reason[]{Reason.EMPTY, Reason.NO_SHOW, Reason.WHITE_FLAG}) {
            assertTrue(en.contains("battle-won-" + r.id()), r.id());
        }
        for (Reason r : new Reason[]{Reason.TIME, Reason.CALLED_OFF}) {
            assertTrue(en.contains("battle-draw-" + r.id()), r.id());
        }
    }

    @Test
    void zoneIsTheLandABandAndTheCamp() {
        ChunkPos camp = new ChunkPos("world", 9, 0);
        Set<ChunkPos> zone = BattleRules.zone(Set.of(new ChunkPos("world", 0, 0)), 2, camp);
        assertEquals(26, zone.size());
        assertTrue(zone.contains(new ChunkPos("world", -2, 2)));
        assertFalse(zone.contains(new ChunkPos("world", 3, 0)));
        assertTrue(zone.contains(camp));
    }

    @Test
    void anOutpostIsItsOwnCluster() {
        ChunkPos a = new ChunkPos("world", 0, 0);
        ChunkPos b = new ChunkPos("world", 1, 0);
        ChunkPos far = new ChunkPos("world", 5, 0);
        assertEquals(Set.of(a, b), BattleRules.clusterOf(a, Set.of(a, b, far)));
        assertTrue(BattleRules.clusterOf(new ChunkPos("world", 9, 9), Set.of(a)).isEmpty());
    }

    @Test
    void ladderReachesTheGroundAndTheTopOfTheWall() {
        // A wall from 64 to 70, clicked at eye height.
        assertEquals(new Column(64, 7), BattleRules.column(65, 12, y -> y >= 64 && y <= 70));
        // A taller wall takes a second ladder.
        assertEquals(new Column(64, 12), BattleRules.column(66, 12, y -> y >= 64 && y <= 90));
        // Hanging over a drop, it reaches a little way down only.
        assertEquals(new Column(76, 12), BattleRules.column(80, 12, y -> y >= 0));
        // It stops at the first gap, and needs room where it was clicked.
        assertEquals(new Column(64, 3), BattleRules.column(64, 12, y -> y >= 64 && y != 67));
        assertNull(BattleRules.column(67, 12, y -> y != 67));
        assertEquals(new Column(80, 1), BattleRules.column(80, 1, y -> true));
    }

    @Test
    void campKeysTellBlocksApart() {
        long key = Battle.Camp.key(-5, -60, 12);
        assertEquals(key, Battle.Camp.key(-5, -60, 12));
        assertNotEquals(key, Battle.Camp.key(-5, -59, 12));
        assertNotEquals(key, Battle.Camp.key(5, -60, 12));
        assertNotEquals(key, Battle.Camp.key(-5, -60, -12));
    }

    @Test
    void aRunningBattleSurvivesARestart(@TempDir Path dir) {
        UUID red = UUID.randomUUID();
        UUID blue = UUID.randomUUID();
        UUID ally = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        Battle b = new Battle(4, red, blue, Battle.OUTPOST, new ChunkPos("world", 1, -2), 10, 20);
        b.campBy = 15;
        b.campSettled = true;
        b.startedAt = 1000;
        b.land.add(new ChunkPos("world", 1, -2));
        b.camp = new Battle.Camp("world", 100, 70, -30);
        b.camp.built.add(Battle.Camp.key(101, 70, -30));
        assertEquals(2, b.loseLife(Side.ATTACK, player, 3));
        b.team(Side.ATTACK).lastSeen = 5000;
        b.team(Side.DEFEND).allies.add(ally);
        b.team(Side.DEFEND).tnt = 7;
        b.countered = true;
        BattleStorage storage = new BattleStorage(dir.resolve("battles.yml").toFile(), LOG);
        BattleStorage.Data data = new BattleStorage.Data();
        data.nextId = 5;
        data.savedAt = 6000;
        data.battles.add(b);
        data.lastFought.put(blue, 99L);
        data.flags.add(new BattleStorage.Flag("world", 1, 2, 3, 77));
        storage.save(data);

        BattleStorage.Data back = storage.load();
        assertEquals(5, back.nextId);
        assertEquals(99L, back.lastFought.get(blue));
        assertEquals(data.flags, back.flags);
        Battle r = back.battles.getFirst();
        assertEquals(b.land, r.land);
        assertEquals(b.anchor, r.anchor);
        assertEquals(b.camp.built, r.camp.built);
        assertTrue(r.camp.isBanner("world", 100, 70, -30));
        assertEquals(2, r.lives(Side.ATTACK, player, 3));
        assertEquals(3, r.lives(Side.ATTACK, UUID.randomUUID(), 3));
        assertEquals(Side.DEFEND, r.sideOfCountry(ally));
        assertEquals(7, r.team(Side.DEFEND).tnt);
        assertTrue(r.countered);
        assertNull(r.sideOfCountry(null));

        // Down for a minute: the clocks move along, a side that never came stays at 0.
        r.shift(MIN);
        assertEquals(1000 + MIN, r.startedAt);
        assertEquals(5000 + MIN, r.team(Side.ATTACK).lastSeen);
        assertEquals(0, r.team(Side.DEFEND).lastSeen);
    }

    @Test
    void prizesShrinkForTheBiggerSide() {
        assertEquals(1, PrizeRules.scale(3, 10, 0.25));
        assertEquals(0.3, PrizeRules.scale(10, 3, 0.25), 1e-9);
        assertEquals(0.25, PrizeRules.scale(10, 1, 0.25), 1e-9);
        assertEquals(0.25, PrizeRules.scale(4, 0, 0.25), 1e-9);
        assertEquals(150, PrizeRules.items(1000, 15, 1, 0, 0));
        assertEquals(45, PrizeRules.items(1000, 15, 0.3, 0, 0));
        assertEquals(200, PrizeRules.items(1000, 15, 1, 200, 0), "the floor lifts a small share");
        assertEquals(120, PrizeRules.items(120, 15, 1, 200, 0), "never more than there is");
    }

    @Test
    void landPrizeIsCappedAndLeavesOneChunk() {
        assertEquals(3, PrizeRules.chunks(30, 10, 8, 1));
        assertEquals(8, PrizeRules.chunks(200, 10, 8, 1));
        assertEquals(0, PrizeRules.chunks(4, 10, 8, 1));
        assertEquals(0, PrizeRules.chunks(1, 100, 8, 1));
        assertEquals(0, PrizeRules.chunks(0, 100, 8, 1));
    }

    @Test
    void aPoorVaultLeavesADebtInTheSameMaterials() {
        java.util.Map<Material, Integer> paid = java.util.Map.of(Material.IRON_INGOT, 640, Material.GOLD_INGOT, 64);
        java.util.Map<Material, Integer> floor = PrizeRules.part(paid, 0.1);
        assertEquals(java.util.Map.of(Material.IRON_INGOT, 64, Material.GOLD_INGOT, 7), floor);
        assertTrue(PrizeRules.owed(floor, java.util.Map.of(Material.IRON_INGOT, 64, Material.GOLD_INGOT, 9)).isEmpty());
        assertEquals(floor, PrizeRules.owed(floor, java.util.Map.of()));
        assertEquals(floor, PrizeRules.owed(floor, java.util.Map.of(Material.COBBLESTONE, 6400)), "junk doesn't pay");
        assertEquals(java.util.Map.of(Material.IRON_INGOT, 44, Material.GOLD_INGOT, 7),
                PrizeRules.owed(floor, java.util.Map.of(Material.IRON_INGOT, 20)));
        // 1000 items in the vault, none of them iron: the share is 150, 71 of it owed.
        assertEquals(79, PrizeRules.items(1000, 15, 1, 71, 71));
        assertEquals(0, PrizeRules.items(64, 15, 1, 71, 71));
        assertTrue(PrizeRules.part(paid, 0).isEmpty());
    }

    @Test
    void prizesAndDebtsSurviveARestart(@TempDir Path dir) {
        UUID winner = UUID.randomUUID();
        UUID loser = UUID.randomUUID();
        BattleStorage storage = new BattleStorage(dir.resolve("battles.yml").toFile(), LOG);
        BattleStorage.Data data = new BattleStorage.Data();
        Spoils.Prize p = new Spoils.Prize(7, winner, loser, 500);
        p.choice = Spoils.Choice.VAULT;
        p.items = 40;
        p.itemsTaken = 9;
        p.chunks = 2;
        p.owed.put(Material.IRON_INGOT, 5);
        data.prizes.add(p);
        Spoils.Debt d = new Spoils.Debt(loser, winner, 900);
        d.owed.put(Material.COPPER_INGOT, 12);
        data.debts.add(d);
        data.paid.put(loser, java.util.Map.of(Material.COAL, 64));
        storage.save(data);

        BattleStorage.Data back = storage.load();
        Spoils.Prize r = back.prizes.getFirst();
        assertEquals(java.util.List.of(7, 40, 9, 2), java.util.List.of(r.battle, r.items, r.itemsTaken, r.chunks));
        assertEquals(Spoils.Choice.VAULT, r.choice);
        assertEquals(p.owed, r.owed);
        assertEquals(winner, r.winner);
        assertEquals(500, r.until);
        assertEquals(d.owed, back.debts.getFirst().owed);
        assertEquals(loser, back.debts.getFirst().debtor);
        assertEquals(900, back.debts.getFirst().due);
        assertEquals(data.paid, back.paid);
    }
}
