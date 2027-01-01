package com.ucucraft.countries.menu.view;

import java.util.List;
import java.util.UUID;

import com.ucucraft.ui.core.IconRef;

import net.kyori.adventure.text.Component;

/**
 * Everything the country screens read, as plain records. The live implementation reads the
 * plugin's managers; tests use fixtures, which is how every screen is checked for visual bugs
 * without a server.
 */
public interface MenuData {

    enum Relation { OWN, ALLY, WAR, NEUTRAL, NONE }

    enum Tile { OWN, CLAIMABLE, ALLY, ENEMY, FOREIGN, WILD, CLOSED }

    /**
     * A country as a card.
     *
     * @param limit chunk allowance; -1 when unlimited
     * @param path  chosen path's display name, or null
     */
    record CountryCard(UUID id, String name, IconRef flag, Relation relation, int members, int online, int chunks,
                       int limit, String leader, Component era, IconRef eraIcon, Component path) {
    }

    /** The viewer and what they may do. country is null for a wanderer. */
    record Me(UUID id, String name, CountryCard country, String rank, boolean leader, boolean canInvite,
              boolean canClaim, boolean canWithdraw, int invitations, int offers, boolean holdingBanner,
              boolean erasEnabled, boolean pathsEnabled) {
    }

    record Member(UUID id, String name, IconRef head, String rank, int rankIndex, boolean online,
                  boolean withdraw, boolean trusted, boolean leader) {
    }

    /** What the viewer may do to a fellow citizen; null ranks mean not allowed. */
    record MemberActions(String promoteTo, String demoteTo, boolean canTrust, boolean canKick, String transferRank) {
    }

    /** Relations between the viewer's country and another, and who may change them. */
    record Foreign(boolean leader, boolean allied, boolean atWar, boolean allyOffered, boolean peaceOffered,
                   String inviter, List<String> allies, List<String> wars) {
    }

    record Offer(UUID from, String name, boolean alliance) {
    }

    record Invitation(UUID country, String countryName, String inviter) {
    }

    /**
     * The land around the viewer.
     *
     * @param limit allowance; -1 when unlimited
     * @param reach how many chunks from the player claims may be made
     */
    record Land(String world, int x, int z, double blockX, double blockZ, float yaw, int used, int limit, int reach,
                boolean manager, boolean closedWorld, boolean hasCountry) {
    }

    /** A patch of the viewer's country's land in the viewer's world: its middle chunk and size. */
    record LandCluster(int x, int z, int chunks) {
    }

    record Chunk(int x, int z, Tile tile, String owner, UUID ownerId) {
    }

    record EraStep(Component name, IconRef icon, boolean reached, boolean current) {
    }

    enum EraState { PAST, CURRENT, NEXT, FUTURE }

    /** An item, ship or perk an era brings; recipe is how to craft it, or null when it has none. */
    record EraUnlock(IconRef icon, Component name, Recipe recipe) {
        public EraUnlock(IconRef icon, Component name) {
            this(icon, name, null);
        }
    }

    /**
     * How an era's item is made.
     *
     * @param slots for CRAFTING the nine cells of the grid row by row, for SMITHING the template,
     *              base and addition; null marks an empty cell
     * @param count how many one craft makes
     */
    record Recipe(Kind kind, List<EraUnlock> slots, int count) {
        public enum Kind { CRAFTING, SMITHING }
    }

    /**
     * One era in full: what reaching it takes and what it brings.
     *
     * @param requirements met for past eras, live progress for the next one, the bare goals beyond
     * @param caps         how much of each metal the vault may hold in reserve
     * @param perks        other things the era changes: land allowance, path tiers
     */
    record EraDetail(int index, int count, Component name, IconRef icon, EraState state, List<Requirement> requirements,
                     List<EraUnlock> items, List<EraUnlock> ships, List<ItemAmount> caps, List<Component> perks) {
    }

    /** An item and a number that goes with it: a cap, a price. */
    record ItemAmount(IconRef icon, Component name, int amount) {
    }

    /**
     * An item the vault must hold for an era.
     *
     * @param have how many are there already, no more than need; -1 when the era isn't the next one
     */
    record ItemNeed(IconRef icon, Component name, int have, int need) {

        public boolean tracked() {
            return have >= 0;
        }

        public boolean met() {
            return have >= need;
        }
    }

    /**
     * One thing an era asks for.
     *
     * @param text     the whole requirement in words
     * @param items    the items it takes, drawn as icons in place of the words; empty for the rest
     * @param choice   whether any one of the items is enough
     * @param building the building it asks for, or null
     */
    record Requirement(Component text, double fraction, boolean met, List<ItemNeed> items, boolean choice,
                       Building building) {
        public Requirement(Component text, double fraction, boolean met) {
            this(text, fraction, met, List.of(), false, null);
        }
    }

    enum PartKind { FLOOR, STONE, BLOCKS }

    /**
     * One thing a building's room must have.
     *
     * @param need    floor tiles, percent of stone, or how many blocks
     * @param accepts the blocks that count, one or many; empty for floor tiles
     */
    record BuildingPart(PartKind kind, IconRef icon, Component name, int need, List<EraUnlock> accepts) {
    }

    /**
     * A building an era asks for and what its room must have.
     *
     * @param counted   how many the country has already, of count
     * @param staff     whether staff look at it before it counts
     * @param waiting   whether one waits for staff now
     * @param maxVolume the most air a room may hold before it counts as open
     */
    record Building(String id, Component name, IconRef icon, int counted, int count, boolean staff, boolean waiting,
                    int maxVolume, List<BuildingPart> parts) {
    }

    /**
     * Era progress of the viewer's country.
     *
     * @param next    null when the last era is reached
     * @param unlocks what the next era lets the country craft and use, without recipes
     */
    record EraView(List<EraStep> ladder, Component current, IconRef currentIcon, String since, Component next,
                   IconRef nextIcon, double readiness, List<Requirement> requirements, List<EraUnlock> unlocks,
                   boolean leader, boolean ready, boolean building) {
    }

    /**
     * The viewer's country's raid standing and the breach charges the viewer may still use.
     *
     * @param state    open, closed, grace or shield
     * @param timeLeft grace or shield left, formatted; null in the other states
     * @param restore  blocks waiting to be put back; -1 when restore is off
     * @param rating   the country's rating, or -1 when ratings are off
     * @param litCap   charges a player may light a day; 0 for no cap, likewise craftCap and perRaid
     * @param reset    time until the day's counts start again, formatted
     */
    record Raid(String state, String timeLeft, int defenders, int defendersMin, int radius, int intruders,
                int restore, int rating, String ratingTier, boolean breachOn, int lit, int litCap, int crafted,
                int craftCap, int perRaid, String reset, List<RaidTarget> targets, int digPercent, int lootPercent,
                int lootRadius) {
    }

    /** A country whose land is being raided now, with the charges the viewer's side has lit on it. */
    record RaidTarget(String country, int used) {
    }

    /** A hall tile another plugin added; open builds the screen it leads to. */
    record ExtraTile(String id, IconRef icon, Component title, Component sub, Component tip,
                     java.util.function.Supplier<com.ucucraft.ui.session.Screen> open) {
    }

    record PathCard(String id, Component name, List<Component> description, boolean mine) {
    }

    record PathTier(Component name, Component era, boolean unlocked, List<Component> lines) {
    }

    /** How a node stands for the viewer's country; BROWSE on a path the country doesn't walk. */
    enum NodeState { TAKEN, OPEN, NO_POINTS, NEEDS_PARENT, EXCLUDED, LOCKED, BROWSE }

    /**
     * One node of a path's tree.
     *
     * @param id      node id used by /path pick
     * @param column  index of its era among the tree's columns (milestones)
     * @param parents indexes, in the branch's node list, of the nodes it needs (any one); ROOT for the path's root
     * @param icon    icon key, such as "minecraft:iron_sword"
     */
    record PathNode(String id, int column, Component name, List<Component> lines, List<Integer> parents,
                    NodeState state, String icon) {

        public static final int ROOT = -1;
    }

    record PathBranchRow(String id, Component name, int picks, List<PathNode> nodes) {
    }

    /**
     * One path's tree, as the viewer's country sees it.
     *
     * @param root      the node everything grows from, or null when every branch has its own
     * @param tiers     the era perks every country on the path gets
     * @param reached   index of the last column whose era the country has reached; -1 for none
     * @param own       points and respec when the country walks this path, otherwise null
     * @param choice    what choosing this path takes; null when the country walks it already
     */
    record PathTree(PathCard card, List<Component> milestones, PathNode root, List<PathBranchRow> branches,
                    List<PathTier> tiers, int reached, OwnTree own, PathChoice choice) {
    }

    /**
     * @param title       the branch title the country holds, or null
     * @param titlePicks  nodes in one branch that earn its title
     * @param pointsLeft  path points not spent yet
     * @param points      path points earned so far
     * @param lockedKey   lang key explaining why the viewer can't pick or respec; null when they can
     * @param respecFree  the next respec is free
     * @param respecCost  what a paid respec costs, as text
     * @param respecItems the same cost as items
     * @param respecWait  seconds until the next paid respec
     * @param respecBlockedKey lang key explaining why nobody can respec now; null when they can
     */
    record OwnTree(Component title, int titlePicks, int pointsLeft, int points, String lockedKey, boolean respecFree,
                   String respecCost, List<ItemAmount> respecItems, long respecWait, String respecBlockedKey) {
    }

    /**
     * @param lockedKey lang key explaining why choosing is not possible; null when it is
     * @param switching the country leaves another path for it
     * @param repeatable it can be changed again freely afterwards
     */
    record PathChoice(String lockedKey, boolean switching, boolean repeatable) {
    }

    record Ability(String id, Component name, long cooldownSeconds) {
    }

    /** A stack in the vault; slot is its index in the whole vault. */
    record VaultStack(int slot, IconRef icon, Component name, int amount) {
    }

    /** A stack in the viewer's own inventory (0-35, hotbar first) that could be stored. */
    record CarriedStack(int slot, IconRef icon, Component name, int amount) {
    }

    /**
     * One page of the country's vault and the viewer's own inventory.
     *
     * @param caps reserve caps of the current era
     */
    record Treasury(String country, int page, int pages, int perPage, List<VaultStack> stacks, int used, int size,
                    List<ItemAmount> caps, boolean canWithdraw, boolean leader, List<CarriedStack> carried) {
    }

    /** A shrine slot: the relic in it (null for none), its effect text, and millis before an empty slot takes one. */
    record ShrineSlot(int slot, IconRef icon, Component name, List<Component> effect, long waitMillis, boolean closed) {
    }

    record Shrine(String country, List<ShrineSlot> slots, boolean full, boolean canManage, List<CarriedStack> relics,
                  int nextSlots, String nextEra) {
    }

    /** A citizen and whether they may take from the vault (byRank: their rank allows it anyway). */
    record Steward(UUID id, String name, IconRef head, String rank, boolean allowed, boolean byRank) {
    }

    /** A banner pattern layer: pattern and dye ids as the game names them (stripe_top, light_blue). */
    record FlagLayer(String pattern, String color) {
    }

    /** A banner design: base dye and up to {@link #MAX_FLAG_LAYERS} layers, bottom first. */
    record Flag(String base, List<FlagLayer> layers) {

        public IconRef icon() {
            StringBuilder key = new StringBuilder("banner:").append(base);
            for (FlagLayer layer : layers) {
                key.append(';').append(layer.pattern()).append('-').append(layer.color());
            }
            return IconRef.of(key.toString());
        }
    }

    int MAX_FLAG_LAYERS = 6;

    record Dye(String id, int argb) {
    }

    record Paths(PathCard own, Component nextTier, Component nextTierEra, List<PathCard> all, List<Ability> abilities,
                 boolean freeChange) {
    }

    Me me(UUID viewer);

    /** Every country, the viewer's first, then by citizens. */
    List<CountryCard> countries(UUID viewer);

    /** One country as the viewer sees it, or null when it no longer exists. */
    CountryCard country(UUID viewer, UUID country);

    /** Citizens by rank, then online first, then name. */
    List<Member> members(UUID country);

    MemberActions memberActions(UUID viewer, UUID target);

    Foreign foreign(UUID viewer, UUID country);

    List<Offer> offers(UUID viewer);

    List<Invitation> invitations(UUID viewer);

    /** Online players without a country the viewer could invite. */
    List<String> invitable(UUID viewer);

    Land land(UUID viewer);

    Chunk chunk(UUID viewer, Land land, int x, int z);

    /**
     * The ground of a chunk as four colours (north-west, north-east, south-west, south-east
     * quarters), or null while it is not known yet.
     */
    int[] terrain(UUID viewer, String world, int x, int z);

    /** The viewer's country's land in the viewer's world, largest patch first. */
    List<LandCluster> ownLand(UUID viewer);

    /** Null when the viewer has no country or eras are off. */
    EraView era(UUID viewer);

    /** One era of the viewer's country's ladder; null without a country, with eras off, or out of range. */
    EraDetail eraDetail(UUID viewer, int index);

    /** Null when the viewer has no country or paths are off. */
    Paths paths(UUID viewer);

    /** The tree of that path, whether or not the viewer has a country; null for an unknown path or with paths off. */
    PathTree tree(UUID viewer, String path);

    /** A page (from 1) of the viewer's country's vault; null without a country. */
    Treasury treasury(UUID viewer, int page);

    /**
     * The viewer's country's shrine; null without a country or with relics off.
     *
     * @param slots  open slots, in order; a slot past the era's count shows as closed when it still holds a relic
     * @param full   true when the relics work at full strength (most of the land lies in a poor region)
     * @param relics relics in the viewer's own inventory that could be placed
     */
    default Shrine shrine(UUID viewer) {
        return null;
    }

    /** Citizens other than the ruler, for granting vault access. */
    List<Steward> stewards(UUID viewer);

    /** A country's flag as a design, or null when it has none or it is not a banner. */
    Flag flag(UUID country);

    /** Banner pattern ids that can be used on a flag, in the order to show them. */
    List<String> flagPatterns();

    /** The sixteen dyes. */
    List<Dye> dyes();

    int nameMaxLength();

    /** The viewer's raid standing; null for a wanderer. */
    Raid raid(UUID viewer);

    /** Tiles other plugins added to the hall, in the order they were added. */
    default List<ExtraTile> extraTiles(UUID viewer) {
        return List.of();
    }

    /** How far the land map may be scrolled from the player, in chunks. */
    int mapPanRange();
}
