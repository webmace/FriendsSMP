package de.vigo.friendssmp.home;

import de.vigo.friendssmp.util.Locations;
import de.vigo.friendssmp.util.Msg;
import de.vigo.friendssmp.util.WarmupManager;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToIntFunction;

public class HomeManager {

    private final Plugin plugin;
    private final WarmupManager warmup;
    private final File file;
    private final ToIntFunction<Player> maxHomes;
    private final int warmupSeconds;

    private final Map<UUID, Map<String, Location>> homes = new HashMap<>();

    public HomeManager(Plugin plugin, WarmupManager warmup, ToIntFunction<Player> maxHomes, int warmupSeconds) {
        this.plugin = plugin;
        this.warmup = warmup;
        this.maxHomes = maxHomes;
        this.warmupSeconds = warmupSeconds;
        this.file = new File(plugin.getDataFolder(), "homes.yml");
        load();
    }

    public void setHome(Player player, String name) {
        name = name.toLowerCase();
        Map<String, Location> playerHomes = homes.computeIfAbsent(player.getUniqueId(), k -> new LinkedHashMap<>());
        // Max. Homes haengt vom Rang ab. Bestehende Homes ueber dem Limit bleiben erhalten.
        int max = maxHomes.applyAsInt(player);
        if (!playerHomes.containsKey(name) && playerHomes.size() >= max) {
            Msg.send(player, "<red>Du hast bereits das Maximum von <white>" + max + "<red> Homes."
                    + " <gray>Mehr gibt es mit <white>/rang<gray>.");
            return;
        }
        playerHomes.put(name, player.getLocation());
        save();
        Msg.send(player, "<green>Home <white>" + name + " <green>gesetzt.");
    }

    public void home(Player player, String name) {
        name = name.toLowerCase();
        Map<String, Location> playerHomes = homes.get(player.getUniqueId());
        if (playerHomes == null || !playerHomes.containsKey(name)) {
            Msg.send(player, "<red>Kein Home mit dem Namen <white>" + name + "<red>.");
            return;
        }
        Location dest = playerHomes.get(name);
        if (dest == null || dest.getWorld() == null) {
            Msg.send(player, "<red>Dieses Home ist ungueltig (Welt fehlt).");
            return;
        }
        final String finalName = name;
        warmup.start(player, warmupSeconds, dest, () ->
                Msg.send(player, "<green>Willkommen zu Hause: <white>" + finalName));
    }

    public void delHome(Player player, String name) {
        name = name.toLowerCase();
        Map<String, Location> playerHomes = homes.get(player.getUniqueId());
        if (playerHomes == null || playerHomes.remove(name) == null) {
            Msg.send(player, "<red>Kein Home mit dem Namen <white>" + name + "<red>.");
            return;
        }
        save();
        Msg.send(player, "<yellow>Home <white>" + name + " <yellow>geloescht.");
    }

    public Set<String> homeNames(Player player) {
        Map<String, Location> playerHomes = homes.get(player.getUniqueId());
        return playerHomes == null ? Set.of() : playerHomes.keySet();
    }

    // --------------------------------------------------------- Persistierung

    private void load() {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = cfg.getConfigurationSection("homes");
        if (root == null) {
            return;
        }
        for (String uuidKey : root.getKeys(false)) {
            UUID id;
            try {
                id = UUID.fromString(uuidKey);
            } catch (IllegalArgumentException e) {
                continue;
            }
            ConfigurationSection playerSec = root.getConfigurationSection(uuidKey);
            if (playerSec == null) {
                continue;
            }
            Map<String, Location> playerHomes = new LinkedHashMap<>();
            for (String homeName : playerSec.getKeys(false)) {
                Location loc = Locations.load(playerSec, homeName);
                if (loc != null) {
                    playerHomes.put(homeName, loc);
                }
            }
            if (!playerHomes.isEmpty()) {
                homes.put(id, playerHomes);
            }
        }
    }

    public void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<UUID, Map<String, Location>> entry : homes.entrySet()) {
            ConfigurationSection sec = cfg.createSection("homes." + entry.getKey());
            for (Map.Entry<String, Location> home : entry.getValue().entrySet()) {
                Locations.save(sec, home.getKey(), home.getValue());
            }
        }
        try {
            if (!file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Konnte homes.yml nicht speichern: " + e.getMessage());
        }
    }
}
