package de.vigo.friendssmp.perk;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.block.BrewingStand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.enchantments.EnchantmentOffer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Tragbarer Zaubertisch (Kosten wie mit 15 Buecherregalen) und persoenliche Braustaende.
 * Die Braustaende stehen als echte Bloecke in einer leeren Extra-Welt, die niemand betreten kann,
 * damit sie weiterbrauen, auch wenn das Menue geschlossen ist.
 */
public class PortableStations implements Listener {

    private static final String WORLD_NAME = "friendssmp_braustaende";
    private static final int SHELVES = 15;
    private static final int Y = 64;

    private final Plugin plugin;
    private final File file;
    private final Map<UUID, Integer> standIndex = new HashMap<>();
    private final Set<UUID> portableEnchant = new HashSet<>();
    private final Map<UUID, EnchantmentOffer[]> shownOffers = new HashMap<>();
    private World world;

    public PortableStations(Plugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "braustaende.yml");
        load();
        // Gibt es schon Braustaende, Welt direkt laden, damit sie weiterbrauen
        if (!standIndex.isEmpty()) {
            world();
        }
    }

    // ------------------------------------------------------------ Zaubertisch

    public void openEnchanting(Player player) {
        portableEnchant.add(player.getUniqueId());
        player.openEnchanting(null, true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPrepare(PrepareItemEnchantEvent event) {
        if (!portableEnchant.contains(event.getEnchanter().getUniqueId()) || event.getEnchantmentBonus() >= SHELVES) {
            return;
        }
        EnchantmentOffer[] offers = event.getOffers();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int base = rnd.nextInt(8) + 1 + (SHELVES >> 1) + rnd.nextInt(SHELVES + 1);
        int[] costs = {Math.max(base / 3, 1), base * 2 / 3 + 1, Math.max(base, SHELVES * 2)};
        for (int i = 0; i < offers.length && i < 3; i++) {
            if (offers[i] != null) {
                offers[i].setCost(Math.max(offers[i].getCost(), costs[i]));
            }
        }
        shownOffers.put(event.getEnchanter().getUniqueId(), offers.clone());
    }

    /** Der angezeigte Hinweis soll auch drin sein (er wurde fuer weniger Regale berechnet). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent event) {
        if (!portableEnchant.contains(event.getEnchanter().getUniqueId())) {
            return;
        }
        EnchantmentOffer[] offers = shownOffers.get(event.getEnchanter().getUniqueId());
        int slot = event.whichButton();
        if (offers == null || slot < 0 || slot >= offers.length || offers[slot] == null) {
            return;
        }
        Enchantment hint = offers[slot].getEnchantment();
        Map<Enchantment, Integer> add = event.getEnchantsToAdd();
        if (add.containsKey(hint)) {
            return;
        }
        for (Enchantment e : add.keySet()) {
            if (e.conflictsWith(hint)) {
                return;
            }
        }
        add.put(hint, offers[slot].getEnchantmentLevel());
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getType() == org.bukkit.event.inventory.InventoryType.ENCHANTING) {
            portableEnchant.remove(event.getPlayer().getUniqueId());
            shownOffers.remove(event.getPlayer().getUniqueId());
        }
    }

    // ------------------------------------------------------------ Braustand

    public void openBrewing(Player player) {
        World w = world();
        if (w == null) {
            Msg.send(player, "<red>Der Braustand ist gerade nicht verfuegbar.");
            return;
        }
        int index = standIndex.computeIfAbsent(player.getUniqueId(), k -> standIndex.size());
        save();
        Block block = w.getBlockAt(index, Y, 0);
        w.addPluginChunkTicket(block.getX() >> 4, 0, plugin);
        if (block.getType() != Material.BREWING_STAND) {
            block.setType(Material.BREWING_STAND, false);
        }
        if (block.getState() instanceof BrewingStand stand) {
            player.openInventory(stand.getInventory());
        }
    }

    private static class VoidGenerator extends ChunkGenerator {
    }

    private World world() {
        if (world != null) {
            return world;
        }
        world = Bukkit.getWorld(WORLD_NAME);
        if (world == null) {
            world = new WorldCreator(WORLD_NAME).generator(new VoidGenerator())
                    .generateStructures(false).createWorld();
        }
        if (world != null) {
            world.setGameRule(org.bukkit.GameRule.DO_MOB_SPAWNING, false);
            for (int index : standIndex.values()) {
                world.addPluginChunkTicket(index >> 4, 0, plugin);
            }
        }
        return world;
    }

    public static boolean isStationWorld(World w) {
        return w != null && w.getName().equals(WORLD_NAME);
    }

    // ------------------------------------------------------------ Persistierung

    private void load() {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        var sec = cfg.getConfigurationSection("staende");
        if (sec == null) {
            return;
        }
        for (String key : sec.getKeys(false)) {
            try {
                standIndex.put(UUID.fromString(key), sec.getInt(key));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<UUID, Integer> e : standIndex.entrySet()) {
            cfg.set("staende." + e.getKey(), e.getValue());
        }
        try {
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Konnte braustaende.yml nicht speichern: " + e.getMessage());
        }
    }
}
