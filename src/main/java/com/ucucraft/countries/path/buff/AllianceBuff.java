package com.ucucraft.countries.path.buff;

import com.ucucraft.countries.model.Country;

/**
 * What the country's alliances are worth. Country-wide.
 *
 * @param chunksPerAlly   extra chunk allowance per alliance
 * @param eraCostPerAlly  era costs drop by this fraction per alliance (0.03 = 3%)
 * @param maxAllies       alliances counted for the two above; 0 for no limit
 * @param shareBuffs      allied citizens on this country's land get its buffs whose scope says at-peace
 */
public record AllianceBuff(int chunksPerAlly, double eraCostPerAlly, int maxAllies, boolean shareBuffs)
        implements PathBuff {

    @Override
    public BuffScope scope() {
        return BuffScope.ALWAYS;
    }

    public int counted(Country country) {
        int allies = country.getAllies().size();
        return maxAllies > 0 ? Math.min(allies, maxAllies) : allies;
    }
}
