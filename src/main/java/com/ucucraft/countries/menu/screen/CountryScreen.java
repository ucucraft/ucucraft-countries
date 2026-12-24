package com.ucucraft.countries.menu.screen;

import java.util.List;
import java.util.UUID;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData;
import com.ucucraft.countries.menu.view.MenuData.CountryCard;
import com.ucucraft.countries.menu.view.MenuData.Member;
import com.ucucraft.ui.core.Box;
import com.ucucraft.ui.core.FontMetrics;
import com.ucucraft.ui.core.Paragraph;
import com.ucucraft.ui.core.Icon;
import com.ucucraft.ui.core.Label;
import com.ucucraft.ui.core.Node;
import com.ucucraft.ui.core.Spacer;
import com.ucucraft.ui.session.Kit;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;

/**
 * A country's record: banner and figures on top, citizens on the left, and on the right what
 * the viewer can do here (run their own country, or deal with a foreign one).
 */
public final class CountryScreen extends Screen {

    private static final float HEADER = 48;

    private static final float ROW = 14;
    private static final float ACTIONS = 150;

    private final MenuContext c;
    private final UUID id;
    private final Kit.Scroll scroll = new Kit.Scroll();

    public CountryScreen(MenuContext context, UUID country) {
        this.c = context;
        this.id = country;
    }

    @Override
    public Component title() {
        CountryCard card = c.data.country(c.viewer, id);
        return card == null ? c.t("ui-country-gone") : Component.text(card.name());
    }

    @Override
    public Node<?> render(UiSession ui, float width, float height) {
        CountryCard card = c.data.country(c.viewer, id);
        Kit kit = c.kit;
        if (card == null) {
            return Box.column(kit.muted(c.t("ui-country-gone"))).center().id("gone");
        }
        boolean own = card.relation() == MenuData.Relation.OWN;
        Box header = Box.row(
                        Icon.of(card.flag(), 34),
                        Box.column(
                                Label.of(card.name()).color(kit.c(Parts.relationToken(card.relation()))).scale(1.5f)
                                        .minScale(0.6f).id("name"),
                                Box.row(Label.of(card.era()).color(kit.c("text-muted")).id("era"),
                                        kit.dim("·").shrink(false),
                                        Label.of(card.path() != null ? card.path() : c.t("ui-no-path"))
                                                .color(kit.c("text-muted")).id("path").shrink(true)).gap(4)
                                        .cross(Box.Align.CENTER),
                                kit.muted(c.t("ui-country-figures", "leader", card.leader(),
                                        "members", String.valueOf(card.members()), "online", String.valueOf(card.online()),
                                        "chunks", String.valueOf(card.chunks()), "limit", Parts.limit(c, card.limit())))
                                        .id("figures"))
                                .gap(2).grow(1).shrink(true),
                        own ? Spacer.of(0) : kit.chip(c.t(Parts.relationKey(card.relation())),
                                kit.c(Parts.relationToken(card.relation()))).id("relation"))
                .id("header").height(HEADER).padding(4, 6).gap(8).cross(Box.Align.CENTER).background(kit.c("surface"));

        float bodyH = height - HEADER - 6;
        Box body = Box.row(members(ui, card, own, bodyH).grow(1),
                        (own ? ownActions(ui, card) : foreignActions(ui, card)).width(ACTIONS))
                .gap(6).height(bodyH).id("body");
        return Box.column(header, body).gap(6).id("country");
    }

    private Box members(UiSession ui, CountryCard card, boolean own, float height) {
        Kit kit = c.kit;
        List<Member> members = c.data.members(id);
        int visible = (int) ((height - 14) / ROW);
        int first = scroll.clampTo(members.size(), visible);
        Box list = Box.column().gap(0).grow(1).id("rows");
        for (Member m : members.subList(first, Math.min(members.size(), first + visible))) {
            Box row = Box.row(Icon.of(m.head(), 10),
                            Label.of(m.name()).color(kit.c(m.online() ? "success" : "text-muted")).grow(1).id("who"),
                            kit.dim(c.t("ui-hall-rank", "rank", m.rank())).right().id("rank").shrink(true))
                    .id("m-" + m.id()).height(ROW).padding(0, 4).gap(5).cross(Box.Align.CENTER);
            if (own && !m.id().equals(c.viewer)) {
                row.background(kit.c("surface")).hover(kit.c("surface-hover"))
                        .tooltip(c.t("ui-member-tip", "player", m.name(), "rank", m.rank()))
                        .onClick(() -> ui.push(new MemberScreen(c, id, m.id())));
            } else {
                row.tooltip(c.t(m.online() ? "ui-online" : "ui-offline"));
            }
            list.add(row);
        }
        Box panel = Box.column(kit.muted(c.t("ui-country-citizens", "count", String.valueOf(members.size())))
                                .id("citizens-title").height(12),
                        Box.row(list, kit.scrollbar(first, visible, members.size()).id("bar")).gap(3).grow(1))
                .id("members").padding(3).gap(2).background(kit.c("surface-sunken"))
                .onScroll(d -> scroll.by(d, members.size(), visible));
        return panel;
    }

    private Box ownActions(UiSession ui, CountryCard card) {
        Kit kit = c.kit;
        MenuData.Me me = c.me();
        Box column = Box.column().gap(4).id("actions");
        if (me.canInvite()) {
            column.add(kit.button("invite", c.t("ui-country-invite"), c.t("ui-country-invite-tip"),
                    () -> ui.push(new InviteScreen(c))));
        }
        column.add(Box.row(
                kit.button("treasury", c.t("ui-country-treasury"), c.t("ui-country-treasury-tip"),
                        () -> ui.push(new TreasuryScreen(c))).grow(1),
                kit.button("flag", c.t("ui-country-flag"), c.t(me.leader() ? "ui-country-flag-design-tip" : "ui-country-flag-view-tip"),
                        () -> ui.push(new FlagScreen(c, card.id()))).grow(1)).gap(4));
        if (c.data.shrine(c.viewer) != null) {
            column.add(kit.button("shrine", c.t("ui-country-shrine"), c.t("ui-country-shrine-tip"),
                    () -> ui.push(new ShrineScreen(c))));
        }
        if (me.leader()) {
            column.add(kit.button("rename", c.t("ui-country-rename"), c.t("ui-country-rename-tip"),
                    () -> ui.prompt(c.t("ui-rename-title"), c.t("ui-rename-label"), card.name(),
                            c.data.nameMaxLength(), name -> {
                                if (!name.isBlank() && !name.equals(card.name())) {
                                    c.act(ui, "rename", name);
                                }
                            })));
        }
        column.add(Spacer.fill());
        if (me.leader()) {
            column.add(kit.danger("disband", c.t("ui-country-disband"), c.t("ui-country-disband-tip"),
                    () -> ui.confirm(c.t("ui-disband-title"), c.t("ui-disband-body", "country", card.name()),
                            c.t("ui-disband-confirm"), true, () -> c.act(ui, "disband"))));
        } else {
            column.add(kit.danger("leave", c.t("ui-country-leave"), c.t("ui-country-leave-tip"),
                    () -> ui.confirm(c.t("ui-leave-title"), c.t("ui-leave-body", "country", card.name()),
                            c.t("ui-leave-confirm"), true, () -> c.act(ui, "leave"))));
        }
        return column;
    }

    private Box foreignActions(UiSession ui, CountryCard card) {
        Kit kit = c.kit;
        MenuData.Foreign f = c.data.foreign(c.viewer, id);
        Box column = Box.column().gap(4).id("actions");
        String name = card.name();
        if (c.me().country() == null) {
            if (f.inviter() != null) {
                column.add(kit.primary("join", c.t("ui-join", "country", name), c.t("ui-join-tip", "player", f.inviter()),
                        () -> c.act(ui, "accept", f.inviter())));
            } else {
                column.add(Paragraph.of(FontMetrics.plain(c.t("ui-country-no-invite")))
                        .color(kit.c("text-muted")).id("no-invite"));
            }
        } else {
            Component leaderOnly = c.t("ui-leader-only");
            if (f.allied()) {
                column.add(kit.button("unally", c.t("ui-diplo-end-alliance"), f.leader() ? c.t("ui-diplo-end-alliance-tip") : leaderOnly,
                        f.leader() ? () -> ui.confirm(c.t("ui-diplo-end-alliance"), c.t("ui-diplo-end-alliance-body", "country", name),
                                c.t("ui-diplo-end-alliance"), true, () -> c.act(ui, "ally", "disband", name)) : null));
            } else if (!f.atWar()) {
                column.add(kit.button("ally", c.t(f.allyOffered() ? "ui-diplo-accept-alliance" : "ui-diplo-propose-alliance"),
                        f.leader() ? c.t(f.allyOffered() ? "ui-diplo-accept-alliance-tip" : "ui-diplo-propose-alliance-tip") : leaderOnly,
                        f.leader() ? () -> c.act(ui, "ally", f.allyOffered() ? "accept" : "invite", name) : null));
            }
            if (f.atWar()) {
                column.add(kit.button("peace", c.t(f.peaceOffered() ? "ui-diplo-accept-peace" : "ui-diplo-offer-peace"),
                        f.leader() ? c.t(f.peaceOffered() ? "ui-diplo-accept-peace-tip" : "ui-diplo-offer-peace-tip") : leaderOnly,
                        f.leader() ? () -> c.act(ui, "peace", name) : null));
            } else {
                Component tip = f.allied() ? c.t("ui-diplo-war-allied") : f.leader() ? c.t("ui-diplo-war-tip") : leaderOnly;
                column.add(kit.danger("war", c.t("ui-diplo-war"), tip,
                        f.leader() && !f.allied() ? () -> ui.confirm(c.t("ui-diplo-war"), c.t("ui-diplo-war-body", "country", name),
                                c.t("ui-diplo-war-confirm"), true, () -> c.act(ui, "war", name)) : null));
            }
        }
        column.add(Spacer.of(2));
        column.add(Paragraph.of(FontMetrics.plain(c.t("ui-country-allies", "names", names(f.allies()))))
                .color(kit.c("relation-ally")).maxLines(2).id("allies"));
        column.add(Paragraph.of(FontMetrics.plain(c.t("ui-country-wars", "names", names(f.wars()))))
                .color(kit.c("relation-war")).maxLines(2).id("wars"));
        return column;
    }

    private String names(List<String> names) {
        return names.isEmpty() ? c.raw("ui-none-plain") : String.join(", ", names);
    }

    @Override
    public void onScroll(UiSession ui, int delta) {
        scroll.by(delta, c.data.members(id).size(), 8);
    }
}
