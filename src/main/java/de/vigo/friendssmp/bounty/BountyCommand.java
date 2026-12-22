package de.vigo.friendssmp.bounty;

import de.vigo.friendssmp.economy.EconomyManager;
import de.vigo.friendssmp.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * /kopfgeld                Liste aller Koepfe und ihrer Werte
 * /kopfgeld verkaufen      Kopf in der Hand verkaufen
 * /kopfgeld neuberechnen   Werte sofort neu berechnen (Admin)
 */
public class BountyCommand implements CommandExecutor, TabCompleter {

    private static final String ADMIN = "friendssmp.admin";

    private final BountyManager bounty;
    private final EconomyManager economy;

    public BountyCommand(BountyManager bounty, EconomyManager economy) {
        this.bounty = bounty;
        this.economy = economy;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase();
        switch (sub) {
            case "" -> list(sender);
            case "verkaufen", "sell" -> {
                if (sender instanceof Player player) {
                    bounty.sell(player);
                } else {
                    Msg.send(sender, "<red>Nur Spieler.");
                }
            }
            case "neuberechnen" -> {
                if (!sender.hasPermission(ADMIN)) {
                    Msg.send(sender, "<red>Dafuer fehlt dir die Berechtigung.");
                    return true;
                }
                bounty.recalculate();
                Msg.send(sender, "<green>Kopfgeld neu berechnet.");
            }
            default -> Msg.send(sender, "<red>Nutze <white>/kopfgeld<red> oder <white>/kopfgeld verkaufen<red>.");
        }
        return true;
    }

    private void list(CommandSender sender) {
        Map<UUID, Long> values = bounty.values();
        if (values.isEmpty()) {
            Msg.send(sender, "<gray>Noch keine Kopfgelder.");
            return;
        }
        long mult = bounty.multiplier();
        Msg.send(sender, "<gold>Kopfgeld auf Spielerkoepfe:"
                + (mult > 1 ? " <yellow><bold>(⚡ 2x AKTIV!)</bold>" : ""));
        int rank = 1;
        for (Map.Entry<UUID, Long> e : values.entrySet()) {
            Msg.raw(sender, "<gray>" + rank++ + ". <white>" + bounty.nameOf(e.getKey())
                    + " <dark_gray>- <gold>" + economy.format(e.getValue() * mult));
        }
        Msg.raw(sender, "<gray>Kopf in die Hand nehmen und <white>/kopfgeld verkaufen<gray> nutzen.");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            List<String> subs = new ArrayList<>(List.of("verkaufen"));
            if (sender.hasPermission(ADMIN)) {
                subs.add("neuberechnen");
            }
            for (String s : subs) {
                if (s.startsWith(args[0].toLowerCase())) {
                    out.add(s);
                }
            }
        }
        return out;
    }
}
