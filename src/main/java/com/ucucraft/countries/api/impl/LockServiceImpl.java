package com.ucucraft.countries.api.impl;

import java.util.UUID;

import com.ucucraft.countries.Services;
import com.ucucraft.countries.api.ChunkPos;
import com.ucucraft.countries.api.LockService;
import com.ucucraft.countries.model.Country;
import com.ucucraft.countries.raid.RaidAction;
import com.ucucraft.countries.raid.RaidState;
import net.kyori.adventure.text.Component;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/** Puts the raid rules behind the public {@link LockService}. */
final class LockServiceImpl implements LockService {

    private final Services services;

    LockServiceImpl(Services services) {
        this.services = services;
    }

    private Country owner(Block block) {
        UUID id = services.claims.ownerOf(ChunkPos.of(block.getLocation()));
        return id != null ? services.countries.getById(id) : null;
    }

    @Override
    public boolean locked(Player player, Block container) {
        return services.protection.locked(player, container);
    }

    /** True when the raid rules let this player at the land's locks now. */
    boolean open(Player player, Block block) {
        Country owner = owner(block);
        return owner != null && services.raids.settings().enabled() && services.battles.at(block.getLocation()) == null
                && !services.raids.exempt(player, owner) && services.raids.state(owner) == RaidState.OPEN;
    }

    @Override
    public Component refusal(Player player, Block container) {
        if (services.battles.at(container.getLocation()) != null) {
            return services.messages.component("raid-lock-battle");
        }
        Country owner = owner(container);
        if (owner == null) {
            return services.messages.component("raid-lock-common");
        }
        if (!open(player, container)) {
            return services.messages.component(services.raids.denyKey(player, owner, RaidAction.BREAK),
                    "country", owner.getName());
        }
        return services.raids.lockPicked(owner, container) ? services.messages.component("raid-lock-picked") : null;
    }

    @Override
    public void tried(Player player, Block container, boolean hidden) {
        Country owner = owner(container);
        if (owner != null) {
            services.raids.lockTried(player, owner, container, hidden);
        }
    }

    @Override
    public boolean picked(Player player, Block container) {
        Country owner = owner(container);
        return owner != null && services.raids.pickLock(player, owner, container);
    }
}
