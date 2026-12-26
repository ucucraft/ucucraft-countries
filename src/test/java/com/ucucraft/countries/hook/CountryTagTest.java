package com.ucucraft.countries.hook;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.ucucraft.countries.model.Country;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CountryTagTest {

    @Test
    void memberGetsBracketedNameAndSpace() {
        assertEquals("[Тиха Гавань] ", CountryTag.of(new Country("Тиха Гавань", UUID.randomUUID())));
    }

    @Test
    void noCountryGivesNothing() {
        assertEquals("", CountryTag.of(null));
    }
}
