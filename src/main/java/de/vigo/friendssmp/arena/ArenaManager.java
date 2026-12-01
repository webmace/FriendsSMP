package de.vigo.friendssmp.arena;

import de.vigo.friendssmp.util.Locations;
import de.vigo.friendssmp.util.Msg;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;

public class ArenaManager {

    private final Plugin plugin;
    private final File file;

    private Location corner1;
    private Location corner2;
    private Location arenaSpawn;

    public ArenaManager(Plugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "arena.yml");
        load();
    }

    public void setCorner1(Player player) {
        this.corner1 = player.getLocation();
        save();
        Msg.send(player, "<green>Arena-Ecke 1 gesetzt.");
    }

    public void setCorner2(Player player) {
        this.corner2 = player.getLocation();
        save();
        Msg.send(player, "<green>Arena-Ecke 2 gesetzt.");
    }

    public void setArenaSpawn(Player player) {
        this.arenaSpawn = player.getLocation();
        save();
        Msg.send(player, "<green>Arena-Spawnpunkt gesetzt.");
    }

    public boolean isConfigured() {
        return corner1 != null && corner2 != null && arenaSpawn != null;
    }

    public Location getArenaSpawn() {
        return arenaSpawn;
    }

    public void join(Player player) {
        if (arenaSpawn == null || arenaSpawn.getWorld() == null) {
            Msg.send(player, "<red>Die Arena ist noch nicht eingerichtet.");
            return;
        }
        player.teleport(arenaSpawn);
        player.playSound(arenaSpawn, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        Msg.send(player, "<green>Du hast die PvP-Arena betreten. Viel Glueck!");
    }

    public boolean isInArena(Location loc) {
        if (corner1 == null || corner2 == null || loc == null || loc.getWorld() == null) {
            return false;
        }
        if (corner1.getWorld() == null || !loc.getWorld().equals(corner1.getWorld())) {
            return false;
        }
        double minX = Math.min(corner1.getX(), corner2.getX());
        double maxX = Math.max(corner1.getX(), corner2.getX());
        double minY = Math.min(corner1.getY(), corner2.getY());
        double maxY = Math.max(corner1.getY(), corner2.getY());
        double minZ = Math.min(corner1.getZ(), corner2.getZ());
        double maxZ = Math.max(corner1.getZ(), corner2.getZ());
        double x = loc.getX();
        double y = loc.getY();
        double z = loc.getZ();
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    private void load() {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        this.corner1 = Locations.load(cfg, "corner1");
        this.corner2 = Locations.load(cfg, "corner2");
        this.arenaSpawn = Locations.load(cfg, "spawn");
    }

    public void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        if (corner1 != null) {
            Locations.save(cfg, "corner1", corner1);
        }
        if (corner2 != null) {
            Locations.save(cfg, "corner2", corner2);
        }
        if (arenaSpawn != null) {
            Locations.save(cfg, "spawn", arenaSpawn);
        }
        try {
            if (!file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Konnte arena.yml nicht speichern: " + e.getMessage());
        }
    }
}
