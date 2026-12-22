package de.vigo.friendssmp.abuse;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * /adminabuse  oeffnet das Admin-Abuse-Menue (nur Owner/OP mit friendssmp.admin).
 */
public class AdminAbuseCommand implements CommandExecutor {

    private final AdminAbuseManager manager;

    public AdminAbuseCommand(AdminAbuseManager manager) {
        this.manager = manager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(AdminAbuseManager.ADMIN_PERM)) {
            Msg.send(sender, "<red>Dafuer fehlt dir die Berechtigung.");
            return true;
        }
        if (!(sender instanceof Player player)) {
            Msg.send(sender, "<red>Nur Spieler koennen das Admin-Abuse-Menue oeffnen.");
            return true;
        }
        manager.openMenu(player);
        return true;
    }
}
