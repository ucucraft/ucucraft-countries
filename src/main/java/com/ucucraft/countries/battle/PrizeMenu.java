package com.ucucraft.countries.battle;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.kyori.adventure.text.Component;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.battle.Spoils.Choice;
import com.ucucraft.countries.battle.Spoils.Prize;
import com.ucucraft.countries.claim.ClaimManager;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.raid.Durations;
import com.ucucraft.countries.vault.CountryVault;

/** The winner's chest menus: vault or land, then the loser's vault, or a map of the loser's chunks. */
public final class PrizeMenu implements Listener {

    private static final int ROWS = 5;
    private static final int COLUMNS = 9;
    private static final int AREA = ROWS * COLUMNS;
    private static final int PAN = 3;

    private enum Page { CHOOSE, VAULT, LAND }

    private static final class View implements InventoryHolder {
        final Prize prize;
        final Page page;
        Inventory inventory;
        /** First vault slot shown, or the map's middle chunk. */
        int from;
        ChunkPos middle;

        View(Prize prize, Page page) {
            this.prize = prize;
            this.page = page;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final Services services;
    private final Spoils spoils;

    PrizeMenu(Services services, Spoils spoils) {
        this.services = services;
        this.spoils = spoils;
    }

    /** /country battle prize */
    public void open(Player player) {
        Country own = services.countries.getByPlayer(player.getUniqueId());
        Prize p = own != null ? spoils.prizeOf(own.getId()) : null;
        if (p == null) {
            services.messages.send(player, "battle-prize-none");
        } else if (!spoils.mayChoose(player, p)) {
            services.messages.send(player, "battle-prize-leader");
        } else {
            open(player, p);
        }
    }

    void open(Player player, Prize p) {
        show(player, new View(p, p.choice == Choice.VAULT ? Page.VAULT : p.choice == Choice.LAND ? Page.LAND : Page.CHOOSE));
    }

    private void show(Player player, View view) {
        Country loser = services.countries.getById(view.prize.loser);
        view.inventory = Bukkit.createInventory(view, view.page == Page.CHOOSE ? 27 : AREA + COLUMNS,
                services.messages.component("battle-menu-title-" + view.page.name().toLowerCase(java.util.Locale.ROOT),
                        "country", loser.getName()));
        if (view.page == Page.LAND && view.middle == null) {
            view.middle = services.claims.claimsOf(loser.getId()).iterator().next();
        }
        draw(view);
        player.openInventory(view.inventory);
    }

    void close(Prize p) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof View view && view.prize == p) {
                Bukkit.getScheduler().runTask(services.plugin, () -> player.closeInventory());
            }
        }
    }

    // ---- drawing ----

    private ItemStack icon(Material material, String key, String... placeholders) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.itemName(services.messages.component("battle-menu-" + key, placeholders));
        List<Component> lore = new ArrayList<>();
        if (services.messages.has("battle-menu-" + key + "-lore")) {
            lore.add(services.messages.component("battle-menu-" + key + "-lore", placeholders));
        }
        meta.lore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }

    private void draw(View view) {
        Inventory inv = view.inventory;
        Prize p = view.prize;
        inv.clear();
        switch (view.page) {
            case CHOOSE -> {
                inv.setItem(11, icon(Material.CHEST, p.owed.isEmpty() ? "vault" : "vault-debt",
                        "amount", String.valueOf(p.items), "items", Spoils.list(p.owed)));
                inv.setItem(15, icon(p.chunks > 0 ? Material.GRASS_BLOCK : Material.BARRIER, p.chunks > 0 ? "land" : "no-land",
                        "amount", String.valueOf(p.chunks)));
                inv.setItem(22, clock(p));
            }
            case VAULT -> {
                CountryVault vault = services.vaults.get(services.countries.getById(p.loser));
                for (int i = 0; i < AREA && view.from + i < vault.size(); i++) {
                    ItemStack stack = vault.get(view.from + i);
                    inv.setItem(i, stack != null ? stack.clone() : null);
                }
                if (view.from > 0) {
                    inv.setItem(AREA, icon(Material.ARROW, "back"));
                }
                if (view.from + AREA < vault.size()) {
                    inv.setItem(AREA + 8, icon(Material.ARROW, "next"));
                }
                inv.setItem(AREA + 3, icon(Material.CHEST, "vault-left", "amount", String.valueOf(p.items)));
                inv.setItem(AREA + 4, clock(p));
                inv.setItem(AREA + 5, icon(Material.LIME_DYE, "vault-done"));
            }
            case LAND -> {
                for (int i = 0; i < AREA; i++) {
                    inv.setItem(i, cell(p, at(view, i)));
                }
                inv.setItem(AREA, icon(Material.ARROW, "west"));
                inv.setItem(AREA + 1, icon(Material.ARROW, "north"));
                inv.setItem(AREA + 7, icon(Material.ARROW, "south"));
                inv.setItem(AREA + 8, icon(Material.ARROW, "east"));
                inv.setItem(AREA + 3, icon(Material.GRASS_BLOCK, "land-left", "amount", String.valueOf(p.chunks)));
                inv.setItem(AREA + 4, clock(p));
                inv.setItem(AREA + 5, icon(Material.LIME_DYE, "land-done"));
            }
        }
    }

    private ItemStack clock(Prize p) {
        return icon(Material.CLOCK, "time", "left", Durations.format(Math.max(0, p.until - System.currentTimeMillis())));
    }

    private static ChunkPos at(View view, int slot) {
        return new ChunkPos(view.middle.world(), view.middle.x() + slot % COLUMNS - COLUMNS / 2, view.middle.z() + slot / COLUMNS - ROWS / 2);
    }

    private ItemStack cell(Prize p, ChunkPos pos) {
        UUID owner = services.claims.ownerOf(pos);
        String[] where = {"x", String.valueOf(pos.x() * 16 + 8), "z", String.valueOf(pos.z() * 16 + 8),
                "country", owner != null ? services.countries.getById(owner).getName() : ""};
        if (p.loser.equals(owner)) {
            return spoils.freeable(p, pos) ? icon(Material.LIME_STAINED_GLASS_PANE, "chunk-free", where)
                    : icon(Material.YELLOW_STAINED_GLASS_PANE, "chunk-inner", where);
        }
        return owner != null ? icon(Material.BLUE_STAINED_GLASS_PANE, "chunk-other", where)
                : icon(Material.GRAY_STAINED_GLASS_PANE, "chunk-wild", where);
    }

    // ---- clicking ----

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof View) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof View view)) {
            return;
        }
        event.setCancelled(true);
        Player player = (Player) event.getWhoClicked();
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= view.inventory.getSize() || view.inventory.getItem(slot) == null) {
            return;
        }
        Prize p = view.prize;
        if (!spoils.open(p) || !spoils.mayChoose(player, p)) {
            Bukkit.getScheduler().runTask(services.plugin, () -> player.closeInventory());
            return;
        }
        switch (view.page) {
            case CHOOSE -> choose(player, p, slot);
            case VAULT -> vault(player, view, slot, event.isRightClick());
            case LAND -> land(player, view, slot);
        }
        if (spoils.open(p) && view.page != Page.CHOOSE) {
            draw(view);
        }
    }

    private void choose(Player player, Prize p, int slot) {
        Page next = slot == 11 && spoils.offers(p, Choice.VAULT) ? Page.VAULT
                : slot == 15 && p.chunks > 0 && spoils.offers(p, Choice.LAND) ? Page.LAND : null;
        if (next == Page.VAULT && p.items == 0 && !spoils.both()) {
            click(player);
            spoils.takeDebt(p);
        } else if (next != null) {
            click(player);
            Bukkit.getScheduler().runTask(services.plugin, () -> {
                if (spoils.open(p)) {
                    show(player, new View(p, next));
                }
            });
        }
    }

    private void vault(Player player, View view, int slot, boolean half) {
        if (slot < AREA) {
            CountryVault vault = services.vaults.get(services.countries.getById(view.prize.loser));
            ItemStack stack = vault.get(view.from + slot);
            // Someone else of the winners may have taken it since the menu was drawn.
            if (stack == null || !stack.equals(view.inventory.getItem(slot))) {
                return;
            }
            int moved = spoils.take(view.prize, view.from + slot, half ? (stack.getAmount() + 1) / 2 : stack.getAmount());
            if (moved > 0) {
                player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6f, 1f);
            } else {
                services.messages.send(player, view.prize.items > 0 ? "battle-prize-full" : "battle-prize-spent");
            }
        } else if (slot == AREA) {
            view.from = Math.max(0, view.from - AREA);
            click(player);
        } else if (slot == AREA + 8) {
            view.from += AREA;
            click(player);
        } else if (slot == AREA + 5) {
            click(player);
            done(view.prize);
        }
    }

    private void land(Player player, View view, int slot) {
        if (slot < AREA) {
            ChunkPos pos = at(view, slot);
            if (!spoils.freeable(view.prize, pos)) {
                return;
            }
            ClaimManager.Result result = spoils.free(view.prize, pos);
            if (result == ClaimManager.Result.OK) {
                player.playSound(player.getLocation(), Sound.BLOCK_GRASS_BREAK, 1f, 0.8f);
            } else {
                services.messages.send(player, result == ClaimManager.Result.WOULD_SPLIT ? "battle-prize-split" : "battle-prize-spent");
            }
            return;
        }
        int dx = slot == AREA ? -PAN : slot == AREA + 8 ? PAN : 0;
        int dz = slot == AREA + 1 ? -PAN : slot == AREA + 7 ? PAN : 0;
        if (dx != 0 || dz != 0) {
            view.middle = new ChunkPos(view.middle.world(), view.middle.x() + dx, view.middle.z() + dz);
            click(player);
        } else if (slot == AREA + 5) {
            click(player);
            done(view.prize);
        }
    }

    /** With both prizes on offer, being done with one leads back to the other. */
    private void done(Prize p) {
        if (spoils.both() && p.items > 0 && p.chunks > 0) {
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (viewer.getOpenInventory().getTopInventory().getHolder(false) instanceof View v && v.prize == p) {
                    Bukkit.getScheduler().runTask(services.plugin, () -> show(viewer, new View(p, Page.CHOOSE)));
                }
            }
            return;
        }
        spoils.settle(p);
    }

    private static void click(Player player) {
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1f);
    }
}
