package de.vigo.friendssmp.world;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

/**
 * Schuetzt die Lobby: kein PvP und kein Block-Abbau/-Setzen fuer normale Spieler.
 */
public class LobbyListener implements Listener {

    private final SpawnManager spawn;

    public LobbyListener(SpawnManager spawn) {
        this.spawn = spawn;
    }

    @EventHandler(ignoreCancelled = true)
    public void onPvp(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        if (spawn.isInLobby(victim.getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission("friendssmp.admin")) {
            return;
        }
        if (spawn.isInLobby(event.getBlock().getLocation())) {
            event.setCancelled(true);
            Msg.actionbar(player, "<red>In der Lobby kannst du keine Bloecke abbauen.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission("friendssmp.admin")) {
            return;
        }
        if (spawn.isInLobby(event.getBlock().getLocation())) {
            event.setCancelled(true);
            Msg.actionbar(player, "<red>In der Lobby kannst du keine Bloecke setzen.");
        }
    }
}
