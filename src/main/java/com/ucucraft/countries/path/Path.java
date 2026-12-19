package com.ucucraft.countries.path;

import java.util.List;

public final class Path {

    private final String id;
    private final String display;
    private final List<String> description;
    private final List<PathTier> tiers;
    private final List<PathBranch> branches;

    public Path(String id, String display, List<String> description, List<PathTier> tiers) {
        this(id, display, description, tiers, List.of());
    }

    public Path(String id, String display, List<String> description, List<PathTier> tiers,
                List<PathBranch> branches) {
        this.id = id;
        this.display = display;
        this.description = description;
        this.tiers = tiers;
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

    /** The trunk: tiers every country on the path gets, ordered by the era that unlocks them. */
    public List<PathTier> getTiers() {
        return tiers;
    }
}
