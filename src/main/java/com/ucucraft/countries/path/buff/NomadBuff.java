package com.ucucraft.countries.path.buff;

/**
 * A country on the move. Country-wide, so it has no scope.
 *
 * @param buildingsFrom      era id from which buildings are asked for again; eras before it need none. Empty: never skipped
 * @param moveCooldownHours  how long the country waits between two /country move
 */
public record NomadBuff(String buildingsFrom, double moveCooldownHours) implements PathBuff {

    @Override
    public BuffScope scope() {
        return BuffScope.ALWAYS;
    }
}
