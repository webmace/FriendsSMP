package de.vigo.friendssmp.claim;

import de.vigo.friendssmp.claim.ClaimStore.ChunkPos;
import de.vigo.friendssmp.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * /claim                     Karten-GUI oeffnen
 * /claim hier                aktuellen Chunk claimen
 * /claim entfernen           aktuellen Chunk freigeben
 * /claim info                Besitzer des aktuellen Chunks
 * /claim liste               eigene Chunks
 * /claim trust <Spieler>     Freund darf in allen eigenen Claims bauen
 * /claim untrust <Spieler>   Vertrauen entziehen
 */
public class ClaimCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = List.of("hier", "entfernen", "info", "liste", "trust", "untrust");

    private final ClaimManager claims;

    public ClaimCommand(ClaimManager claims) {
        this.claims = claims;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, "<red>Nur Spieler.");
            return true;
        }
        String sub = args.length == 0 ? "" : args[0].toLowerCase();
        ChunkPos here = ClaimManager.posOf(player.getLocation());

        switch (sub) {
            case "", "karte", "map" -> {
                if (!claims.isClaimWorld(player.getWorld())) {
                    Msg.send(player, "<red>In dieser Welt kann man keine Chunks claimen.");
                    return true;
                }
                new ClaimMap(claims, player).open();
            }
            case "hier" -> claims.claim(player, here);
            case "entfernen", "unclaim" -> claims.unclaim(player, here);
            case "info" -> {
                UUID owner = claims.ownerOf(here);
                Msg.send(player, owner == null
                        ? "<gray>Chunk <white>" + here.x() + ", " + here.z() + "<gray> ist frei."
                        : "<gray>Chunk <white>" + here.x() + ", " + here.z() + "<gray> gehoert <white>"
                        + claims.nameOf(owner) + "<gray>.");
            }
            case "liste", "list" -> {
                List<ChunkPos> own = claims.claimsOf(player);
                Msg.send(player, "<gold>Deine Claims <gray>(" + own.size() + "/" + claims.limit(player) + "):");
                for (ChunkPos pos : own) {
                    Msg.raw(player, "<gray>- <white>" + pos.world() + " <gray>Chunk <white>" + pos.x() + ", " + pos.z()
                            + " <dark_gray>(Bloecke " + (pos.x() * 16) + ", " + (pos.z() * 16) + ")");
                }
            }
            case "trust" -> {
                if (args.length < 2) {
                    Msg.send(player, "<red>Nutze <white>/claim trust <Spieler><red>.");
                    return true;
                }
                claims.trust(player, args[1]);
            }
            case "untrust" -> {
                if (args.length < 2) {
                    Msg.send(player, "<red>Nutze <white>/claim untrust <Spieler><red>.");
                    return true;
                }
                claims.untrust(player, args[1]);
            }
            default -> Msg.send(player, "<red>Nutze <white>/claim [hier|entfernen|info|liste|trust|untrust]<red>.");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : SUBS) {
                if (s.startsWith(args[0].toLowerCase())) {
                    out.add(s);
                }
            }
        } else if (args.length == 2 && sender instanceof Player player) {
            String prefix = args[1].toLowerCase();
            if (args[0].equalsIgnoreCase("trust")) {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (!p.equals(player) && p.getName().toLowerCase().startsWith(prefix)) {
                        out.add(p.getName());
                    }
                }
            } else if (args[0].equalsIgnoreCase("untrust")) {
                for (UUID id : claims.trustedBy(player)) {
                    String name = claims.nameOf(id);
                    if (name.toLowerCase().startsWith(prefix)) {
                        out.add(name);
                    }
                }
            }
        }
        return out;
    }
}
