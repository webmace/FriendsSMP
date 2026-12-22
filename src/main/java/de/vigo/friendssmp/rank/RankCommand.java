package de.vigo.friendssmp.rank;

import de.vigo.friendssmp.perk.PerkManager;
import de.vigo.friendssmp.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * /rang                          GUI zum Kaufen von Raengen
 * /rang give &lt;Spieler&gt; &lt;Rang&gt;     Rang oder Premium (prime/suprime) vergeben (Admin, auch Konsole/Shop)
 * /rang entfernen &lt;Spieler&gt; premium   Premium wieder wegnehmen (Admin)
 */
public class RankCommand implements CommandExecutor, TabCompleter {

    private static final String ADMIN = "friendssmp.admin";

    private final RankManager ranks;
    private final PerkManager perks;

    public RankCommand(RankManager ranks, PerkManager perks) {
        this.ranks = ranks;
        this.perks = perks;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length >= 1 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("geben"))) {
            give(sender, args);
            return true;
        }
        if (args.length >= 1 && (args[0].equalsIgnoreCase("entfernen") || args[0].equalsIgnoreCase("remove"))) {
            remove(sender, args);
            return true;
        }
        if (!(sender instanceof Player player)) {
            Msg.send(sender, "<red>Nutze <white>/rang give <Spieler> <Rang><red>.");
            return true;
        }
        if (ranks.buyableOffers().isEmpty()) {
            Msg.send(player, "<red>Es gibt aktuell keine kaufbaren Raenge.");
            return true;
        }
        ranks.openMenu(player);
        return true;
    }

    private record Target(UUID id, String name) {
    }

    private Target resolve(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return new Target(online.getUniqueId(), online.getName());
        }
        OfflinePlayer off = Bukkit.getOfflinePlayerIfCached(name);
        if (off != null && off.getName() != null) {
            return new Target(off.getUniqueId(), off.getName());
        }
        return null;
    }

    private void give(CommandSender sender, String[] args) {
        if (!sender.hasPermission(ADMIN)) {
            Msg.send(sender, "<red>Dafuer fehlt dir die Berechtigung.");
            return;
        }
        if (args.length < 3) {
            Msg.send(sender, "<red>Nutze <white>/rang give <Spieler> <Rang><red>. Raenge: <white>" + String.join(", ", allRanks()));
            return;
        }
        Target target = resolve(args[1]);
        if (target == null) {
            Msg.send(sender, "<red>Spieler <white>" + args[1] + "<red> war noch nie auf dem Server.");
            return;
        }
        String rankId = args[2].toLowerCase(Locale.ROOT);
        PerkManager.PremiumTier tier = perks.tier(rankId);
        if (tier != null) {
            perks.setPremium(target.id(), target.name(), tier);
            Msg.send(sender, "<green>" + target.name() + " hat jetzt <bold>" + tier.name() + "</bold><green>.");
            Bukkit.broadcast(Msg.pre("<white>" + target.name() + " <gray>ist jetzt " + tier.tag() + "<bold>" + tier.name() + "</bold><gray>!"));
            return;
        }
        if (!ranks.bridge().isAvailable()) {
            Msg.send(sender, "<red>Das Ranks-Plugin fehlt - normale Raenge koennen nicht gesetzt werden.");
            return;
        }
        if (ranks.bridge().weight(rankId) < 0) {
            Msg.send(sender, "<red>Unbekannter Rang <white>" + rankId + "<red>. Raenge: <white>" + String.join(", ", allRanks()));
            return;
        }
        if (ranks.giveRank(target.id(), target.name(), rankId)) {
            Msg.send(sender, "<green>Rang von <white>" + target.name() + "<green> ist jetzt <white>" + rankId + "<green>.");
        } else {
            Msg.send(sender, "<red>Der Rang konnte nicht gesetzt werden.");
        }
    }

    private void remove(CommandSender sender, String[] args) {
        if (!sender.hasPermission(ADMIN)) {
            Msg.send(sender, "<red>Dafuer fehlt dir die Berechtigung.");
            return;
        }
        if (args.length < 2) {
            Msg.send(sender, "<red>Nutze <white>/rang entfernen <Spieler><red> (nimmt Prime/Suprime weg).");
            return;
        }
        Target target = resolve(args[1]);
        if (target == null) {
            Msg.send(sender, "<red>Spieler <white>" + args[1] + "<red> war noch nie auf dem Server.");
            return;
        }
        if (perks.removePremium(target.id())) {
            Msg.send(sender, "<yellow>Premium von <white>" + target.name() + "<yellow> entfernt.");
        } else {
            Msg.send(sender, "<gray>" + target.name() + " hatte kein Premium. Normale Raenge: <white>/rank reset " + target.name());
        }
    }

    private List<String> allRanks() {
        List<String> out = new ArrayList<>();
        for (String id : ranks.rankIds()) {
            if (!id.equals(RankManager.DEFAULT_ID)) {
                out.add(id);
            }
        }
        out.addAll(perks.tiers().keySet());
        return out;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission(ADMIN)) {
            return out;
        }
        if (args.length == 1) {
            for (String s : List.of("give", "entfernen")) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    out.add(s);
                }
            }
        } else if (args.length == 2) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) {
                    out.add(p.getName());
                }
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            for (String id : allRanks()) {
                if (id.startsWith(args[2].toLowerCase(Locale.ROOT))) {
                    out.add(id);
                }
            }
        }
        return out;
    }
}
