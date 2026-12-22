package com.ucucraft.countries.claim;

import com.ucucraft.countries.raid.RaidAction;

/** What a country lets the citizens of one of its allies do on its land. */
public enum AllyAccess {
    /** Nothing beyond walking through. */
    NONE,
    /** Doors, trapdoors, gates, buttons, plates and levers. */
    DOORS,
    /** Doors, and breaking and placing blocks, buckets, item frames and armor stands. */
    BUILD,
    /** Everything a citizen may do, chests included. */
    CONTAINERS;

    public boolean permits(RaidAction action) {
        return switch (action) {
            case DOOR -> this != NONE;
            case CONTAINER, BREAK_CONTAINER -> this == CONTAINERS;
            case BREAK, PLACE, BUCKET, ENTITY -> this == BUILD || this == CONTAINERS;
            case FIRE, EXPLOSION -> false;
        };
    }

    /** The level named in config or a command, or null when there is none of that name. */
    public static AllyAccess parse(String name) {
        if (name == null) {
            return null;
        }
        for (AllyAccess access : values()) {
            if (access.name().equalsIgnoreCase(name.trim())) {
                return access;
            }
        }
        return null;
    }

    /** What the owner lets citizens of that ally do: its own setting for them, else the configured default. */
    public static AllyAccess of(com.ucucraft.countries.model.Country owner, java.util.UUID ally, String fallback) {
        AllyAccess set = parse(owner.getAllyAccess().get(ally));
        if (set != null) {
            return set;
        }
        AllyAccess def = parse(fallback);
        return def != null ? def : BUILD;
    }

    public String id() {
        return name().toLowerCase();
    }
}
