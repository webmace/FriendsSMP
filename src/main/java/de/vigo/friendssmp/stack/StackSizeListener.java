package de.vigo.friendssmp.stack;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Hoehere Stapelgroessen (z. B. TNT-Loren bis 99). Setzt die Stapelgroesse als Item-Komponente
 * ueberall, wo die Items entstehen oder auftauchen: Crafting, gedroppte Items, Aufheben,
 * Kisten oeffnen, Join und alle 5 Sekunden im Spieler-Inventar (fuer /give, Kreativ usw.).
 */
public class StackSizeListener implements Listener {

    private final Map<Material, Integer> sizes = new EnumMap<>(Material.class);

    public StackSizeListener(ConfigurationSection section, Logger logger) {
        if (section != null) {
            for (String key : section.getKeys(false)) {
                Material mat = Material.matchMaterial(key.toUpperCase(Locale.ROOT));
                if (mat == null || !mat.isItem()) {
                    logger.warning("stack-sizes: unbekanntes Item '" + key + "'.");
                    continue;
                }
                if (mat.getMaxDurability() > 0) {
                    logger.warning("stack-sizes: '" + key + "' hat Haltbarkeit und kann nicht gestapelt werden.");
                    continue;
                }
                sizes.put(mat, Math.clamp(section.getInt(key, 64), 1, 99));
            }
        }
    }

    public boolean isEmpty() {
        return sizes.isEmpty();
    }

    public void start(Plugin plugin) {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                fix(p.getInventory());
            }
        }, 100L, 100L);
    }

    /** true, wenn das Item angepasst wurde. */
    private boolean fix(ItemStack item) {
        if (item == null) {
            return false;
        }
        Integer size = sizes.get(item.getType());
        if (size == null) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || (meta.hasMaxStackSize() && meta.getMaxStackSize() == size)) {
            return false;
        }
        meta.setMaxStackSize(size);
        item.setItemMeta(meta);
        return true;
    }

    private void fix(Inventory inv) {
        ItemStack[] contents = inv.getContents();
        for (int i = 0; i < contents.length; i++) {
            if (fix(contents[i])) {
                inv.setItem(i, contents[i]);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCraft(PrepareItemCraftEvent event) {
        ItemStack result = event.getInventory().getResult();
        if (fix(result)) {
            event.getInventory().setResult(result);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpawn(ItemSpawnEvent event) {
        ItemStack stack = event.getEntity().getItemStack();
        if (fix(stack)) {
            event.getEntity().setItemStack(stack);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        ItemStack stack = event.getItem().getItemStack();
        if (fix(stack)) {
            event.getItem().setItemStack(stack);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        fix(event.getInventory());
        fix(event.getPlayer().getInventory());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        fix(event.getPlayer().getInventory());
    }
}
