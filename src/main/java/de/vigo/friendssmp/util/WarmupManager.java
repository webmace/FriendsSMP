package de.vigo.friendssmp.util;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Teleport-Warmup: der Spieler muss N Sekunden stillstehen und darf keinen
 * Schaden nehmen. Bewegung (Blockwechsel) oder Schaden brechen ab.
 */
public class WarmupManager implements Listener {

    private final Plugin plugin;
    private final Map<UUID, BukkitRunnable> active = new HashMap<>();

    public WarmupManager(Plugin plugin) {
        this.plugin = plugin;
    }

    public boolean isWarming(UUID id) {
        return active.containsKey(id);
    }

    public void cancel(UUID id) {
        BukkitRunnable task = active.remove(id);
        if (task != null) {
            task.cancel();
        }
    }

    public void start(Player player, int seconds, Location destination, Runnable onDone) {
        cancel(player.getUniqueId());
        final Location start = player.getLocation().clone();

        BukkitRunnable task = new BukkitRunnable() {
            int remaining = seconds;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    active.remove(player.getUniqueId());
                    cancel();
                    return;
                }
                if (remaining <= 0) {
                    active.remove(player.getUniqueId());
                    cancel();
                    player.teleport(destination);
                    player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
                    Msg.actionbar(player, "<green>Teleportiert!");
                    onDone.run();
                    return;
                }
                Msg.actionbar(player, "<yellow>Teleport in <gold>" + remaining + "s <yellow>- nicht bewegen!");
                remaining--;
            }
        };
        active.put(player.getUniqueId(), task);
        task.runTaskTimer(plugin, 0L, 20L);
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (!isWarming(id)) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) {
            return;
        }
        boolean movedBlock = from.getBlockX() != to.getBlockX()
                || from.getBlockY() != to.getBlockY()
                || from.getBlockZ() != to.getBlockZ()
                || from.getWorld() == null || !from.getWorld().equals(to.getWorld());
        if (movedBlock) {
            cancel(id);
            Msg.actionbar(event.getPlayer(), "<red>Teleport abgebrochen (Bewegung).");
        }
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && isWarming(player.getUniqueId())) {
            cancel(player.getUniqueId());
            Msg.actionbar(player, "<red>Teleport abgebrochen (Schaden).");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cancel(event.getPlayer().getUniqueId());
    }

    public void shutdown() {
        for (BukkitRunnable task : active.values()) {
            task.cancel();
        }
        active.clear();
    }
}
