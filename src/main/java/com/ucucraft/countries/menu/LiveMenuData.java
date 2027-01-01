package com.ucucraft.countries.menu;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.era.Era;
import com.ucucraft.countries.manager.DiplomacyManager;
import com.ucucraft.countries.manager.InviteManager;
import com.ucucraft.countries.menu.view.MenuData;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.path.Path;
import com.ucucraft.countries.path.buff.AbilityBuff;
import com.ucucraft.countries.rank.Rank;
import com.ucucraft.countries.rank.RankPermission;
import com.ucucraft.ui.core.IconRef;

import net.kyori.adventure.text.Component;

/** Reads the plugin's managers into the records the screens draw. Main thread only. */
final class LiveMenuData implements MenuData {

    /** The metals eras cap in the vault, as the item that stands for each. */
    private static final java.util.Map<String, Material> CAPPED = new java.util.LinkedHashMap<>();

    static {
        CAPPED.put("copper", Material.COPPER_INGOT);
        CAPPED.put("iron", Material.IRON_INGOT);
        CAPPED.put("gold", Material.GOLD_INGOT);
        CAPPED.put("diamond", Material.DIAMOND);
    }

    private final Services services;
    private final MapColors colors;
    private final java.util.function.Supplier<java.util.Collection<com.ucucraft.ui.paper.MenuTile>> tiles;

    LiveMenuData(Services services, MapColors colors,
                 java.util.function.Supplier<java.util.Collection<com.ucucraft.ui.paper.MenuTile>> tiles) {
        this.services = services;
        this.colors = colors;
        this.tiles = tiles;
    }

    // ---- raids ----

    @Override
    public Raid raid(UUID viewer) {
        Country own = services.countries.getByPlayer(viewer);
        if (own == null) {
            return null;
        }
        var raids = services.raids;
        var settings = raids.settings();
        var breach = settings.breach();
        com.ucucraft.countries.raid.RaidState state = raids.state(own);
        long now = System.currentTimeMillis();
        String left = switch (state) {
            case GRACE -> com.ucucraft.countries.raid.Durations.format(raids.graceUntil(own) - now);
            case SHIELD -> com.ucucraft.countries.raid.Durations.format(own.getShieldUntil() - now);
            default -> null;
        };
        boolean rated = services.ratings.enabled();
        var counts = services.breach.counts();
        UUID side = raids.chargeSide(viewer);
        List<RaidTarget> targets = new ArrayList<>();
        raids.chargesBy(side).forEach((country, used) -> targets.add(new RaidTarget(country.getName(), used)));
        targets.sort(Comparator.comparing(RaidTarget::country, String.CASE_INSENSITIVE_ORDER));
        return new Raid(state.id(), left, raids.defenders(own), settings.defendersMin(), settings.radiusChunks(),
                raids.intruders(own), settings.restoreEnabled() ? raids.journal().pending(own.getId()) : -1,
                rated ? (int) Math.round(services.ratings.country(own)) : -1,
                rated ? net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                        .stripTags(services.ratings.countryTier(own).display()) : null,
                breach.enabled(),
                counts.get(com.ucucraft.countries.raid.DailyCounts.DETONATED, viewer), breach.limits().perPlayerDay(),
                counts.get(com.ucucraft.countries.raid.DailyCounts.CRAFTED, side), breach.limits().craftPerCountryDay(),
                breach.limits().perRaid(), com.ucucraft.countries.raid.Durations.format(counts.millisToReset()),
                targets, (int) Math.round(settings.breakSpeed() * 100), (int) Math.round(breach.lootPercent()),
                breach.lootRadius());
    }

    @Override
    public List<ExtraTile> extraTiles(UUID viewer) {
        Player player = Bukkit.getPlayer(viewer);
        if (player == null) {
            return List.of();
        }
        List<ExtraTile> out = new ArrayList<>();
        for (com.ucucraft.ui.paper.MenuTile tile : tiles.get()) {
            try {
                out.add(new ExtraTile(tile.id(), IconRef.of(tile.icon()), Component.text(tile.title().apply(player)),
                        Component.text(tile.subtitle().apply(player)), Component.text(tile.tooltip().apply(player)),
                        () -> tile.open().apply(player)));
            } catch (RuntimeException e) {
                services.plugin.getLogger().warning("Hall tile '" + tile.id() + "' from " + tile.owner().getName()
                        + " failed: " + e);
            }
        }
        return out;
    }

    // ---- countries ----

    @Override
    public Me me(UUID viewer) {
        Player player = Bukkit.getPlayer(viewer);
        Country own = services.countries.getByPlayer(viewer);
        int invitations = own == null ? services.invites.pending(viewer).size() : 0;
        if (own == null) {
            return new Me(viewer, name(viewer), null, null, false, false, false, false, invitations, 0, false,
                    erasEnabled(), services.paths.enabled());
        }
        boolean holding = player != null && Tag.ITEMS_BANNERS.isTagged(player.getInventory().getItemInMainHand().getType());
        return new Me(viewer, name(viewer), card(own, own), services.ranks.of(own, viewer).display(),
                own.isLeader(viewer),
                services.ranks.can(own, viewer, RankPermission.INVITE),
                services.ranks.can(own, viewer, RankPermission.CLAIM),
                services.ranks.can(own, viewer, RankPermission.WITHDRAW),
                0, services.diplomacy.pending(own.getId()).size(), holding,
                erasEnabled(), services.paths.enabled());
    }

    @Override
    public List<CountryCard> countries(UUID viewer) {
        Country own = services.countries.getByPlayer(viewer);
        List<CountryCard> cards = new ArrayList<>();
        for (Country country : services.countries.allSorted()) {
            cards.add(card(country, own));
        }
        cards.sort(Comparator.comparing((CountryCard card) -> card.relation() != Relation.OWN)
                .thenComparing(Comparator.comparingInt(CountryCard::members).reversed())
                .thenComparing(card -> card.name().toLowerCase()));
        return cards;
    }

    @Override
    public CountryCard country(UUID viewer, UUID id) {
        Country country = services.countries.getById(id);
        return country == null ? null : card(country, services.countries.getByPlayer(viewer));
    }

    private CountryCard card(Country country, Country own) {
        int online = 0;
        for (UUID member : country.getMembers()) {
            if (Bukkit.getPlayer(member) != null) {
                online++;
            }
        }
        int limit = services.claims.limit(country);
        Era era = erasEnabled() ? services.eras.eraOf(country) : null;
        Path path = services.paths.enabled() ? services.paths.pathOf(country) : null;
        return new CountryCard(country.getId(), country.getName(), flag(country), relation(own, country),
                country.getMembers().size(), online, services.claims.count(country.getId()),
                limit == Integer.MAX_VALUE ? -1 : limit,
                name(country.getLeader()),
                era == null ? services.messages.component("ui-none") : services.messages.parse(era.getDisplay()),
                era == null ? null : material(era.getIcon()),
                path == null ? null : services.messages.parse(path.getDisplay()));
    }

    private static Relation relation(Country own, Country other) {
        if (own == null) {
            return Relation.NONE;
        }
        if (own.getId().equals(other.getId())) {
            return Relation.OWN;
        }
        if (own.isAllied(other.getId())) {
            return Relation.ALLY;
        }
        return own.isAtWar(other.getId()) ? Relation.WAR : Relation.NEUTRAL;
    }

    // ---- citizens ----

    @Override
    public List<Member> members(UUID id) {
        Country country = services.countries.getById(id);
        if (country == null) {
            return List.of();
        }
        List<Member> members = new ArrayList<>();
        for (UUID member : country.getMembers()) {
            Rank rank = services.ranks.of(country, member);
            String name = name(member);
            members.add(new Member(member, name, head(member), rank.display(), country.isLeader(member) ? -1 : rank.index(),
                    Bukkit.getPlayer(member) != null,
                    services.ranks.can(country, member, RankPermission.WITHDRAW),
                    country.getTrusted().contains(member), country.isLeader(member)));
        }
        members.sort(Comparator.comparingInt(Member::rankIndex)
                .thenComparing(member -> !member.online())
                .thenComparing(member -> member.name().toLowerCase()));
        return members;
    }

    @Override
    public MemberActions memberActions(UUID viewer, UUID target) {
        Country country = services.countries.getByPlayer(viewer);
        if (country == null || !country.isMember(target) || viewer.equals(target)) {
            return new MemberActions(null, null, false, false, null);
        }
        Rank up = services.ranks.promotionFor(country, viewer, target);
        Rank down = services.ranks.demotionFor(country, viewer, target);
        return new MemberActions(up == null ? null : up.display(), down == null ? null : down.display(),
                country.isLeader(viewer) && !country.isLeader(target),
                services.ranks.can(country, viewer, RankPermission.KICK) && services.ranks.outranks(country, viewer, target),
                country.isLeader(viewer) ? com.ucucraft.countries.command.sub.TransferSub.formerRankDisplay(services) : null);
    }

    @Override
    public List<String> invitable(UUID viewer) {
        Player player = Bukkit.getPlayer(viewer);
        List<String> names = new ArrayList<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getUniqueId().equals(viewer) || services.countries.hasCountry(online.getUniqueId())
                    || (player != null && !player.canSee(online))) {
                continue;
            }
            names.add(online.getName());
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    // ---- diplomacy ----

    @Override
    public Foreign foreign(UUID viewer, UUID id) {
        Country other = services.countries.getById(id);
        if (other == null) {
            return new Foreign(false, false, false, false, false, null, List.of(), List.of());
        }
        Country own = services.countries.getByPlayer(viewer);
        String inviter = null;
        if (own == null) {
            for (InviteManager.Invite invite : services.invites.pending(viewer)) {
                if (invite.getCountryKey().equals(other.key())) {
                    inviter = invite.getInviterName();
                    break;
                }
            }
        }
        boolean leader = own != null && own.isLeader(viewer);
        return new Foreign(leader,
                own != null && own.isAllied(id),
                own != null && own.isAtWar(id),
                own != null && services.diplomacy.has(own.getId(), DiplomacyManager.Kind.ALLY, id),
                own != null && services.diplomacy.has(own.getId(), DiplomacyManager.Kind.PEACE, id),
                inviter, names(other.getAllies()), names(other.getWars()));
    }

    @Override
    public List<Offer> offers(UUID viewer) {
        Country own = services.countries.getByPlayer(viewer);
        if (own == null) {
            return List.of();
        }
        List<Offer> offers = new ArrayList<>();
        for (DiplomacyManager.Offer offer : services.diplomacy.pending(own.getId())) {
            Country from = services.countries.getById(offer.getFrom());
            if (from != null) {
                offers.add(new Offer(from.getId(), from.getName(), offer.getKind() == DiplomacyManager.Kind.ALLY));
            }
        }
        return offers;
    }

    @Override
    public List<Invitation> invitations(UUID viewer) {
        List<Invitation> invitations = new ArrayList<>();
        for (InviteManager.Invite invite : services.invites.pending(viewer)) {
            Country country = services.countries.getByName(invite.getCountryName());
            if (country != null) {
                invitations.add(new Invitation(country.getId(), country.getName(), invite.getInviterName()));
            }
        }
        return invitations;
    }

    private List<String> names(Set<UUID> ids) {
        List<String> names = new ArrayList<>();
        for (UUID id : ids) {
            Country country = services.countries.getById(id);
            if (country != null) {
                names.add(country.getName());
            }
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    // ---- land ----

    @Override
    public Land land(UUID viewer) {
        Player player = Bukkit.getPlayer(viewer);
        if (player == null) {
            return new Land("world", 0, 0, 0, 0, 0, 0, 0, 0, false, true, false);
        }
        ChunkPos here = ChunkPos.of(player.getLocation());
        Country own = services.countries.getByPlayer(viewer);
        int limit = own == null ? 0 : services.claims.limit(own);
        return new Land(here.world(), here.x(), here.z(), player.getLocation().getX(), player.getLocation().getZ(),
                player.getLocation().getYaw(),
                own == null ? 0 : services.claims.count(own.getId()),
                limit == Integer.MAX_VALUE ? -1 : limit,
                services.config.claimRemoteRadius(),
                own != null && services.ranks.can(own, viewer, RankPermission.CLAIM),
                services.config.claimDisabledWorlds().contains(here.world()),
                own != null);
    }

    @Override
    public Chunk chunk(UUID viewer, Land land, int x, int z) {
        if (land.closedWorld()) {
            return new Chunk(x, z, Tile.CLOSED, null, null);
        }
        ChunkPos pos = new ChunkPos(land.world(), x, z);
        var server = services.serverLand.at(pos);
        if (server != null) {
            return new Chunk(x, z, Tile.FOREIGN, server.name(), null);
        }
        UUID ownerId = services.claims.ownerOf(pos);
        Country owner = ownerId == null ? null : services.countries.getById(ownerId);
        Country own = services.countries.getByPlayer(viewer);
        if (owner != null) {
            Tile tile = own == null ? Tile.FOREIGN
                    : own.getId().equals(owner.getId()) ? Tile.OWN
                    : own.isAllied(owner.getId()) ? Tile.ALLY
                    : own.isAtWar(owner.getId()) ? Tile.ENEMY : Tile.FOREIGN;
            return new Chunk(x, z, tile, owner.getName(), owner.getId());
        }
        com.ucucraft.countries.alliance.Alliance alliance = services.alliances.byId(services.claims.allianceOf(pos));
        if (alliance != null) {
            Tile tile = own != null && alliance.isMember(own.getId()) ? Tile.ALLY : Tile.FOREIGN;
            return new Chunk(x, z, tile, alliance.getName(), null);
        }
        boolean inReach = Math.abs(x - land.x()) <= land.reach() && Math.abs(z - land.z()) <= land.reach();
        boolean claimable = own != null && land.manager() && inReach && claimable(own, pos, land);
        return new Chunk(x, z, claimable ? Tile.CLAIMABLE : Tile.WILD, null, null);
    }

    @Override
    public int[] terrain(UUID viewer, String world, int x, int z) {
        return colors.get(world, x, z);
    }

    @Override
    public List<LandCluster> ownLand(UUID viewer) {
        Country own = services.countries.getByPlayer(viewer);
        Player player = Bukkit.getPlayer(viewer);
        if (own == null || player == null) {
            return List.of();
        }
        String world = player.getWorld().getName();
        java.util.Set<Long> left = new java.util.HashSet<>();
        for (ChunkPos pos : services.claims.claimsOf(own.getId())) {
            if (pos.world().equals(world)) {
                left.add(pack(pos.x(), pos.z()));
            }
        }
        List<LandCluster> clusters = new ArrayList<>();
        while (!left.isEmpty()) {
            long start = left.iterator().next();
            left.remove(start);
            java.util.ArrayDeque<Long> open = new java.util.ArrayDeque<>(List.of(start));
            List<long[]> members = new ArrayList<>();
            while (!open.isEmpty()) {
                long at = open.poll();
                int x = (int) (at >> 32);
                int z = (int) at;
                members.add(new long[]{x, z});
                for (long next : new long[]{pack(x + 1, z), pack(x - 1, z), pack(x, z + 1), pack(x, z - 1)}) {
                    if (left.remove(next)) {
                        open.add(next);
                    }
                }
            }
            double mx = members.stream().mapToLong(m -> m[0]).average().orElse(0);
            double mz = members.stream().mapToLong(m -> m[1]).average().orElse(0);
            long[] middle = members.stream().min(Comparator.comparingDouble(
                    (long[] m) -> (m[0] - mx) * (m[0] - mx) + (m[1] - mz) * (m[1] - mz))).orElseThrow();
            clusters.add(new LandCluster((int) middle[0], (int) middle[1], members.size()));
        }
        clusters.sort(Comparator.comparingInt(LandCluster::chunks).reversed()
                .thenComparingInt(LandCluster::x).thenComparingInt(LandCluster::z));
        return clusters;
    }

    private static long pack(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    /** Whether a claim at pos would go through: homeland room, or an outpost the era allows. */
    private boolean claimable(Country own, ChunkPos pos, Land land) {
        boolean room = land.limit() < 0 || land.used() < land.limit();
        if (!services.config.claimRequireAdjacent()) {
            return room;
        }
        com.ucucraft.countries.claim.Outposts.Kind kind = services.claims.kindOf(own, pos);
        if (kind == com.ucucraft.countries.claim.Outposts.Kind.HOME) {
            return room;
        }
        int[] limits = services.claims.outpostLimits(own);
        if (limits[0] <= 0 || services.claims.outpostChunks(own.getId()) >= limits[1]) {
            return false;
        }
        if (kind == com.ucucraft.countries.claim.Outposts.Kind.OUTPOST) {
            return true;
        }
        java.util.Set<ChunkPos> home = new java.util.HashSet<>(services.claims.claimsOf(own.getId()));
        home.removeAll(services.claims.outpostsOf(own.getId()));
        return services.claims.outpostCount(own.getId()) < limits[0]
                && com.ucucraft.countries.claim.Outposts.distance(pos, home) >= services.config.outpostMinDistance();
    }

    // ---- eras ----

    @Override
    public EraView era(UUID viewer) {
        Country country = services.countries.getByPlayer(viewer);
        if (country == null || !erasEnabled()) {
            return null;
        }
        Era current = services.eras.eraOf(country);
        Era next = services.eras.nextEra(country);
        List<EraStep> ladder = new ArrayList<>();
        for (Era era : services.eras.registry().all()) {
            ladder.add(new EraStep(services.messages.parse(era.getDisplay()), material(era.getIcon()),
                    era.getIndex() <= country.getEraIndex(), era.getIndex() == country.getEraIndex()));
        }
        List<Requirement> requirements = new ArrayList<>();
        double readiness = 1;
        List<EraUnlock> unlocks = new ArrayList<>();
        if (next != null) {
            double sum = 0;
            for (com.ucucraft.countries.era.requirement.Requirement requirement : next.getRequirements()) {
                Requirement shown = requirement(requirement, country, EraState.NEXT);
                sum += shown.fraction();
                requirements.add(shown);
            }
            readiness = next.getRequirements().isEmpty() ? 1 : sum / next.getRequirements().size();
            for (var line : services.eras.registry().entries(next.getIndex())) {
                unlocks.add(new EraUnlock(unlockIcon(line), unlockName(line)));
            }
        }
        return new EraView(ladder,
                current == null ? services.messages.component("ui-none") : services.messages.parse(current.getDisplay()),
                current == null ? null : material(current.getIcon()),
                duration(System.currentTimeMillis() - country.getEraSince()),
                next == null ? null : services.messages.parse(next.getDisplay()),
                next == null ? null : material(next.getIcon()),
                readiness, requirements, unlocks, country.isLeader(viewer), services.eras.isReady(country),
                services.buildings != null && !services.buildings.pending(country).isEmpty());
    }

    @Override
    public EraDetail eraDetail(UUID viewer, int index) {
        Country country = services.countries.getByPlayer(viewer);
        if (country == null || !erasEnabled()) {
            return null;
        }
        Era era = services.eras.registry().byIndex(index);
        if (era == null) {
            return null;
        }
        int at = country.getEraIndex();
        EraState state = index < at ? EraState.PAST : index == at ? EraState.CURRENT
                : index == at + 1 ? EraState.NEXT : EraState.FUTURE;
        List<Requirement> requirements = new ArrayList<>();
        for (com.ucucraft.countries.era.requirement.Requirement requirement : era.getRequirements()) {
            requirements.add(requirement(requirement, country, state));
        }
        List<EraUnlock> items = new ArrayList<>();
        for (var line : services.eras.registry().entries(index)) {
            items.add(unlock(line));
        }
        List<EraUnlock> ships = new ArrayList<>();
        var shipEras = services.plugin.getConfig().getConfigurationSection("blockships.eras");
        if (shipEras != null) {
            for (String ship : shipEras.getKeys(false)) {
                if (era.getId().equalsIgnoreCase(shipEras.getString(ship))) {
                    ships.add(new EraUnlock(IconRef.of("minecraft:oak_boat"), Component.text(pretty(ship))));
                }
            }
        }
        List<Component> perks = new ArrayList<>();
        if (era.getBaseChunkLimit() >= 0) {
            perks.add(era.getAdditionalChunksPerPlayer() > 0
                    ? services.messages.component("ui-era-perk-land-per", "chunks", String.valueOf(era.getBaseChunkLimit()),
                    "per", String.valueOf(era.getAdditionalChunksPerPlayer()))
                    : services.messages.component("ui-era-perk-land", "chunks", String.valueOf(era.getBaseChunkLimit())));
        }
        if (services.paths.enabled()) {
            Path path = services.paths.pathOf(country);
            if (path != null) {
                for (var tier : path.getTiers()) {
                    if (tier.getEraIndex() == index) {
                        perks.add(services.messages.component("ui-era-perk-path", "tier",
                                plain(services.messages.parse(tier.getDisplay())),
                                "path", plain(services.messages.parse(path.getDisplay()))));
                    }
                }
            }
        }
        return new EraDetail(index, services.eras.registry().size(), services.messages.parse(era.getDisplay()),
                material(era.getIcon()), state, requirements, items, ships, caps(era), perks);
    }

    /** An era requirement as the menus show it: items and buildings in full, the rest as a line of text. */
    private Requirement requirement(com.ucucraft.countries.era.requirement.Requirement requirement, Country country,
                                    EraState state) {
        boolean done = state == EraState.PAST || state == EraState.CURRENT;
        boolean met = done || requirement.isMet(country);
        List<ItemNeed> items = new ArrayList<>();
        boolean choice = false;
        Building building = null;
        if (requirement instanceof com.ucucraft.countries.era.requirement.ResourceRequirement resource) {
            choice = resource.isChoice();
            var vault = services.vaults.get(country);
            resource.getItems().forEach((material, amount) -> {
                int need = resource.required(country, amount);
                items.add(new ItemNeed(material(material), itemName(material),
                        state == EraState.NEXT ? Math.min(vault.count(material), need) : -1, need));
            });
        } else if (requirement instanceof com.ucucraft.countries.era.requirement.TrophyRequirement trophy) {
            choice = trophy.getItems().size() > 1;
            trophy.getItems().forEach((id, amount) -> {
                int need = trophy.required(country, amount);
                ItemStack stack = customStack(id);
                items.add(new ItemNeed(stack == null ? IconRef.of("minecraft:barrier") : new IconRef("ucucraft:" + id, stack),
                        stack == null ? Component.text(id) : stack.effectiveName(),
                        state == EraState.NEXT ? Math.min(trophy.have(country, id), need) : -1, need));
            });
        } else if (requirement instanceof com.ucucraft.countries.era.building.BuildingRequirement asked) {
            building = building(asked.spec(), country, met);
        }
        return new Requirement(services.messages.parse(requirement.describe(services.eraMessages, country)),
                done ? 1 : requirement.fraction(country), met, items, choice, building);
    }

    private Building building(com.ucucraft.countries.era.building.BuildingSpec spec, Country country, boolean met) {
        List<BuildingPart> parts = new ArrayList<>();
        var groups = services.eras.registry().buildingGroups();
        for (String group : spec.needs().keySet()) {
            List<EraUnlock> accepts = blocks(groups.of(group));
            // Named in the menu's language: a name the client translates has another width and would sit off its place.
            parts.add(new BuildingPart(PartKind.BLOCKS, typical(accepts), Component.text(partName(group)),
                    spec.needs().get(group), accepts));
        }
        IconRef icon = parts.isEmpty() ? material(Material.BRICKS) : parts.getFirst().icon();
        if (spec.stone() > 0) {
            parts.addFirst(new BuildingPart(PartKind.STONE, material(Material.STONE_BRICKS), Component.text(partName("stone")),
                    spec.stone(), blocks(groups.of("stone"))));
        }
        if (spec.floor() > 0) {
            parts.addFirst(new BuildingPart(PartKind.FLOOR, material(Material.OAK_PLANKS), Component.text(partName("floor")),
                    spec.floor(), List.of()));
        }
        int counted = met ? spec.count() : Math.min(spec.count(), country.sitesOf(spec.id()).size());
        return new Building(spec.id(), services.messages.parse(spec.display()), icon, counted, spec.count(), spec.staff(),
                !met && country.getBuildingReviews().containsKey(spec.id()), services.buildings.maxVolume(), parts);
    }

    /** The blocks of a group that can be held, so a torch on the wall isn't listed beside the torch. */
    private static List<EraUnlock> blocks(java.util.Collection<Material> group) {
        return group.stream().filter(Material::isItem).map(m -> new EraUnlock(material(m), itemName(m))).toList();
    }

    /** The block that stands for a group: the one with the shortest id, so glass, a torch, a chest or an oak door. */
    private static IconRef typical(List<EraUnlock> blocks) {
        return blocks.stream().map(EraUnlock::icon).min(Comparator.comparingInt(icon -> icon.key().length()))
                .orElse(material(Material.BARRIER));
    }

    private String partName(String what) {
        String name = plain(services.messages.parse(services.buildings.name(what)));
        return name.isEmpty() ? name : name.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + name.substring(1);
    }

    /** What the era lets the vault hold of each metal; empty when it caps nothing. */
    private static List<ItemAmount> caps(Era era) {
        List<ItemAmount> caps = new ArrayList<>();
        if (era != null) {
            CAPPED.forEach((family, material) -> {
                if (era.vaultCap(family) >= 0) {
                    caps.add(new ItemAmount(material(material), itemName(material), era.vaultCap(family)));
                }
            });
        }
        return caps;
    }

    private static String plain(Component component) {
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(component);
    }

    /** "small_ship" or "IRON_INGOT" as "Small ship", "Iron ingot". */
    static String pretty(String id) {
        String spaced = id.toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        return spaced.isEmpty() ? spaced : Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }

    /** One line of an era's unlocks: its icon, its name (a family adds "or similar") and its recipe. */
    private EraUnlock unlock(com.ucucraft.countries.era.Unlock line) {
        ItemStack stack = line.customId() == null ? null : customStack(line.customId());
        Recipe recipe = line.customId() == null ? recipe(line.shown(), null)
                : stack == null ? null : recipe(stack.getType(), line.customId());
        return new EraUnlock(unlockIcon(line), unlockName(line), recipe);
    }

    private IconRef unlockIcon(com.ucucraft.countries.era.Unlock line) {
        if (line.customId() == null) {
            return material(line.shown());
        }
        ItemStack stack = customStack(line.customId());
        return stack == null ? IconRef.of("minecraft:barrier") : new IconRef("ucucraft:" + line.customId(), stack);
    }

    private Component unlockName(com.ucucraft.countries.era.Unlock line) {
        if (line.customId() != null) {
            ItemStack stack = customStack(line.customId());
            return stack != null && stack.getItemMeta() != null && stack.getItemMeta().hasItemName()
                    ? stack.getItemMeta().itemName() : Component.text(pretty(line.customId()));
        }
        Component name = itemName(line.shown());
        return line.family() ? name.append(services.messages.component("ui-recipe-any")) : name;
    }

    private final java.util.Map<String, java.util.Optional<ItemStack>> customStacks = new java.util.HashMap<>();

    /** The UCUCraft Items stack for an id, cached; null without that plugin or that id. */
    private ItemStack customStack(String id) {
        return customStacks.computeIfAbsent(id, k -> java.util.Optional.ofNullable(com.ucucraft.countries.era.CustomItems.create(k)))
                .map(ItemStack::clone).orElse(null);
    }

    private final java.util.Map<String, java.util.Optional<Recipe>> recipes = new java.util.HashMap<>();

    /** The server's recipe for the item (vanilla or a plugin's), cached; null when it has none. */
    private Recipe recipe(Material material, String customId) {
        return recipes.computeIfAbsent(customId != null ? "item:" + customId : material.name(), k -> {
            try {
                return java.util.Optional.ofNullable(findRecipe(material, customId));
            } catch (RuntimeException e) {
                services.plugin.getLogger().warning("Recipe lookup for " + k + " failed: " + e);
                return java.util.Optional.empty();
            }
        }).orElse(null);
    }

    /**
     * A crafting recipe, else a smithing one, whose result is this very item: a custom item's
     * recipe for a custom item, a vanilla one for a vanilla item. Among several, the one keyed like
     * the item itself (minecraft:copper_block, not copper_block_from_...) wins, then any vanilla one.
     */
    private Recipe findRecipe(Material material, String customId) {
        org.bukkit.inventory.Recipe best = null;
        int bestScore = -1;
        for (org.bukkit.inventory.Recipe r : Bukkit.getRecipesFor(new ItemStack(material))) {
            int score = r instanceof org.bukkit.inventory.ShapedRecipe || r instanceof org.bukkit.inventory.ShapelessRecipe ? 2
                    : r instanceof org.bukkit.inventory.SmithingTransformRecipe ? 1 : -1;
            if (score < 0 || r.getResult().getType() != material
                    || !java.util.Objects.equals(customId, com.ucucraft.countries.era.Unlock.customId(r.getResult()))) {
                continue;
            }
            if (r instanceof org.bukkit.Keyed keyed) {
                if (keyed.getKey().getNamespace().equals("minecraft")) score += 10;
                if (keyed.getKey().getKey().equals(customId != null ? customId : id(material))) score += 20;
            }
            if (score > bestScore) {
                best = r;
                bestScore = score;
            }
        }
        if (best == null) {
            return null;
        }
        int count = Math.max(1, best.getResult().getAmount());
        List<EraUnlock> slots = new ArrayList<>(java.util.Collections.nCopies(9, (EraUnlock) null));
        if (best instanceof org.bukkit.inventory.ShapedRecipe shaped) {
            String[] shape = shaped.getShape();
            var choices = shaped.getChoiceMap();
            for (int row = 0; row < Math.min(3, shape.length); row++) {
                for (int col = 0; col < Math.min(3, shape[row].length()); col++) {
                    slots.set(row * 3 + col, ingredient(choices.get(shape[row].charAt(col))));
                }
            }
            return new Recipe(Recipe.Kind.CRAFTING, slots, count);
        }
        if (best instanceof org.bukkit.inventory.ShapelessRecipe shapeless) {
            var list = shapeless.getChoiceList();
            for (int i = 0; i < Math.min(9, list.size()); i++) {
                slots.set(i, ingredient(list.get(i)));
            }
            return new Recipe(Recipe.Kind.CRAFTING, slots, count);
        }
        var smithing = (org.bukkit.inventory.SmithingTransformRecipe) best;
        List<EraUnlock> three = new ArrayList<>();
        three.add(ingredient(smithing.getTemplate()));
        three.add(ingredient(smithing.getBase()));
        three.add(ingredient(smithing.getAddition()));
        return new Recipe(Recipe.Kind.SMITHING, three, count);
    }

    /** One ingredient as an icon; a choice of several (any planks) shows the oak one, or the first. */
    private EraUnlock ingredient(org.bukkit.inventory.RecipeChoice choice) {
        Material shown = null;
        boolean several = false;
        if (choice instanceof org.bukkit.inventory.RecipeChoice.MaterialChoice materials && !materials.getChoices().isEmpty()) {
            List<Material> all = materials.getChoices();
            several = all.size() > 1;
            shown = all.stream().filter(m -> m.name().startsWith("OAK_")).findFirst().orElse(all.getFirst());
        } else if (choice instanceof org.bukkit.inventory.RecipeChoice.ExactChoice exact && !exact.getChoices().isEmpty()) {
            ItemStack first = exact.getChoices().getFirst();
            String custom = com.ucucraft.countries.era.Unlock.customId(first);
            if (custom != null) {
                // A custom ingredient (rose gold ingot) is drawn and named as itself, not as its vehicle item.
                Component name = first.getItemMeta().hasItemName() ? first.getItemMeta().itemName() : Component.text(pretty(custom));
                return new EraUnlock(new IconRef("ucucraft:" + custom, first.clone()), name);
            }
            shown = first.getType();
            several = exact.getChoices().size() > 1;
        }
        if (shown == null || shown.isAir()) {
            return null;
        }
        Component name = itemName(shown);
        if (several) {
            name = name.append(services.messages.component("ui-recipe-any"));
        }
        return new EraUnlock(material(shown), name);
    }

    /** The client shows the item's name in its own language; the fallback is what layout measures. */
    private static Component itemName(Material material) {
        return Component.translatable(material.translationKey(), pretty(material.name()));
    }

    // ---- treasury ----

    @Override
    public Treasury treasury(UUID viewer, int page) {
        Country country = services.countries.getByPlayer(viewer);
        if (country == null) {
            return null;
        }
        int pages = services.vaults.pages();
        int current = Math.max(1, Math.min(pages, page));
        int perPage = services.vaults.slotsPerPage();
        var vault = services.vaults.get(country);
        List<VaultStack> stacks = new ArrayList<>();
        int used = 0;
        for (int i = 0; i < vault.size(); i++) {
            ItemStack stack = vault.get(i);
            if (stack == null) {
                continue;
            }
            used++;
            if (i >= (current - 1) * perPage && i < current * perPage) {
                stacks.add(new VaultStack(i, stackIcon(stack), Component.text(stackName(stack)), stack.getAmount()));
            }
        }
        List<CarriedStack> carried = new ArrayList<>();
        Player player = Bukkit.getPlayer(viewer);
        if (player != null) {
            for (int slot = 0; slot < 36; slot++) {
                ItemStack stack = player.getInventory().getItem(slot);
                if (stack != null && !stack.getType().isAir()) {
                    carried.add(new CarriedStack(slot, stackIcon(stack), Component.text(stackName(stack)), stack.getAmount()));
                }
            }
        }
        return new Treasury(country.getName(), current, pages, perPage, stacks, used, vault.size(),
                caps(erasEnabled() ? services.eras.eraOf(country) : null),
                services.ranks.can(country, viewer, RankPermission.WITHDRAW), country.isLeader(viewer), carried);
    }

    /** An icon for a real stack; the key follows everything about it, amount included, so a change re-sends it. */
    static IconRef stackIcon(ItemStack stack) {
        return new IconRef("stack:" + stack.getType().name().toLowerCase(java.util.Locale.ROOT) + ":"
                + Integer.toHexString(stack.hashCode()), stack.clone());
    }

    static String stackName(ItemStack stack) {
        if (stack.hasItemMeta() && stack.getItemMeta().hasDisplayName()) {
            return plain(stack.getItemMeta().displayName());
        }
        return pretty(stack.getType().name());
    }

    @Override
    public Shrine shrine(UUID viewer) {
        Country country = services.countries.getByPlayer(viewer);
        var relics = services.relics;
        if (country == null || relics == null || !relics.enabled()) {
            return null;
        }
        boolean full = relics.fullStrength(country);
        int open = relics.slots(country);
        int shown = open;
        for (int slot : country.getRelics().keySet()) {
            shown = Math.max(shown, slot + 1);
        }
        List<ShrineSlot> slots = new ArrayList<>();
        for (int slot = 0; slot < shown; slot++) {
            ItemStack stack = country.getRelics().get(slot);
            String id = stack == null ? null : relics.relicId(stack);
            List<Component> effect = new ArrayList<>();
            if (id != null) {
                String key = "ui-relic-effect-" + id.replace("relic_", "").replace('_', '-') + (full ? "-full" : "-half");
                if (services.messages.has(key)) {
                    effect.add(services.messages.component(key));
                }
            }
            slots.add(new ShrineSlot(slot, stack == null ? null : stackIcon(stack),
                    stack == null ? null : stack.effectiveName(), effect,
                    stack == null ? relics.waitLeft(country, slot) : 0, slot >= open));
        }
        List<CarriedStack> carried = new ArrayList<>();
        Player player = Bukkit.getPlayer(viewer);
        if (player != null) {
            for (int slot = 0; slot < 36; slot++) {
                ItemStack stack = player.getInventory().getItem(slot);
                if (stack != null && relics.relicId(stack) != null) {
                    carried.add(new CarriedStack(slot, stackIcon(stack), stack.effectiveName(), stack.getAmount()));
                }
            }
        }
        var next = relics.nextStep(country);
        Era nextEra = next == null ? null : services.eras.registry().byIndex(next.getKey());
        return new Shrine(country.getName(), slots, full,
                services.ranks.can(country, viewer, RankPermission.WITHDRAW), carried,
                next == null ? 0 : next.getValue(), nextEra == null ? "" : plain(services.messages.parse(nextEra.getDisplay())));
    }

    @Override
    public List<Steward> stewards(UUID viewer) {
        Country country = services.countries.getByPlayer(viewer);
        if (country == null) {
            return List.of();
        }
        List<Steward> out = new ArrayList<>();
        for (UUID member : country.getMembers()) {
            if (country.isLeader(member)) {
                continue;
            }
            Rank rank = services.ranks.of(country, member);
            out.add(new Steward(member, name(member), head(member), rank.display(),
                    country.getTrusted().contains(member), rank.has(RankPermission.WITHDRAW)));
        }
        out.sort(Comparator.comparing((Steward st) -> st.name().toLowerCase(java.util.Locale.ROOT)));
        return out;
    }

    // ---- flags ----

    @Override
    public Flag flag(UUID countryId) {
        Country country = services.countries.getById(countryId);
        ItemStack banner = country == null ? null : country.getFlag();
        if (banner == null || !Tag.ITEMS_BANNERS.isTagged(banner.getType())
                || !(banner.getItemMeta() instanceof org.bukkit.inventory.meta.BannerMeta meta)) {
            return null;
        }
        String base = banner.getType().name().toLowerCase(java.util.Locale.ROOT).replace("_banner", "");
        var registry = io.papermc.paper.registry.RegistryAccess.registryAccess()
                .getRegistry(io.papermc.paper.registry.RegistryKey.BANNER_PATTERN);
        List<FlagLayer> layers = new ArrayList<>();
        for (org.bukkit.block.banner.Pattern pattern : meta.getPatterns()) {
            org.bukkit.NamespacedKey key = registry.getKey(pattern.getPattern());
            if (key != null) {
                layers.add(new FlagLayer(key.getKey(), pattern.getColor().name().toLowerCase(java.util.Locale.ROOT)));
            }
        }
        return new Flag(base, layers);
    }

    @Override
    public List<String> flagPatterns() {
        List<String> out = new ArrayList<>();
        var registry = io.papermc.paper.registry.RegistryAccess.registryAccess()
                .getRegistry(io.papermc.paper.registry.RegistryKey.BANNER_PATTERN);
        for (org.bukkit.block.banner.PatternType type : registry) {
            org.bukkit.NamespacedKey key = registry.getKey(type);
            if (key != null && !key.getKey().equals("base")) {
                out.add(key.getKey());
            }
        }
        return out;
    }

    @Override
    public List<Dye> dyes() {
        List<Dye> out = new ArrayList<>();
        for (org.bukkit.DyeColor dye : org.bukkit.DyeColor.values()) {
            out.add(new Dye(dye.name().toLowerCase(java.util.Locale.ROOT), dye.getColor().asRGB()));
        }
        return out;
    }

    private boolean erasEnabled() {
        return !services.eras.registry().isEmpty();
    }

    static String duration(long millis) {
        long minutes = Math.max(0, millis / 60000);
        long days = minutes / 1440;
        long hours = minutes / 60 % 24;
        if (days > 0) {
            return days + "d " + hours + "h";
        }
        return hours > 0 ? hours + "h " + minutes % 60 + "m" : minutes % 60 + "m";
    }

    // ---- paths ----

    @Override
    public Paths paths(UUID viewer) {
        Country country = services.countries.getByPlayer(viewer);
        if (!services.paths.enabled()) {
            return null;
        }
        Path own = country != null ? services.paths.pathOf(country) : null;
        List<PathCard> all = new ArrayList<>();
        for (Path path : services.paths.registry().all()) {
            all.add(pathCard(path, own));
        }
        Component nextTier = null;
        Component nextTierEra = null;
        var next = country != null ? services.paths.registry().next(country) : null;
        if (next != null) {
            Era era = services.eras.registry().byId(next.getEraId());
            nextTier = services.messages.parse(next.getDisplay());
            nextTierEra = era != null ? services.messages.parse(era.getDisplay()) : Component.text(next.getEraId());
        }
        List<Ability> abilities = new ArrayList<>();
        for (AbilityBuff ability : country != null ? services.paths.abilities(country) : List.<AbilityBuff>of()) {
            abilities.add(new Ability(ability.id(), services.messages.parse(ability.display()),
                    Math.max(0, services.paths.cooldownLeft(country, ability))));
        }
        return new Paths(own == null ? null : pathCard(own, own), nextTier, nextTierEra, all, abilities,
                country != null && country.isFreePathChoice());
    }

    @Override
    public PathTree tree(UUID viewer, String id) {
        Path path = services.paths.registry().byId(id);
        if (path == null || !services.paths.enabled()) {
            return null;
        }
        Country country = services.countries.getByPlayer(viewer);
        Path own = country != null ? services.paths.pathOf(country) : null;
        boolean mine = path == own;
        int era = country != null ? country.getEraIndex() : -1;
        com.ucucraft.countries.path.PathRegistry registry = services.paths.registry();
        List<Component> milestones = new ArrayList<>();
        int reached = -1;
        for (com.ucucraft.countries.path.PathTier milestone : registry.milestones()) {
            if (milestone.getEraIndex() <= era) {
                reached = milestones.size();
            }
            milestones.add(services.messages.parse(milestone.getDisplay()));
        }
        List<PathBranchRow> rows = new ArrayList<>();
        for (com.ucucraft.countries.path.PathBranch branch : path.getBranches()) {
            List<PathNode> nodes = new ArrayList<>();
            for (com.ucucraft.countries.path.PathTier node : branch.nodes()) {
                nodes.add(node(mine ? country : null, path, branch.nodes(), node));
            }
            rows.add(new PathBranchRow(branch.id(), services.messages.parse(branch.display()),
                    mine ? registry.picksIn(country, branch.id()) : 0, nodes));
        }
        List<PathTier> tiers = new ArrayList<>();
        for (com.ucucraft.countries.path.PathTier tier : path.getTiers()) {
            Era at = services.eras.registry().byId(tier.getEraId());
            tiers.add(new PathTier(services.messages.parse(tier.getDisplay()),
                    at != null ? services.messages.parse(at.getDisplay()) : Component.text(tier.getEraId()),
                    mine && tier.getEraIndex() <= era, parsed(tier.getDescription())));
        }
        return new PathTree(pathCard(path, own), milestones,
                path.getRoot() != null ? node(mine ? country : null, path, List.of(), path.getRoot()) : null, rows, tiers, reached,
                mine ? ownTree(viewer, country) : null, mine ? null : choice(viewer, country, own));
    }

    private OwnTree ownTree(UUID viewer, Country country) {
        com.ucucraft.countries.path.PathRegistry registry = services.paths.registry();
        com.ucucraft.countries.path.PathBranch title = registry.title(country);
        String blocked = null;
        if (country.getPathNodes().isEmpty()) {
            blocked = "ui-tree-respec-nothing";
        } else if (!country.getWars().isEmpty() || !country.getPendingWars().isEmpty()) {
            blocked = "ui-tree-respec-war";
        }
        return new OwnTree(title != null ? services.messages.parse(title.display()) : null, registry.titlePicks(),
                registry.pointsLeft(country), registry.points(country),
                registry.leaderOnly() && !country.isLeader(viewer) ? "ui-leader-only" : null,
                services.paths.freeRespec(country), services.paths.costText(),
                services.paths.cost().stream().map(stack -> new ItemAmount(material(stack.getType()), itemName(stack.getType()),
                        stack.getAmount())).toList(),
                services.paths.respecCooldownLeft(country), blocked);
    }

    private PathChoice choice(UUID viewer, Country country, Path own) {
        boolean repeatable = services.paths.registry().allowChange();
        String locked = null;
        if (country == null) {
            locked = "ui-path-no-country";
        } else if (services.paths.registry().leaderOnly() && !country.isLeader(viewer)) {
            locked = "ui-leader-only";
        } else if (own != null && !repeatable) {
            locked = !country.isFreePathChoice() ? "ui-path-change-locked"
                    : services.paths.canLeave(country) == com.ucucraft.countries.path.PathManager.LeaveResult.AT_WAR
                    ? "ui-path-change-war" : null;
        }
        return new PathChoice(locked, own != null, repeatable);
    }

    /** One node as the menu shows it; {@code country} is null on a path the viewer's country doesn't walk. */
    private PathNode node(Country country, Path path, List<com.ucucraft.countries.path.PathTier> branch,
                          com.ucucraft.countries.path.PathTier node) {
        com.ucucraft.countries.path.PathRegistry registry = services.paths.registry();
        NodeState state;
        if (country == null) {
            state = NodeState.BROWSE;
        } else if (country.getPathNodes().contains(node.getId())) {
            state = NodeState.TAKEN;
        } else if (registry.excluded(country, node)) {
            state = NodeState.EXCLUDED;
        } else if (node.getEraIndex() > country.getEraIndex()) {
            state = NodeState.LOCKED;
        } else if (!registry.reachable(country, node)) {
            state = NodeState.NEEDS_PARENT;
        } else {
            state = registry.pointsLeft(country) > 0 ? NodeState.OPEN : NodeState.NO_POINTS;
        }
        List<Integer> parents = new ArrayList<>();
        for (String id : node.getRequires()) {
            com.ucucraft.countries.path.PathTier parent = path.node(id);
            if (parent == null) {
                continue;
            }
            int index = branch.indexOf(parent);
            if (index >= 0) {
                parents.add(index);
            } else if (parent == path.getRoot()) {
                parents.add(PathNode.ROOT);
            }
        }
        return new PathNode(node.getId(), registry.milestones().indexOf(registry.milestone(node.getEraId())),
                services.messages.parse(node.getDisplay()), parsed(node.getDescription()), parents,
                state, node.getIcon().getKey().toString());
    }

    private List<Component> parsed(List<String> lines) {
        return lines.stream().map(line -> (Component) services.messages.parse(line)).toList();
    }

    private PathCard pathCard(Path path, Path own) {
        List<Component> description = new ArrayList<>();
        for (String line : path.getDescription()) {
            description.add(services.messages.parse(line));
        }
        return new PathCard(path.getId(), services.messages.parse(path.getDisplay()), description,
                own != null && own.getId().equalsIgnoreCase(path.getId()));
    }

    // ---- misc ----

    @Override
    public int nameMaxLength() {
        return services.config.nameMaxLength();
    }

    @Override
    public int mapPanRange() {
        return services.config.menuMapPanRange();
    }

    static String name(UUID id) {
        Player online = Bukkit.getPlayer(id);
        if (online != null) {
            return online.getName();
        }
        String name = Bukkit.getOfflinePlayer(id).getName();
        return name != null ? name : id.toString().substring(0, 8);
    }

    private static IconRef head(UUID id) {
        return IconRef.of("head:" + id);
    }

    private static IconRef material(Material material) {
        return IconRef.of("minecraft:" + id(material));
    }

    /** The item id without namespace; enum names match the ids. */
    private static String id(Material material) {
        return material.name().toLowerCase(java.util.Locale.ROOT);
    }

    /** The banner as an icon; the key changes whenever the pattern does, so the entity is re-sent then. */
    private static IconRef flag(Country country) {
        ItemStack flag = country.getFlag();
        if (flag == null) {
            return IconRef.of("minecraft:white_banner");
        }
        return new IconRef("flag:" + country.getId() + ":" + Integer.toHexString(flag.hashCode()), flag.clone());
    }
}
