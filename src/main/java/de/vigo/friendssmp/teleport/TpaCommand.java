package de.vigo.friendssmp.teleport;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class TpaCommand implements CommandExecutor, TabCompleter {

    private final TpaManager tpa;

    public TpaCommand(TpaManager tpa) {
        this.tpa = tpa;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, "<red>Nur Spieler.");
            return true;
        }

        switch (command.getName().toLowerCase()) {
            case "tpa", "tpahere" -> {
                if (args.length < 1) {
                    Msg.send(player, "<red>Nutzung: <white>/" + command.getName() + " <Spieler>");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[0]);
                if (target == null || !target.isOnline()) {
                    Msg.send(player, "<red>Spieler nicht gefunden.");
                    return true;
                }
                tpa.request(player, target, command.getName().equalsIgnoreCase("tpahere"));
            }
            case "tpaccept" -> tpa.accept(player);
            case "tpdeny" -> tpa.deny(player);
            default -> {
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        String name = command.getName().toLowerCase();
        if ((name.equals("tpa") || name.equals("tpahere")) && args.length == 1) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p != sender && p.getName().toLowerCase().startsWith(args[0].toLowerCase())) {
                    out.add(p.getName());
                }
            }
        }
        return out;
    }
}
