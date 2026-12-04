package de.vigo.friendssmp.web;

import de.vigo.friendssmp.util.Msg;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * /karte  schickt einen persoenlichen Anmelde-Link fuer die Web-Karte.
 */
public class MapCommand implements CommandExecutor {

    private final WebServer web;

    public MapCommand(WebServer web) {
        this.web = web;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, "<red>Nur Spieler.");
            return true;
        }
        if (web == null) {
            Msg.send(player, "<red>Die Web-Karte ist nicht aktiviert.");
            return true;
        }
        String link = web.loginLink(player);
        player.sendMessage(Msg.pre("<green><u>Klicke hier, um die Karte zu oeffnen</u>")
                .clickEvent(ClickEvent.openUrl(link))
                .hoverEvent(HoverEvent.showText(Msg.mm("<gray>Persoenlicher Link, nicht weitergeben"))));
        Msg.raw(player, "<gray>Der Link gilt " + web.codeMinutes() + " Minuten und nur einmal.");
        return true;
    }
}
