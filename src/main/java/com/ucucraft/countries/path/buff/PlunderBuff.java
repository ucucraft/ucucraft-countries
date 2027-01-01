package com.ucucraft.countries.path.buff;

/**
 * Raids and won battles make the next era cheaper. Country-wide, so it has no scope.
 *
 * @param perRaid              share taken off for robbing a country (0.03 = 3%)
 * @param perBattle            share taken off for a won battle
 * @param max                  most that can be taken off one era
 * @param targetCooldownHours  how long the same country counts only once
 */
public record PlunderBuff(double perRaid, double perBattle, double max, double targetCooldownHours) implements PathBuff {

    @Override
    public BuffScope scope() {
        return BuffScope.ALWAYS;
    }

    /** The saved-up share after one more gain. */
    public double after(double saved, double gain) {
        return Math.max(saved, Math.min(max, saved + gain));
    }
}
