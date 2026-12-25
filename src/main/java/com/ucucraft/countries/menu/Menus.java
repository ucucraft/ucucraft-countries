package com.ucucraft.countries.menu;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.command.CountryCommand;
import com.ucucraft.countries.config.Feedback;
import com.ucucraft.countries.menu.screen.CountriesScreen;
import com.ucucraft.countries.menu.screen.HallScreen;
import com.ucucraft.countries.menu.screen.LandScreen;
import com.ucucraft.countries.menu.screen.TreasuryScreen;
import com.ucucraft.countries.menu.view.MenuContext;
import com.ucucraft.countries.menu.view.MenuData;
import com.ucucraft.countries.command.sub.VaultSub;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.rank.RankPermission;
import com.ucucraft.countries.vault.CountryVault;
import com.ucucraft.ui.paper.MenuHost;
import com.ucucraft.ui.paper.MenuTile;
import com.ucucraft.ui.paper.OverlaySettings;
import com.ucucraft.ui.paper.PaperUi;
import com.ucucraft.ui.paper.UiConfigLoader;
import com.ucucraft.ui.session.Kit;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiConfig;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;

/**
 * The Charter Hall: every country screen starts here. Menus float in front of the player (see
 * com.ucucraft.ui); actions run the same subcommands as chat, and whatever they would print
 * shows up as a toast on the panel.
 */
public final class Menus implements Listener, MenuHost {

    final Services services;
    private final CountryCommand commands;
    private final MenuData data;
    private final MenuContext.Lang lang;
    private final MenuContext.Actions actions;
    private final PaperUi paper;
    private final MapColors colors = new MapColors();
    /** Tiles other plugins added to the hall, by id, in the order they came. */
    private final Map<String, MenuTile> tiles = new java.util.LinkedHashMap<>();

    public Menus(Services services, CountryCommand commands) {
        this.services = services;
        this.commands = commands;
        this.data = new LiveMenuData(services, colors, tiles::values);
        this.lang = new MenuContext.Lang() {
            @Override
            public Component t(String key, String... placeholders) {
                return services.messages.component(key, placeholders);
            }

            @Override
            public String raw(String key, String... placeholders) {
                return services.messages.text(key, placeholders);
            }
        };
        this.actions = new MenuContext.Actions() {
            @Override
            public List<Component> run(UUID viewer, String... args) {
                Player player = Bukkit.getPlayer(viewer);
                return player == null ? List.of() : Menus.this.run(player, args);
            }

            @Override
            public List<Component> take(UUID viewer, int slot, String expected, boolean half) {
                Player player = Bukkit.getPlayer(viewer);
                return player == null ? List.of() : Menus.this.take(player, slot, expected, half);
            }

            @Override
            public List<Component> store(UUID viewer, int inventorySlot, boolean half) {
                Player player = Bukkit.getPlayer(viewer);
                return player == null ? List.of() : Menus.this.store(player, inventorySlot, half);
            }
        };
        UiConfig config = loadConfig();
        this.paper = new PaperUi(services.plugin, config, OverlaySettings.load(
                YamlConfiguration.loadConfiguration(new File(services.plugin.getDataFolder(), "ui.yml"))));
        applyTexts();
        services.plugin.getServer().getPluginManager().registerEvents(this, services.plugin);
        colors.start(services.plugin);
    }

    // ---- entry points used by commands ----

    public void hub(Player player) {
        open(player, null);
    }

    public void registry(Player player) {
        open(player, CountriesScreen::new);
    }

    public void land(Player player) {
        open(player, LandScreen::new);
    }

    public void shrine(Player player) {
        open(player, com.ucucraft.countries.menu.screen.ShrineScreen::new);
    }

    public void treasury(Player player) {
        ledger(player, 1);
    }

    public void ledger(Player player, int page) {
        open(player, c -> new TreasuryScreen(c, page));
    }

    /** The menu framework, for the self test and admin tools. */
    public PaperUi paper() {
        return paper;
    }

    public MenuData data() {
        return data;
    }

    /** A context for this viewer, as the screens get it. */
    public MenuContext context(UUID viewer) {
        return new MenuContext(viewer, data, actions, lang, new Kit(paper.config().theme()), HallScreen::new);
    }

    /** Runs the menu self test; live also puts the sender's own menu through its paces. */
    public void selfTest(org.bukkit.command.CommandSender sender, boolean live) {
        new MenuSelfTest(this, sender).run(live);
    }

    /** Rereads ui.yml; menus opened from now on use it. */
    public void reload() {
        paper.reload(loadConfig());
        applyTexts();
    }

    public void shutdown() {
        paper.shutdown();
        colors.stop();
    }

    /** Opens the hall, then the given screen on top of it so going back leads to the hall. */
    private void open(Player player, Function<MenuContext, Screen> then) {
        MenuContext context = context(player.getUniqueId());
        UiSession session = openMenu(player, new HallScreen(context));
        if (session != null && then != null) session.push(then.apply(context));
    }

    @Override
    public boolean canOpen(Player player) {
        return paper.canOpen(player);
    }

    @Override
    public UiSession openMenu(Player player, Screen root) {
        PaperUi.OpenResult result = paper.open(player, root, texts());
        if (!result.opened()) {
            services.messages.send(player, "ui-open-" + result.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-'));
            return null;
        }
        return paper.session(player);
    }

    @Override
    public UiSession currentMenu(Player player) {
        return paper.session(player);
    }

    @Override
    public void addTile(MenuTile tile) {
        tiles.put(tile.id(), tile);
    }

    @Override
    public void removeTile(String id) {
        tiles.remove(id);
    }

    /** A disabled plugin's tiles would lead into classes that are gone. */
    @EventHandler
    public void onPluginDisable(org.bukkit.event.server.PluginDisableEvent event) {
        tiles.values().removeIf(tile -> tile.owner().equals(event.getPlugin()));
    }

    // ---- shared plumbing ----

    /** Runs /country with these arguments and returns what it would have said in chat. */
    List<Component> run(Player player, String... args) {
        return Feedback.capture(player, () -> commands.dispatch(player, args));
    }

    /**
     * Moves a vault stack, or half of it, into the player's inventory. The screen names the stack
     * it showed; when someone else moved it in the meantime nothing happens.
     */
    List<Component> take(Player player, int slot, String expected, boolean half) {
        return Feedback.capture(player, () -> {
            Country country = services.countries.getByPlayer(player.getUniqueId());
            if (country == null || !services.ranks.can(country, player.getUniqueId(), RankPermission.WITHDRAW)) {
                services.eraMessages.send(player, "vault-no-withdraw");
                return;
            }
            if (services.battles.spoils().sealed(country)) {
                services.messages.send(player, "battle-vault-sealed");
                return;
            }
            CountryVault vault = services.vaults.get(country);
            ItemStack stack = slot >= 0 && slot < vault.size() ? vault.get(slot) : null;
            if (stack == null || !LiveMenuData.stackIcon(stack).key().equals(expected)) {
                services.messages.send(player, "menu-ledger-moved");
                return;
            }
            String name = LiveMenuData.stackName(stack);
            int amount = half ? (stack.getAmount() + 1) / 2 : stack.getAmount();
            int moved = vault.transferTo(slot, amount, player.getInventory());
            if (moved > 0) {
                services.vaults.save();
                services.eraMessages.send(player, "vault-withdrawn", "amount", String.valueOf(moved), "item", name);
            }
            if (moved < amount) {
                services.eraMessages.send(player, "vault-inventory-full");
            }
        });
    }

    /** Stores the stack in this inventory slot (0-35), or half of it, like vault deposit. */
    List<Component> store(Player player, int inventorySlot, boolean half) {
        return Feedback.capture(player, () -> {
            Country country = services.countries.getByPlayer(player.getUniqueId());
            if (country == null) {
                commands.dispatch(player, "vault");
                return;
            }
            ItemStack stack = player.getInventory().getItem(inventorySlot);
            if (stack == null || stack.getType().isAir()) {
                return;
            }
            VaultSub.store(services, player, country, inventorySlot,
                    half ? (stack.getAmount() + 1) / 2 : Integer.MAX_VALUE);
        });
    }

    private UiConfig loadConfig() {
        File file = new File(services.plugin.getDataFolder(), "ui.yml");
        if (!file.exists()) {
            services.plugin.saveResource("ui.yml", false);
        }
        return UiConfigLoader.load(YamlConfiguration.loadConfiguration(file), services.plugin.getLogger());
    }

    private void applyTexts() {
        paper.texts(new PaperUi.PromptTexts(lang.t("ui-prompt-confirm"), lang.t("ui-prompt-cancel")));
    }

    private UiSession.Texts texts() {
        return new UiSession.Texts(lang.t("ui-chrome-back"), lang.t("ui-chrome-close"), lang.t("ui-chrome-cancel"),
                lang.t("ui-chrome-hints"), lang.t("ui-chrome-suspended"), lang.t("ui-chrome-modal"),
                lang.t("ui-chrome-separator"));
    }
}
