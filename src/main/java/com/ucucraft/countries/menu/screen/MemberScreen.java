package com.ucucraft.countries.menu.screen;

import java.util.UUID;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData;
import com.ucucraft.countries.menu.view.MenuData.Member;
import com.ucucraft.ui.core.Box;
import com.ucucraft.ui.core.Icon;
import com.ucucraft.ui.core.Label;
import com.ucucraft.ui.core.Node;
import com.ucucraft.ui.core.Spacer;
import com.ucucraft.ui.session.Kit;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;

/** One citizen: rank, status and vault access, with promote, demote, vault, handing over the country and exile. */
public final class MemberScreen extends Screen {

    private final MenuContext c;
    private final UUID country;
    private final UUID member;

    public MemberScreen(MenuContext context, UUID country, UUID member) {
        this.c = context;
        this.country = country;
        this.member = member;
    }

    private Member find() {
        for (Member m : c.data.members(country)) {
            if (m.id().equals(member)) {
                return m;
            }
        }
        return null;
    }

    @Override
    public Component title() {
        Member m = find();
        return m == null ? c.t("ui-member-gone") : Component.text(m.name());
    }

    @Override
    public Node<?> render(UiSession ui, float width, float height) {
        Kit kit = c.kit;
        Member m = find();
        if (m == null) {
            return Box.column(kit.muted(c.t("ui-member-gone"))).center().id("gone");
        }
        Box card = kit.card().id("card").width(170).gap(5).add(
                Box.row(Icon.of(m.head(), 32),
                        Box.column(Label.of(m.name()).color(kit.c("title")).scale(1.25f).minScale(0.7f).id("name"),
                                kit.muted(c.t("ui-hall-rank", "rank", m.rank())).id("rank")).gap(4).grow(1).shrink(true)).gap(8).cross(Box.Align.CENTER),
                kit.divider(),
                Parts.stat(kit, c.t("ui-member-status"), c.t(m.online() ? "ui-online" : "ui-offline")),
                Parts.stat(kit, c.t("ui-member-vault"), c.t(m.withdraw() ? "ui-yes" : "ui-no")));

        MenuData.MemberActions can = c.data.memberActions(c.viewer, member);
        String name = m.name();
        Box actions = Box.column().gap(4).grow(1).id("actions");
        actions.add(kit.button("promote", can.promoteTo() != null ? c.t("ui-member-promote", "rank", can.promoteTo())
                        : c.t("ui-member-promote-none"), can.promoteTo() == null ? c.t("ui-member-cannot") : null,
                can.promoteTo() == null ? null : () -> c.act(ui, "promote", name)));
        actions.add(kit.button("demote", can.demoteTo() != null ? c.t("ui-member-demote", "rank", can.demoteTo())
                        : c.t("ui-member-demote-none"), can.demoteTo() == null ? c.t("ui-member-cannot") : null,
                can.demoteTo() == null ? null : () -> c.act(ui, "demote", name)));
        if (!m.leader()) {
            actions.add(kit.button("vault", c.t(m.trusted() ? "ui-member-untrust" : "ui-member-trust"),
                    c.t(can.canTrust() ? "ui-member-trust-tip" : "ui-leader-only"),
                    can.canTrust() ? () -> c.act(ui, "vault", m.trusted() ? "untrust" : "trust", name) : null));
        }
        if (can.transferRank() != null) {
            actions.add(kit.button("transfer", c.t("ui-member-transfer"), c.t("ui-member-transfer-tip", "rank", can.transferRank()),
                    () -> ui.confirm(c.t("ui-transfer-title"), c.t("ui-transfer-body", "player", name, "rank", can.transferRank()),
                            c.t("ui-transfer-confirm"), true, () -> {
                                c.act(ui, "transfer", name, "confirm");
                                ui.pop();
                            })));
        }
        actions.add(Spacer.fill());
        actions.add(kit.danger("kick", c.t("ui-member-kick"), can.canKick() ? null : c.t("ui-member-cannot"),
                can.canKick() ? () -> ui.confirm(c.t("ui-kick-title"), c.t("ui-kick-body", "player", name),
                        c.t("ui-kick-confirm"), true, () -> {
                            c.act(ui, "kick", name);
                            ui.pop();
                        }) : null));
        return Box.row(card, actions).gap(8).id("member");
    }
}
