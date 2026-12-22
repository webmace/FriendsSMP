package de.vigo.friendssmp.rank;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.Locale;

/**
 * Geheimer Befehl (Standard: /admin), der nicht in der plugin.yml registriert ist
 * und deshalb weder in der Tab-Vervollstaendigung noch in /help auftaucht.
 * Jeder Spieler kann ihn eingeben, um den konfigurierten geheimen Rang zu kaufen.
 */
public class SecretRankCommandListener implements Listener {

    private final RankManager ranks;
    private final boolean enabled;
    private final String commandToken;
    private final String rankId;

    public SecretRankCommandListener(RankManager ranks, boolean enabled, String commandName, String rankId) {
        this.ranks = ranks;
        this.enabled = enabled;
        String clean = commandName == null ? "" : commandName.trim().toLowerCase(Locale.ROOT);
        while (clean.startsWith("/")) {
            clean = clean.substring(1);
        }
        this.commandToken = clean.isEmpty() ? "" : "/" + clean;
        this.rankId = rankId == null ? "" : rankId.trim().toLowerCase(Locale.ROOT);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        if (!enabled || commandToken.isEmpty() || rankId.isEmpty()) {
            return;
        }
        String message = event.getMessage().trim();
        if (message.isEmpty()) {
            return;
        }
        int space = message.indexOf(' ');
        String firstToken = (space >= 0 ? message.substring(0, space) : message).toLowerCase(Locale.ROOT);
        if (!firstToken.equals(commandToken)) {
            return;
        }

        event.setCancelled(true);
        ranks.purchase(event.getPlayer(), rankId);
    }
}
