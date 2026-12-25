package com.ucucraft.countries.battle;

import java.util.List;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.BannerMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import com.ucucraft.countries.Services;

/** The three items of a battle: the camp banner, the siege ladder and the white flag. */
public final class BattleItems {

    private static final String CAMP = "camp";
    private static final String LADDER = "ladder";
    private static final String FLAG = "flag";

    private final Services services;
    private final NamespacedKey kindKey;
    private final NamespacedKey battleKey;
    private final NamespacedKey campRecipe;
    private final NamespacedKey ladderRecipe;

    BattleItems(Services services) {
        this.services = services;
        this.kindKey = new NamespacedKey(services.plugin, "battle_item");
        this.battleKey = new NamespacedKey(services.plugin, "battle_id");
        this.campRecipe = new NamespacedKey(services.plugin, "camp_banner");
        this.ladderRecipe = new NamespacedKey(services.plugin, "siege_ladder");
    }

    public ItemStack campBanner(int amount) {
        ItemStack item = item(Material.RED_BANNER, amount, CAMP, "battle-camp-item-");
        BannerMeta meta = (BannerMeta) item.getItemMeta();
        meta.setPatterns(List.of(new Pattern(DyeColor.BLACK, PatternType.BORDER), new Pattern(DyeColor.YELLOW, PatternType.CROSS)));
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack siegeLadder(int amount) {
        return item(Material.LADDER, amount, LADDER, "battle-ladder-item-");
    }

    public ItemStack whiteFlag(int battle) {
        ItemStack item = item(Material.WHITE_BANNER, 1, FLAG, "battle-flag-item-");
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(battleKey, PersistentDataType.INTEGER, battle);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack item(Material material, int amount, String kind, String key) {
        ItemStack item = new ItemStack(material, Math.max(1, Math.min(64, amount)));
        ItemMeta meta = item.getItemMeta();
        meta.itemName(services.messages.component(key + "name"));
        meta.lore(List.of(services.messages.component(key + "lore-1"), services.messages.component(key + "lore-2")));
        meta.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(kindKey, PersistentDataType.STRING, kind);
        item.setItemMeta(meta);
        return item;
    }

    private boolean is(ItemStack item, String kind) {
        return item != null && (item.getType() == Material.RED_BANNER || item.getType() == Material.LADDER
                || item.getType() == Material.WHITE_BANNER) && item.hasItemMeta()
                && kind.equals(item.getItemMeta().getPersistentDataContainer().get(kindKey, PersistentDataType.STRING));
    }

    public boolean isCampBanner(ItemStack item) {
        return is(item, CAMP);
    }

    public boolean isSiegeLadder(ItemStack item) {
        return is(item, LADDER);
    }

    public boolean isWhiteFlag(ItemStack item) {
        return is(item, FLAG);
    }

    /** The battle a white flag belongs to, or -1. */
    public int battleOf(ItemStack flag) {
        Integer id = flag.getItemMeta().getPersistentDataContainer().get(battleKey, PersistentDataType.INTEGER);
        return id != null ? id : -1;
    }

    /** (Re)registers both recipes from config; none while battles are off. */
    void registerRecipes(BattleSettings settings) {
        unregisterRecipes();
        if (settings.enabled()) {
            register(campRecipe, campBanner(1), settings.camp().recipe(), "battle.camp.recipe");
            register(ladderRecipe, siegeLadder(1), settings.ladder().recipe(), "battle.ladder.recipe");
        }
    }

    private void register(NamespacedKey key, ItemStack result, BattleSettings.Recipe r, String path) {
        if (r.isEmpty()) {
            return;
        }
        try {
            ShapedRecipe recipe = new ShapedRecipe(key, result);
            recipe.shape(r.shape().toArray(String[]::new));
            for (Map.Entry<Character, Material> e : r.ingredients().entrySet()) {
                recipe.setIngredient(e.getKey(), e.getValue());
            }
            Bukkit.addRecipe(recipe);
        } catch (IllegalArgumentException | IllegalStateException e) {
            services.plugin.getLogger().warning(path + " is invalid, the item can't be crafted: " + e.getMessage());
        }
    }

    void unregisterRecipes() {
        Bukkit.removeRecipe(campRecipe);
        Bukkit.removeRecipe(ladderRecipe);
    }
}
