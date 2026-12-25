package com.ucucraft.ui.paper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.Plugin;

import com.ucucraft.ui.pack.OverlayPack;
import com.ucucraft.ui.pack.PackServer;
import com.ucucraft.ui.session.Overlay;

import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;

/**
 * Offers the overlay pack to every player who joins, alongside whatever packs other plugins send,
 * and remembers who loaded it. Menus open only for players who loaded it; the others are told
 * why and offered the pack again when they try.
 */
final class OverlayPacks implements Listener {

    static final UUID PACK_ID = UUID.nameUUIDFromBytes("ucucraft-countries:ui-overlay".getBytes(StandardCharsets.UTF_8));

    private final Plugin plugin;
    private final OverlaySettings settings;
    private final Overlay overlay;
    private final OverlayPack pack;
    private final Map<UUID, PlayerResourcePackStatusEvent.Status> status = new ConcurrentHashMap<>();
    private final Set<UUID> sent = ConcurrentHashMap.newKeySet();
    private PackServer server;
    private GamePortPacks gamePort;

    private final PaperUi ui;

    OverlayPacks(PaperUi ui, Plugin plugin, OverlaySettings settings, Overlay overlay) {
        this.ui = ui;
        this.plugin = plugin;
        this.settings = settings;
        this.overlay = overlay;
        this.pack = OverlayPack.build(overlay);
        if (!settings.enabled()) {
            return;
        }
        if (settings.url().isBlank() && settings.port() == OverlaySettings.GAME_PORT) {
            try {
                gamePort = GamePortPacks.install(plugin, () -> pack);
                plugin.getLogger().info("Serving the menu overlay pack on the game port.");
            } catch (ReflectiveOperationException | LinkageError e) {
                plugin.getLogger().log(Level.WARNING, "Could not serve the menu overlay pack on the game port;"
                        + " menus will not open. Set overlay.pack.port or overlay.pack.url in ui.yml.", e);
            }
        } else if (settings.url().isBlank()) {
            try {
                server = new PackServer(settings.bind(), settings.port(), () -> pack, plugin.getLogger());
                plugin.getLogger().info("Serving the menu overlay pack on port " + server.port() + ".");
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Could not serve the menu overlay pack on port " + settings.port()
                        + "; menus will not open. Set overlay.pack.url or another port in ui.yml.", e);
            }
        }
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            send(player);
        }
    }

    Overlay overlay() {
        return overlay;
    }

    OverlayPack pack() {
        return pack;
    }

    OverlaySettings settings() {
        return settings;
    }

    /** Whether the pack is offered at all: enabled, with somewhere to download it from. */
    boolean offered() {
        return settings.enabled() && (!settings.url().isBlank() || server != null || gamePort != null);
    }

    /** Where the pack comes from, for admins. */
    String source() {
        if (!settings.url().isBlank()) {
            return "from " + settings.url();
        }
        if (gamePort != null) {
            return "served on the game port (" + gamePort.served() + " downloads)";
        }
        if (server != null) {
            return "served on port " + server.port() + " (" + server.served() + " downloads)";
        }
        return "not served";
    }

    /** Whether this player's client has the overlay pack loaded right now. */
    boolean ready(Player player) {
        if (settings.enabled() && settings.assumeLoaded()) {
            return true;
        }
        return offered() && status.get(player.getUniqueId()) == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED;
    }

    PlayerResourcePackStatusEvent.Status status(Player player) {
        return status.get(player.getUniqueId());
    }

    /** Where this player downloads the pack, or null when there is no address to give. */
    String url(Player player) {
        String base;
        if (!settings.url().isBlank()) {
            base = settings.url();
        } else if (server != null || gamePort != null) {
            InetSocketAddress joined = player.getVirtualHost();
            String host = settings.host();
            if (host.isBlank()) {
                host = joined == null ? "" : joinedHost(joined.getHostString());
            }
            if (host.isBlank()) {
                host = plugin.getServer().getIp();
            }
            if (host == null || host.isBlank()) {
                return null;
            }
            if (host.indexOf(':') >= 0 && !host.startsWith("[")) {
                host = "[" + host + "]";
            }
            int port = server != null ? server.port()
                    : joined != null && joined.getPort() > 0 ? joined.getPort() : plugin.getServer().getPort();
            base = "http://" + host + ":" + port + PackServer.PATH;
        } else {
            return null;
        }
        return base + (base.contains("?") ? "&" : "?") + "v=" + pack.sha1();
    }

    /** The address without what clients and proxies append to it: Minecraft 26.4 adds "?_o=..." to one it looked up. */
    static String joinedHost(String address) {
        for (char end : new char[] {'\0', '?'}) {
            int cut = address.indexOf(end);
            if (cut >= 0) {
                address = address.substring(0, cut);
            }
        }
        while (address.endsWith(".")) {
            address = address.substring(0, address.length() - 1);
        }
        return address.matches("[A-Za-z0-9._:\\-\\[\\]]*") ? address : "";
    }

    /** Sends the pack unless it was already sent since the player joined and no answer came yet. */
    void sendOnce(Player player) {
        if (!sent.contains(player.getUniqueId())) {
            send(player);
        }
    }

    void send(Player player) {
        if (!offered() || settings.assumeLoaded()) {
            return;
        }
        sent.add(player.getUniqueId());
        String url = url(player);
        if (url == null) {
            plugin.getLogger().warning("No address to offer the menu overlay pack to " + player.getName()
                    + " from; set overlay.pack.host in ui.yml.");
            return;
        }
        try {
            ResourcePackInfo info = ResourcePackInfo.resourcePackInfo(PACK_ID, URI.create(url), pack.sha1());
            ResourcePackRequest.Builder request = ResourcePackRequest.resourcePackRequest()
                    .packs(info).required(settings.required()).replace(false);
            if (!settings.prompt().isBlank()) {
                request.prompt(Component.text(settings.prompt()));
            }
            player.sendResourcePacks(request.build());
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Bad menu overlay pack address " + url + ": " + e.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        status.remove(event.getPlayer().getUniqueId());
        sent.remove(event.getPlayer().getUniqueId());
        send(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onStatus(PlayerResourcePackStatusEvent event) {
        if (PACK_ID.equals(event.getID())) {
            status.put(event.getPlayer().getUniqueId(), event.getStatus());
            ui.packChanged(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        status.remove(event.getPlayer().getUniqueId());
        sent.remove(event.getPlayer().getUniqueId());
    }

    void close() {
        if (gamePort != null) {
            gamePort.close();
            gamePort = null;
        }
        if (server != null) {
            server.close();
            server = null;
        }
    }
}
