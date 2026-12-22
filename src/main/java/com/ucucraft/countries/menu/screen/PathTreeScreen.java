package com.ucucraft.countries.menu.screen;

import java.util.ArrayList;
import java.util.List;

import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData;
import com.ucucraft.countries.menu.view.MenuData.NodeState;
import com.ucucraft.countries.menu.view.MenuData.PathBranchRow;
import com.ucucraft.countries.menu.view.MenuData.PathNode;
import com.ucucraft.ui.core.Box;
import com.ucucraft.ui.core.FontMetrics;
import com.ucucraft.ui.core.Label;
import com.ucucraft.ui.core.Node;
import com.ucucraft.ui.core.Paragraph;
import com.ucucraft.ui.session.Kit;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;

/**
 * The country's branch trees, read left to right: a column per era row, a band per branch. Each
 * branch starts at its root, forks into routes and joins again at its capstone; lines show which
 * node needs which. Clicking a node shows it in full below, where the leader can take it. The bottom
 * row holds the points, the title and respec.
 */
public final class PathTreeScreen extends Screen {

    static final float LABEL_W = 58;
    static final float LANE_H = 12;
    static final float LANE_GAP = 2;
    static final float BAND_H = 2 * LANE_H + LANE_GAP;
    static final float LINK_W = 8;

    private final MenuContext c;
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
    public Node<?> render(UiSession ui, float width, float height) {
        Kit kit = c.kit;
        MenuData.PathTree tree = c.data.tree(c.viewer);
        if (tree == null) {
            return Box.column(kit.muted(c.t("ui-tree-none"))).center().id("none");
        }
        int columns = Math.max(1, tree.milestones().size());
        if (selectedBranch < 0 || selectedBranch >= tree.branches().size()
                || selectedNode >= tree.branches().get(selectedBranch).nodes().size()) {
            selectDefault(tree);
        }
        float cellW = (width - LABEL_W - (columns - 1) * LINK_W) / columns;

        Box header = Box.row().id("milestones").height(10);
        header.add(Box.row().width(LABEL_W).id("corner"));
        for (int m = 0; m < tree.milestones().size(); m++) {
            if (m > 0) {
                header.add(Box.row().width(LINK_W).id("hl" + m));
            }
            header.add(kit.muted(FontMetrics.plain(tree.milestones().get(m))).minScale(0.6f).width(cellW).id("m" + m));
        }
        Box grid = Box.column(header).gap(4).id("grid");
        for (int b = 0; b < tree.branches().size(); b++) {
            grid.add(band(kit, tree.branches().get(b), b, columns, cellW));
        }
        return Box.column(grid, detail(ui, kit, tree), bottom(ui, kit, tree)).gap(6).id("tree");
    }

    /** One branch: its label, then its nodes column by column with the links between them. */
    private Node<?> band(Kit kit, PathBranchRow branch, int b, int columns, float cellW) {
        Box row = Box.row().id("b-" + branch.id()).height(BAND_H);
        row.add(Box.column(Label.of(branch.name()).minScale(0.6f).id("name"),
                        kit.dim(c.raw("ui-tree-picks", "count", String.valueOf(branch.picks()))).id("picks"))
                .width(LABEL_W).gap(1).main(Box.Align.CENTER).id("label"));
        for (int m = 0; m < columns; m++) {
            if (m > 0) {
                row.add(links(kit, branch, m).id("l" + m));
            }
            Box column = Box.column().width(cellW).height(BAND_H).gap(LANE_GAP).id("c" + m);
            List<Integer> here = inColumn(branch, m);
            if (here.size() == 1) {
                column.main(Box.Align.CENTER);
            }
            for (int index : here) {
                column.add(cell(kit, branch.nodes().get(index), b, index, cellW, laneHeight(here.size())));
            }
            row.add(column);
        }
        return row;
    }

    /** The lines from column m - 1 into column m: muted first, then the live ones on top. */
    private Box links(Kit kit, PathBranchRow branch, int m) {
        Box stack = Box.stack().width(LINK_W).height(BAND_H);
        List<Integer> before = inColumn(branch, m - 1);
        List<Integer> here = inColumn(branch, m);
        for (int pass = 0; pass < 2; pass++) {
            for (int child : here) {
                PathNode node = branch.nodes().get(child);
                for (int parent : node.parents()) {
                    int lane = before.indexOf(parent);
                    if (lane < 0) {
                        continue;
                    }
                    boolean live = branch.nodes().get(parent).state() == NodeState.TAKEN;
                    if (live != (pass == 1)) {
                        continue;
                    }
                    String color = !live ? "text-dim"
                            : node.state() == NodeState.TAKEN ? "success"
                            : node.state() == NodeState.OPEN ? "accent" : "text-muted";
                    float y1 = center(lane, before.size());
                    float y2 = center(here.indexOf(child), here.size());
                    int argb = kit.c(color);
                    float mid = LINK_W / 2;
                    stack.add(segment(0, y1, mid, 1, argb));
                    stack.add(segment(mid, Math.min(y1, y2), 1, Math.abs(y2 - y1) + 1, argb));
                    stack.add(segment(mid, y2, LINK_W - mid, 1, argb));
                }
            }
        }
        return stack;
    }

    private static Box segment(float x, float y, float w, float h, int argb) {
        return Box.row(Box.row().size(w, h).background(argb)).padding(y, 0, 0, x);
    }

    private static float laneHeight(int lanes) {
        return lanes <= 1 ? LANE_H : (BAND_H - (lanes - 1) * LANE_GAP) / lanes;
    }

    /** Vertical middle of the lane-th of lanes nodes in a column. */
    private static float center(int lane, int lanes) {
        float h = laneHeight(lanes);
        float top = lanes <= 1 ? (BAND_H - h) / 2 : lane * (h + LANE_GAP);
        return (float) Math.floor(top + h / 2);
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

    private Node<?> cell(Kit kit, PathNode node, int b, int index, float cellW, float h) {
        boolean selected = b == selectedBranch && index == selectedNode;
        String background = switch (node.state()) {
            case TAKEN -> "surface-active";
            case OPEN -> "surface-hover";
            default -> "surface";
        };
        String text = switch (node.state()) {
            case TAKEN -> "success";
            case OPEN -> "title";
            case NO_POINTS -> "text";
            case NEEDS_PARENT, LOCKED -> "text-muted";
        };
        Box cell = Box.column(Label.of(FontMetrics.plain(node.name())).color(kit.c(text)).minScale(0.6f).id("name"))
                .width(cellW).height(h).padding(1, 2, 1, 2).main(Box.Align.CENTER).id("n" + b + "-" + index)
                .background(kit.c(background))
                .hover(kit.c("surface-hover")).hoverAccent(kit.c("accent"))
                .tooltip(c.t(stateKey(node.state())))
                .onClick(() -> {
                    selectedBranch = b;
                    selectedNode = index;
                });
        if (selected) {
            cell.border(kit.c("accent"), 1);
        }
        return cell;
    }

    private Node<?> detail(UiSession ui, Kit kit, MenuData.PathTree tree) {
        PathBranchRow branch = tree.branches().get(selectedBranch);
        Box card = kit.card().id("detail").height(44);
        if (selectedNode < 0 || selectedNode >= branch.nodes().size()) {
            return card.add(kit.muted(c.t("ui-tree-select")));
        }
        PathNode node = branch.nodes().get(selectedNode);
        StringBuilder lines = new StringBuilder();
        for (Component line : node.lines()) {
            lines.append(lines.isEmpty() ? "" : " ").append(FontMetrics.plain(line));
        }
        String era = node.column() < tree.milestones().size() ? FontMetrics.plain(tree.milestones().get(node.column())) : "";
        Component where = node.needs() == null
                ? c.t("ui-tree-where", "branch", FontMetrics.plain(branch.name()), "era", era)
                : c.t("ui-tree-where-after", "branch", FontMetrics.plain(branch.name()), "era", era,
                        "parents", FontMetrics.plain(node.needs()));
        Node<?> action;
        if (node.state() == NodeState.OPEN && tree.lockedKey() == null) {
            String id = node.id();
            String name = FontMetrics.plain(node.name());
            action = kit.primary("pick", c.t("ui-tree-pick"), c.t("ui-tree-pick-tip"),
                    () -> ui.confirm(c.t("ui-tree-pick"), c.t("ui-tree-pick-body", "node", name), c.t("ui-tree-pick"), false,
                            () -> c.act(ui, "path", "pick", id))).width(90);
        } else if (node.state() == NodeState.OPEN) {
            action = kit.button("pick", c.t("ui-tree-pick"), c.t(tree.lockedKey()), null).width(90);
        } else {
            int color = kit.c(node.state() == NodeState.TAKEN ? "success" : "text-muted");
            action = kit.chip(c.t(chipKey(node.state())), color).id("state");
        }
        return card.add(Box.row(
                        Box.column(Label.of(node.name()).color(kit.c("title")).id("name"),
                                kit.muted(where).id("where"),
                                Paragraph.of(lines.toString()).color(kit.c("text")).maxLines(2).id("lines"))
                                .gap(2).grow(1).id("text"),
                        action)
                .gap(6).cross(Box.Align.CENTER).id("detail-row"));
    }

    private Node<?> bottom(UiSession ui, Kit kit, MenuData.PathTree tree) {
        Node<?> points = Label.of(c.t("ui-tree-points", "left", String.valueOf(tree.pointsLeft()),
                        "total", String.valueOf(tree.points())))
                .color(kit.c(tree.pointsLeft() > 0 ? "accent" : "text-muted")).minScale(0.7f).id("points");
        Node<?> title = tree.title() != null
                ? Label.of(c.t("ui-tree-title-held", "title", FontMetrics.plain(tree.title()))).color(kit.c("success")).minScale(0.7f).id("title")
                : kit.muted(c.t("ui-tree-title-goal", "count", String.valueOf(tree.titlePicks()))).minScale(0.7f).id("title");
        Component tip;
        Runnable action = null;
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
        }
        Node<?> respec = kit.button("respec", c.t("ui-tree-respec"), tip, action).width(90);
        return Box.row(Box.row(points, title).gap(10).grow(1).cross(Box.Align.CENTER).id("title-box"), respec)
                .gap(6).cross(Box.Align.CENTER).id("bottom");
    }

    /** First open node, else the last one taken, else the first root. */
    private void selectDefault(MenuData.PathTree tree) {
        selectedBranch = 0;
        selectedNode = tree.branches().isEmpty() || tree.branches().getFirst().nodes().isEmpty() ? -1 : 0;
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

    private static String stateKey(NodeState state) {
        return switch (state) {
            case TAKEN -> "ui-tree-state-taken";
            case OPEN -> "ui-tree-state-open";
            case NO_POINTS -> "ui-tree-state-no-points";
            case NEEDS_PARENT -> "ui-tree-state-needs";
            case LOCKED -> "ui-tree-state-locked";
        };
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
