package com.ucucraft.countries.hook;

import com.ucucraft.countries.model.Country;

/** The %country_tag% value, apart from the PlaceholderAPI expansion so it can be tested without it. */
final class CountryTag {

    private CountryTag() {
    }

    /**
     * "Name " for a member, nothing otherwise, so a chat format needs no condition around it. The
     * name takes {@code colour}, a legacy code such as §a; empty leaves the format's own colour.
     */
    static String of(Country country, String colour) {
        if (country == null) {
            return "";
        }
        return colour + country.getName() + " ";
    }
}
