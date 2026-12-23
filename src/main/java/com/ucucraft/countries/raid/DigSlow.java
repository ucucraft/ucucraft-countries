package com.ucucraft.countries.raid;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;

/**
 * Slows block breaking for raiders with a transient {@code block_break_speed} modifier. Transient
 * modifiers are never saved with the player, so one left behind by a crash or a logout is gone
 * the next time they join.
 */
final class DigSlow {

    private final NamespacedKey key;
    /** Players carrying the modifier, with the speed it was made for. */
    private final Map<UUID, Double> slowed = new HashMap<>();

    DigSlow(NamespacedKey key) {
        this.key = key;
    }

    /** Gives exactly these players the modifier for {@code speed} (0–1 of normal) and takes it from the rest. */
    void apply(Set<Player> slow, double speed) {
        for (Iterator<Map.Entry<UUID, Double>> it = slowed.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Double> e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) {
                it.remove();
            } else if (!slow.contains(p) || e.getValue() != speed) {
                remove(p);
                it.remove();
            }
        }
        for (Player p : slow) {
            if (slowed.containsKey(p.getUniqueId())) {
                continue;
            }
            AttributeInstance attribute = p.getAttribute(Attribute.BLOCK_BREAK_SPEED);
            if (attribute == null) {
                continue;
            }
            attribute.removeModifier(key);
            attribute.addTransientModifier(new AttributeModifier(key, speed - 1.0, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            slowed.put(p.getUniqueId(), speed);
        }
    }

    boolean slowed(Player player) {
        return slowed.containsKey(player.getUniqueId());
    }

    void clear() {
        for (UUID id : slowed.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                remove(p);
            }
        }
        slowed.clear();
    }

    private void remove(Player p) {
        AttributeInstance attribute = p.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (attribute != null) {
            attribute.removeModifier(key);
        }
    }
}
