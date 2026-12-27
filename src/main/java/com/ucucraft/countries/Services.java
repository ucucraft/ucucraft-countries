package com.ucucraft.countries;

import org.bukkit.plugin.Plugin;

import com.ucucraft.countries.claim.ClaimManager;
import com.ucucraft.countries.config.Messages;
import com.ucucraft.countries.config.PluginConfig;
import com.ucucraft.countries.era.EraManager;
import com.ucucraft.countries.manager.CountryManager;
import com.ucucraft.countries.manager.DiplomacyManager;
import com.ucucraft.countries.manager.InviteManager;
import com.ucucraft.countries.menu.Menus;
import com.ucucraft.countries.path.PathManager;
import com.ucucraft.countries.rank.RankRegistry;
import com.ucucraft.countries.vault.VaultManager;

public final class Services {

    public final Plugin plugin;
    public final PluginConfig config;
    public final Messages messages;
    public final Messages eraMessages;
    public final Messages pathMessages;
    public final CountryManager countries;
    public final InviteManager invites;
    public final DiplomacyManager diplomacy;
    public final EraManager eras;
    public final PathManager paths;
    public final VaultManager vaults;
    public final ClaimManager claims;
    public final RankRegistry ranks;
    /** Set once the commands exist, since menu actions run through them. */
    public Menus menus;
    /** Raid rules, ratings and the breach charge; set during enable, before listeners register. */
    public com.ucucraft.countries.raid.RaidManager raids;
    public com.ucucraft.countries.rating.RatingManager ratings;
    public com.ucucraft.countries.relic.RelicManager relics;
    public com.ucucraft.countries.raid.BreachCharge breach;
    public com.ucucraft.countries.claim.ClaimProtectionListener protection;
    /** Land of the server itself, such as the camps where players start. */
    public com.ucucraft.countries.claim.ServerLand serverLand = com.ucucraft.countries.claim.ServerLand.NONE;
    public com.ucucraft.countries.alliance.AllianceManager alliances;
    /** Arranged battles; set during enable, before listeners register. */
    public com.ucucraft.countries.battle.BattleManager battles;
    /** Era buildings: the room check, staff tickets and approvals. */
    public com.ucucraft.countries.era.building.BuildingService buildings;

    public Services(Plugin plugin, PluginConfig config, Messages messages, Messages eraMessages,
                    Messages pathMessages, CountryManager countries, InviteManager invites,
                    DiplomacyManager diplomacy, EraManager eras, PathManager paths,
                    VaultManager vaults, ClaimManager claims, RankRegistry ranks) {
        this.plugin = plugin;
        this.config = config;
        this.messages = messages;
        this.eraMessages = eraMessages;
        this.pathMessages = pathMessages;
        this.countries = countries;
        this.invites = invites;
        this.diplomacy = diplomacy;
        this.eras = eras;
        this.paths = paths;
        this.vaults = vaults;
        this.claims = claims;
        this.ranks = ranks;
    }
}
