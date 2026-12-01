package de.vigo.friendssmp.home;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class HomeCommand implements CommandExecutor, TabCompleter {

    private final HomeManager homes;

    public HomeCommand(HomeManager homes) {
        this.homes = homes;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, "<red>Nur Spieler.");
            return true;
        }
        String name = args.length >= 1 ? args[0] : "home";

        switch (command.getName().toLowerCase()) {
            case "sethome" -> homes.setHome(player, name);
            case "home" -> {
                if (args.length == 0 && homes.homeNames(player).isEmpty()) {
                    Msg.send(player, "<red>Du hast noch kein Home. Nutze <white>/sethome [Name]<red>.");
                    return true;
                }
                homes.home(player, name);
            }
            case "delhome" -> homes.delHome(player, name);
            default -> {
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (sender instanceof Player player && args.length == 1
                && (command.getName().equalsIgnoreCase("home") || command.getName().equalsIgnoreCase("delhome"))) {
            for (String name : homes.homeNames(player)) {
                if (name.startsWith(args[0].toLowerCase())) {
                    out.add(name);
                }
            }
        }
        return out;
    }
}
