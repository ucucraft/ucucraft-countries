package com.ucucraft.countries.era.building;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Door;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.command.AdminCommand;
import com.ucucraft.countries.config.Messages;
import com.ucucraft.countries.era.Era;
import com.ucucraft.countries.era.requirement.Requirement;
import com.ucucraft.countries.model.Country;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/**
 * Checks the building a citizen stands in against what the next era asks for. A building with
 * {@code review: auto} counts the moment it passes; one with {@code review: staff} opens a ticket
 * and counts once staff approve it with {@code /country admin complete <country> building:<id>}.
 */
public final class BuildingService {

    public static final String CRITERIA_PREFIX = "building:";

    private final Services services;

    public BuildingService(Services services) {
        this.services = services;
    }

    private Messages lang() {
        return services.eraMessages;
    }

    private ConfigurationSection settings() {
        ConfigurationSection section = services.eras.registry().config().getConfigurationSection("settings.buildings");
        return section != null ? section : new org.bukkit.configuration.MemoryConfiguration();
    }

    /** The next era's building requirements the country hasn't met yet. */
    public List<BuildingRequirement> pending(Country country) {
        List<BuildingRequirement> out = new ArrayList<>();
        Era next = services.eras.nextEra(country);
        if (next == null) return out;
        for (Requirement requirement : next.getRequirements()) {
            if (requirement instanceof BuildingRequirement building && !building.isMet(country)) out.add(building);
        }
        return out;
    }

    private List<BuildingRequirement> all(Country country) {
        List<BuildingRequirement> out = new ArrayList<>();
        Era next = services.eras.nextEra(country);
        if (next == null) return out;
        for (Requirement requirement : next.getRequirements()) {
            if (requirement instanceof BuildingRequirement building) out.add(building);
        }
        return out;
    }

    /** /country building: scans where the player stands and counts or sends the first building that fits. */
    public void check(Player player) {
        Country country = services.countries.getByPlayer(player.getUniqueId());
        if (country == null) {
            lang().send(player, "era-no-country");
            return;
        }
        if (all(country).isEmpty()) {
            lang().send(player, "building-none");
            return;
        }
        List<BuildingRequirement> pending = pending(country);
        if (pending.isEmpty()) {
            lang().send(player, "building-all-done");
            return;
        }
        int maxVolume = maxVolume();
        Location at = player.getLocation();
        BuildingSpec.Groups groups = services.eras.registry().buildingGroups();
        RoomScanner.Room room = RoomScanner.scan(grid(at.getWorld(), country.getId()),
                at.getBlockX(), at.getBlockY(), at.getBlockZ(), maxVolume, groups.of("stone"));
        switch (room.problem()) {
            case SOLID_START -> lang().send(player, "building-solid-start");
            case OPEN -> lang().send(player, "building-open", "max", String.valueOf(maxVolume));
            case FOREIGN_LAND -> lang().send(player, "building-foreign");
            case UNLOADED -> lang().send(player, "building-unloaded");
            case NONE -> fit(player, country, room, pending, groups, at);
        }
    }

    private void fit(Player player, Country country, RoomScanner.Room room, List<BuildingRequirement> pending,
                     BuildingSpec.Groups groups, Location at) {
        List<BuildingSpec> shortOf = new ArrayList<>();
        for (BuildingRequirement requirement : pending) {
            BuildingSpec spec = requirement.spec();
            if (counted(country, spec, room)) {
                lang().send(player, "building-same", "building", spec.display());
                return;
            }
            if (!spec.missing(room, groups).isEmpty()) {
                shortOf.add(spec);
                continue;
            }
            String site = site(at);
            if (!spec.staff()) {
                country.getBuildingSites().computeIfAbsent(spec.id(), k -> new ArrayList<>()).add(site);
                services.countries.save();
                lang().send(player, "building-counted", "building", spec.display(), "progress", requirement.progress(country));
                services.eras.checkAuto(country);
                return;
            }
            if (country.getBuildingReviews().containsKey(spec.id())) {
                lang().send(player, "building-review-waiting", "building", spec.display());
                return;
            }
            country.getBuildingReviews().put(spec.id(), new Country.BuildingReview(site, System.currentTimeMillis(), player.getName()));
            services.countries.save();
            requestReview(player, country, spec, room, groups, at);
            lang().send(player, "building-review-sent", "building", spec.display());
            return;
        }
        for (BuildingSpec spec : shortOf) {
            lang().send(player, "building-missing-header", "building", spec.display());
            for (BuildingSpec.Shortfall gap : spec.missing(room, groups)) {
                lang().sendRaw(player, "building-missing-line", "what", name(gap.what()),
                        "have", String.valueOf(gap.have()), "need", gap.what().equals("stone") ? gap.need() + "%" : String.valueOf(gap.need()));
            }
        }
    }

    /** True when one of this building's counted sites lies inside the room, so it can't count twice. */
    private static boolean counted(Country country, BuildingSpec spec, RoomScanner.Room room) {
        for (String site : country.sitesOf(spec.id())) {
            String[] parts = site.split(";");
            if (parts.length != 4) continue;
            try {
                if (room.contains(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]))) return true;
            } catch (NumberFormatException ignored) {
                // "staff" or a hand-edited site never matches
            }
        }
        return false;
    }

    private void requestReview(Player player, Country country, BuildingSpec spec, RoomScanner.Room room,
                               BuildingSpec.Groups groups, Location at) {
        Era next = services.eras.nextEra(country);
        String era = next == null ? "" : plain(next.getDisplay());
        String where = at.getWorld().getName() + " " + at.getBlockX() + " " + at.getBlockY() + " " + at.getBlockZ();
        String message = plain(lang().text("building-ticket", "country", country.getName(), "building", plain(spec.display()),
                "era", era, "summary", plain(needs(spec, room, groups)), "site", where, "id", CRITERIA_PREFIX + spec.id()));
        String command = settings().getString("ticket-command", "ticket create country {message}");
        boolean sent = false;
        if (!command.isBlank() && Bukkit.getPluginManager().isPluginEnabled(settings().getString("ticket-plugin", "UcucraftTickets"))) {
            sent = player.performCommand(command.replace("{message}", message));
        }
        if (!sent) {
            services.plugin.getLogger().info("Building review: " + message);
            for (Player staff : Bukkit.getOnlinePlayers()) {
                if (staff.hasPermission(AdminCommand.ADMIN + ".criteria")) {
                    lang().send(staff, "building-review-staff", "country", country.getName(), "building", spec.display(),
                            "site", where, "id", CRITERIA_PREFIX + spec.id());
                }
            }
        }
    }

    /** What the room has against what the building asks, e.g. "floor tiles 52/48, bell 1/1". */
    private String needs(BuildingSpec spec, RoomScanner.Room room, BuildingSpec.Groups groups) {
        List<String> parts = new ArrayList<>();
        if (spec.floor() > 0) parts.add(name("floor") + " " + room.floor() + "/" + spec.floor());
        if (spec.stone() > 0) parts.add(name("stone") + " " + room.stonePercent() + "%/" + spec.stone() + "%");
        for (Map.Entry<String, Integer> need : spec.needs().entrySet()) {
            parts.add(name(need.getKey()) + " " + room.count(groups.of(need.getKey())) + "/" + need.getValue());
        }
        return String.join(", ", parts);
    }

    /** /country building info: every building of the next era with what it asks for. */
    public void info(Player player) {
        Country country = services.countries.getByPlayer(player.getUniqueId());
        if (country == null) {
            lang().send(player, "era-no-country");
            return;
        }
        List<BuildingRequirement> all = all(country);
        if (all.isEmpty()) {
            lang().send(player, "building-none");
            return;
        }
        Era next = services.eras.nextEra(country);
        lang().sendRaw(player, "building-info-header", "era", next.getDisplay());
        for (BuildingRequirement requirement : all) {
            lang().sendRaw(player, requirement.isMet(country) ? "era-req-met" : "era-req-unmet",
                    "text", requirement.describe(lang(), country));
            lang().sendRaw(player, "building-info-needs", "needs", wants(requirement.spec()));
        }
        lang().sendRaw(player, "building-info-hint");
    }

    /** What a building asks for, e.g. "6 floor tiles, bed, door, crafting table". */
    public String wants(BuildingSpec spec) {
        List<String> parts = new ArrayList<>();
        if (spec.count() > 1) parts.add(lang().text("building-need-count", "amount", String.valueOf(spec.count())));
        if (spec.floor() > 0) parts.add(lang().text("building-need-floor", "amount", String.valueOf(spec.floor())));
        for (Map.Entry<String, Integer> need : spec.needs().entrySet()) {
            parts.add(need.getValue() > 1
                    ? lang().text("building-need-many", "name", name(need.getKey()), "amount", String.valueOf(need.getValue()))
                    : name(need.getKey()));
        }
        if (spec.stone() > 0) parts.add(lang().text("building-need-stone", "amount", String.valueOf(spec.stone())));
        return String.join(", ", parts);
    }

    /** The most blocks of air a room may hold before it counts as open. */
    public int maxVolume() {
        return Math.max(64, settings().getInt("max-volume", 4000));
    }

    /** What players call a block group, or "floor" or "stone". */
    public String name(String what) {
        return switch (what) {
            case "floor" -> lang().text("building-floor");
            case "stone" -> lang().text("building-stone");
            default -> lang().has("building-block-" + what) ? lang().text("building-block-" + what) : what.replace('_', ' ');
        };
    }

    /** Admin approval: counts a building that waits for staff (or one staff vouch for without a check). */
    public boolean approve(Country country, String id) {
        BuildingRequirement requirement = pendingById(country, id);
        if (requirement == null) return false;
        Country.BuildingReview review = country.getBuildingReviews().remove(id);
        country.getBuildingSites().computeIfAbsent(id, k -> new ArrayList<>()).add(review == null ? "staff" : review.site());
        services.countries.save();
        tellMembers(country, "building-approved", requirement.spec().display());
        services.eras.checkAuto(country);
        return true;
    }

    /** Admin rejection: drops a waiting check, or else the last counted site of that building. */
    public boolean reject(Country country, String id) {
        BuildingSpec spec = services.eras.registry().buildings().get(id);
        if (spec == null) return false;
        if (country.getBuildingReviews().remove(id) == null) {
            List<String> sites = country.getBuildingSites().get(id);
            if (sites == null || sites.isEmpty()) return false;
            sites.remove(sites.size() - 1);
            if (sites.isEmpty()) country.getBuildingSites().remove(id);
        }
        services.countries.save();
        tellMembers(country, "building-rejected", spec.display());
        return true;
    }

    private BuildingRequirement pendingById(Country country, String id) {
        for (BuildingRequirement requirement : pending(country)) {
            if (requirement.spec().id().equalsIgnoreCase(id)) return requirement;
        }
        return null;
    }

    /** Criteria ids staff may complete now: every building of the next era not yet counted. */
    public List<String> completable(Country country) {
        List<String> ids = new ArrayList<>();
        for (BuildingRequirement requirement : pending(country)) ids.add(CRITERIA_PREFIX + requirement.spec().id());
        return ids;
    }

    /** Criteria ids staff may revoke: buildings waiting for staff or already counted. */
    public List<String> revocable(Country country) {
        List<String> ids = new ArrayList<>();
        for (String id : country.getBuildingReviews().keySet()) ids.add(CRITERIA_PREFIX + id);
        for (String id : country.getBuildingSites().keySet()) {
            if (!ids.contains(CRITERIA_PREFIX + id)) ids.add(CRITERIA_PREFIX + id);
        }
        return ids;
    }

    private void tellMembers(Country country, String key, String building) {
        for (UUID member : country.getMembers()) {
            Player online = Bukkit.getPlayer(member);
            if (online != null) lang().send(online, key, "building", building);
        }
    }

    public void tell(CommandSender sender, String key, String... placeholders) {
        lang().send(sender, key, placeholders);
    }

    private static String site(Location at) {
        return at.getWorld().getName() + ";" + at.getBlockX() + ";" + at.getBlockY() + ";" + at.getBlockZ();
    }

    private String plain(String miniMessage) {
        return PlainTextComponentSerializer.plainText().serialize(lang().parse(miniMessage));
    }

    private RoomScanner.Grid grid(World world, UUID countryId) {
        return new RoomScanner.Grid() {
            @Override
            public RoomScanner.Cell at(int x, int y, int z) {
                if (y < world.getMinHeight() || y >= world.getMaxHeight() || !world.isChunkLoaded(x >> 4, z >> 4)) return null;
                Block block = world.getBlockAt(x, y, z);
                Material material = block.getType();
                BlockData data = block.getBlockData();
                boolean open = !material.isSolid();
                boolean full = material.isOccluding();
                if (data instanceof Bed bed && bed.getPart() == Bed.Part.FOOT) {
                    return new RoomScanner.Cell(material, open, full, bed.getFacing().getModX(), 0, bed.getFacing().getModZ());
                }
                if (data instanceof Door door && door.getHalf() == org.bukkit.block.data.Bisected.Half.TOP) {
                    return new RoomScanner.Cell(material, open, full, 0, -1, 0);
                }
                return new RoomScanner.Cell(material, open, full);
            }

            @Override
            public boolean own(int x, int z) {
                return countryId.equals(services.claims.ownerOf(new ChunkPos(world.getName(), x >> 4, z >> 4)));
            }
        };
    }
}
