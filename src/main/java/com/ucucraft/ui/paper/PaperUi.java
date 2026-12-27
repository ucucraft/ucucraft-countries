package com.ucucraft.ui.paper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import com.ucucraft.ui.session.Interrupt;
import com.ucucraft.ui.session.Overlay;
import com.ucucraft.ui.session.Screen;
import com.ucucraft.ui.session.UiConfig;
import com.ucucraft.ui.session.UiSession;

import net.kyori.adventure.text.Component;

/**
 * Entry point of the menu framework on a Paper server: opens menus, runs every open one once a
 * tick, and routes game events to them. One instance per plugin.
 */
public final class PaperUi {

    /** Why a menu did or did not open. */
    public enum OpenResult {
        OPENED, REPLACED, IN_VEHICLE, AIRBORNE, IN_WATER, ON_FIRE, IN_COMBAT, SLEEPING, SPECTATOR, DEAD, FAILED,
        /** The overlay pack is on its way to the player's client. */
        PACK_LOADING,
        /** The player declined the overlay pack; it was offered again. */
        PACK_DECLINED,
        /** The overlay pack failed to download or load; it was sent again. */
        PACK_FAILED,
        /** The server has no way to send the overlay pack (see the startup log). */
        NO_PACK;

        public boolean opened() {
            return this == OPENED || this == REPLACED;
        }
    }

    /** Texts of the prompt dialog's buttons. */
    public record PromptTexts(Component promptConfirm, Component promptCancel) {
    }

    private final Plugin plugin;
    private final NamespacedKey ownerTag;
    private final NamespacedKey keyTag;
    private final NamespacedKey scaleTag;
    private final Map<UUID, PaperSession> sessions = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, Long> lastHurt = new HashMap<>();
    private final Icons icons = new Icons();
    private final OverlayPacks overlay;
    private UiConfig config;
    private PromptTexts texts = new PromptTexts(Component.text("Confirm"), Component.text("Cancel"));
    private BukkitTask task;
    private long now;

    public PaperUi(Plugin plugin, UiConfig config) {
        this(plugin, config, OverlaySettings.defaults().withEnabled(false));
    }

    /**
     * @param overlay how menus are drawn on players' screens; fixed until the plugin restarts,
     *                because players' packs were built from it
     */
    public PaperUi(Plugin plugin, UiConfig config, OverlaySettings overlay) {
        this.plugin = plugin;
        this.config = config;
        this.ownerTag = new NamespacedKey(plugin, "ui_owner");
        this.keyTag = new NamespacedKey(plugin, "ui_key");
        this.scaleTag = new NamespacedKey(plugin, "ui_scale");
        plugin.getServer().getPluginManager().registerEvents(new UiListener(this), plugin);
        this.overlay = new OverlayPacks(this, plugin, overlay,
                new Overlay(config.safe(), config.panelAspect(), overlay.reachDeg()));
        this.task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        int purged = purgeStrays();
        if (purged > 0) {
            plugin.getLogger().info("Removed " + purged + " leftover menu entities.");
        }
    }

    public Plugin plugin() {
        return plugin;
    }

    public UiConfig config() {
        return config;
    }

    public Icons icons() {
        return icons;
    }

    OverlayPacks overlayPacks() {
        return overlay;
    }

    /** Whether this player's menus are drawn on their screen rather than in the world. */
    public boolean overlayReady(Player player) {
        return overlay.ready(player);
    }

    /** A line about the overlay for admins: whether it is offered, from where, and this player's state. */
    public String overlayStatus(Player player) {
        if (!overlay.offered()) {
            return overlay.settings().enabled() ? "overlay enabled but no pack address (see ui.yml overlay.pack)"
                    : "overlay disabled";
        }
        String where = overlay.source();
        String state = player == null ? ""
                : ", " + player.getName() + ": " + overlay.status(player) + " -> " + overlay.url(player);
        return "overlay pack " + overlay.pack().sha1().substring(0, 12) + " " + where + state;
    }

    /** The overlay pack's state changed for a player: a screen menu without its pack would be invisible. */
    void packChanged(Player player) {
        PaperSession session = paperSession(player);
        if (session != null && session.overlay && !overlay.ready(player)) {
            session.session.close(Interrupt.USER);
        }
    }

    /** New settings apply to menus opened from now on. */
    public void reload(UiConfig config) {
        this.config = config;
        icons.clear();
    }

    public void texts(PromptTexts texts) {
        this.texts = texts;
    }

    PromptTexts texts() {
        return texts;
    }

    // ---- opening ----

    /**
     * Shows root to the player. When they already have a menu open, it starts over from root
     * instead of opening a second one.
     */
    public OpenResult open(Player player, Screen root, UiSession.Texts texts) {
        PaperSession open = sessions.get(player.getUniqueId());
        if (open != null && open.session.isOpen()) {
            open.session.reset(root);
            return OpenResult.REPLACED;
        }
        OpenResult blocked = packCheck(player);
        if (blocked == null) {
            blocked = check(player);
        }
        if (blocked != null) {
            return blocked;
        }
        PaperSession session = new PaperSession(this, player, config, texts);
        sessions.put(player.getUniqueId(), session);
        try {
            if (!session.session.open(root)) {
                sessions.remove(player.getUniqueId());
                return OpenResult.FAILED;
            }
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Menu failed to open", e);
            session.session.close(Interrupt.PLUGIN_DISABLE);
            sessions.remove(player.getUniqueId());
            return OpenResult.FAILED;
        }
        return OpenResult.OPENED;
    }

    /** Whether open would get past everything but the player's own copy of the pack. No side effects. */
    public boolean canOpen(Player player) {
        return paperSession(player) != null
                || ((!overlay.settings().enabled() || overlay.offered()) && check(player) == null);
    }

    /**
     * Menus are drawn only on the screen, so they wait for the overlay pack. A player who
     * declined it or whose download failed is offered it again. Only with the overlay turned
     * off in ui.yml do menus open in the world instead.
     */
    private OpenResult packCheck(Player player) {
        // Also when a proxy gave the pack: this server then never hears of it from the client.
        if (!overlay.settings().enabled() || overlay.ready(player)) {
            return null;
        }
        if (!overlay.offered()) {
            return OpenResult.NO_PACK;
        }
        PlayerResourcePackStatusEvent.Status status = overlay.status(player);
        if (status == null) {
            overlay.sendOnce(player);
            return OpenResult.PACK_LOADING;
        }
        return switch (status) {
            case SUCCESSFULLY_LOADED -> null;
            case ACCEPTED, DOWNLOADED -> OpenResult.PACK_LOADING;
            case DECLINED -> {
                overlay.send(player);
                yield OpenResult.PACK_DECLINED;
            }
            default -> {
                overlay.send(player);
                yield OpenResult.PACK_FAILED;
            }
        };
    }

    private OpenResult check(Player player) {
        if (player.isDead()) {
            return OpenResult.DEAD;
        }
        if (player.getGameMode() == GameMode.SPECTATOR) {
            return OpenResult.SPECTATOR;
        }
        if (player.isSleeping()) {
            return OpenResult.SLEEPING;
        }
        if (player.isInsideVehicle()) {
            return OpenResult.IN_VEHICLE;
        }
        if (player.isInWater() || player.isSwimming()) {
            return OpenResult.IN_WATER;
        }
        if (player.getFireTicks() > 0 && !player.hasPotionEffect(org.bukkit.potion.PotionEffectType.FIRE_RESISTANCE)
                && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE)) {
            return OpenResult.ON_FIRE;
        }
        if (player.isGliding() || (config.requireGround() && !standing(player) && !player.isFlying())) {
            return OpenResult.AIRBORNE;
        }
        Long hurt = lastHurt.get(player.getUniqueId());
        if (hurt != null && now - hurt < config.combatTicks()) {
            return OpenResult.IN_COMBAT;
        }
        return null;
    }

    /** Something solid right under the feet, judged by the server rather than the client. */
    private static boolean standing(Player player) {
        var feet = player.getBoundingBox();
        var below = new org.bukkit.util.BoundingBox(feet.getMinX(), feet.getMinY() - 0.08, feet.getMinZ(),
                feet.getMaxX(), feet.getMinY(), feet.getMaxZ());
        return player.getWorld().hasCollisionsIn(below);
    }

    public UiSession session(Player player) {
        PaperSession session = sessions.get(player.getUniqueId());
        return session == null ? null : session.session;
    }

    PaperSession paperSession(Player player) {
        PaperSession session = sessions.get(player.getUniqueId());
        return session != null && session.session.isOpen() ? session : null;
    }

    Collection<PaperSession> sessions() {
        return new ArrayList<>(sessions.values());
    }

    public int openCount() {
        return sessions.size();
    }

    void forget(PaperSession session) {
        sessions.remove(session.player.getUniqueId(), session);
    }

    void hurt(Player player) {
        lastHurt.put(player.getUniqueId(), now);
    }

    void left(Player player) {
        lastHurt.remove(player.getUniqueId());
    }

    // ---- per-player size ----

    /** The player's own panel size factor, 1 by default. */
    public double scaleOf(Player player) {
        Double scale = player.getPersistentDataContainer().get(scaleTag, PersistentDataType.DOUBLE);
        return scale == null ? 1.0 : scale;
    }

    public void setScale(Player player, double scale) {
        player.getPersistentDataContainer().set(scaleTag, PersistentDataType.DOUBLE, Math.max(0.5, Math.min(1.5, scale)));
    }

    // ---- ticking ----

    private void tick() {
        now++;
        for (PaperSession session : sessions()) {
            try {
                session.tick();
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Menu of " + session.player.getName() + " failed; closing it", e);
                try {
                    session.session.close(Interrupt.PLUGIN_DISABLE);
                } catch (RuntimeException again) {
                    plugin.getLogger().log(Level.WARNING, "Menu cleanup failed", again);
                    forget(session);
                }
            }
        }
    }

    /** Runs input on the main thread, where sessions live; dialog callbacks may come from elsewhere. */
    void onMain(Runnable action) {
        if (Bukkit.isPrimaryThread()) {
            action.run();
        } else {
            plugin.getServer().getScheduler().runTask(plugin, action);
        }
    }

    /** Closes every menu and stops ticking; call from onDisable. */
    public void shutdown() {
        for (PaperSession session : sessions()) {
            session.session.close(Interrupt.PLUGIN_DISABLE);
        }
        sessions.clear();
        if (task != null) {
            task.cancel();
            task = null;
        }
        overlay.close();
        purgeStrays();
    }

    // ---- entity bookkeeping ----

    void tag(Entity entity, Player owner, String key) {
        entity.setPersistent(false);
        entity.setVisibleByDefault(key.equals("seat"));
        entity.setSilent(true);
        entity.setInvulnerable(true);
        entity.getPersistentDataContainer().set(ownerTag, PersistentDataType.STRING, owner.getUniqueId().toString());
        entity.getPersistentDataContainer().set(keyTag, PersistentDataType.STRING, key);
    }

    String keyOf(Entity entity) {
        return entity.getPersistentDataContainer().get(keyTag, PersistentDataType.STRING);
    }

    /** Drawables this player's menu has on their client right now, or -1 without a menu. */
    public int liveOf(Player player) {
        PaperSession session = sessions.get(player.getUniqueId());
        return session == null ? -1 : session.live();
    }

    /** Whether the entity belongs to a menu: a drawable, a seat or a click box. */
    public boolean isMenuEntity(Entity entity) {
        return isUiEntity(entity);
    }

    boolean isUiEntity(Entity entity) {
        return entity.getPersistentDataContainer().has(ownerTag, PersistentDataType.STRING);
    }

    /** Menu entities in loaded chunks that no open menu owns. Empty unless something leaked. */
    public List<Entity> strays() {
        List<Entity> strays = new ArrayList<>();
        for (World world : plugin.getServer().getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (isUiEntity(entity) && !owned(entity)) {
                    strays.add(entity);
                }
            }
        }
        return strays;
    }

    /** Number of menu entities in loaded chunks, owned or not. */
    public int entityCount() {
        int count = 0;
        for (World world : plugin.getServer().getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (isUiEntity(entity)) {
                    count++;
                }
            }
        }
        return count;
    }

    private boolean owned(Entity entity) {
        String owner = entity.getPersistentDataContainer().get(ownerTag, PersistentDataType.STRING);
        PaperSession session = owner == null ? null : sessions.get(UUID.fromString(owner));
        if (session == null || !session.session.isOpen()) {
            return false;
        }
        return session.surface.owns(entity) || session.isSeat(entity) || session.isClickBox(entity);
    }

    public int purgeStrays() {
        List<Entity> strays = strays();
        strays.forEach(Entity::remove);
        return strays.size();
    }
}
