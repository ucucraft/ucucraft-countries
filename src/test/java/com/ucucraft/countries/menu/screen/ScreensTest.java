package com.ucucraft.countries.menu.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.ui.core.Frame;
import com.ucucraft.ui.core.Hit;
import com.ucucraft.ui.core.Node;
import com.ucucraft.ui.lint.HudModel;
import com.ucucraft.ui.lint.VisualLint;
import com.ucucraft.ui.preview.Rasterizer;
import com.ucucraft.ui.session.FakeHost;
import com.ucucraft.ui.session.Kit;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiConfig;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;

/**
 * Every country screen, for every kind of viewer, drawn from fixture data with the real language
 * file and checked for visual bugs: overflowing or overlapping text, unreadable contrast, things
 * outside the panel, tiny or ambiguous click targets, too many entities. Each screen is also
 * checked with every button hovered and after every button is clicked.
 *
 * <p>Previews for people go to build/ui-previews. Golden snapshots in src/test/resources/ui-golden
 * catch unintended changes; rerun with -Pui.updateGolden after an intended one.
 */
class ScreensTest {

    static final UiConfig CONFIG = UiConfig.defaults();
    static final YamlConfiguration LANG = loadLang("en");
    static final YamlConfiguration UKRAINIAN = loadLang("uk");
    static final Set<String> MISSING = new TreeSet<>();
    static final Set<String> TAGGED_RAW = new TreeSet<>();
    static final File PREVIEWS = new File(System.getProperty("ui.previewDir", "build/ui-previews"));
    static final File GOLDEN = new File(System.getProperty("ui.goldenDir", "src/test/resources/ui-golden"));
    static final boolean UPDATE = Boolean.getBoolean("ui.updateGolden");

    record Named(String name, Function<MenuContext, Screen> make) {
        @Override
        public String toString() {
            return name;
        }
    }

    static List<Named> screens() {
        UUID own = Fixture.uuid(100);
        UUID foreign = Fixture.uuid(102);
        return List.of(
                new Named("hall", HallScreen::new),
                new Named("countries", CountriesScreen::new),
                new Named("country-own", c -> new CountryScreen(c, own)),
                new Named("country-foreign", c -> new CountryScreen(c, foreign)),
                new Named("country-ally", c -> new CountryScreen(c, Fixture.uuid(101))),
                new Named("country-gone", c -> new CountryScreen(c, Fixture.uuid(999))),
                new Named("member", c -> new MemberScreen(c, own, Fixture.uuid(1002))),
                new Named("member-self", c -> new MemberScreen(c, own, Fixture.VIEWER)),
                new Named("invite", InviteScreen::new),
                new Named("invitations", InvitationsScreen::new),
                new Named("diplomacy", DiplomacyScreen::new),
                new Named("raids", RaidScreen::new),
                new Named("land", LandScreen::new),
                new Named("progress", ProgressScreen::new),
                new Named("paths", PathsScreen::new),
                new Named("path", c -> new PathTreeScreen(c, "warlord")),
                new Named("path-tree", c -> new PathTreeScreen(c, "merchant")),
                new Named("era-past", c -> new EraScreen(c, 1)),
                new Named("era-next", c -> new EraScreen(c, 3)),
                new Named("era-future", c -> new EraScreen(c, 7)),
                new Named("building", c -> new BuildingScreen(c, 3, "hut")),
                new Named("building-later", c -> new BuildingScreen(c, 5, "hut")),
                new Named("building-large", c -> new BuildingScreen(c, 3, "citadel")),
                new Named("building-waiting", c -> new BuildingScreen(c, 3, "citadel-waiting")),
                new Named("recipe", c -> new RecipeScreen(c, 3, 0)),
                new Named("recipe-smithing", c -> new RecipeScreen(c, 3, 6)),
                new Named("treasury", TreasuryScreen::new),
                new Named("stewards", StewardsScreen::new),
                new Named("flag-own", c -> new FlagScreen(c, own)),
                new Named("flag-foreign", c -> new FlagScreen(c, foreign)));
    }

    static Stream<Arguments> cases() {
        List<Arguments> out = new ArrayList<>();
        for (Fixture.Kind kind : Fixture.Kind.values()) {
            for (Named screen : screens()) {
                out.add(Arguments.of(kind, screen));
            }
        }
        return out.stream();
    }

    // ---- plumbing ----

    private static YamlConfiguration loadLang(String language) {
        try (var in = ScreensTest.class.getClassLoader().getResourceAsStream("lang/" + language + ".yml")) {
            assertNotNull(in, "lang/" + language + ".yml not on the test class path");
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static String text(String key, String... placeholders) {
        return text(LANG, key, placeholders);
    }

    static String text(YamlConfiguration lang, String key, String... placeholders) {
        String value = lang.getString(key);
        if (value == null) {
            MISSING.add(key);
            value = key;
        }
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            value = value.replace("{" + placeholders[i] + "}", placeholders[i + 1]);
        }
        return value;
    }

    static final MenuContext.Lang LANG_ADAPTER = new MenuContext.Lang() {
        @Override
        public Component t(String key, String... placeholders) {
            return MiniMessage.miniMessage().deserialize(text(key, placeholders));
        }

        @Override
        public String raw(String key, String... placeholders) {
            String value = text(key, placeholders);
            if (value.contains("<") && value.contains(">")) {
                TAGGED_RAW.add(key);
            }
            return value;
        }
    };

    static final MenuContext.Lang UKRAINIAN_ADAPTER = new MenuContext.Lang() {
        @Override
        public Component t(String key, String... placeholders) {
            return MiniMessage.miniMessage().deserialize(text(UKRAINIAN, key, placeholders));
        }

        @Override
        public String raw(String key, String... placeholders) {
            return text(UKRAINIAN, key, placeholders);
        }
    };

    static final class Actions implements MenuContext.Actions {
        final List<String> ran = new ArrayList<>();
        final List<String> moved = new ArrayList<>();

        @Override
        public List<Component> run(UUID viewer, String... args) {
            ran.add(String.join(" ", args));
            return List.of(Component.text("Done: " + String.join(" ", args)));
        }

        @Override
        public List<Component> take(UUID viewer, int slot, String expected, boolean half) {
            moved.add("take " + slot + " " + expected + (half ? " half" : ""));
            return List.of(Component.text("Took"));
        }

        @Override
        public List<Component> store(UUID viewer, int inventorySlot, boolean half) {
            moved.add("store " + inventorySlot + (half ? " half" : ""));
            return List.of(Component.text("Stored"));
        }
    }

    /** A session showing the hall with the screen under test on top, as a player would reach it. */
    static final class Run {
        final FakeHost host = new FakeHost();
        final Actions actions = new Actions();
        final Fixture data;
        final MenuContext context;
        final UiSession session;

        Run(Fixture.Kind kind, Named screen) {
            this(kind, screen, LANG_ADAPTER);
        }

        Run(Fixture.Kind kind, Named screen, MenuContext.Lang lang) {
            data = new Fixture(kind);
            context = new MenuContext(Fixture.VIEWER, data, actions, lang, new Kit(CONFIG.theme()), HallScreen::new);
            session = new UiSession(CONFIG, host, UiSession.Texts.english());
            assertTrue(session.open(new HallScreen(context)));
            session.anchored();
            if (!screen.name().equals("hall")) {
                session.push(screen.make().apply(context));
            }
            session.render();
        }

        Frame frame() {
            return session.frame();
        }

        void settle() {
            for (int i = 0; i < CONFIG.clickCooldown() + 1; i++) {
                session.tick();
            }
            session.render();
        }
    }

    static void assertClean(Frame frame, String where) {
        var errors = VisualLint.errors(VisualLint.check(frame, VisualLint.Rules.defaults(CONFIG.entityBudget())));
        if (!errors.isEmpty()) {
            StringBuilder message = new StringBuilder(where).append(": ").append(errors.size()).append(" visual errors");
            errors.stream().limit(25).forEach(e -> message.append("\n  ").append(e));
            fail(message.toString());
        }
    }

    static List<Hit> sample(List<Hit> hits, int max) {
        if (hits.size() <= max) {
            return hits;
        }
        List<Hit> out = new ArrayList<>();
        for (int i = 0; i < max; i++) {
            out.add(hits.get(i * hits.size() / max));
        }
        return out;
    }

    // ---- tests ----

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("cases")
    void drawsWithoutVisualErrors(Fixture.Kind kind, Named screen) throws IOException {
        Run run = new Run(kind, screen);
        String name = kind.name().toLowerCase() + "-" + screen.name();
        assertClean(run.frame(), name);
        assertEquals(run.frame().ops().size(), run.host.live());
        writePreview(name, run.frame());
        compareGolden(name, run.frame());
    }

    /** Ukrainian runs longer than English: nothing may spill over, and no line may lose its end. */
    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("cases")
    void ukrainianFitsToo(Fixture.Kind kind, Named screen) throws IOException {
        Frame frame = new Run(kind, screen, UKRAINIAN_ADAPTER).frame();
        String name = "uk-" + kind.name().toLowerCase() + "-" + screen.name();
        writePreview(name, frame);
        assertClean(frame, name);
        if (kind == Fixture.Kind.STRESS) {
            return; // Its names are longer than any screen on purpose.
        }
        Set<String> english = cut(new Run(kind, screen).frame()).keySet();
        Map<String, String> cut = cut(frame);
        cut.keySet().removeAll(english);
        assertTrue(cut.isEmpty(), name + " cuts off " + cut);
    }

    /** Texts that end in an ellipsis because they did not fit, by key. */
    private static Map<String, String> cut(Frame frame) {
        Map<String, String> out = new LinkedHashMap<>();
        for (var op : frame.ops()) {
            if (op instanceof com.ucucraft.ui.core.DrawOp.TextOp text) {
                String words = com.ucucraft.ui.core.FontMetrics.plain(text.text());
                if (words.endsWith("\u2026")) {
                    out.put(op.key(), words);
                }
            }
        }
        return out;
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("cases")
    void everyHoverStateIsClean(Fixture.Kind kind, Named screen) {
        Run run = new Run(kind, screen);
        List<Hit> hits = sample(run.frame().hits(), 30);
        for (Hit hit : hits) {
            run.session.pointer(hit.bounds().cx(), hit.bounds().cy());
            run.session.render();
            assertClean(run.frame(), kind + " " + screen + " hovering " + hit.key());
        }
    }

    /** Clicks every button once in a fresh session and checks whatever comes up next. */
    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("cases")
    void everyClickLeadsSomewhereClean(Fixture.Kind kind, Named screen) {
        List<String> keys = sample(new Run(kind, screen).frame().hits().stream().filter(Hit::clickable).toList(), 40)
                .stream().map(Hit::key).toList();
        for (String key : keys) {
            Run run = new Run(kind, screen);
            run.settle();
            Hit hit = run.frame().hit(key);
            assertNotNull(hit, key);
            run.session.pointer(hit.bounds().cx(), hit.bounds().cy());
            run.session.click(Node.Click.PRIMARY);
            if (run.host.submit != null) {
                run.host.answer("Testland");
            }
            run.settle();
            if (run.session.state() == UiSession.State.CLOSED) {
                assertEquals(0, run.host.live(), "closing via " + key + " left entities");
                continue;
            }
            assertClean(run.frame(), kind + " " + screen + " after clicking " + key);
            if (run.session.hasModal()) {
                Hit yes = run.frame().hitById("modal-yes");
                assertNotNull(yes, "confirmation without a yes button after " + key);
                run.session.pointer(yes.bounds().cx(), yes.bounds().cy());
                run.session.click(Node.Click.PRIMARY);
                run.settle();
                assertTrue(!run.actions.ran.isEmpty() || run.session.depth() >= 1,
                        "confirming " + key + " did nothing");
                assertClean(run.frame(), kind + " " + screen + " after confirming " + key);
            }
        }
    }

    @Test
    void landMapPansOnlyAsFarAsTheRange() {
        Run run = new Run(Fixture.Kind.CITIZEN, new Named("land", LandScreen::new));
        LandScreen land = (LandScreen) run.session.top();
        for (int i = 0; i < 1000; i++) {
            run.session.move(1, 0);
            run.session.move(0, -1);
        }
        assertEquals(3 + run.data.panRange, land.centreChunkX());
        assertEquals(-2 - run.data.panRange, land.centreChunkZ());
        run.session.render();
        assertClean(run.frame(), "land panned to the corner");
        for (int i = 0; i < 2000; i++) {
            run.session.move(-1, 1);
        }
        assertEquals(3 - run.data.panRange, land.centreChunkX());
        assertEquals(-2 + run.data.panRange, land.centreChunkZ());
    }

    @Test
    void landPanningOnlyRecoloursRows() {
        Run run = new Run(Fixture.Kind.LEADER, new Named("land", LandScreen::new));
        int before = run.host.live();
        run.session.move(1, 0);
        run.session.render();
        assertEquals(before, run.host.live(), "panning must reuse the same entities");
    }

    @Test
    void landMapIsDraggedWithTheSecondaryButton() {
        Run run = new Run(Fixture.Kind.LEADER, new Named("land", LandScreen::new));
        LandScreen land = (LandScreen) run.session.top();
        run.settle();
        Hit map = run.frame().hitById("map");
        assertNotNull(map);
        float x = map.bounds().cx();
        float y = map.bounds().cy();
        run.session.pointer(x, y);
        run.session.click(Node.Click.SECONDARY);
        // Drag the map four chunks to the right: the view moves four chunks west.
        float chunk = LandScreen.ZOOMS[land.zoom()] * LandScreen.SQUARES;
        for (int i = 1; i <= 4; i++) {
            run.session.pointer(x + chunk * i, y);
            run.session.tick();
            run.session.click(Node.Click.SECONDARY);
        }
        run.session.render();
        assertEquals(3 - 4, land.centreChunkX());
        assertEquals(-2, land.centreChunkZ());
        assertTrue(run.actions.ran.isEmpty(), "dragging must not claim: " + run.actions.ran);
        assertClean(run.frame(), "land after a drag");
    }

    @Test
    void landJumpsBetweenTheCountrysPatches() {
        Run run = new Run(Fixture.Kind.LEADER, new Named("land", LandScreen::new));
        LandScreen land = (LandScreen) run.session.top();
        run.settle();
        click(run, "mine");
        assertEquals(3, land.centreChunkX());
        click(run, "mine");
        assertEquals(200, land.centreChunkX());
        assertEquals(150, land.centreChunkZ());
        // The far outpost may be looked around although it is beyond the pan range of the player.
        run.session.move(1, 0);
        assertEquals(201, land.centreChunkX());
        run.session.jump();
        assertEquals(3, land.centreChunkX());
        click(run, "center");
        assertEquals(3, land.centreChunkX());
        assertEquals(-2, land.centreChunkZ());
    }

    @Test
    void landZoomsWithTheWheelAndButtons() {
        Run run = new Run(Fixture.Kind.LEADER, new Named("land", LandScreen::new));
        LandScreen land = (LandScreen) run.session.top();
        run.settle();
        int start = land.zoom();
        click(run, "zoom-in");
        assertEquals(start + 1, land.zoom());
        Hit map = run.frame().hitById("map");
        run.session.pointer(map.bounds().cx(), map.bounds().cy());
        for (int i = 0; i < 10; i++) {
            run.session.scroll(1);
        }
        assertEquals(0, land.zoom());
        for (int zoom = 0; zoom < LandScreen.ZOOMS.length; zoom++) {
            run.session.render();
            assertClean(run.frame(), "land at zoom " + zoom);
            assertTrue(run.frame().ops().size() <= CONFIG.entityBudget());
            run.session.scroll(-1);
        }
    }

    @Test
    void landClicksClaimAndRelease() {
        Run run = new Run(Fixture.Kind.LEADER, new Named("land", LandScreen::new));
        run.settle();
        // The player's chunk is own land: releasing asks first.
        clickChunk(run, 3, -2);
        assertTrue(run.session.hasModal(), "releasing own land must ask first");
        Hit yes = run.frame().hitById("modal-yes");
        run.session.pointer(yes.bounds().cx(), yes.bounds().cy());
        run.session.click(Node.Click.PRIMARY);
        assertEquals(List.of("unclaim 3 -2"), run.actions.ran);
        run.settle();
        // Three chunks east of the player is claimable in the fixture.
        clickChunk(run, 6, -2);
        assertEquals("claim 6 -2", run.actions.ran.getLast());
    }

    private static void clickChunk(Run run, int x, int z) {
        LandScreen land = (LandScreen) run.session.top();
        float[] at = land.positionOf(run.session, x, z);
        assertNotNull(at, "chunk " + x + ", " + z + " is not on the map");
        run.session.pointer(at[0], at[1]);
        run.session.render();
        run.session.click(Node.Click.PRIMARY);
        run.settle();
    }

    private static void click(Run run, String id) {
        Hit hit = run.frame().hitById(id);
        assertNotNull(hit, id);
        run.session.pointer(hit.bounds().cx(), hit.bounds().cy());
        run.session.click(Node.Click.PRIMARY);
        run.settle();
    }

    @Test
    void wandererCannotChangeLand() {
        Run run = new Run(Fixture.Kind.WANDERER, new Named("land", LandScreen::new));
        run.settle();
        clickChunk(run, 3, -2);
        clickChunk(run, 6, -2);
        assertTrue(run.actions.ran.isEmpty(), run.actions.ran.toString());
    }

    /** The whole tree fits: one root, every branch and the era perks are there, and each can be read. */
    @Test
    void pathTreeShowsEverythingAtOnce() {
        Run run = new Run(Fixture.Kind.LEADER, new Named("path-tree", c -> new PathTreeScreen(c, "merchant")));
        run.settle();
        for (String id : List.of("root", "n0-0", "n0-4", "n1-3", "n2-0", "n2-1", "perk0", "perk1", "perk2")) {
            assertNotNull(run.frame().hitById(id), id);
        }
        click(run, "pick");
        assertTrue(run.session.hasModal(), "picking asks first");
        run = new Run(Fixture.Kind.LEADER, new Named("path-tree", c -> new PathTreeScreen(c, "merchant")));
        run.settle();
        click(run, "perk2");
        assertTrue(run.frame().hitById("pick") == null, "an era perk isn't picked");
        assertClean(run.frame(), "era perk shown");
    }

    /** Every node and era perk of every shipped path can be read in full, in both languages. */
    @Test
    void everyPathTextFits() throws IOException {
        List<String> problems = new ArrayList<>();
        for (String language : List.of("en", "uk")) {
            for (String path : PathFixture.PATHS.getConfigurationSection("paths").getKeys(false)) {
                for (boolean own : new boolean[] {false, true}) {
                    Run run = new Run(Fixture.Kind.LEADER, new Named("hall", HallScreen::new), "uk".equals(language) ? UKRAINIAN_ADAPTER : LANG_ADAPTER);
                    run.data.shownTree = PathFixture.tree(path, language, PathFixture.card(path, language, own), own ? Set.of() : null,
                            4, 10, false, null, null);
                    run.session.push(new PathTreeScreen(run.context, path));
                    run.settle();
                    String name = language + "-tree-" + path + (own ? "-own" : "");
                    writePreview(name, run.frame());
                    List<String> ids = new ArrayList<>(List.of("root", "perk0", "perk1", "perk2"));
                    for (int b = 0; b < 3; b++) {
                        for (int n = 0; n < run.data.shownTree.branches().get(b).nodes().size(); n++) {
                            ids.add("n" + b + "-" + n);
                        }
                    }
                    for (String id : ids) {
                        click(run, id);
                        run.settle();
                        assertClean(run.frame(), name + " " + id);
                        cut(run.frame()).forEach((key, words) -> {
                            // The perk row and the hover line shorten long texts; a click shows them in full.
                            if (!key.matches(".*perk\\d.*lines.*") && !key.contains("footer/status")) {
                                problems.add(name + " " + id + " " + key + ": " + words);
                            }
                        });
                    }
                }
            }
        }
        assertEquals(List.of(), problems.stream().distinct().toList());
    }

    /** Anyone can look through a path before choosing it, a player without a country too; nothing runs. */
    @Test
    void wandererExploresAPath() {
        Run run = new Run(Fixture.Kind.WANDERER, new Named("paths", PathsScreen::new));
        run.settle();
        click(run, "p-warlord");
        assertTrue(run.session.top() instanceof PathTreeScreen);
        click(run, "n2-1");
        assertTrue(run.frame().hitById("pick") == null, "nothing to pick on a path you don't walk");
        assertTrue(!run.frame().hitById("choose").clickable(), "choosing needs a country");
        assertClean(run.frame(), "explored node");
        assertTrue(run.actions.ran.isEmpty(), run.actions.ran.toString());
    }

    /** Ranks carry their colour as tags in config.yml; no screen may print the tags. */
    @Test
    void ranksAreColouredNotPrinted() {
        for (Named screen : screens()) {
            for (var op : new Run(Fixture.Kind.LEADER, screen).frame().ops()) {
                if (op instanceof com.ucucraft.ui.core.DrawOp.TextOp text) {
                    assertTrue(!com.ucucraft.ui.core.FontMetrics.plain(text.text()).contains("<gold>"), screen + " " + op.key());
                }
            }
        }
    }

    /** An ally can't be declared war on: the button is there but off. */
    @Test
    void warOnAnAllyIsOff() {
        Run run = new Run(Fixture.Kind.LEADER, new Named("country-ally", c -> new CountryScreen(c, Fixture.uuid(101))));
        run.settle();
        Hit war = run.frame().hitById("war");
        assertNotNull(war);
        assertTrue(!war.clickable(), "war on an ally must be disabled");
    }

    @Test
    void eraScreenStepsThroughTheLadder() {
        Run run = new Run(Fixture.Kind.LEADER, new Named("progress", ProgressScreen::new));
        run.settle();
        click(run, "next");
        assertTrue(run.session.top() instanceof EraScreen, "the next-era card opens the era");
        assertEquals(3, ((EraScreen) run.session.top()).index());
        run.session.back();
        run.settle();
        click(run, "era0");
        assertEquals(0, ((EraScreen) run.session.top()).index());
        Run era = new Run(Fixture.Kind.LEADER, new Named("era", c -> new EraScreen(c, 3)));
        era.settle();
        EraScreen screen = (EraScreen) era.session.top();
        click(era, "next");
        assertEquals(4, screen.index());
        era.session.move(-1, 0);
        era.session.move(-1, 0);
        assertEquals(2, screen.index());
        for (int i = 0; i < 20; i++) {
            era.session.move(-1, 0);
        }
        assertEquals(0, screen.index());
        era.session.render();
        assertClean(era.frame(), "first era");
    }

    /** Items are drawn, not named: no requirement row spells out what its icons show. */
    @Test
    void itemRequirementsAreIcons() {
        for (String name : List.of("progress", "era-next")) {
            Named screen = screens().stream().filter(s -> s.name().equals(name)).findFirst().orElseThrow();
            Frame frame = new Run(Fixture.Kind.LEADER, screen).frame();
            for (String item : List.of("cobblestone", "cobbled_deepslate", "sandstone", "gravel", "furnace", "white_bed", "crafting_table")) {
                assertTrue(frame.ops().stream().anyMatch(op -> op instanceof com.ucucraft.ui.core.DrawOp.ItemOp icon
                        && icon.icon().key().equals("minecraft:" + item)), name + " shows no " + item);
            }
            assertTrue(!name.equals("progress") || texts(frame).contains("40/192"), texts(frame).toString());
            assertTrue(texts(frame).stream().noneMatch(t -> t.contains("cobblestone")), texts(frame).toString());
        }
    }

    private static List<String> texts(Frame frame) {
        return frame.ops().stream().filter(op -> op instanceof com.ucucraft.ui.core.DrawOp.TextOp)
                .map(op -> com.ucucraft.ui.core.FontMetrics.plain(((com.ucucraft.ui.core.DrawOp.TextOp) op).text())).toList();
    }

    @Test
    void requirementsScrollToTheLast() {
        for (String name : List.of("progress", "era-next")) {
            Named screen = screens().stream().filter(s -> s.name().equals(name)).findFirst().orElseThrow();
            Run run = new Run(Fixture.Kind.STRESS, screen);
            run.settle();
            assertNotNull(run.frame().hitById("r0"), name);
            for (int i = 0; i < 20; i++) {
                run.session.top().onScroll(run.session, 1);
                run.session.invalidate();
                run.session.render();
                assertClean(run.frame(), name + " scrolled by " + (i + 1));
            }
            assertNotNull(run.frame().hitById("r13"), name + " reaches the last requirement");
        }
    }

    @Test
    void buildingRequirementOpensItsPage() {
        Run run = new Run(Fixture.Kind.LEADER, new Named("progress", ProgressScreen::new));
        run.settle();
        click(run, "r4");
        assertTrue(run.session.top() instanceof BuildingScreen, "the building row opens the building");
        BuildingScreen screen = (BuildingScreen) run.session.top();
        click(run, "part1");
        assertEquals(1, screen.selected());
        assertNotNull(run.frame().hitById("b15"), "all sixteen beds are shown");
        run.session.move(0, 1);
        assertEquals(2, screen.selected());
        for (int i = 0; i < 9; i++) {
            run.session.move(0, 1);
        }
        assertEquals(3, screen.selected());
        click(run, "check");
        assertEquals("building", run.actions.ran.getLast());
        Run later = new Run(Fixture.Kind.LEADER, new Named("later", c -> new BuildingScreen(c, 5, "hut")));
        assertTrue(later.frame().hitById("check") == null, "only the next era's building can be checked");
    }

    @Test
    void largeBuildingScrollsPartsAndBlocks() {
        Run run = new Run(Fixture.Kind.STRESS, new Named("building", c -> new BuildingScreen(c, 3, "citadel")));
        run.settle();
        for (int i = 0; i < 8; i++) {
            run.session.move(0, 1);
            run.session.render();
            assertNotNull(run.frame().hitById("part" + (i + 1)), "line " + (i + 1) + " is in view once chosen");
            assertClean(run.frame(), "large building, line " + (i + 1));
        }
        for (int i = 0; i < 8; i++) {
            run.session.move(0, -1);
        }
        run.session.move(0, 1);
        run.session.render();
        for (int i = 0; i < 20; i++) {
            run.session.top().onScroll(run.session, 1);
        }
        run.session.invalidate();
        run.session.render();
        assertNotNull(run.frame().hitById("b59"), "the last of sixty blocks");
        assertClean(run.frame(), "large building, scrolled blocks");
    }

    @Test
    void treasuryTakesAndStores() {
        Run run = new Run(Fixture.Kind.LEADER, new Named("treasury", TreasuryScreen::new));
        run.settle();
        Hit first = run.frame().hitById("v0");
        run.session.pointer(first.bounds().cx(), first.bounds().cy());
        run.session.click(Node.Click.PRIMARY);
        run.settle();
        run.session.click(Node.Click.SECONDARY);
        run.settle();
        Hit mine = run.frame().hitById("p0");
        run.session.pointer(mine.bounds().cx(), mine.bounds().cy());
        run.session.click(Node.Click.PRIMARY);
        assertEquals(List.of("take 0 minecraft:iron_ingot", "take 0 minecraft:iron_ingot half", "store 0"),
                run.actions.moved);
        TreasuryScreen screen = (TreasuryScreen) run.session.top();
        run.settle();
        click(run, "next");
        assertEquals(2, screen.page());
    }

    @Test
    void citizenWithoutWithdrawCanOnlyStore() {
        Run run = new Run(Fixture.Kind.CITIZEN, new Named("treasury", TreasuryScreen::new));
        run.settle();
        Hit first = run.frame().hitById("v0");
        run.session.pointer(first.bounds().cx(), first.bounds().cy());
        run.session.click(Node.Click.PRIMARY);
        assertTrue(run.actions.moved.isEmpty(), run.actions.moved.toString());
    }

    @Test
    void flagEditorSavesTheDesign() {
        Run run = new Run(Fixture.Kind.LEADER, new Named("flag", c -> new FlagScreen(c, Fixture.uuid(100))));
        run.settle();
        click(run, "add");
        click(run, "d-blue");
        click(run, "p-creeper");
        click(run, "save");
        assertEquals("flag design white stripe_top:red border:black creeper:blue", run.actions.ran.getLast());
    }

    @Test
    void othersOnlyLookAtAFlag() {
        Run run = new Run(Fixture.Kind.CITIZEN, new Named("flag", c -> new FlagScreen(c, Fixture.uuid(100))));
        run.settle();
        assertTrue(run.frame().hitById("save") == null, "a citizen sees no save button");
    }

    @Test
    void entityCountStaysLow() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Named screen : screens()) {
            Run run = new Run(Fixture.Kind.STRESS, screen);
            counts.put(screen.name(), run.frame().ops().size());
        }
        int max = counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        assertTrue(max <= CONFIG.entityBudget(), counts.toString());
        System.out.println("[ui] entities per screen (stress): " + counts);
    }

    @Test
    void wholeScreenPreview() throws IOException {
        Run run = new Run(Fixture.Kind.LEADER, new Named("hall", HallScreen::new));
        for (HudModel.Screen screen : List.of(new HudModel.Screen(1920, 1080, 4, 1, 2, 8, true, 10),
                new HudModel.Screen(1280, 720, 3, 2, 2, 8, false, 10))) {
            PREVIEWS.mkdirs();
            ImageIO.write(Rasterizer.onScreen(run.frame(), CONFIG, screen, 70), "png",
                    new File(PREVIEWS, "screen-" + screen.width() + "x" + screen.height() + ".png"));
        }
    }

    @AfterAll
    static void languageFileIsComplete() {
        assertTrue(MISSING.isEmpty(), "keys missing from lang/en.yml: " + MISSING);
        assertTrue(TAGGED_RAW.isEmpty(), "keys shown as plain text must not use MiniMessage tags: " + TAGGED_RAW);
    }

    // ---- images ----

    private static void writePreview(String name, Frame frame) throws IOException {
        PREVIEWS.mkdirs();
        ImageIO.write(Rasterizer.panel(frame, 3, Rasterizer.Mode.TEXT, false), "png", new File(PREVIEWS, name + ".png"));
        ImageIO.write(Rasterizer.panel(frame, 2, Rasterizer.Mode.TEXT, true), "png", new File(PREVIEWS, name + "-targets.png"));
    }

    private static void compareGolden(String name, Frame frame) throws IOException {
        var image = Rasterizer.panel(frame, 1, Rasterizer.Mode.INK, false);
        File file = new File(GOLDEN, name + ".png");
        if (UPDATE || !file.exists()) {
            GOLDEN.mkdirs();
            ImageIO.write(image, "png", file);
            return;
        }
        double diff = Rasterizer.difference(ImageIO.read(file), image, 2);
        if (diff > 0) {
            File actual = new File(PREVIEWS, name + "-actual-ink.png");
            PREVIEWS.mkdirs();
            ImageIO.write(image, "png", actual);
            fail(String.format("%s changed from its golden snapshot (%.2f%% of pixels); see %s. "
                    + "If intended, run: sh gradlew test -Pui.updateGolden", name, diff * 100, actual));
        }
    }
}
