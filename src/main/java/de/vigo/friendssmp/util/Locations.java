package de.vigo.friendssmp.util;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Serialisiert Locations nach/aus YAML-Konfigurationen (world + x/y/z/yaw/pitch).
 */
public final class Locations {

    private Locations() {
    }

    public static void save(ConfigurationSection sec, String key, Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        sec.set(key + ".world", loc.getWorld().getName());
        sec.set(key + ".x", loc.getX());
        sec.set(key + ".y", loc.getY());
        sec.set(key + ".z", loc.getZ());
        sec.set(key + ".yaw", loc.getYaw());
        sec.set(key + ".pitch", loc.getPitch());
    }

    public static Location load(ConfigurationSection sec, String key) {
        if (sec == null || !sec.isConfigurationSection(key)) {
            return null;
        }
        String worldName = sec.getString(key + ".world");
        if (worldName == null) {
            return null;
        }
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            return null;
        }
        double x = sec.getDouble(key + ".x");
        double y = sec.getDouble(key + ".y");
        double z = sec.getDouble(key + ".z");
        float yaw = (float) sec.getDouble(key + ".yaw");
        float pitch = (float) sec.getDouble(key + ".pitch");
        return new Location(world, x, y, z, yaw, pitch);
    }
}
