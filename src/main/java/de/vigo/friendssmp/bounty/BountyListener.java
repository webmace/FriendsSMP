package de.vigo.friendssmp.bounty;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

public class BountyListener implements Listener {

    private final BountyManager bounty;

    public BountyListener(BountyManager bounty) {
        this.bounty = bounty;
    }

    /** Neuer Spieler (noch ohne Kopfwert) -> alle Werte neu berechnen. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        if (!bounty.isKnown(event.getPlayer().getUniqueId())) {
            bounty.recalculate();
        }
    }
}
