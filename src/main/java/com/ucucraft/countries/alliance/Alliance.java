package com.ucucraft.countries.alliance;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** A named group of allied countries. Every member is allied with every other; the group may hold common land. */
public final class Alliance {

    private final UUID id;
    private String name;
    private UUID founder;
    private final Set<UUID> members = new LinkedHashSet<>();
    private long created;

    public Alliance(UUID id, String name, UUID founder, long created) {
        this.id = id;
        this.name = name;
        this.founder = founder;
        this.created = created;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    /** The country that founded the alliance; it alone may disband it or remove members. */
    public UUID getFounder() {
        return founder;
    }

    public void setFounder(UUID founder) {
        this.founder = founder;
    }

    /** Member country ids, founder first. */
    public Set<UUID> getMembers() {
        return members;
    }

    public boolean isMember(UUID country) {
        return country != null && members.contains(country);
    }

    public long getCreated() {
        return created;
    }

    /** Lower-case name used to look the alliance up, with the three apostrophes treated as one. */
    public String key() {
        return key(name);
    }

    public static String key(String name) {
        return com.ucucraft.countries.model.Country.keyOf(name.trim());
    }
}
