package de.vigo.friendssmp.sleep;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.plugin.Plugin;

public class SleepListener implements Listener {

    private final Plugin plugin;
    private final long delayTicks;

    public SleepListener(Plugin plugin, int delaySeconds) {
        this.plugin = plugin;
        this.delayTicks = Math.max(1, delaySeconds) * 20L;
    }

    @EventHandler
    public void onBed(PlayerBedEnterEvent event) {
        if (event.getBedEnterResult() != PlayerBedEnterEvent.BedEnterResult.OK) {
            return;
        }
        Player player = event.getPlayer();
        World world = player.getWorld();

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline() || !player.isSleeping()) {
                return;
            }
            // Nacht ueberspringen
            world.setTime(1000L);
            world.setStorm(false);
            world.setThundering(false);
            Bukkit.broadcast(Msg.pre("<white>" + player.getName() + " <gray>hat die Nacht uebersprungen."));
        }, delayTicks);
    }
}
