package com.ucucraft.countries.menu.screen;

import java.util.List;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData.EraState;
import com.ucucraft.countries.menu.view.MenuData.EraStep;
import com.ucucraft.countries.menu.view.MenuData.EraView;
import com.ucucraft.countries.menu.view.MenuData.Requirement;
import com.ucucraft.ui.core.Box;
import com.ucucraft.ui.core.FontMetrics;
import com.ucucraft.ui.core.Icon;
import com.ucucraft.ui.core.Label;
import com.ucucraft.ui.core.Node;
import com.ucucraft.ui.core.Shape;
import com.ucucraft.ui.core.Spacer;
import com.ucucraft.ui.session.Kit;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;

/** The era ladder, where the country stands, and what the next era asks for. */
public final class ProgressScreen extends Screen {

    private static final float LEFT = 160;
    private static final float UNLOCK = 12;

    private final MenuContext c;
    private final RequirementList rows;

    public ProgressScreen(MenuContext context) {
        this.c = context;
        this.rows = new RequirementList(context);
    }

    @Override
    public Component title() {
        return c.t("ui-progress-title");
    }

    @Override
    public Node<?> render(UiSession ui, float width, float height) {
        Kit kit = c.kit;
        EraView era = c.data.era(c.viewer);
        if (era == null) {
            return Box.column(kit.muted(c.t("ui-progress-none"))).center().id("none");
        }
        int current = currentIndex(era.ladder());
        Box left = Box.column(
                        eraCard(ui, "current", current, era.currentIcon(), c.t("ui-progress-current"), era.current(),
                                c.t("ui-progress-since", "time", era.since())),
                        era.next() == null
                                ? kit.card().id("next").add(kit.muted(c.t("ui-progress-final")))
                                : eraCard(ui, "next", current + 1, era.nextIcon(), c.t("ui-progress-next"), era.next(),
                                c.t("ui-progress-ready", "percent", String.valueOf(Math.round(era.readiness() * 100))))
                                .add(kit.bar(era.readiness(), 3).id("bar")),
                        actions(ui, era))
                .width(LEFT).gap(5).id("left");
        return Box.column(ladder(ui, era.ladder()), Box.row(left,
                        requirements(ui, era, current + 1, width - LEFT - 6, height - 24 - 6)).gap(6).grow(1))
                .gap(6).id("progress");
    }

    private static int currentIndex(List<EraStep> steps) {
        for (int i = 0; i < steps.size(); i++) {
            if (steps.get(i).current()) {
                return i;
            }
        }
        return 0;
    }

    private Box ladder(UiSession ui, List<EraStep> steps) {
        Kit kit = c.kit;
        Box row = Box.row().id("ladder").height(24).padding(0, 6).cross(Box.Align.CENTER)
                .background(kit.c("surface-sunken"));
        for (int i = 0; i < steps.size(); i++) {
            EraStep step = steps.get(i);
            if (i > 0) {
                row.add(Shape.rect(kit.c(step.reached() ? "accent" : "panel-edge")).height(2).grow(1).id("link" + i));
            }
            int index = i;
            Box icon = Box.stack(Icon.of(step.icon(), 14)).id("era" + i).size(18, 18).center()
                    .hover(kit.c("surface-hover")).tooltip(c.t("ui-progress-era-tip", "era", FontMetrics.plain(step.name())))
                    .onClick(() -> ui.push(new EraScreen(c, index)));
            if (step.current()) {
                icon.border(kit.c("accent"), 1);
            }
            row.add(icon);
        }
        return row;
    }

    private Box eraCard(UiSession ui, String id, int index, com.ucucraft.ui.core.IconRef icon, Component label,
                        Component name, Component detail) {
        Kit kit = c.kit;
        return kit.card().id(id).hover(kit.c("surface-hover")).hoverAccent(kit.c("accent"))
                .tooltip(c.t("ui-progress-era-tip", "era", FontMetrics.plain(name)))
                .onClick(() -> ui.push(new EraScreen(c, index))).add(
                Box.row(Icon.of(icon, 18),
                        Box.column(kit.dim(FontMetrics.plain(label)).id("label"),
                                Label.of(name).color(kit.c("text")).id("name")).gap(2).grow(1).shrink(true))
                        .gap(6).cross(Box.Align.CENTER),
                kit.muted(detail).id("detail"));
    }

    private Box actions(UiSession ui, EraView era) {
        Kit kit = c.kit;
        Box column = Box.column().gap(4).id("actions");
        if (era.building()) {
            column.add(kit.primary("building", c.t("ui-progress-building"), c.t("ui-progress-building-tip"),
                    () -> c.act(ui, "building")));
        } else if (era.next() != null) {
            column.add(kit.primary("advance", c.t("ui-progress-advance"),
                    c.t(!era.leader() ? "ui-leader-only" : era.ready() ? "ui-progress-advance-tip" : "ui-progress-not-ready"),
                    era.leader() && era.ready() ? () -> c.act(ui, "era", "advance") : null));
        }
        column.add(Box.row(
                        kit.button("treasury", c.t("ui-progress-treasury"), c.t("ui-progress-treasury-tip"),
                                () -> ui.push(new TreasuryScreen(c))).grow(1),
                        c.me().pathsEnabled() ? kit.button("paths", c.t("ui-progress-paths"), c.t("ui-progress-paths-tip"),
                                () -> ui.push(new PathsScreen(c))).grow(1) : null)
                .gap(4));
        return column;
    }

    private Box requirements(UiSession ui, EraView era, int next, float width, float height) {
        Kit kit = c.kit;
        Box list = Box.column(Label.of(c.t("ui-progress-requirements")).color(kit.c("title")).height(11).id("title"))
                .id("requirements").grow(1).padding(4).gap(RequirementList.GAP).background(kit.c("surface-sunken"));
        List<Requirement> all = era.requirements();
        float inner = width - 8;
        if (era.next() == null || all.isEmpty()) {
            list.add(kit.muted(c.t(era.next() == null ? "ui-progress-final" : "ui-progress-no-requirements")));
        } else {
            float room = height - 8 - 11 - RequirementList.GAP
                    - (era.unlocks().isEmpty() ? 0 : UNLOCK + RequirementList.GAP);
            rows.fill(list, all, EraState.NEXT, inner, room, b -> ui.push(new BuildingScreen(c, next, b.id())));
        }
        if (!era.unlocks().isEmpty()) {
            list.add(Spacer.of(0).grow(1), unlocks(ui, era, next, inner));
        }
        return list;
    }

    /** What the next era unlocks: as many icons as fit, all of them opening its page. */
    private Box unlocks(UiSession ui, EraView era, int next, float width) {
        Kit kit = c.kit;
        Component label = c.t("ui-era-unlocks");
        Box row = Box.row(kit.muted(label).id("label")).gap(3).height(UNLOCK).cross(Box.Align.CENTER).id("unlocks");
        int all = era.unlocks().size();
        float room = width - FontMetrics.width(label);
        int shown = Math.min(all, (int) (room / (UNLOCK + 3)));
        if (shown < all) {
            shown = (int) ((room - 24) / (UNLOCK + 3));
        }
        Component more = c.t("ui-progress-era-tip", "era", FontMetrics.plain(era.next()));
        for (int i = 0; i < shown; i++) {
            row.add(Box.stack(Icon.of(era.unlocks().get(i).icon(), UNLOCK)).center().size(UNLOCK, UNLOCK)
                    .tooltip(era.unlocks().get(i).name()).onClick(() -> ui.push(new EraScreen(c, next))).id("u" + i));
        }
        if (shown < all) {
            row.add(Box.row(kit.text("+" + (all - shown))).height(UNLOCK).cross(Box.Align.CENTER).tooltip(more)
                    .onClick(() -> ui.push(new EraScreen(c, next))).id("rest"));
        }
        return row;
    }

    @Override
    public void onScroll(UiSession ui, int delta) {
        rows.by(delta);
    }
}
