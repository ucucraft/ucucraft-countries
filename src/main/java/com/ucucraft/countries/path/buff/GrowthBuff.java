package com.ucucraft.countries.path.buff;

/**
 * The chance a plant from a kindred climate grows in the country's claims, in place of Natural
 * Resources' own kindred chance, read through {@code CountriesAPI#kindredGrowth}. The Seed
 * Reliquary grants it. Land-wide, so it has no player scope.
 */
public record GrowthBuff(double kindredChance) implements PathBuff {

    @Override
    public BuffScope scope() {
        return BuffScope.ALWAYS;
    }
}
