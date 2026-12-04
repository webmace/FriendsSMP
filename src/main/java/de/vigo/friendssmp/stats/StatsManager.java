package de.vigo.friendssmp.stats;

import de.vigo.friendssmp.util.Locations;
import de.vigo.friendssmp.util.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class StatsManager {

    public static final List<String> TYPES = List.of("kills", "deaths", "blocks", "playtime");

    private static final class Stat {
        String name = "?";
        int kills;
        int deaths;
        int blocks;
        long playtime; // Sekunden
    }

    private static final class Holo {
        final String type;
        final Location loc;
        UUID entity;

        Holo(String type, Location loc, UUID entity) {
            this.type = type;
            this.loc = loc;
            this.entity = entity;
        }
    }

    private final Plugin plugin;
    private final File file;
    private final int topCount;
    private final int updateSeconds;

    private final Map<UUID, Stat> stats = new HashMap<>();
    private final List<Holo> holos = new ArrayList<>();
    private BukkitTask task;

    public StatsManager(Plugin plugin, int topCount, int updateSeconds) {
        this.plugin = plugin;
        this.topCount = topCount;
        this.updateSeconds = Math.max(5, updateSeconds);
        this.file = new File(plugin.getDataFolder(), "stats.yml");
        load();
    }

    private Stat getOrCreate(UUID id, String name) {
        Stat stat = stats.computeIfAbsent(id, k -> new Stat());
        if (name != null) {
            stat.name = name;
        }
        return stat;
    }

    public int kills(UUID id) {
        Stat s = stats.get(id);
        return s == null ? 0 : s.kills;
    }

    /** Spielzeit in Sekunden. */
    public long playtime(UUID id) {
        Stat s = stats.get(id);
        return s == null ? 0 : s.playtime;
    }

    /** Zuletzt bekannter Name oder null. */
    public String name(UUID id) {
        Stat s = stats.get(id);
        return s == null || "?".equals(s.name) ? null : s.name;
    }

    public void addKill(Player player) {
        getOrCreate(player.getUniqueId(), player.getName()).kills++;
    }

    public void addDeath(Player player) {
        getOrCreate(player.getUniqueId(), player.getName()).deaths++;
    }

    public void addBlock(Player player) {
        getOrCreate(player.getUniqueId(), player.getName()).blocks++;
    }

    // ------------------------------------------------------------- Scheduler

    public void start() {
        this.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                getOrCreate(player.getUniqueId(), player.getName()).playtime += updateSeconds;
            }
            refreshHolograms();
            save();
        }, updateSeconds * 20L, updateSeconds * 20L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
        }
    }

    // ------------------------------------------------------------- Hologramme

    public boolean createHologram(Player admin, String type) {
        if (!TYPES.contains(type)) {
            return false;
        }
        Location loc = admin.getLocation().add(0, 1.5, 0);
        TextDisplay td = spawn(loc);
        Holo holo = new Holo(type, loc, td.getUniqueId());
        holos.add(holo);
        updateHolo(holo);
        save();
        return true;
    }

    private TextDisplay spawn(Location loc) {
        TextDisplay td = (TextDisplay) loc.getWorld().spawnEntity(loc, EntityType.TEXT_DISPLAY);
        td.setBillboard(Display.Billboard.CENTER);
        td.setAlignment(TextDisplay.TextAlignment.CENTER);
        td.setPersistent(true);
        td.setSeeThrough(true);
        return td;
    }

    private void refreshHolograms() {
        for (Holo holo : holos) {
            updateHolo(holo);
        }
    }

    private void updateHolo(Holo holo) {
        if (holo.loc.getWorld() == null) {
            return;
        }
        Entity entity = holo.entity == null ? null : Bukkit.getEntity(holo.entity);
        TextDisplay td;
        if (entity instanceof TextDisplay existing) {
            td = existing;
        } else {
            td = spawn(holo.loc);
            holo.entity = td.getUniqueId();
        }
        td.text(buildTop(holo.type));
    }

    private Component buildTop(String type) {
        List<Stat> sorted = new ArrayList<>(stats.values());
        sorted.sort(Comparator.comparingLong((Stat s) -> value(s, type)).reversed());

        Component result = Msg.mm("<gradient:#7C4DFF:#B388FF><bold>Top " + title(type) + "</bold></gradient>");
        int shown = Math.min(topCount, sorted.size());
        if (shown == 0) {
            return result.append(Component.newline()).append(Msg.mm("<gray>Noch keine Daten"));
        }
        for (int i = 0; i < shown; i++) {
            Stat s = sorted.get(i);
            result = result.append(Component.newline())
                    .append(Msg.mm("<gray>" + (i + 1) + ". <white>" + s.name + " <yellow>" + display(s, type)));
        }
        return result;
    }

    private long value(Stat s, String type) {
        return switch (type) {
            case "kills" -> s.kills;
            case "deaths" -> s.deaths;
            case "blocks" -> s.blocks;
            case "playtime" -> s.playtime;
            default -> 0;
        };
    }

    private String display(Stat s, String type) {
        if (type.equals("playtime")) {
            long sec = s.playtime;
            long h = sec / 3600;
            long m = (sec % 3600) / 60;
            return h + "h " + m + "m";
        }
        return String.valueOf(value(s, type));
    }

    private String title(String type) {
        return switch (type) {
            case "kills" -> "Kills";
            case "deaths" -> "Tode";
            case "blocks" -> "Bloecke";
            case "playtime" -> "Spielzeit";
            default -> type;
        };
    }

    // --------------------------------------------------------- Persistierung

    private void load() {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection players = cfg.getConfigurationSection("players");
        if (players != null) {
            for (String key : players.getKeys(false)) {
                try {
                    UUID id = UUID.fromString(key);
                    Stat stat = new Stat();
                    stat.name = players.getString(key + ".name", "?");
                    stat.kills = players.getInt(key + ".kills", 0);
                    stat.deaths = players.getInt(key + ".deaths", 0);
                    stat.blocks = players.getInt(key + ".blocks", 0);
                    stat.playtime = players.getLong(key + ".playtime", 0);
                    stats.put(id, stat);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        ConfigurationSection holoSec = cfg.getConfigurationSection("holograms");
        if (holoSec != null) {
            for (String key : holoSec.getKeys(false)) {
                String type = holoSec.getString(key + ".type");
                Location loc = Locations.load(holoSec, key + ".loc");
                UUID entity = null;
                String ent = holoSec.getString(key + ".entity");
                if (ent != null) {
                    try {
                        entity = UUID.fromString(ent);
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                if (type != null && TYPES.contains(type) && loc != null) {
                    holos.add(new Holo(type, loc, entity));
                }
            }
        }
    }

    public void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<UUID, Stat> entry : stats.entrySet()) {
            String base = "players." + entry.getKey();
            Stat s = entry.getValue();
            cfg.set(base + ".name", s.name);
            cfg.set(base + ".kills", s.kills);
            cfg.set(base + ".deaths", s.deaths);
            cfg.set(base + ".blocks", s.blocks);
            cfg.set(base + ".playtime", s.playtime);
        }
        int i = 0;
        for (Holo holo : holos) {
            String base = "holograms." + i;
            cfg.set(base + ".type", holo.type);
            ConfigurationSection sec = cfg.getConfigurationSection(base);
            if (sec == null) {
                sec = cfg.createSection(base);
                cfg.set(base + ".type", holo.type);
            }
            Locations.save(sec, "loc", holo.loc);
            if (holo.entity != null) {
                cfg.set(base + ".entity", holo.entity.toString());
            }
            i++;
        }
        try {
            if (!file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Konnte stats.yml nicht speichern: " + e.getMessage());
        }
    }
}
