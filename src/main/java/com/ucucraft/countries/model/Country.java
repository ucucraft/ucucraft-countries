package com.ucucraft.countries.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;

public final class Country {

    private final UUID id;
    private String name;
    private UUID leader;
    private final Set<UUID> members = new LinkedHashSet<>();
    private final Set<UUID> trusted = new LinkedHashSet<>();
    private final Set<UUID> allies = new LinkedHashSet<>();
    private final Set<UUID> wars = new LinkedHashSet<>();
    private final Set<String> completedCriteria = new LinkedHashSet<>();
    private final Map<String, Long> abilityCooldowns = new LinkedHashMap<>();
    private final Set<String> pathNodes = new LinkedHashSet<>();
    private final Map<UUID, String> allyAccess = new LinkedHashMap<>();
    private final Map<Integer, ItemStack> relics = new java.util.TreeMap<>();
    private final Map<Integer, Long> relicEmptied = new java.util.TreeMap<>();
    private final Map<UUID, Long> pendingWars = new LinkedHashMap<>();
    /** Building id to the sites that count for it, each "world;x;y;z" (or "staff" when approved without a site). */
    private final Map<String, List<String>> buildingSites = new LinkedHashMap<>();
    /** Building id to a check that passed and now waits for staff. */
    private final Map<String, BuildingReview> buildingReviews = new LinkedHashMap<>();
    private int pathRespecFreeUsed = -1;
    private long pathRespecAt;
    private int pathRevision;
    private boolean freePathChoice;
    private int borderStones;
    private double plunder;
    private long movedAt;
    private final Map<UUID, Long> plundered = new LinkedHashMap<>();
    private final Map<UUID, String> ranks = new LinkedHashMap<>();
    private ItemStack flag;
    private int eraIndex;
    private int activeEraMinutes;

    public int getActiveEraMinutes() { return activeEraMinutes; }
    public void setActiveEraMinutes(int minutes) { activeEraMinutes = Math.max(0, minutes); }

    private long eraSince = System.currentTimeMillis();
    private String pathId;
    private long pathSince;
    private long founded;
    private boolean graceEnded;
    private long shieldUntil;

    public Country(UUID id, String name, UUID leader) {
        this.id = id;
        this.name = name;
        this.leader = leader;
        this.members.add(leader);
    }

    public Country(String name, UUID leader) {
        this(UUID.randomUUID(), name, leader);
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

    public String key() {
        return keyOf(name);
    }

    /**
     * Lookup key for a country name: lower case, with the typographic apostrophes ’ and ʼ folded
     * into ', so Подвір'я, Подвір’я and Подвірʼя are one name however it was typed.
     */
    public static String keyOf(String name) {
        return name.toLowerCase(Locale.ROOT).replace('\u2019', '\'').replace('\u02BC', '\'');
    }

    public UUID getLeader() {
        return leader;
    }

    public void setLeader(UUID leader) {
        this.leader = leader;
    }

    public boolean isLeader(UUID uuid) {
        return leader.equals(uuid);
    }

    public Set<UUID> getMembers() {
        return members;
    }

    public boolean isMember(UUID uuid) {
        return members.contains(uuid);
    }

    public void addMember(UUID uuid) {
        members.add(uuid);
    }

    public void removeMember(UUID uuid) {
        members.remove(uuid);
        trusted.remove(uuid);
        ranks.remove(uuid);
    }

    /** Member to rank id; members without an entry hold the lowest rank. */
    public Map<UUID, String> getRanks() {
        return ranks;
    }

    /** Banner shown as the country's flag, or null for none. */
    public ItemStack getFlag() {
        return flag == null ? null : flag.clone();
    }

    public void setFlag(ItemStack flag) {
        this.flag = flag == null ? null : flag.asOne();
    }

    public Set<UUID> getTrusted() {
        return trusted;
    }

    public Set<UUID> getAllies() {
        return allies;
    }

    public boolean isAllied(UUID countryId) {
        return allies.contains(countryId);
    }

    public Set<UUID> getWars() {
        return wars;
    }

    public boolean isAtWar(UUID countryId) {
        return wars.contains(countryId);
    }

    /** A building that passed its check and waits for staff: where it stands, when and who asked. */
    public record BuildingReview(String site, long at, String player) {
    }

    public Map<String, List<String>> getBuildingSites() {
        return buildingSites;
    }

    public List<String> sitesOf(String building) {
        return buildingSites.getOrDefault(building, List.of());
    }

    public Map<String, BuildingReview> getBuildingReviews() {
        return buildingReviews;
    }

    public Set<String> getCompletedCriteria() {
        return completedCriteria;
    }

    public int getEraIndex() {
        return eraIndex;
    }

    public void setEraIndex(int eraIndex) {
        this.eraIndex = eraIndex;
    }

    public long getEraSince() {
        return eraSince;
    }

    public void setEraSince(long eraSince) {
        this.eraSince = eraSince;
    }

    /** Id of the chosen path from paths.yml, or null when none was picked. */
    public String getPathId() {
        return pathId;
    }

    public void setPathId(String pathId) {
        this.pathId = pathId;
    }

    public boolean hasPath() {
        return pathId != null && !pathId.isEmpty();
    }

    public long getPathSince() {
        return pathSince;
    }

    public void setPathSince(long pathSince) {
        this.pathSince = pathSince;
    }

    /** Epoch millis the country was founded; 0 for countries older than the raid rules. */
    public long getFounded() {
        return founded;
    }

    public void setFounded(long founded) {
        this.founded = founded;
    }

    /** True once the country gave up its founding grace by raiding someone. */
    public boolean isGraceEnded() {
        return graceEnded;
    }

    public void setGraceEnded(boolean graceEnded) {
        this.graceEnded = graceEnded;
    }

    /** Epoch millis until which the land stays closed after a raid; 0 for none. */
    public long getShieldUntil() {
        return shieldUntil;
    }

    public void setShieldUntil(long shieldUntil) {
        this.shieldUntil = shieldUntil;
    }

    /** Ally country id to the access level (an AllyAccess id) this country grants its citizens; absent = default. */
    public Map<UUID, String> getAllyAccess() {
        return allyAccess;
    }

    /** Ids of the branch tree nodes the country took, in the order it took them. */
    public Set<String> getPathNodes() {
        return pathNodes;
    }

    /** The paths.yml revision the country's picks belong to. */
    public int getPathRevision() {
        return pathRevision;
    }

    public void setPathRevision(int pathRevision) {
        this.pathRevision = pathRevision;
    }

    /** One free change of path is waiting, given when the trees were reworked. */
    public boolean isFreePathChoice() {
        return freePathChoice;
    }

    public void setFreePathChoice(boolean freePathChoice) {
        this.freePathChoice = freePathChoice;
    }

    /** Era index of the milestone whose free respec was spent; -1 when none was. */
    public int getPathRespecFreeUsed() {
        return pathRespecFreeUsed;
    }

    public void setPathRespecFreeUsed(int eraIndex) {
        this.pathRespecFreeUsed = eraIndex;
    }

    /** Border stones set for good; each raises the chunk limit. */
    /** Share raids and battles have taken off the next era. */
    public double getPlunder() {
        return plunder;
    }

    public void setPlunder(double plunder) {
        this.plunder = Math.max(0, plunder);
    }

    /** Countries robbed lately, to the time robbing them counts again. */
    public Map<UUID, Long> getPlundered() {
        return plundered;
    }

    /** When the homeland was last moved; 0 for never. */
    public long getMovedAt() {
        return movedAt;
    }

    public void setMovedAt(long movedAt) {
        this.movedAt = movedAt;
    }

    public int getBorderStones() {
        return borderStones;
    }

    public void setBorderStones(int borderStones) {
        this.borderStones = Math.max(0, borderStones);
    }

    /** Epoch millis of the last paid respec; 0 for none. */
    public long getPathRespecAt() {
        return pathRespecAt;
    }

    public void setPathRespecAt(long pathRespecAt) {
        this.pathRespecAt = pathRespecAt;
    }

    /** Wars declared on or by this country that start once their notice runs out: other country to start millis. */
    public Map<UUID, Long> getPendingWars() {
        return pendingWars;
    }

    /** Shrine slot (0-based) to the relic set in it, as the item that was placed. */
    public Map<Integer, ItemStack> getRelics() {
        return relics;
    }

    /** Shrine slot to the epoch millis it was last emptied; a slot waits before it takes a new relic. */
    public Map<Integer, Long> getRelicEmptied() {
        return relicEmptied;
    }

    public boolean hasRelics() {
        return !relics.isEmpty();
    }

    /** Ability id to the epoch millis it was last used. */
    public Map<String, Long> getAbilityCooldowns() {
        return abilityCooldowns;
    }

    public String getLeaderName() {
        String leaderName = Bukkit.getOfflinePlayer(leader).getName();
        return leaderName != null ? leaderName : leader.toString();
    }

    public List<String> getMemberNames() {
        List<String> names = new ArrayList<>();
        for (UUID uuid : members) {
            String memberName = Bukkit.getOfflinePlayer(uuid).getName();
            names.add(memberName != null ? memberName : uuid.toString());
        }
        return names;
    }
}
