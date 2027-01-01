package com.ucucraft.countries.path;

import java.util.ArrayList;
import java.util.List;

public final class Path {

    private final String id;
    private final String display;
    private final List<String> description;
    private final List<PathTier> tiers;
    private final PathTier root;
    private final List<PathBranch> branches;

    public Path(String id, String display, List<String> description, List<PathTier> tiers) {
        this(id, display, description, tiers, null, List.of());
    }

    public Path(String id, String display, List<String> description, List<PathTier> tiers,
                PathTier root, List<PathBranch> branches) {
        this.id = id;
        this.display = display;
        this.description = description;
        this.tiers = tiers;
        this.root = root;
        this.branches = branches;
    }

    public String getId() {
        return id;
    }

    public String getDisplay() {
        return display;
    }

    public List<String> getDescription() {
        return description;
    }

    /** The node the whole tree grows from; null when every branch has a root of its own. */
    public PathTier getRoot() {
        return root;
    }

    /** The root, then every branch's nodes in file order. */
    public List<PathTier> nodes() {
        List<PathTier> nodes = new ArrayList<>();
        if (root != null) {
            nodes.add(root);
        }
        for (PathBranch branch : branches) {
            nodes.addAll(branch.nodes());
        }
        return nodes;
    }

    /** Branches in file order; empty for a path that is a single line of tiers. */
    public List<PathBranch> getBranches() {
        return branches;
    }

    public PathBranch branch(String id) {
        for (PathBranch branch : branches) {
            if (branch.id().equalsIgnoreCase(id)) {
                return branch;
            }
        }
        return null;
    }

    /** The node with that id, the root included, or null. */
    public PathTier node(String id) {
        for (PathTier node : nodes()) {
            if (node.getId().equalsIgnoreCase(id)) {
                return node;
            }
        }
        return null;
    }

    /** The branch a node belongs to; null for the root. */
    public PathBranch branchOf(String nodeId) {
        for (PathBranch branch : branches) {
            if (branch.node(nodeId) != null) {
                return branch;
            }
        }
        return null;
    }

    /** The trunk: tiers every country on the path gets, ordered by the era that unlocks them. */
    public List<PathTier> getTiers() {
        return tiers;
    }
}
