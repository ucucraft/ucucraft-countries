package com.ucucraft.countries.menu.screen;

import java.util.ArrayList;
import java.util.List;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData.Building;
import com.ucucraft.countries.menu.view.MenuData.BuildingPart;
import com.ucucraft.countries.menu.view.MenuData.EraDetail;
import com.ucucraft.countries.menu.view.MenuData.EraState;
import com.ucucraft.countries.menu.view.MenuData.EraUnlock;
import com.ucucraft.countries.menu.view.MenuData.PartKind;
import com.ucucraft.countries.menu.view.MenuData.Requirement;
import com.ucucraft.ui.core.Box;
import com.ucucraft.ui.core.FontMetrics;
import com.ucucraft.ui.core.Icon;
import com.ucucraft.ui.core.Label;
import com.ucucraft.ui.core.Node;
import com.ucucraft.ui.core.Paragraph;
import com.ucucraft.ui.core.Spacer;
import com.ucucraft.ui.session.Kit;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;

/**
 * One building an era asks for: everything its room must have on the left, the blocks that count
 * for the chosen line on the right, and how to get the building counted. While it is wanted for
 * the next era, the room the viewer stands in can be checked from here.
 */
public final class BuildingScreen extends Screen {

    static final float PARTS_W = 170;
    static final float PART_H = 16;
    static final float CELL = 18;
    private static final float SMALL = 0.8f;

    private final MenuContext c;
    private final int era;
    private final String id;
    private int selected;
    private final Kit.Scroll partScroll = new Kit.Scroll();
    private final Kit.Scroll blockScroll = new Kit.Scroll();
    private int blockRows;
    private int blockRowsShown = 1;

    public BuildingScreen(MenuContext context, int era, String id) {
        this.c = context;
        this.era = era;
        this.id = id;
    }

    public int selected() {
        return selected;
    }

    /** The era's buildings, in the order it asks for them. */
    public static List<Building> of(EraDetail era) {
        return era == null ? List.of() : era.requirements().stream().map(Requirement::building)
                .filter(java.util.Objects::nonNull).toList();
    }

    private Building building(EraDetail detail) {
        return of(detail).stream().filter(b -> b.id().equals(id)).findFirst().orElse(null);
    }

    @Override
    public Component title() {
        Building building = building(c.data.eraDetail(c.viewer, era));
        return building == null ? c.t("ui-building-title") : building.name();
    }

    @Override
    public Node<?> render(UiSession ui, float width, float height) {
        Kit kit = c.kit;
        EraDetail detail = c.data.eraDetail(c.viewer, era);
        Building building = building(detail);
        if (building == null) {
            return Box.column(kit.muted(c.t("ui-building-none"))).center().id("none");
        }
        selected = Math.max(0, Math.min(selected, building.parts().size() - 1));
        float bodyH = height - 26 - 5;
        return Box.column(header(ui, detail, building),
                        Box.row(parts(building, bodyH).width(PARTS_W),
                                side(detail, building, width - PARTS_W - 6, bodyH).grow(1)).gap(6).grow(1))
                .gap(5).id("building");
    }

    private Box header(UiSession ui, EraDetail detail, Building building) {
        Kit kit = c.kit;
        boolean counted = building.counted() >= building.count();
        Component state = counted ? c.t("ui-building-counted")
                : building.waiting() ? c.t("ui-building-waiting")
                : c.t("ui-building-progress", "counted", String.valueOf(building.counted()), "count", String.valueOf(building.count()));
        Box header = Box.row(Icon.of(building.icon(), 20),
                        Box.column(Label.of(building.name()).color(kit.c("title")).scale(1.25f).minScale(0.7f).id("name"),
                                        kit.dim(c.raw("ui-building-for", "era", FontMetrics.plain(detail.name()))).minScale(0.7f)
                                                .id("era"))
                                .gap(2).grow(1).shrink(true),
                        kit.chip(state, kit.c(counted ? "success" : building.waiting() ? "warning" : "text-muted")).id("state"))
                .gap(6).cross(Box.Align.CENTER).height(26).padding(0, 5).background(kit.c("surface")).id("header");
        if (!counted && !building.waiting() && detail.state() == EraState.NEXT) {
            header.add(kit.primary("check", c.t("ui-progress-building"), c.t("ui-building-check-tip"),
                    () -> c.act(ui, "building")));
        }
        return header;
    }

    private Box parts(Building building, float height) {
        Kit kit = c.kit;
        List<BuildingPart> parts = building.parts();
        Box list = Box.column(Label.of(c.t("ui-building-needs")).color(kit.c("title")).height(11).minScale(0.7f).id("title"))
                .id("parts").padding(4).gap(2).background(kit.c("surface-sunken"));
        int visible = Math.max(1, (int) ((height - 8 - 11) / (PART_H + 2)));
        int first = partScroll.clampTo(parts.size(), visible);
        for (int i = first; i < Math.min(parts.size(), first + visible); i++) {
            int index = i;
            BuildingPart part = parts.get(i);
            boolean chosen = i == selected;
            list.add(Box.row(Icon.of(part.icon(), 12),
                            Label.of(part.name()).color(kit.c(chosen ? "title" : "text")).minScale(0.7f).grow(1).shrink(true).id("name"),
                            Label.of(Component.text(amount(part))).color(kit.c("text")).shrink(false).id("n"))
                    .id("part" + i).height(PART_H).padding(0, 4).gap(5).cross(Box.Align.CENTER)
                    .background(kit.c(chosen ? "surface-active" : "surface")).hover(kit.c("surface-hover"))
                    .hoverAccent(kit.c("accent")).tooltip(c.t("ui-building-part-tip")).onClick(() -> select(index)));
        }
        if (parts.size() > visible) {
            list.onScroll(d -> partScroll.by(d, parts.size(), visible));
        }
        return list;
    }

    private static String amount(BuildingPart part) {
        return part.kind() == PartKind.STONE ? part.need() + "%" : String.valueOf(part.need());
    }

    private void select(int index) {
        selected = index;
        blockScroll.by(-Integer.MAX_VALUE / 2, 0, 0);
    }

    /** What counts for the chosen line, over the rules every building follows. */
    private Box side(EraDetail detail, Building building, float width, float height) {
        Kit kit = c.kit;
        float inner = width - 8;
        Box side = Box.column().padding(4).gap(4).background(kit.c("surface-sunken")).id("side");
        List<String> rules = rules(detail, building);
        int ruleLines = 0;
        for (String rule : rules) {
            ruleLines += FontMetrics.wrap(rule, (int) (inner / SMALL), false).size();
        }
        float rulesH = ruleLines * FontMetrics.LINE_HEIGHT * SMALL;
        if (!building.parts().isEmpty()) {
            BuildingPart part = building.parts().get(selected);
            String about = switch (part.kind()) {
                case FLOOR -> c.raw("ui-building-floor-text", "amount", amount(part));
                case STONE -> c.raw("ui-building-stone-text", "amount", amount(part));
                case BLOCKS -> c.raw(part.accepts().size() > 1 ? "ui-building-any-text" : "ui-building-one-text",
                        "amount", amount(part));
            };
            int aboutLines = Math.min(3, FontMetrics.wrap(about, (int) (inner / SMALL), false).size());
            side.add(Label.of(part.name()).color(kit.c("title")).minScale(0.7f).height(11).id("part"),
                    Paragraph.of(about).color(kit.c("text")).scale(SMALL).maxLines(3).preferredWidth(inner).id("about"));
            float room = height - 8 - 11 - 4 - aboutLines * FontMetrics.LINE_HEIGHT * SMALL - 4 - rulesH - 4 - 1 - 4;
            if (!part.accepts().isEmpty()) {
                side.add(blocks(part.accepts(), inner, room));
            }
        }
        side.add(Spacer.of(0).grow(1), kit.divider(),
                Paragraph.of(String.join("\n", rules)).color(kit.c("text-muted")).scale(SMALL)
                        .preferredWidth(inner).id("rules"));
        return side;
    }

    private Box blocks(List<EraUnlock> blocks, float width, float height) {
        Kit kit = c.kit;
        int columns = Math.max(1, (int) ((width + 2) / (CELL + 2)));
        blockRows = (blocks.size() + columns - 1) / columns;
        blockRowsShown = Math.max(1, Math.min(blockRows, (int) ((height - 4 + 2) / (CELL + 2))));
        int firstRow = blockScroll.clampTo(blockRows, blockRowsShown);
        Box grid = Box.grid(columns, CELL, CELL).gap(2).id("blocks");
        for (int i = firstRow * columns; i < Math.min(blocks.size(), (firstRow + blockRowsShown) * columns); i++) {
            grid.add(Box.stack(Icon.of(blocks.get(i).icon(), 16)).center().background(kit.c("surface"))
                    .tooltip(blocks.get(i).name()).id("b" + i));
        }
        if (blockRows > blockRowsShown) {
            grid.onScroll(d -> blockScroll.by(d, blockRows, blockRowsShown));
        }
        return grid;
    }

    private List<String> rules(EraDetail detail, Building building) {
        List<String> rules = new ArrayList<>();
        rules.add("• " + c.raw("ui-building-rule-closed"));
        rules.add("• " + c.raw("ui-building-rule-air", "max", String.valueOf(building.maxVolume())));
        rules.add("• " + c.raw("ui-building-rule-land"));
        if (building.count() > 1) {
            rules.add("• " + c.raw("ui-building-rule-count", "count", String.valueOf(building.count())));
        }
        if (detail.state() == EraState.FUTURE) {
            rules.add("• " + c.raw("ui-building-rule-later", "era", FontMetrics.plain(detail.name())));
            return rules;
        }
        rules.add("• " + c.raw(building.staff() ? "ui-building-rule-staff" : "ui-building-rule-check"));
        return rules;
    }

    @Override
    public void onScroll(UiSession ui, int delta) {
        blockScroll.by(delta, blockRows, blockRowsShown);
    }

    @Override
    public void onMove(UiSession ui, int dx, int dy) {
        Building building = building(c.data.eraDetail(c.viewer, era));
        if (building != null && dy != 0) {
            int to = Math.max(0, Math.min(building.parts().size() - 1, selected + dy));
            if (to != selected) {
                partScroll.by(dy, building.parts().size(), 1);
                select(to);
            }
        }
    }

    @Override
    public Component hints() {
        return c.t("ui-building-hints");
    }
}
