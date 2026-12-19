package com.ucucraft.countries.menu.screen;

import java.util.List;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData.CarriedStack;
import com.ucucraft.countries.menu.view.MenuData.Shrine;
import com.ucucraft.countries.menu.view.MenuData.ShrineSlot;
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
 * The country shrine: a slot per era step, each holding one relic. Click a relic you carry to set
 * it in the first free slot; click a set relic to take it back (its slot then waits a day).
 */
public final class ShrineScreen extends Screen {

    static final float CELL = 19;

    private final MenuContext c;

    public ShrineScreen(MenuContext context) {
        this.c = context;
    }

    @Override
    public Component title() {
        Shrine s = c.data.shrine(c.viewer);
        return s == null ? c.t("ui-shrine-title-none") : c.t("ui-shrine-title", "country", s.country());
    }

    @Override
    public int refreshTicks() {
        return 20;
    }

    @Override
    public Node<?> render(UiSession ui, float width, float height) {
        Kit kit = c.kit;
        Shrine s = c.data.shrine(c.viewer);
        if (s == null) {
            return Box.column(kit.muted(c.t("ui-land-no-country"))).center().id("none");
        }
        Box slots = Box.column().gap(3).id("slots");
        for (ShrineSlot slot : s.slots()) {
            slots.add(slot(ui, s, slot));
        }
        if (s.slots().isEmpty()) {
            slots.add(kit.muted(c.t("ui-shrine-no-slots")).id("no-slots"));
        }
        if (s.nextSlots() > 0) {
            slots.add(kit.dim(c.raw("ui-shrine-next", "slots", String.valueOf(s.nextSlots()), "era", s.nextEra())).id("next"));
        }

        Box carried = Box.grid(6, CELL, CELL).gap(1).id("carried").size(6 * (CELL + 1) - 1, 2 * (CELL + 1) - 1);
        for (int i = 0; i < 12; i++) {
            if (i < s.relics().size()) {
                CarriedStack stack = s.relics().get(i);
                Node.Action place = s.canManage()
                        ? click -> ui.toast(c.actions.run(c.viewer, "relic", "place", String.valueOf(stack.slot()))) : null;
                carried.add(cell("r" + i, stack, place));
            } else {
                carried.add(Box.stack().id("r" + i).background(kit.c("surface")));
            }
        }
        Box left = Box.column(Label.of(c.t("ui-shrine-slots")).color(kit.c("title")).height(10).id("slots-title"), slots)
                .gap(3).grow(1).id("left");
        Box right = Box.column(
                        Label.of(c.t("ui-shrine-yours")).color(kit.c("title")).height(10).id("yours"),
                        carried,
                        Paragraph.of(c.raw(s.full() ? "ui-shrine-full" : "ui-shrine-half")).color(kit.c("text-muted"))
                                .maxLines(3).id("strength"),
                        Paragraph.of(c.raw(s.canManage() ? "ui-shrine-help" : "ui-shrine-help-view")).color(kit.c("text-muted"))
                                .maxLines(4).id("help"))
                .gap(3).id("right");
        return Box.row(left, right).gap(6).id("shrine");
    }

    private Box slot(UiSession ui, Shrine s, ShrineSlot slot) {
        Kit kit = c.kit;
        String number = String.valueOf(slot.slot() + 1);
        Box icon = Box.stack().size(CELL, CELL).id("icon").background(kit.c("surface-sunken"));
        if (slot.icon() != null) {
            icon.add(Box.stack(Icon.of(slot.icon(), 14)).center().size(CELL, CELL));
        }
        Component name;
        Component detail;
        if (slot.icon() != null) {
            name = slot.name();
            detail = slot.closed() ? c.t("ui-shrine-closed")
                    : slot.effect().isEmpty() ? Component.empty() : slot.effect().getFirst();
        } else if (slot.waitMillis() > 0) {
            name = c.t("ui-shrine-empty", "slot", number);
            detail = c.t("ui-shrine-waiting", "time", hours(slot.waitMillis()));
        } else {
            name = c.t("ui-shrine-empty", "slot", number);
            detail = c.t("ui-shrine-free");
        }
        Box text = Box.column(Label.of(name).color(kit.c("text")).id("name"),
                Paragraph.of(FontMetrics.plain(detail)).color(kit.c("text-muted")).maxLines(2).id("detail")).gap(1).grow(1);
        Box row = Box.row(icon, text).gap(4).padding(2).cross(Box.Align.CENTER).id("slot" + slot.slot())
                .background(kit.c("surface"));
        if (slot.icon() != null && s.canManage()) {
            row.hover(kit.c("surface-hover")).hoverAccent(kit.c("accent"))
                    .tooltip(c.t("ui-shrine-take-tip", "time", hours(24 * 3_600_000L)))
                    .onClick(() -> ui.toast(c.actions.run(c.viewer, "relic", "take", number)));
        }
        return row;
    }

    private Box cell(String id, CarriedStack stack, Node.Action action) {
        Kit kit = c.kit;
        Box cell = Box.stack(Box.stack(Icon.of(stack.icon(), 14)).center().size(CELL, CELL).id("icon"))
                .id(id).background(kit.c("surface"))
                .tooltip(c.t(action != null ? "ui-shrine-place-tip" : "ui-shrine-relic-tip", "relic", FontMetrics.plain(stack.name())));
        if (action != null) {
            cell.hover(kit.c("surface-hover")).hoverAccent(kit.c("accent")).onClick(action);
        }
        return cell;
    }

    static String hours(long millis) {
        long minutes = Math.max(1, (millis + 59_999) / 60_000);
        return minutes >= 60 ? (minutes / 60) + "h " + (minutes % 60) + "m" : minutes + "m";
    }

    @Override
    public Component hints() {
        return c.t("ui-shrine-hints");
    }
}
