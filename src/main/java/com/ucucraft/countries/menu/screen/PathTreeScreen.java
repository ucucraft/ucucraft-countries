package com.ucucraft.countries.menu.screen;

import java.util.ArrayList;
import java.util.List;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData;
import com.ucucraft.countries.menu.view.MenuData.NodeState;
import com.ucucraft.countries.menu.view.MenuData.PathBranchRow;
import com.ucucraft.countries.menu.view.MenuData.PathNode;
import com.ucucraft.countries.menu.view.MenuData.PathTier;
import com.ucucraft.ui.core.Argb;
import com.ucucraft.ui.core.Box;
import com.ucucraft.ui.core.FontMetrics;
import com.ucucraft.ui.core.Icon;
import com.ucucraft.ui.core.IconRef;
import com.ucucraft.ui.core.Label;
import com.ucucraft.ui.core.Node;
import com.ucucraft.ui.core.Paragraph;
import com.ucucraft.ui.core.Spacer;
import com.ucucraft.ui.session.Kit;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;

/**
 * One path's whole tree, for a country that walks it and for anyone still looking: a column per era,
 * the root on the left, and the branches forking off it, each as tall as the ways it splits, drawn like the class trees in Skills. The
 * strip below it tells what the clicked node gives, and the row at the bottom holds the three era perks
 * every country on the path gets. The leader picks nodes here, or chooses the path itself.
 */
public final class PathTreeScreen extends Screen {

    static final float PILL_W = 66;
    static final float PILL_H = 13;
    static final float HEAD_H = 16;
    static final float ERAS_H = 9;
    static final float DETAILS_H = 32;
    static final float PERKS_H = 25;
    static final float GAP = 3;
    /** Room one lane of a branch takes at least and at most. */
    static final float LANE_MIN = 13.5f;
    static final float LANE_MAX = 24;
    /** Room for a branch's name over its first node. */
    static final float NAME_H = 7;
    /** What selectedBranch holds while the root or an era perk is the one shown. */
    private static final int ROOT = -1;
    private static final int PERK = -2;
    private static final int UNSET = -3;

    private final MenuContext c;
    private final String path;
    private final Kit.Scroll scroll = new Kit.Scroll();
    private int selectedBranch = UNSET;
    private int selectedNode;

    public PathTreeScreen(MenuContext context, String path) {
        this.c = context;
        this.path = path;
    }

    @Override
    public Component title() {
        MenuData.PathTree tree = c.data.tree(c.viewer, path);
        return tree == null ? c.t("ui-tree-title") : tree.card().name();
    }

    @Override
    public Component hints() {
        return c.t("ui-tree-hints");
    }

    @Override
    public Node<?> render(UiSession ui, float width, float height) {
        Kit kit = c.kit;
        MenuData.PathTree tree = c.data.tree(c.viewer, path);
        if (tree == null || tree.branches().isEmpty()) {
            return Box.column(kit.muted(c.t("ui-tree-none"))).center().id("none");
        }
        int total = tree.branches().size();
        float canvasH = height - HEAD_H - DETAILS_H - PERKS_H - 3 * GAP - 5;
        int visible = visible(tree, canvasH);
        if (!valid(tree)) {
            selectDefault(tree);
            if (selectedBranch >= 0) {
                scroll.by(selectedBranch - visible + 1 - scroll.offset(), total, visible);
            }
        }
        int first = scroll.clampTo(total, visible);
        Box canvas = kit.sunken().id("tree").height(canvasH + 5).padding(3, 4, 2, 6)
                .add(Box.row(canvas(kit, tree, first, visible, width - 10 - 3 - 4, canvasH),
                        kit.scrollbar(first, visible, total).height(canvasH).id("bar")).gap(4))
                .onScroll(d -> scroll.by(d, total, visible));
        return Box.column(head(ui, kit, tree), canvas, detail(ui, kit, tree, width), perks(kit, tree, width))
                .gap(GAP).id("path-tree");
    }

    @Override
    public void onScroll(UiSession ui, int delta) {
        scrollBy(delta);
    }

    /** W and S step through the branches of a tree too tall to fit. */
    @Override
    public void onMove(UiSession ui, int dx, int dy) {
        scrollBy(dy);
    }

    private void scrollBy(int delta) {
        MenuData.PathTree tree = c.data.tree(c.viewer, path);
        if (tree != null) {
            // The next render clamps this to what fits.
            scroll.by(delta, tree.branches().size(), 1);
        }
    }

    private boolean valid(MenuData.PathTree tree) {
        return switch (selectedBranch) {
            case UNSET -> false;
            case ROOT -> tree.root() != null;
            case PERK -> selectedNode < tree.tiers().size();
            default -> selectedBranch < tree.branches().size()
                    && selectedNode < tree.branches().get(selectedBranch).nodes().size();
        };
    }

    /** How many branches fit at once: all of them when their own heights add up, else as many of the tallest as do. */
    private static int visible(MenuData.PathTree tree, float canvasH) {
        float all = 0;
        float tallest = 0;
        for (PathBranchRow branch : tree.branches()) {
            all += bandMin(branch);
            tallest = Math.max(tallest, bandMin(branch));
        }
        float room = canvasH - ERAS_H;
        return all <= room ? tree.branches().size() : Math.clamp((int) (room / tallest), 1, tree.branches().size());
    }

    /** The least height of a branch: a lane for each way it ends, and its name over a branch with only one. */
    private static float bandMin(PathBranchRow branch) {
        return Math.max(PILL_H + NAME_H + 1, lanes(branch) * LANE_MIN);
    }

    /** Ways the branch ends: nodes nothing else grows from. */
    private static int lanes(PathBranchRow branch) {
        int ends = 0;
        for (int i = 0; i < branch.nodes().size(); i++) {
            ends += children(branch, i).isEmpty() ? 1 : 0;
        }
        return Math.max(1, ends);
    }

    /** Nodes drawn as growing from this one: those that name it first among their parents. */
    private static List<Integer> children(PathBranchRow branch, int index) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < branch.nodes().size(); i++) {
            List<Integer> parents = branch.nodes().get(i).parents();
            if ((parents.isEmpty() ? PathNode.ROOT : parents.getFirst()) == index && i != index) {
                out.add(i);
            }
        }
        return out;
    }

    /** Each node's lane: the ends take one each from the top, and a node sits in the middle of what grows from it. */
    private static float[] laneOf(PathBranchRow branch) {
        float[] lane = new float[branch.nodes().size()];
        int[] next = {0};
        for (int start : children(branch, PathNode.ROOT)) {
            place(branch, start, lane, next, 0);
        }
        return lane;
    }

    private static float place(PathBranchRow branch, int index, float[] lane, int[] next, int depth) {
        List<Integer> children = depth > branch.nodes().size() ? List.of() : children(branch, index);
        if (children.isEmpty()) {
            return lane[index] = next[0]++;
        }
        float first = 0;
        float last = 0;
        for (int i = 0; i < children.size(); i++) {
            last = place(branch, children.get(i), lane, next, depth + 1);
            first = i == 0 ? last : first;
        }
        return lane[index] = (first + last) / 2;
    }

    /** Where each node of the branches in view stands, from the top of the canvas; bands are as tall as their branch needs. */
    private static List<float[]> heights(List<PathBranchRow> shown, float room) {
        float need = 0;
        int lanes = 0;
        for (PathBranchRow branch : shown) {
            need += bandMin(branch);
            lanes += lanes(branch);
        }
        float spare = Math.max(0, room - need) / lanes;
        List<float[]> out = new ArrayList<>();
        float top = ERAS_H;
        for (PathBranchRow branch : shown) {
            int count = lanes(branch);
            float band = Math.max(bandMin(branch), Math.min(bandMin(branch) + spare * count, count * LANE_MAX));
            float name = count == 1 ? NAME_H : 0;
            float lane = (band - name) / count;
            float[] y = laneOf(branch);
            for (int i = 0; i < y.length; i++) {
                y[i] = Math.round(top + name + y[i] * lane + (lane - PILL_H) / 2);
            }
            out.add(y);
            top += band;
        }
        return out;
    }

    // ---- the tree ----

    /** Era names on top, the root in the middle of its column, then the branches in view. */
    private Box canvas(Kit kit, MenuData.PathTree tree, int first, int visible, float w, float h) {
        int columns = Math.max(1, tree.milestones().size());
        float step = columns == 1 ? 0 : (w - PILL_W) / (columns - 1);
        // START on both axes: each wrapper keeps its own size, so its padding is a plain offset.
        Box layer = Box.stack().id("canvas").size(w, h).main(Box.Align.START).cross(Box.Align.START);
        for (int m = 0; m < tree.milestones().size(); m++) {
            layer.add(at(m * step, 0, Label.of(FontMetrics.plain(tree.milestones().get(m)))
                    .color(kit.c(m <= tree.reached() ? "accent" : "text-muted")).scale(0.7f).minScale(0.86f)
                    .width(PILL_W).id("era" + m)));
        }
        int last = Math.min(tree.branches().size(), first + visible);
        List<float[]> ys = heights(tree.branches().subList(first, last), h - ERAS_H);
        // The root stands level with the middle of the branches' first nodes.
        float rootY = Math.round((ys.getFirst()[0] + ys.getLast()[0]) / 2);
        // Links on the way not taken go under the lit ones, so a taken path reads as one line.
        for (boolean lit : new boolean[] {false, true}) {
            for (int b = first; b < last; b++) {
                links(layer, kit, tree, tree.branches().get(b), step, ys.get(b - first), rootY, lit ? 1 + b - first : 0);
            }
        }
        if (tree.root() != null) {
            layer.add(at(tree.root().column() * step, rootY,
                    pill(kit, tree.root(), ROOT, 0, color(tree.card().name(), kit.c("success"))).id("root")));
        }
        for (int b = first; b < last; b++) {
            PathBranchRow branch = tree.branches().get(b);
            int color = color(branch.name(), kit.c("success"));
            for (int i = 0; i < branch.nodes().size(); i++) {
                PathNode node = branch.nodes().get(i);
                float y = ys.get(b - first)[i];
                layer.add(at(node.column() * step, y, pill(kit, node, b, i, color)));
                if (i == 0) {
                    // The first node stands alone in its column, which leaves room for the branch's name over it.
                    Component name = branch.picks() > 0
                            ? c.t("ui-tree-branch", "branch", FontMetrics.plain(branch.name()), "count", String.valueOf(branch.picks()))
                            : Component.text(FontMetrics.plain(branch.name()));
                    layer.add(at(node.column() * step, y - NAME_H, Label.of(name).color(color).scale(0.7f).minScale(0.86f)
                            .width(PILL_W).id("b-" + branch.id())));
                }
            }
        }
        return layer;
    }

    private static void links(Box layer, Kit kit, MenuData.PathTree tree, PathBranchRow branch, float step, float[] ys,
                              float rootY, int layerUp) {
        int color = color(branch.name(), kit.c("success"));
        for (int i = 0; i < branch.nodes().size(); i++) {
            PathNode node = branch.nodes().get(i);
            for (int p : node.parents()) {
                PathNode parent = p == PathNode.ROOT ? tree.root() : branch.nodes().get(p);
                boolean on = parent.state() == NodeState.TAKEN && node.state() == NodeState.TAKEN;
                if (on != layerUp > 0 || parent.column() >= node.column()) {
                    continue;
                }
                int argb = on ? color : kit.c("text-dim");
                float x1 = parent.column() * step + PILL_W;
                float y1 = (p == PathNode.ROOT ? rootY : ys[p]) + PILL_H / 2;
                float x2 = node.column() * step;
                float y2 = ys[i] + PILL_H / 2;
                float mid = x1 + Math.min(6, (x2 - x1) / 2);
                line(layer, x1, y1 - 1, mid - x1 + 1, 2, argb, layerUp);
                if (y1 != y2) {
                    line(layer, mid - 1, Math.min(y1, y2) - 1, 2, Math.abs(y2 - y1) + 2, argb, layerUp);
                }
                line(layer, mid - 1, y2 - 1, x2 - mid + 1 - 0.01f, 2, argb, layerUp);
            }
        }
    }

    private Box pill(Kit kit, PathNode node, int b, int index, int color) {
        NodeState state = node.state();
        boolean far = state == NodeState.LOCKED || state == NodeState.NEEDS_PARENT || state == NodeState.EXCLUDED;
        int text = kit.c(far ? "text-dim" : "text");
        int background = state == NodeState.TAKEN ? tint(kit, color) : kit.c("surface");
        Box pill = Box.row(Icon.of(IconRef.of(node.icon()), 10).id("icon"),
                        // Long names (mostly Ukrainian) wrap to a second line rather than shrink.
                        Paragraph.of(FontMetrics.plain(node.name())).color(text).scale(0.6f).maxLines(2)
                                .preferredWidth(PILL_W - 18).grow(1).id("name"))
                .id("n" + b + "-" + index).size(PILL_W, PILL_H).padding(0, 3).gap(3).cross(Box.Align.CENTER)
                .background(background).hover(kit.c("surface-hover")).hoverAccent(kit.c("accent"))
                .tooltip(Component.text(FontMetrics.plain(node.name()) + " · " + words(node.lines())))
                .onClick(() -> select(b, index));
        if (b == selectedBranch && index == selectedNode) {
            pill.border(kit.c("accent"), 2);
        } else if (state == NodeState.TAKEN) {
            pill.border(color, 1);
        } else if (state == NodeState.OPEN) {
            pill.border(kit.c("accent"), 1);
        }
        return pill;
    }

    private void select(int branch, int index) {
        selectedBranch = branch;
        selectedNode = index;
    }

    /** The branch's colour laid over the surface, weaker for light colours so the text stays readable. */
    private static int tint(Kit kit, int color) {
        double share = 0.38;
        int mixed = Argb.mix(kit.c("surface"), color, share);
        while (share > 0.1 && Argb.contrast(kit.c("text"), mixed) < 4.5) {
            share -= 0.04;
            mixed = Argb.mix(kit.c("surface"), color, share);
        }
        return mixed;
    }

    /** First colour set in the component, or the fallback. */
    static int color(Component component, int fallback) {
        TextColor color = component.color();
        if (color != null) {
            return 0xFF000000 | color.value();
        }
        for (Component child : component.children()) {
            int found = color(child, 0);
            if (found != 0) {
                return found;
            }
        }
        return fallback;
    }

    /** Places a node at (x, y) inside a stack: a transparent wrapper whose padding is the offset. */
    private static Box at(float x, float y, Node<?> node) {
        return Box.row(node).padding(y, 0, 0, x);
    }

    /** A lit line is drawn above the grey ones, each branch's on a layer of its own: they share the stretch at the root. */
    private static void line(Box layer, float x, float y, float w, float h, int argb, int layerUp) {
        Box bar = Box.row().size(Math.max(1, w), Math.max(1, h)).background(argb);
        layer.add(at(x, y, layerUp > 0 ? bar.layerBoost(layerUp) : bar));
    }

    // ---- above and below it ----

    /** Points, the title and respec on the country's own path; elsewhere the path's pitch and the Choose button. */
    private Box head(UiSession ui, Kit kit, MenuData.PathTree tree) {
        Box head = Box.row().gap(6).height(HEAD_H).cross(Box.Align.CENTER).id("head");
        if (tree.own() != null) {
            own(ui, kit, tree.own(), head);
        } else {
            head.add(Paragraph.of(words(tree.card().description())).color(kit.c("text-muted")).scale(0.8f).maxLines(2)
                    .grow(1).shrink(true).id("pitch"), choose(ui, kit, tree));
        }
        return head;
    }

    private Node<?> choose(UiSession ui, Kit kit, MenuData.PathTree tree) {
        MenuData.PathChoice choice = tree.choice();
        if (choice.lockedKey() != null) {
            return kit.button("choose", c.t("ui-path-choose"), c.t(choice.lockedKey()), null).width(80);
        }
        boolean last = !choice.repeatable();
        Component tip = c.t(!last ? "ui-path-choose-tip" : choice.switching() ? "ui-path-change-free" : "ui-path-choose-final");
        Component body = c.t(choice.switching() ? "ui-path-choose-body-switch" : "ui-path-choose-body",
                "path", FontMetrics.plain(tree.card().name()));
        return kit.primary("choose", c.t("ui-path-choose"), tip,
                () -> ui.confirm(c.t("ui-path-choose"), body, c.t("ui-path-choose-confirm"), last,
                        () -> c.act(ui, "path", "choose", path))).width(80);
    }

    private void own(UiSession ui, Kit kit, MenuData.OwnTree own, Box head) {
        Node<?> points = kit.chip(c.t("ui-tree-points", "left", String.valueOf(own.pointsLeft()),
                "total", String.valueOf(own.points())), kit.c(own.pointsLeft() > 0 ? "accent" : "text-muted")).id("points");
        Node<?> title = own.title() != null
                ? Label.of(c.t("ui-tree-title-held", "title", FontMetrics.plain(own.title()))).color(kit.c("success"))
                        .minScale(0.6f).shrink(true).id("title")
                : kit.muted(c.t("ui-tree-title-goal", "count", String.valueOf(own.titlePicks())))
                        .minScale(0.6f).shrink(true).id("title");
        Component tip;
        Runnable action = null;
        Box price = null;
        if (own.lockedKey() != null) {
            tip = c.t(own.lockedKey());
        } else if (own.respecBlockedKey() != null) {
            tip = c.t(own.respecBlockedKey());
        } else if (own.respecFree()) {
            tip = c.t("ui-tree-respec-free");
            action = () -> ui.confirm(c.t("ui-tree-respec"), c.t("ui-tree-respec-body-free"), c.t("ui-tree-respec"), true,
                    () -> c.act(ui, "path", "respec"));
        } else if (own.respecWait() > 0) {
            tip = c.t("ui-tree-respec-wait", "time", PathsScreen.time(own.respecWait()));
        } else {
            tip = c.t("ui-tree-respec-cost", "cost", own.respecCost());
            action = () -> ui.confirm(c.t("ui-tree-respec"), c.t("ui-tree-respec-body-paid", "cost", own.respecCost()),
                    c.t("ui-tree-respec"), true, () -> c.act(ui, "path", "respec"));
            price = Box.row().gap(4).cross(Box.Align.CENTER).id("price");
            for (int i = 0; i < own.respecItems().size(); i++) {
                price.add(Parts.amount(kit, own.respecItems().get(i)).id("a" + i));
            }
        }
        Node<?> respec = kit.button("respec", c.t("ui-tree-respec"), tip, action).width(70);
        head.add(points, title, Spacer.of(0).grow(1), price, respec);
    }

    /** The strip under the tree: the chosen node or era perk in full, with the node's Pick button. */
    private Node<?> detail(UiSession ui, Kit kit, MenuData.PathTree tree, float width) {
        Box card = kit.card().id("detail").height(DETAILS_H).padding(3, 8);
        if (selectedBranch == PERK) {
            PathTier tier = tree.tiers().get(selectedNode);
            Box name = Box.row(Label.of(c.t("ui-tree-perk", "tier", FontMetrics.plain(tier.name()), "era", FontMetrics.plain(tier.era())))
                    .color(color(tier.name(), kit.c("title"))).minScale(0.7f).shrink(true).id("name")).gap(6).cross(Box.Align.CENTER);
            if (tree.own() != null) {
                name.add(kit.chip(c.t(tier.unlocked() ? "ui-tree-perk-on" : "ui-tree-perk-off"),
                        kit.c(tier.unlocked() ? "success" : "text-muted")).id("state"));
            }
            return card.add(Box.column(name, text(kit, words(tier.lines()), width - 20)).gap(2).id("text"));
        }
        PathBranchRow branch = selectedBranch >= 0 ? tree.branches().get(selectedBranch) : null;
        PathNode node = branch != null ? branch.nodes().get(selectedNode) : tree.root();
        if (node == null) {
            return card.add(kit.muted(c.t("ui-tree-select")));
        }
        Component group = branch != null ? branch.name() : tree.card().name();
        String era = node.column() >= 0 ? FontMetrics.plain(tree.milestones().get(node.column())) : "";
        Component where = c.t("ui-tree-where", "branch", FontMetrics.plain(group), "era", era);
        boolean open = node.state() == NodeState.OPEN;
        Box name = Box.row(Label.of(FontMetrics.plain(node.name())).color(color(group, kit.c("title"))).id("name"),
                kit.muted(where).scale(0.8f).minScale(0.76f).shrink(true).id("where")).gap(6).cross(Box.Align.CENTER);
        Box row = Box.row(Icon.of(IconRef.of(node.icon()), 18).id("icon"),
                        Box.column(name, text(kit, words(node.lines()), width - (node.state() == NodeState.BROWSE ? 48 : 125)))
                                .gap(2).grow(1).shrink(true).id("text"))
                .gap(8).cross(Box.Align.CENTER).id("detail-row");
        if (open && tree.own().lockedKey() == null) {
            String id = node.id();
            String plain = FontMetrics.plain(node.name());
            row.add(kit.primary("pick", c.t("ui-tree-pick"), c.t("ui-tree-pick-tip"),
                    () -> ui.confirm(c.t("ui-tree-pick"), c.t("ui-tree-pick-body", "node", plain), c.t("ui-tree-pick"), false,
                            () -> c.act(ui, "path", "pick", id))).width(70));
        } else if (open) {
            row.add(kit.button("pick", c.t("ui-tree-pick"), c.t(tree.own().lockedKey()), null).width(70));
        } else if (node.state() != NodeState.BROWSE) {
            row.add(Box.column(Paragraph.of(FontMetrics.plain(c.t(chipKey(node.state())))).scale(0.8f).maxLines(2)
                    .preferredWidth(70).color(kit.c(node.state() == NodeState.TAKEN ? "success" : "text-muted")).id("state")).width(70));
        }
        return card.add(row);
    }

    private static Paragraph text(Kit kit, String words, float width) {
        return Paragraph.of(words).color(kit.c("text")).scale(0.8f).maxLines(2).preferredWidth(width).id("lines");
    }

    /** The three perks every country on the path gets as it reaches their eras. */
    private Box perks(Kit kit, MenuData.PathTree tree, float width) {
        int count = Math.min(3, tree.tiers().size());
        float w = (width - 4 * 2) / 3;
        Box row = Box.row().gap(4).height(PERKS_H).id("perks");
        for (int i = 0; i < count; i++) {
            PathTier tier = tree.tiers().get(i);
            int index = i;
            String words = words(tier.lines());
            Component name = c.t("ui-tree-perk", "tier", FontMetrics.plain(tier.name()), "era", FontMetrics.plain(tier.era()));
            Box perk = Box.column(
                            Label.of(name).color(kit.c(tier.unlocked() ? "success" : "text")).scale(0.7f).minScale(0.86f)
                                    .width(w - 8).id("name"),
                            Paragraph.of(words).color(kit.c("text-muted")).scale(0.6f).maxLines(2).preferredWidth(w - 8).id("lines"))
                    .id("perk" + i).size(w, PERKS_H).padding(2, 4).gap(1)
                    .background(kit.c(tier.unlocked() ? "surface-active" : "surface")).hover(kit.c("surface-hover"))
                    .hoverAccent(kit.c("accent")).tooltip(Component.text(words)).onClick(() -> select(PERK, index));
            if (selectedBranch == PERK && selectedNode == i) {
                perk.border(kit.c("accent"), 1);
            }
            row.add(perk);
        }
        return row;
    }

    private static String words(List<Component> lines) {
        StringBuilder words = new StringBuilder();
        for (Component line : lines) {
            words.append(words.isEmpty() ? "" : " ").append(FontMetrics.plain(line));
        }
        return words.toString();
    }

    /** First open node, else the last one taken, else the root. */
    private void selectDefault(MenuData.PathTree tree) {
        select(tree.root() != null ? ROOT : 0, 0);
        if (tree.root() != null && tree.root().state() == NodeState.OPEN) {
            return;
        }
        for (int m = 0; m < tree.milestones().size(); m++) {
            for (int b = 0; b < tree.branches().size(); b++) {
                for (int index = 0; index < tree.branches().get(b).nodes().size(); index++) {
                    if (tree.branches().get(b).nodes().get(index).column() != m) {
                        continue;
                    }
                    NodeState state = tree.branches().get(b).nodes().get(index).state();
                    if (state == NodeState.OPEN || state == NodeState.TAKEN) {
                        select(b, index);
                    }
                    if (state == NodeState.OPEN) {
                        return;
                    }
                }
            }
        }
    }

    private static String chipKey(NodeState state) {
        return switch (state) {
            case TAKEN -> "ui-tree-state-taken";
            case NO_POINTS -> "ui-tree-chip-no-points";
            case NEEDS_PARENT -> "ui-tree-chip-needs";
            case EXCLUDED -> "ui-tree-chip-excluded";
            default -> "ui-tree-chip-locked";
        };
    }

    @Override
    public int refreshTicks() {
        return 20;
    }
}
