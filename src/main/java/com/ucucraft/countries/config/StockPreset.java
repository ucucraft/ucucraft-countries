package com.ucucraft.countries.config;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;

import org.bukkit.plugin.Plugin;

/**
 * Brings a config file nobody edited up to the shipped one. A copy counts as untouched when its
 * SHA-256 is that of an earlier shipped version; anything else belongs to the server and stays.
 */
public final class StockPreset {

    private StockPreset() {
    }

    /** Replaces the file with the bundled resource of the same name when its hash is in stock. */
    public static void upgrade(Plugin plugin, File file, Set<String> stock) {
        try {
            var path = file.toPath();
            var hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
            if (!stock.contains(hash)) {
                return;
            }
            try (var preset = plugin.getResource(file.getName())) {
                if (preset == null) {
                    return;
                }
                var temp = Files.createTempFile(path.getParent(), "preset-", ".tmp");
                try {
                    Files.copy(preset, temp, StandardCopyOption.REPLACE_EXISTING);
                    Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(temp);
                }
            }
            plugin.getLogger().info("Updated the untouched " + file.getName() + " to the new shipped version");
        } catch (IOException | NoSuchAlgorithmException ex) {
            plugin.getLogger().warning("Could not update the stock " + file.getName() + ": " + ex.getMessage());
        }
    }
}
