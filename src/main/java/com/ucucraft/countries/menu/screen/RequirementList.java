package com.ucucraft.countries.menu.screen;

import java.util.List;
import java.util.function.Consumer;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData.Building;
import com.ucucraft.countries.menu.view.MenuData.EraState;
import com.ucucraft.countries.menu.view.MenuData.ItemNeed;
import com.ucucraft.countries.menu.view.MenuData.Requirement;
import com.ucucraft.ui.core.Box;
import com.ucucraft.ui.core.FontMetrics;
import com.ucucraft.ui.core.Icon;
import com.ucucraft.ui.core.Label;
import com.ucucraft.ui.core.Spacer;
import com.ucucraft.ui.session.Kit;

import net.kyori.adventure.text.Component;

/**
 * What an era asks for, as the progress and era pages list it. Items are icons with their
 * amounts, a building is a button with the blocks it needs, and the rest is a line of text.
 * Rows differ in height, so the list shows as many as fit and scrolls by whole rows.
 */
final class RequirementList {

    static final float GAP = 4;
    private static final float MARK = 10;
    private static final float ICON = 12;
    private static final float BUILDING_H = 14;
    /** Amounts beside icons. */
    private static final float SMALL = 0.75f;
    private static final float MORE_H = 10;

    private final MenuContext c;
    private final Kit.Scroll scroll = new Kit.Scroll();
    private int total;
    /** How many of the last rows fit at once; the list stops scrolling there. */
    private int tail = 1;

    RequirementList(MenuContext context) {
        this.c = context;
    }

    void by(int delta) {
        scroll.by(delta, total, tail);
    }

    void reset() {
        scroll.by(-Integer.MAX_VALUE / 2, 0, 0);
    }

    /** Adds the rows to a column with {@link #GAP} between its children; width and height are the room they get. */
    void fill(Box list, List<Requirement> all, EraState state, float width, float height, Consumer<Building> open) {
        boolean live = state == EraState.NEXT;
        total = all.size();
        tail = last(all, live, height);
        boolean scrolls = tail < total;
        float room = scrolls ? height - MORE_H - GAP : height;
        if (scrolls) {
            tail = last(all, live, room);
        }
        int first = scroll.clampTo(total, tail);
        float used = 0;
        for (int i = first; i < total; i++) {
            float next = used + (i == first ? 0 : GAP) + rowHeight(all.get(i), live);
            if (i > first && next > room) {
                break;
            }
            used = next;
            list.add(row(all.get(i), i, state, width, open));
        }
        if (scrolls) {
            list.onScroll(this::by);
            list.add(c.kit.dim(c.raw("ui-era-scroll", "count", String.valueOf(total))).minScale(0.7f).height(MORE_H).id("more"));
        }
    }

    /** How many rows, counted from the end, fit in the height; at least one. */
    private static int last(List<Requirement> all, boolean live, float height) {
        float used = 0;
        int rows = 0;
        for (int i = all.size() - 1; i >= 0; i--) {
            used += (rows == 0 ? 0 : GAP) + rowHeight(all.get(i), live);
            if (used > height) {
                break;
            }
            rows++;
        }
        return Math.max(1, rows);
    }

    private static float rowHeight(Requirement r, boolean live) {
        return r.building() != null ? BUILDING_H : (r.items().isEmpty() ? 10 : ICON) + (live ? 4 : 0);
    }

    private Box row(Requirement r, int index, EraState state, float width, Consumer<Building> open) {
        Kit kit = c.kit;
        boolean live = state == EraState.NEXT;
        Label mark = Label.of(Component.text(r.met() ? "✔" : live ? "✘" : "·"))
                .color(kit.c(r.met() ? "success" : live ? "danger" : "text-dim")).width(MARK).shrink(false);
        String id = "r" + index;
        if (r.building() != null) {
            return building(r.building(), mark, width, id, open).id("row" + index);
        }
        int color = kit.c(r.met() || live ? "text" : "text-muted");
        Box line;
        if (r.items().isEmpty()) {
            line = Box.row(mark, Label.of(FontMetrics.plain(r.text())).color(color).minScale(0.7f).grow(1).id("text"))
                    .gap(3).cross(Box.Align.CENTER).height(10);
            if (live) {
                line.add(Label.of(Component.text(Math.round(r.fraction() * 100) + "%"))
                        .color(kit.c(r.met() ? "success" : "text-muted")).right().width(26).shrink(false));
            }
        } else {
            line = items(r, mark, color, width);
        }
        Box row = Box.column(line).gap(2).id(id);
        if (r.items().isEmpty()) {
            row.tooltip(r.text());
        }
        if (live) {
            row.add(kit.bar(r.fraction(), 2).id("bar"));
        }
        return row;
    }

    /** "✘ One of [cobblestone] 40/192 [gravel] 0/192": how many are there drops out when the row is too narrow. */
    private Box items(Requirement r, Label mark, int color, float width) {
        Kit kit = c.kit;
        Box line = Box.row(mark).gap(4).cross(Box.Align.CENTER).height(ICON).id("items");
        float room = width - MARK;
        if (r.choice() && r.items().size() > 1) {
            Component oneOf = c.t("ui-need-one-of");
            line.add(Label.of(oneOf).color(kit.c("text-muted")).scale(SMALL).shrink(false).id("one-of").tooltip(c.t("ui-need-one-of-tip")));
            room -= 4 + FontMetrics.width(oneOf) * SMALL;
        }
        boolean counts = need(r.items(), true) <= room;
        int shown = r.items().size();
        while (shown > 1 && need(r.items().subList(0, shown), counts) + (shown < r.items().size() ? 16 : 0) > room) {
            shown--;
        }
        for (int i = 0; i < shown; i++) {
            ItemNeed item = r.items().get(i);
            line.add(Box.row(Icon.of(item.icon(), ICON), Label.of(Component.text(amount(item, counts)))
                            .color(item.tracked() && item.met() ? kit.c("success") : color).scale(SMALL).shrink(false).id("n"))
                    .gap(1).cross(Box.Align.CENTER).height(ICON).id("i" + i).tooltip(tip(item)));
        }
        if (shown < r.items().size()) {
            line.add(Label.of(Component.text("+" + (r.items().size() - shown))).color(kit.c("text-muted")).scale(SMALL)
                    .shrink(false).id("rest").tooltip(r.text()));
        }
        return line;
    }

    private static float need(List<ItemNeed> items, boolean counts) {
        float width = 0;
        for (ItemNeed item : items) {
            width += 4 + ICON + 1 + FontMetrics.width(amount(item, counts)) * SMALL;
        }
        return width;
    }

    private static String amount(ItemNeed item, boolean counts) {
        return counts && item.tracked() ? item.have() + "/" + item.need() : String.valueOf(item.need());
    }

    private Component tip(ItemNeed item) {
        return Component.empty().append(item.name()).append(item.tracked()
                ? c.t("ui-need-have", "have", String.valueOf(item.have()), "need", String.valueOf(item.need()))
                : c.t("ui-need-amount", "need", String.valueOf(item.need())));
    }

    /** A button: the building's name, how many of several stand, and the blocks it takes. */
    private Box building(Building building, Label mark, float width, String id, Consumer<Building> open) {
        Kit kit = c.kit;
        String name = FontMetrics.plain(building.name());
        Component text = building.waiting() ? c.t("ui-need-building-waiting", "building", name)
                : c.t("ui-need-building", "building", name);
        Box row = Box.row(Label.of(text).color(kit.c("text")).minScale(0.7f).id("name"))
                .gap(3).padding(0, 3).height(BUILDING_H).cross(Box.Align.CENTER).grow(1).id(id)
                .background(kit.c("surface")).hover(kit.c("surface-hover")).hoverAccent(kit.c("accent"))
                .tooltip(c.t("ui-need-building-tip", "building", name)).onClick(() -> open.accept(building));
        float room = width - MARK - 3 - 6 - 3 - Math.min(FontMetrics.width(text), width / 2);
        if (building.count() > 1) {
            String count = building.counted() + "/" + building.count();
            row.add(Label.of(Component.text(count)).color(kit.c("text-muted")).scale(SMALL).shrink(false).id("count"));
            room -= 3 + FontMetrics.width(count) * SMALL;
        }
        row.add(Spacer.of(0).grow(1));
        int all = building.parts().size();
        int shown = Math.min(all, (int) (room / (ICON + 3)));
        if (shown < all) {
            shown = Math.max(0, (int) ((room - 14) / (ICON + 3)));
        }
        for (int i = 0; i < shown; i++) {
            row.add(Icon.of(building.parts().get(i).icon(), ICON).id("p" + i));
        }
        if (shown < all) {
            row.add(Label.of(Component.text("+" + (all - shown))).color(kit.c("text-muted")).scale(SMALL).shrink(false).id("rest"));
        }
        return Box.row(mark, row).gap(3).cross(Box.Align.CENTER).height(BUILDING_H);
    }
}
