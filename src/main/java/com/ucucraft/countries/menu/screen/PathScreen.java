package com.ucucraft.countries.menu.screen;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData;
import com.ucucraft.countries.menu.view.MenuData.PathTier;
import com.ucucraft.ui.core.Box;
import com.ucucraft.ui.core.FontMetrics;
import com.ucucraft.ui.core.Label;
import com.ucucraft.ui.core.Node;
import com.ucucraft.ui.core.Paragraph;
import com.ucucraft.ui.session.Kit;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;

/** One path: its pitch, each tier with the era that unlocks it, and the choose button. */
public final class PathScreen extends Screen {

    private final MenuContext c;
    private final String id;

    public PathScreen(MenuContext context, String id) {
        this.c = context;
        this.id = id;
    }

    @Override
    public Component title() {
        MenuData.PathDetail detail = c.data.path(c.viewer, id);
        return detail == null ? c.t("ui-paths-title") : detail.card().name();
    }

    @Override
    public Node<?> render(UiSession ui, float width, float height) {
        Kit kit = c.kit;
        MenuData.PathDetail detail = c.data.path(c.viewer, id);
        if (detail == null) {
            return Box.column(kit.muted(c.t("ui-paths-none"))).center().id("none");
        }
        StringBuilder pitch = new StringBuilder();
        for (Component line : detail.card().description()) {
            pitch.append(pitch.isEmpty() ? "" : " ").append(FontMetrics.plain(line));
        }
        float tierW = (width - 5 * 2) / 3;
        Box tiers = Box.grid(3, tierW, 84).gap(5).id("tiers");
        for (int i = 0; i < Math.min(3, detail.tiers().size()); i++) {
            PathTier tier = detail.tiers().get(i);
            StringBuilder lines = new StringBuilder();
            for (Component line : tier.lines()) {
                lines.append(lines.isEmpty() ? "" : "\n").append(FontMetrics.plain(line));
            }
            tiers.add(Box.column(
                            // Plain: the tier's own colour would hide whether it is unlocked, and may not show on the green.
                            Label.of(FontMetrics.plain(tier.name())).color(kit.c(tier.unlocked() ? "success" : "text")).id("name"),
                            kit.muted(c.raw(tier.unlocked() ? "ui-path-unlocked" : "ui-path-locked",
                                    "era", FontMetrics.plain(tier.era()))).id("era"),
                            Paragraph.of(lines.toString()).color(kit.c("text-muted")).maxLines(5).id("lines"))
                    .id("t" + i).padding(4).gap(3).background(kit.c(tier.unlocked() ? "surface-active" : "surface")));
        }
        Node<?> choose;
        if (detail.card().mine() && c.data.tree(c.viewer) != null) {
            choose = Box.row(kit.chip(c.t("ui-path-yours"), kit.c("success")).id("yours"),
                    kit.primary("tree", c.t("ui-path-tree"), c.t("ui-path-tree-tip"),
                            () -> ui.push(new PathTreeScreen(c))).width(140)).gap(6).id("own");
        } else if (detail.card().mine()) {
            choose = kit.chip(c.t("ui-path-yours"), kit.c("success")).id("yours");
        } else if (detail.lockedKey() != null) {
            choose = kit.button("choose", c.t("ui-path-choose"), c.t(detail.lockedKey()), null).width(140);
        } else {
            Component name = detail.card().name();
            choose = kit.primary("choose", c.t("ui-path-choose"),
                    c.t(detail.changeable() ? "ui-path-choose-tip" : "ui-path-choose-final"),
                    () -> ui.confirm(c.t("ui-path-choose"), c.t("ui-path-choose-body", "path", FontMetrics.plain(name)),
                            c.t("ui-path-choose-confirm"), !detail.changeable(),
                            () -> c.act(ui, "path", "choose", id))).width(140);
        }
        return Box.column(
                        Paragraph.of(pitch.toString()).color(kit.c("text-muted")).maxLines(3).id("pitch"),
                        tiers,
                        Box.row(choose).main(Box.Align.END).id("bottom"))
                .gap(6).id("path");
    }
}
