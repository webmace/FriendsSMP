package de.vigo.friendssmp.economy;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * /money                         eigener Kontostand
 * /money <Spieler>               Kontostand eines anderen Spielers (Admin)
 * /money give|take|set <Spieler> <Betrag>   Kontostand aendern (Admin)
 */
public class MoneyCommand implements CommandExecutor, TabCompleter {

    private static final String ADMIN = "friendssmp.admin";
    private static final List<String> ADMIN_SUBS = List.of("give", "take", "set");

    private final EconomyManager economy;

    public MoneyCommand(EconomyManager economy) {
        this.economy = economy;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                Msg.send(sender, "<red>Nutze <white>/money <Spieler><red> in der Konsole.");
                return true;
            }
            Msg.send(player, "Dein Kontostand: <gold>" + economy.format(economy.getBalance(player.getUniqueId())));
            return true;
        }

        if (!sender.hasPermission(ADMIN)) {
            Msg.send(sender, "<red>Nutze <white>/money<red>, um deinen Kontostand zu sehen.");
            return true;
        }

        String sub = args[0].toLowerCase();
        if (!ADMIN_SUBS.contains(sub)) {
            UUID target = economy.findByName(args[0]);
            if (target == null) {
                Msg.send(sender, "<red>Spieler <white>" + args[0] + "<red> ist unbekannt.");
                return true;
            }
            Msg.send(sender, "Kontostand von <white>" + economy.getName(target) + "<gray>: <gold>"
                    + economy.format(economy.getBalance(target)));
            return true;
        }

        if (args.length < 3) {
            Msg.send(sender, "<red>Nutze <white>/money " + sub + " <Spieler> <Betrag><red>.");
            return true;
        }
        UUID target = economy.findByName(args[1]);
        if (target == null) {
            Msg.send(sender, "<red>Spieler <white>" + args[1] + "<red> ist unbekannt.");
            return true;
        }
        long amount;
        try {
            amount = Long.parseLong(args[2]);
        } catch (NumberFormatException e) {
            amount = -1;
        }
        if (amount < 0 || (amount == 0 && !sub.equals("set"))) {
            Msg.send(sender, "<red>Ungueltiger Betrag: <white>" + args[2]);
            return true;
        }

        String name = economy.getName(target);
        switch (sub) {
            case "give" -> economy.deposit(target, amount);
            case "take" -> {
                if (!economy.withdraw(target, amount)) {
                    Msg.send(sender, "<red>" + name + " hat nur <white>"
                            + economy.format(economy.getBalance(target)) + "<red>.");
                    return true;
                }
            }
            case "set" -> economy.setBalance(target, amount);
            default -> {
            }
        }
        Msg.send(sender, "Neuer Kontostand von <white>" + name + "<gray>: <gold>"
                + economy.format(economy.getBalance(target)));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission(ADMIN)) {
            return out;
        }
        if (args.length == 1) {
            String prefix = args[0].toLowerCase();
            for (String s : ADMIN_SUBS) {
                if (s.startsWith(prefix)) {
                    out.add(s);
                }
            }
            for (String name : economy.knownNames()) {
                if (name.toLowerCase().startsWith(prefix)) {
                    out.add(name);
                }
            }
        } else if (args.length == 2 && ADMIN_SUBS.contains(args[0].toLowerCase())) {
            String prefix = args[1].toLowerCase();
            for (String name : economy.knownNames()) {
                if (name.toLowerCase().startsWith(prefix)) {
                    out.add(name);
                }
            }
        }
        return out;
    }
}
