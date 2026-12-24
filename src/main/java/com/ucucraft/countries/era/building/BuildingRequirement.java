package com.ucucraft.countries.era.building;

import com.ucucraft.countries.config.Messages;
import com.ucucraft.countries.era.requirement.Requirement;
import com.ucucraft.countries.model.Country;

/** A building the country must raise on its own land: {@code type: building, building: <id>} in eras.yml. */
public final class BuildingRequirement implements Requirement {

    private final BuildingSpec spec;

    public BuildingRequirement(BuildingSpec spec) {
        this.spec = spec;
    }

    public BuildingSpec spec() {
        return spec;
    }

    @Override
    public String type() {
        return "building";
    }

    @Override
    public boolean isMet(Country country) {
        return country.sitesOf(spec.id()).size() >= spec.count();
    }

    @Override
    public String progress(Country country) {
        return Math.min(spec.count(), country.sitesOf(spec.id()).size()) + "/" + spec.count();
    }

    @Override
    public String descriptionKey() {
        return spec.staff() ? "era-req-building-staff" : "era-req-building";
    }

    @Override
    public String[] placeholders(Country country) {
        return new String[]{"building", spec.display(), "progress", progress(country), "state", progress(country)};
    }

    @Override
    public String describe(Messages lang, Country country) {
        String state = progress(country);
        if (!isMet(country) && country.getBuildingReviews().containsKey(spec.id())) {
            state = lang.text("era-req-building-waiting");
        }
        return lang.text(descriptionKey(), "building", spec.display(), "progress", progress(country), "state", state);
    }
}
