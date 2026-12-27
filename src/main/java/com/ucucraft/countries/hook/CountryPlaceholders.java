package com.ucucraft.countries.hook;

import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.era.Era;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.path.Path;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

/**
 * Exposes country data to PlaceholderAPI. The identifier is configurable, so with
 * the default "country" the placeholders are %country%, %country_leader%, ...
 */
public final class CountryPlaceholders extends PlaceholderExpansion {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private final Services services;
    private final String identifier;

    public CountryPlaceholders(Services services) {
        this.services = services;
        this.identifier = services.config.placeholderIdentifier();
    }

    @Override
    public String getIdentifier() {
        return identifier;
    }

    @Override
    public String getAuthor() {
        return String.join(", ", services.plugin.getPluginMeta().getAuthors());
    }

    @Override
    public String getVersion() {
        return services.plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (player == null) {
            return null;
        }
        String key = params.toLowerCase();
        if ("here".equals(key)) {
            return here(player);
        }
        if ("here_state".equals(key)) {
            return hereState(player);
        }
        Country country = services.countries.getByPlayer(player.getUniqueId());
        if ("has_country".equals(key)) {
            return String.valueOf(country != null);
        }
        if ("tag".equals(key)) {
            return CountryTag.of(country, country != null && services.ratings.enabled()
                    ? colorCode(services.ratings.countryTier(country)) : "");
        }
        String personal = personal(player, key);
        if (personal != null) {
            return personal;
        }
        if (country == null) {
            return key.startsWith("country_rating") || key.equals("raid_state") ? "" : text("placeholder-no-country");
        }
        return switch (key) {
            case "", "name" -> country.getName();
            case "leader" -> country.getLeaderName();
            case "members" -> String.valueOf(country.getMembers().size());
            case "member_names" -> String.join(", ", country.getMemberNames());
            case "allies" -> String.valueOf(country.getAllies().size());
            case "wars" -> String.valueOf(country.getWars().size());
            case "era" -> eraDisplay(country);
            case "era_index" -> String.valueOf(country.getEraIndex());
            case "path" -> pathDisplay(country);
            case "path_id" -> country.hasPath() ? country.getPathId() : text("none");
            case "path_tiers" -> String.valueOf(services.paths.registry().unlocked(country).size());
            case "chunks" -> String.valueOf(services.claims.count(country.getId()));
            case "chunk_limit" -> limit(country);
            case "outposts" -> String.valueOf(services.claims.outpostCount(country.getId()));
            case "outpost_chunks" -> String.valueOf(services.claims.outpostChunks(country.getId()));
            case "alliance" -> {
                var alliance = services.alliances.of(country.getId());
                yield alliance != null ? alliance.getName() : text("none");
            }
            case "rank" -> legacy(services.ranks.of(country, player.getUniqueId()).display());
            case "country_rating" -> String.valueOf(Math.round(services.ratings.country(country)));
            case "country_rating_exact" -> String.format(java.util.Locale.ROOT, "%.1f", services.ratings.country(country));
            case "country_rating_tier" -> services.ratings.countryTier(country).id();
            case "country_rating_tier_display" -> legacy(services.ratings.countryTier(country).display());
            case "country_rating_color" -> colorCode(services.ratings.countryTier(country));
            case "raid_state" -> services.raids.state(country).id();
            case "raid_state_display" -> text("raid-state-" + services.raids.state(country).id());
            case "grace_left" -> left(services.raids.graceUntil(country));
            case "shield_left" -> left(country.getShieldUntil());
            case "intruders" -> String.valueOf(services.raids.intruders(country));
            case "defenders" -> String.valueOf(services.raids.defenders(country));
            default -> null;
        };
    }

    /** Placeholders about the player alone, which work without a country. */
    private String personal(OfflinePlayer player, String key) {
        return switch (key) {
            case "rating" -> String.valueOf(Math.round(services.ratings.get(player.getUniqueId())));
            case "rating_exact" -> String.format(java.util.Locale.ROOT, "%.1f", services.ratings.get(player.getUniqueId()));
            case "rating_tier" -> services.ratings.tier(player.getUniqueId()).id();
            case "rating_tier_display" -> legacy(services.ratings.tier(player.getUniqueId()).display());
            case "rating_color" -> colorCode(services.ratings.tier(player.getUniqueId()));
            case "afk" -> {
                Player online = player.getPlayer();
                yield String.valueOf(online != null && services.raids.afk().isAfk(online));
            }
            default -> null;
        };
    }

    private String hereState(OfflinePlayer player) {
        Player online = player.getPlayer();
        if (online == null) {
            return "";
        }
        Country owner = services.countries.getById(services.claims.ownerOf(ChunkPos.of(online.getLocation())));
        return owner != null ? services.raids.state(owner).id() : "";
    }

    private String left(long until) {
        long ms = until - System.currentTimeMillis();
        return ms > 0 ? com.ucucraft.countries.raid.Durations.format(ms) : "";
    }

    /** The tier's colour as a legacy code, such as §4, for tab and scoreboard plugins. */
    private String colorCode(com.ucucraft.countries.rating.RatingSettings.Tier tier) {
        net.kyori.adventure.text.format.TextColor color = parseColor(tier.color());
        if (color == null) {
            return "";
        }
        String coded = LEGACY.serialize(net.kyori.adventure.text.Component.text("x", color));
        return coded.substring(0, coded.length() - 1);
    }

    private static net.kyori.adventure.text.format.TextColor parseColor(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String name = raw.trim().toLowerCase(java.util.Locale.ROOT);
        if (name.startsWith("#")) {
            return net.kyori.adventure.text.format.TextColor.fromHexString(name);
        }
        return net.kyori.adventure.text.format.NamedTextColor.NAMES.value(name);
    }

    private String here(OfflinePlayer player) {
        Player online = player.getPlayer();
        if (online == null) {
            return text("claim-wilderness");
        }
        Country owner = services.countries.getById(services.claims.ownerOf(ChunkPos.of(online.getLocation())));
        return owner != null ? owner.getName() : text("claim-wilderness");
    }

    private String eraDisplay(Country country) {
        Era era = services.eras.eraOf(country);
        return era != null ? legacy(era.getDisplay()) : text("none");
    }

    private String pathDisplay(Country country) {
        Path path = services.paths.pathOf(country);
        return path != null ? legacy(path.getDisplay()) : text("none");
    }

    private String limit(Country country) {
        int limit = services.claims.limit(country);
        return limit == Integer.MAX_VALUE ? text("claim-unlimited") : String.valueOf(limit);
    }

    private String text(String key) {
        return legacy(services.messages.text(key));
    }

    /** Placeholder consumers expect legacy colour codes, not raw MiniMessage tags. */
    private String legacy(String miniMessage) {
        return LEGACY.serialize(MINI.deserialize(miniMessage));
    }
}
