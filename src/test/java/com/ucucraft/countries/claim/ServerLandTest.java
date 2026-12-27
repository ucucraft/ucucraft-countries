package com.ucucraft.countries.claim;

import static org.junit.jupiter.api.Assertions.*;

import com.ucucraft.countries.api.ChunkPos;
import java.io.File;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ServerLandTest {

    private static final Logger LOG = Logger.getLogger("test");

    @Test
    void bundledCampsHoldTheirStartingPoints() {
        var land = ServerLand.parse(YamlConfiguration.loadConfiguration(new File("src/main/resources/config.yml"))
                .getConfigurationSection("server-land"), "world", LOG);
        assertEquals(5, land.all().size());
        int[][] points = {{389, -478}, {-922, -2642}, {-3349, 3254}, {3920, -827}, {6487, -877}};
        String[] ids = {"heartland", "snowpine", "emberleaf", "kharadun", "westwood"};
        for (int i = 0; i < ids.length; i++) {
            var area = land.at(new ChunkPos("world", points[i][0] >> 4, points[i][1] >> 4));
            assertNotNull(area, ids[i]);
            assertEquals(ids[i], area.id());
        }
        assertNull(land.at(new ChunkPos("world_nether", 24, -30)));
        assertFalse(land.holds(new ChunkPos("world", 0, 0)));
    }

    @Test
    void badEntriesAreSkipped() throws Exception {
        var yaml = new YamlConfiguration();
        yaml.loadFromString("places:\n  a:\n    color: red\n    chunks: ['1,2', 'x', '3']\n  empty:\n    chunks: []\n");
        var land = ServerLand.parse(yaml, "world", LOG);
        assertEquals(1, land.all().size());
        assertEquals("#ffffff", land.at(new ChunkPos("world", 1, 2)).color());
        yaml.set("enabled", false);
        assertTrue(ServerLand.parse(yaml, "world", LOG).all().isEmpty());
    }
}
