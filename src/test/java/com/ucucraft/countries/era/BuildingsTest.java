package com.ucucraft.countries.era;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import com.ucucraft.countries.era.building.BuildingSpec;
import com.ucucraft.countries.era.building.RoomScanner;
import com.ucucraft.countries.era.building.RoomScanner.Cell;
import com.ucucraft.countries.era.building.RoomScanner.Problem;

/** The shipped buildings and the room check, on rooms built in memory. */
class BuildingsTest {

    private static final YamlConfiguration ERAS = YamlConfiguration.loadConfiguration(new File("src/main/resources/eras.yml"));
    private static final List<String> WARNINGS = new ArrayList<>();
    private static final BuildingSpec.Groups GROUPS = BuildingSpec.Groups.read(
            ERAS.getConfigurationSection("building-blocks"), List.of(Material.values()), WARNINGS::add);

    private static Map<String, BuildingSpec> specs(List<String> warnings) {
        Map<String, BuildingSpec> out = new LinkedHashMap<>();
        ConfigurationSection section = ERAS.getConfigurationSection("buildings");
        for (String id : section.getKeys(false)) {
            out.put(id, BuildingSpec.read(id, section.getConfigurationSection(id), GROUPS, id, warnings::add));
        }
        return out;
    }

    private static List<?> list(Map<?, ?> map, String key) {
        Object value = map.get(key);
        return value instanceof List<?> l ? l : List.of();
    }

    /** A world of air with the blocks put in it; everything above y 40 is the open sky. */
    private static final class World implements RoomScanner.Grid {
        final Map<Long, Material> blocks = new HashMap<>();
        /** Second halves of doors and beds, to the offset of their first half. */
        final Map<Long, int[]> extra = new HashMap<>();
        int foreignFromX = Integer.MAX_VALUE;

        void set(int x, int y, int z, Material material) {
            blocks.put(RoomScanner.key(x, y, z), material);
        }

        void box(int x0, int y0, int z0, int x1, int y1, int z1, Material material) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) set(x, y, z, material);
        }

        @Override
        public Cell at(int x, int y, int z) {
            if (y > 40) return null;
            Material m = blocks.getOrDefault(RoomScanner.key(x, y, z), Material.AIR);
            boolean open = m == Material.AIR || m == Material.TORCH || m == Material.WHITE_BANNER;
            boolean full = m == Material.COBBLESTONE || m == Material.OAK_PLANKS || m == Material.STONE_BRICKS
                    || m == Material.BOOKSHELF;
            int[] main = extra.getOrDefault(RoomScanner.key(x, y, z), new int[3]);
            return new Cell(m, open, full, main[0], main[1], main[2]);
        }

        @Override
        public boolean own(int x, int z) {
            return x < foreignFromX;
        }
    }

    /** A 5 x 5 hut, 3 high inside: cobblestone walls, plank floor and roof, a door, a bed and a crafting table. */
    private static World hut() {
        World w = new World();
        w.box(0, 0, 0, 4, 0, 4, Material.OAK_PLANKS);
        w.box(0, 4, 0, 4, 4, 4, Material.OAK_PLANKS);
        w.box(0, 1, 0, 4, 3, 0, Material.COBBLESTONE);
        w.box(0, 1, 4, 4, 3, 4, Material.COBBLESTONE);
        w.box(0, 1, 0, 0, 3, 4, Material.COBBLESTONE);
        w.box(4, 1, 0, 4, 3, 4, Material.COBBLESTONE);
        w.set(0, 1, 2, Material.OAK_DOOR);
        w.set(0, 2, 2, Material.OAK_DOOR);
        w.extra.put(RoomScanner.key(0, 2, 2), new int[]{0, -1, 0});
        w.set(1, 1, 1, Material.RED_BED);
        w.set(1, 1, 2, Material.RED_BED);
        w.extra.put(RoomScanner.key(1, 1, 2), new int[]{0, 0, -1});
        w.set(3, 1, 3, Material.CRAFTING_TABLE);
        w.set(3, 2, 1, Material.TORCH);
        return w;
    }

    private static RoomScanner.Room scan(World w) {
        return RoomScanner.scan(w, 2, 1, 2, 4000, GROUPS.of("stone"));
    }

    @Test
    void shippedBuildingsResolve() {
        List<String> warnings = new ArrayList<>(WARNINGS);
        Map<String, BuildingSpec> specs = specs(warnings);
        assertEquals(List.of(), warnings);
        assertEquals(7, specs.size(), "seven eras need a building, the others none");
        long staff = specs.values().stream().filter(BuildingSpec::staff).count();
        assertEquals(3, staff, "the Town Hall, Library and Citadel go to staff");
        assertTrue(specs.get("townhouse").count() == 2);
    }

    @Test
    void everyBuildingRequirementNamesAShippedBuilding() {
        Map<String, BuildingSpec> specs = specs(new ArrayList<>());
        int found = 0;
        for (Map<?, ?> era : ERAS.getMapList("eras")) {
            for (Object raw : list(era, "requirements")) {
                Map<?, ?> requirement = (Map<?, ?>) raw;
                if (!"building".equals(requirement.get("type"))) continue;
                assertTrue(specs.containsKey(String.valueOf(requirement.get("building"))), String.valueOf(requirement));
                found++;
            }
        }
        assertEquals(specs.size(), found, "each building is asked for once");
    }

    /** A building is raised before its era, so each group it needs offers a block the era before already unlocks. */
    @Test
    void everyNeededBlockCanBeCraftedBeforeTheEra() {
        Map<Material, Integer> gated = new HashMap<>();
        List<Map<?, ?>> eras = ERAS.getMapList("eras");
        for (int i = 0; i < eras.size(); i++) {
            for (Object line : list(eras.get(i), "unlocks")) {
                Unlock unlock = Unlock.parse(String.valueOf(line), List.of(Material.values()), w -> { });
                if (unlock != null) for (Material m : unlock.materials()) gated.merge(m, i, Math::min);
            }
        }
        Map<String, BuildingSpec> specs = specs(new ArrayList<>());
        List<String> problems = new ArrayList<>();
        for (int i = 0; i < eras.size(); i++) {
            for (Object raw : list(eras.get(i), "requirements")) {
                Map<?, ?> requirement = (Map<?, ?>) raw;
                if (!"building".equals(requirement.get("type"))) continue;
                BuildingSpec spec = specs.get(String.valueOf(requirement.get("building")));
                int built = i - 1;
                for (String group : spec.needs().keySet()) {
                    boolean available = GROUPS.of(group).stream().anyMatch(m -> gated.getOrDefault(m, -1) <= built);
                    if (!available) problems.add(spec.id() + " needs " + group + " before era " + eras.get(i).get("id"));
                }
                if (spec.stone() > 0 && GROUPS.of("stone").stream().noneMatch(m -> gated.getOrDefault(m, -1) <= built)) {
                    problems.add(spec.id() + " needs stone");
                }
            }
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void aClosedHutPasses() {
        RoomScanner.Room room = scan(hut());
        assertEquals(Problem.NONE, room.problem());
        assertEquals(9, room.floor(), "the bed and table stand on floor tiles too");
        assertEquals(1, room.count(GROUPS.of("bed")), "a bed counts once");
        assertEquals(1, room.count(GROUPS.of("door")), "a door counts once, even with the bed in front of its lower half");
        assertEquals(1, room.count(GROUPS.of("light")));
        BuildingSpec hut = specs(new ArrayList<>()).get("hut");
        assertEquals(List.of(), hut.missing(room, GROUPS));
    }

    @Test
    void aHutWithoutATableSaysWhatIsMissing() {
        World w = hut();
        w.set(3, 1, 3, Material.AIR);
        BuildingSpec hut = specs(new ArrayList<>()).get("hut");
        List<BuildingSpec.Shortfall> missing = hut.missing(scan(w), GROUPS);
        assertEquals(List.of(new BuildingSpec.Shortfall("crafting_table", 0, 1)), missing);
    }

    @Test
    void aHoleInTheRoofLetsTheSkyIn() {
        World w = hut();
        w.set(2, 4, 2, Material.AIR);
        assertEquals(Problem.OPEN, scan(w).problem());
    }

    @Test
    void anOpenDoorwayLeaksOutside() {
        World w = hut();
        w.set(0, 1, 2, Material.AIR);
        w.set(0, 2, 2, Material.AIR);
        assertEquals(Problem.OPEN, scan(w).problem());
    }

    @Test
    void theRoomMustStandOnOwnLand() {
        World w = hut();
        w.foreignFromX = 3;
        assertEquals(Problem.FOREIGN_LAND, scan(w).problem());
    }

    @Test
    void standingInAWallFails() {
        World w = hut();
        assertEquals(Problem.SOLID_START, RoomScanner.scan(w, 0, 1, 0, 4000, GROUPS.of("stone")).problem());
    }

    @Test
    void stoneShareCountsFullBlocksOnly() {
        RoomScanner.Room room = scan(hut());
        // cobblestone walls against plank floor and roof; doors, beds and tables are not full blocks and don't count
        assertTrue(room.stonePercent() > 50 && room.stonePercent() < 80, "stone share " + room.stonePercent());
        World w = hut();
        w.box(0, 0, 0, 4, 0, 4, Material.STONE_BRICKS);
        w.box(0, 4, 0, 4, 4, 4, Material.STONE_BRICKS);
        assertEquals(100, scan(w).stonePercent());
    }

    @Test
    void aSecondTownhouseMustBeAnotherRoom() {
        RoomScanner.Room room = scan(hut());
        assertTrue(room.contains(2, 1, 2));
        assertFalse(room.contains(10, 1, 10));
    }
}
