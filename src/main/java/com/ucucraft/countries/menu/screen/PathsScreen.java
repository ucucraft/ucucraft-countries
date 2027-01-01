package com.ucucraft.countries.menu.screen;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData;
import com.ucucraft.countries.menu.view.MenuData.Ability;
import com.ucucraft.countries.menu.view.MenuData.PathCard;
import com.ucucraft.ui.core.Box;
import com.ucucraft.ui.core.FontMetrics;
import com.ucucraft.ui.core.Label;
import com.ucucraft.ui.core.Node;
import com.ucucraft.ui.core.Paragraph;
import com.ucucraft.ui.session.Kit;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;

/** The country's path, every path to choose from, and abilities ready to use. */
public final class PathsScreen extends Screen {

    private final MenuContext c;

    public PathsScreen(MenuContext context) {
        this.c = context;
    }

    @Override
    public Component title() {
        return c.t("ui-paths-title");
    }

    @Override
    public Node<?> render(UiSession ui, float width, float height) {
        Kit kit = c.kit;
        MenuData.Paths paths = c.data.paths(c.viewer);
        if (paths == null) {
            return Box.column(kit.muted(c.t("ui-paths-none"))).center().id("none");
        }
        Box summary = kit.card().id("summary").height(40);
        if (paths.own() == null) {
            summary.add(Label.of(c.t("ui-paths-unchosen")).color(kit.c("title")),
                    kit.muted(c.t("ui-paths-unchosen-sub")));
        } else {
            summary.add(Label.of(paths.own().name()).color(kit.c("title")).id("own"),
                    paths.freeChange() ? Label.of(c.t("ui-paths-free")).color(kit.c("accent")).id("next")
                            : paths.nextTier() != null
                            ? kit.muted(c.t("ui-paths-next", "tier", FontMetrics.plain(paths.nextTier()),
                            "era", FontMetrics.plain(paths.nextTierEra()))).id("next")
                            : kit.muted(c.t("ui-paths-complete")).id("next"));
        }
        float cardW = (width - 2 * 5) / 3;
        Box grid = Box.grid(3, cardW, 40).gap(5).id("paths");
        for (PathCard path : paths.all().subList(0, Math.min(6, paths.all().size()))) {
            String first = path.description().isEmpty() ? "" : FontMetrics.plain(path.description().getFirst());
            grid.add(Box.column(Label.of(path.name()).color(kit.c(path.mine() ? "success" : "text")).id("name"),
                            Paragraph.of(first).color(kit.c("text-muted")).maxLines(2).id("pitch"))
                    .id("p-" + path.id()).padding(4).gap(2).background(kit.c("surface")).hover(kit.c("surface-hover"))
                    .hoverAccent(kit.c("accent")).tooltip(c.t(path.mine() ? "ui-paths-yours" : "ui-paths-open"))
                    .onClick(() -> ui.push(new PathTreeScreen(c, path.id()))));
        }
        Box abilities = Box.row().gap(4).id("abilities").height(16);
        for (Ability ability : paths.abilities().subList(0, Math.min(4, paths.abilities().size()))) {
            boolean ready = ability.cooldownSeconds() <= 0;
            abilities.add(kit.primary("a-" + ability.id(), Component.text(FontMetrics.plain(ability.name())),
                    ready ? c.t("ui-paths-ability-ready") : c.t("ui-paths-ability-cooling", "time", time(ability.cooldownSeconds())),
                    ready ? () -> c.act(ui, "path", "use", ability.id()) : null).grow(1));
        }
        Box root = Box.column(summary, grid).gap(6).id("paths-screen");
        if (!paths.abilities().isEmpty()) {
            root.add(abilities);
        }
        return root;
    }

    static String time(long seconds) {
        long minutes = seconds / 60;
        return minutes > 0 ? minutes + "m " + seconds % 60 + "s" : seconds + "s";
    }

    @Override
    public int refreshTicks() {
        return 20;
    }
}
