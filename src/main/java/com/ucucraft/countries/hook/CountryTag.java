package com.ucucraft.countries.hook;

import com.ucucraft.countries.model.Country;

/** The %country_tag% value, apart from the PlaceholderAPI expansion so it can be tested without it. */
final class CountryTag {

    private CountryTag() {
    }

    /** "[Name] " for a member, nothing otherwise, so a chat format needs no condition around it. */
    static String of(Country country) {
        return country != null ? "[" + country.getName() + "] " : "";
    }
}
