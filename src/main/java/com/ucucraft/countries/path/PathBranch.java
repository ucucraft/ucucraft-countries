package com.ucucraft.countries.path;

import java.util.List;

/**
 * One specialisation of a path's tree. Its nodes each sit at an era (the tree's column) and need one
 * of the nodes they list in requires, which may be the path's root.
 */
public record PathBranch(String id, String display, List<String> description, List<PathTier> nodes) {

    /** The node with that id, or null. */
    public PathTier node(String id) {
        for (PathTier node : nodes) {
            if (node.getId().equalsIgnoreCase(id)) {
                return node;
            }
        }
        return null;
    }
}
