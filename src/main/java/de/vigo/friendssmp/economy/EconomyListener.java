package de.vigo.friendssmp.economy;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

public class EconomyListener implements Listener {

    private final EconomyManager economy;

    public EconomyListener(EconomyManager economy) {
        this.economy = economy;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        economy.ensureAccount(event.getPlayer());
    }
}
