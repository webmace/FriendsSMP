package de.vigo.friendssmp.auction;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class AuctionCommand implements CommandExecutor, TabCompleter {

    private final AuctionManager auctions;

    public AuctionCommand(AuctionManager auctions) {
        this.auctions = auctions;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, "<red>Nur Spieler.");
            return true;
        }

        if (args.length == 0) {
            auctions.openMenu(player, 0);
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "abholen" -> auctions.givePickups(player);
            case "erstellen", "create" -> {
                if (args.length < 3) {
                    Msg.send(player, "<red>Nutzung: <white>/tauschen erstellen <Material> <Anzahl>");
                    return true;
                }
                Material want = Material.matchMaterial(args[1]);
                if (want == null) {
                    Msg.send(player, "<red>Unbekanntes Material: <white>" + args[1]);
                    return true;
                }
                int amount;
                try {
                    amount = Integer.parseInt(args[2]);
                } catch (NumberFormatException e) {
                    Msg.send(player, "<red>Anzahl muss eine Zahl sein.");
                    return true;
                }
                auctions.createOffer(player, want, amount);
            }
            default -> auctions.openMenu(player, 0);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : List.of("erstellen", "abholen")) {
                if (s.startsWith(args[0].toLowerCase())) {
                    out.add(s);
                }
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("erstellen")) {
            String prefix = args[1].toUpperCase();
            for (Material m : Material.values()) {
                if (m.isItem() && m.name().startsWith(prefix)) {
                    out.add(m.name());
                    if (out.size() >= 30) {
                        break;
                    }
                }
            }
        }
        return out;
    }
}
