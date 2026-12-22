package de.vigo.friendssmp.scythe;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * /schattensense             oeffnet das Info-/Rezept-/Admin-Menue
 * /schattensense an|aus|toggle   schaltet die Schattensense um (Owner/OP)
 * /schattensense give [Spieler]  gibt eine Schattensense (Owner/OP)
 */
public class ShadowScytheCommand implements CommandExecutor, TabCompleter {

    private final ShadowScytheManager manager;

    public ShadowScytheCommand(ShadowScytheManager manager) {
        this.manager = manager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // /sensegeben [Spieler] [Anzahl] - reiner Admin-Befehl
        if (command.getName().equalsIgnoreCase("sensegeben")) {
            if (!sender.hasPermission(ShadowScytheManager.ADMIN_PERM)) {
                Msg.send(sender, "<red>Dafuer fehlt dir die Berechtigung.");
                return true;
            }
            String[] giveArgs = new String[args.length + 1];
            giveArgs[0] = "give";
            System.arraycopy(args, 0, giveArgs, 1, args.length);
            args = giveArgs;
        } else if (args.length == 0) {
            if (sender instanceof Player player) {
                manager.openMenu(player);
            } else {
                Msg.send(sender, "<gray>Schattensense ist aktuell: "
                        + (manager.isEnabled() ? "<green>AN" : "<red>AUS")
                        + "<gray>. Nutze <white>/schattensense an|aus|toggle<gray>.");
            }
            return true;
        }

        if (!sender.hasPermission(ShadowScytheManager.ADMIN_PERM)) {
            Msg.send(sender, "<red>Dafuer fehlt dir die Berechtigung.");
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "an", "on", "enable" -> {
                manager.setEnabled(true);
                Bukkit.broadcast(Msg.pre("<light_purple>Die <bold>Schattensense</bold> wurde <green>aktiviert<light_purple>!"));
            }
            case "aus", "off", "disable" -> {
                manager.setEnabled(false);
                Bukkit.broadcast(Msg.pre("<light_purple>Die <bold>Schattensense</bold> wurde <red>deaktiviert<light_purple>."));
            }
            case "toggle" -> {
                boolean now = manager.toggle();
                Bukkit.broadcast(Msg.pre("<light_purple>Die <bold>Schattensense</bold> ist jetzt "
                        + (now ? "<green><bold>AN</bold>" : "<red><bold>AUS</bold>") + "<light_purple>."));
            }
            case "give", "geben" -> {
                Player target;
                if (args.length >= 2) {
                    target = Bukkit.getPlayerExact(args[1]);
                    if (target == null) {
                        Msg.send(sender, "<red>Spieler <white>" + args[1] + "<red> ist nicht online.");
                        return true;
                    }
                } else if (sender instanceof Player self) {
                    target = self;
                } else {
                    Msg.send(sender, "<red>Nutze <white>/sensegeben <Spieler> [Anzahl]<red>.");
                    return true;
                }
                int count = 1;
                if (args.length >= 3) {
                    try {
                        count = Math.clamp(Integer.parseInt(args[2]), 1, 36);
                    } catch (NumberFormatException e) {
                        Msg.send(sender, "<red>Anzahl muss eine Zahl sein.");
                        return true;
                    }
                }
                for (int i = 0; i < count; i++) {
                    Map<Integer, ItemStack> left = target.getInventory().addItem(manager.createScythe());
                    for (ItemStack item : left.values()) {
                        target.getWorld().dropItemNaturally(target.getLocation(), item);
                    }
                }
                target.playSound(target.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 0.8f, 0.8f);
                Msg.send(sender, "<green>" + (count == 1 ? "Schattensense" : count + "x Schattensense")
                        + " an <white>" + target.getName() + "<green> vergeben."
                        + (manager.isEnabled() ? "" : " <gray>(Hinweis: Schattensense ist gerade AUS - /schattensense an)"));
                if (!target.equals(sender)) {
                    Msg.send(target, "<light_purple>Du hast die <bold>Schattensense</bold> erhalten.");
                }
            }
            default -> Msg.send(sender, "<red>Nutze <white>/schattensense [an|aus|toggle|give]<red>.");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission(ShadowScytheManager.ADMIN_PERM)) {
            return out;
        }
        if (command.getName().equalsIgnoreCase("sensegeben")) {
            if (args.length == 1) {
                String prefix = args[0].toLowerCase(Locale.ROOT);
                for (Player online : Bukkit.getOnlinePlayers()) {
                    if (online.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                        out.add(online.getName());
                    }
                }
            }
            return out;
        }
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            for (String s : List.of("an", "aus", "toggle", "give")) {
                if (s.startsWith(prefix)) {
                    out.add(s);
                }
            }
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("geben"))) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    out.add(online.getName());
                }
            }
        }
        return out;
    }
}
