package com.ucucraft.countries.menu.screen;

import java.util.ArrayList;
import java.util.List;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData;
import com.ucucraft.countries.menu.view.MenuData.NodeState;
import com.ucucraft.countries.menu.view.MenuData.PathBranchRow;
import com.ucucraft.countries.menu.view.MenuData.PathNode;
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
 * The country's branch trees, drawn like the class trees in Skills: a column per era, a band per
 * branch, every node a pill with its icon at its own spot, and links in the branch's colour along
 * the way already taken. The bands that don't fit scroll into view with the wheel or W and S.
 * Clicking a node shows it in the strip below, where the leader can take it.
 */
public final class PathTreeScreen extends Screen {

    static final float PILL_W = 66;
    static final float PILL_H = 16;
    static final float HEAD_H = 18;
    static final float ERAS_H = 10;
    static final float DETAILS_H = 44;
    static final float GAP = 5;
    /** Free space under each branch, with a thin line in it. */
    static final float BAND_GAP = 6;
    /** Room one lane of a branch takes at least and at most. */
    static final float LANE_MIN = 20;
    static final float LANE_MAX = 28;

    private final MenuContext c;
    private final Kit.Scroll scroll = new Kit.Scroll();
    private int selectedBranch = -1;
    private int selectedNode = -1;

    public PathTreeScreen(MenuContext context) {
        this.c = context;
    }

    @Override
    public Component title() {
        MenuData.PathTree tree = c.data.tree(c.viewer);
        return tree == null ? c.t("ui-tree-title") : c.t("ui-tree-title-of", "path", FontMetrics.plain(tree.path()));
    }

    @Override
    public Component hints() {
        return c.t("ui-tree-hints");
    }

    @Override
    public Node<?> render(UiSession ui, float width, float height) {
        Kit kit = c.kit;
        MenuData.PathTree tree = c.data.tree(c.viewer);
        if (tree == null || tree.branches().isEmpty()) {
            return Box.column(kit.muted(c.t("ui-tree-none"))).center().id("none");
        }
        int total = tree.branches().size();
        float canvasH = height - HEAD_H - DETAILS_H - 2 * GAP - 8;
        int visible = visible(tree, canvasH);
        if (selectedBranch < 0 || selectedBranch >= total
                || selectedNode >= tree.branches().get(selectedBranch).nodes().size()) {
            selectDefault(tree);
            // Bring the chosen node's branch into view.
            scroll.by(selectedBranch - visible + 1 - scroll.offset(), total, visible);
        }
        int first = scroll.clampTo(total, visible);
        Box canvas = kit.sunken().id("tree").height(canvasH + 8).padding(4, 4, 4, 6)
                .add(Box.row(canvas(kit, tree, first, visible, width - 10 - 3 - 4, canvasH),
                        kit.scrollbar(first, visible, total).height(canvasH).id("bar")).gap(4))
                .onScroll(d -> scroll.by(d, total, visible));
        return Box.column(head(ui, kit, tree), canvas, detail(ui, kit, tree, width)).gap(GAP).id("path-tree");
    }

    @Override
    public void onScroll(UiSession ui, int delta) {
        scrollBy(delta);
    }

    /** W and S step through the branches. */
    @Override
    public void onMove(UiSession ui, int dx, int dy) {
        scrollBy(dy);
    }

    private void scrollBy(int delta) {
        MenuData.PathTree tree = c.data.tree(c.viewer);
        if (tree != null) {
            // The next render clamps this to what fits.
            scroll.by(delta, tree.branches().size(), 1);
        }
    }

    /** First branch in view. */
    int first() {
        return scroll.offset();
    }

    private static int visible(MenuData.PathTree tree, float canvasH) {
        int lanes = tree.branches().stream().mapToInt(PathTreeScreen::lanes).max().orElse(1);
        return Math.clamp((int) ((canvasH - ERAS_H) / (lanes * LANE_MIN)), 1, tree.branches().size());
    }

    /** Most nodes the branch has side by side in one era. */
    private static int lanes(PathBranchRow branch) {
        int most = 1;
        for (PathNode node : branch.nodes()) {
            most = Math.max(most, inColumn(branch, node.column()).size());
        }
        return most;
    }

    // ---- the tree ----

    /** Era names on top, then the bands in view: links first, the pills over them. */
    private Box canvas(Kit kit, MenuData.PathTree tree, int first, int visible, float w, float h) {
        int columns = Math.max(1, tree.milestones().size());
        float step = columns == 1 ? 0 : (w - PILL_W) / (columns - 1);
        int lanes = tree.branches().stream().mapToInt(PathTreeScreen::lanes).max().orElse(1);
        float bandH = Math.min((h - ERAS_H) / visible, lanes * LANE_MAX);
        // START on both axes: each wrapper keeps its own size, so its padding is a plain offset.
        Box layer = Box.stack().id("canvas").size(w, h).main(Box.Align.START).cross(Box.Align.START);
        for (int m = 0; m < tree.milestones().size(); m++) {
            Label era = Label.of(FontMetrics.plain(tree.milestones().get(m)))
                    .color(kit.c(reached(tree, m) ? "accent" : "text-muted")).scale(0.7f).minScale(0.86f)
                    .width(PILL_W).id("era" + m);
            layer.add(at(m * step, 0, era));
        }
        for (int b = first; b < Math.min(tree.branches().size(), first + visible); b++) {
            float top = ERAS_H + (b - first) * bandH;
            if (b > first) {
                layer.add(at(0, Math.round(top - BAND_GAP / 2), Box.row().size(w, 1).background(kit.c("surface"))));
            }
            band(layer, kit, tree.branches().get(b), b, step, top, bandH - BAND_GAP);
        }
        return layer;
    }

    private void band(Box layer, Kit kit, PathBranchRow branch, int b, float step, float top, float bandH) {
        int color = color(branch.name(), kit.c("success"));
        // Links on the way not taken go under the lit ones, so a taken path reads as one line.
        for (boolean lit : new boolean[] {false, true}) {
            for (int i = 0; i < branch.nodes().size(); i++) {
                PathNode node = branch.nodes().get(i);
                for (int p : node.parents()) {
                    PathNode parent = branch.nodes().get(p);
                    boolean on = parent.state() == NodeState.TAKEN && node.state() == NodeState.TAKEN;
                    if (on != lit || parent.column() >= node.column()) {
                        continue;
                    }
                    int argb = on ? color : kit.c("text-dim");
                    float x1 = parent.column() * step + PILL_W;
                    float y1 = y(branch, p, top, bandH) + PILL_H / 2;
                    float x2 = node.column() * step;
                    float y2 = y(branch, i, top, bandH) + PILL_H / 2;
                    float mid = x1 + Math.min(6, (x2 - x1) / 2);
                    line(layer, x1, y1 - 1, mid - x1 + 1, 2, argb, on);
                    if (y1 != y2) {
                        line(layer, mid - 1, Math.min(y1, y2) - 1, 2, Math.abs(y2 - y1) + 2, argb, on);
                    }
                    line(layer, mid - 1, y2 - 1, x2 - mid + 1 - 0.01f, 2, argb, on);
                }
            }
        }
        // The root sits alone in the middle of its column, which leaves room for the branch's name over it.
        layer.add(at(0, top, Label.of(branch.name()).color(color).scale(0.9f).minScale(0.67f)
                .width(PILL_W).id("b-" + branch.id())));
        layer.add(at(0, top + bandH - 7, Label.of(c.t("ui-tree-picks", "count", String.valueOf(branch.picks())))
                .color(kit.c("text-muted")).scale(0.7f).minScale(0.86f).width(PILL_W).id("picks-" + branch.id())));
        for (int i = 0; i < branch.nodes().size(); i++) {
            PathNode node = branch.nodes().get(i);
            layer.add(at(node.column() * step, y(branch, i, top, bandH), pill(kit, node, b, i, color)));
        }
    }

    private Box pill(Kit kit, PathNode node, int b, int index, int color) {
        NodeState state = node.state();
        boolean far = state == NodeState.LOCKED || state == NodeState.NEEDS_PARENT;
        int text = kit.c(far ? "text-dim" : "text");
        int background = state == NodeState.TAKEN ? tint(kit, color) : kit.c("surface");
        Box pill = Box.row(Icon.of(IconRef.of(node.icon()), 11).id("icon"),
                        // Long names (mostly Ukrainian) wrap to a second line rather than shrink.
                        Paragraph.of(FontMetrics.plain(node.name())).color(text).scale(0.6f).maxLines(2)
                                .preferredWidth(PILL_W - 20).grow(1).id("name"))
                .id("n" + b + "-" + index).size(PILL_W, PILL_H).padding(0, 3).gap(3).cross(Box.Align.CENTER)
                .background(background).hover(kit.c("surface-hover")).hoverAccent(kit.c("accent"))
                .tooltip(Component.text(FontMetrics.plain(node.name()) + " · " + words(node)))
                .onClick(() -> {
                    selectedBranch = b;
                    selectedNode = index;
                });
        if (b == selectedBranch && index == selectedNode) {
            pill.border(kit.c("accent"), 2);
        } else if (state == NodeState.TAKEN) {
            pill.border(color, 1);
        } else if (state == NodeState.OPEN) {
            pill.border(kit.c("accent"), 1);
        }
        return pill;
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

    private static float y(PathBranchRow branch, int index, float top, float bandH) {
        List<Integer> here = inColumn(branch, branch.nodes().get(index).column());
        float lane = bandH / here.size();
        return Math.round(top + here.indexOf(index) * lane + (lane - PILL_H) / 2);
    }

    private static List<Integer> inColumn(PathBranchRow branch, int column) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < branch.nodes().size(); i++) {
            if (branch.nodes().get(i).column() == column) {
                out.add(i);
            }
        }
        return out;
    }

    /** Whether the country has reached the era of that column. */
    private static boolean reached(MenuData.PathTree tree, int column) {
        return tree.branches().stream().flatMap(b -> b.nodes().stream())
                .anyMatch(n -> n.column() == column && n.state() != NodeState.LOCKED);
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

    /** A lit line is drawn one layer up, so it covers a grey one where they cross. */
    private static void line(Box layer, float x, float y, float w, float h, int argb, boolean lit) {
        Box bar = Box.row().size(Math.max(1, w), Math.max(1, h)).background(argb);
        layer.add(at(x, y, lit ? bar.layerBoost(1) : bar));
    }

    // ---- above and below it ----

    /** Points, the title and respec. */
    private Box head(UiSession ui, Kit kit, MenuData.PathTree tree) {
        Node<?> points = kit.chip(c.t("ui-tree-points", "left", String.valueOf(tree.pointsLeft()),
                "total", String.valueOf(tree.points())), kit.c(tree.pointsLeft() > 0 ? "accent" : "text-muted")).id("points");
        Node<?> title = tree.title() != null
                ? Label.of(c.t("ui-tree-title-held", "title", FontMetrics.plain(tree.title()))).color(kit.c("success"))
                        .minScale(0.6f).shrink(true).id("title")
                : kit.muted(c.t("ui-tree-title-goal", "count", String.valueOf(tree.titlePicks())))
                        .minScale(0.6f).shrink(true).id("title");
        Component tip;
        Runnable action = null;
        Box price = null;
        if (tree.lockedKey() != null) {
            tip = c.t(tree.lockedKey());
        } else if (tree.respecBlockedKey() != null) {
            tip = c.t(tree.respecBlockedKey());
        } else if (tree.respecFree()) {
            tip = c.t("ui-tree-respec-free");
            action = () -> ui.confirm(c.t("ui-tree-respec"), c.t("ui-tree-respec-body-free"), c.t("ui-tree-respec"), true,
                    () -> c.act(ui, "path", "respec"));
        } else if (tree.respecWait() > 0) {
            tip = c.t("ui-tree-respec-wait", "time", PathsScreen.time(tree.respecWait()));
        } else {
            tip = c.t("ui-tree-respec-cost", "cost", tree.respecCost());
            action = () -> ui.confirm(c.t("ui-tree-respec"), c.t("ui-tree-respec-body-paid", "cost", tree.respecCost()),
                    c.t("ui-tree-respec"), true, () -> c.act(ui, "path", "respec"));
            price = Box.row().gap(4).cross(Box.Align.CENTER).id("price");
            for (int i = 0; i < tree.respecItems().size(); i++) {
                price.add(Parts.amount(kit, tree.respecItems().get(i)).id("a" + i));
            }
        }
        Node<?> respec = kit.button("respec", c.t("ui-tree-respec"), tip, action).width(70);
        return Box.row(points, title, Spacer.of(0).grow(1), price, respec).gap(6).height(HEAD_H).cross(Box.Align.CENTER).id("head");
    }

    /** The strip under the tree: the chosen node in full, with its Pick button. */
    private Node<?> detail(UiSession ui, Kit kit, MenuData.PathTree tree, float width) {
        PathBranchRow branch = tree.branches().get(selectedBranch);
        Box card = kit.card().id("detail").height(DETAILS_H).padding(5, 8);
        if (selectedNode < 0 || selectedNode >= branch.nodes().size()) {
            return card.add(kit.muted(c.t("ui-tree-select")));
        }
        PathNode node = branch.nodes().get(selectedNode);
        String era = node.column() < tree.milestones().size() ? FontMetrics.plain(tree.milestones().get(node.column())) : "";
        Component where = node.needs() == null
                ? c.t("ui-tree-where", "branch", FontMetrics.plain(branch.name()), "era", era)
                : c.t("ui-tree-where-after", "branch", FontMetrics.plain(branch.name()), "era", era,
                        "parents", FontMetrics.plain(node.needs()));
        boolean open = node.state() == NodeState.OPEN;
        Box name = Box.row(Label.of(FontMetrics.plain(node.name())).color(color(branch.name(), kit.c("title")))
                .minScale(0.7f).shrink(true).id("name")).gap(6).cross(Box.Align.CENTER);
        if (!open) {
            name.add(kit.chip(c.t(chipKey(node.state())), kit.c(node.state() == NodeState.TAKEN ? "success" : "text-muted"))
                    .id("state"));
        }
        Box row = Box.row(Icon.of(IconRef.of(node.icon()), 20).id("icon"),
                        Box.column(name, kit.muted(where).scale(0.8f).minScale(0.76f).id("where"),
                                Paragraph.of(words(node)).color(kit.c("text")).scale(0.8f).maxLines(2)
                                        .preferredWidth(width - (open ? 130 : 50)).id("lines"))
                                .gap(2).grow(1).shrink(true).id("text"))
                .gap(8).cross(Box.Align.CENTER).id("detail-row");
        if (open && tree.lockedKey() == null) {
            String id = node.id();
            String plain = FontMetrics.plain(node.name());
            row.add(kit.primary("pick", c.t("ui-tree-pick"), c.t("ui-tree-pick-tip"),
                    () -> ui.confirm(c.t("ui-tree-pick"), c.t("ui-tree-pick-body", "node", plain), c.t("ui-tree-pick"), false,
                            () -> c.act(ui, "path", "pick", id))).width(70));
        } else if (open) {
            row.add(kit.button("pick", c.t("ui-tree-pick"), c.t(tree.lockedKey()), null).width(70));
        }
        return card.add(row);
    }

    private static String words(PathNode node) {
        StringBuilder words = new StringBuilder();
        for (Component line : node.lines()) {
            words.append(words.isEmpty() ? "" : " ").append(FontMetrics.plain(line));
        }
        return words.toString();
    }

    /** First open node, else the last one taken, else the first root. */
    private void selectDefault(MenuData.PathTree tree) {
        selectedBranch = 0;
        selectedNode = tree.branches().getFirst().nodes().isEmpty() ? -1 : 0;
        int taken = -1;
        int takenBranch = -1;
        for (int m = 0; m < tree.milestones().size(); m++) {
            for (int b = 0; b < tree.branches().size(); b++) {
                for (int index : inColumn(tree.branches().get(b), m)) {
                    NodeState state = tree.branches().get(b).nodes().get(index).state();
                    if (state == NodeState.OPEN) {
                        selectedBranch = b;
                        selectedNode = index;
                        return;
                    }
                    if (state == NodeState.TAKEN) {
                        taken = index;
                        takenBranch = b;
                    }
                }
            }
        }
        if (taken >= 0) {
            selectedBranch = takenBranch;
            selectedNode = taken;
        }
    }

    private static String chipKey(NodeState state) {
        return switch (state) {
            case TAKEN -> "ui-tree-state-taken";
            case NO_POINTS -> "ui-tree-chip-no-points";
            case NEEDS_PARENT -> "ui-tree-chip-needs";
            default -> "ui-tree-chip-locked";
        };
    }

    @Override
    public int refreshTicks() {
        return 20;
    }
}
