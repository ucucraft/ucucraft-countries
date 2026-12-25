package com.ucucraft.countries.menu.screen;

import java.util.List;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData.EraDetail;
import com.ucucraft.countries.menu.view.MenuData.EraState;
import com.ucucraft.countries.menu.view.MenuData.EraUnlock;
import com.ucucraft.ui.core.Box;
import com.ucucraft.ui.core.FontMetrics;
import com.ucucraft.ui.core.Icon;
import com.ucucraft.ui.core.Label;
import com.ucucraft.ui.core.Node;
import com.ucucraft.ui.core.Paragraph;
import com.ucucraft.ui.session.Kit;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;

/**
 * One era in full: what reaching it takes (met, in progress, or still ahead) and everything it
 * brings: the items it lets the country craft and use, the ships, and the rest (land, reserve
 * caps, path tiers). The arrows step through the whole ladder.
 */
public final class EraScreen extends Screen {

    static final float REQUIREMENTS_W = 190;
    static final int ITEM_COLUMNS = 8;
    static final float ITEM_CELL = 18;
    /** Two lines of ship names. */
    static final float SHIPS_H = 16;
    private static final float GAP = 3;
    private static final float PERKS_SCALE = 0.8f;

    private final MenuContext c;
    private int index;
    private final RequirementList rows;
    private final Kit.Scroll itemScroll = new Kit.Scroll();
    private final Kit.Scroll otherScroll = new Kit.Scroll();

    public EraScreen(MenuContext context, int index) {
        this.c = context;
        this.index = index;
        this.rows = new RequirementList(context);
    }

    public int index() {
        return index;
    }

    @Override
    public Component title() {
        EraDetail era = c.data.eraDetail(c.viewer, index);
        return era == null ? c.t("ui-era-title") : era.name();
    }

    private void go(int to) {
        index = to;
        rows.reset();
        itemScroll.by(-Integer.MAX_VALUE / 2, 0, 0);
        otherScroll.by(-Integer.MAX_VALUE / 2, 0, 0);
    }

    @Override
    public Node<?> render(UiSession ui, float width, float height) {
        Kit kit = c.kit;
        EraDetail era = c.data.eraDetail(c.viewer, index);
        if (era == null) {
            return Box.column(kit.muted(c.t("ui-progress-none"))).center().id("none");
        }
        float body = height - 26 - 5;
        return Box.column(header(era),
                        Box.row(requirements(ui, era, body).width(REQUIREMENTS_W),
                                unlocks(ui, era, width - REQUIREMENTS_W - 6, body).grow(1)).gap(6).grow(1))
                .gap(5).id("era");
    }

    private Box header(EraDetail era) {
        Kit kit = c.kit;
        String stateKey = switch (era.state()) {
            case PAST -> "ui-era-past";
            case CURRENT -> "ui-era-current";
            case NEXT -> "ui-era-next";
            case FUTURE -> "ui-era-future";
        };
        String stateToken = switch (era.state()) {
            case PAST -> "text-muted";
            case CURRENT -> "success";
            case NEXT -> "accent";
            case FUTURE -> "text-dim";
        };
        int last = era.count() - 1;
        return Box.row(
                        kit.button("previous", Component.text("<"), c.t("ui-era-previous-tip"),
                                era.index() > 0 ? () -> go(era.index() - 1) : null).width(18),
                        Icon.of(era.icon(), 20),
                        Box.column(Label.of(era.name()).color(kit.c("title")).scale(1.25f).minScale(0.7f).id("name"),
                                        kit.dim(c.raw("ui-era-position", "n", String.valueOf(era.index() + 1),
                                                "count", String.valueOf(era.count()))).id("position"))
                                .gap(2).grow(1).shrink(true),
                        kit.chip(c.t(stateKey), kit.c(stateToken)).id("state"),
                        kit.button("next", Component.text(">"), c.t("ui-era-next-tip"),
                                era.index() < last ? () -> go(era.index() + 1) : null).width(18))
                .gap(6).cross(Box.Align.CENTER).height(26).padding(0, 4).background(kit.c("surface")).id("header");
    }

    private Box requirements(UiSession ui, EraDetail era, float height) {
        Kit kit = c.kit;
        Box list = Box.column(Label.of(c.t("ui-progress-requirements")).color(kit.c("title")).height(11).id("title"))
                .id("requirements").padding(4).gap(RequirementList.GAP).background(kit.c("surface-sunken"));
        if (era.requirements().isEmpty()) {
            list.add(kit.muted(c.t(era.index() == 0 ? "ui-era-start" : "ui-progress-no-requirements")).id("empty"));
            return list;
        }
        rows.fill(list, era.requirements(), era.state(), REQUIREMENTS_W - 8, height - 8 - 11 - RequirementList.GAP,
                building -> ui.push(new BuildingScreen(c, era.index(), building.id())));
        return list;
    }

    private Box unlocks(UiSession ui, EraDetail era, float width, float height) {
        Kit kit = c.kit;
        Box column = Box.column(Label.of(c.t("ui-era-unlocks")).color(kit.c("title")).height(11).id("title"))
                .id("unlocks").padding(4).gap(GAP).background(kit.c("surface-sunken"));
        List<EraUnlock> items = era.items();
        if (items.isEmpty() && era.ships().isEmpty() && era.caps().isEmpty() && era.perks().isEmpty()) {
            column.add(kit.muted(c.t("ui-era-unlocks-none")).id("empty"));
            return column;
        }
        List<EraUnlock> crafts = RecipeScreen.crafts(era);
        List<EraUnlock> other = items.stream().filter(u -> u.recipe() == null).toList();
        int columns = Math.max(1, Math.min(ITEM_COLUMNS, (int) ((width - 8 + 2) / (ITEM_CELL + 2))));
        StringBuilder perks = new StringBuilder();
        for (Component perk : era.perks()) {
            perks.append(perks.isEmpty() ? "" : "\n").append("• ").append(FontMetrics.plain(perk));
        }
        int perkLines = perks.isEmpty() ? 0 : Math.min(3, FontMetrics.wrap(perks.toString(), (int) ((width - 8) / PERKS_SCALE), false).size());
        // Rows of icons that fit under the title, the group titles, the ships, the caps and the perks.
        int groups = (crafts.isEmpty() ? 0 : 1) + (other.isEmpty() ? 0 : 1);
        float fixed = 8 + 11 + groups * (GAP + 10 + 2) + (era.ships().isEmpty() ? 0 : GAP + SHIPS_H)
                + (era.caps().isEmpty() ? 0 : GAP + 12)
                + (perkLines == 0 ? 0 : GAP + perkLines * FontMetrics.LINE_HEIGHT * PERKS_SCALE);
        int fit = Math.max(groups, (int) ((height - fixed + 2 * groups) / (ITEM_CELL + 2)));
        int craftRows = (crafts.size() + columns - 1) / columns;
        int otherRows = (other.size() + columns - 1) / columns;
        int craftShown = other.isEmpty() ? Math.min(craftRows, fit) : Math.max(1, Math.min(craftRows, fit - 1));
        int otherShown = Math.max(1, Math.min(otherRows, fit - (crafts.isEmpty() ? 0 : craftShown)));
        if (!crafts.isEmpty()) {
            column.add(itemGrid("crafts", "ui-era-crafts", crafts, columns, craftShown,
                    itemScroll, i -> () -> ui.push(new RecipeScreen(c, era.index(), i))));
        }
        if (!other.isEmpty()) {
            column.add(itemGrid("other", "ui-era-other", other, columns, otherShown, otherScroll, null));
        }
        if (!era.ships().isEmpty()) {
            // An era can bring several ships with long names, so they share one wrapped line of text.
            List<String> names = era.ships().stream().map(ship -> FontMetrics.plain(ship.name())).toList();
            String all = String.join(", ", names);
            column.add(Box.row(Icon.of(era.ships().getFirst().icon(), 12).id("icon"),
                            kit.muted(c.t("ui-era-ships")).id("ships-label"),
                            Paragraph.of(all).color(kit.c("text")).scale(0.8f).maxLines(2).preferredWidth(100).grow(1)
                                    .shrink(true).id("names"))
                    .gap(4).cross(Box.Align.CENTER).height(SHIPS_H).id("ships").tooltip(Component.text(all)));
        }
        if (!era.caps().isEmpty()) {
            column.add(Parts.amounts(kit, c.t("ui-reserve-caps"), era.caps(), width - 8).id("caps"));
        }
        if (!perks.isEmpty()) {
            column.add(Box.column(Paragraph.of(perks.toString()).color(kit.c("text-muted")).scale(PERKS_SCALE)
                            .maxLines(3).id("text"))
                    .id("perks").tooltip(Component.text(perks.toString())));
        }
        return column;
    }

    /**
     * A titled grid of item icons, scrolled by rows; open(i) is what clicking the i-th item does,
     * or null for icons that only name the item.
     */
    private Box itemGrid(String id, String titleKey, List<EraUnlock> items, int columns, int rows, Kit.Scroll scroll,
                         java.util.function.IntFunction<Runnable> open) {
        Kit kit = c.kit;
        int rowsTotal = (items.size() + columns - 1) / columns;
        int firstRow = scroll.clampTo(rowsTotal, rows);
        Box grid = Box.grid(columns, ITEM_CELL, ITEM_CELL).gap(2).id(id);
        for (int i = firstRow * columns; i < Math.min(items.size(), (firstRow + rows) * columns); i++) {
            EraUnlock unlock = items.get(i);
            Box cell = Box.stack(Icon.of(unlock.icon(), 16)).center().id(id.charAt(0) + String.valueOf(i))
                    .background(kit.c("surface"));
            if (open != null) {
                cell.hover(kit.c("surface-hover")).hoverAccent(kit.c("accent"))
                        .tooltip(unlock.name().append(Component.newline()).append(c.t("ui-era-recipe-tip")))
                        .onClick(open.apply(i));
            } else {
                cell.tooltip(unlock.name());
            }
            grid.add(cell);
        }
        if (rowsTotal > rows) {
            grid.onScroll(d -> scroll.by(d, rowsTotal, rows));
        }
        return Box.column(Box.row(kit.muted(c.t(titleKey, "count", String.valueOf(items.size()))).grow(1),
                                rowsTotal > rows ? kit.dim(c.raw("ui-era-items-scroll")) : null)
                        .height(10).id(id + "-title"),
                grid).gap(2).id(id + "-group");
    }

    @Override
    public void onScroll(UiSession ui, int delta) {
        rows.by(delta);
    }

    @Override
    public void onMove(UiSession ui, int dx, int dy) {
        EraDetail era = c.data.eraDetail(c.viewer, index);
        if (era != null && dx != 0) {
            go(Math.max(0, Math.min(era.count() - 1, index + dx)));
        }
    }

    @Override
    public Component hints() {
        return c.t("ui-era-hints");
    }
}
