package de.vigo.friendssmp.end;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.Vector;

public class EndLockListener implements Listener {

    private final EndLockManager endLock;

    public EndLockListener(EndLockManager endLock) {
        this.endLock = endLock;
    }

    @EventHandler
    public void onPortal(PlayerPortalEvent event) {
        if (event.getCause() != PlayerTeleportEvent.TeleportCause.END_PORTAL) {
            return;
        }
        Player player = event.getPlayer();
        if (player.hasPermission("friendssmp.admin") || endLock.isUnlocked()) {
            return;
        }
        // Zielwelt waere das End -> blockieren
        event.setCancelled(true);
        // Sanft zurueckstossen
        Vector push = player.getLocation().getDirection().multiply(-0.6);
        push.setY(0.35);
        player.setVelocity(push);
        Msg.actionbar(player, "<red>Das End oeffnet erst in <yellow>" + endLock.remainingText() + "<red>!");
        Msg.send(player, "<red>Das End ist noch gesperrt. Oeffnet in <yellow>" + endLock.remainingText() + "<red>.");
    }
}
