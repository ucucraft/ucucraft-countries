package com.ucucraft.countries.path;

import java.util.List;

/**
 * One direction of a path. It has a node per milestone era; at each milestone the country picks a
 * node from one of the path's branches. The node at the last milestone is the capstone.
 */
public record PathBranch(String id, String display, List<String> description, List<PathTier> nodes) {

    /** The node at that milestone era, or null when this branch has none there. */
    public PathTier node(String eraId) {
        for (PathTier node : nodes) {
            if (node.getEraId().equalsIgnoreCase(eraId)) {
                return node;
            }
        }
        return null;
    }
}
