package com.ucucraft.countries.path.buff;

import java.util.List;

import org.bukkit.potion.PotionEffectType;

/** Activated buff, triggered with /country path use &lt;id&gt;. */
public record AbilityBuff(String id, String display, Target target, double radius,
                          long cooldownSeconds, boolean broadcast,
                          List<TimedPotion> effects, BuffScope scope,
                          boolean includeAllies, double shieldHours, double restoreRating) implements PathBuff {

    public AbilityBuff(String id, String display, Target target, double radius, long cooldownSeconds,
                       boolean broadcast, List<TimedPotion> effects, BuffScope scope) {
        this(id, display, target, radius, cooldownSeconds, broadcast, effects, scope, false, 0, 0);
    }

    /** Self abilities cool down per player, so one citizen never blocks another's. */
    public boolean perPlayer() {
        return target == Target.SELF;
    }

    /** Amnesty and the like: the user names a citizen to restore rating to. */
    public boolean needsPlayer() {
        return restoreRating > 0;
    }

    public enum Target { SELF, NEARBY, COUNTRY }

    public record TimedPotion(PotionEffectType type, int amplifier, int seconds) {
    }
}
