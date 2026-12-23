package com.ucucraft.countries.raid;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

import org.junit.jupiter.api.Test;

class DailyCountsTest {

    private static final Logger LOG = Logger.getLogger("test");

    @Test
    void countsStartAgainOnANewDay() {
        AtomicReference<LocalDate> day = new AtomicReference<>(LocalDate.of(2026, 12, 23));
        DailyCounts counts = new DailyCounts(null, LOG, day::get);
        UUID player = UUID.randomUUID();
        counts.add(DailyCounts.DETONATED, player, 1);
        counts.add(DailyCounts.DETONATED, player, 1);
        assertEquals(2, counts.get(DailyCounts.DETONATED, player));
        assertEquals(0, counts.get(DailyCounts.CRAFTED, player));
        day.set(LocalDate.of(2026, 12, 24));
        assertEquals(0, counts.get(DailyCounts.DETONATED, player));
    }

    @Test
    void survivesARestartTheSameDayOnly() throws Exception {
        File file = Files.createTempDirectory("counts").resolve("breach-limits.yml").toFile();
        AtomicReference<LocalDate> day = new AtomicReference<>(LocalDate.of(2026, 12, 23));
        UUID country = UUID.randomUUID();
        DailyCounts before = new DailyCounts(file, LOG, day::get);
        before.add(DailyCounts.CRAFTED, country, 3);
        before.save();

        DailyCounts sameDay = new DailyCounts(file, LOG, day::get);
        sameDay.load();
        assertEquals(3, sameDay.get(DailyCounts.CRAFTED, country));

        day.set(LocalDate.of(2026, 12, 24));
        DailyCounts nextDay = new DailyCounts(file, LOG, day::get);
        nextDay.load();
        assertEquals(0, nextDay.get(DailyCounts.CRAFTED, country));
    }
}
