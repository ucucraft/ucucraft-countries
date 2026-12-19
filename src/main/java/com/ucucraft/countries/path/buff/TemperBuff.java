package com.ucucraft.countries.path.buff;

/**
 * Moves the weather a player feels this many degrees Celsius towards mild, read by UCUCraft
 * Weather through {@code CountriesAPI#temper}. The Hearth Ember and Sun Urn relics grant it.
 */
public record TemperBuff(double degrees, BuffScope scope) implements PathBuff {
}
