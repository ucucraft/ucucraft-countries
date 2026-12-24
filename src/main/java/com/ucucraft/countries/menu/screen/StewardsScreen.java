package com.ucucraft.countries.menu.screen;

import java.util.List;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData.Steward;
import com.ucucraft.ui.core.Box;
import com.ucucraft.ui.core.Icon;
import com.ucucraft.ui.core.Label;
import com.ucucraft.ui.core.Node;
import com.ucucraft.ui.session.Kit;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;

/** Who may take from the vault: the ruler grants or revokes it per citizen; some ranks have it anyway. */
public final class StewardsScreen extends Screen {

    static final int COLUMNS = 2;
    static final int ROWS = 7;
    static final float ROW_HEIGHT = 20;

    private final MenuContext c;
    private final Kit.Scroll scroll = new Kit.Scroll();

    public StewardsScreen(MenuContext context) {
        this.c = context;
    }

    @Override
    public Component title() {
        return c.t("ui-stewards-title");
    }

    @Override
    public Node<?> render(UiSession ui, float width, float height) {
        Kit kit = c.kit;
        List<Steward> all = c.data.stewards(c.viewer);
        if (all.isEmpty()) {
            return Box.column(kit.muted(c.t("ui-stewards-nobody"))).center().id("nobody");
        }
        int perPage = COLUMNS * ROWS;
        int rowsTotal = (all.size() + COLUMNS - 1) / COLUMNS;
        int first = scroll.clampTo(rowsTotal, ROWS) * COLUMNS;
        float cellW = (width - 3 - 4 - (COLUMNS - 1) * 4) / COLUMNS;
        Box grid = Box.grid(COLUMNS, cellW, ROW_HEIGHT).gap(4).id("list");
        boolean leader = c.me().leader();
        for (int i = first; i < Math.min(all.size(), first + perPage); i++) {
            Steward s = all.get(i);
            boolean may = s.allowed() || s.byRank();
            Box row = Box.row(Icon.of(s.head(), 14),
                            Box.column(Label.of(Component.text(s.name())).color(kit.c("text")).id("name"),
                                    kit.dim(c.t("ui-hall-rank", "rank", s.rank())).id("rank")).gap(1).grow(1).shrink(true),
                            kit.chip(c.t(may ? "ui-stewards-yes" : "ui-stewards-no"), kit.c(may ? "success" : "text-dim"))
                                    .id("state"))
                    .id("s" + i).padding(0, 4).gap(4).cross(Box.Align.CENTER).background(kit.c("surface"));
            if (s.byRank()) {
                row.tooltip(c.t("ui-stewards-by-rank"));
            } else if (leader) {
                row.hover(kit.c("surface-hover")).hoverAccent(kit.c("accent"))
                        .tooltip(c.t(s.allowed() ? "ui-stewards-revoke" : "ui-stewards-grant", "name", s.name()))
                        .onClick(() -> c.act(ui, "vault", s.allowed() ? "untrust" : "trust", s.name()));
            }
            grid.add(row);
        }
        return Box.row(grid.grow(1), kit.scrollbar(first / COLUMNS, ROWS, rowsTotal).id("bar"))
                .gap(4).id("stewards").onScroll(d -> scroll.by(d, rowsTotal, ROWS));
    }
}
