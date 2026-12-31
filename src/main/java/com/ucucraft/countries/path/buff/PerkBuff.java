package com.ucucraft.countries.path.buff;

import java.util.Locale;

import org.bukkit.potion.PotionEffectType;

/**
 * A path effect that changes what an action does instead of adding to a number.
 * What each field means for a perk is listed in docs/PATHS.md.
 */
public record PerkBuff(Perk perk, double chance, double value, int limit, int seconds,
                       PotionEffectType potion, int amplifier, Victims victims, BuffScope scope) implements PathBuff {

    public enum Victims { HOSTILE, ANIMALS }

    public enum Perk {
        /** A charged melee hit puts a potion effect on the victim. */
        HIT_EFFECT(true),
        /** An arrow puts a potion effect on whoever it hits. */
        ARROW_EFFECT(true),
        /** Hitting with an arrow gives the shooter a potion effect. */
        ARROW_RUSH(true),
        /** The limit-th charged hit in a row on one target deals more. */
        COMBO(false),
        /** More damage to a target at full health. */
        OPENER(false),
        /** A melee attacker is thrown back by the shield they hit. */
        SHIELD_BASH(false),
        /** Blocking an arrow puts a potion effect on whoever shot it. */
        SHIELD_MARK(true),
        /** A killing blow leaves the player alive, once per cooldown. */
        LAST_STAND(false),
        ARROW_RETURN(false),
        /** Sculk doesn't hear the player. */
        SCULK_SILENCE(false),
        /** Monsters of up to value health don't pick the player as a target by themselves. */
        MOB_TRUCE(false),
        DOUBLE_LOOT(false),
        /** Monsters may drop an emerald. */
        BOUNTY(false),
        /** A villager trade doesn't use up stock. */
        FREE_TRADE(false),
        VEIN(false),
        TREE(false),
        /** Sneaking, mine a 3x3 face of plain stone. */
        TUNNEL(false),
        SMELT(false),
        /** A chime when a gem ore is near the stone just broken. */
        ORE_SENSE(false),
        /** A placed building block isn't used up. */
        REFUND(false),
        SOFT_LANDING(false),
        /** Broken blocks go straight into the inventory. */
        MAGNET(false),
        /** Tools skip wear. */
        TOOL_CARE(false),
        REPLANT(false),
        TWINS(false),
        /** Hunger drains slower. */
        THRIFT(false),
        /** A share of the levels stays after death. */
        KEEP_LEVELS(false),
        /** No natural monsters on the country's land. */
        QUIET_LAND(false),
        /** Strangers on the country's land glow. */
        INTRUDER_GLOW(false);

        private final boolean needsPotion;

        Perk(boolean needsPotion) {
            this.needsPotion = needsPotion;
        }

        public boolean needsPotion() {
            return needsPotion;
        }

        public static Perk of(String name) {
            try {
                return valueOf(name.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }
}
