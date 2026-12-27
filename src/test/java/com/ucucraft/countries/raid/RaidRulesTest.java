package com.ucucraft.countries.raid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.logging.Logger;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class RaidRulesTest {

    private static final Logger LOG = Logger.getLogger("test");

    static YamlConfiguration bundled() {
        return YamlConfiguration.loadConfiguration(new File("src/main/resources/config.yml"));
    }

    @Test
    void graceBeatsShieldWhichBeatsDefenders() {
        assertEquals(RaidState.GRACE, RaidState.of(100, 200, 300, true, 400));
        assertEquals(RaidState.SHIELD, RaidState.of(250, 200, 300, true, 400));
        assertEquals(RaidState.OPEN, RaidState.of(350, 200, 300, true, 0));
    }

    @Test
    void landLingersOpenAfterTheLastDefenderLeaves() {
        assertEquals(RaidState.OPEN, RaidState.of(1000, 0, 0, false, 1500), "inside the linger time");
        assertEquals(RaidState.CLOSED, RaidState.of(1500, 0, 0, false, 1500), "linger over");
        assertEquals(RaidState.CLOSED, RaidState.of(1000, 0, 0, false, 0), "nobody ever came");
    }

    @Test
    void bundledDefaultsMatchThePlan() {
        RaidSettings s = RaidSettings.parse(bundled(), LOG);
        assertTrue(s.enabled());
        assertEquals(1, s.defendersMin());
        assertEquals(7, s.radiusChunks());
        assertEquals(0.33, s.breakSpeed(), 1e-9);
        assertEquals(300_000, s.lingerMillis());
        assertEquals(java.util.Set.of("ally"), s.exempt());
        for (RaidAction a : new RaidAction[]{RaidAction.BREAK, RaidAction.PLACE, RaidAction.DOOR, RaidAction.ENTITY}) {
            assertTrue(s.allows(a), a + " allowed");
        }
        for (RaidAction a : new RaidAction[]{RaidAction.CONTAINER, RaidAction.BREAK_CONTAINER, RaidAction.BUCKET,
                RaidAction.FIRE, RaidAction.EXPLOSION}) {
            assertFalse(s.allows(a), a + " refused");
        }
        assertEquals(5 * 60_000, s.afkMillis());
        assertEquals(24 * 3_600_000L, s.graceMillis());
        assertEquals(2 * 3_600_000L, s.shieldMillis());
        assertTrue(s.restoreEnabled());
        assertEquals(30 * 60_000, s.restoreDelayMillis());
        assertEquals(new RaidSettings.Limits(3, 2, 4), s.breach().limits());
        assertEquals(10, s.breach().lootPercent(), 1e-9);
        assertEquals(3, s.breach().lootRadius());
        assertTrue(s.breach().lootNever().contains(Material.SHULKER_BOX), "plain shulker box");
        assertTrue(s.breach().lootNever().contains(Material.RED_SHULKER_BOX), "dyed shulker box");
        assertTrue(s.breach().lootNever().contains(Material.BUNDLE), "bundle");
        assertFalse(s.breach().lootNever().contains(Material.DIAMOND));
    }

    @Test
    void breachRecipeUsesOnlyDefinedIngredients() {
        RaidSettings.Breach b = RaidSettings.parse(bundled(), LOG).breach();
        assertEquals(3, b.shape().size());
        for (String row : b.shape()) {
            assertEquals(3, row.length());
            for (char c : row.toCharArray()) {
                assertTrue(c == ' ' || b.ingredients().containsKey(c), "ingredient " + c + " is defined");
            }
        }
        assertTrue(b.immune().contains(Material.OBSIDIAN));
        assertTrue(b.power() < 4, "smaller than vanilla TNT");
        assertEquals("gunpowder-age", b.era());
    }

    @Test
    void breachEraExists() {
        YamlConfiguration eras = YamlConfiguration.loadConfiguration(new File("src/main/resources/eras.yml"));
        String era = RaidSettings.parse(bundled(), LOG).breach().era();
        boolean found = eras.getMapList("eras").stream().anyMatch(m -> era.equals(m.get("id")));
        assertTrue(found, "eras.yml defines " + era);
    }

    @Test
    void onlyDamageMakesAVisitARaid() {
        assertFalse(RaidAction.DOOR.damaging());
        assertFalse(RaidAction.CONTAINER.damaging());
        assertTrue(RaidAction.BREAK.damaging());
        assertTrue(RaidAction.PLACE.damaging());
    }

    @Test
    void durationsReadNaturally() {
        assertEquals("30s", Durations.format(30_000));
        assertEquals("4m 10s", Durations.format(250_000));
        assertEquals("5m", Durations.format(300_000));
        assertEquals("2h 0m", Durations.format(7_200_000));
        assertEquals("3d 0h", Durations.format(72 * 3_600_000L));
        assertEquals("0s", Durations.format(-5));
    }

    @Test
    void afkClockCountsFromTheLastTurnOrAction() {
        long[] now = {1000};
        AfkTracker afk = new AfkTracker(LOG, 300_000, false, () -> now[0]);
        java.util.UUID id = java.util.UUID.randomUUID();
        assertEquals(0, afk.idleMillis(id), "unknown players aren't idle");
        afk.touch(id);
        now[0] += 200_000;
        assertEquals(200_000, afk.idleMillis(id));
        afk.touch(id);
        assertEquals(0, afk.idleMillis(id));
        assertTrue(afk.enabled());
        afk.configure(0, false);
        assertFalse(afk.enabled(), "0 minutes turns it off");
    }

    @Test
    void onlyGraceAndShieldSilenceVisitorAlerts() {
        org.junit.jupiter.api.Assertions.assertTrue(RaidState.of(10, 20, 0, true, 0).sheltered());
        org.junit.jupiter.api.Assertions.assertTrue(RaidState.of(10, 0, 20, true, 0).sheltered());
        org.junit.jupiter.api.Assertions.assertFalse(RaidState.of(30, 20, 20, true, 0).sheltered());
        org.junit.jupiter.api.Assertions.assertFalse(RaidState.of(30, 20, 20, false, 0).sheltered());
    }
}
