package com.ucucraft.countries.path.buff;

import org.bukkit.entity.Enemy;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

/** A potion the player gets for a few seconds after killing something. */
public record OnKillBuff(PotionEffectType type, int amplifier, int seconds, Victims victims,
                         BuffScope scope) implements PathBuff {

    public enum Victims { ANY, PLAYERS, HOSTILE }

    public boolean matches(LivingEntity victim) {
        return switch (victims) {
            case ANY -> true;
            case PLAYERS -> victim instanceof Player;
            case HOSTILE -> victim instanceof Enemy || victim instanceof Player;
        };
    }
}
