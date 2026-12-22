package de.vigo.friendssmp.grave;

import de.vigo.friendssmp.util.Locations;
import de.vigo.friendssmp.util.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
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

    /** Suchradius (Bloecke) um den Todesort fuer einen freien Grab-Platz. */
    private static final int SEARCH_RADIUS = 5;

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
        Location block = findFreeBlock(deathLoc);
        if (block == null) {
            return null;
        }
        // Ersetzten Block merken (Wasser, Gras, Schnee ...), damit er beim Oeffnen zurueckkommt
        Block target = block.getBlock();
        String replaced = target.getType().isAir() ? null : target.getBlockData().getAsString();
        // Grabstein setzen
        target.setType(Material.CHEST, false);

        UUID holoId = spawnHologram(owner.getName(), block);

        Grave grave = new Grave(UUID.randomUUID(), owner.getUniqueId(), owner.getName(),
                block, new ArrayList<>(items), xp, System.currentTimeMillis(), holoId);
        grave.setReplacedBlock(replaced);
        graves.put(grave.getId(), grave);
        blockIndex.put(key(block), grave.getId());
        save();
        return grave;
    }

    /**
     * Naechster freier Block zum Todesort (bei Gleichstand der hoehere), sonst der
     * erste freie Block senkrecht darueber. Ersetzt nie feste Bloecke oder Graeber.
     *
     * @return null, falls nirgends Platz ist
     */
    private Location findFreeBlock(Location origin) {
        World world = origin.getWorld();
        if (world == null) {
            return null;
        }
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight() - 1;
        int x = origin.getBlockX();
        int y = Math.clamp(origin.getBlockY(), minY, maxY);
        int z = origin.getBlockZ();

        Block best = null;
        int bestDist = Integer.MAX_VALUE;
        for (int dy = SEARCH_RADIUS; dy >= -SEARCH_RADIUS; dy--) {
            if (y + dy < minY || y + dy > maxY) {
                continue;
            }
            for (int dx = -SEARCH_RADIUS; dx <= SEARCH_RADIUS; dx++) {
                for (int dz = -SEARCH_RADIUS; dz <= SEARCH_RADIUS; dz++) {
                    // Luft wird immer vor Wasser/Pflanzen/Schnee bevorzugt, damit nichts ersetzt wird
                    int dist = dx * dx + dy * dy + dz * dz;
                    if (dist >= bestDist) {
                        continue;
                    }
                    Block candidate = world.getBlockAt(x + dx, y + dy, z + dz);
                    if (!candidate.getType().isAir()) {
                        dist += 1_000;
                        if (dist >= bestDist) {
                            continue;
                        }
                    }
                    if (isFree(candidate)) {
                        best = candidate;
                        bestDist = dist;
                    }
                }
            }
        }
        for (int up = y + SEARCH_RADIUS + 1; best == null && up <= maxY; up++) {
            Block candidate = world.getBlockAt(x, up, z);
            if (isFree(candidate)) {
                best = candidate;
            }
        }
        return best == null ? null : best.getLocation();
    }

    /** Luft, Fluessigkeiten, Gras usw. - aber nie der Platz eines bestehenden Grabes. */
    private boolean isFree(Block block) {
        return block.isReplaceable() && !isGraveBlock(block.getLocation());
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
            // Ursprünglichen Block zurücksetzen statt einfach Luft
            org.bukkit.block.data.BlockData restore = null;
            if (grave.getReplacedBlock() != null) {
                try {
                    restore = Bukkit.createBlockData(grave.getReplacedBlock());
                } catch (IllegalArgumentException ignored) {
                }
            }
            if (restore != null) {
                block.getBlock().setBlockData(restore);
            } else {
                block.getBlock().setType(Material.AIR);
            }
        }
        if (grave.getHologramId() != null) {
            Entity holo = Bukkit.getEntity(grave.getHologramId());
            if (holo != null) {
                holo.remove();
            }
        }
        graves.remove(grave.getId());
        blockIndex.remove(key(block), grave.getId());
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

            boolean moved = false;
            // Platz von einem anderen Grab oder Block belegt (Altdaten): Grab versetzen
            if (isGraveBlock(block)
                    || (block.getBlock().getType() != Material.CHEST && !isFree(block.getBlock()))) {
                Location free = findFreeBlock(block);
                if (free == null) {
                    plugin.getLogger().warning("Kein freier Platz fuer Grab " + id + " von " + ownerName
                            + " - Position bleibt unveraendert.");
                } else {
                    block = free;
                    moved = true;
                    Entity oldHolo = holoId == null ? null : Bukkit.getEntity(holoId);
                    if (oldHolo != null) {
                        oldHolo.remove();
                    }
                    holoId = null;
                }
            }
            // Grabstein-Block sicherstellen
            String replacedNow = null;
            if (isFree(block.getBlock())) {
                if (!block.getBlock().getType().isAir()) {
                    replacedNow = block.getBlock().getBlockData().getAsString();
                }
                block.getBlock().setType(Material.CHEST, false);
            }
            // Hologramm sicherstellen
            if (holoId == null || Bukkit.getEntity(holoId) == null) {
                holoId = spawnHologram(ownerName, block);
            }

            Grave grave = new Grave(id, owner, ownerName, block, items, xp, created, holoId);
            grave.setReplacedBlock(replacedNow != null || moved ? replacedNow : sec.getString("replaced"));
            graves.put(id, grave);
            blockIndex.putIfAbsent(key(block), id);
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
            if (grave.getReplacedBlock() != null) {
                cfg.set(base + ".replaced", grave.getReplacedBlock());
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
