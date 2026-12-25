package com.ucucraft.countries.menu;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.ucucraft.countries.menu.screen.CountriesScreen;
import com.ucucraft.countries.menu.screen.CountryScreen;
import com.ucucraft.countries.menu.screen.DiplomacyScreen;
import com.ucucraft.countries.menu.screen.EraScreen;
import com.ucucraft.countries.menu.screen.FlagScreen;
import com.ucucraft.countries.menu.screen.HallScreen;
import com.ucucraft.countries.menu.screen.InvitationsScreen;
import com.ucucraft.countries.menu.screen.InviteScreen;
import com.ucucraft.countries.menu.screen.LandScreen;
import com.ucucraft.countries.menu.screen.PathsScreen;
import com.ucucraft.countries.menu.screen.ProgressScreen;
import com.ucucraft.countries.menu.screen.StewardsScreen;
import com.ucucraft.countries.menu.screen.TreasuryScreen;
import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData;
import com.ucucraft.ui.core.DrawOp;
import com.ucucraft.ui.core.Patch;
import com.ucucraft.ui.lint.VisualLint;
import com.ucucraft.ui.paper.PaperUi;
import com.ucucraft.ui.session.Host;
import com.ucucraft.ui.session.Interrupt;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/**
 * /country admin uitest: checks the menus on the live server. First every screen is drawn off
 * screen from the server's real data and checked for visual bugs, then leftover entities are
 * counted. With "live", the sender's own menu is opened and put through an inventory, an effect
 * and closing, checking after each step that the menu reacted and nothing was left behind.
 */
final class MenuSelfTest {

    private final Menus menus;
    private final CommandSender sender;
    private int failures;

    MenuSelfTest(Menus menus, CommandSender sender) {
        this.menus = menus;
        this.sender = sender;
    }

    void run(boolean live) {
        say(Component.text("Menu self test", NamedTextColor.GOLD));
        UUID viewer = sender instanceof Player player ? player.getUniqueId()
                : Bukkit.getOnlinePlayers().stream().findFirst().map(Player::getUniqueId).orElse(null);
        if (viewer == null) {
            say(Component.text("No player online to draw the screens for; skipping drawing.", NamedTextColor.GRAY));
        } else {
            drawAll(viewer);
        }
        audit();
        detail(menus.paper().overlayStatus(sender instanceof Player p ? p : null));
        if (live && sender instanceof Player player) {
            liveScenario(player);
        } else {
            summary();
        }
    }

    // ---- drawing every screen ----

    /** Counts drawables without showing anything. */
    private static final class OffscreenHost implements Host {
        final Map<String, DrawOp> client = new LinkedHashMap<>();

        @Override
        public boolean lock() {
            return true;
        }

        @Override
        public void unlock() {
        }

        @Override
        public void apply(Patch patch) {
            patch.added().forEach(op -> client.put(op.key(), op));
            patch.changed().forEach(op -> client.put(op.key(), op));
            patch.removed().forEach(client::remove);
        }

        @Override
        public void clear() {
            client.clear();
        }

        @Override
        public int live() {
            return client.size();
        }

        @Override
        public void remask() {
        }

        @Override
        public void prompt(Prompt prompt, Consumer<String> submit, Runnable cancel) {
            cancel.run();
        }

        @Override
        public void sound(String name) {
        }

        @Override
        public void closed(Interrupt reason) {
        }
    }

    private void drawAll(UUID viewer) {
        MenuContext context = menus.context(viewer);
        MenuData.Me me = context.me();
        Map<String, Function<MenuContext, Screen>> screens = new LinkedHashMap<>();
        screens.put("hall", HallScreen::new);
        screens.put("countries", CountriesScreen::new);
        screens.put("land", LandScreen::new);
        screens.put("invitations", InvitationsScreen::new);
        if (me.country() != null) {
            UUID own = me.country().id();
            screens.put("country", c -> new CountryScreen(c, own));
            screens.put("invite", InviteScreen::new);
            screens.put("diplomacy", DiplomacyScreen::new);
            screens.put("treasury", TreasuryScreen::new);
            screens.put("stewards", StewardsScreen::new);
            screens.put("flag", c -> new FlagScreen(c, own));
            if (me.erasEnabled()) {
                screens.put("progress", ProgressScreen::new);
                // Every era page, its buildings, and the first and last of its crafts with the server's real recipes.
                // eraDetail clamps an index past the ladder to the last era, so count from the first.
                var first = context.data.eraDetail(viewer, 0);
                for (int i = 0; first != null && i < first.count(); i++) {
                    int era = i;
                    screens.put("era " + (i + 1), c -> new EraScreen(c, era));
                    for (MenuData.Building building : com.ucucraft.countries.menu.screen.BuildingScreen.of(context.data.eraDetail(viewer, i))) {
                        screens.put("era " + (i + 1) + " " + building.id(),
                                c -> new com.ucucraft.countries.menu.screen.BuildingScreen(c, era, building.id()));
                    }
                    int crafts = com.ucucraft.countries.menu.screen.RecipeScreen.crafts(context.data.eraDetail(viewer, i)).size();
                    if (crafts > 0) {
                        screens.put("era " + (i + 1) + " recipe 1 of " + crafts, c -> new com.ucucraft.countries.menu.screen.RecipeScreen(c, era, 0));
                        screens.put("era " + (i + 1) + " recipe " + crafts, c -> new com.ucucraft.countries.menu.screen.RecipeScreen(c, era, crafts - 1));
                    }
                }
            }
            screens.put("raids", com.ucucraft.countries.menu.screen.RaidScreen::new);
            for (MenuData.Member member : context.data.members(own)) {
                screens.put("citizen " + member.name(), c -> new com.ucucraft.countries.menu.screen.MemberScreen(c, own, member.id()));
                break;
            }
            if (context.data.shrine(viewer) != null) {
                screens.put("shrine", com.ucucraft.countries.menu.screen.ShrineScreen::new);
            }
            if (me.pathsEnabled()) {
                screens.put("paths", PathsScreen::new);
                MenuData.Paths paths = context.data.paths(viewer);
                for (MenuData.PathCard path : paths == null ? List.<MenuData.PathCard>of() : paths.all()) {
                    screens.put("path " + path.id(), c -> new com.ucucraft.countries.menu.screen.PathScreen(c, path.id()));
                }
                if (context.data.tree(viewer) != null) {
                    screens.put("branches", com.ucucraft.countries.menu.screen.PathTreeScreen::new);
                }
            }
        }
        for (MenuData.CountryCard card : context.data.countries(viewer)) {
            if (me.country() == null || !card.id().equals(me.country().id())) {
                screens.put("country " + card.name(), c -> new CountryScreen(c, card.id()));
                break;
            }
        }
        var config = menus.paper().config();
        for (var entry : screens.entrySet()) {
            OffscreenHost host = new OffscreenHost();
            UiSession session = new UiSession(config, host, UiSession.Texts.english());
            try {
                session.open(new HallScreen(context));
                session.anchored();
                if (!entry.getKey().equals("hall")) {
                    session.push(entry.getValue().apply(context));
                }
                session.render();
                var errors = VisualLint.errors(VisualLint.check(session.frame(),
                        VisualLint.Rules.defaults(config.entityBudget())));
                if (errors.isEmpty()) {
                    pass(entry.getKey() + ": " + host.live() + " entities");
                } else {
                    fail(entry.getKey() + ": " + errors.size() + " visual errors");
                    errors.stream().limit(3).forEach(e -> detail(e.toString()));
                }
            } catch (RuntimeException e) {
                fail(entry.getKey() + ": " + e);
            } finally {
                session.close(Interrupt.USER);
            }
        }
    }

    // ---- leftovers ----

    private void audit() {
        PaperUi paper = menus.paper();
        List<Entity> strays = paper.strays();
        if (strays.isEmpty()) {
            pass("no leftover menu entities (" + paper.entityCount() + " in use by " + paper.openCount() + " open menus)");
        } else {
            fail(strays.size() + " leftover menu entities; /country admin uitest purge removes them");
        }
    }

    // ---- a real menu ----

    private record Step(String name, int delay, Runnable action, BooleanSupplier check) {
    }

    private void liveScenario(Player player) {
        PaperUi paper = menus.paper();
        boolean[] hadNausea = {player.hasPotionEffect(PotionEffectType.NAUSEA)};
        List<Step> steps = new ArrayList<>();
        steps.add(new Step("menu opens and draws", 10, () -> menus.hub(player), () -> {
            UiSession s = paper.session(player);
            return s != null && s.state() == UiSession.State.OPEN && paper.liveOf(player) == s.frame().ops().size()
                    && player.getVehicle() != null && paper.isMenuEntity(player.getVehicle());
        }));
        steps.add(new Step("opening an inventory pauses it", 3,
                () -> player.openInventory(Bukkit.createInventory(null, 9, Component.text("Menu self test"))),
                () -> state(player) == UiSession.State.SUSPENDED && paper.liveOf(player) > 0));
        steps.add(new Step("closing the inventory resumes it", 3, player::closeInventory,
                () -> state(player) == UiSession.State.OPEN));
        steps.add(new Step("a new effect keeps it open", 3,
                () -> player.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 60, 0)),
                () -> state(player) == UiSession.State.OPEN));
        steps.add(new Step("navigating redraws only what changed", 3, () -> {
            UiSession s = paper.session(player);
            if (s != null) {
                s.push(new LandScreen(menus.context(player.getUniqueId())));
                s.render();
            }
        }, () -> {
            UiSession s = paper.session(player);
            return s != null && paper.liveOf(player) == s.frame().ops().size();
        }));
        steps.add(new Step("closing leaves nothing behind", 3, () -> {
            UiSession s = paper.session(player);
            if (s != null) {
                s.close(Interrupt.USER);
            }
            if (!hadNausea[0]) {
                player.removePotionEffect(PotionEffectType.NAUSEA);
            }
        }, () -> paper.session(player) == null && paper.liveOf(player) == -1 && paper.strays().isEmpty()
                && (player.getVehicle() == null || !paper.isMenuEntity(player.getVehicle()))));
        runSteps(steps, 0);
    }

    private void runSteps(List<Step> steps, int index) {
        if (index >= steps.size()) {
            summary();
            return;
        }
        Step step = steps.get(index);
        try {
            step.action().run();
        } catch (RuntimeException e) {
            fail(step.name() + ": " + e);
            summary();
            return;
        }
        Bukkit.getScheduler().runTaskLater(menus.services.plugin, () -> {
            boolean ok;
            try {
                ok = step.check().getAsBoolean();
            } catch (RuntimeException e) {
                ok = false;
            }
            if (ok) {
                pass(step.name());
                runSteps(steps, index + 1);
            } else {
                fail(step.name());
                if (sender instanceof Player player && menus.paper().session(player) != null) {
                    menus.paper().session(player).close(Interrupt.USER);
                }
                summary();
            }
        }, step.delay());
    }

    private UiSession.State state(Player player) {
        UiSession session = menus.paper().session(player);
        return session == null ? null : session.state();
    }

    // ---- output ----

    private void pass(String text) {
        say(Component.text("✔ ", NamedTextColor.GREEN).append(Component.text(text, NamedTextColor.GRAY)));
    }

    private void fail(String text) {
        failures++;
        say(Component.text("✘ ", NamedTextColor.RED).append(Component.text(text, NamedTextColor.WHITE)));
    }

    private void detail(String text) {
        say(Component.text("    " + text, NamedTextColor.GRAY));
    }

    private void summary() {
        say(failures == 0
                ? Component.text("All menu checks passed.", NamedTextColor.GREEN)
                : Component.text(failures + " menu checks failed.", NamedTextColor.RED));
    }

    private void say(Component line) {
        sender.sendMessage(line);
    }
}
