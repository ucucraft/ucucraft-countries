package com.ucucraft.countries.menu.screen;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData.CarriedStack;
import com.ucucraft.countries.menu.view.MenuData.Treasury;
import com.ucucraft.countries.menu.view.MenuData.VaultStack;
import com.ucucraft.ui.core.Box;
import com.ucucraft.ui.core.FontMetrics;
import com.ucucraft.ui.core.Icon;
import com.ucucraft.ui.core.IconRef;
import com.ucucraft.ui.core.Label;
import com.ucucraft.ui.core.Node;
import com.ucucraft.ui.core.Paragraph;
import com.ucucraft.ui.session.Kit;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;

/**
 * The country's vault next to the viewer's own inventory. Click a stack in the vault to take
 * it (secondary click: half), click one of your own to store it (secondary click: half). The
 * wheel over the vault turns its pages. Everyone looking at the same vault sees changes within
 * half a second.
 */
public final class TreasuryScreen extends Screen {

    static final int COLUMNS = 9;
    static final float CELL = 19;
    static final float GAP = 1;

    private final MenuContext c;
    private int page = 1;

    public TreasuryScreen(MenuContext context) {
        this(context, 1);
    }

    /** Opens on this vault page (1-based); out-of-range pages are clamped on the first draw. */
    public TreasuryScreen(MenuContext context, int page) {
        this.c = context;
        this.page = Math.max(1, page);
    }

    public int page() {
        return page;
    }

    @Override
    public Component title() {
        Treasury t = c.data.treasury(c.viewer, page);
        return t == null ? c.t("ui-treasury-title-none") : c.t("ui-treasury-title", "country", t.country());
    }

    @Override
    public int refreshTicks() {
        return 10;
    }

    void turn(int delta, int pages) {
        page = Math.max(1, Math.min(pages, page + delta));
    }

    @Override
    public void onScroll(UiSession ui, int delta) {
        Treasury t = c.data.treasury(c.viewer, page);
        if (t != null) {
            turn(delta, t.pages());
        }
    }

    @Override
    public void onMove(UiSession ui, int dx, int dy) {
        onScroll(ui, dx);
    }

    @Override
    public Node<?> render(UiSession ui, float width, float height) {
        Kit kit = c.kit;
        Treasury t = c.data.treasury(c.viewer, page);
        if (t == null) {
            return Box.column(kit.muted(c.t("ui-land-no-country"))).center().id("none");
        }
        page = Math.max(1, Math.min(t.pages(), t.page()));
        int vaultRows = Math.max(1, (t.perPage() + COLUMNS - 1) / COLUMNS);
        Map<Integer, VaultStack> bySlot = new HashMap<>();
        for (VaultStack stack : t.stacks()) {
            bySlot.put(stack.slot(), stack);
        }
        int from = (t.page() - 1) * t.perPage();
        Box vault = grid("vault", vaultRows);
        for (int i = 0; i < t.perPage(); i++) {
            VaultStack stack = bySlot.get(from + i);
            if (stack == null) {
                vault.add(empty("v" + i));
                continue;
            }
            Node.Action take = t.canWithdraw() ? click -> ui.toast(c.actions.take(c.viewer, stack.slot(),
                    stack.icon().key(), click == Node.Click.SECONDARY)) : null;
            vault.add(cell("v" + i, stack.icon(), stack.amount(),
                    c.t(t.canWithdraw() ? "ui-treasury-take-tip" : "ui-treasury-stack-tip",
                            "item", FontMetrics.plain(stack.name()), "amount", String.valueOf(stack.amount())),
                    take));
        }
        vault.onScroll(d -> turn(d, t.pages()));

        Box carried = grid("carried", 4);
        Map<Integer, CarriedStack> own = new HashMap<>();
        for (CarriedStack stack : t.carried()) {
            own.put(stack.slot(), stack);
        }
        // Main inventory rows first, hotbar last, as in the game's own screen.
        for (int i = 0; i < 36; i++) {
            int slot = i < 27 ? i + 9 : i - 27;
            CarriedStack stack = own.get(slot);
            if (stack == null) {
                carried.add(empty("p" + slot));
                continue;
            }
            carried.add(cell("p" + slot, stack.icon(), stack.amount(),
                    c.t("ui-treasury-store-tip", "item", FontMetrics.plain(stack.name()),
                            "amount", String.valueOf(stack.amount())),
                    click -> ui.toast(c.actions.store(c.viewer, stack.slot(), click == Node.Click.SECONDARY))));
        }

        Box left = Box.column(
                        Box.row(Label.of(c.t("ui-treasury-vault")).color(kit.c("title")).grow(1),
                                kit.dim(c.raw("ui-treasury-used", "used", String.valueOf(t.used()),
                                        "size", String.valueOf(t.size()))).id("used"))
                                .height(10).cross(Box.Align.CENTER).id("vault-title"),
                        vault,
                        Box.row(kit.button("previous", Component.text("<"), c.t("ui-treasury-page-tip"),
                                                page > 1 ? () -> turn(-1, t.pages()) : null).width(24),
                                        Label.of(c.t("ui-treasury-page", "page", String.valueOf(page),
                                                "pages", String.valueOf(t.pages()))).color(kit.c("text-muted")).center().grow(1)
                                                .id("page"),
                                        kit.button("next", Component.text(">"), c.t("ui-treasury-page-tip"),
                                                page < t.pages() ? () -> turn(1, t.pages()) : null).width(24))
                                .gap(3).cross(Box.Align.CENTER).id("pager"))
                .gap(3).id("left");
        Box right = Box.column(
                        Label.of(c.t("ui-treasury-yours")).color(kit.c("title")).height(10).id("yours"),
                        carried,
                        info(ui, t))
                .gap(3).id("right");
        return Box.row(left, right).gap(6).main(Box.Align.CENTER).id("treasury");
    }

    private Box info(UiSession ui, Treasury t) {
        Kit kit = c.kit;
        Box box = Box.column(Paragraph.of(c.raw(t.canWithdraw() ? "ui-treasury-help" : "ui-treasury-help-store"))
                        .color(kit.c("text-muted")).maxLines(2).id("help"))
                .gap(3).grow(1).id("info");
        if (!t.caps().isEmpty()) {
            box.add(Parts.amounts(kit, c.t("ui-reserve-caps"), t.caps(), COLUMNS * (CELL + GAP) - GAP).id("caps"));
        }
        if (t.leader()) {
            box.add(kit.button("stewards", c.t("ui-treasury-stewards"), c.t("ui-treasury-stewards-tip"),
                    () -> ui.push(new StewardsScreen(c))));
        }
        return box;
    }

    private Box grid(String id, int rows) {
        return Box.grid(COLUMNS, CELL, CELL).gap(GAP).id(id)
                .size(COLUMNS * (CELL + GAP) - GAP, rows * (CELL + GAP) - GAP);
    }

    private Box empty(String id) {
        return Box.stack().id(id).background(c.kit.c("surface"));
    }

    private Box cell(String id, IconRef icon, int amount, Component tooltip, Node.Action action) {
        Kit kit = c.kit;
        Box cell = Box.stack(Box.stack(Icon.of(icon, 14)).center().size(CELL, CELL).id("icon"))
                .id(id).background(kit.c("surface")).tooltip(tooltip);
        if (amount > 1) {
            cell.add(Box.row(Label.of(Component.text(amount)).color(kit.c("text")).scale(0.75f).shadow(true))
                    .main(Box.Align.END).cross(Box.Align.END).size(CELL, CELL).padding(0, 1, 0, 0).layerBoost(1).id("n"));
        }
        if (action != null) {
            cell.hover(kit.c("surface-hover")).hoverAccent(kit.c("accent")).onClick(action);
        }
        return cell;
    }

    @Override
    public Component hints() {
        return c.t("ui-treasury-hints");
    }
}
