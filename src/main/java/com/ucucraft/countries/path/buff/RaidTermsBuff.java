package com.ucucraft.countries.path.buff;

/**
 * How others may raid or fight the country. Country-wide: the scope may only use at-war and
 * at-peace.
 *
 * @param shieldMultiplier      scales the shield the land gets after a raid
 * @param enemiesOnly           only countries at war with this one can raid it
 * @param warNoticeHours        a war declared on the country starts after this many hours
 * @param raiderLossMultiplier  scales the rating raiders lose on this country's land
 * @param offerSeconds          alliance invites and peace offers to or from the country last this long; 0 keeps the default
 */
public record RaidTermsBuff(double shieldMultiplier, boolean enemiesOnly, double warNoticeHours,
                            double raiderLossMultiplier, int offerSeconds, BuffScope scope) implements PathBuff {
}
