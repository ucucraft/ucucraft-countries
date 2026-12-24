package com.ucucraft.countries.path;

import java.util.List;

import org.bukkit.Material;

import com.ucucraft.countries.path.buff.PathBuff;

/**
 * One trunk tier, or one node of a branch tree: the era that unlocks it and the buffs it grants.
 * A node also has an id, unique in its path, the nodes it needs (any one of them) and an icon.
 */
public final class PathTier {

    private final String id;
    private final List<String> requires;
    private final String eraId;
    private final int eraIndex;
    private final String display;
    private final List<String> description;
    private final List<PathBuff> buffs;
    private final Material icon;

    public PathTier(String eraId, int eraIndex, String display, List<String> description, List<PathBuff> buffs) {
        this(eraId, eraId, List.of(), eraIndex, display, description, buffs, Material.PAPER);
    }

    public PathTier(String id, String eraId, List<String> requires, int eraIndex, String display,
                    List<String> description, List<PathBuff> buffs, Material icon) {
        this.id = id;
        this.requires = requires;
        this.eraId = eraId;
        this.eraIndex = eraIndex;
        this.display = display;
        this.description = description;
        this.buffs = buffs;
        this.icon = icon;
    }

    /** The node id; a trunk tier's id is its era id. */
    public String getId() {
        return id;
    }

    /** Node ids of which one must be taken first; empty for a branch root and for trunk tiers. */
    public List<String> getRequires() {
        return requires;
    }

    public String getEraId() {
        return eraId;
    }

    public int getEraIndex() {
        return eraIndex;
    }

    public String getDisplay() {
        return display;
    }

    public List<String> getDescription() {
        return description;
    }

    public List<PathBuff> getBuffs() {
        return buffs;
    }

    /** The item drawn on the node in the menu. */
    public Material getIcon() {
        return icon;
    }
}
