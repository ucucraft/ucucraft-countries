package com.ucucraft.countries.path.buff;

/**
 * How the country's citizens fare in social rating. Country-wide: the scope may only use
 * at-war and at-peace.
 *
 * @param dailyBonus       rating added per day on top of {@code rating.gains.daily}
 * @param lossMultiplier   scales every rating loss of a citizen
 * @param treatyMultiplier scales the rating a treaty gives the citizens
 * @param floor            losses never take a citizen below this rating; 0 for no floor
 * @param tierBonus        the country's tier counts this many steps higher for grace and shields
 * @param namedAlerts      intrusion alerts on the country's land name the intruder
 */
public record StandingBuff(double dailyBonus, double lossMultiplier, double treatyMultiplier, double floor,
                           int tierBonus, boolean namedAlerts, BuffScope scope) implements PathBuff {
}
