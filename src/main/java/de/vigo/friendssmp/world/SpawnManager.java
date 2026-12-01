package de.vigo.friendssmp.world;

import de.vigo.friendssmp.util.Locations;
import de.vigo.friendssmp.util.Msg;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;

public class SpawnManager {

    private final Plugin plugin;
    private final File file;
    private final double protectionRadius;

    private Location lobby;

    public SpawnManager(Plugin plugin, double protectionRadius) {
        this.plugin = plugin;
        this.protectionRadius = protectionRadius;
        this.file = new File(plugin.getDataFolder(), "spawn.yml");
        load();
    }

    public void setLobby(Player player) {
        this.lobby = player.getLocation();
        save();
        Msg.send(player, "<green>Lobby-/Spawnpunkt gesetzt.");
    }

    public Location getLobby() {
        return lobby;
    }

    public void teleportLobby(Player player) {
        if (lobby == null || lobby.getWorld() == null) {
            Msg.send(player, "<red>Es wurde noch keine Lobby gesetzt (<white>/setlobby<red>).");
            return;
        }
        player.teleport(lobby);
        Msg.send(player, "<green>Willkommen in der Lobby.");
    }

    public boolean isInLobby(Location loc) {
        if (lobby == null || loc == null || loc.getWorld() == null || lobby.getWorld() == null) {
            return false;
        }
        if (!loc.getWorld().equals(lobby.getWorld())) {
            return false;
        }
        return loc.distanceSquared(lobby) <= protectionRadius * protectionRadius;
    }

    private void load() {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        this.lobby = Locations.load(cfg, "lobby");
    }

    public void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        if (lobby != null) {
            Locations.save(cfg, "lobby", lobby);
        }
        try {
            if (!file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Konnte spawn.yml nicht speichern: " + e.getMessage());
        }
    }
}
