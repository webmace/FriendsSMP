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
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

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
    /** Ausgewuerfelte Verzauberungen je Slot fuer das gerade eingelegte Item. */
    private final Map<UUID, List<Map<Enchantment, Integer>>> results = new HashMap<>();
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

    /**
     * Minecraft rechnet hier ohne Buecherregale (dritter Slot oft leer, Hinweise fuer niedrige Stufen).
     * Deshalb alle drei Angebote selbst auswuerfeln - fest am Zauber-Seed des Spielers, damit
     * Rausnehmen und Reinlegen nichts neu wuerfelt.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPrepare(PrepareItemEnchantEvent event) {
        Player player = event.getEnchanter();
        results.remove(player.getUniqueId());
        if (!portableEnchant.contains(player.getUniqueId()) || event.getEnchantmentBonus() >= SHELVES) {
            return;
        }
        EnchantmentOffer[] offers = event.getOffers();
        List<Map<Enchantment, Integer>> rolled = new ArrayList<>();
        int seed = player.getEnchantmentSeed();
        Random rnd = new Random(seed);
        for (int i = 0; i < offers.length && i < 3; i++) {
            int base = rnd.nextInt(8) + 1 + (SHELVES >> 1) + rnd.nextInt(SHELVES + 1);
            int cost = switch (i) {
                case 0 -> Math.max(base / 3, 1);
                case 1 -> base * 2 / 3 + 1;
                default -> Math.max(base, SHELVES * 2);
            };
            Random slotRnd = new Random(seed + i);
            Map<Enchantment, Integer> enchants = roll(event.getItem(), cost, slotRnd);
            rolled.add(enchants);
            if (enchants.isEmpty()) {
                offers[i] = null;
                continue;
            }
            List<Enchantment> keys = new ArrayList<>(enchants.keySet());
            Enchantment hint = keys.get(slotRnd.nextInt(keys.size()));
            offers[i] = new EnchantmentOffer(hint, enchants.get(hint), cost);
        }
        results.put(player.getUniqueId(), rolled);
    }

    private static Map<Enchantment, Integer> roll(ItemStack item, int cost, Random rnd) {
        ItemStack enchanted = Bukkit.getItemFactory().enchantWithLevels(item.clone(), cost, false, rnd);
        if (!(enchanted.getItemMeta() instanceof EnchantmentStorageMeta book)) {
            return new LinkedHashMap<>(enchanted.getEnchantments());
        }
        // Wie in Vanilla: Buecher verlieren bei mehreren Verzauberungen eine
        Map<Enchantment, Integer> stored = new LinkedHashMap<>(book.getStoredEnchants());
        if (stored.size() > 1) {
            stored.remove(new ArrayList<>(stored.keySet()).get(rnd.nextInt(stored.size())));
        }
        return stored;
    }

    /** Genau das geben, was fuer den angezeigten Hinweis ausgewuerfelt wurde. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent event) {
        List<Map<Enchantment, Integer>> rolled = results.get(event.getEnchanter().getUniqueId());
        int slot = event.whichButton();
        if (rolled == null || slot < 0 || slot >= rolled.size() || rolled.get(slot).isEmpty()) {
            return;
        }
        event.getEnchantsToAdd().clear();
        event.getEnchantsToAdd().putAll(rolled.get(slot));
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getType() == org.bukkit.event.inventory.InventoryType.ENCHANTING) {
            portableEnchant.remove(event.getPlayer().getUniqueId());
            results.remove(event.getPlayer().getUniqueId());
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

    /**
     * Ohne passenden Rang: Inhalt des alten Braustands zurueckgeben. Was nicht ins Inventar passt,
     * bleibt drin. false, wenn es nichts zurueckzugeben gibt.
     */
    public boolean returnBrewing(Player player) {
        Integer index = standIndex.get(player.getUniqueId());
        World w = index == null ? null : world();
        if (w == null || !(w.getBlockAt(index, Y, 0).getState() instanceof BrewingStand stand)) {
            return false;
        }
        Inventory inv = stand.getInventory();
        boolean found = false;
        boolean full = false;
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (item == null || item.getType().isAir()) {
                continue;
            }
            found = true;
            ItemStack left = player.getInventory().addItem(item.clone()).get(0);
            inv.setItem(i, left);
            full |= left != null;
        }
        if (found) {
            Msg.send(player, full
                    ? "<yellow>Inventar voll - der Rest bleibt im Braustand. Mach Platz und nutze nochmal <white>/braustand<yellow>."
                    : "<gray>Dein Rang hat keinen Braustand mehr. Du hast den Inhalt zurueckbekommen.");
        }
        return found;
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
