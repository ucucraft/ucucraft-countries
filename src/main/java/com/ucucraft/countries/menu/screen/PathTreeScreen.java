package com.ucucraft.countries.menu.screen;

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
 * The country's branch tree: a column per milestone, a row per branch. Clicking a node shows it in
 * full below the grid, where the leader can pick it. The bottom row holds the title and respec.
 */
public final class PathTreeScreen extends Screen {

    static final float LABEL_W = 62;
    static final float ROW_H = 20;

    private final MenuContext c;
    private int selectedBranch = -1;
    private int selectedMilestone = -1;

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
        int columns = tree.milestones().size();
        if (selectedBranch < 0 || selectedBranch >= tree.branches().size()) {
            selectDefault(tree);
        }
        float cellW = (width - LABEL_W - 3 * columns) / Math.max(1, columns);

        Box header = Box.row().gap(3).id("milestones").height(10);
        header.add(Box.row().width(LABEL_W).id("corner"));
        for (int m = 0; m < columns; m++) {
            header.add(kit.muted(FontMetrics.plain(tree.milestones().get(m))).minScale(0.7f).width(cellW).id("m" + m));
        }
        Box grid = Box.column(header).gap(3).id("grid");
        for (int b = 0; b < tree.branches().size(); b++) {
            PathBranchRow branch = tree.branches().get(b);
            Box row = Box.row().gap(3).id("b-" + branch.id()).height(ROW_H);
            row.add(Box.column(Label.of(branch.name()).minScale(0.7f).id("name"),
                            kit.dim(c.raw("ui-tree-picks", "count", String.valueOf(branch.picks()))).id("picks"))
                    .width(LABEL_W).gap(1).id("label"));
            for (int m = 0; m < columns; m++) {
                PathNode node = m < branch.nodes().size() ? branch.nodes().get(m) : null;
                row.add(cell(kit, node, b, m, cellW));
            }
            grid.add(row);
        }

        return Box.column(grid, detail(ui, kit, tree), bottom(ui, kit, tree)).gap(6).id("tree");
    }

    private Node<?> cell(Kit kit, PathNode node, int b, int m, float cellW) {
        if (node == null) {
            return Box.row().width(cellW).id("n" + b + m);
        }
        boolean selected = b == selectedBranch && m == selectedMilestone;
        String background = switch (node.state()) {
            case TAKEN -> "surface-active";
            case OPEN -> "surface-hover";
            default -> "surface";
        };
        String text = switch (node.state()) {
            case TAKEN -> "success";
            case OPEN -> "title";
            case PASSED, LOCKED, CAPSTONE_LOCKED -> "text-muted";
        };
        Box cell = Box.column(Label.of(FontMetrics.plain(node.name())).color(kit.c(text)).minScale(0.7f).id("name"))
                .width(cellW).padding(3).id("n" + b + m).background(kit.c(background))
                .hover(kit.c("surface-hover")).hoverAccent(kit.c("accent"))
                .tooltip(c.t(stateKey(node.state())))
                .onClick(() -> {
                    selectedBranch = b;
                    selectedMilestone = m;
                });
        if (selected) {
            cell.border(kit.c("accent"), 1);
        }
        return cell;
    }

    private Node<?> detail(UiSession ui, Kit kit, MenuData.PathTree tree) {
        PathBranchRow branch = tree.branches().get(selectedBranch);
        PathNode node = selectedMilestone < branch.nodes().size() ? branch.nodes().get(selectedMilestone) : null;
        Box card = kit.card().id("detail").height(44);
        if (node == null) {
            return card.add(kit.muted(c.t("ui-tree-select")));
        }
        StringBuilder lines = new StringBuilder();
        for (Component line : node.lines()) {
            lines.append(lines.isEmpty() ? "" : " ").append(FontMetrics.plain(line));
        }
        Component where = c.t("ui-tree-where", "branch", FontMetrics.plain(branch.name()),
                "era", FontMetrics.plain(tree.milestones().get(selectedMilestone)));
        Node<?> action;
        if (node.state() == NodeState.OPEN && tree.lockedKey() == null) {
            String era = node.era();
            String name = FontMetrics.plain(node.name());
            action = kit.primary("pick", c.t("ui-tree-pick"), c.t("ui-tree-pick-tip"),
                    () -> ui.confirm(c.t("ui-tree-pick"), c.t("ui-tree-pick-body", "node", name), c.t("ui-tree-pick"), false,
                            () -> c.act(ui, "path", "pick", era, branch.id()))).width(90);
        } else if (node.state() == NodeState.OPEN) {
            action = kit.button("pick", c.t("ui-tree-pick"), c.t(tree.lockedKey()), null).width(90);
        } else {
            int color = kit.c(node.state() == NodeState.TAKEN ? "success" : "text-muted");
            action = kit.chip(c.t(node.state() == NodeState.CAPSTONE_LOCKED ? "ui-tree-state-capstone-short"
                    : stateKey(node.state()), "count", String.valueOf(tree.capstoneRequires())), color).id("state");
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
        Node<?> title = tree.title() != null
                ? Label.of(c.t("ui-tree-title-held", "title", FontMetrics.plain(tree.title()))).color(kit.c("success")).id("title")
                : kit.muted(c.t("ui-tree-title-none")).id("title");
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
        return Box.row(Box.row(title).grow(1).id("title-box"), respec).gap(6).cross(Box.Align.CENTER).id("bottom");
    }

    /** First open node, else the latest taken one. */
    private void selectDefault(MenuData.PathTree tree) {
        selectedBranch = 0;
        selectedMilestone = 0;
        for (int m = 0; m < tree.milestones().size(); m++) {
            for (int b = 0; b < tree.branches().size(); b++) {
                PathBranchRow row = tree.branches().get(b);
                PathNode node = m < row.nodes().size() ? row.nodes().get(m) : null;
                if (node == null) {
                    continue;
                }
                if (node.state() == NodeState.OPEN) {
                    selectedBranch = b;
                    selectedMilestone = m;
                    return;
                }
                if (node.state() == NodeState.TAKEN) {
                    selectedBranch = b;
                    selectedMilestone = m;
                }
            }
        }
    }

    private static String stateKey(NodeState state) {
        return switch (state) {
            case TAKEN -> "ui-tree-state-taken";
            case OPEN -> "ui-tree-state-open";
            case PASSED -> "ui-tree-state-passed";
            case LOCKED -> "ui-tree-state-locked";
            case CAPSTONE_LOCKED -> "ui-tree-state-capstone";
        };
    }

    @Override
    public int refreshTicks() {
        return 20;
    }
}
