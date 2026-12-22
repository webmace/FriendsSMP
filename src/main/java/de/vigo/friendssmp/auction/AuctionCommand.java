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

/**
 * /ah                     Boerse oeffnen
 * /ah &lt;Preis&gt;             Item in der Hand fuer Taler verkaufen
 * /ah verkaufen [Preis]   dasselbe (ohne Preis: Preis-Menue)
 * /ah abholen             Items aus Tauschgeschaeften abholen
 * /ah tauschen &lt;Material&gt; &lt;Anzahl&gt;   alter Item-gegen-Item-Tausch
 */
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

        // Kurzform: /ah 500
        Long quickPrice = parsePrice(args[0]);
        if (quickPrice != null) {
            auctions.createSale(player, quickPrice);
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "abholen" -> auctions.givePickups(player);
            case "verkaufen", "sell" -> {
                if (args.length < 2) {
                    auctions.openSellMenu(player, AuctionManager.DEFAULT_PRICE);
                    return true;
                }
                Long price = parsePrice(args[1]);
                if (price == null) {
                    Msg.send(player, "<red>Der Preis muss eine Zahl sein, z. B. <white>/ah verkaufen 500");
                    return true;
                }
                auctions.createSale(player, price);
            }
            case "tauschen", "erstellen", "create" -> {
                if (args.length < 3) {
                    Msg.send(player, "<red>Nutzung: <white>/ah tauschen <Material> <Anzahl> <gray>(Item gegen Item)");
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

    /** "500", "1.000", "2k" -> Zahl, sonst null. */
    private static Long parsePrice(String raw) {
        String s = raw.toLowerCase().replace(".", "").replace("_", "");
        long factor = 1;
        if (s.endsWith("k")) {
            factor = 1000;
            s = s.substring(0, s.length() - 1);
        }
        if (s.isEmpty() || !s.chars().allMatch(Character::isDigit) || s.length() > 12) {
            return null;
        }
        return Long.parseLong(s) * factor;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : List.of("verkaufen", "abholen", "tauschen")) {
                if (s.startsWith(args[0].toLowerCase())) {
                    out.add(s);
                }
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("verkaufen")) {
            out.addAll(List.of("100", "500", "1000"));
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("tauschen") || args[0].equalsIgnoreCase("erstellen"))) {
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
