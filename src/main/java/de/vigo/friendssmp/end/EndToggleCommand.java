package de.vigo.friendssmp.end;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

public class EndToggleCommand implements CommandExecutor {

    private final EndLockManager endLock;

    public EndToggleCommand(EndLockManager endLock) {
        this.endLock = endLock;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("friendssmp.admin")) {
            Msg.send(sender, "<red>Dafuer fehlt dir die Berechtigung.");
            return true;
        }
        boolean nowUnlocked = endLock.toggleManual();
        if (nowUnlocked) {
            Msg.send(sender, "<green>Das End wurde manuell <bold>freigeschaltet</bold>.");
        } else {
            Msg.send(sender, "<yellow>Die End-Sperre ist wieder <bold>aktiv</bold> (laut Timer).");
        }
        return true;
    }
}
