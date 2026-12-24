package com.ucucraft.countries.era;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import io.papermc.paper.event.entity.EntityEquipmentChangedEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.SmithItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import com.ucucraft.countries.Services;

/**
 * Holds back what the player's country has not reached yet. Crafting and smithing wait for the
 * era that unlocks the item. Placing and using (right-clicking with it on a block, the air or an
 * animal, hitting and mining with it, eating and wearing it, a totem saving its holder, opening the
 * block) wait only for the items in {@code settings.gate.use-and-place}, the redstone parts by
 * default, so looted gear works for anyone.
 */
public final class EraGateListener implements Listener {

    private final Services services;
    private final Map<UUID, Long> lastMessage = new HashMap<>();

    public EraGateListener(Services services) {
        this.services = services;
    }

    /** True when the player may not craft the stack; also sends the rate-limited notice. */
    private boolean cannotCraft(Player player, ItemStack stack) {
        if (stack == null || stack.getType().isAir()) {
            return false;
        }
        return forbidden(player, stack) || refuse(player, stack, services.eras.registry().requiredIndex(stack));
    }

    /** True when the player may not place or use the stack; also sends the rate-limited notice. */
    private boolean blocked(Player player, ItemStack stack) {
        if (stack == null || stack.getType().isAir()) {
            return false;
        }
        return refuse(player, stack, services.eras.registry().usageIndex(stack));
    }

    /** True when no era allows the stack; also sends the rate-limited notice. */
    private boolean forbidden(Player player, ItemStack stack) {
        if (!services.eras.registry().forbidden(stack)) {
            return false;
        }
        if (mayNotify(player)) {
            services.eraMessages.send(player, "era-never", "item", name(stack));
        }
        return true;
    }

    private boolean refuse(Player player, ItemStack stack, int need) {
        if (need <= 0 || services.eras.indexOf(player) >= need) {
            return false;
        }
        notifyLocked(player, name(stack), need);
        return true;
    }

    private boolean blocked(Player player, Material material) {
        if (material == null || material.isAir()) {
            return false;
        }
        int need = services.eras.registry().usageIndex(material);
        if (need <= 0 || services.eras.indexOf(player) >= need) {
            return false;
        }
        notifyLocked(player, "<lang:" + material.translationKey() + ">", need);
        return true;
    }

    /** The item's name as the player's client shows it: a custom name, or the translated vanilla one. */
    private static String name(ItemStack stack) {
        var meta = stack.getItemMeta();
        if (Unlock.customId(stack) != null && meta != null && meta.hasItemName()) {
            return MiniMessage.miniMessage().serialize(meta.itemName());
        }
        return "<lang:" + stack.getType().translationKey() + ">";
    }

    /** Whether a notice may be sent now; it then counts as sent. */
    private boolean mayNotify(Player player) {
        long now = System.currentTimeMillis();
        Long last = lastMessage.get(player.getUniqueId());
        if (last != null && now - last < services.eras.gateCooldownMs()) {
            return false;
        }
        lastMessage.put(player.getUniqueId(), now);
        return true;
    }

    private void notifyLocked(Player player, String item, int need) {
        if (!mayNotify(player)) {
            return;
        }
        Era required = services.eras.registry().byIndex(need);
        services.eraMessages.send(player, "era-locked",
                "item", item, "era", required != null ? required.getDisplay() : "?");
    }

    @EventHandler(ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (services.eras.gateEnabled("craft") && event.getWhoClicked() instanceof Player player
                && cannotCraft(player, event.getRecipe().getResult())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSmith(SmithItemEvent event) {
        if (services.eras.gateEnabled("craft") && event.getWhoClicked() instanceof Player player
                && cannotCraft(player, event.getInventory().getResult())) {
            event.setCancelled(true);
        }
    }

    /** Checks the item in hand as well as the block, so redstone dust and wall torches are caught. */
    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!services.eras.gateEnabled("place")) {
            return;
        }
        if (blocked(event.getPlayer(), event.getItemInHand()) || blocked(event.getPlayer(), event.getBlockPlaced().getType())) {
            event.setCancelled(true);
        }
    }

    /** Runs on right-clicks into the air too, which arrive already cancelled. */
    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        if (!services.eras.gateEnabled("use") || event.getAction() == Action.PHYSICAL) {
            return;
        }
        Player player = event.getPlayer();
        Block block = event.getClickedBlock();
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && block != null && event.useInteractedBlock() != Event.Result.DENY
                && opens(block.getType()) && !(player.isSneaking() && event.getItem() != null)
                && blocked(player, block.getType())) {
            // Only the block is refused: whatever is in hand can still be placed against it.
            event.setUseInteractedBlock(Event.Result.DENY);
        }
        if (event.getItem() != null && event.useItemInHand() != Event.Result.DENY && blocked(player, event.getItem())) {
            event.setUseItemInHand(Event.Result.DENY);
            event.setUseInteractedBlock(Event.Result.DENY);
        }
    }

    /** Blocks that do something when right-clicked: stations, containers, redstone parts. */
    @SuppressWarnings("deprecation")
    private static boolean opens(Material type) {
        return type.isInteractable();
    }

    /** Saddles, leads, name tags, horse armour, shears and buckets on animals. */
    @EventHandler(ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (services.eras.gateEnabled("use")
                && blocked(event.getPlayer(), event.getPlayer().getInventory().getItem(event.getHand()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (services.eras.gateEnabled("use") && blocked(event.getPlayer(), event.getItem())) {
            event.setCancelled(true);
        }
    }

    /** A totem the country has not reached does not save its holder. */
    @EventHandler(ignoreCancelled = true)
    public void onResurrect(EntityResurrectEvent event) {
        if (!(event.getEntity() instanceof Player player) || !services.eras.gateEnabled("use") || event.getHand() == null) {
            return;
        }
        if (blocked(player, player.getInventory().getItem(event.getHand()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMine(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (services.eras.gateEnabled("use") && blocked(player, player.getInventory().getItemInMainHand())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onEquip(EntityEquipmentChangedEvent event) {
        if (!(event.getEntity() instanceof Player player) || !services.eras.gateEnabled("use")) return;
        for (var slot : event.getEquipmentChanges().keySet()) {
            if (slot == EquipmentSlot.HEAD || slot == EquipmentSlot.CHEST
                    || slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET) {
                var inv = player.getInventory();
                var worn = inv.getItem(slot);
                if (worn != null && (forbidden(player, worn) || blocked(player, worn))) {
                    var returned = worn.clone();
                    inv.setItem(slot, null);
                    for (var excess : inv.addItem(returned).values()) player.getWorld().dropItemNaturally(player.getLocation(), excess);
                }
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (!services.eras.gateEnabled("use") || !(event.getDamager() instanceof Player player)) {
            return;
        }
        if (blocked(player, player.getInventory().getItemInMainHand())) {
            event.setCancelled(true);
        }
    }
}
