package de.vigo.friendssmp.grave;

import de.vigo.friendssmp.util.Locations;
import de.vigo.friendssmp.util.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class GraveManager {

    private final Plugin plugin;
    private final File file;
    private final long publicAfterMillis;

    private final Map<UUID, Grave> graves = new HashMap<>();
    private final Map<String, UUID> blockIndex = new HashMap<>();

    public GraveManager(Plugin plugin, long publicAfterSeconds) {
        this.plugin = plugin;
        this.publicAfterMillis = publicAfterSeconds * 1000L;
        this.file = new File(plugin.getDataFolder(), "graves.yml");
        load();
    }

    private static String key(Location loc) {
        return loc.getWorld().getName() + "," + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ();
    }

    public Grave createGrave(Player owner, Location deathLoc, List<ItemStack> items, int xp) {
        Location block = deathLoc.getBlock().getLocation();
        World world = block.getWorld();
        if (world == null) {
            return null;
        }
        // Grabstein setzen
        block.getBlock().setType(Material.CHEST);

        UUID holoId = spawnHologram(owner.getName(), block);

        Grave grave = new Grave(UUID.randomUUID(), owner.getUniqueId(), owner.getName(),
                block, new ArrayList<>(items), xp, System.currentTimeMillis(), holoId);
        graves.put(grave.getId(), grave);
        blockIndex.put(key(block), grave.getId());
        save();
        return grave;
    }

    private UUID spawnHologram(String ownerName, Location block) {
        World world = block.getWorld();
        Location holoLoc = block.clone().add(0.5, 1.3, 0.5);
        TextDisplay td = (TextDisplay) world.spawnEntity(holoLoc, EntityType.TEXT_DISPLAY);
        td.text(Component.empty()
                .append(Msg.mm("<gradient:#FFD700:#FFA500><bold>☠ Grab</bold></gradient>"))
                .append(Component.newline())
                .append(Msg.mm("<white>" + ownerName))
                .append(Component.newline())
                .append(Msg.mm("<gray>Rechtsklick zum Oeffnen")));
        td.setBillboard(Display.Billboard.CENTER);
        td.setAlignment(TextDisplay.TextAlignment.CENTER);
        td.setPersistent(true);
        td.setSeeThrough(true);
        return td.getUniqueId();
    }

    public Grave getGraveAtBlock(Location loc) {
        UUID id = blockIndex.get(key(loc));
        return id == null ? null : graves.get(id);
    }

    public boolean isGraveBlock(Location loc) {
        return blockIndex.containsKey(key(loc));
    }

    public void open(Player player, Grave grave) {
        boolean isOwner = grave.getOwner().equals(player.getUniqueId());
        boolean publicNow = System.currentTimeMillis() - grave.getCreatedAt() >= publicAfterMillis;
        if (!isOwner && !publicNow && !player.hasPermission("friendssmp.admin")) {
            long remain = (publicAfterMillis - (System.currentTimeMillis() - grave.getCreatedAt())) / 1000;
            Msg.actionbar(player, "<red>Nur " + grave.getOwnerName() + " kann dieses Grab oeffnen (frei in "
                    + (remain / 60) + "m).");
            return;
        }

        for (ItemStack item : grave.getItems()) {
            if (item == null || item.getType().isAir()) {
                continue;
            }
            Map<Integer, ItemStack> leftover = player.getInventory().addItem(item);
            for (ItemStack left : leftover.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), left);
            }
        }
        if (grave.getXp() > 0) {
            player.giveExp(grave.getXp());
        }
        remove(grave);
        Msg.send(player, "<green>Grab geoeffnet - alle Items und XP zurueckerhalten.");
    }

    public void remove(Grave grave) {
        Location block = grave.getBlock();
        if (block.getWorld() != null && block.getBlock().getType() == Material.CHEST) {
            block.getBlock().setType(Material.AIR);
        }
        if (grave.getHologramId() != null) {
            Entity holo = Bukkit.getEntity(grave.getHologramId());
            if (holo != null) {
                holo.remove();
            }
        }
        graves.remove(grave.getId());
        blockIndex.remove(key(block));
        save();
    }

    // --------------------------------------------------------- Persistierung

    @SuppressWarnings("unchecked")
    private void load() {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = cfg.getConfigurationSection("graves");
        if (root == null) {
            return;
        }
        for (String idKey : root.getKeys(false)) {
            UUID id;
            try {
                id = UUID.fromString(idKey);
            } catch (IllegalArgumentException e) {
                continue;
            }
            ConfigurationSection sec = root.getConfigurationSection(idKey);
            if (sec == null) {
                continue;
            }
            UUID owner;
            try {
                owner = UUID.fromString(sec.getString("owner", ""));
            } catch (IllegalArgumentException e) {
                continue;
            }
            String ownerName = sec.getString("ownerName", "?");
            Location block = Locations.load(sec, "block");
            if (block == null) {
                continue;
            }
            int xp = sec.getInt("xp", 0);
            long created = sec.getLong("created", System.currentTimeMillis());
            List<ItemStack> items = new ArrayList<>();
            for (Object obj : sec.getList("items", new ArrayList<>())) {
                if (obj instanceof ItemStack stack) {
                    items.add(stack);
                }
            }
            String holoStr = sec.getString("hologram");
            UUID holoId = null;
            if (holoStr != null) {
                try {
                    holoId = UUID.fromString(holoStr);
                } catch (IllegalArgumentException ignored) {
                }
            }

            // Grabstein-Block sicherstellen
            if (block.getWorld() != null && block.getBlock().getType() != Material.CHEST) {
                block.getBlock().setType(Material.CHEST);
            }
            // Hologramm sicherstellen
            if (holoId == null || Bukkit.getEntity(holoId) == null) {
                holoId = spawnHologram(ownerName, block);
            }

            Grave grave = new Grave(id, owner, ownerName, block, items, xp, created, holoId);
            graves.put(id, grave);
            blockIndex.put(key(block), id);
        }
        save();
    }

    public void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (Grave grave : graves.values()) {
            String base = "graves." + grave.getId();
            cfg.set(base + ".owner", grave.getOwner().toString());
            cfg.set(base + ".ownerName", grave.getOwnerName());
            ConfigurationSection sec = cfg.getConfigurationSection("graves." + grave.getId());
            if (sec != null) {
                Locations.save(sec, "block", grave.getBlock());
            }
            cfg.set(base + ".xp", grave.getXp());
            cfg.set(base + ".created", grave.getCreatedAt());
            cfg.set(base + ".items", grave.getItems());
            if (grave.getHologramId() != null) {
                cfg.set(base + ".hologram", grave.getHologramId().toString());
            }
        }
        try {
            if (!file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Konnte graves.yml nicht speichern: " + e.getMessage());
        }
    }
}
