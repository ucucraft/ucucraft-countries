package com.ucucraft.countries.menu.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.ucucraft.countries.menu.view.MenuData;
import com.ucucraft.ui.core.IconRef;

import net.kyori.adventure.text.Component;

/**
 * Made-up worlds for the screens to draw: a wanderer, a leader, a plain citizen and a stress
 * case with the longest names and the most of everything the plugin allows.
 */
final class Fixture implements MenuData {

    enum Kind { WANDERER, LEADER, CITIZEN, STRESS }

    static final UUID VIEWER = uuid(1);

    final Kind kind;
    final boolean stress;
    final List<CountryCard> cards = new ArrayList<>();
    final int panRange = 12;

    Fixture(Kind kind) {
        this.kind = kind;
        this.stress = kind == Kind.STRESS;
        String[] names = stress
                ? new String[]{"WWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWW", "Mmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmm", "The Grand Duchy of Long",
                "Велике Князівство Щасливої Землі", "@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@", "ЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖЖ", "Avalon", "Nordmark",
                "Sunreach", "Kestrel Isles", "Duskwater", "Emberfall"}
                : new String[]{"Avalon", "Nordmark", "Sunreach", "Kestrel Isles", "Duskwater", "Emberfall"};
        Relation[] relations = {Relation.OWN, Relation.ALLY, Relation.WAR, Relation.NEUTRAL, Relation.NEUTRAL, Relation.ALLY};
        for (int i = 0; i < names.length; i++) {
            Relation relation = kind == Kind.WANDERER ? Relation.NONE : relations[i % relations.length];
            if (i > 0 && relation == Relation.OWN) {
                relation = Relation.NEUTRAL;
            }
            int members = stress ? 99 - i : 12 - i;
            cards.add(new CountryCard(uuid(100 + i), names[i], IconRef.of(i % 2 == 0 ? "minecraft:red_banner" : "minecraft:blue_banner"),
                    relation, members, members / 3, stress ? 1234 : 40 - i * 3, i == 3 ? -1 : (stress ? 9999 : 60),
                    stress ? "WWWWWWWWWWWWWWWW" : "Leader" + i,
                    Component.text(stress ? "The Age of Very Long Era Names" : "Iron Age"),
                    IconRef.of("minecraft:iron_pickaxe"),
                    i == 2 ? null : Component.text(stress ? "Path of the Endless Horizon" : "Merchant")));
        }
    }

    static UUID uuid(int n) {
        return new UUID(0, n);
    }

    private boolean member() {
        return kind != Kind.WANDERER;
    }

    private boolean leader() {
        return kind == Kind.LEADER || kind == Kind.STRESS;
    }

    @Override
    public Me me(UUID viewer) {
        if (!member()) {
            return new Me(viewer, "Wanderer", null, null, false, false, false, false, stress ? 9 : 2, 0, false, true, true);
        }
        return new Me(viewer, stress ? "WWWWWWWWWWWWWWWW" : "Steve", cards.getFirst(), leader() ? "<gold>Leader</gold>" : "<gray>Citizen</gray>",
                leader(), leader(), leader(), leader(), 0, stress ? 12 : 2, leader(), true, true);
    }

    @Override
    public List<CountryCard> countries(UUID viewer) {
        return cards;
    }

    @Override
    public CountryCard country(UUID viewer, UUID country) {
        return cards.stream().filter(c -> c.id().equals(country)).findFirst().orElse(null);
    }

    @Override
    public List<Member> members(UUID country) {
        List<Member> members = new ArrayList<>();
        int count = stress ? 99 : 12;
        // As in config.yml: rank names carry their colour.
        String[] ranks = {"<gold>Leader</gold>", "<aqua>Minister</aqua>", "<gray>Citizen</gray>", "<gray>Citizen</gray>", "Recruit"};
        for (int i = 0; i < count; i++) {
            String name = i == 0 && member() ? (stress ? "WWWWWWWWWWWWWWWW" : "Steve") : (stress ? String.format("MMMMMMMMMMMMMM%02d", i) : "Player" + i);
            UUID id = i == 0 ? VIEWER : uuid(1000 + i);
            members.add(new Member(id, name, IconRef.of("head:" + name), ranks[Math.min(i, ranks.length - 1)],
                    Math.min(i, 4), i % 3 == 0, i < 2, i == 3, i == 0));
        }
        return members;
    }

    @Override
    public MemberActions memberActions(UUID viewer, UUID target) {
        if (!leader() || viewer.equals(target)) {
            return new MemberActions(null, null, false, false, null);
        }
        return new MemberActions("<aqua>Minister</aqua>", "Recruit", true, true, "<aqua>Minister</aqua>");
    }

    @Override
    public Foreign foreign(UUID viewer, UUID country) {
        List<String> allies = stress ? cards.stream().map(CountryCard::name).toList() : List.of("Nordmark");
        List<String> wars = stress ? allies : List.of("Sunreach");
        CountryCard card = country(viewer, country);
        boolean allied = card != null && card.relation() == Relation.ALLY;
        boolean war = card != null && card.relation() == Relation.WAR;
        return new Foreign(leader(), allied, war, !allied && !war, war,
                member() ? null : "Leader1", allies, wars);
    }

    @Override
    public List<Offer> offers(UUID viewer) {
        if (!member()) {
            return List.of();
        }
        List<Offer> offers = new ArrayList<>();
        for (int i = 1; i < (stress ? cards.size() : 3); i++) {
            offers.add(new Offer(cards.get(i).id(), cards.get(i).name(), i % 2 == 1));
        }
        return offers;
    }

    @Override
    public List<Invitation> invitations(UUID viewer) {
        if (member()) {
            return List.of();
        }
        List<Invitation> out = new ArrayList<>();
        for (int i = 0; i < (stress ? 9 : 2); i++) {
            CountryCard card = cards.get(i % cards.size());
            out.add(new Invitation(card.id(), card.name(), stress ? "WWWWWWWWWWWWWWWW" : "Leader" + i));
        }
        return out;
    }

    @Override
    public List<String> invitable(UUID viewer) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < (stress ? 40 : 5); i++) {
            names.add(stress ? String.format("WWWWWWWWWWWWWW%02d", i) : "Newcomer" + i);
        }
        return names;
    }

    @Override
    public Land land(UUID viewer) {
        return new Land("world", 3, -2, 3 * 16 + 8, -2 * 16 + 8, 45f, stress ? 9998 : 25, stress ? 9999 : 40, 7,
                leader(), false, member());
    }

    @Override
    public Chunk chunk(UUID viewer, Land land, int x, int z) {
        int dx = x - land.x();
        int dz = z - land.z();
        if (member() && Math.abs(dx) <= 2 && Math.abs(dz) <= 2) {
            return new Chunk(x, z, Tile.OWN, cards.getFirst().name(), cards.getFirst().id());
        }
        if (dx >= 5 && dx <= 7 && dz >= -4 && dz <= -2) {
            return new Chunk(x, z, member() ? Tile.ALLY : Tile.FOREIGN, cards.get(1).name(), cards.get(1).id());
        }
        if (dx >= -8 && dx <= -6 && dz >= 2 && dz <= 4) {
            return new Chunk(x, z, member() ? Tile.ENEMY : Tile.FOREIGN, cards.get(2).name(), cards.get(2).id());
        }
        if (dx >= 3 && dx <= 4 && dz >= 4) {
            return new Chunk(x, z, Tile.FOREIGN, cards.get(3).name(), cards.get(3).id());
        }
        boolean claimable = leader() && Math.abs(dx) == 3 && Math.abs(dz) <= 3;
        return new Chunk(x, z, claimable ? Tile.CLAIMABLE : Tile.WILD, null, null);
    }

    @Override
    public EraView era(UUID viewer) {
        if (!member()) {
            return null;
        }
        String[] eras = {"Stone", "Bronze", "Iron", "Medieval", "Renaissance", "Industrial", "Modern", "Space"};
        String[] icons = {"minecraft:cobblestone", "minecraft:copper_ingot", "minecraft:iron_ingot", "minecraft:shield",
                "minecraft:book", "minecraft:piston", "minecraft:redstone", "minecraft:elytra"};
        List<EraStep> ladder = new ArrayList<>();
        for (int i = 0; i < eras.length; i++) {
            ladder.add(new EraStep(Component.text(stress ? eras[i] + " of Extremely Long Names" : eras[i]),
                    IconRef.of(icons[i]), i <= 2, i == 2));
        }
        String[] unlocked = {"crossbow", "shield", "iron_door", "anvil", "blast_furnace", "chain", "lantern", "bell", "spyglass",
                "compass", "clock", "minecart", "rail", "piston", "observer", "hopper"};
        List<EraUnlock> unlocks = new ArrayList<>();
        for (int i = 0; i < (stress ? 16 : 5); i++) {
            unlocks.add(slot(unlocked[i]));
        }
        return new EraView(ladder, ladder.get(2).name(), ladder.get(2).icon(), stress ? "999d 23h" : "3d 4h",
                ladder.get(3).name(), ladder.get(3).icon(), 0.62, requirements(EraState.NEXT), unlocks, leader(), false, true);
    }

    /** The shapes a requirement takes in the stock ladder; under stress, twice over with the largest numbers. */
    private List<Requirement> requirements(EraState state) {
        boolean live = state == EraState.NEXT;
        boolean done = state == EraState.PAST || state == EraState.CURRENT;
        List<Requirement> out = new ArrayList<>();
        for (int round = 0; round < (stress ? 2 : 1); round++) {
            out.add(new Requirement(Component.text(stress ? "Active country minutes in this era of very long names: 99999/99999"
                    : "Active country minutes in this era: 240/240"), done || live ? 1 : 0, done || live));
            out.add(new Requirement(Component.text("Spend 6h in this era (2h/6h)"), done ? 1 : live ? 0.33 : 0, done));
            out.add(new Requirement(Component.text("Deposit any one of these"), done ? 1 : live ? 0.21 : 0, done, List.of(
                    need("cobblestone", live ? 40 : -1, 192), need("cobbled_deepslate", live ? 0 : -1, 192),
                    need("sandstone", live ? 0 : -1, 96), need("gravel", live ? 12 : -1, 192)), true, null));
            out.add(new Requirement(Component.text("Resources"), done ? 1 : live ? 1 : 0, done || live,
                    List.of(need("furnace", live ? 6 : -1, 6)), false, null));
            out.add(new Requirement(Component.text("Build a Hut"), done ? 1 : 0, done, List.of(), false, hut(done)));
            if (stress) {
                List<ItemNeed> many = new ArrayList<>();
                for (String id : List.of("prismarine_shard", "nautilus_shell", "echo_shard", "breeze_rod", "heart_of_the_sea", "diamond", "emerald")) {
                    many.add(need(id, live ? 99999 : -1, 99999));
                }
                out.add(new Requirement(Component.text("Deposit any one of these"), done || live ? 1 : 0, done || live, many, true, null));
                out.add(new Requirement(Component.text("Build a Citadel"), 0.5, done, List.of(), false, citadel(done, live && round == 1)));
            }
        }
        return out;
    }

    private ItemNeed need(String id, int have, int need) {
        return new ItemNeed(IconRef.of("minecraft:" + id), Component.text(stress ? "A very long item name for " + id : id.replace('_', ' ')),
                have, need);
    }

    private static BuildingPart part(String name, int need, String... accepts) {
        List<EraUnlock> blocks = java.util.Arrays.stream(accepts).map(Fixture::slot).toList();
        return new BuildingPart(PartKind.BLOCKS, blocks.getFirst().icon(), Component.text(name), need, blocks);
    }

    private static final BuildingPart FLOOR = new BuildingPart(PartKind.FLOOR, IconRef.of("minecraft:oak_planks"),
            Component.text("Floor tiles"), 6, List.of());

    private static Building hut(boolean done) {
        return new Building("hut", Component.text("Hut"), IconRef.of("minecraft:white_bed"), done ? 1 : 0, 1, false, false, 4000,
                List.of(FLOOR, part("Bed", 1, "white_bed", "orange_bed", "magenta_bed", "light_blue_bed", "yellow_bed", "lime_bed",
                                "pink_bed", "gray_bed", "light_gray_bed", "cyan_bed", "purple_bed", "blue_bed", "brown_bed", "green_bed",
                                "red_bed", "black_bed"),
                        part("Door", 1, "oak_door", "spruce_door", "birch_door", "iron_door"), part("Crafting table", 1, "crafting_table")));
    }

    /** More of everything than any stock building: all part kinds, long names and a group of sixty blocks. */
    private Building citadel(boolean done, boolean waiting) {
        String[] stones = new String[60];
        for (int i = 0; i < stones.length; i++) {
            stones[i] = "stone_kind_" + i;
        }
        return new Building("citadel" + (waiting ? "-waiting" : ""), Component.text("The Grand Citadel of a Hundred Banners"),
                IconRef.of("minecraft:heavy_core"), done ? 2 : 1, 2, true, waiting, 99999,
                List.of(FLOOR, new BuildingPart(PartKind.STONE, IconRef.of("minecraft:stone_bricks"), Component.text("Stone or brick"), 70,
                                java.util.Arrays.stream(stones).map(Fixture::slot).toList()),
                        part("Heavy core", 1, "heavy_core"), part("Enchanting table with a long name", 9999, "enchanting_table"),
                        part("Bookshelf", 15, "bookshelf"), part("Brewing stand", 1, "brewing_stand"), part("Ender chest", 1, "ender_chest"),
                        part("Light", 99, "torch", "lantern"), part("Banner", 2, "white_banner", "red_banner")));
    }

    @Override
    public Paths paths(UUID viewer) {
        if (!member()) {
            return null;
        }
        List<PathCard> all = new ArrayList<>();
        String[] names = {"Merchant", "Warlord", "Scholar"};
        for (int i = 0; i < 3; i++) {
            all.add(new PathCard(names[i].toLowerCase(), Component.text(stress ? "Path of the Endless Horizon " + i : names[i]),
                    List.of(Component.text(stress ? "A description that goes on and on about bonuses and more bonuses for everyone"
                            : "Trade and prosper.")), i == 0));
        }
        List<Ability> abilities = List.of(new Ability("rally", Component.text(stress ? "Rally of the Hundred Banners" : "Rally",
                net.kyori.adventure.text.format.NamedTextColor.RED), 0),
                new Ability("feast", Component.text("Feast"), 754));
        return new Paths(all.getFirst(), Component.text("Guild Hall"), Component.text("Medieval"), all, abilities);
    }

    @Override
    public PathDetail path(UUID viewer, String id) {
        Paths paths = paths(viewer);
        if (paths == null) {
            return null;
        }
        PathCard card = paths.all().stream().filter(p -> p.id().equals(id)).findFirst().orElse(null);
        if (card == null) {
            return null;
        }
        List<PathTier> tiers = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            List<Component> lines = new ArrayList<>();
            for (int j = 0; j < (stress ? 8 : 2); j++) {
                lines.add(Component.text(stress ? "+25% something rather wordy for tier " + i : "+10% trade " + j));
            }
            tiers.add(new PathTier(Component.text("Tier " + (i + 1), net.kyori.adventure.text.format.NamedTextColor.GOLD), Component.text(i == 0 ? "Bronze" : "Medieval"), i == 0, lines));
        }
        return new PathDetail(card, tiers, leader() ? null : "ui-leader-only", true);
    }

    @Override
    public PathTree tree(UUID viewer) {
        Paths paths = paths(viewer);
        if (paths == null || paths.own() == null) {
            return null;
        }
        String[] eras = {"Copper Age", "Iron Age", "Golden Age", "Diamond Age", "Netherite Age"};
        // root, route one (3), route two (3), capstone; the same shape as paths.yml
        String[][] names = {
                {"Edge", "Tempo", "Spearhead", "Bloodrush", "Heavy Hand", "Cleave", "Battle Fury", "Charge"},
                {"Hearth", "Shieldwall", "Rooted", "Bastion", "Stout", "Field Dressing", "Siegecraft", "Hold the Line"},
                {"Fletching", "Light Feet", "Volley", "Rally", "Steady Aim", "Crossbowman", "Fall Back", "Hunt"}};
        int[] columns = {0, 1, 2, 3, 1, 2, 3, 4};
        int[][] parents = {{}, {0}, {1}, {2}, {0}, {4}, {5}, {3, 6}};
        boolean[][] taken = {
                {true, true, true, false, true, false, false, false},
                {true, false, false, false, false, false, false, false},
                {false, false, false, false, false, false, false, false}};
        String[] branches = {"Vanguard", "Bulwark", "Skirmisher"};
        net.kyori.adventure.text.format.NamedTextColor[] colors = {net.kyori.adventure.text.format.NamedTextColor.RED,
                net.kyori.adventure.text.format.NamedTextColor.GOLD, net.kyori.adventure.text.format.NamedTextColor.WHITE};
        String[] icons = {"iron_sword", "clock", "iron_spear", "redstone", "iron_axe", "diamond_axe", "blaze_powder", "goat_horn"};
        int reached = 2;
        int points = 7;
        int spent = 0;
        for (boolean[] row : taken) {
            for (boolean t : row) {
                spent += t ? 1 : 0;
            }
        }
        int left = points - spent;
        List<Component> milestones = new ArrayList<>();
        for (String era : eras) {
            milestones.add(Component.text(stress ? era + " of the Long Name" : era));
        }
        List<PathBranchRow> rows = new ArrayList<>();
        for (int b = 0; b < 3; b++) {
            List<PathNode> nodes = new ArrayList<>();
            int count = 0;
            for (int n = 0; n < names[b].length; n++) {
                boolean parentTaken = parents[n].length == 0;
                List<Integer> parentList = new ArrayList<>();
                List<String> parentNames = new ArrayList<>();
                for (int p : parents[n]) {
                    parentTaken |= taken[b][p];
                    parentList.add(p);
                    parentNames.add(names[b][p]);
                }
                NodeState state;
                if (taken[b][n]) {
                    state = NodeState.TAKEN;
                    count++;
                } else if (columns[n] > reached) {
                    state = NodeState.LOCKED;
                } else if (!parentTaken) {
                    state = NodeState.NEEDS_PARENT;
                } else {
                    state = left > 0 ? NodeState.OPEN : NodeState.NO_POINTS;
                }
                String name = stress ? names[b][n] + " of the Hundred Banners" : names[b][n];
                nodes.add(new PathNode(names[b][n].toLowerCase().replace(' ', '-'), columns[n], Component.text(name),
                        List.of(Component.text(stress ? "+25% something rather wordy for this node and more" : "+10% " + name)),
                        parentList, parentNames.isEmpty() ? null : Component.text(String.join(" or ", parentNames)), state,
                        "minecraft:" + icons[n]));
            }
            rows.add(new PathBranchRow(branches[b].toLowerCase(), Component.text(stress ? branches[b] + " of the Endless Horizon" : branches[b], colors[b]),
                    count, nodes));
        }
        return new PathTree(paths.own().name(), milestones, rows, null, 5, left, points,
                leader() ? null : "ui-leader-only", stress, "8 Diamond",
                List.of(new ItemAmount(IconRef.of("minecraft:diamond"), Component.text("diamond"), 8)), 0, null);
    }

    /** Grass with a river along z = 1 and a sand bank; chunks far east were never generated. */
    @Override
    public int[] terrain(UUID viewer, String world, int x, int z) {
        if (x > 40) {
            return null;
        }
        int[] out = new int[4];
        for (int q = 0; q < 4; q++) {
            int bz = z * 2 + q / 2;
            int bx = x * 2 + q % 2;
            boolean water = bz == 2 || bz == 3;
            boolean sand = bz == 1 || bz == 4;
            int base = water ? 0xFF3F76E4 : sand ? 0xFFDBD3A0 : 0xFF7FB238;
            int shade = ((bx * 31 + bz * 17) & 3) * 6 - 9;
            out[q] = 0xFF000000 | channel(base >> 16, shade) << 16 | channel(base >> 8, shade) << 8 | channel(base, shade);
        }
        return out;
    }

    private static int channel(int value, int shade) {
        return Math.max(0, Math.min(255, (value & 0xFF) + shade));
    }

    /** The home patch around the player and, for the leader, an outpost far away. */
    @Override
    public List<LandCluster> ownLand(UUID viewer) {
        if (!member()) {
            return List.of();
        }
        return leader() ? List.of(new LandCluster(3, -2, 25), new LandCluster(200, 150, 4))
                : List.of(new LandCluster(3, -2, 25));
    }

    @Override
    public EraDetail eraDetail(UUID viewer, int index) {
        EraView view = era(viewer);
        if (view == null || index < 0 || index >= view.ladder().size()) {
            return null;
        }
        EraStep step = view.ladder().get(index);
        EraState state = index < 2 ? EraState.PAST : index == 2 ? EraState.CURRENT : index == 3 ? EraState.NEXT : EraState.FUTURE;
        List<Requirement> requirements = index == 0 ? List.of() : requirements(state);
        String[] items = {"crossbow", "shield", "iron_door", "anvil", "blast_furnace", "chain", "lantern", "bell",
                "netherite_sword", "spyglass", "compass", "clock", "minecart", "rail", "piston",
                "observer", "hopper", "dropper", "dispenser", "comparator", "repeater", "target", "lectern", "loom",
                "smithing_table", "grindstone", "stonecutter", "cartography_table"};
        List<EraUnlock> unlocks = new ArrayList<>();
        int count = stress ? items.length : index == 7 ? 0 : 3 + index * 2;
        for (int i = 0; i < Math.min(count, items.length); i++) {
            String id = items[i];
            unlocks.add(new EraUnlock(IconRef.of("minecraft:" + id), Component.text(stress
                    ? "A very long item name for " + id : id.replace('_', ' ')), recipe(id)));
        }
        List<EraUnlock> ships = index == 3 || stress
                ? java.util.stream.Stream.of("Smallship", "Mirewood Punt", "Fjord Longship", "Dune Felucca")
                        .map(name -> new EraUnlock(IconRef.of("minecraft:oak_boat"),
                                Component.text(stress ? name + " of the Line of Battle" : name))).toList()
                : List.of();
        List<Component> perks = new ArrayList<>();
        perks.add(Component.text(stress ? "Land: 99999 chunks, +9999 per citizen" : "Land: " + (10 + index * 5) + " chunks, +2 per citizen"));
        if (stress) {
            perks.add(Component.text("Path of the Endless Horizon: Tier of the Hundred Banners and Many Words"));
        }
        return new EraDetail(index, view.ladder().size(), step.name(), step.icon(), state, requirements, unlocks, ships, caps(), perks);
    }

    private List<ItemAmount> caps() {
        List<ItemAmount> out = new ArrayList<>();
        int[] amounts = {768, 256, 64, 16};
        String[] metals = {"copper_ingot", "iron_ingot", "gold_ingot", "diamond"};
        for (int i = 0; i < metals.length; i++) {
            out.add(new ItemAmount(IconRef.of("minecraft:" + metals[i]), Component.text(metals[i].replace('_', ' ')),
                    stress ? 9999 : amounts[i]));
        }
        return out;
    }

    @Override
    public Treasury treasury(UUID viewer, int page) {
        if (!member()) {
            return null;
        }
        int pages = stress ? 9 : 3;
        int current = Math.max(1, Math.min(pages, page));
        int perPage = 45;
        String[] kinds = {"iron_ingot", "gold_ingot", "diamond", "oak_log", "cobblestone", "bread", "copper_ingot", "emerald"};
        List<VaultStack> stacks = new ArrayList<>();
        int filled = stress ? perPage : 13;
        for (int i = 0; i < filled; i++) {
            int slot = (current - 1) * perPage + i;
            String kind = kinds[(slot * 5) % kinds.length];
            int amount = stress ? 64 : 1 + (slot * 7) % 64;
            stacks.add(new VaultStack(slot, IconRef.of("minecraft:" + kind), Component.text(stress
                    ? "Extremely Long Custom Item Name " + slot : kind.replace('_', ' ')), amount));
        }
        List<CarriedStack> carried = new ArrayList<>();
        for (int slot = 0; slot < 36; slot++) {
            if (stress || slot % 3 == 0) {
                String kind = kinds[slot % kinds.length];
                carried.add(new CarriedStack(slot, IconRef.of("minecraft:" + kind), Component.text(kind.replace('_', ' ')),
                        stress ? 64 : 1 + slot));
            }
        }
        return new Treasury(cards.getFirst().name(), current, pages, perPage, stacks, stress ? 405 : 13,
                pages * perPage, caps(), leader(), leader(), carried);
    }

    @Override
    public List<Steward> stewards(UUID viewer) {
        if (!member()) {
            return List.of();
        }
        List<Steward> out = new ArrayList<>();
        for (Member m : members(cards.getFirst().id())) {
            if (m.leader()) {
                continue;
            }
            out.add(new Steward(m.id(), m.name(), m.head(), m.rank(), m.trusted() || m.withdraw(), m.withdraw()));
        }
        return out;
    }

    @Override
    public Flag flag(UUID country) {
        if (country(VIEWER, country) == null) {
            return null;
        }
        if (stress) {
            List<FlagLayer> layers = new ArrayList<>();
            String[] patterns = {"stripe_top", "border", "creeper", "gradient_up", "flower", "globe"};
            for (int i = 0; i < MAX_FLAG_LAYERS; i++) {
                layers.add(new FlagLayer(patterns[i], i % 2 == 0 ? "light_blue" : "magenta"));
            }
            return new Flag("light_gray", layers);
        }
        return new Flag("white", List.of(new FlagLayer("stripe_top", "red"), new FlagLayer("border", "black")));
    }

    @Override
    public List<String> flagPatterns() {
        return List.of("border", "bricks", "circle", "creeper", "cross", "curly_border", "diagonal_left", "diagonal_right",
                "diagonal_up_left", "diagonal_up_right", "flow", "flower", "globe", "gradient", "gradient_up", "guster",
                "half_horizontal", "half_horizontal_bottom", "half_vertical", "half_vertical_right", "mojang", "piglin",
                "rhombus", "skull", "small_stripes", "square_bottom_left", "square_bottom_right", "square_top_left",
                "square_top_right", "straight_cross", "stripe_bottom", "stripe_center", "stripe_downleft",
                "stripe_downright", "stripe_left", "stripe_middle", "stripe_right", "stripe_top", "triangle_bottom",
                "triangle_top", "triangles_bottom", "triangles_top");
    }

    @Override
    public List<Dye> dyes() {
        String[] ids = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan",
                "purple", "blue", "brown", "green", "red", "black"};
        int[] rgb = {0xF9FFFE, 0xF9801D, 0xC74EBD, 0x3AB3DA, 0xFED83D, 0x80C71F, 0xF38BAA, 0x474F52, 0x9D9D97, 0x169C9C,
                0x8932B8, 0x3C44AA, 0x835432, 0x5E7C16, 0xB02E26, 0x1D1D21};
        List<Dye> out = new ArrayList<>();
        for (int i = 0; i < ids.length; i++) {
            out.add(new Dye(ids[i], rgb[i]));
        }
        return out;
    }

    @Override
    public int nameMaxLength() {
        return 32;
    }

    @Override
    public Raid raid(UUID viewer) {
        if (!member()) {
            return null;
        }
        if (stress) {
            List<RaidTarget> targets = new ArrayList<>();
            for (int i = 1; i <= 5; i++) {
                targets.add(new RaidTarget(cards.get(i).name(), i % 4));
            }
            return new Raid("shield", "1h 59m", 99, 1, 16, 99, 9999, 100, "Honourable", true, 99, 2, 99, 4, 3,
                    "23h 59m", targets, 33, 10, 3);
        }
        return kind == Kind.LEADER
                ? new Raid("open", null, 2, 1, 7, 1, 46, 63, "Neutral", true, 1, 2, 4, 4, 3, "6h 12m",
                        List.of(new RaidTarget("Nordmark", 2)), 33, 10, 3)
                : new Raid("closed", null, 0, 1, 7, 0, -1, -1, null, true, 0, 2, 0, 4, 3, "6h 12m", List.of(), 33, 10, 3);
    }

    @Override
    public List<ExtraTile> extraTiles(UUID viewer) {
        // Stands in for the Skills plugin's Classes tile.
        return member() ? List.of(new ExtraTile("classes", IconRef.of("minecraft:paper"), Component.text("Classes"),
                Component.text(stress ? "Thief, level 5 of 5" : "Thief, level 2"), Component.text("Your class and its abilities"),
                StandIn::new)) : List.of();
    }

    /** A screen of another plugin, as far as the hall is concerned. */
    static final class StandIn extends com.ucucraft.ui.session.Screen {
        @Override
        public Component title() {
            return Component.text("Classes");
        }

        @Override
        public com.ucucraft.ui.core.Node<?> render(com.ucucraft.ui.session.UiSession ui, float width, float height) {
            return com.ucucraft.ui.core.Label.of(Component.text("Another plugin's screen")).id("stand-in");
        }
    }

    @Override
    public int mapPanRange() {
        return panRange;
    }

    /** Recipes for a few of the era items; the rest have none, as blocks that are only placed. */
    static MenuData.Recipe recipe(String id) {
        return switch (id) {
            case "crossbow" -> craft(1, "stick", "iron_ingot", "stick", "string", "tripwire_hook", "string", null, "stick", null);
            case "shield" -> craft(1, "oak_planks", "iron_ingot", "oak_planks", "oak_planks", "oak_planks", "oak_planks", null, "oak_planks", null);
            case "iron_door" -> craft(3, "iron_ingot", "iron_ingot", null, "iron_ingot", "iron_ingot", null, "iron_ingot", "iron_ingot", null);
            case "anvil" -> craft(1, "iron_block", "iron_block", "iron_block", null, "iron_ingot", null, "iron_ingot", "iron_ingot", "iron_ingot");
            case "chain" -> craft(1, null, "iron_nugget", null, null, "iron_ingot", null, null, "iron_nugget", null);
            case "lantern" -> craft(1, "iron_nugget", "iron_nugget", "iron_nugget", "iron_nugget", "torch", "iron_nugget", "iron_nugget", "iron_nugget", "iron_nugget");
            case "netherite_sword" -> new MenuData.Recipe(MenuData.Recipe.Kind.SMITHING,
                    List.of(slot("netherite_upgrade_smithing_template"), slot("diamond_sword"), slot("netherite_ingot")), 1);
            default -> null;
        };
    }

    private static MenuData.Recipe craft(int count, String... cells) {
        List<EraUnlock> slots = new ArrayList<>();
        for (String cell : cells) {
            slots.add(cell == null ? null : slot(cell));
        }
        return new MenuData.Recipe(MenuData.Recipe.Kind.CRAFTING, slots, count);
    }

    private static EraUnlock slot(String id) {
        return new EraUnlock(IconRef.of("minecraft:" + id), Component.text(id.replace('_', ' ')));
    }
}
