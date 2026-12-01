package de.vigo.friendssmp.stats;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class StatsCommand implements CommandExecutor, TabCompleter {

    private final StatsManager stats;

    public StatsCommand(StatsManager stats) {
        this.stats = stats;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, "<red>Nur Spieler.");
            return true;
        }
        if (!player.hasPermission("friendssmp.admin")) {
            Msg.send(player, "<red>Dafuer fehlt dir die Berechtigung.");
            return true;
        }
        if (args.length < 1 || !StatsManager.TYPES.contains(args[0].toLowerCase())) {
            Msg.send(player, "<red>Nutzung: <white>/setstats <kills|deaths|blocks|playtime>");
            return true;
        }
        if (stats.createHologram(player, args[0].toLowerCase())) {
            Msg.send(player, "<green>Statistik-Wand fuer <white>" + args[0].toLowerCase()
                    + " <green>an deiner Position erstellt.");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String type : StatsManager.TYPES) {
                if (type.startsWith(args[0].toLowerCase())) {
                    out.add(type);
                }
            }
        }
        return out;
    }
}
