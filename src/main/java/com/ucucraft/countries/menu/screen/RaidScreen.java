package com.ucucraft.countries.menu.screen;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData;
import com.ucucraft.countries.menu.view.MenuData.RaidTarget;
import com.ucucraft.ui.core.Box;
import com.ucucraft.ui.core.Label;
import com.ucucraft.ui.core.Node;
import com.ucucraft.ui.core.Paragraph;
import com.ucucraft.ui.core.Spacer;
import com.ucucraft.ui.session.Kit;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;

/** Whether the viewer's land can be raided now, and the breach charges they may still use. */
public final class RaidScreen extends Screen {

    private static final int TARGETS_SHOWN = 3;

    private final MenuContext c;

    public RaidScreen(MenuContext context) {
        this.c = context;
    }

    @Override
    public Component title() {
        return c.t("ui-raid-title");
    }

    @Override
    public int refreshTicks() {
        return 20;
    }

    @Override
    public Node<?> render(UiSession ui, float width, float height) {
        Kit kit = c.kit;
        MenuData.Raid raid = c.data.raid(c.viewer);
        if (raid == null) {
            return kit.card().id("raid").add(kit.muted(c.t("ui-raid-title")),
                    Paragraph.of(c.raw("ui-raid-wanderer")).color(kit.c("text-muted")).id("wanderer"));
        }
        float left = (width - 6) * 0.5f;
        return Box.row(land(raid, left).width(left), charges(raid, width - left - 6).grow(1)).gap(6).id("raid");
    }

    private Box land(MenuData.Raid raid, float width) {
        Kit kit = c.kit;
        int tone = switch (raid.state()) {
            case "open" -> kit.c("danger");
            case "closed" -> kit.c("success");
            default -> kit.c("info");
        };
        Box card = kit.card().id("land").gap(4).add(
                kit.muted(c.t("ui-raid-land")),
                Box.row(kit.chip(c.t("ui-raid-state-" + raid.state()), tone)).id("state"),
                Paragraph.of(c.raw("ui-raid-state-" + raid.state() + "-text", "time", String.valueOf(raid.timeLeft()),
                        "speed", String.valueOf(raid.digPercent()))).color(kit.c("text-muted")).id("state-text")
                        .preferredWidth(width - 16),
                kit.divider(),
                Parts.stat(kit, c.t("ui-raid-defenders"), c.t("ui-raid-defenders-value",
                        "count", String.valueOf(raid.defenders()), "min", String.valueOf(raid.defendersMin()))),
                kit.dim(c.raw("ui-raid-radius", "radius", String.valueOf(raid.radius()))).minScale(0.7f).id("radius"),
                Parts.stat(kit, c.t("ui-raid-intruders"), Component.text(raid.intruders())));
        card.add(Parts.stat(kit, c.t("ui-raid-restore"),
                raid.restore() < 0 ? c.t("ui-raid-restore-off") : Component.text(raid.restore())));
        if (raid.rating() >= 0) {
            card.add(Parts.stat(kit, c.t("ui-raid-rating"), c.t("ui-raid-rating-value",
                    "rating", String.valueOf(raid.rating()), "tier", raid.ratingTier())));
        }
        if (raid.breachOn()) {
            card.add(Spacer.of(0).grow(1), Paragraph.of(c.raw("ui-raid-crack", "radius", String.valueOf(raid.lootRadius()),
                    "percent", String.valueOf(raid.lootPercent()))).color(kit.c("text-dim")).id("crack")
                    .preferredWidth(width - 16));
        }
        return card;
    }

    private Box charges(MenuData.Raid raid, float width) {
        Kit kit = c.kit;
        Box box = kit.sunken().id("charges").padding(8).gap(4).add(kit.muted(c.t("ui-raid-charges")));
        if (!raid.breachOn()) {
            return box.add(Paragraph.of(c.raw("ui-raid-off")).color(kit.c("text-muted")).id("off"));
        }
        box.add(count("lit", "ui-raid-lit", raid.lit(), raid.litCap()),
                count("crafted", "ui-raid-crafted", raid.crafted(), raid.craftCap()),
                kit.dim(c.raw("ui-raid-reset", "time", raid.reset())).minScale(0.7f).id("reset"),
                kit.divider(),
                kit.muted(c.t("ui-raid-targets", "cap", String.valueOf(raid.perRaid()))).id("targets-title"));
        if (raid.targets().isEmpty()) {
            box.add(Paragraph.of(c.raw("ui-raid-no-targets")).color(kit.c("text-dim")).id("no-targets")
                    .preferredWidth(width - 16));
        }
        for (RaidTarget target : raid.targets().subList(0, Math.min(TARGETS_SHOWN, raid.targets().size()))) {
            box.add(count("t-" + target.country(), Component.text(target.country()), target.used(), raid.perRaid()));
        }
        return box;
    }

    private Box count(String id, String label, int used, int cap) {
        return count(id, c.t(label), used, cap);
    }

    /** A "used of cap" line with a bar that turns red when the cap is reached. */
    private Box count(String id, Component label, int used, int cap) {
        Kit kit = c.kit;
        Component value = cap > 0
                ? c.t("ui-raid-count", "used", String.valueOf(used), "cap", String.valueOf(cap))
                : c.t("ui-raid-no-cap", "used", String.valueOf(used));
        // The name gives way to the count, never the other way round.
        Box row = Box.row(kit.muted(label).grow(1).shrink(true).minScale(0.8f), Label.of(value).color(kit.c("text")).right().shrink(false))
                .height(10).cross(Box.Align.CENTER).gap(4);
        Box line = Box.column(row).gap(2).id(id);
        if (cap > 0) {
            line.add(kit.bar(Math.min(1, used / (double) cap), 3, used >= cap ? "danger" : "bar-fill"));
        }
        return line;
    }

    @Override
    public Component hints() {
        return c.t("ui-hints");
    }
}
