package de.vigo.friendssmp.rank;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * /rang  oeffnet das GUI zum Ansehen und Kaufen von Raengen.
 */
public class RankCommand implements CommandExecutor {

    private final RankManager ranks;

    public RankCommand(RankManager ranks) {
        this.ranks = ranks;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, "<red>Nur Spieler.");
            return true;
        }
        if (ranks.buyableOffers().isEmpty()) {
            Msg.send(player, "<red>Es gibt aktuell keine kaufbaren Raenge.");
            return true;
        }
        ranks.openMenu(player);
        return true;
    }
}
