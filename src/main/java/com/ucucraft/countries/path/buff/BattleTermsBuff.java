package com.ucucraft.countries.path.buff;

/**
 * How soon the country may attack in a battle. Country-wide: the scope may only use at-war and
 * at-peace.
 *
 * @param noticeMultiplier    scales how far ahead the country has to arrange a battle
 * @param cooldownMultiplier  scales the break its target gets after the last battle
 */
public record BattleTermsBuff(double noticeMultiplier, double cooldownMultiplier, BuffScope scope) implements PathBuff {
}
