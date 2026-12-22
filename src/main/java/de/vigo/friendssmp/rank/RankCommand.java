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
 * /rang give &lt;Spieler&gt; &lt;Rang&gt;     Rang oder Premium (prime/suprime) vergeben (Admin, auch Konsole)
 * /rang ausruesten &lt;Rang&gt;      einen besessenen Rang ausruesten (nur dessen Faehigkeiten zaehlen)
 * /rang entfernen &lt;Spieler&gt; &lt;Rang&gt;   einen Rang wegnehmen (Admin)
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
        if (args.length >= 1 && (args[0].equalsIgnoreCase("ausruesten") || args[0].equalsIgnoreCase("equip"))) {
            if (args.length < 2) {
                Msg.send(player, "<red>Nutze <white>/rang ausruesten <Rang><red>. Deine Raenge: <white>"
                        + String.join(", ", perks.owned(player.getUniqueId())));
            } else {
                ranks.equip(player, args[1]);
            }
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
            perks.grant(target.id(), target.name(), rankId);
            Msg.send(sender, "<green>" + target.name() + " hat jetzt <bold>" + tier.name() + "</bold><green> (ausgeruestet).");
            Bukkit.broadcast(Msg.pre("<white>" + target.name() + " <gray>ist jetzt " + tier.tag() + "<bold>" + tier.name() + "</bold><gray>!"));
            notifyTarget(target.id());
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
        perks.grant(target.id(), target.name(), rankId);
        if (rankId.equals(perks.equipped(target.id()))) {
            Msg.send(sender, "<green>" + target.name() + " hat jetzt den Rang <white>" + rankId
                    + "<green> (ausgeruestet, andere Raenge bleiben).");
            notifyTarget(target.id());
        } else {
            perks.revoke(target.id(), target.name(), rankId);
            Msg.send(sender, "<red>Der Rang konnte nicht gesetzt werden.");
        }
    }

    private void remove(CommandSender sender, String[] args) {
        if (!sender.hasPermission(ADMIN)) {
            Msg.send(sender, "<red>Dafuer fehlt dir die Berechtigung.");
            return;
        }
        if (args.length < 3) {
            Msg.send(sender, "<red>Nutze <white>/rang entfernen <Spieler> <Rang><red>.");
            return;
        }
        Target target = resolve(args[1]);
        if (target == null) {
            Msg.send(sender, "<red>Spieler <white>" + args[1] + "<red> war noch nie auf dem Server.");
            return;
        }
        String rankId = args[2].toLowerCase(Locale.ROOT);
        if (perks.tier(rankId) == null && !ranks.bridge().isAvailable()) {
            Msg.send(sender, "<red>Das Ranks-Plugin fehlt - normale Raenge koennen nicht entfernt werden.");
            return;
        }
        if (perks.revoke(target.id(), target.name(), rankId)) {
            if (rankId.equals(ranks.bridge().currentRankId(target.id(), false))) {
                Msg.send(sender, "<red>Achtung: Im Ranks-Plugin ist <white>" + rankId
                        + "<red> noch gesetzt. Bitte <white>/rank reset " + target.name() + "<red> nutzen.");
                return;
            }
            Msg.send(sender, "<yellow>Rang <white>" + rankId + "<yellow> von <white>" + target.name() + "<yellow> entfernt."
                    + (perks.equipped(target.id()) != null ? " Ausgeruestet ist jetzt: <white>" + perks.equipped(target.id()) : ""));
        } else {
            Msg.send(sender, "<gray>" + target.name() + " besitzt den Rang <white>" + rankId + "<gray> nicht.");
        }
    }

    private void notifyTarget(UUID id) {
        Player p = Bukkit.getPlayer(id);
        if (p != null) {
            Msg.send(p, "<green>Du hast einen neuen Rang bekommen! Wechseln: <white>/rang<green>, Faehigkeiten: <white>/faehigkeiten");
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
        if (args.length == 2 && args[0].equalsIgnoreCase("ausruesten") && sender instanceof Player self) {
            for (String id : perks.owned(self.getUniqueId())) {
                if (id.startsWith(args[1].toLowerCase(Locale.ROOT))) {
                    out.add(id);
                }
            }
            return out;
        }
        if (!sender.hasPermission(ADMIN)) {
            if (args.length == 1 && "ausruesten".startsWith(args[0].toLowerCase(Locale.ROOT))) {
                out.add("ausruesten");
            }
            return out;
        }
        if (args.length == 1) {
            for (String s : List.of("ausruesten", "give", "entfernen")) {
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
        } else if (args.length == 3 && args[0].equalsIgnoreCase("entfernen")) {
            Player t = Bukkit.getPlayerExact(args[1]);
            if (t != null) {
                out.addAll(perks.owned(t.getUniqueId()));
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
