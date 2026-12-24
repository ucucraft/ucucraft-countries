package com.ucucraft.countries.menu.screen;

import java.util.List;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData.EraStep;
import com.ucucraft.countries.menu.view.MenuData.EraView;
import com.ucucraft.countries.menu.view.MenuData.Requirement;
import com.ucucraft.ui.core.Box;
import com.ucucraft.ui.core.FontMetrics;
import com.ucucraft.ui.core.Icon;
import com.ucucraft.ui.core.Label;
import com.ucucraft.ui.core.Node;
import com.ucucraft.ui.core.Paragraph;
import com.ucucraft.ui.core.Shape;
import com.ucucraft.ui.session.Kit;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;

/** The era ladder, where the country stands, and what the next era asks for. */
public final class ProgressScreen extends Screen {

    private static final int VISIBLE = 5;

    private final MenuContext c;
    private final Kit.Scroll scroll = new Kit.Scroll();

    public ProgressScreen(MenuContext context) {
        this.c = context;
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
                .width(160).gap(5).id("left");
        return Box.column(ladder(ui, era.ladder()), Box.row(left, requirements(era)).gap(6).grow(1))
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

    private Box requirements(EraView era) {
        Kit kit = c.kit;
        Box list = Box.column(Label.of(c.t("ui-progress-requirements")).color(kit.c("title")).height(11).id("title"))
                .id("requirements").grow(1).padding(4).gap(4).background(kit.c("surface-sunken"));
        List<Requirement> all = era.requirements();
        if (era.next() == null || all.isEmpty()) {
            list.add(kit.muted(c.t(era.next() == null ? "ui-progress-final" : "ui-progress-no-requirements")));
            return list;
        }
        int first = scroll.clampTo(all.size(), VISIBLE);
        for (int i = first; i < Math.min(all.size(), first + VISIBLE); i++) {
            Requirement r = all.get(i);
            list.add(Box.column(
                            Box.row(Label.of(Component.text(r.met() ? "✔" : "✘")).color(kit.c(r.met() ? "success" : "danger"))
                                            .width(10),
                                    Paragraph.of(FontMetrics.plain(r.text())).color(kit.c("text")).maxLines(1).grow(1).id("text"),
                                    Label.of(Component.text(Math.round(r.fraction() * 100) + "%"))
                                            .color(kit.c(r.met() ? "success" : "text-muted")).right().width(26))
                                    .gap(3).cross(Box.Align.CENTER).height(10),
                            kit.bar(r.fraction(), 2).id("bar"))
                    .id("r" + i).gap(2));
        }
        if (all.size() > VISIBLE) {
            list.onScroll(d -> scroll.by(d, all.size(), VISIBLE));
            list.add(kit.dim(c.raw("ui-progress-more", "count", String.valueOf(all.size() - VISIBLE))).id("more"));
        }
        if (!era.unlocks().isEmpty()) {
            list.add(Paragraph.of(FontMetrics.plain(c.t("ui-progress-unlocks", "items", String.join(", ", era.unlocks()))))
                    .color(kit.c("text-dim")).maxLines(2).id("unlocks"));
        }
        return list;
    }

    @Override
    public void onScroll(UiSession ui, int delta) {
        EraView era = c.data.era(c.viewer);
        if (era != null) {
            scroll.by(delta, era.requirements().size(), VISIBLE);
        }
    }
}
