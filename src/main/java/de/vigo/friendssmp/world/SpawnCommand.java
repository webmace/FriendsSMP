package de.vigo.friendssmp.world;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class SpawnCommand implements CommandExecutor {

    private final SpawnManager spawn;

    public SpawnCommand(SpawnManager spawn) {
        this.spawn = spawn;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, "<red>Nur Spieler.");
            return true;
        }
        switch (command.getName().toLowerCase()) {
            case "setlobby" -> {
                if (!player.hasPermission("friendssmp.admin")) {
                    Msg.send(player, "<red>Dafuer fehlt dir die Berechtigung.");
                    return true;
                }
                spawn.setLobby(player);
            }
            case "lobby", "spawn" -> spawn.teleportLobby(player);
            default -> {
            }
        }
        return true;
    }
}
