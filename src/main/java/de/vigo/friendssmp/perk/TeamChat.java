package de.vigo.friendssmp.perk;

import de.vigo.friendssmp.util.Msg;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Team-Chat fuer Sup/Mod/Mod+ (und Admin/Owner): Permission friendssmp.team.
 * /tc &lt;Nachricht&gt; schreibt in den Team-Chat, /tc allein schaltet um,
 * und Nachrichten mit # am Anfang gehen auch in den Team-Chat.
 */
public class TeamChat implements CommandExecutor, Listener {

    public static final String PERM = "friendssmp.team";

    private final Set<UUID> toggled = ConcurrentHashMap.newKeySet();

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERM)) {
            Msg.send(sender, "<red>Der Team-Chat ist nur fuer das Team.");
            return true;
        }
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                Msg.send(sender, "<red>Nutze <white>/tc <Nachricht>");
                return true;
            }
            boolean on = toggled.add(player.getUniqueId());
            if (!on) {
                toggled.remove(player.getUniqueId());
            }
            Msg.send(player, "<gray>Team-Chat-Modus: " + (on ? "<green>AN <gray>(alles geht ins Team)" : "<red>AUS"));
            return true;
        }
        send(sender.getName(), String.join(" ", args));
        return true;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        if (!player.hasPermission(PERM)) {
            return;
        }
        String text = PlainTextComponentSerializer.plainText().serialize(event.message());
        boolean hash = text.startsWith("#") && text.length() > 1;
        if (!hash && !toggled.contains(player.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        send(player.getName(), hash ? text.substring(1).trim() : text);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        toggled.remove(event.getPlayer().getUniqueId());
    }

    private void send(String from, String text) {
        Component line = Msg.mm("<dark_gray>[<red><bold>TEAM</bold></red>] <white>" + escape(from) + "<dark_gray>: <yellow>")
                .append(Component.text(text));
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.hasPermission(PERM)) {
                p.sendMessage(line);
            }
        }
        Bukkit.getConsoleSender().sendMessage(line);
    }

    private static String escape(String s) {
        return s.replace("<", "\\<");
    }
}
