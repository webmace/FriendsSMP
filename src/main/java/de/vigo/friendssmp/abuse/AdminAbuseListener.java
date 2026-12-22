package de.vigo.friendssmp.abuse;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.Plugin;

/**
 * Listener fuer das Admin-Abuse-Menue sowie das Nachziehen von aktivem Staerke II
 * beim Join und Respawn.
 */
public class AdminAbuseListener implements Listener {

    private final Plugin plugin;
    private final AdminAbuseManager manager;

    public AdminAbuseListener(Plugin plugin, AdminAbuseManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof AdminAbuseHolder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getClickedInventory() == null
                || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }
        if (!player.hasPermission(AdminAbuseManager.ADMIN_PERM)) {
            player.closeInventory();
            return;
        }

        int slot = event.getSlot();
        switch (slot) {
            case AdminAbuseManager.SLOT_DOUBLE_BOUNTY -> {
                manager.toggleDoubleBounty();
                manager.openMenu(player);
            }
            case AdminAbuseManager.SLOT_KEEP_INVENTORY -> {
                manager.toggleKeepInventory();
                manager.openMenu(player);
            }
            case AdminAbuseManager.SLOT_STRENGTH_STATUS, AdminAbuseManager.SLOT_STRENGTH_STOP -> {
                if (manager.isStrengthActive()) {
                    manager.stopStrength(true);
                    manager.openMenu(player);
                } else {
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 0.8f);
                }
            }
            case AdminAbuseManager.SLOT_STRENGTH_1M -> {
                manager.activateStrength(1);
                manager.openMenu(player);
            }
            case AdminAbuseManager.SLOT_STRENGTH_5M -> {
                manager.activateStrength(5);
                manager.openMenu(player);
            }
            case AdminAbuseManager.SLOT_STRENGTH_10M -> {
                manager.activateStrength(10);
                manager.openMenu(player);
            }
            case AdminAbuseManager.SLOT_STRENGTH_30M -> {
                manager.activateStrength(30);
                manager.openMenu(player);
            }
            default -> {
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof AdminAbuseHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        manager.applyActiveStrengthTo(event.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        if (!manager.isStrengthActive()) {
            return;
        }
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                manager.applyActiveStrengthTo(player);
            }
        });
    }
}
