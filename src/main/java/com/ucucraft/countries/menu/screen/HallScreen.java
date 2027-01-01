package com.ucucraft.countries.menu.screen;

import java.util.ArrayList;
import java.util.List;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData;
import com.ucucraft.countries.menu.view.MenuData.CountryCard;
import com.ucucraft.ui.core.Box;
import com.ucucraft.ui.core.Icon;
import com.ucucraft.ui.core.IconRef;
import com.ucucraft.ui.core.Label;
import com.ucucraft.ui.core.Node;
import com.ucucraft.ui.core.Paragraph;
import com.ucucraft.ui.session.Kit;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;

/** The Charter Hall: who you are on the left, where to go on the right. */
public final class HallScreen extends Screen {

    private static final float SIDE = 150;

    private final MenuContext c;

    public HallScreen(MenuContext context) {
        this.c = context;
    }

    @Override
    public Component title() {
        return c.t("ui-hall-title");
    }

    @Override
    public Node<?> render(UiSession ui, float width, float height) {
        MenuData.Me me = c.me();
        List<Tile> list = tiles(ui, me);
        int rows = Math.max(3, (list.size() + 1) / 2);
        Box tiles = Box.grid(2, (width - SIDE - 6 - 6) / 2, (height - (rows - 1) * 6) / rows).gap(6).id("tiles");
        for (Tile tile : list) {
            // Past three rows the tiles get short: the icon goes beside the text instead of above it.
            tiles.add(draw(tile, rows > 3));
        }
        return Box.row(side(me).width(SIDE), tiles).gap(6).id("hall");
    }

    private Box side(MenuData.Me me) {
        Kit kit = c.kit;
        CountryCard own = me.country();
        if (own == null) {
            return kit.card().id("side").add(
                    Box.row(Icon.of(IconRef.of("minecraft:white_banner"), 30),
                            Box.column(Label.of(c.t("ui-hall-wanderer")).color(kit.c("title")).scale(1.25f).minScale(0.8f),
                                    kit.muted(me.name())).gap(3).grow(1).shrink(true)).gap(6).cross(Box.Align.CENTER),
                    kit.divider(),
                    Paragraph.of(c.raw("ui-hall-wanderer-text")).color(kit.c("text-muted")).id("intro"));
        }
        Box card = kit.card().id("side").gap(4).add(
                Box.row(Icon.of(own.flag(), 30),
                        Box.column(Label.of(own.name()).color(kit.c("title")).scale(1.25f).minScale(0.6f).id("name"),
                                kit.muted(c.t("ui-hall-rank", "rank", me.rank())).id("rank")).gap(3).grow(1).shrink(true))
                        .gap(6).cross(Box.Align.CENTER),
                kit.divider(),
                Parts.stat(kit, c.t("ui-hall-citizens"), c.t("ui-hall-citizens-value",
                        "members", String.valueOf(own.members()), "online", String.valueOf(own.online()))),
                Parts.stat(kit, c.t("ui-hall-land"), Component.text(own.chunks() + " / " + Parts.limit(c, own.limit()))),
                kit.bar(Parts.landShare(own.chunks(), own.limit()), 3, "bar-fill").id("land-bar"));
        if (me.erasEnabled()) {
            MenuData.EraView era = c.data.era(c.viewer);
            card.add(Parts.stat(kit, c.t("ui-hall-era"), own.era()));
            if (era != null && era.next() != null) {
                card.add(Parts.stat(kit, c.t("ui-hall-next-era"), Component.text(Math.round(era.readiness() * 100) + "%")),
                        kit.bar(era.readiness(), 3).id("era-bar"));
            }
        }
        if (me.pathsEnabled()) {
            card.add(Parts.stat(kit, c.t("ui-hall-path"), own.path() != null ? own.path() : c.t("ui-none")));
        }
        return card;
    }

    private List<Tile> tiles(UiSession ui, MenuData.Me me) {
        List<Tile> tiles = new ArrayList<>();
        if (me.country() == null) {
            tiles.add(tile("found", "minecraft:smithing_table", "ui-tile-found", "ui-tile-found-sub",
                    () -> ui.prompt(c.t("ui-found-title"), c.t("ui-found-label"), "", c.data.nameMaxLength(),
                            name -> {
                                if (!name.isBlank()) {
                                    c.act(ui, "create", name);
                                }
                            })));
            tiles.add(tile("invitations", "minecraft:writable_book", "ui-tile-invitations",
                    me.invitations() > 0 ? "ui-tile-invitations-count" : "ui-tile-invitations-none",
                    () -> ui.push(new InvitationsScreen(c)), "count", String.valueOf(me.invitations())));
            tiles.add(tile("countries", "minecraft:bookshelf", "ui-tile-countries", "ui-tile-countries-sub",
                    () -> ui.push(new CountriesScreen(c))));
            tiles.add(tile("land", "minecraft:filled_map", "ui-tile-land", "ui-tile-land-sub-view",
                    () -> ui.push(new LandScreen(c))));
            if (me.pathsEnabled()) {
                tiles.add(tile("paths", "minecraft:enchanting_table", "ui-tile-paths", "ui-tile-paths-sub",
                        () -> ui.push(new PathsScreen(c))));
            }
            return tiles;
        }
        tiles.add(tile("country", "minecraft:lodestone", "ui-tile-country", "ui-tile-country-sub",
                () -> ui.push(new CountryScreen(c, me.country().id()))));
        tiles.add(tile("land", "minecraft:filled_map", "ui-tile-land", "ui-tile-land-sub",
                () -> ui.push(new LandScreen(c))));
        tiles.add(tile("treasury", "minecraft:barrel", "ui-tile-treasury", "ui-tile-treasury-sub",
                () -> ui.push(new TreasuryScreen(c))));
        tiles.add(tile("diplomacy", "minecraft:lectern", "ui-tile-diplomacy",
                me.offers() > 0 ? "ui-tile-diplomacy-offers" : "ui-tile-diplomacy-sub",
                () -> ui.push(new DiplomacyScreen(c)), "count", String.valueOf(me.offers())));
        if (me.erasEnabled() || me.pathsEnabled()) {
            tiles.add(tile("progress", "minecraft:enchanting_table", "ui-tile-progress", "ui-tile-progress-sub",
                    () -> ui.push(me.erasEnabled() ? new ProgressScreen(c) : new PathsScreen(c))));
        }
        MenuData.Raid raid = c.data.raid(c.viewer);
        tiles.add(tile("raids", "minecraft:tnt", "ui-tile-raids",
                raid != null ? "ui-tile-raids-" + raid.state() : "ui-tile-raids-sub",
                () -> ui.push(new RaidScreen(c))));
        tiles.add(tile("countries", "minecraft:bookshelf", "ui-tile-countries", "ui-tile-countries-sub",
                () -> ui.push(new CountriesScreen(c))));
        for (MenuData.ExtraTile extra : c.data.extraTiles(c.viewer)) {
            tiles.add(new Tile(extra.id(), extra.icon(), extra.title(), extra.sub(), extra.tip(),
                    () -> ui.push(extra.open().get())));
        }
        return tiles;
    }

    /** A hall tile before it is drawn. */
    private record Tile(String id, IconRef icon, Component title, Component sub, Component tip, Runnable action) {
    }

    private Tile tile(String id, String icon, String title, String sub, Runnable action, String... placeholders) {
        return new Tile(id, IconRef.of(icon), c.t(title), c.t(sub, placeholders), c.t(title + "-tip"), action);
    }

    private Box draw(Tile tile, boolean compact) {
        Kit kit = c.kit;
        Label title = Label.of(tile.title()).color(kit.c("text")).id("title");
        Label sub = Label.of(tile.sub()).color(kit.c("text-muted")).id("sub");
        Box box = compact
                ? Box.row(Icon.of(tile.icon(), 20).id("icon"),
                        Box.column(title.minScale(0.75f), sub.minScale(0.65f)).gap(3).grow(1).shrink(true).id("text"))
                        .padding(4, 8).gap(8).cross(Box.Align.CENTER)
                // Icon above the text, so titles get the tile's whole width.
                : Box.column(Box.row(Icon.of(tile.icon(), 20)).main(Box.Align.CENTER).id("icon"), title.center(), sub.center())
                        .padding(4, 4).gap(4).main(Box.Align.CENTER).cross(Box.Align.STRETCH);
        return box.id("tile-" + tile.id()).background(kit.c("surface")).hover(kit.c("surface-hover"))
                .hoverAccent(kit.c("accent")).tooltip(tile.tip()).onClick(tile.action());
    }

    @Override
    public Component hints() {
        return c.t("ui-hints");
    }
}
